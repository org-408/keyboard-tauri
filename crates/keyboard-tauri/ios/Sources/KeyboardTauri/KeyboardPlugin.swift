/*
 Licensed to the Apache Software Foundation (ASF) under one
 or more contributor license agreements.  See the NOTICE file
 distributed with this work for additional information
 regarding copyright ownership.  The ASF licenses this file
 to you under the Apache License, Version 2.0 (the
 "License"); you may not use this file except in compliance
 with the License.  You may obtain a copy of the License at
 http://www.apache.org/licenses/LICENSE-2.0
 Unless required by applicable law or agreed to in writing,
 software distributed under the License is distributed on an
 "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
 KIND, either express or implied.  See the License for the
 specific language governing permissions and limitations
 under the License.
 */

// @capacitor/keyboard 9.0.0: ios/Sources/KeyboardPlugin/Keyboard.m
//
// Changed from that file (org-408, 2027): written in Swift, and on Tauri instead of Capacitor. Every function has the
// name it has there, in the same order and under the same marks, so that the two can be read side by side. What differs is
// the bridge: `CAPPluginCall` is `PluginCall` (PluginCall.swift), `self.bridge` and `getConfig` are in Bridge.swift,
// `notifyListeners` is Tauri's `trigger`, and the parts under "Tauri" below.

import Foundation
import ObjectiveC
import Tauri
import UIKit
import WebKit

enum ResizePolicy: String {
    case none
    case native
    case body
    case ionic
}

@objc(KeyboardTauriPlugin)
public class KeyboardPlugin: Plugin, UIScrollViewDelegate {
    private var _disableScroll = false
    private var _hideFormAccessoryBar = false
    private var keyboardResizes = ResizePolicy.none
    private var keyboardStyle: String?
    private var paddingBottom = 0

    private var hideTimer: Timer?
    private let UIClassString = ["UI", "Web", "Browser", "View"].joined()
    private let WKClassString = ["WK", "Content", "View"].joined()
    private let UITraitsClassString = ["UI", "Text", "Input", "Traits"].joined()
    private var stageManagerOffset: CGFloat = 0

    // MARK: - Tauri

    private let bridge = Bridge()

    private var webView: WKWebView? {
        return bridge.webView
    }

    private var pluginConfig: PluginConfig?

    /// Capacitor's `getConfig`. `Plugin.parseConfig` is Tauri's only public way to the configuration.
    private func getConfig() -> PluginConfig {
        if let pluginConfig {
            return pluginConfig
        }
        let strings = (try? parseConfig(ConfigStrings?.self)) ?? nil
        let config = PluginConfig(values: strings?.values ?? [:])
        pluginConfig = config
        return config
    }

    /// Tauri calls it when a web view is created, and again for each further one: the plugin stays with the first
    @objc public override func load(webview: WKWebView) {
        if bridge.webView != nil {
            return
        }
        NotificationCenter.default.removeObserver(self)
        bridge.webView = webview
        load()
    }

    /// Sent by the Rust side of the plugin at startup, before the web view is created (not a command of the page)
    @objc public func setAppConfig(_ invoke: Invoke) {
        let args = PluginCall.parse(invoke.getRawArgs())
        bridge.config.backgroundColor = KeyboardPlugin.color(args["backgroundColor"])
        invoke.resolve()
    }

    /// `[red, green, blue, alpha]`, 0 to 255
    static func color(_ value: Any?) -> UIColor? {
        guard let rgba = value as? [NSNumber], rgba.count == 4 else { return nil }
        let parts = rgba.map { CGFloat($0.doubleValue) / 255.0 }
        return UIColor(red: parts[0], green: parts[1], blue: parts[2], alpha: parts[3])
    }

    private func notifyListeners(_ eventName: String, data: JSObject?) {
        trigger(eventName, data: data ?? [:])
    }

    // MARK: - Helpers

