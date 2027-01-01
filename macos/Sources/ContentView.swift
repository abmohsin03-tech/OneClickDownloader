import SwiftUI
import AppKit

private let accentStart = Color(red: 124/255, green: 77/255, blue: 255/255)
private let accentEnd = Color(red: 0/255, green: 212/255, blue: 255/255)
private let surfaceBg = Color(red: 10/255, green: 11/255, blue: 16/255)
private let cardBg = Color(red: 20/255, green: 22/255, blue: 34/255)
private let cardBorder = Color(red: 35/255, green: 39/255, blue: 58/255)
private let subtleText = Color(red: 154/255, green: 163/255, blue: 184/255)

struct ContentView: View {
    @State private var urlText = ""
    @State private var audioOnly = false
    @State private var isDownloading = false
    @State private var isUpdating = false
    @State private var progress: Double = 0
    @State private var statusText = "Ready • Paste a video link"
    @State private var history: [DownloadItem] = []

    var body: some View {
        ZStack {
            surfaceBg.ignoresSafeArea()

            VStack(spacing: 16) {
                // Header
                HStack(spacing: 14) {
                    ZStack {
                        RoundedRectangle(cornerRadius: 14, style: .continuous)
                            .fill(LinearGradient(colors: [accentStart, accentEnd], startPoint: .topLeading, endPoint: .bottomTrailing))
                            .frame(width: 46, height: 46)
                        Image(systemName: "arrow.down")
                            .font(.system(size: 22, weight: .bold))
                            .foregroundColor(.white)
                    }

                    VStack(alignment: .leading, spacing: 2) {
                        Text("OneClick")
                            .font(.system(size: 22, weight: .heavy))
                            .foregroundColor(.white)
                        Text("Best quality in one click • macOS")
                            .font(.system(size: 12))
                            .foregroundColor(subtleText)
                    }

                    Spacer()

                    Button {
                        DownloaderEngine.shared.openOutputFolder()
                    } label: {
                        Image(systemName: "folder")
                            .font(.system(size: 15, weight: .medium))
                            .foregroundColor(Color(red: 213/255, green: 219/255, blue: 234/255))
                            .frame(width: 40, height: 40)
                            .background(cardBg)
                            .clipShape(Circle())
                            .overlay(Circle().stroke(cardBorder, lineWidth: 1))
                    }
                    .buttonStyle(.plain)
                    .help("Open Downloads/OneClickDownloader")

                    Button {
                        updateEngine()
                    } label: {
                        Group {
                            if isUpdating {
                                ProgressView()
                                    .controlSize(.small)
                            } else {
                                Image(systemName: "arrow.triangle.2.circlepath")
                                    .font(.system(size: 15, weight: .medium))
                                    .foregroundColor(Color(red: 213/255, green: 219/255, blue: 234/255))
                            }
                        }
                        .frame(width: 40, height: 40)
                        .background(cardBg)
                        .clipShape(Circle())
                        .overlay(Circle().stroke(cardBorder, lineWidth: 1))
                    }
                    .buttonStyle(.plain)
                    .disabled(isDownloading || isUpdating)
                    .help("Update yt-dlp")
                }

                // Mode Pill Toggle
                HStack(spacing: 6) {
                    ModePill(
                        label: "Best Video",
                        subLabel: "MP4",
                        systemImage: "video.fill",
                        selected: !audioOnly
                    ) {
                        if !isDownloading { audioOnly = false }
                    }

                    ModePill(
                        label: "Audio Only",
                        subLabel: "MP3",
                        systemImage: "music.note",
                        selected: audioOnly
                    ) {
                        if !isDownloading { audioOnly = true }
                    }
                }
                .padding(5)
                .background(cardBg)
                .clipShape(RoundedRectangle(cornerRadius: 16, style: .continuous))
                .overlay(RoundedRectangle(cornerRadius: 16, style: .continuous).stroke(cardBorder, lineWidth: 1))

                // URL Input Card
                VStack(spacing: 14) {
                    HStack(spacing: 10) {
                        Image(systemName: "link")
                            .foregroundColor(urlText.isEmpty ? subtleText : accentEnd)
                        TextField("Paste YouTube, Reels, or any video link...", text: $urlText)
                            .textFieldStyle(.plain)
                            .font(.system(size: 14))
                            .foregroundColor(.white)

                        if !urlText.isEmpty {
                            Button {
                                urlText = ""
                            } label: {
                                Image(systemName: "xmark.circle.fill")
                                    .foregroundColor(subtleText)
                            }
                            .buttonStyle(.plain)
                        } else {
                            Button {
                                if let clip = NSPasteboard.general.string(forType: .string) {
                                    urlText = DownloaderEngine.shared.extractURL(from: clip) ?? clip
                                }
                            } label: {
                                Text("Paste")
                                    .font(.system(size: 12, weight: .semibold))
                                    .foregroundColor(accentEnd)
                                    .padding(.horizontal, 10)
                                    .padding(.vertical, 5)
                                    .background(accentEnd.opacity(0.14))
                                    .clipShape(Capsule())
                            }
                            .buttonStyle(.plain)
                        }
                    }
                    .padding(14)
                    .background(Color(red: 14/255, green: 16/255, blue: 26/255))
                    .clipShape(RoundedRectangle(cornerRadius: 14, style: .continuous))
                    .overlay(RoundedRectangle(cornerRadius: 14, style: .continuous).stroke(cardBorder, lineWidth: 1))

                    if isDownloading {
                        Button {
                            DownloaderEngine.shared.cancel()
                            isDownloading = false
                            statusText = "Download cancelled"
                        } label: {
                            HStack(spacing: 8) {
                                Image(systemName: "stop.fill")
                                Text("Cancel Download")
                                    .font(.system(size: 15, weight: .bold))
                            }
                            .foregroundColor(.white)
                            .frame(maxWidth: .infinity)
                            .frame(height: 52)
                            .background(Color(red: 239/255, green: 68/255, blue: 68/255))
                            .clipShape(RoundedRectangle(cornerRadius: 16, style: .continuous))
                        }
                        .buttonStyle(.plain)
                    } else {
                        Button {
                            startDownload()
                        } label: {
                            HStack(spacing: 8) {
                                Image(systemName: "arrow.down.circle.fill")
                                Text(audioOnly ? "Download Best MP3" : "Download Highest Quality")
                                    .font(.system(size: 15, weight: .bold))
                            }
                            .foregroundColor(.white)
                            .frame(maxWidth: .infinity)
                            .frame(height: 52)
                            .background(
                                LinearGradient(
                                    colors: audioOnly
                                        ? [Color(red: 0, green: 180/255, blue: 216/255), accentStart]
                                        : [accentStart, Color(red: 156/255, green: 77/255, blue: 255/255)],
                                    startPoint: .leading,
                                    endPoint: .trailing
                                )
                            )
                            .clipShape(RoundedRectangle(cornerRadius: 16, style: .continuous))
                        }
                        .buttonStyle(.plain)
                    }
                }
                .padding(16)
                .background(cardBg)
                .clipShape(RoundedRectangle(cornerRadius: 22, style: .continuous))
                .overlay(RoundedRectangle(cornerRadius: 22, style: .continuous).stroke(cardBorder, lineWidth: 1))

                // Progress & Status Card
                VStack(spacing: 10) {
                    HStack {
                        Circle()
                            .fill(statusDotColor)
                            .frame(width: 8, height: 8)
                        Text(statusText)
                            .font(.system(size: 12))
                            .foregroundColor(Color(red: 228/255, green: 232/255, blue: 245/255))
                            .lineLimit(2)
                        Spacer()
                        if isDownloading && progress > 0 {
                            Text("\(Int(progress * 100))%")
                                .font(.system(size: 13, weight: .bold))
                                .foregroundColor(accentEnd)
                        }
                    }

                    if isDownloading || progress > 0 {
                        ProgressView(value: progress)
                            .tint(accentEnd)
                    }
                }
                .padding(16)
                .background(cardBg)
                .clipShape(RoundedRectangle(cornerRadius: 18, style: .continuous))
                .overlay(RoundedRectangle(cornerRadius: 18, style: .continuous).stroke(cardBorder, lineWidth: 1))

                // Recent Downloads
                HStack {
                    Text("Recent Downloads")
                        .font(.system(size: 14, weight: .semibold))
                        .foregroundColor(Color(red: 213/255, green: 219/255, blue: 234/255))
                    Spacer()
                    if !history.isEmpty {
                        Text("\(history.count) items")
                            .font(.system(size: 11))
                            .foregroundColor(subtleText)
                    }
                }

                if history.isEmpty {
                    VStack(spacing: 8) {
                        Image(systemName: "square.and.arrow.down")
                            .font(.system(size: 26))
                            .foregroundColor(accentStart.opacity(0.75))
                        Text("Downloads save directly to\n~/Downloads/OneClickDownloader")
                            .font(.system(size: 12))
                            .foregroundColor(subtleText)
                            .multilineTextAlignment(.center)
                    }
                    .frame(maxWidth: .infinity, maxHeight: .infinity)
                    .background(cardBg)
                    .clipShape(RoundedRectangle(cornerRadius: 20, style: .continuous))
                    .overlay(RoundedRectangle(cornerRadius: 20, style: .continuous).stroke(cardBorder, lineWidth: 1))
                } else {
                    ScrollView {
                        VStack(spacing: 10) {
                            ForEach(history) { item in
                                let isOK = item.status == "Completed"
                                HStack(spacing: 12) {
                                    ZStack {
                                        RoundedRectangle(cornerRadius: 12, style: .continuous)
                                            .fill(item.isAudioOnly ? accentEnd.opacity(0.14) : accentStart.opacity(0.14))
                                            .frame(width: 40, height: 40)
                                        Image(systemName: item.isAudioOnly ? "music.note" : "video.fill")
                                            .foregroundColor(item.isAudioOnly ? accentEnd : accentStart)
                                    }

                                    VStack(alignment: .leading, spacing: 2) {
                                        Text(item.title)
                                            .font(.system(size: 13, weight: .medium))
                                            .foregroundColor(.white)
                                            .lineLimit(1)
                                        Text(item.isAudioOnly ? "MP3 Audio" : "Best MP4 Video")
                                            .font(.system(size: 11))
                                            .foregroundColor(subtleText)
                                    }

                                    Spacer()

                                    Text(item.status)
                                        .font(.system(size: 11, weight: .semibold))
                                        .foregroundColor(isOK ? Color(red: 74/255, green: 222/255, blue: 128/255) : Color(red: 248/255, green: 113/255, blue: 113/255))
                                        .padding(.horizontal, 10)
                                        .padding(.vertical, 4)
                                        .background((isOK ? Color.green : Color.red).opacity(0.15))
                                        .clipShape(Capsule())
                                }
                                .padding(12)
                                .background(cardBg)
                                .clipShape(RoundedRectangle(cornerRadius: 16, style: .continuous))
                                .overlay(RoundedRectangle(cornerRadius: 16, style: .continuous).stroke(cardBorder, lineWidth: 1))
                            }
                        }
                    }
                }
            }
            .padding(20)
        }
        .onAppear {
            updateEngine()
        }
    }

