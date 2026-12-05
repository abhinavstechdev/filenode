package com.example.ui.screens

import android.graphics.BitmapFactory
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.RestoreFromTrash
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.engine.BatchRenameMode
import com.example.data.model.FileCategory
import com.example.data.model.FileCompareResult
import com.example.data.model.FileNodeItem
import com.example.data.model.SmartRule
import com.example.ui.FileNodeViewModel
import com.example.ui.components.SectionHeaderLabel
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalFileNodePalette
import com.example.ui.theme.PureWhite
import com.example.util.FormatUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.UUID

@Composable
fun BatchRenameScreen(
    initialPaths: List<String>,
    viewModel: FileNodeViewModel,
    onBack: () -> Unit,
    onPickFiles: () -> Unit,
) {
    val palette = LocalFileNodePalette.current
    val items = remember(initialPaths) {
        initialPaths.mapNotNull { p ->
            val f = File(p)
            if (f.exists()) with(viewModel.fileEngine) { f.toFileNodeItem() } else null
        }
    }
    var mode by remember { mutableStateOf(BatchRenameMode.PREFIX) }
    var paramA by remember { mutableStateOf("") }
    var paramB by remember { mutableStateOf("") }
    var startNum by remember { mutableStateOf("1") }

    val previews = remember(items, mode, paramA, paramB, startNum) {
        viewModel.previewBatchRename(items, mode, paramA, paramB, startNum.toIntOrNull() ?: 1)
    }

    Column(modifier = Modifier.fillMaxSize().background(palette.primaryBg)) {
        SimpleToolTopBar("Batch Rename", onBack)
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (items.isEmpty()) {
                item {
                    Surface(color = palette.cardBg, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text("No files selected", style = MaterialTheme.typography.titleSmall)
                            Text("Select files in the Files tab (long-press) and tap Rename, or pick files now.", style = MaterialTheme.typography.bodySmall, color = palette.secondaryText)
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedButton(onClick = onPickFiles) { Text("Select Files") }
                        }
                    }
                }
            } else {
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(BatchRenameMode.entries) { m ->
                            FilterChip(
                                selected = mode == m,
                                onClick = { mode = m },
                                label = { Text(m.name.replace('_', ' ')) },
                            )
                        }
                    }
                }
                item {
                    when (mode) {
                        BatchRenameMode.FIND_REPLACE -> {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(paramA, { paramA = it }, label = { Text("Find") }, modifier = Modifier.weight(1f))
                                OutlinedTextField(paramB, { paramB = it }, label = { Text("Replace") }, modifier = Modifier.weight(1f))
                            }
                        }
                        BatchRenameMode.PREFIX, BatchRenameMode.SUFFIX -> {
                            OutlinedTextField(paramA, { paramA = it }, label = { Text("Text") }, modifier = Modifier.fillMaxWidth())
                        }
                        BatchRenameMode.SEQUENTIAL -> {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(paramA, { paramA = it }, label = { Text("Base Name") }, modifier = Modifier.weight(1f))
                                OutlinedTextField(startNum, { startNum = it }, label = { Text("Start #") }, modifier = Modifier.weight(0.5f))
                            }
                        }
                        BatchRenameMode.CHANGE_EXTENSION -> {
                            OutlinedTextField(paramA, { paramA = it }, label = { Text("New Extension (warning: may affect opening)") }, modifier = Modifier.fillMaxWidth())
                        }
                        else -> Unit
                    }
                }
                item { SectionHeaderLabel("Before -> After Preview") }
                items(previews) { p ->
                    Surface(color = palette.cardBg, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(p.original.name, style = MaterialTheme.typography.bodySmall, color = palette.secondaryText)
                            Text(
                                text = "-> ${p.newName}",
                                style = MaterialTheme.typography.titleSmall,
                                color = if (p.hasConflict) palette.accent else palette.primaryText,
                            )
                            if (p.hasConflict) Text("Conflict with existing name", style = MaterialTheme.typography.labelSmall, color = palette.accent)
                            if (p.isExtensionChanged) Text("Extension change warning", style = MaterialTheme.typography.labelSmall, color = palette.accent)
                        }
                    }
                }
            }
        }
        if (items.isNotEmpty()) {
            Button(
                onClick = {
                    viewModel.applyBatchRename(previews)
                    onBack()
                },
                colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = PureWhite),
                modifier = Modifier.fillMaxWidth().padding(16.dp).height(50.dp),
            ) {
                Text("Apply Rename (${previews.count { !it.hasConflict && it.newName != it.original.name }})")
            }
        }
    }
}

