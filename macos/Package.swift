// swift-tools-version: 5.9
import PackageDescription

let package = Package(
    name: "OneClickDownloader",
    platforms: [
        .macOS(.v13)
    ],
    targets: [
        .executableTarget(
            name: "OneClickDownloader",
            path: "Sources"
        )
    ]
)