    private var statusDotColor: Color {
        if isDownloading { return accentEnd }
        if statusText.hasPrefix("Saved") { return Color.green }
        if statusText.localizedCaseInsensitiveContains("error") || statusText.localizedCaseInsensitiveContains("failed") {
            return Color.red
        }
        return accentStart
    }

    private func updateEngine() {
        isUpdating = true
        statusText = "Checking yt-dlp updates..."
        DownloaderEngine.shared.updateYtDlp { result in
            DispatchQueue.main.async {
                isUpdating = false
                switch result {
                case .success:
                    statusText = "Ready • Engine up to date"
                case .failure(let err):
                    statusText = err.localizedDescription
                }
            }
        }
    }

    private func startDownload() {
        let clean = DownloaderEngine.shared.extractURL(from: urlText) ?? urlText.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !clean.isEmpty, !isDownloading else {
            if clean.isEmpty { statusText = "Please paste a valid video URL" }
            return
        }

        isDownloading = true
        progress = 0
        statusText = audioOnly ? "Preparing best MP3 audio..." : "Preparing highest quality MP4..."

        DownloaderEngine.shared.download(url: clean, audioOnly: audioOnly) { pct, text in
            progress = pct
            statusText = text
        } completion: { result in
            DispatchQueue.main.async {
                isDownloading = false
                let shortTitle = clean
                    .replacingOccurrences(of: "https://", with: "")
                    .replacingOccurrences(of: "http://", with: "")
                    .prefix(46)

                switch result {
                case .success(let msg):
                    progress = 1
                    statusText = "Saved! \(msg)"
                    history.insert(DownloadItem(url: clean, title: String(shortTitle), isAudioOnly: audioOnly, status: "Completed"), at: 0)
                case .failure(let err):
                    progress = 0
                    statusText = err.localizedDescription
                    history.insert(DownloadItem(url: clean, title: String(shortTitle), isAudioOnly: audioOnly, status: "Failed"), at: 0)
                }
            }
        }
    }
}

struct ModePill: View {
    let label: String
    let subLabel: String
    let systemImage: String
    let selected: Bool
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            HStack(spacing: 6) {
                Image(systemName: systemImage)
                    .font(.system(size: 13, weight: .semibold))
                Text(label)
                    .font(.system(size: 13, weight: selected ? .bold : .medium))
                Text(subLabel)
                    .font(.system(size: 11))
                    .opacity(selected ? 0.85 : 0.6)
            }
            .foregroundColor(selected ? .white : subtleText)
            .frame(maxWidth: .infinity)
            .frame(height: 40)
            .background(
                Group {
                    if selected {
                        LinearGradient(colors: [accentStart, Color(red: 91/255, green: 63/255, blue: 228/255)], startPoint: .leading, endPoint: .trailing)
                    } else {
                        Color.clear
                    }
                }
            )
            .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
        }
        .buttonStyle(.plain)
    }
}