@Composable
fun FileCompareScreen(
    viewModel: FileNodeViewModel,
    onBack: () -> Unit,
) {
    val palette = LocalFileNodePalette.current
    val scope = rememberCoroutineScope()
    val root = viewModel.defaultAccessibleRoot()
    var leftPath by remember { mutableStateOf("") }
    var rightPath by remember { mutableStateOf("") }
    var result by remember { mutableStateOf<FileCompareResult?>(null) }

    val availableFiles = remember(root) {
        File(root).listFiles()?.filter { !it.name.startsWith(".") }?.map { it.absolutePath } ?: emptyList()
    }

    Column(modifier = Modifier.fillMaxSize().background(palette.primaryBg)) {
        SimpleToolTopBar("File & Folder Compare", onBack)
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                OutlinedTextField(leftPath, { leftPath = it }, label = { Text("Left Path") }, modifier = Modifier.fillMaxWidth())
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(rightPath, { rightPath = it }, label = { Text("Right Path") }, modifier = Modifier.fillMaxWidth())
                Spacer(modifier = Modifier.height(8.dp))
                if (availableFiles.isNotEmpty()) {
                    Text("Quick Pick from Root:", style = MaterialTheme.typography.labelSmall, color = palette.secondaryText)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(availableFiles.take(10)) { p ->
                            FilterChip(
                                selected = p == leftPath || p == rightPath,
                                onClick = {
                                    if (leftPath.isEmpty()) leftPath = p else rightPath = p
                                },
                                label = { Text(File(p).name) },
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Button(
                    onClick = {
                        scope.launch {
                            viewModel.fileEngine.compareFiles(leftPath, rightPath)
                                .onSuccess { result = it }
                                .onFailure { viewModel.showMessage(it.message ?: "Compare failed") }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.darkSurface, contentColor = palette.onDarkSurface),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Compare SHA-256 & Diff")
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
                    Text(line, fontFamily = JetBrainsMonoFontFamily, style = MaterialTheme.typography.bodySmall, color = palette.primaryText)
                }
            }
        }
    }
}

@Composable
fun SplitMergeScreen(
    viewModel: FileNodeViewModel,
    onBack: () -> Unit,
) {
    val palette = LocalFileNodePalette.current
    val scope = rememberCoroutineScope()
    var targetFilePath by remember { mutableStateOf("") }
    var chunkMb by remember { mutableStateOf("5") }
    var mergePartOnePath by remember { mutableStateOf("") }

    Column(modifier = Modifier.fillMaxSize().background(palette.primaryBg)) {
        SimpleToolTopBar("Split & Merge Files", onBack)
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SectionHeaderLabel("Split File into Parts")
            OutlinedTextField(targetFilePath, { targetFilePath = it }, label = { Text("Source File Path") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(chunkMb, { chunkMb = it }, label = { Text("Chunk Size (MB)") }, modifier = Modifier.fillMaxWidth())
            Button(
                onClick = {
                    scope.launch {
                        withContext(Dispatchers.IO) {
                            runCatching {
                                val src = File(targetFilePath)
                                require(src.exists() && src.isFile) { "Invalid file path" }
                                val chunkBytes = (chunkMb.toLongOrNull() ?: 5L).coerceAtLeast(1L) * 1024L * 1024L
                                val buf = ByteArray(64 * 1024)
                                var partIdx = 1
                                FileInputStream(src).use { fis ->
                                    var remaining = chunkBytes
                                    var outFile = File(src.parentFile, "${src.name}.part001")
                                    var fos = FileOutputStream(outFile)
                                    var read: Int
                                    while (fis.read(buf).also { read = it } != -1) {
                                        if (remaining <= 0) {
                                            fos.close()
                                            partIdx++
                                            outFile = File(src.parentFile, "${src.name}.part${partIdx.toString().padStart(3, '0')}")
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
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = palette.darkSurface, contentColor = palette.onDarkSurface),
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Split File") }

            HorizontalDivider(color = palette.divider, modifier = Modifier.padding(vertical = 8.dp))

            SectionHeaderLabel("Merge Split Parts (.part001)")
            OutlinedTextField(mergePartOnePath, { mergePartOnePath = it }, label = { Text("Path to .part001") }, modifier = Modifier.fillMaxWidth())
            Button(
                onClick = {
                    scope.launch {
                        withContext(Dispatchers.IO) {
                            runCatching {
                                val first = File(mergePartOnePath)
                                require(first.exists() && first.name.endsWith(".part001")) { "Select a .part001 file" }
                                val baseName = first.name.removeSuffix(".part001")
                                val outFile = File(first.parentFile, "merged_$baseName")
                                FileOutputStream(outFile).use { fos ->
                                    var idx = 1
                                    while (true) {
                                        val part = File(first.parentFile, "$baseName.part${idx.toString().padStart(3, '0')}")
                                        if (!part.exists()) break
                                        FileInputStream(part).use { it.copyTo(fos) }
                                        idx++
                                    }
                                }
                                outFile.name
                            }.onSuccess { name ->
                                viewModel.showMessage("Merged into $name")
                            }.onFailure {
                                viewModel.showMessage(it.message ?: "Merge failed")
                            }
                        }
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = PureWhite),
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Merge Parts") }
        }
    }
}

@Composable
fun MetadataStripScreen(
    viewModel: FileNodeViewModel,
    onBack: () -> Unit,
) {
    val palette = LocalFileNodePalette.current
    val scope = rememberCoroutineScope()
    val root = viewModel.defaultAccessibleRoot()
    var images by remember { mutableStateOf<List<FileNodeItem>>(emptyList()) }

    LaunchedEffect(Unit) {
        val list = mutableListOf<FileNodeItem>()
        fun scan(dir: File, depth: Int) {
            if (depth > 3 || !dir.canRead()) return
            dir.listFiles()?.forEach { f ->
                if (f.isDirectory) scan(f, depth + 1)
                else if (f.extension.lowercase() in setOf("jpg", "jpeg", "png")) {
                    with(viewModel.fileEngine) { list.add(f.toFileNodeItem()) }
                }
            }
        }
        withContext(Dispatchers.IO) { scan(File(root), 0) }
        images = list.take(60)
    }

    Column(modifier = Modifier.fillMaxSize().background(palette.primaryBg)) {
        SimpleToolTopBar("Strip Image Metadata", onBack)
        Text(
            text = "Creates a clean metadata-free copy (_clean) of selected JPEG/PNG images by re-encoding pixel data without EXIF/GPS tags.",
            style = MaterialTheme.typography.bodySmall,
            color = palette.secondaryText,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
        )
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(images, key = { it.path }) { img ->
                Surface(color = palette.cardBg, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                    Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Security, null, tint = palette.primaryText)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(img.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(FormatUtils.formatBytes(img.sizeBytes), style = MaterialTheme.typography.bodySmall, color = palette.secondaryText)
                        }
                        TextButton(onClick = {
                            scope.launch {
                                withContext(Dispatchers.IO) {
                                    runCatching {
                                        val src = File(img.path)
                                        val bmp = BitmapFactory.decodeFile(src.absolutePath) ?: error("Decode failed")
                                        val clean = File(src.parentFile, "${src.nameWithoutExtension}_clean.jpg")
                                        FileOutputStream(clean).use { fos ->
                                            bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 95, fos)
                                        }
                                        bmp.recycle()
                                        clean.name
                                    }.onSuccess { viewModel.showMessage("Metadata stripped -> $it") }
                                        .onFailure { viewModel.showMessage(it.message ?: "Failed") }
                                }
                            }
                        }) { Text("Strip EXIF", color = palette.accent) }
                    }
                }
            }
        }
    }
}

@Composable
fun FileTimelineScreen(
    viewModel: FileNodeViewModel,
    onBack: () -> Unit,
    onOpenFileViewer: (String) -> Unit,
) {
    val palette = LocalFileNodePalette.current
    var grouped by remember { mutableStateOf<Map<String, List<FileNodeItem>>>(emptyMap()) }

    LaunchedEffect(Unit) {
        val (_, _) = viewModel.fileEngine.searchFiles(
            roots = viewModel.accessibleRoots(),
            query = "",
            useRegex = false,
            categoryFilter = FileCategory.ALL,
            includeHidden = false,
        ).also { (items, _) ->
            grouped = items.filter { !it.isDirectory }
                .sortedByDescending { it.lastModified }
                .groupBy { FormatUtils.formatShortDate(it.lastModified) }
        }
    }

    Column(modifier = Modifier.fillMaxSize().background(palette.primaryBg)) {
        SimpleToolTopBar("File Timeline", onBack)
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            grouped.forEach { (dateLabel, list) ->
                item { SectionHeaderLabel(dateLabel) }
                items(list, key = { it.path }) { item ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenFileViewer(item.path) }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(item.name, style = MaterialTheme.typography.titleSmall, color = palette.primaryText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(item.parentPath, style = MaterialTheme.typography.bodySmall, color = palette.secondaryText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Text(FormatUtils.formatBytes(item.sizeBytes), style = MaterialTheme.typography.bodySmall, color = palette.secondaryText)
                    }
                    HorizontalDivider(color = palette.divider, thickness = 0.5.dp)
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
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    var showCreate by remember { mutableStateOf(false) }
    var ruleName by remember { mutableStateOf("Organize PDFs") }
    var extFilter by remember { mutableStateOf("pdf") }
    var srcPath by remember { mutableStateOf(viewModel.defaultAccessibleRoot()) }
    var dstPath by remember { mutableStateOf(File(viewModel.defaultAccessibleRoot(), "Organized_PDFs").absolutePath) }
    var previewRule by remember { mutableStateOf<SmartRule?>(null) }

    Column(modifier = Modifier.fillMaxSize().background(palette.primaryBg)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back", tint = palette.primaryText) }
            Text("Organization Rules", style = MaterialTheme.typography.headlineMedium, color = palette.primaryText, modifier = Modifier.weight(1f))
            IconButton(onClick = { showCreate = true }) { Icon(Icons.Outlined.Add, "New rule", tint = palette.accent) }
        }
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(prefs.smartRules, key = { it.id }) { rule ->
                Surface(color = palette.cardBg, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(rule.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                            IconButton(onClick = { previewRule = rule }) {
                                Icon(Icons.Outlined.PlayArrow, "Preview & Run", tint = palette.accent)
                            }
                            IconButton(onClick = { viewModel.deleteSmartRule(rule.id) }) {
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

    var pickSourceFolder by remember { mutableStateOf(false) }
    var pickDestFolder by remember { mutableStateOf(false) }

    if (showCreate) {
        AlertDialog(
            onDismissRequest = { showCreate = false },
            title = { Text("Create Organization Rule") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(ruleName, { ruleName = it }, label = { Text("Rule Name") })
                    OutlinedTextField(extFilter, { extFilter = it }, label = { Text("Extension (e.g. pdf, jpg)") })
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(srcPath, { srcPath = it }, label = { Text("Source Folder") }, modifier = Modifier.weight(1f))
                        TextButton(onClick = { pickSourceFolder = true }) { Text("Browse") }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(dstPath, { dstPath = it }, label = { Text("Destination Folder") }, modifier = Modifier.weight(1f))
                        TextButton(onClick = { pickDestFolder = true }) { Text("Browse") }
                    }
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

    if (pickSourceFolder) {
        com.example.ui.components.DeviceFolderPickerDialog(
            viewModel = viewModel,
            initialPath = srcPath,
            title = "Select Source Folder",
            onDismiss = { pickSourceFolder = false },
            onFolderSelected = { srcPath = it; pickSourceFolder = false },
        )
    }

    if (pickDestFolder) {
        com.example.ui.components.DeviceFolderPickerDialog(
            viewModel = viewModel,
            initialPath = dstPath,
            title = "Select Destination Folder",
            onDismiss = { pickDestFolder = false },
            onFolderSelected = { dstPath = it; pickDestFolder = false },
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

@Composable
fun RecycleBinScreen(
    viewModel: FileNodeViewModel,
    onBack: () -> Unit,
) {
    val palette = LocalFileNodePalette.current
    val entries by viewModel.recycleBin.collectAsStateWithLifecycle()

    Column(modifier = Modifier.fillMaxSize().background(palette.primaryBg)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back", tint = palette.primaryText) }
            Text("Recycle Bin", style = MaterialTheme.typography.headlineMedium, color = palette.primaryText, modifier = Modifier.weight(1f))
            if (entries.isNotEmpty()) {
                TextButton(onClick = { viewModel.emptyRecycleBin() }) {
                    Text("Empty", color = palette.accent)
                }
            }
        }
        if (entries.isEmpty()) {
            Column(
                modifier = Modifier.fillMaxSize().padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(Icons.Outlined.DeleteOutline, null, tint = palette.secondaryText, modifier = Modifier.size(38.dp))
                Spacer(modifier = Modifier.height(8.dp))
                Text("Recycle Bin is empty", style = MaterialTheme.typography.titleMedium)
            }
        } else {
            LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(entries, key = { it.id }) { entry ->
                    Surface(color = palette.cardBg, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                        Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(entry.originalName, style = MaterialTheme.typography.titleSmall)
                                Text("${FormatUtils.formatBytes(entry.sizeBytes)} · Deleted ${FormatUtils.formatShortDate(entry.deletedAt)}", style = MaterialTheme.typography.bodySmall, color = palette.secondaryText)
                            }
                            IconButton(onClick = { viewModel.restoreRecycleBinEntry(entry) }) {
                                Icon(Icons.Outlined.RestoreFromTrash, "Restore", tint = palette.primaryText)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun WorkspacesScreen(
    viewModel: FileNodeViewModel,
    onBack: () -> Unit,
) {
    val palette = LocalFileNodePalette.current
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    var name by remember { mutableStateOf("") }

    Column(modifier = Modifier.fillMaxSize().background(palette.primaryBg)) {
        SimpleToolTopBar("Quick Workspaces", onBack)
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Workspace Name") }, modifier = Modifier.weight(1f))
                Button(
                    onClick = {
                        viewModel.saveCurrentWorkspace(name, prefs.viewMode == com.example.data.model.ViewMode.DUAL_PANEL)
                        name = ""
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.darkSurface, contentColor = palette.onDarkSurface),
                ) { Text("Save") }
            }
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(prefs.workspaces, key = { it.id }) { ws ->
                    Surface(
                        color = palette.cardBg,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().clickable {
                            viewModel.restoreWorkspace(ws)
                            onBack()
                        },
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text(ws.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text("${ws.tabPaths.size} tab(s) · ${FormatUtils.formatFullDateTime(ws.savedAt)}", style = MaterialTheme.typography.bodySmall, color = palette.secondaryText)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun TerminalUtilityScreen(
    viewModel: FileNodeViewModel,
    onBack: () -> Unit,
) {
    val palette = LocalFileNodePalette.current
    var cwd by remember { mutableStateOf(viewModel.defaultAccessibleRoot()) }
    var commandInput by remember { mutableStateOf("") }
    var outputLog by remember {
        mutableStateOf(
            listOf(
                "FileNode Diagnostic Shell (in-process safe mode)",
                "Commands: help, pwd, ls, cd <dir>, stat <file>, cat <file>, mkdir <dir>, df, uname, clear",
            )
        )
    }

    fun execute(cmdLine: String) {
        val parts = cmdLine.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (parts.isEmpty()) return
        val cmd = parts[0].lowercase()
        val arg = parts.drop(1).joinToString(" ")
        val reply = when (cmd) {
            "clear" -> {
                outputLog = emptyList()
                return
            }
            "help" -> "help, pwd, ls, cd <dir>, stat <file>, cat <file>, mkdir <dir>, df, uname, clear"
            "pwd" -> cwd
            "ls" -> {
                val f = File(cwd)
                if (!f.canRead()) "Permission denied"
                else f.listFiles()?.sortedBy { it.name }?.joinToString("\n") {
                    "${if (it.isDirectory) "[DIR]" else "     "} ${it.name} (${it.length()} B)"
                } ?: "(empty)"
            }
            "cd" -> {
                val target = if (arg == "..") File(cwd).parentFile else if (arg.startsWith("/")) File(arg) else File(cwd, arg)
                if (target != null && target.exists() && target.isDirectory && target.canRead()) {
                    cwd = target.canonicalPath
                    "-> $cwd"
                } else "Cannot access directory: $arg"
            }
            "stat" -> {
                val f = if (arg.startsWith("/")) File(arg) else File(cwd, arg)
                if (!f.exists()) "Not found: $arg"
                else "Path: ${f.absolutePath}\nSize: ${f.length()} B\nModified: ${FormatUtils.formatFullDateTime(f.lastModified())}\nR=${f.canRead()} W=${f.canWrite()}"
            }
            "cat" -> {
                val f = if (arg.startsWith("/")) File(arg) else File(cwd, arg)
                if (!f.exists() || !f.isFile || !f.canRead()) "Cannot read: $arg"
                else if (f.length() > 64 * 1024) "File too large (>64KB) for terminal cat"
                else runCatching { f.readText() }.getOrDefault("Error reading file")
            }
            "mkdir" -> {
                val f = File(cwd, arg)
                if (f.mkdirs()) "Created ${f.name}" else "Failed to create $arg"
            }
            "df" -> {
                val (total, free) = viewModel.fileEngine.readStatFs(cwd)
                "Total: ${FormatUtils.formatBytes(total)} | Used: ${FormatUtils.formatBytes(total - free)} | Free: ${FormatUtils.formatBytes(free)}"
            }
            "uname" -> "Android API ${android.os.Build.VERSION.SDK_INT} (${android.os.Build.SUPPORTED_ABIS.joinToString()})"
            else -> "Unknown command '$cmd'. Type 'help'."
        }
        outputLog = (outputLog + "$ $cmdLine" + reply).takeLast(120)
    }

    Column(modifier = Modifier.fillMaxSize().background(palette.darkSurface)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back", tint = palette.onDarkSurface) }
            Text("Terminal · ${File(cwd).name}", style = MaterialTheme.typography.titleMedium, color = palette.onDarkSurface)
        }
        LazyColumn(
            modifier = Modifier.weight(1f).padding(horizontal = 14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            items(outputLog) { line ->
                Text(line, fontFamily = JetBrainsMonoFontFamily, style = MaterialTheme.typography.bodySmall, color = palette.onDarkSurface)
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedTextField(
                value = commandInput,
                onValueChange = { commandInput = it },
                placeholder = { Text("Enter command (e.g. ls, df)") },
                singleLine = true,
                modifier = Modifier.weight(1f),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Button(
                onClick = {
                    execute(commandInput)
                    commandInput = ""
                },
                colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = PureWhite),
            ) { Text("Run") }
        }
    }
}

@Composable
fun SimpleToolTopBar(title: String, onBack: () -> Unit) {
    val palette = LocalFileNodePalette.current
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back", tint = palette.primaryText)
        }
        Text(title, style = MaterialTheme.typography.headlineMedium, color = palette.primaryText)
    }
}
