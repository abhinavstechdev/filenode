package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.ListDensity
import com.example.data.model.ViewMode
import com.example.ui.FileNodeViewModel
import com.example.ui.components.SectionHeaderLabel
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.FileNodeRed
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalFileNodePalette
import kotlinx.coroutines.launch

val AccentChoices = listOf(
    "Nothing Red" to FileNodeRed,
    "Signal Orange" to Color(0xFFFF5A1F),
    "Industrial Amber" to Color(0xFFE09F1F),
    "Monochrome Slate" to Color(0xFF545454),
)

@Composable
fun SettingsScreen(
    viewModel: FileNodeViewModel,
    onBack: () -> Unit,
    onRequestAllFilesPermission: () -> Unit,
) {
    val palette = LocalFileNodePalette.current
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val hasAllAccess by viewModel.hasAllFilesAccess.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var exportedJson by remember { mutableStateOf<String?>(null) }
    var showResetVaultConfirm by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize().background(palette.primaryBg)) {
        SimpleToolTopBar("Settings", onBack)
        LazyColumn(
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { SectionHeaderLabel("Appearance") }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppThemeMode.entries.forEach { mode ->
                        FilterChip(
                            selected = prefs.themeMode == mode,
                            onClick = { viewModel.setThemeMode(mode) },
                            label = { Text(mode.label.split(" ").last()) },
                        )
                    }
                }
            }
            item {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text("Accent", style = MaterialTheme.typography.bodyMedium, color = palette.primaryText, modifier = Modifier.weight(1f))
                    AccentChoices.forEachIndexed { idx, (_, color) ->
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(color)
                                .clickable { viewModel.setAccentIndex(idx) },
                        ) {
                            if (prefs.accentIndex == idx) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .align(Alignment.Center)
                                        .clip(CircleShape)
                                        .background(Color.White)
                                )
                            }
                        }
                    }
                }
            }
            item {
                SettingSwitchRow("Dot-Matrix Clock on Home", "Display clock & dot pattern", prefs.showClock) {
                    viewModel.updateBooleanPref("show_clock", it)
                }
                SettingSwitchRow("Reduced Motion", "Minimize transition animations", prefs.reducedMotion) {
                    viewModel.updateBooleanPref("reduced_motion", it)
                }
                SettingSwitchRow("Haptic Feedback", "Subtle tactile response on tabs", prefs.hapticFeedback) {
                    viewModel.updateBooleanPref("haptic_feedback", it)
                }
            }

            item {
                HorizontalDivider(color = palette.divider)
                Spacer(modifier = Modifier.height(4.dp))
                SectionHeaderLabel("File Explorer")
            }
            item {
                Text("List Density", style = MaterialTheme.typography.bodyMedium, color = palette.primaryText)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ListDensity.entries.forEach { d ->
                        FilterChip(
                            selected = prefs.listDensity == d,
                            onClick = { viewModel.setListDensity(d) },
                            label = { Text(d.label) },
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text("Default View Mode", style = MaterialTheme.typography.bodyMedium, color = palette.primaryText)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(ViewMode.STANDARD_LIST, ViewMode.GRID, ViewMode.DUAL_PANEL).forEach { m ->
                        FilterChip(
                            selected = prefs.viewMode == m,
                            onClick = { viewModel.setViewMode(m) },
                            label = { Text(m.label) },
                        )
                    }
                }
            }
            item {
                SettingSwitchRow("Show Hidden Files", "Display dotfiles and .nomedia", prefs.showHiddenFiles) {
                    viewModel.updateBooleanPref("show_hidden", it)
                }
                SettingSwitchRow("Show File Extensions", "Keep extensions visible in lists", prefs.showExtensions) {
                    viewModel.updateBooleanPref("show_extensions", it)
                }
                SettingSwitchRow("Show Image Thumbnails", "Render preview thumbnails", prefs.showThumbnails) {
                    viewModel.updateBooleanPref("show_thumbnails", it)
                }
                SettingSwitchRow("Folders First", "Always group folders above files", prefs.foldersFirst) {
                    viewModel.updateBooleanPref("folders_first", it)
                }
                SettingSwitchRow("Storage Footer in Files", "Compact capacity bar at bottom", prefs.showStorageFooter) {
                    viewModel.updateBooleanPref("show_storage_footer", it)
                }
            }

            item {
                HorizontalDivider(color = palette.divider)
                Spacer(modifier = Modifier.height(4.dp))
                SectionHeaderLabel("Privacy & Security")
            }
            item {
                SettingSwitchRow("Safety Mode", "Warn before deleting config or system files", prefs.safetyMode) {
                    viewModel.updateBooleanPref("safety_mode", it)
                }
                SettingSwitchRow("Use Recycle Bin", "Move deleted files to trash before permanent wipe", prefs.useRecycleBin) {
                    viewModel.updateBooleanPref("use_recycle_bin", it)
                }
                SettingSwitchRow("Biometric Vault Unlock", "Allow fingerprint / face unlock", prefs.vaultBiometricEnabled) {
                    viewModel.setBiometricEnabled(it)
                }
                SettingSwitchRow("Sensitive Preview Protection", "Block screenshots & app switcher previews in Vault", prefs.vaultSensitivePreviewProtection) {
                    viewModel.updateBooleanPref("vault_preview_protect", it)
                }
                SettingSwitchRow("Disguised Vault Title", "Show neutral label on lock screen", prefs.vaultDisguisedMode) {
                    viewModel.updateBooleanPref("vault_disguised", it)
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text("Vault Auto-Lock Timeout", style = MaterialTheme.typography.bodyMedium, color = palette.primaryText)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(30 to "30s", 60 to "1m", 300 to "5m", 0 to "Manual").forEach { (sec, lbl) ->
                        FilterChip(
                            selected = prefs.vaultAutoLockSeconds == sec,
                            onClick = { viewModel.setVaultAutoLock(sec) },
                            label = { Text(lbl) },
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    color = palette.cardBg,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { showResetVaultConfirm = true }
                        .testTag("settings_reset_vault_card"),
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            "Reset Private Vault",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = palette.accent,
                        )
                        Text(
                            "Clear vault credentials and encrypted containers to initialize a fresh vault",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.secondaryText,
                        )
                    }
                }
            }

            item {
                HorizontalDivider(color = palette.divider)
                Spacer(modifier = Modifier.height(4.dp))
                SectionHeaderLabel("Permissions & Preferences Data")
            }
            item {
                Surface(
                    color = palette.cardBg,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().clickable(onClick = onRequestAllFilesPermission),
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            "All Files Access: ${if (hasAllAccess) "Granted" else "Not Granted"}",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        )
                        Text(
                            "Tap to open system All Files Access settings for FileNode.",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.secondaryText,
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                TextButton(onClick = {
                    scope.launch { exportedJson = viewModel.prefsRepo.exportSettingsJson() }
                }) {
                    Text("Export Settings JSON", color = palette.accent)
                }
            }
        }
    }

    if (exportedJson != null) {
        AlertDialog(
            onDismissRequest = { exportedJson = null },
            title = { Text("Exported Settings JSON") },
            text = {
                Text(exportedJson!!, fontFamily = JetBrainsMonoFontFamily, style = MaterialTheme.typography.bodySmall)
            },
            confirmButton = {
                TextButton(onClick = { exportedJson = null }) { Text("Close") }
            },
        )
    }

    if (showResetVaultConfirm) {
        AlertDialog(
            onDismissRequest = { showResetVaultConfirm = false },
            title = { Text("Reset Private Vault?") },
            text = {
                Text("Erases all vault credentials and encrypted vault files on this device so you can set up a fresh Private Vault from scratch.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showResetVaultConfirm = false
                        viewModel.resetEntireVaultForFreshSetup()
                    },
                ) { Text("Reset Vault", color = palette.accent) }
            },
            dismissButton = {
                TextButton(onClick = { showResetVaultConfirm = false }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val palette = LocalFileNodePalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold), color = palette.primaryText)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = palette.secondaryText)
        }
        Spacer(modifier = Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