    private func currentKeyWindow() -> UIWindow? {
        var window: UIWindow?
        if let delegate = UIApplication.shared.delegate, delegate.responds(to: #selector(getter: UIApplicationDelegate.window)) {
            window = delegate.window ?? nil
        }
        if window == nil {
            let scene = UIApplication.shared.connectedScenes.compactMap { $0 as? UIWindowScene }.first
            window = scene?.windows.first { $0.isKeyWindow }
        }
        return window
    }

    private func forceBackdropColor(_ color: UIColor) {
        if let w = currentKeyWindow() {
            DispatchQueue.main.async {
                w.backgroundColor = color
            }
        }
    }

    private func isIPad() -> Bool {
        return UIDevice.current.userInterfaceIdiom == .pad
    }

    private func shouldIgnoreResize(forHeight height: CGFloat) -> Bool {
        return KeyboardPlugin.shouldIgnoreResize(
            forHeight: height, isIPad: isIPad(), screenHeight: UIScreen.main.bounds.size.height)
    }

    /// The rule of `shouldIgnoreResizeForHeight`, apart from the device so that it can be tested
    static func shouldIgnoreResize(forHeight height: CGFloat, isIPad: Bool, screenHeight: CGFloat) -> Bool {
        if !isIPad { return false }
        if height <= 0.0 { return false }
        return (height / screenHeight) < 0.20
    }

    // MARK: - Lifecycle

    static func color(fromCssColorString cssColor: String) -> UIColor {
        let trimmed = cssColor.trimmingCharacters(in: .whitespacesAndNewlines)

        if trimmed == "transparent" {
            return .clear
        }

        if trimmed.hasPrefix("rgb") {
            var clean = trimmed
            if let paren = trimmed.firstIndex(of: "(") {
                clean = String(trimmed[trimmed.index(after: paren)...])
            }
            clean = clean.replacingOccurrences(of: ")", with: "")
            let parts = clean.components(separatedBy: ",").map { CGFloat(($0 as NSString).floatValue) }
            if parts.count >= 3 {
                let a = parts.count >= 4 ? parts[3] : 1.0
                return UIColor(red: parts[0] / 255.0, green: parts[1] / 255.0, blue: parts[2] / 255.0, alpha: a)
            }
        }

        if trimmed.hasPrefix("#") {
            var rgbValue: UInt64 = 0
            let scanner = Scanner(string: String(trimmed.dropFirst()))
            if scanner.scanHexInt64(&rgbValue) {
                let r = CGFloat((rgbValue & 0xFF0000) >> 16) / 255.0
                let g = CGFloat((rgbValue & 0x00FF00) >> 8) / 255.0
                let b = CGFloat(rgbValue & 0x0000FF) / 255.0
                return UIColor(red: r, green: g, blue: b, alpha: 1.0)
            }
        }

        return .white  // fallback
    }

    private func updateBackdropColor() {
        let mode = getConfig().getString("autoBackdropColor", "off")

        if mode == "auto" {
            if let backgroundColor = bridge.config.backgroundColor {
                forceBackdropColor(backgroundColor)
            } else {
                updateBackdropColorFromDOM()
            }
        } else if mode == "dom" {
            updateBackdropColorFromDOM()
        }
    }

    private func updateBackdropColorFromDOM() {
        guard let webView else { return }
        webView.evaluateJavaScript("window.getComputedStyle(document.body).backgroundColor") { result, _ in
            if let result = result as? String {
                self.forceBackdropColor(KeyboardPlugin.color(fromCssColorString: result))
            }
        }
    }

