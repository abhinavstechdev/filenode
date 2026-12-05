package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.snap
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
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
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.FileCategory
import com.example.ui.FileNodeViewModel
import com.example.ui.components.FileNodeEmptyState
import com.example.ui.components.NineDotLoadingIndicator
import com.example.ui.components.SectionHeaderLabel
import com.example.ui.components.StaggeredEntrance
import com.example.ui.components.iconForFile
import com.example.ui.components.pressScale
import com.example.ui.theme.LocalFileNodePalette
import com.example.ui.theme.LocalMotionConfig
import com.example.ui.theme.fileNodeSharedBounds
import com.example.util.FormatUtils
import kotlinx.coroutines.delay

@Composable
fun SearchScreen(
    viewModel: FileNodeViewModel,
    onBack: () -> Unit,
    onOpenFileViewer: (String) -> Unit,
    onNavigateToFolder: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalFileNodePalette.current
    val motion = LocalMotionConfig.current
    val haptic = LocalHapticFeedback.current
    val searchState by viewModel.searchState.collectAsStateWithLifecycle()
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()

    var query by remember { mutableStateOf(searchState.query) }
    var useRegex by remember { mutableStateOf(searchState.useRegex) }
    var searchContent by remember { mutableStateOf(searchState.searchInContent) }
    var includeHidden by remember { mutableStateOf(searchState.includeHidden) }
    var selectedCategory by remember { mutableStateOf(searchState.category) }
    var extFilter by remember { mutableStateOf(searchState.extensionFilter) }
    var minSizeMb by remember { mutableStateOf(searchState.minSizeMb) }
    var showSearchLoader by remember { mutableStateOf(false) }

    androidx.compose.runtime.LaunchedEffect(searchState.isSearching) {
        if (searchState.isSearching) {
            delay(130L)
            showSearchLoader = true
        } else {
            showSearchLoader = false
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(palette.primaryBg)
    ) {
        // Search Input Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack, modifier = Modifier.pressScale()) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back", tint = palette.primaryText)
            }
            OutlinedTextField(
                value = query,
                onValueChange = {
                    query = it
                    viewModel.runSearch(it, useRegex, searchContent, includeHidden, selectedCategory, extFilter, minSizeMb)
                },
                placeholder = { Text("Search files, regex, or text...") },
                singleLine = true,
                leadingIcon = { Icon(Icons.Outlined.Search, null) },
                trailingIcon = {
                    AnimatedVisibility(
                        visible = query.isNotEmpty(),
                        enter = fadeIn(motion.fastTween(140)),
                        exit = fadeOut(motion.fastTween(100)),
                    ) {
                        IconButton(onClick = { query = "" }) {
                            Icon(Icons.Outlined.Close, "Clear")
                        }
                    }
                },
                modifier = Modifier
                    .weight(1f)
                    .fileNodeSharedBounds("search_bar_shared", cornerRadius = 16.dp)
                    .testTag("search_input_field"),
            )
            IconButton(
                onClick = {
                    if (motion.hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    viewModel.runSearch(query, useRegex, searchContent, includeHidden, selectedCategory, extFilter, minSizeMb, saveQuery = true)
                    viewModel.showMessage("Search saved")
                },
                modifier = Modifier.pressScale(),
            ) {
                Icon(Icons.Outlined.BookmarkAdd, "Save search", tint = palette.primaryText)
            }
        }

        // Search Mode & Filters
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                FilterChip(
                    selected = useRegex,
                    onClick = {
                        useRegex = !useRegex
                        viewModel.runSearch(query, useRegex, searchContent, includeHidden, selectedCategory, extFilter, minSizeMb)
                    },
                    label = { Text("Regex") },
                    modifier = Modifier.pressScale(),
                )
            }
            item {
                FilterChip(
                    selected = searchContent,
                    onClick = {
                        searchContent = !searchContent
                        viewModel.runSearch(query, useRegex, searchContent, includeHidden, selectedCategory, extFilter, minSizeMb)
                    },
                    label = { Text("Doc Content") },
                    modifier = Modifier.pressScale(),
                )
            }
            item {
                FilterChip(
                    selected = includeHidden,
                    onClick = {
                        includeHidden = !includeHidden
                        viewModel.runSearch(query, useRegex, searchContent, includeHidden, selectedCategory, extFilter, minSizeMb)
                    },
                    label = { Text("Hidden") },
                    modifier = Modifier.pressScale(),
                )
            }
            items(FileCategory.entries) { cat ->
                FilterChip(
                    selected = selectedCategory == cat,
                    onClick = {
                        selectedCategory = cat
                        viewModel.runSearch(query, useRegex, searchContent, includeHidden, selectedCategory, extFilter, minSizeMb)
                    },
                    label = { Text(cat.label) },
                    modifier = Modifier.pressScale(),
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedTextField(
                value = extFilter,
                onValueChange = { extFilter = it },
                label = { Text("Extension (e.g. pdf)") },
                singleLine = true,
                modifier = Modifier.weight(1f),
            )
            OutlinedTextField(
                value = minSizeMb,
                onValueChange = { minSizeMb = it },
                label = { Text("Min MB") },
                singleLine = true,
                modifier = Modifier.weight(0.6f),
            )
        }

        if (searchState.isSearching && showSearchLoader) {
            NineDotLoadingIndicator(
                size = 22.dp,
                label = "Searching files...",
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
            )
        }

        val searchViewState = when {
            query.isBlank() && searchState.results.isEmpty() -> 0
            !searchState.isSearching && searchState.results.isEmpty() -> 1
            else -> 2
        }

        AnimatedContent(
            targetState = searchViewState,
            transitionSpec = {
                if (motion.effectivelyReduced) {
                    fadeIn(snap()) togetherWith fadeOut(snap())
                } else {
                    fadeIn(motion.fastTween(160)) togetherWith fadeOut(motion.fastTween(110))
                }
            },
            label = "searchBodyState",
            modifier = Modifier.weight(1f),
        ) { viewState ->
            when (viewState) {
                0 -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (prefs.savedSearches.isNotEmpty()) {
                            item { SectionHeaderLabel("Saved Searches") }
                            items(prefs.savedSearches) { saved ->
                                StaggeredEntrance(index = 0, playAnimation = true) {
                                    Surface(
                                        color = palette.cardBg,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .pressScale()
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable {
                                                query = saved
                                                viewModel.runSearch(saved, useRegex, searchContent, includeHidden, selectedCategory, extFilter, minSizeMb)
                                            },
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text(saved, modifier = Modifier.weight(1f), color = palette.primaryText)
                                            IconButton(onClick = { viewModel.removeSavedSearch(saved) }, modifier = Modifier.size(24.dp)) {
                                                Icon(Icons.Outlined.Close, "Remove", tint = palette.secondaryText, modifier = Modifier.size(16.dp))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        if (prefs.recentSearches.isNotEmpty()) {
                            item {
                                Spacer(modifier = Modifier.height(6.dp))
                                SectionHeaderLabel("Recent Searches")
                            }
                            items(prefs.recentSearches) { recent ->
                                StaggeredEntrance(index = 1, playAnimation = true) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .pressScale(pressedScale = 0.985f)
                                            .clickable {
                                                query = recent
                                                viewModel.runSearch(recent, useRegex, searchContent, includeHidden, selectedCategory, extFilter, minSizeMb)
                                            }
                                            .padding(vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Icon(Icons.Outlined.Search, null, tint = palette.secondaryText, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Text(recent, color = palette.primaryText)
                                    }
                                }
                            }
                        }
                    }
                }
                1 -> {
                    FileNodeEmptyState(
                        icon = Icons.Outlined.SearchOff,
                        title = "No matching files",
                        subtitle = "Try broadening your query, extension, or category filters.",
                        actionLabel = "Clear Query",
                        onAction = { query = "" },
                    )
                }
                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        item {
                            val locs = searchState.searchedLocations.size
                            val restricted = searchState.inaccessibleLocations.size
                            Text(
                                text = "${searchState.results.size} result(s) across $locs root(s)" +
                                    if (restricted > 0) " · $restricted restricted folder(s) skipped" else "",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.secondaryText,
                            )
                        }

                        items(searchState.results, key = { it.path }) { item ->
                            Column(modifier = Modifier.animateItem()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .pressScale(pressedScale = 0.985f)
                                        .clickable {
                                            if (item.isDirectory) onNavigateToFolder(item.path)
                                            else onOpenFileViewer(item.path)
                                        }
                                        .padding(vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        imageVector = iconForFile(item.isDirectory, item.category, item.extension),
                                        contentDescription = item.name,
                                        tint = palette.primaryText,
                                        modifier = Modifier.size(22.dp),
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = item.name,
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = palette.primaryText,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = "${item.parentPath} · ${FormatUtils.formatBytes(item.sizeBytes)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = palette.secondaryText,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                                HorizontalDivider(color = palette.divider, thickness = 0.5.dp)
                            }
                        }
                    }
                }
            }
        }
    }
}
