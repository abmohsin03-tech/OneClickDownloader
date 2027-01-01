# OneClick Downloader

Open-source Android video & audio downloader inspired by **Seal**, built with **Kotlin**, **Jetpack Compose (Material 3)**, and **`youtubedl-android` (`yt-dlp` + `FFmpeg`)**.

## Features
- **One-Click Highest Quality Download:** Automatically downloads the best video + best audio stream and merges them into **MP4**.
- **Audio Only Mode (MP3):** Toggle to extract the highest quality **MP3** audio.
- **Share Menu Auto-Start:** Share any link from another app to **OneClick Downloader** and the download starts automatically.
- **Live Progress & Cancel:** Shows percentage, ETA, and a cancel button.
- **Direct Storage:** Saves files directly to `Downloads/OneClickDownloader/`.

## Build Instructions
1. Open this folder in Android Studio, or run from terminal:
   ```bash
   gradle assembleDebug
   ```
2. Install the generated APK from:
   `app/build/outputs/apk/debug/app-debug.apk`

## License
MIT License
