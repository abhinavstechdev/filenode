package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.outlined.AddToHomeScreen
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Widgets
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.FileNodeViewModel
import com.example.ui.components.SectionHeaderLabel
import com.example.ui.components.pressScale
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalFileNodePalette
import com.example.ui.theme.LocalMotionConfig
import com.example.ui.theme.PureWhite
import com.example.widgets.FileNodeWidgetType
import com.example.widgets.WidgetInstanceConfig
import com.example.widgets.WidgetLivePreviewCard
import com.example.widgets.WidgetPrefsStore
import com.example.widgets.WidgetUpdateCoordinator

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WidgetsSettingsScreen(
    viewModel: FileNodeViewModel,
    onBack: () -> Unit,
) {
    val palette = LocalFileNodePalette.current
    val motion = LocalMotionConfig.current
    val context = LocalContext.current
    val store = remember(context) { WidgetPrefsStore(context) }

    var privacy by remember { mutableStateOf(store.loadPrivacy()) }
    var snapshot by remember { mutableStateOf(store.loadSnapshot()) }
    var installedCounts by remember { mutableStateOf(WidgetUpdateCoordinator.getInstalledWidgetCounts(context)) }
    val canPin = remember(context) { WidgetUpdateCoordinator.canPinWidgets(context) }
    var previewTypeConfig by remember {
        mutableStateOf(
            FileNodeWidgetType.entries.associateWith { type ->
                WidgetInstanceConfig(appWidgetId = 0, type = type)
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.primaryBg),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BoxWrapper(modifier = Modifier.weight(1f)) {
                SimpleToolTopBar("Home Screen Widgets", onBack)
            }
            IconButton(
                onClick = {
                    viewModel.syncWidgetsNow()
                    snapshot = store.loadSnapshot()
                    installedCounts = WidgetUpdateCoordinator.getInstalledWidgetCounts(context)
                    viewModel.showMessage("Refreshed all installed FileNode widgets")
                },
                modifier = Modifier.pressScale(),
            ) {
                Icon(Icons.Outlined.Refresh, "Refresh Widgets", tint = palette.primaryText)
            }
        }

        LazyColumn(
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                Surface(
                    color = palette.darkSurface,
                    shape = RoundedCornerShape(22.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Outlined.Widgets, null, tint = palette.accent, modifier = Modifier.size(28.dp))
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "FileNode Bento Widgets",
                                style = MaterialTheme.typography.titleMedium,
                                color = palette.onDarkSurface,
                            )
                            Text(
                                "${installedCounts.values.sum()} active on Home Screen · ${if (canPin) "1-tap pin supported" else "Long-press launcher to add"}",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.onDarkSurfaceSecondary,
                            )
                        }
                    }
                }
            }

            item { SectionHeaderLabel("Available Widgets (7)") }

            items(FileNodeWidgetType.entries) { type ->
                val count = installedCounts[type] ?: 0
                val previewCfg = previewTypeConfig[type] ?: WidgetInstanceConfig(0, type)
                Surface(
                    color = palette.cardBg,
                    shape = RoundedCornerShape(22.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("widget_gallery_${type.id}"),
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    type.title,
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = palette.primaryText,
                                )
                                Text(
                                    "Default ${type.defaultSizeLabel} · Sizes ${type.supportedSizesLabel}",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = palette.secondaryText,
                                )
                            }
                            if (count > 0) {
                                Surface(
                                    color = palette.secondaryBg,
                                    shape = RoundedCornerShape(10.dp),
                                ) {
                                    Text(
                                        "$count active",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = palette.accent,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    )
                                }
                            }
                        }

                        Text(
                            type.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.secondaryText,
                        )

                        WidgetLivePreviewCard(
                            config = previewCfg,
                            snapshot = com.example.widgets.WidgetPreviewData.storageSnapshot,
                            privacy = privacy,
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            if (canPin) {
                                Button(
                                    onClick = {
                                        val pinned = WidgetUpdateCoordinator.requestPinWidget(context, type)
                                        if (!pinned) {
                                            viewModel.showMessage("Long-press your Home Screen → Widgets → FileNode to add ${type.title}")
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = PureWhite),
                                    modifier = Modifier.weight(1f).pressScale(),
                                ) {
                                    Icon(Icons.Outlined.AddToHomeScreen, null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Add to Home")
                                }
                            } else {
                                OutlinedButton(
                                    onClick = {
                                        viewModel.showMessage("Long-press Home Screen → Widgets → FileNode → ${type.title}")
                                    },
                                    modifier = Modifier.weight(1f).pressScale(),
                                ) {
                                    Text("How to Add")
                                }
                            }
                        }
                    }
                }
            }

            item { SectionHeaderLabel("Widget Privacy Controls") }

            item {
                Surface(color = palette.cardBg, shape = RoundedCornerShape(18.dp)) {
                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                        WidgetPrivacyToggle("Hide Filenames", privacy.hideFilenames) {
                            privacy = privacy.copy(hideFilenames = it)
                            store.savePrivacy(privacy)
                            WidgetUpdateCoordinator.refreshAllInstalledWidgets(context)
                        }
                        WidgetPrivacyToggle("Hide File Sizes", privacy.hideFileSizes) {
                            privacy = privacy.copy(hideFileSizes = it)
                            store.savePrivacy(privacy)
                            WidgetUpdateCoordinator.refreshAllInstalledWidgets(context)
                        }
                        WidgetPrivacyToggle("Hide Thumbnails", privacy.hideThumbnails) {
                            privacy = privacy.copy(hideThumbnails = it)
                            store.savePrivacy(privacy)
                            WidgetUpdateCoordinator.refreshAllInstalledWidgets(context)
                        }
                        WidgetPrivacyToggle("Exclude Hidden Files", privacy.excludeHiddenFiles) {
                            privacy = privacy.copy(excludeHiddenFiles = it)
                            store.savePrivacy(privacy)
                            WidgetUpdateCoordinator.refreshAllInstalledWidgets(context)
                        }
                        WidgetPrivacyToggle("Require Auth on Widget Open", privacy.requireAuthOnOpen) {
                            privacy = privacy.copy(requireAuthOnOpen = it)
                            store.savePrivacy(privacy)
                            WidgetUpdateCoordinator.refreshAllInstalledWidgets(context)
                        }
                    }
                }
            }

            item { SectionHeaderLabel("Refresh Interval") }

            item {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(15, 30, 60, 120).forEach { mins ->
                        FilterChip(
                            selected = snapshot.refreshIntervalMinutes == mins,
                            onClick = {
                                store.setRefreshIntervalMinutes(mins)
                                snapshot = store.loadSnapshot()
                            },
                            label = { Text("${mins}m") },
                            modifier = Modifier.pressScale(),
                        )
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(18.dp)) }
        }
    }
}

@Composable
private fun BoxWrapper(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    androidx.compose.foundation.layout.Box(modifier = modifier) { content() }
}

@Composable
private fun WidgetPrivacyToggle(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    val palette = LocalFileNodePalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = palette.primaryText, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
