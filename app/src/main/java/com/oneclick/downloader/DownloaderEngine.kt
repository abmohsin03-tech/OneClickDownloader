package com.oneclick.downloader

import android.content.Context
import android.media.MediaScannerConnection
import android.os.Environment
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

data class DownloadItem(
    val url: String,
    val title: String,
    val isAudioOnly: Boolean,
    val status: String
)

object DownloaderEngine {

    private val urlRegex = Regex("""https?://\S+""")

    suspend fun updateYtDlp(context: Context): Result<String> = withContext(Dispatchers.IO) {
        try {
            val status = YoutubeDL.getInstance().updateYoutubeDL(
                context,
                YoutubeDL.UpdateChannel.STABLE
            )
            Result.success(status?.name ?: "UPDATED")
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun extractUrl(rawText: String?): String? {
        if (rawText.isNullOrBlank()) return null
        return urlRegex.find(rawText)?.value?.trimEnd('.', ',', ';', ')', ']')
    }

    fun getOutputDir(): File {
        val downloadsDir = Environment.getExternalStoragePublicDirectory(
            Environment.DIRECTORY_DOWNLOADS
        )
        val appDir = File(downloadsDir, "OneClickDownloader")
        if (!appDir.exists()) {
            appDir.mkdirs()
        }
        return appDir
    }

    suspend fun download(
        context: Context,
        url: String,
        audioOnly: Boolean,
        processId: String,
        onProgress: (progress: Float, etaSeconds: Long, line: String) -> Unit
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val outputDir = getOutputDir()
            val request = YoutubeDLRequest(url)
            request.addOption("-o", "${outputDir.absolutePath}/%(title)s [%(id)s].%(ext)s")
            request.addOption("--no-playlist")
            request.addOption("--restrict-filenames")
            request.addOption("--no-mtime")
            request.addOption("--no-warnings")

            // Maximum speed tuning: Aria2c 16-connection engine + dynamic optimization + fast client
            request.addOption("--downloader", "libaria2c.so")
            request.addOption(
                "--downloader-args",
                "aria2c:-x 16 -s 16 -k 512K --file-allocation=none --optimize-concurrent-downloads=true --summary-interval=1 --continue=true --max-tries=5 --retry-wait=1"
            )
            request.addOption("--concurrent-fragments", "32")
            request.addOption("--http-chunk-size", "10M")
            request.addOption("--buffer-size", "2M")
            request.addOption("--throttled-rate", "100K")
            request.addOption("--socket-timeout", "10")
            request.addOption("--retries", "5")
            request.addOption("--fragment-retries", "5")

            if (audioOnly) {
                request.addOption("-f", "bestaudio[ext=m4a]/bestaudio/best")
                request.addOption("-x")
                request.addOption("--audio-format", "mp3")
                request.addOption("--audio-quality", "0")
                request.addOption("--prefer-ffmpeg")
            } else {
                // Highest quality video + best audio merged into MP4
                request.addOption("-f", "bestvideo[ext=mp4]+bestaudio[ext=m4a]/bestvideo+bestaudio/best")
                request.addOption("--merge-output-format", "mp4")
            }

            val response = YoutubeDL.getInstance().execute(request, processId) { progress, etaInSeconds, line ->
                onProgress(progress, etaInSeconds, line ?: "")
            }

            // Trigger media scanner so downloaded files appear immediately in Gallery / Files
            val files = outputDir.listFiles()?.map { it.absolutePath }?.toTypedArray()
            if (!files.isNullOrEmpty()) {
                MediaScannerConnection.scanFile(context, files, null, null)
            }

            if (response.exitCode == 0) {
                Result.success("Saved to Downloads/OneClickDownloader")
            } else {
                val cleanErr = response.err
                    .lines()
                    .lastOrNull { it.contains("ERROR:", ignoreCase = true) }
                    ?: response.err.ifBlank { "Download failed (exit ${response.exitCode})" }
                Result.failure(Exception(cleanErr.trim()))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun cancel(processId: String) {
        try {
            YoutubeDL.getInstance().destroyProcessById(processId)
        } catch (_: Exception) {
        }
    }
}
