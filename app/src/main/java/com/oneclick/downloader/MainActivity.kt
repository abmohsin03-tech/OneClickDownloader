package com.oneclick.downloader

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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

private val AccentStart = Color(0xFF7C4DFF)
private val AccentEnd = Color(0xFF00D4FF)
private val SurfaceBg = Color(0xFF0A0B10)
private val CardBg = Color(0xFF141622)
private val CardBorder = Color(0xFF23273A)
private val SubtleText = Color(0xFF9AA3B8)

@Composable
private fun OneClickTheme(content: @Composable () -> Unit) {
    val colorScheme = darkColorScheme(
        primary = AccentStart,
        onPrimary = Color.White,
        secondary = AccentEnd,
        background = SurfaceBg,
        surface = CardBg,
        surfaceVariant = Color(0xFF1E2235),
        onBackground = Color(0xFFF5F7FF),
        onSurface = Color(0xFFF5F7FF),
        onSurfaceVariant = SubtleText
    )
    MaterialTheme(colorScheme = colorScheme, content = content)
}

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
    var isUpdating by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var statusText by remember { mutableStateOf("Ready • Paste a link or share from any app") }
    var currentProcessId by remember { mutableStateOf<String?>(null) }
    val history = remember { mutableStateListOf<DownloadItem>() }

    fun startDownload(targetUrl: String) {
        val cleanUrl = DownloaderEngine.extractUrl(targetUrl) ?: targetUrl.trim()
        if (cleanUrl.isBlank() || isDownloading) {
            if (cleanUrl.isBlank()) {
                statusText = "Please paste a valid video URL"
            }
            return
        }

        val processId = UUID.randomUUID().toString()
        currentProcessId = processId
        isDownloading = true
        progress = 0f
        statusText = if (audioOnly) "Preparing best MP3 audio..." else "Preparing highest quality MP4..."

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
                    line.take(64).ifBlank { "Processing..." }
                }
            }

            isDownloading = false
            currentProcessId = null

            result.onSuccess { msg ->
                progress = 1f
                statusText = "Saved! $msg"
                history.add(
                    0,
                    DownloadItem(
                        url = cleanUrl,
                        title = cleanUrl.removePrefix("https://").removePrefix("http://").take(46),
                        isAudioOnly = audioOnly,
                        status = "Completed"
                    )
                )
            }.onFailure { err ->
                progress = 0f
                statusText = err.message?.take(110) ?: "Download failed"
                history.add(
                    0,
                    DownloadItem(
                        url = cleanUrl,
                        title = cleanUrl.removePrefix("https://").removePrefix("http://").take(46),
                        isAudioOnly = audioOnly,
                        status = "Failed"
                    )
                )
            }
        }
    }

    // Auto-update yt-dlp once on app launch so YouTube downloads stay working
    LaunchedEffect(Unit) {
        isUpdating = true
        statusText = "Checking yt-dlp updates..."
        val res = DownloaderEngine.updateYtDlp(context)
        isUpdating = false
        statusText = if (res.isSuccess) {
            "Ready • Engine up to date"
        } else {
            "Ready • Paste a link or share from any app"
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
        containerColor = SurfaceBg
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Modern Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            Brush.linearGradient(
                                colors = listOf(AccentStart, AccentEnd)
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ArrowDownward,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(26.dp)
                    )
                }

                Spacer(Modifier.width(14.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "OneClick",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = (-0.5).sp
                    )
                    Text(
                        text = "Best quality in one tap",
                        style = MaterialTheme.typography.labelMedium,
                        color = SubtleText
                    )
                }

                // Update engine button
                Surface(
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable(enabled = !isDownloading && !isUpdating) {
                            scope.launch {
                                isUpdating = true
                                statusText = "Updating yt-dlp engine..."
                                val res = DownloaderEngine.updateYtDlp(context)
                                isUpdating = false
                                statusText = res.fold(
                                    onSuccess = { "Engine updated ($it) • Ready!" },
                                    onFailure = { "Update failed: ${it.message?.take(60)}" }
                                )
                            }
                        },
                    color = CardBg,
                    shape = CircleShape
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .border(1.dp, CardBorder, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isUpdating) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = AccentEnd
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Sync,
                                contentDescription = "Update yt-dlp",
                                tint = Color(0xFFD5DBEA),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }

            // Sleek Pill Mode Toggle (Best Video MP4 vs Audio Only MP3)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(CardBg)
                    .border(1.dp, CardBorder, RoundedCornerShape(16.dp))
                    .padding(5.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ModePill(
                    modifier = Modifier.weight(1f),
                    label = "Best Video",
                    subLabel = "MP4",
                    icon = Icons.Rounded.HighQuality,
                    selected = !audioOnly,
                    enabled = !isDownloading,
                    onClick = { audioOnly = false }
                )
                ModePill(
                    modifier = Modifier.weight(1f),
                    label = "Audio Only",
                    subLabel = "MP3",
                    icon = Icons.Rounded.MusicNote,
                    selected = audioOnly,
                    enabled = !isDownloading,
                    onClick = { audioOnly = true }
                )
            }

            // Main URL Input & One-Click Action Card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(CardBg)
                    .border(1.dp, CardBorder, RoundedCornerShape(22.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                OutlinedTextField(
                    value = urlText,
                    onValueChange = { urlText = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("Paste YouTube, Reels, or any video link...", color = SubtleText) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AccentStart,
                        unfocusedBorderColor = CardBorder,
                        focusedContainerColor = Color(0xFF0E101A),
                        unfocusedContainerColor = Color(0xFF0E101A)
                    ),
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Link,
                            contentDescription = null,
                            tint = if (urlText.isNotEmpty()) AccentEnd else SubtleText
                        )
                    },
                    trailingIcon = {
                        if (urlText.isNotEmpty()) {
                            IconButton(onClick = { urlText = "" }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Clear", tint = SubtleText)
                            }
                        } else {
                            IconButton(onClick = {
                                val clip = clipboard.getText()?.text
                                if (!clip.isNullOrBlank()) {
                                    urlText = DownloaderEngine.extractUrl(clip) ?: clip
                                }
                            }) {
                                Icon(Icons.Rounded.ContentPaste, contentDescription = "Paste", tint = AccentEnd)
                            }
                        }
                    }
                )

                if (isDownloading) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color(0xFFEF4444))
                            .clickable {
                                currentProcessId?.let { DownloaderEngine.cancel(it) }
                                isDownloading = false
                                statusText = "Download cancelled"
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Stop, contentDescription = null, tint = Color.White)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Cancel Download",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp
                            )
                        }
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(
                                Brush.horizontalGradient(
                                    colors = if (audioOnly) {
                                        listOf(Color(0xFF00B4D8), Color(0xFF7C4DFF))
                                    } else {
                                        listOf(AccentStart, Color(0xFF9C4DFF))
                                    }
                                )
                            )
                            .clickable { startDownload(urlText) },
                        contentAlignment = Alignment.Center
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.Download,
                                contentDescription = null,
                                tint = Color.White
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = if (audioOnly) "Download Best MP3" else "Download Highest Quality",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp
                            )
                        }
                    }
                }
            }

            // Live Status & Progress Card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(CardBg)
                    .border(1.dp, CardBorder, RoundedCornerShape(18.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(
                                    when {
                                        isDownloading -> AccentEnd
                                        statusText.startsWith("Saved") -> Color(0xFF22C55E)
                                        statusText.contains("ERROR", ignoreCase = true) ||
                                            statusText.contains("failed", ignoreCase = true) -> Color(0xFFEF4444)
                                        else -> AccentStart
                                    }
                                )
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = statusText,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFE4E8F5),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    if (isDownloading && progress > 0f) {
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "${(progress * 100).toInt()}%",
                            style = MaterialTheme.typography.labelLarge,
                            color = AccentEnd,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                AnimatedVisibility(visible = isDownloading || progress > 0f) {
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(7.dp)
                            .clip(RoundedCornerShape(99.dp)),
                        color = AccentEnd,
                        trackColor = Color(0xFF1F2335)
                    )
                }
            }

            // Recent Downloads Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Recent Downloads",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFFD5DBEA)
                )
                if (history.isNotEmpty()) {
                    Text(
                        text = "${history.size} items",
                        style = MaterialTheme.typography.labelSmall,
                        color = SubtleText
                    )
                }
            }

            if (history.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .clip(RoundedCornerShape(20.dp))
                        .background(CardBg)
                        .border(1.dp, CardBorder, RoundedCornerShape(20.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(24.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Share,
                            contentDescription = null,
                            tint = AccentStart.copy(alpha = 0.7f),
                            modifier = Modifier.size(30.dp)
                        )
                        Text(
                            text = "Share any link to OneClick\nto auto-start downloading",
                            style = MaterialTheme.typography.bodySmall,
                            color = SubtleText,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(history) { item ->
                        val isOk = item.status == "Completed"
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(CardBg)
                                .border(1.dp, CardBorder, RoundedCornerShape(16.dp))
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(
                                        if (item.isAudioOnly) Color(0x2200D4FF) else Color(0x227C4DFF)
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (item.isAudioOnly) Icons.Rounded.MusicNote else Icons.Rounded.Videocam,
                                    contentDescription = null,
                                    tint = if (item.isAudioOnly) AccentEnd else AccentStart,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.title,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = if (item.isAudioOnly) "MP3 Audio" else "Best MP4 Video",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SubtleText
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(99.dp))
                                    .background(
                                        if (isOk) Color(0x2222C55E) else Color(0x22EF4444)
                                    )
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = item.status,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (isOk) Color(0xFF4ADE80) else Color(0xFFF87171)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ModePill(
    modifier: Modifier = Modifier,
    label: String,
    subLabel: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val bgBrush = if (selected) {
        Brush.horizontalGradient(listOf(AccentStart, Color(0xFF5B3FE4)))
    } else {
        Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent))
    }

    Row(
        modifier = modifier
            .height(46.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(bgBrush)
            .clickable(enabled = enabled, onClick = onClick),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (selected) Color.White else SubtleText,
            modifier = Modifier.size(18.dp)
        )
        Spacer(Modifier.width(7.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) Color.White else SubtleText
        )
        Spacer(Modifier.width(5.dp))
        Text(
            text = subLabel,
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) Color.White.copy(alpha = 0.8f) else SubtleText.copy(alpha = 0.6f)
        )
    }
}
