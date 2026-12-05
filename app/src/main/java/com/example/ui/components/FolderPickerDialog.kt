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
    UniversalFilePickerSheet(
        viewModel = viewModel,
        config = ToolPickerPresets.destinationFolder(toolId = "folder_picker", title = title),
        initialDirectory = initialPath,
        onDismiss = onDismiss,
        onConfirmSelection = { chosen ->
            chosen.firstOrNull()?.let(onFolderSelected)
        },
    )
}
