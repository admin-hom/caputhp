package com.cutstudio.app

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.text.SpannableString
import android.text.style.ForegroundColorSpan
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Brightness
import androidx.media3.effect.Contrast
import androidx.media3.effect.HslAdjustment
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.RgbFilter
import androidx.media3.effect.TextOverlay
import androidx.media3.effect.TextureOverlay
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import androidx.media3.ui.PlayerView
import com.google.common.collect.ImmutableList
import kotlinx.coroutines.delay
import java.io.File
import java.io.FileInputStream

private val CcBlack = Color(0xFF000000)
private val CcSurface = Color(0xFF121214)
private val CcCard = Color(0xFF1C1C1E)
private val CcCyan = Color(0xFF00D2E5)
private val CcTextBar = Color(0xFF9A4E22)

enum class FilterPreset(val label: String, val tintPreview: Color) {
    NORMAL("Asli", Color.Transparent),
    LIGHT_CREAM("Light Cream", Color(0x36FFF0DE)),
    CLEAR("Clear", Color(0x18E8F7FF)),
    KODAK("Kodak", Color(0x2EFFC878)),
    BW("B&W", Color(0x66000000))
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(background = CcBlack, surface = CcSurface)) {
                CutStudioScreen()
            }
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
fun CutStudioScreen() {
    val context = LocalContext.current

    var videoUri by remember { mutableStateOf<Uri?>(null) }
    var isPlaying by remember { mutableStateOf(false) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var trimStartMs by remember { mutableLongStateOf(0L) }
    var trimEndMs by remember { mutableLongStateOf(0L) }

    var activeTab by remember { mutableStateOf("media") }
    var selectedFilter by remember { mutableStateOf(FilterPreset.NORMAL) }
    var overlayText by remember { mutableStateOf("") }
    var aspectLabel by remember { mutableStateOf("9:16") }

    var isExporting by remember { mutableStateOf(false) }
    var exportProgress by remember { mutableIntStateOf(0) }
    var statusMessage by remember { mutableStateOf<String?>(null) }

    val exoPlayer = remember {
        ExoPlayer.Builder(context).build().apply {
            repeatMode = ExoPlayer.REPEAT_MODE_ALL
        }
    }

    DisposableEffect(Unit) {
        onDispose { exoPlayer.release() }
    }

    // Track playback position smoothly
    LaunchedEffect(videoUri, isPlaying) {
        while (true) {
            if (videoUri != null) {
                if (exoPlayer.duration > 0 && durationMs != exoPlayer.duration) {
                    durationMs = exoPlayer.duration
                    if (trimEndMs == 0L || trimEndMs > durationMs) {
                        trimEndMs = durationMs
                    }
                }
                positionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
                isPlaying = exoPlayer.isPlaying
                if (trimEndMs > 0 && positionMs >= trimEndMs && exoPlayer.isPlaying) {
                    exoPlayer.seekTo(trimStartMs)
                }
            }
            delay(100)
        }
    }

    val pickVideoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            videoUri = uri
            durationMs = 0L
            trimStartMs = 0L
            trimEndMs = 0L
            exoPlayer.setMediaItem(MediaItem.fromUri(uri))
            exoPlayer.prepare()
            exoPlayer.playWhenReady = true
            activeTab = "trim"
            statusMessage = null
        }
    }

    fun startExport() {
        val uri = videoUri
        if (uri == null) {
            Toast.makeText(context, "Pilih video dulu bro!", Toast.LENGTH_SHORT).show()
            return
        }
        isExporting = true
        exportProgress = 0
        statusMessage = "Menyiapkan ekspor MP4..."

        val outFile = File(
            context.getExternalFilesDir(Environment.DIRECTORY_MOVIES),
            "CutStudio_${System.currentTimeMillis()}.mp4"
        )

        val clipConfig = MediaItem.ClippingConfiguration.Builder()
            .setStartPositionMs(trimStartMs)
            .setEndPositionMs(if (trimEndMs > trimStartMs) trimEndMs else durationMs)
            .build()

        val mediaItem = MediaItem.Builder()
            .setUri(uri)
            .setClippingConfiguration(clipConfig)
            .build()

        val videoEffects = mutableListOf<Effect>()
        when (selectedFilter) {
            FilterPreset.NORMAL -> Unit
            FilterPreset.LIGHT_CREAM -> {
                videoEffects += Brightness(0.10f)
                videoEffects += Contrast(-0.08f)
                videoEffects += HslAdjustment.Builder().adjustSaturation(-12f).build()
            }
            FilterPreset.CLEAR -> {
                videoEffects += Brightness(0.05f)
                videoEffects += Contrast(0.14f)
                videoEffects += HslAdjustment.Builder().adjustSaturation(18f).build()
            }
            FilterPreset.KODAK -> {
                videoEffects += Brightness(0.04f)
                videoEffects += Contrast(0.12f)
                videoEffects += HslAdjustment.Builder().adjustHue(-6f).adjustSaturation(10f).build()
            }
            FilterPreset.BW -> {
                videoEffects += RgbFilter.createGrayscaleFilter()
                videoEffects += Contrast(0.20f)
            }
        }

        if (overlayText.isNotBlank()) {
            val span = SpannableString(overlayText).apply {
                setSpan(ForegroundColorSpan(android.graphics.Color.WHITE), 0, length, 0)
            }
            val textOverlay: TextureOverlay = TextOverlay.createStaticTextOverlay(span)
            videoEffects += OverlayEffect(ImmutableList.of(textOverlay))
        }

        val editedItem = EditedMediaItem.Builder(mediaItem)
            .setEffects(Effects(ImmutableList.of(), videoEffects))
            .build()

        val transformer = Transformer.Builder(context)
            .setVideoMimeType(MimeTypes.VIDEO_H264)
            .addListener(object : Transformer.Listener {
                override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                    isExporting = false
                    exportProgress = 100
                    saveVideoToGallery(context, outFile)
                    statusMessage = "Berhasil disimpan ke Galeri (Movies/CutStudio)!"
                    Toast.makeText(context, "Video tersimpan di Galeri!", Toast.LENGTH_LONG).show()
                }

                override fun onError(
                    composition: Composition,
                    exportResult: ExportResult,
                    exportException: ExportException
                ) {
                    isExporting = false
                    statusMessage = "Gagal ekspor: ${exportException.message}"
                    Toast.makeText(context, "Ekspor gagal", Toast.LENGTH_SHORT).show()
                }
            })
            .build()

        transformer.start(editedItem, outFile.absolutePath)

        // Poll progress
        val holder = ProgressHolder()
        val handler = android.os.Handler(android.os.Looper.getMainLooper())
        val poll = object : Runnable {
            override fun run() {
                if (!isExporting) return
                val state = transformer.getProgress(holder)
                if (state != Transformer.PROGRESS_STATE_NOT_STARTED) {
                    exportProgress = holder.progress
                    statusMessage = "Mengekspor MP4... ${holder.progress}%"
                }
                handler.postDelayed(this, 250)
            }
        }
        handler.postDelayed(poll, 250)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CcBlack)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // 1. TOP BAR (CAPCUT STYLE)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(CcCyan),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.ContentCut, null, tint = CcBlack, modifier = Modifier.size(16.dp))
                }
                Spacer(Modifier.width(8.dp))
                Text("CutStudio", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Spacer(Modifier.width(8.dp))
                Text(
                    text = aspectLabel,
                    color = Color.White.copy(alpha = 0.85f),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(CcCard)
                        .clickable {
                            aspectLabel = when (aspectLabel) {
                                "9:16" -> "16:9"
                                "16:9" -> "1:1"
                                else -> "9:16"
                            }
                        }
                        .padding(horizontal = 7.dp, vertical = 3.dp)
                )
            }

            Button(
                onClick = { if (!isExporting) startExport() },
                colors = ButtonDefaults.buttonColors(containerColor = CcCyan, contentColor = CcBlack),
                shape = RoundedCornerShape(8.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                modifier = Modifier.height(32.dp)
            ) {
                Text(if (isExporting) "$exportProgress%" else "Ekspor", fontWeight = FontWeight.Bold, fontSize = 12.sp)
            }
        }

        // 2. PREVIEW STAGE (HARDWARE EXOPLAYER)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .background(CcBlack)
                .padding(horizontal = 12.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center
        ) {
            if (videoUri != null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF0A0A0A)),
                    contentAlignment = Alignment.Center
                ) {
                    AndroidView(
                        factory = { ctx ->
                            PlayerView(ctx).apply {
                                player = exoPlayer
                                useController = false
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                    // Lightweight visual filter tint preview
                    if (selectedFilter.tintPreview != Color.Transparent) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(selectedFilter.tintPreview)
                        )
                    }
                    // Text overlay preview
                    if (overlayText.isNotBlank()) {
                        Text(
                            text = overlayText,
                            color = Color.White,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 20.sp,
                            modifier = Modifier
                                .align(Alignment.Center)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color.Black.copy(alpha = 0.55f))
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
            } else {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .background(CcCard)
                        .clickable { pickVideoLauncher.launch("video/*") }
                        .padding(horizontal = 32.dp, vertical = 28.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .clip(CircleShape)
                            .background(CcCyan),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.Add, null, tint = CcBlack, modifier = Modifier.size(30.dp))
                    }
                    Spacer(Modifier.height(12.dp))
                    Text("Proyek Baru", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Spacer(Modifier.height(4.dp))
                    Text("Pilih video dari galeri (100% offline)", color = Color.Gray, fontSize = 12.sp)
                }
            }
        }

        // Export status bar if active
        if (statusMessage != null) {
            Text(
                text = statusMessage!!,
                color = CcCyan,
                fontSize = 11.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(CcSurface)
                    .padding(horizontal = 14.dp, vertical = 6.dp)
            )
        }

        // 3. TRANSPORT STRIP
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(42.dp)
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = {
                        if (videoUri != null) {
                            if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                        }
                    },
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        null,
                        tint = Color.White,
                        modifier = Modifier.size(24.dp)
                    )
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    "${formatMs(positionMs)} / ${formatMs(durationMs)}",
                    color = Color.White.copy(alpha = 0.85f),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
            }

            IconButton(onClick = { pickVideoLauncher.launch("video/*") }) {
                Icon(Icons.Default.VideoLibrary, null, tint = Color.White, modifier = Modifier.size(20.dp))
            }
        }

        // 4. CONTEXTUAL DRAWER (CAPCUT STYLE)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(CcSurface)
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            when (activeTab) {
                "trim" -> {
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Potong (Trim)", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            Text(
                                "${formatMs(trimStartMs)} – ${formatMs(trimEndMs)}",
                                color = CcCyan,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        if (durationMs > 0) {
                            RangeSlider(
                                value = trimStartMs.toFloat()..trimEndMs.coerceAtLeast(trimStartMs + 500L).coerceAtMost(durationMs).toFloat(),
                                onValueChange = { range ->
                                    trimStartMs = range.start.toLong()
                                    trimEndMs = range.endInclusive.toLong()
                                    exoPlayer.seekTo(trimStartMs)
                                },
                                valueRange = 0f..durationMs.toFloat(),
                                colors = SliderDefaults.colors(
                                    thumbColor = Color.White,
                                    activeTrackColor = CcCyan,
                                    inactiveTrackColor = Color.DarkGray
                                )
                            )
                        } else {
                            Text("Pilih video terlebih dahulu untuk trim.", color = Color.Gray, fontSize = 11.sp, modifier = Modifier.padding(top = 6.dp))
                        }
                    }
                }
                "filter" -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterPreset.entries.forEach { preset ->
                            val selected = selectedFilter == preset
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (selected) CcCyan.copy(alpha = 0.22f) else CcCard)
                                    .border(
                                        1.dp,
                                        if (selected) CcCyan else Color.White.copy(alpha = 0.12f),
                                        RoundedCornerShape(10.dp)
                                    )
                                    .clickable { selectedFilter = preset }
                                    .padding(horizontal = 14.dp, vertical = 10.dp)
                            ) {
                                Text(preset.label, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
                "text" -> {
                    OutlinedTextField(
                        value = overlayText,
                        onValueChange = { overlayText = it },
                        placeholder = { Text("Tulis teks / judul di video...", fontSize = 12.sp) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = CcTextBar,
                            unfocusedBorderColor = Color.DarkGray,
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White
                        )
                    )
                }
                else -> {
                    Button(
                        onClick = { pickVideoLauncher.launch("video/*") },
                        colors = ButtonDefaults.buttonColors(containerColor = CcCard, contentColor = Color.White),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.AddPhotoAlternate, null, tint = CcCyan, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Pilih / Ganti Video dari Galeri", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        // 5. BOTTOM ICON TOOLBAR (CAPCUT MONOCHROME)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(62.dp)
                .background(CcBlack),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            ToolItem(Icons.Default.VideoLibrary, "Media", activeTab == "media") { activeTab = "media" }
            ToolItem(Icons.Default.ContentCut, "Trim", activeTab == "trim") { activeTab = "trim" }
            ToolItem(Icons.Default.AutoAwesome, "Filter", activeTab == "filter") { activeTab = "filter" }
            ToolItem(Icons.Default.Title, "Teks", activeTab == "text") { activeTab = "text" }
        }
    }
}

@Composable
fun ToolItem(icon: ImageVector, label: String, active: Boolean, onClick: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 6.dp)
    ) {
        Icon(icon, label, tint = if (active) CcCyan else Color.White, modifier = Modifier.size(20.dp))
        Spacer(Modifier.height(3.dp))
        Text(label, color = if (active) CcCyan else Color.White.copy(alpha = 0.85f), fontSize = 10.sp)
    }
}

private fun formatMs(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val m = totalSec / 60
    val s = totalSec % 60
    return "%02d:%02d".format(m, s)
}

private fun saveVideoToGallery(context: Context, file: File) {
    if (!file.exists()) return
    val values = ContentValues().apply {
        put(MediaStore.Video.Media.DISPLAY_NAME, file.name)
        put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/CutStudio")
        }
    }
    val resolver = context.contentResolver
    val targetUri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values) ?: return
    resolver.openOutputStream(targetUri)?.use { out ->
        FileInputStream(file).use { input -> input.copyTo(out) }
    }
}
