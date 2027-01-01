// swift-tools-version:5.9
import PackageDescription

let package = Package(
    name: "keyboard-tauri",
    platforms: [
        .iOS(.v15),
        // SwiftPM checks every platform: left out, macOS defaults to 10.13
        .macOS(.v11),
    ],
    products: [
        .library(name: "keyboard-tauri", type: .static, targets: ["keyboard-tauri"]),
    ],
    dependencies: [
        .package(name: "Tauri", path: "../.tauri/tauri-api"),
    ],
    targets: [
        .target(
            name: "keyboard-tauri",
            dependencies: [
                .byName(name: "Tauri"),
            ],
            path: "Sources/KeyboardTauri"),
        .testTarget(
            name: "KeyboardTauriTests",
            dependencies: ["keyboard-tauri"],
            path: "Tests/KeyboardTauriTests"),
    ]
)
