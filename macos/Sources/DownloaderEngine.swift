import Foundation
import AppKit

struct DownloadItem: Identifiable {
    let id = UUID()
    let url: String
    let title: String
    let isAudioOnly: Bool
    let status: String
}

final class DownloaderEngine {
    static let shared = DownloaderEngine()
    private var currentProcess: Process?

    private let urlRegex = try! NSRegularExpression(pattern: #"https?://\S+"#)

    func extractURL(from rawText: String) -> String? {
        let range = NSRange(rawText.startIndex..<rawText.endIndex, in: rawText)
        guard let match = urlRegex.firstMatch(in: rawText, range: range),
              let swiftRange = Range(match.range, in: rawText) else {
            return nil
        }
        return String(rawText[swiftRange]).trimmingCharacters(in: CharacterSet(charactersIn: ".,;) ]"))
    }

    func outputDirectory() -> URL {
        let downloads = FileManager.default.urls(for: .downloadsDirectory, in: .userDomainMask).first!
        let dir = downloads.appendingPathComponent("OneClickDownloader", isDirectory: true)
        if !FileManager.default.fileExists(atPath: dir.path) {
            try? FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
        }
        return dir
    }

    func findBinary(name: String) -> String? {
        let candidates = [
            "/opt/homebrew/bin/\(name)",
            "/usr/local/bin/\(name)",
            "/usr/bin/\(name)"
        ]
        for path in candidates {
            if FileManager.default.isExecutableFile(atPath: path) {
                return path
            }
        }
        return nil
    }

    func openOutputFolder() {
        NSWorkspace.shared.open(outputDirectory())
    }

    func updateYtDlp(completion: @escaping (Result<String, Error>) -> Void) {
        DispatchQueue.global(qos: .userInitiated).async {
            guard let ytdlpPath = self.findBinary(name: "yt-dlp") else {
                completion(.failure(NSError(
                    domain: "OneClick",
                    code: 1,
                    userInfo: [NSLocalizedDescriptionKey: "yt-dlp not found. Run: brew install yt-dlp ffmpeg"]
                )))
                return
            }

            let process = Process()
            process.executableURL = URL(fileURLWithPath: ytdlpPath)
            process.arguments = ["-U"]

            let pipe = Pipe()
            process.standardOutput = pipe
            process.standardError = pipe

            do {
                try process.run()
                process.waitUntilExit()
                let data = pipe.fileHandleForReading.readDataToEndOfFile()
                let output = String(data: data, encoding: .utf8)?.trimmingCharacters(in: .whitespacesAndNewlines) ?? "Updated"
                if process.terminationStatus == 0 {
                    completion(.success(output.components(separatedBy: .newlines).last ?? "Up to date"))
                } else {
                    completion(.failure(NSError(domain: "OneClick", code: Int(process.terminationStatus), userInfo: [NSLocalizedDescriptionKey: output])))
                }
            } catch {
                completion(.failure(error))
            }
        }
    }

    func download(
        url: String,
        audioOnly: Bool,
        onProgress: @escaping (Double, String) -> Void,
        completion: @escaping (Result<String, Error>) -> Void
    ) {
        DispatchQueue.global(qos: .userInitiated).async {
            guard let ytdlpPath = self.findBinary(name: "yt-dlp") else {
                completion(.failure(NSError(
                    domain: "OneClick",
                    code: 1,
                    userInfo: [NSLocalizedDescriptionKey: "yt-dlp not found. Install via: brew install yt-dlp ffmpeg"]
                )))
                return
            }

            let outDir = self.outputDirectory()
            var args: [String] = [
                "-o", "\(outDir.path)/%(title)s [%(id)s].%(ext)s",
                "--no-playlist",
                "--restrict-filenames",
                "--no-mtime",
                "--no-warnings",
                "--newline"
            ]

            if let ffmpegPath = self.findBinary(name: "ffmpeg") {
                args.append(contentsOf: ["--ffmpeg-location", ffmpegPath])
            }

            if audioOnly {
                args.append(contentsOf: [
                    "-f", "bestaudio[ext=m4a]/bestaudio/best",
                    "-x",
                    "--audio-format", "mp3",
                    "--audio-quality", "0",
                    "--prefer-ffmpeg"
                ])
            } else {
                args.append(contentsOf: [
                    "-f", "bestvideo[ext=mp4]+bestaudio[ext=m4a]/bestvideo+bestaudio/best",
                    "--merge-output-format", "mp4"
                ])
            }

            args.append(url)

            let process = Process()
            process.executableURL = URL(fileURLWithPath: ytdlpPath)
            process.arguments = args

            var env = ProcessInfo.processInfo.environment
            env["PATH"] = "/opt/homebrew/bin:/usr/local/bin:" + (env["PATH"] ?? "/usr/bin:/bin")
            process.environment = env

            let outPipe = Pipe()
            let errPipe = Pipe()
            process.standardOutput = outPipe
            process.standardError = errPipe

            var collectedErrors: [String] = []
            let pctRegex = try? NSRegularExpression(pattern: #"(\d{1,3}\.\d+)%"#)

            outPipe.fileHandleForReading.readabilityHandler = { handle in
                let data = handle.availableData
                guard !data.isEmpty, let chunk = String(data: data, encoding: .utf8) else { return }
                for rawLine in chunk.components(separatedBy: .newlines) {
                    let line = rawLine.trimmingCharacters(in: .whitespaces)
                    if line.isEmpty { continue }
                    if let pctRegex = pctRegex,
                       let match = pctRegex.firstMatch(in: line, range: NSRange(line.startIndex..<line.endIndex, in: line)),
                       let range = Range(match.range(at: 1), in: line),
                       let pct = Double(line[range]) {
                        DispatchQueue.main.async {
                            onProgress(min(max(pct / 100.0, 0), 1), "Downloading \(Int(pct))%")
                        }
                    } else if line.contains("ExtractAudio") || line.contains("Merger") {
                        DispatchQueue.main.async {
                            onProgress(0.95, audioOnly ? "Converting to MP3..." : "Merging video & audio...")
                        }
                    }
                }
            }

            errPipe.fileHandleForReading.readabilityHandler = { handle in
                let data = handle.availableData
                guard !data.isEmpty, let chunk = String(data: data, encoding: .utf8) else { return }
                for rawLine in chunk.components(separatedBy: .newlines) {
                    let line = rawLine.trimmingCharacters(in: .whitespaces)
                    if line.localizedCaseInsensitiveContains("ERROR:") {
                        collectedErrors.append(line)
                    }
                }
            }

            self.currentProcess = process

            do {
                try process.run()
                process.waitUntilExit()
                outPipe.fileHandleForReading.readabilityHandler = nil
                errPipe.fileHandleForReading.readabilityHandler = nil
                self.currentProcess = nil

                if process.terminationStatus == 0 {
                    completion(.success("Saved to Downloads/OneClickDownloader"))
                } else {
                    let msg = collectedErrors.last ?? "Download failed (exit \(process.terminationStatus))"
                    completion(.failure(NSError(domain: "OneClick", code: Int(process.terminationStatus), userInfo: [NSLocalizedDescriptionKey: msg])))
                }
            } catch {
                self.currentProcess = nil
                completion(.failure(error))
            }
        }
    }

    func cancel() {
        currentProcess?.terminate()
        currentProcess = nil
    }
}
