package com.oneclick.downloader

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import java.util.UUID

class MainActivity : ComponentActivity() {

    private val sharedUrlState = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIncomingIntent(intent)

        setContent {
            OneClickTheme {
                OneClickScreen(
                    incomingSharedUrl = sharedUrlState.value,
                    onConsumeSharedUrl = { sharedUrlState.value = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_SEND && intent.type == "text/plain") {
            val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT)
            val url = DownloaderEngine.extractUrl(sharedText)
            if (!url.isNullOrBlank()) {
                sharedUrlState.value = url
            }
        }
    }
}

@Composable
private fun OneClickTheme(content: @Composable () -> Unit) {
    val colorScheme = darkColorScheme(
        primary = Color(0xFF7C4DFF),
        onPrimary = Color.White,
        secondary = Color(0xFF00E5FF),
        background = Color(0xFF0E0F14),
        surface = Color(0xFF171923),
        surfaceVariant = Color(0xFF222536),
        onBackground = Color(0xFFF3F4F8),
        onSurface = Color(0xFFF3F4F8),
        onSurfaceVariant = Color(0xFFA0A6BA)
    )
    MaterialTheme(colorScheme = colorScheme, content = content)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun OneClickScreen(
    incomingSharedUrl: String?,
    onConsumeSharedUrl: () -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()

    var urlText by remember { mutableStateOf("") }
    var audioOnly by remember { mutableStateOf(false) }
    var isDownloading by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var statusText by remember { mutableStateOf("Ready • Paste link or share from any app") }
    var currentProcessId by remember { mutableStateOf<String?>(null) }
    val history = remember { mutableStateListOf<DownloadItem>() }

    fun startDownload(targetUrl: String) {
        val cleanUrl = DownloaderEngine.extractUrl(targetUrl) ?: targetUrl.trim()
        if (cleanUrl.isBlank() || isDownloading) {
            if (cleanUrl.isBlank()) {
                statusText = "Please enter a valid video URL"
            }
            return
        }

        val processId = UUID.randomUUID().toString()
        currentProcessId = processId
        isDownloading = true
        progress = 0f
        statusText = if (audioOnly) "Downloading best audio (MP3)..." else "Downloading highest quality video (MP4)..."

        scope.launch {
            val result = DownloaderEngine.download(
                context = context,
                url = cleanUrl,
                audioOnly = audioOnly,
                processId = processId
            ) { pct, eta, line ->
                progress = (pct / 100f).coerceIn(0f, 1f)
                val etaPart = if (eta > 0) " • ETA ${eta}s" else ""
                statusText = if (pct >= 0f) {
                    "Downloading ${pct.toInt()}%$etaPart"
                } else {
                    line.take(60).ifBlank { "Processing..." }
                }
            }

            isDownloading = false
            currentProcessId = null

            result.onSuccess { msg ->
                progress = 1f
                statusText = "Done! $msg"
                history.add(
                    0,
                    DownloadItem(
                        url = cleanUrl,
                        title = cleanUrl.removePrefix("https://").removePrefix("http://").take(48),
                        isAudioOnly = audioOnly,
                        status = "Completed"
                    )
                )
            }.onFailure { err ->
                progress = 0f
                statusText = "Error: ${err.message?.take(80) ?: "Download failed"}"
                history.add(
                    0,
                    DownloadItem(
                        url = cleanUrl,
                        title = cleanUrl.removePrefix("https://").removePrefix("http://").take(48),
                        isAudioOnly = audioOnly,
                        status = "Failed"
                    )
                )
            }
        }
    }

    // Auto-update yt-dlp once on app launch so YouTube downloads stay working
    LaunchedEffect(Unit) {
        statusText = "Checking for yt-dlp updates..."
        val res = DownloaderEngine.updateYtDlp(context)
        statusText = if (res.isSuccess) {
            "Ready • yt-dlp is up to date (${res.getOrNull()})"
        } else {
            "Ready • Paste link or share from any app"
        }
    }

    // Auto-start download when opened via Share menu
    LaunchedEffect(incomingSharedUrl) {
        if (!incomingSharedUrl.isNullOrBlank()) {
            urlText = incomingSharedUrl
            onConsumeSharedUrl()
            startDownload(incomingSharedUrl)
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                ),
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.DownloadForOffline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(28.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "OneClick Downloader",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Open Source • yt-dlp + FFmpeg",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                actions = {
                    IconButton(
                        enabled = !isDownloading,
                        onClick = {
                            scope.launch {
                                statusText = "Updating yt-dlp..."
                                val res = DownloaderEngine.updateYtDlp(context)
                                statusText = res.fold(
                                    onSuccess = { "yt-dlp updated ($it) • Ready!" },
                                    onFailure = { "Update failed: ${it.message?.take(60)}" }
                                )
                            }
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Update yt-dlp",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Mode selector: Highest Quality Video vs Audio Only MP3
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = !audioOnly,
                    onClick = { if (!isDownloading) audioOnly = false },
                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                    icon = {
                        Icon(Icons.Rounded.HighQuality, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                ) {
                    Text("Best Video (MP4)")
                }
                SegmentedButton(
                    selected = audioOnly,
                    onClick = { if (!isDownloading) audioOnly = true },
                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                    icon = {
                        Icon(Icons.Rounded.Audiotrack, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                ) {
                    Text("Audio Only (MP3)")
                }
            }

            // URL Input Card
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    OutlinedTextField(
                        value = urlText,
                        onValueChange = { urlText = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Paste video link") },
                        placeholder = { Text("https://...") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        trailingIcon = {
                            if (urlText.isNotEmpty()) {
                                IconButton(onClick = { urlText = "" }) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Clear")
                                }
                            } else {
                                IconButton(onClick = {
                                    val clip = clipboard.getText()?.text
                                    if (!clip.isNullOrBlank()) {
                                        urlText = DownloaderEngine.extractUrl(clip) ?: clip
                                    }
                                }) {
                                    Icon(Icons.Rounded.ContentPaste, contentDescription = "Paste")
                                }
                            }
                        }
                    )

                    Spacer(Modifier.height(14.dp))

                    if (isDownloading) {
                        Button(
                            onClick = {
                                currentProcessId?.let { DownloaderEngine.cancel(it) }
                                isDownloading = false
                                statusText = "Download cancelled"
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE53935)),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp)
                        ) {
                            Icon(Icons.Rounded.Stop, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Cancel Download", fontWeight = FontWeight.SemiBold)
                        }
                    } else {
                        Button(
                            onClick = { startDownload(urlText) },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp)
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = if (audioOnly) "Download MP3" else "Download Highest Quality",
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }

            // Progress & Status
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    AnimatedVisibility(visible = isDownloading || progress > 0f) {
                        Column {
                            Spacer(Modifier.height(10.dp))
                            LinearProgressIndicator(
                                progress = { progress },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp),
                                trackColor = MaterialTheme.colorScheme.surfaceVariant
                            )
                        }
                    }
                }
            }

            // Recent Downloads
            Text(
                text = "Recent Downloads",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp)
            )

            if (history.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(16.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Share any link to OneClick Downloader\nto auto-start downloading!",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(history) { item ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (item.isAudioOnly) Icons.Rounded.MusicNote else Icons.Rounded.Videocam,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.title,
                                        style = MaterialTheme.typography.bodyMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${if (item.isAudioOnly) "MP3 Audio" else "Best MP4 Video"} • ${item.status}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (item.status == "Completed") Color(0xFF4CAF50) else Color(0xFFEF5350)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