    private func load() {
        setDisableScroll(!bridge.config.scrollingEnabled)

        let config = getConfig()
        let style = config.getString("style")
        changeKeyboardStyle(style?.uppercased())

        keyboardResizes = .native
        let resizeMode = config.getString("resize")

        if resizeMode == "none" {
            keyboardResizes = .none
            NSLog("KeyboardPlugin: no resize")
        } else if resizeMode == "ionic" {
            keyboardResizes = .ionic
            NSLog("KeyboardPlugin: resize mode - ionic")
        } else if resizeMode == "body" {
            keyboardResizes = .body
            NSLog("KeyboardPlugin: resize mode - body")
        }

        if keyboardResizes == .native {
            NSLog("KeyboardPlugin: resize mode - native")
        }

        setHideFormAccessoryBar(true)

        let nc = NotificationCenter.default

        nc.addObserver(
            self, selector: #selector(onKeyboardDidHide(_:)), name: UIResponder.keyboardDidHideNotification, object: nil)
        nc.addObserver(
            self, selector: #selector(onKeyboardDidShow(_:)), name: UIResponder.keyboardDidShowNotification, object: nil)
        nc.addObserver(
            self, selector: #selector(onKeyboardWillHide(_:)), name: UIResponder.keyboardWillHideNotification, object: nil)
        nc.addObserver(
            self, selector: #selector(onKeyboardWillShow(_:)), name: UIResponder.keyboardWillShowNotification, object: nil)

        if let webView {
            nc.removeObserver(webView, name: UIResponder.keyboardWillHideNotification, object: nil)
            nc.removeObserver(webView, name: UIResponder.keyboardWillShowNotification, object: nil)
            nc.removeObserver(webView, name: UIResponder.keyboardWillChangeFrameNotification, object: nil)
            nc.removeObserver(webView, name: UIResponder.keyboardDidChangeFrameNotification, object: nil)
        }

        updateBackdropColor()
    }

    // MARK: Keyboard events

    private func resetScrollView() {
        webView?.scrollView.contentInset = .zero
    }

    @objc private func onKeyboardWillHide(_ notification: Notification) {
        setKeyboardHeight(0, delay: 0.01)
        resetScrollView()
        let timer = Timer.scheduledTimer(withTimeInterval: 0, repeats: false) { _ in
            self.bridge.triggerWindowJSEvent(eventName: "keyboardWillHide")
            self.notifyListeners("keyboardWillHide", data: nil)
        }
        hideTimer = timer
        RunLoop.current.add(timer, forMode: .common)
    }

    @objc private func onKeyboardWillShow(_ notification: Notification) {
        hideTimer?.invalidate()

        // Force DOM color whenever keyboard shows
        updateBackdropColor()

        let rect = (notification.userInfo?[UIResponder.keyboardFrameEndUserInfoKey] as? NSValue)?.cgRectValue ?? .zero

        var height = rect.size.height

        if isIPad() {
            if stageManagerOffset > 0 {
                height = stageManagerOffset
            } else {
                height = heightOverWebView(rect)
                stageManagerOffset = height
            }
        }

        let ignored = shouldIgnoreResize(forHeight: height)
        if ignored {
            NSLog("KeyboardPlugin: Ignoring QuickType Bar (%.1f) -> treat as 0.", height)
            height = 0.0
        }

        let animation = (notification.userInfo?[UIResponder.keyboardAnimationDurationUserInfoKey] as? NSNumber)?.doubleValue ?? 0
        let duration = animation + 0.2
        setKeyboardHeight(Int(height), delay: duration)
        resetScrollView()

        bridge.triggerWindowJSEvent(eventName: "keyboardWillShow", data: "{ 'keyboardHeight': \(Int(height)) }")
        notifyListeners("keyboardWillShow", data: ["keyboardHeight": Double(height)])
    }

    /// The iPad part that `onKeyboardWillShow` and `onKeyboardDidShow` share upstream word for word: how much of the web
    /// view the keyboard covers (Stage Manager: the web view is not the whole screen)
    private func heightOverWebView(_ rect: CGRect) -> CGFloat {
        var webViewAbsolute = CGRect.zero
        if let webView, let window = webView.window {
            webViewAbsolute = webView.convert(webView.frame, to: window.screen.coordinateSpace)
        }
        let height =
            (webViewAbsolute.size.height + webViewAbsolute.origin.y)
            - (UIScreen.main.bounds.size.height - rect.size.height)
        return max(height, 0)
    }

    @objc private func onKeyboardDidShow(_ notification: Notification) {
        let rect = (notification.userInfo?[UIResponder.keyboardFrameEndUserInfoKey] as? NSValue)?.cgRectValue ?? .zero
        var height = rect.size.height

        if isIPad() {
            if stageManagerOffset > 0 {
                height = stageManagerOffset
            } else {
                height = heightOverWebView(rect)
            }
        }

        let ignored = shouldIgnoreResize(forHeight: height)
        if ignored {
            NSLog("KeyboardPlugin: (didShow) Ignoring QuickType Bar (%.1f) -> report 0.", height)
            height = 0.0
        }

        resetScrollView()

        bridge.triggerWindowJSEvent(eventName: "keyboardDidShow", data: "{ 'keyboardHeight': \(Int(height)) }")
        notifyListeners("keyboardDidShow", data: ["keyboardHeight": Double(height)])
    }

    @objc private func onKeyboardDidHide(_ notification: Notification) {
        bridge.triggerWindowJSEvent(eventName: "keyboardDidHide")
        notifyListeners("keyboardDidHide", data: nil)
        resetScrollView()

        stageManagerOffset = 0
    }

    private func setKeyboardHeight(_ height: Int, delay: TimeInterval) {
        if paddingBottom == height {
            return
        }

        paddingBottom = height

        let action = #selector(_updateFrame)
        NSObject.cancelPreviousPerformRequests(withTarget: self, selector: action, object: nil)
        if delay == 0 {
            _updateFrame()
        } else {
            perform(action, with: nil, afterDelay: delay, inModes: [.common])
        }
    }

    private func resizeElement(_ element: String, withPaddingBottom paddingBottom: Int, withScreenHeight screenHeight: Int) {
        var height = -1
        if paddingBottom > 0 {
            height = screenHeight - paddingBottom
        }

        bridge.evalWithJs(
            "(function() { var el = \(element); var height = \(height); "
                + "if (el) { el.style.height = height > -1 ? height + 'px' : null; } })()")
    }

    @objc private func _updateFrame() {
        var f = CGRect.zero
        var wf = CGRect.zero

        if let window = currentKeyWindow() {
            f = window.bounds
        }
        if let webView {
            wf = webView.frame
        }
        switch keyboardResizes {
        case .body:
            resizeElement("document.body", withPaddingBottom: paddingBottom, withScreenHeight: Int(f.size.height))
        case .ionic:
            resizeElement(
                "document.querySelector('ion-app')", withPaddingBottom: paddingBottom,
                withScreenHeight: Int(f.size.height))
        case .native:
            webView?.frame = CGRect(
                x: wf.origin.x, y: wf.origin.y, width: f.size.width - wf.origin.x,
                height: f.size.height - wf.origin.y - CGFloat(paddingBottom))
        case .none:
            break
        }
        resetScrollView()
    }

    // MARK: HideFormAccessoryBar

    private static var UIOriginalImp: IMP?
    private static var WKOriginalImp: IMP?

    private func setHideFormAccessoryBar(_ hideFormAccessoryBar: Bool) {
        if hideFormAccessoryBar == _hideFormAccessoryBar {
            return
        }
        let selector = #selector(getter: UIResponder.inputAccessoryView)
        let UIMethod = class_getInstanceMethod(NSClassFromString(UIClassString), selector)
        let WKMethod = class_getInstanceMethod(NSClassFromString(WKClassString), selector)
        if hideFormAccessoryBar {
            KeyboardPlugin.UIOriginalImp = UIMethod.map { method_getImplementation($0) }
            KeyboardPlugin.WKOriginalImp = WKMethod.map { method_getImplementation($0) }
            let block: @convention(block) (AnyObject) -> AnyObject? = { _ in nil }
            let newImp = imp_implementationWithBlock(block)
            UIMethod.map { _ = method_setImplementation($0, newImp) }
            WKMethod.map { _ = method_setImplementation($0, newImp) }
        } else {
            if let UIMethod, let imp = KeyboardPlugin.UIOriginalImp {
                method_setImplementation(UIMethod, imp)
            }
            if let WKMethod, let imp = KeyboardPlugin.WKOriginalImp {
                method_setImplementation(WKMethod, imp)
            }
        }
        _hideFormAccessoryBar = hideFormAccessoryBar
    }

    // MARK: scroll

    private func setDisableScroll(_ disableScroll: Bool) {
        if disableScroll == _disableScroll {
            return
        }
        DispatchQueue.main.async {
            if disableScroll {
                self.webView?.scrollView.isScrollEnabled = false
                self.webView?.scrollView.delegate = self
            } else {
                self.webView?.scrollView.isScrollEnabled = true
                self.webView?.scrollView.delegate = nil
            }
        }
        _disableScroll = disableScroll
    }

    public func scrollViewDidScroll(_ scrollView: UIScrollView) {
        scrollView.contentOffset = .zero
    }

    // MARK: Plugin interface

    @objc public func setAccessoryBarVisible(_ invoke: Invoke) {
        let call = PluginCall(invoke)
        let value = call.getBool("isVisible", false)

        NSLog("Accessory bar visible change %d", value ? 1 : 0)
        setHideFormAccessoryBar(!value)
        call.resolve()
    }

    @objc public func hide(_ invoke: Invoke) {
        let call = PluginCall(invoke)
        DispatchQueue.main.async {
            self.webView?.endEditing(true)
        }
        call.resolve()
    }

    @objc public func show(_ invoke: Invoke) {
        let call = PluginCall(invoke)
        call.unimplemented()
    }

    @objc public func setStyle(_ invoke: Invoke) {
        let call = PluginCall(invoke)
        keyboardStyle = call.getString("style", "LIGHT")
        changeKeyboardStyle(keyboardStyle)
        call.resolve()
    }

    @objc public func setResizeMode(_ invoke: Invoke) {
        let call = PluginCall(invoke)
        let mode = call.getString("mode", "none")
        keyboardResizes = ResizePolicy(rawValue: mode) ?? .none
        call.resolve()
    }

    @objc public func getResizeMode(_ invoke: Invoke) {
        let call = PluginCall(invoke)
        call.resolve(["mode": keyboardResizes.rawValue])
    }

    @objc public func setScroll(_ invoke: Invoke) {
        let call = PluginCall(invoke)
        setDisableScroll(call.getBool("isDisabled", false))
        call.resolve()
    }

    private func changeKeyboardStyle(_ style: String?) {
        let appearance: UIKeyboardAppearance
        if style == "DARK" {
            appearance = .dark
        } else if style == "LIGHT" {
            appearance = .light
        } else {
            appearance = .default
        }
        let block: @convention(block) (AnyObject) -> Int = { _ in appearance.rawValue }
        let newImp = imp_implementationWithBlock(block)
        let selector = #selector(getter: UITextInputTraits.keyboardAppearance)
        for classString in [WKClassString, UITraitsClassString] {
            guard let c: AnyClass = NSClassFromString(classString) else { continue }
            if let m = class_getInstanceMethod(c, selector) {
                method_setImplementation(m, newImp)
            } else {
                class_addMethod(c, selector, newImp, "l@:")
            }
        }
        keyboardStyle = style
    }

    // MARK: dealloc

    deinit {
        NotificationCenter.default.removeObserver(self)
    }
}

/// The plugin's configuration as upstream's iOS code reads it: strings by name
struct ConfigStrings: Decodable {
    let values: [String: Any]

    private struct Key: CodingKey {
        let stringValue: String
        var intValue: Int? { return nil }
        init?(stringValue: String) { self.stringValue = stringValue }
        init?(intValue: Int) { return nil }
    }

    init(from decoder: Decoder) throws {
        let container = try decoder.container(keyedBy: Key.self)
        var values: [String: Any] = [:]
        for key in container.allKeys {
            values[key.stringValue] = try? container.decode(String.self, forKey: key)
        }
        self.values = values
    }
}

@_cdecl("init_plugin_keyboard_tauri")
public func initPlugin() -> Plugin {
    return KeyboardPlugin()
}
