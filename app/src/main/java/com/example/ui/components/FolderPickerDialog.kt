package com.example.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.FileNodeViewModel
import com.example.ui.theme.LocalFileNodePalette
import com.example.ui.theme.PureWhite
import java.io.File
import java.util.Locale

data class DeviceQuickFolder(
    val label: String,
    val path: String,
)

fun buildAvailableDeviceFolders(viewModel: FileNodeViewModel): List<DeviceQuickFolder> {
    val result = mutableListOf<DeviceQuickFolder>()
    val seen = HashSet<String>()

    viewModel.storageVolumes.value.filter { it.isAccessible }.forEach { vol ->
        if (seen.add(vol.path)) {
            result.add(DeviceQuickFolder(vol.name, vol.path))
        }
    }

    val primaryRoot = viewModel.fileEngine.getPrimaryStorageRoot()
    if (primaryRoot.exists() && primaryRoot.canRead()) {
        listOf("Download", "Documents", "Pictures", "Movies", "Music", "DCIM").forEach { name ->
            val sub = File(primaryRoot, name)
            if (sub.exists() && sub.isDirectory && sub.canRead() && seen.add(sub.absolutePath)) {
                result.add(DeviceQuickFolder(name, sub.absolutePath))
            }
        }
    }

    viewModel.preferences.value.bookmarks.forEach { bPath ->
        val f = File(bPath)
        if (f.exists() && f.isDirectory && f.canRead() && seen.add(f.absolutePath)) {
            result.add(DeviceQuickFolder(f.name.ifEmpty { bPath }, f.absolutePath))
        }
    }
    return result
}

@Composable
fun DeviceFolderPickerDialog(
    viewModel: FileNodeViewModel,
    initialPath: String,
    title: String = "Select Device Folder",
    onDismiss: () -> Unit,
    onFolderSelected: (String) -> Unit,
) {
    val palette = LocalFileNodePalette.current
    val volumes by viewModel.storageVolumes.collectAsStateWithLifecycle()
    val quickFolders = remember(volumes) { buildAvailableDeviceFolders(viewModel) }

    var browsingPath by remember(initialPath) {
        val f = File(initialPath)
        mutableStateOf(
            if (f.exists() && f.isDirectory && f.canRead()) f.absolutePath
            else viewModel.defaultAccessibleRoot()
        )
    }

    val subFolders = remember(browsingPath) {
        val dir = File(browsingPath)
        dir.listFiles()
            ?.filter { it.isDirectory && it.canRead() && !it.name.startsWith(".") }
            ?.sortedBy { it.name.lowercase(Locale.getDefault()) }
            ?: emptyList()
    }

    val canGoUp = remember(browsingPath) {
        val parent = File(browsingPath).parentFile
        parent != null && parent.canRead()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Quick-jump available storage & standard folders
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    contentPadding = PaddingValues(vertical = 4.dp),
                ) {
                    items(quickFolders) { q ->
                        val active = browsingPath == q.path
                        Surface(
                            color = if (active) palette.darkSurface else palette.cardBg,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { browsingPath = q.path },
                        ) {
                            Text(
                                text = q.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (active) palette.onDarkSurface else palette.primaryText,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Current folder header with Up navigation
                Surface(
                    color = palette.secondaryBg,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (canGoUp) {
                            IconButton(
                                onClick = {
                                    File(browsingPath).parentFile?.takeIf { it.canRead() }?.let {
                                        browsingPath = it.absolutePath
                                    }
                                },
                                modifier = Modifier.size(32.dp),
                            ) {
                                Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Parent folder", modifier = Modifier.size(18.dp))
                            }
                        } else {
                            Icon(Icons.Outlined.Storage, null, modifier = Modifier.padding(horizontal = 6.dp).size(18.dp))
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = browsingPath,
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                            color = palette.primaryText,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                if (subFolders.isEmpty()) {
                    Text(
                        text = "No readable subfolders here. Tap Select Folder to choose this path.",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.secondaryText,
                        modifier = Modifier.padding(vertical = 18.dp),
                    )
                } else {
                    LazyColumn(modifier = Modifier.height(230.dp)) {
                        items(subFolders, key = { it.absolutePath }) { sub ->
                            val count = sub.list()?.count { !it.startsWith(".") } ?: 0
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { browsingPath = sub.absolutePath }
                                    .padding(vertical = 10.dp, horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Outlined.Folder, null, tint = palette.primaryText, modifier = Modifier.size(20.dp))
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = sub.name,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                        color = palette.primaryText,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = "$count items",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = palette.secondaryText,
                                    )
                                }
                                Icon(Icons.Outlined.ChevronRight, null, tint = palette.secondaryText, modifier = Modifier.size(18.dp))
                            }
                            HorizontalDivider(color = palette.divider, thickness = 0.5.dp)
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onFolderSelected(browsingPath) },
                colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = PureWhite),
            ) {
                Text("Select Folder")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}
