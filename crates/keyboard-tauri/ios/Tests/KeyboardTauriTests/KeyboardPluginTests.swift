import UIKit
import XCTest

@testable import keyboard_tauri

final class KeyboardPluginTests: XCTestCase {
    private func rgba(_ color: UIColor) -> [CGFloat] {
        var r: CGFloat = 0
        var g: CGFloat = 0
        var b: CGFloat = 0
        var a: CGFloat = 0
        color.getRed(&r, green: &g, blue: &b, alpha: &a)
        return [r * 255, g * 255, b * 255, a].map { ($0 * 100).rounded() / 100 }
    }

    func testCssColors() {
        XCTAssertEqual(KeyboardPlugin.color(fromCssColorString: " transparent "), .clear)
        XCTAssertEqual(rgba(KeyboardPlugin.color(fromCssColorString: "rgb(10, 20, 30)")), [10, 20, 30, 1])
        XCTAssertEqual(rgba(KeyboardPlugin.color(fromCssColorString: "rgba(10, 20, 30, 0.5)")), [10, 20, 30, 0.5])
        XCTAssertEqual(rgba(KeyboardPlugin.color(fromCssColorString: "#0a141e")), [10, 20, 30, 1])
        XCTAssertEqual(KeyboardPlugin.color(fromCssColorString: "no color"), .white)
    }

    func testQuickTypeBarIsIgnoredOnIPadOnly() {
        XCTAssertTrue(KeyboardPlugin.shouldIgnoreResize(forHeight: 70, isIPad: true, screenHeight: 1180))
        XCTAssertFalse(KeyboardPlugin.shouldIgnoreResize(forHeight: 400, isIPad: true, screenHeight: 1180))
        XCTAssertFalse(KeyboardPlugin.shouldIgnoreResize(forHeight: 0, isIPad: true, screenHeight: 1180))
        XCTAssertFalse(KeyboardPlugin.shouldIgnoreResize(forHeight: 70, isIPad: false, screenHeight: 844))
    }

    func testConfigurationStrings() throws {
        let json = #"{ "resize": "body", "resizeOnFullScreen": true }"#
        let config = try JSONDecoder().decode(ConfigStrings?.self, from: Data(json.utf8))
        XCTAssertEqual(config?.values as? [String: String], ["resize": "body"])
        XCTAssertNil(try JSONDecoder().decode(ConfigStrings?.self, from: Data("null".utf8)))
    }
}
