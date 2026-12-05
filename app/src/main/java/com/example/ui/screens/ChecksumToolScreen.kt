package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Tag
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.FileNodeViewModel
import com.example.ui.components.NineDotLoadingIndicator
import com.example.ui.components.SectionHeaderLabel
import com.example.ui.components.SourceSelectionCard
import com.example.ui.components.ToolPickerPresets
import com.example.ui.components.pressScale
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalFileNodePalette
import com.example.ui.theme.LocalMotionConfig
import com.example.ui.theme.fileNodeSharedBounds
import com.example.util.FormatUtils
import java.io.File
import java.util.Locale

private data class FileChecksumEntry(
    val path: String,
    val hashes: Map<String, String> = emptyMap(),
    val error: String? = null,
)

@Composable
fun ChecksumToolScreen(
    viewModel: FileNodeViewModel,
    initialPaths: List<String> = emptyList(),
    onBack: () -> Unit,
) {
    val palette = LocalFileNodePalette.current
    val motion = LocalMotionConfig.current
    val haptic = LocalHapticFeedback.current
    val clipboard = LocalClipboardManager.current
    var selectedPaths by remember(initialPaths) {
        mutableStateOf(initialPaths.filter { File(it).isFile })
    }
    var expectedHash by remember { mutableStateOf("") }
    var isComputing by remember { mutableStateOf(false) }
    var results by remember { mutableStateOf<List<FileChecksumEntry>>(emptyList()) }

    LaunchedEffect(selectedPaths) {
        if (selectedPaths.isEmpty()) {
            results = emptyList()
            isComputing = false
            return@LaunchedEffect
        }
        isComputing = true
        val computed = ArrayList<FileChecksumEntry>(selectedPaths.size)
        for (p in selectedPaths) {
            val res = viewModel.fileEngine.computeChecksums(p)
            computed.add(
                res.fold(
                    onSuccess = { map -> FileChecksumEntry(path = p, hashes = map) },
                    onFailure = { e -> FileChecksumEntry(path = p, error = e.message ?: "Failed") },
                )
            )
        }
        results = computed
        isComputing = false
    }

    val normalizedExpected = expectedHash.trim().lowercase(Locale.US)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .fileNodeSharedBounds("tool_container_checksum", cornerRadius = 0.dp)
            .background(palette.primaryBg)
            .testTag("checksum_tool_screen"),
    ) {
        SimpleToolTopBar("Checksum & Integrity", onBack, sharedKey = "checksum")
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                SourceSelectionCard(
                    title = "Target Files",
                    emptyText = "Select files to compute MD5, SHA-1, SHA-256 & SHA-512",
                    selectedPaths = selectedPaths,
                    config = ToolPickerPresets.checksum(),
                    viewModel = viewModel,
                    icon = Icons.Outlined.Tag,
                    cardTestTag = "checksum_source_card",
                    onPathsChanged = { selectedPaths = it },
                )
            }

            item {
                OutlinedTextField(
                    value = expectedHash,
                    onValueChange = { expectedHash = it },
                    label = { Text("Verify Against Expected Checksum (Optional)") },
                    placeholder = { Text("Paste SHA-256, SHA-1, SHA-512, or MD5 hex") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("checksum_expected_input"),
                )
            }

            item {
                AnimatedVisibility(
                    visible = isComputing,
                    enter = expandVertically(motion.precisionSpring()) + fadeIn(motion.fastTween(140)),
                    exit = shrinkVertically(motion.fastTween(120)) + fadeOut(motion.fastTween(100)),
                ) {
                    NineDotLoadingIndicator(
                        size = 24.dp,
                        label = "Computing cryptographic digests...",
                        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                    )
                }
            }

            if (results.isNotEmpty()) {
                item {
                    SectionHeaderLabel("Computed Digests (${results.size})")
                }
            }

            items(results, key = { it.path }) { entry ->
                val f = File(entry.path)
                val matchedAlgo = if (normalizedExpected.isNotEmpty()) {
                    entry.hashes.entries.firstOrNull { it.value.lowercase(Locale.US) == normalizedExpected }?.key
                } else null

                Surface(
                    color = palette.cardBg,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .animateItem(),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = f.name,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = palette.primaryText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "${FormatUtils.formatBytes(f.length())} · ${f.parent ?: ""}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.secondaryText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            AnimatedVisibility(
                                visible = normalizedExpected.isNotEmpty() && entry.error == null,
                                enter = fadeIn(motion.fastTween(140)),
                                exit = fadeOut(motion.fastTween(100)),
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = if (matchedAlgo != null) Icons.Outlined.CheckCircle else Icons.Outlined.ErrorOutline,
                                        contentDescription = null,
                                        tint = if (matchedAlgo != null) palette.primaryText else palette.accent,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = if (matchedAlgo != null) "MATCH ($matchedAlgo)" else "MISMATCH",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = if (matchedAlgo != null) palette.primaryText else palette.accent,
                                    )
                                }
                            }
                        }

                        if (entry.error != null) {
                            Text(entry.error, style = MaterialTheme.typography.bodySmall, color = palette.accent)
                        } else {
                            entry.hashes.forEach { (algo, digest) ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .pressScale(pressedScale = 0.985f)
                                        .clickable {
                                            if (motion.hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            clipboard.setText(AnnotatedString(digest))
                                            viewModel.showMessage("$algo copied to clipboard")
                                        }
                                        .padding(vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(algo, style = MaterialTheme.typography.labelSmall, color = palette.secondaryText)
                                        Text(
                                            text = digest,
                                            fontFamily = JetBrainsMonoFontFamily,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = palette.primaryText,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            if (motion.hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            clipboard.setText(AnnotatedString(digest))
                                            viewModel.showMessage("$algo copied")
                                        },
                                        modifier = Modifier.pressScale(),
                                    ) {
                                        Icon(Icons.Outlined.ContentCopy, "Copy $algo", tint = palette.secondaryText, modifier = Modifier.size(17.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
