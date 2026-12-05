package com.example.ui.screens

import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.media.MediaPlayer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.widget.MediaController
import android.widget.VideoView
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Hexagon
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import coil.compose.AsyncImage
import com.example.data.model.FileCategory
import com.example.ui.FileNodeViewModel
import com.example.ui.components.FileNodeAnimatedChip
import com.example.ui.components.NineDotLoadingIndicator
import com.example.ui.components.pressScale
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalFileNodePalette
import com.example.ui.theme.LocalMotionConfig
import com.example.util.FormatUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream

enum class ViewerMode {
    AUTO,
    TEXT_EDIT,
    HEX,
    INSPECTOR,
}

@Composable
fun UniversalViewerScreen(
    filePath: String,
    initialMode: ViewerMode = ViewerMode.AUTO,
    viewModel: FileNodeViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalFileNodePalette.current
    val motion = LocalMotionConfig.current
    val haptic = LocalHapticFeedback.current
    val context = LocalContext.current
    val file = remember(filePath) { File(filePath) }
    val isVaultPreview = remember(filePath) { filePath.contains("vault_preview") || filePath.contains(".filenode_vault") }
    val ext = remember(filePath) { file.extension.lowercase() }
    val category = remember(filePath) { com.example.data.engine.StorageAndFileEngine.categorizeExtension(ext, file.isDirectory) }

    val siblingImages = remember(filePath, category, isVaultPreview) {
        if (category == FileCategory.IMAGES && !isVaultPreview) {
            val siblings = file.parentFile?.listFiles()
                ?.filter {
                    it.isFile && !it.isHidden && !it.name.startsWith(".") &&
                        com.example.data.engine.StorageAndFileEngine.categorizeExtension(it.extension.lowercase(), false) == FileCategory.IMAGES
                }
                ?.sortedBy { it.name.lowercase() }
                .orEmpty()
            if (siblings.any { it.absolutePath == file.absolutePath }) siblings else listOf(file)
        } else {
            listOf(file)
        }
    }
    val initialImagePage = remember(siblingImages, file.absolutePath) {
        siblingImages.indexOfFirst { it.absolutePath == file.absolutePath }.coerceAtLeast(0)
    }
    val imagePagerState = rememberPagerState(initialPage = initialImagePage) { siblingImages.size }
    val activeFile = remember(siblingImages, imagePagerState.currentPage, file) {
        if (category == FileCategory.IMAGES && siblingImages.isNotEmpty()) {
            siblingImages.getOrElse(imagePagerState.currentPage) { file }
        } else {
            file
        }
    }

    DisposableEffect(filePath) {
        onDispose {
            if (isVaultPreview && file.exists()) {
                runCatching { file.delete() }
            }
        }
    }

    var mode by remember { mutableStateOf(initialMode) }
    var textContent by remember { mutableStateOf("") }
    var isEditing by remember { mutableStateOf(initialMode == ViewerMode.TEXT_EDIT) }
    var hexLines by remember { mutableStateOf<List<String>>(emptyList()) }
    var checksums by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var showInfoDialog by remember { mutableStateOf(false) }

    LaunchedEffect(filePath, mode) {
        if (!file.exists() || !file.isFile) return@LaunchedEffect
        withContext(Dispatchers.IO) {
            if (mode == ViewerMode.HEX || (mode == ViewerMode.AUTO && category == FileCategory.ALL && ext !in setOf("pdf", "apk"))) {
                val bytes = ByteArray(minOf(file.length(), 32 * 1024L).toInt())
                FileInputStream(file).use { it.read(bytes) }
                val lines = mutableListOf<String>()
                var offset = 0
                while (offset < bytes.size) {
                    val slice = bytes.sliceArray(offset until minOf(offset + 16, bytes.size))
                    val hexPart = slice.joinToString(" ") { "%02X".format(it) }.padEnd(47, ' ')
                    val asciiPart = slice.map { b -> if (b in 32..126) b.toInt().toChar() else '.' }.joinToString("")
                    lines.add(String.format("%06X  %s  %s", offset, hexPart, asciiPart))
                    offset += 16
                }
                hexLines = lines
            }
            if (category == FileCategory.DOCUMENTS && ext != "pdf" || mode == ViewerMode.TEXT_EDIT) {
                if (file.length() < 1024 * 1024) {
                    textContent = runCatching { file.readText() }.getOrDefault("[Binary or unreadable text]")
                } else {
                    textContent = "[File too large for full inline text editor (${FormatUtils.formatBytes(file.length())})]"
                }
            }
            checksums = viewModel.fileEngine.computeChecksums(filePath).getOrDefault(emptyMap())
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(palette.primaryBg)
    ) {
        // Minimal Top Navigation
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = {
                    if (motion.hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onBack()
                },
                modifier = Modifier.pressScale(),
            ) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back", tint = palette.primaryText)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = activeFile.name,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = palette.primaryText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val countBadge = if (category == FileCategory.IMAGES && siblingImages.size > 1) {
                    "${imagePagerState.currentPage + 1}/${siblingImages.size} · "
                } else ""
                Text(
                    text = "$countBadge${FormatUtils.formatBytes(activeFile.length())} · ${FormatUtils.formatFullDateTime(activeFile.lastModified())}",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.secondaryText,
                )
            }
            IconButton(
                onClick = {
                    if (motion.hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    mode = if (mode == ViewerMode.HEX) ViewerMode.AUTO else ViewerMode.HEX
                },
                modifier = Modifier.pressScale(),
            ) {
                Icon(Icons.Outlined.Hexagon, "Hex View", tint = if (mode == ViewerMode.HEX) palette.accent else palette.primaryText)
            }
            if (category == FileCategory.DOCUMENTS && ext != "pdf") {
                IconButton(
                    onClick = {
                        if (motion.hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        if (isEditing) {
                            runCatching { file.writeText(textContent) }
                                .onSuccess { viewModel.showMessage("Saved ${file.name}") }
                                .onFailure { viewModel.showMessage("Save failed: ${it.message}") }
                        }
                        isEditing = !isEditing
                        mode = ViewerMode.TEXT_EDIT
                    },
                    modifier = Modifier.pressScale(),
                ) {
                    Icon(if (isEditing) Icons.Outlined.Save else Icons.Outlined.Edit, "Edit/Save", tint = if (isEditing) palette.accent else palette.primaryText)
                }
            }
            IconButton(
                onClick = {
                    if (motion.hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    showInfoDialog = true
                },
                modifier = Modifier.pressScale(),
            ) {
                Icon(Icons.Outlined.Info, "Inspector", tint = palette.primaryText)
            }
            if (!isVaultPreview) {
                IconButton(
                    onClick = {
                        if (motion.hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        viewModel.launchIntentSafely(viewModel.fileEngine.buildShareIntent(listOf(activeFile.absolutePath)))
                    },
                    modifier = Modifier.pressScale(),
                ) {
                    Icon(Icons.Outlined.Share, "Share", tint = palette.primaryText)
                }
            }
        }

        // Mode Switch Chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FileNodeAnimatedChip(label = "Preview", selected = mode == ViewerMode.AUTO, onClick = { mode = ViewerMode.AUTO; isEditing = false })
            FileNodeAnimatedChip(label = "Text", selected = mode == ViewerMode.TEXT_EDIT, onClick = { mode = ViewerMode.TEXT_EDIT })
            FileNodeAnimatedChip(label = "Hex", selected = mode == ViewerMode.HEX, onClick = { mode = ViewerMode.HEX })
            FileNodeAnimatedChip(label = "Inspector", selected = mode == ViewerMode.INSPECTOR, onClick = { mode = ViewerMode.INSPECTOR })
        }

        AnimatedContent(
            targetState = Triple(mode, isEditing, category),
            transitionSpec = {
                if (motion.effectivelyReduced) {
                    fadeIn(snap()) togetherWith fadeOut(snap())
                } else {
                    fadeIn(motion.fastTween(180)) togetherWith fadeOut(motion.fastTween(140))
                }
            },
            modifier = Modifier.weight(1f).fillMaxWidth(),
            label = "viewerContentMode",
        ) { (activeMode, editingState, activeCategory) ->
            when {
                activeMode == ViewerMode.INSPECTOR -> {
                    FileInspectorContent(file = activeFile, checksums = checksums)
                }
                activeMode == ViewerMode.HEX -> {
                    if (hexLines.isEmpty() && file.exists() && file.length() > 0L) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            NineDotLoadingIndicator(size = 28.dp, label = "Reading hex bytes...")
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
                            contentPadding = PaddingValues(vertical = 12.dp),
                        ) {
                            itemsIndexed(hexLines) { _, line ->
                                Text(
                                    text = line,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.primaryText,
                                )
                            }
                        }
                    }
                }
                activeMode == ViewerMode.TEXT_EDIT || (activeCategory == FileCategory.DOCUMENTS && ext != "pdf") -> {
                    if (editingState) {
                        OutlinedTextField(
                            value = textContent,
                            onValueChange = { textContent = it },
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(16.dp),
                            textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                        )
                    } else {
                        val lines = remember(textContent) { textContent.lines() }
                        LazyColumn(
                            modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
                            contentPadding = PaddingValues(vertical = 12.dp),
                        ) {
                            itemsIndexed(lines) { idx, line ->
                                Row {
                                    Text(
                                        text = "${idx + 1}".padStart(4, ' '),
                                        fontFamily = JetBrainsMonoFontFamily,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = palette.secondaryText,
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Text(
                                        text = line,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = palette.primaryText,
                                    )
                                }
                            }
                        }
                    }
                }
                activeCategory == FileCategory.IMAGES -> {
                    var currentZoom by remember(imagePagerState.currentPage) { mutableFloatStateOf(1f) }
                    HorizontalPager(
                        state = imagePagerState,
                        userScrollEnabled = currentZoom <= 1.04f,
                        modifier = Modifier.fillMaxSize(),
                    ) { page ->
                        val pageFile = siblingImages[page]
                        var targetScale by remember(page) { mutableFloatStateOf(1f) }
                        var offset by remember(page) { mutableStateOf(Offset.Zero) }
                        val animatedScale by animateFloatAsState(
                            targetValue = targetScale,
                            animationSpec = LocalMotionConfig.current.precisionSpring(),
                            label = "imageZoom",
                        )
                        LaunchedEffect(targetScale, imagePagerState.currentPage) {
                            if (imagePagerState.currentPage == page) {
                                currentZoom = targetScale
                            }
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .pointerInput(page) {
                                    detectTapGestures(
                                        onDoubleTap = {
                                            if (targetScale > 1.05f) {
                                                targetScale = 1f
                                                offset = Offset.Zero
                                            } else {
                                                targetScale = 2.4f
                                            }
                                        }
                                    )
                                }
                                .pointerInput(page) {
                                    awaitEachGesture {
                                        awaitFirstDown(requireUnconsumed = false)
                                        do {
                                            val event = awaitPointerEvent()
                                            val pointerCount = event.changes.count { it.pressed }
                                            if (pointerCount >= 2 || targetScale > 1.04f) {
                                                val zoom = event.calculateZoom()
                                                val pan = event.calculatePan()
                                                val nextScale = (targetScale * zoom).coerceIn(1f, 5f)
                                                targetScale = nextScale
                                                offset = if (nextScale > 1.04f) offset + pan else Offset.Zero
                                                event.changes.forEach { it.consume() }
                                            }
                                        } while (event.changes.any { it.pressed })
                                    }
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            AsyncImage(
                                model = pageFile,
                                contentDescription = pageFile.name,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer(
                                        scaleX = animatedScale,
                                        scaleY = animatedScale,
                                        translationX = offset.x,
                                        translationY = offset.y,
                                    ),
                            )
                        }
                    }
                }
                activeCategory == FileCategory.VIDEOS -> {
                    AndroidView(
                        factory = { ctx ->
                            VideoView(ctx).apply {
                                val controller = MediaController(ctx)
                                controller.setAnchorView(this)
                                setMediaController(controller)
                                setVideoURI(Uri.fromFile(file))
                                start()
                            }
                        },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                activeCategory == FileCategory.AUDIO -> {
                    AudioPlayerPane(file = file)
                }
                ext == "pdf" -> {
                    PdfViewerPane(file = file)
                }
                activeCategory == FileCategory.APK -> {
                    ApkInfoPane(file = file)
                }
                else -> {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(24.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text("Binary File (${ext.uppercase().ifEmpty { "RAW" }})", style = MaterialTheme.typography.titleMedium, color = palette.primaryText)
                        Spacer(modifier = Modifier.height(6.dp))
                        Text("Switch to Hex or Inspector above, or open externally.", style = MaterialTheme.typography.bodySmall, color = palette.secondaryText)
                        Spacer(modifier = Modifier.height(14.dp))
                        Button(
                            onClick = {
                                if (motion.hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                viewModel.launchIntentSafely(viewModel.fileEngine.buildOpenWithIntent(filePath))
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = palette.darkSurface, contentColor = palette.onDarkSurface),
                            modifier = Modifier.pressScale(),
                        ) {
                            Icon(Icons.Outlined.OpenInNew, null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Open With")
                        }
                    }
                }
            }
        }
    }

    if (showInfoDialog) {
        AlertDialog(
            onDismissRequest = { showInfoDialog = false },
            title = { Text("File Properties") },
            text = {
                FileInspectorContent(file = file, checksums = checksums)
            },
            confirmButton = {
                TextButton(onClick = { showInfoDialog = false }) { Text("Close") }
            },
        )
    }
}

@Composable
private fun FileInspectorContent(file: File, checksums: Map<String, String>) {
    val palette = LocalFileNodePalette.current
    LazyColumn(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
        contentPadding = PaddingValues(vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        val rows = listOf(
            "Name" to file.name,
            "Path" to file.absolutePath,
            "Size" to "${FormatUtils.formatBytes(file.length())} (${file.length()} bytes)",
            "Type" to if (file.isDirectory) "Directory" else file.extension.uppercase().ifEmpty { "Unknown" },
            "Modified" to FormatUtils.formatFullDateTime(file.lastModified()),
            "Permissions" to buildString {
                append(if (file.canRead()) "r" else "-")
                append(if (file.canWrite()) "w" else "-")
                append(if (file.canExecute()) "x" else "-")
            },
            "Hidden" to if (file.isHidden || file.name.startsWith(".")) "Yes" else "No",
        )
        itemsIndexed(rows) { _, (label, value) ->
            Column {
                Text(label.uppercase(), style = MaterialTheme.typography.labelSmall, color = palette.secondaryText)
                Text(value, style = MaterialTheme.typography.bodyMedium, color = palette.primaryText)
                HorizontalDivider(color = palette.divider, modifier = Modifier.padding(top = 6.dp))
            }
        }
        if (checksums.isNotEmpty()) {
            item {
                Text("CHECKSUMS", style = MaterialTheme.typography.labelMedium, color = palette.accent)
            }
            checksums.forEach { (algo, hash) ->
                item {
                    Column {
                        Text(algo, style = MaterialTheme.typography.labelSmall, color = palette.secondaryText)
                        Text(hash, fontFamily = JetBrainsMonoFontFamily, style = MaterialTheme.typography.bodySmall, color = palette.primaryText)
                    }
                }
            }
        }
    }
}

@Composable
private fun AudioPlayerPane(file: File) {
    val palette = LocalFileNodePalette.current
    val motion = LocalMotionConfig.current
    val haptic = LocalHapticFeedback.current
    var isPlaying by remember { mutableStateOf(false) }
    var progressMs by remember { mutableIntStateOf(0) }
    var durationMs by remember { mutableIntStateOf(1) }

    val player = remember(file.absolutePath) {
        MediaPlayer().apply {
            runCatching {
                setDataSource(file.absolutePath)
                prepare()
            }
        }
    }

    DisposableEffect(player) {
        durationMs = player.duration.coerceAtLeast(1)
        onDispose {
            runCatching {
                if (player.isPlaying) player.stop()
                player.release()
            }
        }
    }

    LaunchedEffect(isPlaying) {
        while (isPlaying) {
            progressMs = runCatching { player.currentPosition }.getOrDefault(0)
            if (!player.isPlaying) isPlaying = false
            delay(300L)
        }
    }

    val wavePhase = if (isPlaying && !motion.effectivelyReduced) {
        val inf = rememberInfiniteTransition(label = "audioWave")
        val p by inf.animateFloat(
            initialValue = 0f,
            targetValue = (2f * kotlin.math.PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = motion.duration(1100).coerceAtLeast(450), easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "audioWavePhase",
        )
        p
    } else {
        0f
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(28.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Surface(color = palette.darkSurface, shape = RoundedCornerShape(24.dp), modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(file.name, style = MaterialTheme.typography.titleMedium, color = palette.onDarkSurface)
                Spacer(modifier = Modifier.height(14.dp))
                Canvas(modifier = Modifier.fillMaxWidth().height(26.dp)) {
                    val cols = 18
                    val step = size.width / cols
                    val midY = size.height / 2f
                    val maxDots = 3
                    for (c in 0 until cols) {
                        val amp = if (isPlaying && !motion.effectivelyReduced) {
                            (0.35f + 0.65f * kotlin.math.abs(kotlin.math.sin(wavePhase + c * 0.55f)))
                        } else {
                            0.25f + (c % 3) * 0.15f
                        }
                        val activeDots = (amp * maxDots).toInt().coerceIn(1, maxDots)
                        for (r in 0 until activeDots) {
                            val offset = (r - (activeDots - 1) / 2f) * 5.dp.toPx()
                            drawCircle(
                                color = if (r == 0) palette.accent else palette.onDarkSurface.copy(alpha = 0.7f),
                                radius = 1.8.dp.toPx(),
                                center = Offset(step * (c + 0.5f), midY + offset),
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                Slider(
                    value = progressMs.toFloat() / durationMs.toFloat(),
                    onValueChange = { frac ->
                        val pos = (frac * durationMs).toInt()
                        progressMs = pos
                        runCatching { player.seekTo(pos) }
                    },
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("${progressMs / 1000}s", style = MaterialTheme.typography.bodySmall, color = palette.onDarkSurfaceSecondary)
                    Text("${durationMs / 1000}s", style = MaterialTheme.typography.bodySmall, color = palette.onDarkSurfaceSecondary)
                }
                Spacer(modifier = Modifier.height(12.dp))
                IconButton(
                    onClick = {
                        if (motion.hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        if (player.isPlaying) {
                            player.pause()
                            isPlaying = false
                        } else {
                            player.start()
                            isPlaying = true
                        }
                    },
                    modifier = Modifier.size(56.dp).pressScale(pressedScale = 0.92f),
                ) {
                    Crossfade(
                        targetState = isPlaying,
                        animationSpec = if (motion.effectivelyReduced) snap() else motion.fastTween(140),
                        label = "audioPlayIcon",
                    ) { playing ->
                        Icon(
                            if (playing) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                            "Play/Pause",
                            tint = palette.accent,
                            modifier = Modifier.size(36.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PdfViewerPane(file: File) {
    val palette = LocalFileNodePalette.current
    val motion = LocalMotionConfig.current
    var pages by remember { mutableStateOf<List<Bitmap>>(emptyList()) }
    var isRendering by remember { mutableStateOf(true) }
    LaunchedEffect(file.absolutePath) {
        isRendering = true
        withContext(Dispatchers.IO) {
            runCatching {
                val pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
                val renderer = PdfRenderer(pfd)
                val list = mutableListOf<Bitmap>()
                val count = renderer.pageCount.coerceAtMost(20)
                for (i in 0 until count) {
                    val page = renderer.openPage(i)
                    val bmp = Bitmap.createBitmap(page.width.coerceAtLeast(1), page.height.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
                    page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    page.close()
                    list.add(bmp)
                }
                renderer.close()
                pfd.close()
                pages = list
            }
        }
        isRendering = false
    }
    Crossfade(
        targetState = isRendering,
        animationSpec = if (motion.effectivelyReduced) snap() else motion.fastTween(180),
        label = "pdfRenderCrossfade",
    ) { rendering ->
        if (rendering) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                NineDotLoadingIndicator(size = 28.dp, label = "Rendering PDF pages...")
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                itemsIndexed(pages) { idx, bmp ->
                    Surface(color = palette.elevatedCardBg, shape = RoundedCornerShape(12.dp)) {
                        Column(modifier = Modifier.padding(8.dp)) {
                            Text("Page ${idx + 1}", style = MaterialTheme.typography.labelSmall, color = palette.secondaryText)
                            Spacer(modifier = Modifier.height(4.dp))
                            Image(bitmap = bmp.asImageBitmap(), contentDescription = "PDF Page ${idx + 1}", modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ApkInfoPane(file: File) {
    val context = LocalContext.current
    val palette = LocalFileNodePalette.current
    val info = remember(file.absolutePath) {
        runCatching {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageArchiveInfo(file.absolutePath, PackageManager.GET_PERMISSIONS)
        }.getOrNull()
    }
    Column(modifier = Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("APK Package Inspector", style = MaterialTheme.typography.titleLarge, color = palette.primaryText)
        Text("Package: ${info?.packageName ?: "Unable to parse"}", color = palette.primaryText)
        Text("Version: ${info?.versionName ?: "-"}", color = palette.secondaryText)
        val perms = info?.requestedPermissions?.toList() ?: emptyList()
        Text("Requested Permissions (${perms.size})", style = MaterialTheme.typography.titleSmall, color = palette.primaryText)
        LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            itemsIndexed(perms) { _, p ->
                Text(p, fontFamily = JetBrainsMonoFontFamily, style = MaterialTheme.typography.bodySmall, color = palette.secondaryText)
            }
        }
    }
}
