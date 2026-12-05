package com.example.ui.screens

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CompareArrows
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FileCopy
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Rule
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.FileCompareResult
import com.example.data.model.FileNodeItem
import com.example.data.model.SmartRule
import com.example.ui.FileNodeViewModel
import com.example.ui.components.DestinationSelectionCard
import com.example.ui.components.FileNodeEmptyState
import com.example.ui.components.NineDotLoadingIndicator
import com.example.ui.components.SectionHeaderLabel
import com.example.ui.components.SourceSelectionCard
import com.example.ui.components.ToolPickerPresets
import com.example.ui.components.UniversalSelectionValidator
import com.example.ui.components.pressScale
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalFileNodePalette
import com.example.ui.theme.LocalMotionConfig
import com.example.ui.theme.PureWhite
import com.example.ui.theme.fileNodeSharedBounds
import com.example.ui.theme.fileNodeSharedElement
import com.example.util.FormatUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.UUID

@Composable
fun FileCompareScreen(
    viewModel: FileNodeViewModel,
    initialPaths: List<String> = emptyList(),
    onBack: () -> Unit,
) {
    val palette = LocalFileNodePalette.current
    val motion = LocalMotionConfig.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    var leftPath by remember(initialPaths) { mutableStateOf(initialPaths.getOrNull(0).orEmpty()) }
    var rightPath by remember(initialPaths) { mutableStateOf(initialPaths.getOrNull(1).orEmpty()) }
    var result by remember { mutableStateOf<FileCompareResult?>(null) }
    var isComparing by remember { mutableStateOf(false) }
    var swapTick by remember { mutableIntStateOf(0) }
    val swapRotation by animateFloatAsState(
        targetValue = swapTick * 180f,
        animationSpec = if (motion.effectivelyReduced) snap() else motion.precisionSpring(),
        label = "compareSwapRotate",
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .fileNodeSharedBounds("tool_container_file_compare", cornerRadius = 0.dp)
            .background(palette.primaryBg)
            .testTag("file_compare_screen"),
    ) {
        SimpleToolTopBar("File & Folder Compare", onBack, sharedKey = "file_compare")
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                SourceSelectionCard(
                    title = "Left File or Folder",
                    emptyText = "Choose left file or folder",
                    selectedPaths = if (leftPath.isNotEmpty()) listOf(leftPath) else emptyList(),
                    config = ToolPickerPresets.compareItem("Left Item"),
                    viewModel = viewModel,
                    icon = Icons.Outlined.CompareArrows,
                    cardTestTag = "compare_left_card",
                    onPathsChanged = { chosen ->
                        leftPath = chosen.firstOrNull().orEmpty()
                        result = null
                    },
                )
            }
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                ) {
                    TextButton(
                        onClick = {
                            if (motion.hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            swapTick++
                            val tmp = leftPath
                            leftPath = rightPath
                            rightPath = tmp
                            result = null
                        },
                        enabled = leftPath.isNotEmpty() || rightPath.isNotEmpty(),
                        modifier = Modifier.pressScale(enabled = leftPath.isNotEmpty() || rightPath.isNotEmpty()),
                    ) {
                        Icon(
                            Icons.Outlined.SwapVert,
                            null,
                            modifier = Modifier
                                .size(18.dp)
                                .graphicsLayer { rotationZ = swapRotation },
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Swap Left & Right")
                    }
                }
            }
            item {
                SourceSelectionCard(
                    title = "Right File or Folder",
                    emptyText = "Choose right file or folder",
                    selectedPaths = if (rightPath.isNotEmpty()) listOf(rightPath) else emptyList(),
                    config = ToolPickerPresets.compareItem("Right Item"),
                    viewModel = viewModel,
                    icon = Icons.Outlined.CompareArrows,
                    cardTestTag = "compare_right_card",
                    onPathsChanged = { chosen ->
                        rightPath = chosen.firstOrNull().orEmpty()
                        result = null
                    },
                )
            }
            item {
                val bothExist = leftPath.isNotEmpty() && rightPath.isNotEmpty() && File(leftPath).exists() && File(rightPath).exists()
                Button(
                    onClick = {
                        if (motion.hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        isComparing = true
                        scope.launch {
                            viewModel.fileEngine.compareFiles(leftPath, rightPath)
                                .onSuccess { result = it }
                                .onFailure { viewModel.showMessage(it.message ?: "Compare failed") }
                            isComparing = false
                        }
                    },
                    enabled = bothExist && !isComparing,
                    colors = ButtonDefaults.buttonColors(containerColor = palette.darkSurface, contentColor = palette.onDarkSurface),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .pressScale(enabled = bothExist && !isComparing)
                        .testTag("compare_run_button"),
                ) {
                    Text("Compare SHA-256 & Diff")
                }
            }
            item {
                AnimatedVisibility(
                    visible = isComparing,
                    enter = fadeIn(motion.fastTween(140)),
                    exit = fadeOut(motion.fastTween(100)),
                ) {
                    NineDotLoadingIndicator(
                        size = 24.dp,
                        label = "Comparing digests & diff...",
                        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                    )
                }
            }
            result?.let { r ->
                item {
                    Surface(color = palette.cardBg, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = if (r.identicalContent) "IDENTICAL CONTENT" else "DIFFERENCES DETECTED",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = if (r.identicalContent) palette.primaryText else palette.accent,
                            )
                            Text("Left: ${r.leftName} (${FormatUtils.formatBytes(r.leftSize)})", style = MaterialTheme.typography.bodySmall)
                            Text("Right: ${r.rightName} (${FormatUtils.formatBytes(r.rightSize)})", style = MaterialTheme.typography.bodySmall)
                            Text("L SHA-256: ${r.leftSha256.take(24)}...", fontFamily = JetBrainsMonoFontFamily, style = MaterialTheme.typography.bodySmall)
                            Text("R SHA-256: ${r.rightSha256.take(24)}...", fontFamily = JetBrainsMonoFontFamily, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                items(r.diffLines) { line ->
                    Text(
                        line,
                        fontFamily = JetBrainsMonoFontFamily,
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.primaryText,
                        modifier = Modifier.animateItem(),
                    )
                }
            }
        }
    }
}

@Composable
fun SplitMergeScreen(
    viewModel: FileNodeViewModel,
    initialPaths: List<String> = emptyList(),
    onBack: () -> Unit,
) {
    val palette = LocalFileNodePalette.current
    val motion = LocalMotionConfig.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    var isProcessing by remember { mutableStateOf(false) }

    val prefillSplit = remember(initialPaths) {
        initialPaths.firstOrNull { !UniversalSelectionValidator.isPartFile(it) && File(it).isFile }.orEmpty()
    }
    val prefillMerge = remember(initialPaths) {
        initialPaths.filter { UniversalSelectionValidator.isPartFile(it) && File(it).exists() }
    }

    var targetFilePath by remember(prefillSplit) { mutableStateOf(prefillSplit) }
    var splitDestDir by remember(prefillSplit) {
        val def = prefillSplit.takeIf { it.isNotEmpty() }?.let { File(it).parent }
            ?: viewModel.getLastToolDestination("split").ifBlank { viewModel.defaultAccessibleRoot() }
        mutableStateOf(def)
    }
    var chunkMb by remember { mutableStateOf("5") }

    var mergeSelectedParts by remember(prefillMerge) { mutableStateOf(prefillMerge) }
    var mergeDestDir by remember(prefillMerge) {
        val def = prefillMerge.firstOrNull()?.let { File(it).parent }
            ?: viewModel.getLastToolDestination("merge").ifBlank { viewModel.defaultAccessibleRoot() }
        mutableStateOf(def)
    }

    val splitSourceFile = remember(targetFilePath) { File(targetFilePath) }
    val splitRequiredBytes = if (targetFilePath.isNotEmpty() && splitSourceFile.isFile) splitSourceFile.length() else 0L
    val splitDestValidation = remember(splitDestDir, splitRequiredBytes) {
        UniversalSelectionValidator.validateDestination(
            destDir = splitDestDir,
            requiredBytes = splitRequiredBytes,
            readStatFs = { viewModel.fileEngine.readStatFs(it) },
        )
    }

    val detectedMergeGroup = remember(mergeSelectedParts) {
        val anchor = mergeSelectedParts.firstOrNull()?.let { File(it) }
        if (anchor == null || !anchor.exists()) {
            emptyList()
        } else {
            val baseName = anchor.name.replace(Regex("\\.part\\d{3,}$", RegexOption.IGNORE_CASE), "")
            val parent = anchor.parentFile
            if (parent != null) {
                val found = mutableListOf<File>()
                var idx = 1
                while (true) {
                    val part = File(parent, "$baseName.part${idx.toString().padStart(3, '0')}")
                    if (!part.exists()) break
                    found.add(part)
                    idx++
                }
                if (found.isNotEmpty()) found else mergeSelectedParts.map { File(it) }.filter { it.exists() }.sortedBy { it.name }
            } else emptyList()
        }
    }
    val mergeRequiredBytes = detectedMergeGroup.sumOf { it.length() }
    val mergeOutputName = detectedMergeGroup.firstOrNull()?.name
        ?.replace(Regex("\\.part\\d{3,}$", RegexOption.IGNORE_CASE), "")
        ?.let { "merged_$it" }
    val mergeDestValidation = remember(mergeDestDir, mergeRequiredBytes, mergeOutputName) {
        UniversalSelectionValidator.validateDestination(
            destDir = mergeDestDir,
            requiredBytes = mergeRequiredBytes,
            expectedOutputFileName = mergeOutputName,
            readStatFs = { viewModel.fileEngine.readStatFs(it) },
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .fileNodeSharedBounds("tool_container_split_merge", cornerRadius = 0.dp)
            .background(palette.primaryBg)
            .testTag("split_merge_screen"),
    ) {
        SimpleToolTopBar("Split & Merge Files", onBack, sharedKey = "split_merge")
        AnimatedVisibility(
            visible = isProcessing,
            enter = fadeIn(motion.fastTween(140)),
            exit = fadeOut(motion.fastTween(100)),
        ) {
            NineDotLoadingIndicator(
                size = 24.dp,
                label = "Processing file parts...",
                modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
            )
        }
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { SectionHeaderLabel("Split File into Parts") }
            item {
                SourceSelectionCard(
                    title = "Source File to Split",
                    emptyText = "Choose a file to split into parts",
                    selectedPaths = if (targetFilePath.isNotEmpty()) listOf(targetFilePath) else emptyList(),
                    config = ToolPickerPresets.splitSource(),
                    viewModel = viewModel,
                    icon = Icons.Outlined.FileCopy,
                    cardTestTag = "split_source_card",
                    onPathsChanged = { chosen ->
                        val next = chosen.firstOrNull().orEmpty()
                        targetFilePath = next
                        if (next.isNotEmpty() && viewModel.getLastToolDestination("split").isBlank()) {
                            File(next).parent?.let { splitDestDir = it }
                        }
                    },
                )
            }
            item {
                DestinationSelectionCard(
                    title = "Split Parts Destination",
                    toolId = "split",
                    destinationPath = splitDestDir,
                    viewModel = viewModel,
                    sameAsSourcePath = targetFilePath.takeIf { it.isNotEmpty() }?.let { File(it).parent },
                    requiredBytes = splitRequiredBytes,
                    cardTestTag = "split_dest_card",
                    onDestinationSelected = { splitDestDir = it },
                )
            }
            item {
                OutlinedTextField(
                    value = chunkMb,
                    onValueChange = { chunkMb = it },
                    label = { Text("Chunk Size (MB)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(modifier = Modifier.height(8.dp))
                Button(
                    onClick = {
                        if (motion.hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        viewModel.rememberToolDestination("split", splitDestDir)
                        isProcessing = true
                        scope.launch {
                            withContext(Dispatchers.IO) {
                                runCatching {
                                    val src = File(targetFilePath)
                                    require(src.exists() && src.isFile) { "Select a valid source file" }
                                    val dest = File(splitDestDir).apply { mkdirs() }
                                    val chunkBytes = (chunkMb.toLongOrNull() ?: 5L).coerceAtLeast(1L) * 1024L * 1024L
                                    val buf = ByteArray(64 * 1024)
                                    var partIdx = 1
                                    FileInputStream(src).use { fis ->
                                        var remaining = chunkBytes
                                        var outFile = File(dest, "${src.name}.part001")
                                        var fos = FileOutputStream(outFile)
                                        var read: Int
                                        while (fis.read(buf).also { read = it } != -1) {
                                            if (remaining <= 0) {
                                                fos.close()
                                                partIdx++
                                                outFile = File(dest, "${src.name}.part${partIdx.toString().padStart(3, '0')}")
                                                fos = FileOutputStream(outFile)
                                                remaining = chunkBytes
                                            }
                                            fos.write(buf, 0, read)
                                            remaining -= read
                                        }
                                        fos.close()
                                    }
                                    partIdx
                                }.onSuccess { parts ->
                                    viewModel.showMessage("Split into $parts part(s)")
                                }.onFailure {
                                    viewModel.showMessage(it.message ?: "Split failed")
                                }
                            }
                            isProcessing = false
                        }
                    },
                    enabled = targetFilePath.isNotEmpty() && splitSourceFile.isFile && splitDestValidation.isValid && !isProcessing,
                    colors = ButtonDefaults.buttonColors(containerColor = palette.darkSurface, contentColor = palette.onDarkSurface),
                    modifier = Modifier
                        .fillMaxWidth()
                        .pressScale(enabled = targetFilePath.isNotEmpty() && splitSourceFile.isFile && splitDestValidation.isValid && !isProcessing)
                        .testTag("split_run_button"),
                ) { Text("Split File") }
            }

            item { HorizontalDivider(color = palette.divider, modifier = Modifier.padding(vertical = 8.dp)) }

            item { SectionHeaderLabel("Merge Split Parts (.part001)") }
            item {
                SourceSelectionCard(
                    title = "Split Part Files (.part001+)",
                    emptyText = "Select .part001 split files",
                    selectedPaths = mergeSelectedParts,
                    config = ToolPickerPresets.mergeParts(),
                    viewModel = viewModel,
                    icon = Icons.Outlined.FileCopy,
                    cardTestTag = "merge_source_card",
                    onPathsChanged = { chosen ->
                        mergeSelectedParts = chosen
                        if (chosen.isNotEmpty() && viewModel.getLastToolDestination("merge").isBlank()) {
                            File(chosen.first()).parent?.let { mergeDestDir = it }
                        }
                    },
                )
            }
            item {
                AnimatedVisibility(
                    visible = detectedMergeGroup.isNotEmpty(),
                    enter = expandVertically(motion.precisionSpring()) + fadeIn(motion.fastTween(150)),
                    exit = shrinkVertically(motion.fastTween(140)) + fadeOut(motion.fastTween(100)),
                ) {
                    Text(
                        text = "Detected ${detectedMergeGroup.size} consecutive part(s) · Total ${FormatUtils.formatBytes(mergeRequiredBytes)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.secondaryText,
                    )
                }
            }
            item {
                DestinationSelectionCard(
                    title = "Merged Output Folder",
                    toolId = "merge",
                    destinationPath = mergeDestDir,
                    viewModel = viewModel,
                    sameAsSourcePath = mergeSelectedParts.firstOrNull()?.let { File(it).parent },
                    requiredBytes = mergeRequiredBytes,
                    expectedOutputFileName = mergeOutputName,
                    cardTestTag = "merge_dest_card",
                    onDestinationSelected = { mergeDestDir = it },
                )
            }
            item {
                Button(
                    onClick = {
                        if (motion.hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        viewModel.rememberToolDestination("merge", mergeDestDir)
                        isProcessing = true
                        scope.launch {
                            withContext(Dispatchers.IO) {
                                runCatching {
                                    require(detectedMergeGroup.isNotEmpty()) { "Select valid split part files" }
                                    val dest = File(mergeDestDir).apply { mkdirs() }
                                    val outName = mergeOutputName ?: "merged_${System.currentTimeMillis()}"
                                    val outFile = File(dest, outName)
                                    FileOutputStream(outFile).use { fos ->
                                        detectedMergeGroup.forEach { part ->
                                            FileInputStream(part).use { it.copyTo(fos) }
                                        }
                                    }
                                    outFile.name
                                }.onSuccess { name ->
                                    viewModel.showMessage("Merged into $name")
                                }.onFailure {
                                    viewModel.showMessage(it.message ?: "Merge failed")
                                }
                            }
                            isProcessing = false
                        }
                    },
                    enabled = detectedMergeGroup.isNotEmpty() && mergeDestValidation.isValid && !isProcessing,
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = PureWhite),
                    modifier = Modifier
                        .fillMaxWidth()
                        .pressScale(enabled = detectedMergeGroup.isNotEmpty() && mergeDestValidation.isValid && !isProcessing)
                        .testTag("merge_run_button"),
                ) { Text("Merge ${detectedMergeGroup.size} Part(s)") }
            }
        }
    }
}

@Composable
fun MetadataStripScreen(
    viewModel: FileNodeViewModel,
    initialPaths: List<String> = emptyList(),
    onBack: () -> Unit,
) {
    val palette = LocalFileNodePalette.current
    val motion = LocalMotionConfig.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val root = viewModel.defaultAccessibleRoot()
    var isStripping by remember { mutableStateOf(false) }
    var selectedImagePaths by remember(initialPaths) {
        mutableStateOf(
            initialPaths.filter {
                val ext = File(it).extension.lowercase()
                ext in UniversalSelectionValidator.imageMetadataExtensionSet() && File(it).isFile
            }
        )
    }
    var destFolder by remember(initialPaths) {
        val def = initialPaths.firstOrNull()?.let { File(it).parent }
            ?: viewModel.getLastToolDestination("metadata_strip").ifBlank { root }
        mutableStateOf(def)
    }
    var recentImages by remember { mutableStateOf<List<FileNodeItem>>(emptyList()) }

    LaunchedEffect(Unit) {
        val list = mutableListOf<FileNodeItem>()
        fun scan(dir: File, depth: Int) {
            if (depth > 3 || !dir.canRead() || list.size >= 40) return
            dir.listFiles()?.forEach { f ->
                if (f.name == ".filenode_vault" || f.name == "vault_preview") return@forEach
                if (f.isDirectory) scan(f, depth + 1)
                else if (f.extension.lowercase() in UniversalSelectionValidator.imageMetadataExtensionSet()) {
                    with(viewModel.fileEngine) { list.add(f.toFileNodeItem()) }
                }
            }
        }
        withContext(Dispatchers.IO) { scan(File(root), 0) }
        recentImages = list
    }

    fun stripImageFile(src: File, outDir: File): String {
        outDir.mkdirs()
        val bmp = BitmapFactory.decodeFile(src.absolutePath) ?: error("Decode failed: ${src.name}")
        val clean = File(outDir, "${src.nameWithoutExtension}_clean.jpg")
        FileOutputStream(clean).use { fos ->
            bmp.compress(Bitmap.CompressFormat.JPEG, 95, fos)
        }
        bmp.recycle()
        return clean.name
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .fileNodeSharedBounds("tool_container_metadata_strip", cornerRadius = 0.dp)
            .background(palette.primaryBg)
            .testTag("metadata_strip_screen"),
    ) {
        SimpleToolTopBar("Strip Image Metadata", onBack, sharedKey = "metadata_strip")
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Text(
                    text = "Creates clean EXIF/GPS-free copies (_clean.jpg) for selected JPEG, PNG, or WebP images.",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.secondaryText,
                )
            }
            item {
                SourceSelectionCard(
                    title = "Selected Images",
                    emptyText = "Select images to strip metadata",
                    selectedPaths = selectedImagePaths,
                    config = ToolPickerPresets.metadataStrip(),
                    viewModel = viewModel,
                    icon = Icons.Outlined.Security,
                    cardTestTag = "metadata_source_card",
                    onPathsChanged = { chosen ->
                        selectedImagePaths = chosen
                        if (chosen.isNotEmpty() && viewModel.getLastToolDestination("metadata_strip").isBlank()) {
                            File(chosen.first()).parent?.let { destFolder = it }
                        }
                    },
                )
            }
            item {
                DestinationSelectionCard(
                    title = "Output Folder",
                    toolId = "metadata_strip",
                    destinationPath = destFolder,
                    viewModel = viewModel,
                    sameAsSourcePath = selectedImagePaths.firstOrNull()?.let { File(it).parent },
                    cardTestTag = "metadata_dest_card",
                    onDestinationSelected = { destFolder = it },
                )
            }
            item {
                AnimatedVisibility(
                    visible = selectedImagePaths.isNotEmpty(),
                    enter = expandVertically(motion.precisionSpring()) + fadeIn(motion.fastTween(150)),
                    exit = shrinkVertically(motion.fastTween(140)) + fadeOut(motion.fastTween(100)),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                if (motion.hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                viewModel.rememberToolDestination("metadata_strip", destFolder)
                                isStripping = true
                                scope.launch {
                                    val count = withContext(Dispatchers.IO) {
                                        var ok = 0
                                        selectedImagePaths.forEach { p ->
                                            runCatching { stripImageFile(File(p), File(destFolder)) }.onSuccess { ok++ }
                                        }
                                        ok
                                    }
                                    isStripping = false
                                    viewModel.showMessage("Stripped metadata from $count image(s)")
                                }
                            },
                            enabled = !isStripping,
                            colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = PureWhite),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .pressScale(enabled = !isStripping)
                                .testTag("metadata_strip_batch_button"),
                        ) {
                            Text("Strip Metadata (${selectedImagePaths.size})")
                        }
                        if (isStripping) {
                            NineDotLoadingIndicator(size = 22.dp, label = "Stripping metadata...", modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
            }
            if (recentImages.isNotEmpty()) {
                item { SectionHeaderLabel("Quick Pick from Storage") }
                items(recentImages, key = { it.path }) { img ->
                    val isSelected = img.path in selectedImagePaths
                    val labelColor by animateColorAsState(
                        targetValue = if (isSelected) palette.primaryText else palette.accent,
                        animationSpec = if (motion.effectivelyReduced) snap() else motion.fastTween(140),
                        label = "stripQuickPickColor",
                    )
                    Surface(
                        color = palette.cardBg,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .animateItem(),
                    ) {
                        Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.Security, null, tint = palette.primaryText)
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(img.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(FormatUtils.formatBytes(img.sizeBytes), style = MaterialTheme.typography.bodySmall, color = palette.secondaryText)
                            }
                            TextButton(
                                onClick = {
                                    if (motion.hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    selectedImagePaths = if (isSelected) selectedImagePaths - img.path else selectedImagePaths + img.path
                                },
                                modifier = Modifier.pressScale(),
                            ) {
                                Text(if (isSelected) "Added" else "Add", color = labelColor)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SmartRulesScreen(
    viewModel: FileNodeViewModel,
    onBack: () -> Unit,
) {
    val palette = LocalFileNodePalette.current
    val motion = LocalMotionConfig.current
    val haptic = LocalHapticFeedback.current
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    var showCreate by remember { mutableStateOf(false) }
    var ruleName by remember { mutableStateOf("Organize PDFs") }
    var extFilter by remember { mutableStateOf("pdf") }
    var srcPath by remember { mutableStateOf(viewModel.defaultAccessibleRoot()) }
    var dstPath by remember { mutableStateOf(File(viewModel.defaultAccessibleRoot(), "Organized_PDFs").absolutePath) }
    var previewRule by remember { mutableStateOf<SmartRule?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .fileNodeSharedBounds("tool_container_smart_rules", cornerRadius = 0.dp)
            .background(palette.primaryBg),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack, modifier = Modifier.pressScale()) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back", tint = palette.primaryText)
            }
            Text(
                "Organization Rules",
                style = MaterialTheme.typography.headlineMedium,
                color = palette.primaryText,
                modifier = Modifier
                    .weight(1f)
                    .fileNodeSharedElement("tool_title_smart_rules"),
            )
            IconButton(
                onClick = {
                    if (motion.hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    showCreate = true
                },
                modifier = Modifier
                    .pressScale()
                    .testTag("smart_rules_add_button"),
            ) {
                Icon(Icons.Outlined.Add, "New rule", tint = palette.accent)
            }
        }
        AnimatedContent(
            targetState = prefs.smartRules.isEmpty(),
            transitionSpec = {
                if (motion.effectivelyReduced) {
                    fadeIn(snap()) togetherWith fadeOut(snap())
                } else {
                    fadeIn(motion.fastTween(160)) togetherWith fadeOut(motion.fastTween(110))
                }
            },
            label = "smartRulesEmptyState",
            modifier = Modifier.weight(1f),
        ) { isEmpty ->
            if (isEmpty) {
                FileNodeEmptyState(
                    icon = Icons.Outlined.Rule,
                    title = "No automation rules yet",
                    subtitle = "Create a rule to organize files by extension into a chosen folder.",
                    actionLabel = "Create Rule",
                    onAction = { showCreate = true },
                )
            } else {
                LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(prefs.smartRules, key = { it.id }) { rule ->
                        Surface(
                            color = palette.cardBg,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .animateItem(),
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(rule.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                                    IconButton(onClick = { previewRule = rule }, modifier = Modifier.pressScale()) {
                                        Icon(Icons.Outlined.PlayArrow, "Preview & Run", tint = palette.accent)
                                    }
                                    IconButton(onClick = { viewModel.deleteSmartRule(rule.id) }, modifier = Modifier.pressScale()) {
                                        Icon(Icons.Outlined.DeleteOutline, "Delete", tint = palette.secondaryText)
                                    }
                                }
                                Text("Filter: *.${rule.extensionFilter.ifEmpty { "*" }}", style = MaterialTheme.typography.bodySmall, color = palette.secondaryText)
                                Text("${rule.sourcePath} -> ${rule.destinationPath}", style = MaterialTheme.typography.bodySmall, color = palette.secondaryText)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreate) {
        AlertDialog(
            onDismissRequest = { showCreate = false },
            title = { Text("Create Organization Rule") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(ruleName, { ruleName = it }, label = { Text("Rule Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(extFilter, { extFilter = it }, label = { Text("Extension (e.g. pdf, jpg)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    SourceSelectionCard(
                        title = "Source Folder",
                        emptyText = "Choose source folder",
                        selectedPaths = listOf(srcPath),
                        config = ToolPickerPresets.smartRulesSource(),
                        viewModel = viewModel,
                        cardTestTag = "smart_rule_source_card",
                        onPathsChanged = { chosen ->
                            chosen.firstOrNull()?.let { srcPath = it }
                        },
                    )
                    DestinationSelectionCard(
                        title = "Destination Folder",
                        toolId = "smart_rules_dst",
                        destinationPath = dstPath,
                        viewModel = viewModel,
                        sameAsSourcePath = srcPath,
                        cardTestTag = "smart_rule_dest_card",
                        onDestinationSelected = { dstPath = it },
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.addSmartRule(
                        SmartRule(
                            id = UUID.randomUUID().toString(),
                            name = ruleName,
                            extensionFilter = extFilter,
                            categoryFilter = null,
                            minSizeKb = 0L,
                            sourcePath = srcPath,
                            destinationPath = dstPath,
                        )
                    )
                    showCreate = false
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showCreate = false }) { Text("Cancel") } },
        )
    }

    if (previewRule != null) {
        val rule = previewRule!!
        val matches = remember(rule) { viewModel.previewSmartRuleMatches(rule) }
        AlertDialog(
            onDismissRequest = { previewRule = null },
            title = { Text("Preview '${rule.name}'") },
            text = {
                Text("${matches.size} file(s) will be moved from ${rule.sourcePath} to ${rule.destinationPath}.")
            },
            confirmButton = {
                TextButton(
                    enabled = matches.isNotEmpty(),
                    onClick = {
                        viewModel.executeSmartRule(rule)
                        previewRule = null
                    },
                ) { Text("Apply Move", color = palette.accent) }
            },
            dismissButton = { TextButton(onClick = { previewRule = null }) { Text("Cancel") } },
        )
    }
}
