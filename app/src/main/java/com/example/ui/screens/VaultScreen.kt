package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Backspace
import androidx.compose.material.icons.automirrored.outlined.DriveFileMove
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Shield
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
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.engine.VaultAuthMethod
import com.example.data.engine.VaultSessionType
import com.example.data.model.FileCategory
import com.example.data.model.VaultItem
import com.example.ui.FileNodeViewModel
import com.example.ui.components.AnimatedCountLabel
import com.example.ui.components.ContextAwareFabMenu
import com.example.ui.components.FabMenuAction
import com.example.ui.components.FileNodeAnimatedChip
import com.example.ui.components.FileNodeEmptyState
import com.example.ui.components.NineDotLoadingIndicator
import com.example.ui.components.PatternLockView
import com.example.ui.components.PickerFilterSpec
import com.example.ui.components.PickerSelectionMode
import com.example.ui.components.ToolPickerConfig
import com.example.ui.components.UniversalFilePickerSheet
import com.example.ui.components.iconForFile
import com.example.ui.components.pressScale
import com.example.ui.components.rememberHorizontalShakeOffset
import com.example.ui.theme.LocalFileNodePalette
import com.example.ui.theme.LocalMotionConfig
import com.example.ui.theme.PureWhite
import com.example.ui.theme.fileNodeSharedBounds
import com.example.ui.theme.fileNodeSharedElement
import com.example.util.FormatUtils
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun VaultScreen(
    viewModel: FileNodeViewModel,
    onRequestImportFile: () -> Unit,
    onRequestImportToDecoy: (folderName: String) -> Unit,
    onOpenDecryptedPreview: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalFileNodePalette.current
    val motion = LocalMotionConfig.current
    val haptic = LocalHapticFeedback.current
    val context = LocalContext.current
    val vaultState by viewModel.vaultState.collectAsStateWithLifecycle()
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    var authMethod by remember(prefs.vaultPrimaryAuthMethod) {
        mutableStateOf(
            runCatching { VaultAuthMethod.valueOf(prefs.vaultPrimaryAuthMethod) }.getOrDefault(VaultAuthMethod.PIN)
        )
    }
    var pinInput by remember { mutableStateOf("") }
    var deleteConfirmItem by remember { mutableStateOf<VaultItem?>(null) }
    var showVaultSettingsSheet by remember { mutableStateOf(false) }
    var showChangeCredentialDialog by remember { mutableStateOf(false) }
    var showOwnerVerifyDialog by remember { mutableStateOf(false) }
    var showConcealedConsole by remember { mutableStateOf(false) }
    var showNewFolderDialog by remember { mutableStateOf(false) }
    var showMoveFolderDialog by remember { mutableStateOf(false) }
    var showImportFolderPicker by remember { mutableStateOf(false) }
    var fabExpanded by remember { mutableStateOf(false) }
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }

    val shakeOffset = rememberHorizontalShakeOffset(vaultState.failedAuthShakeTick)
    LaunchedEffect(vaultState.failedAuthShakeTick) {
        if (vaultState.failedAuthShakeTick > 0 && motion.hapticsEnabled) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        }
    }

    LaunchedEffect(vaultState.lockoutUntilMillis) {
        while (vaultState.lockoutUntilMillis > System.currentTimeMillis()) {
            nowMillis = System.currentTimeMillis()
            delay(1000L)
        }
        nowMillis = System.currentTimeMillis()
    }

    val biometricAvailable = remember(context) {
        BiometricManager.from(context).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK) ==
            BiometricManager.BIOMETRIC_SUCCESS
    }

    fun triggerBiometric() {
        val activity = context as? FragmentActivity ?: return
        val executor = ContextCompat.getMainExecutor(context)
        val prompt = BiometricPrompt(
            activity,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    viewModel.unlockVaultViaBiometric()
                }
            },
        )
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle("Unlock Private Vault")
            .setSubtitle("Verify your identity to access encrypted files")
            .setNegativeButtonText("Use Credential")
            .build()
        prompt.authenticate(info)
    }

    // Concealed Owner Console (Strictly Genuine + Owner Verified)
    if (showConcealedConsole && vaultState.isUnlocked && vaultState.sessionType == VaultSessionType.GENUINE && vaultState.ownerVerifiedForSecurity) {
        BackHandler {
            showConcealedConsole = false
            viewModel.closeConcealedSecuritySettings()
        }
        ConcealedSecurityScreen(
            viewModel = viewModel,
            onRequestImportToDecoy = onRequestImportToDecoy,
            onClose = {
                showConcealedConsole = false
                viewModel.closeConcealedSecuritySettings()
            },
        )
    } else {
        AnimatedContent(
            targetState = vaultState.isUnlocked,
            transitionSpec = {
                if (motion.effectivelyReduced || !targetState) {
                    // Instant content wipe on lock; reduced mode always snaps
                    fadeIn(snap()) togetherWith fadeOut(snap())
                } else {
                    // Strictly symmetric timing & visuals for Genuine and Decoy unlocks
                    (fadeIn(motion.fastTween(200)) + scaleIn(motion.precisionSpring(), initialScale = 0.97f))
                        .togetherWith(fadeOut(motion.fastTween(140)))
                }
            },
            label = "vaultLockStateTransition",
        ) { unlocked ->
            if (!unlocked) {
        val remainingLockSec = ((vaultState.lockoutUntilMillis - nowMillis) / 1000L).coerceAtLeast(0L)
        val isLockedOut = remainingLockSec > 0L

        BoxWithConstraints(
            modifier = modifier
                .fillMaxSize()
                .fileNodeSharedBounds("bento_container_vault", cornerRadius = 0.dp)
                .background(palette.primaryBg),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = maxHeight)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.graphicsLayer { translationX = shakeOffset },
            ) {
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    color = palette.darkSurface,
                    shape = CircleShape,
                    modifier = Modifier.size(68.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Outlined.Shield,
                            contentDescription = "Private Vault",
                            tint = palette.onDarkSurface,
                            modifier = Modifier
                                .size(32.dp)
                                .fileNodeSharedElement("bento_icon_vault"),
                        )
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = if (prefs.vaultDisguisedMode) "Diagnostic Storage" else "Private Vault",
                    style = MaterialTheme.typography.headlineMedium,
                    color = palette.primaryText,
                    modifier = Modifier.fileNodeSharedElement("bento_title_vault"),
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = if (vaultState.isSetupComplete) {
                        "AES-256-GCM Encrypted · Isolated storage"
                    } else {
                        "Set a PIN, password, or pattern to initialize AES-256 encryption"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.secondaryText,
                )

                Spacer(modifier = Modifier.height(14.dp))

                // Minimal auth method selector (PIN / Password / Pattern) — zero mention of duress
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    VaultAuthMethod.entries.forEach { method ->
                        FilterChip(
                            selected = authMethod == method,
                            onClick = {
                                authMethod = method
                                pinInput = ""
                            },
                            label = { Text(method.label) },
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                when (authMethod) {
                    VaultAuthMethod.PIN -> {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            val dotCount = maxOf(4, pinInput.length)
                            repeat(dotCount.coerceAtMost(8)) { idx ->
                                val filled = idx < pinInput.length
                                val dotScale by animateFloatAsState(
                                    targetValue = if (filled) 1.18f else 0.9f,
                                    animationSpec = if (motion.effectivelyReduced) snap() else motion.precisionSpring(lowBounce = true),
                                    label = "pinDot_$idx",
                                )
                                Box(
                                    modifier = Modifier
                                        .size(14.dp)
                                        .graphicsLayer {
                                            scaleX = dotScale
                                            scaleY = dotScale
                                        }
                                        .clip(CircleShape)
                                        .background(if (filled) palette.accent else palette.divider)
                                )
                            }
                        }
                    }
                    VaultAuthMethod.PASSWORD -> {
                        OutlinedTextField(
                            value = pinInput,
                            onValueChange = { pinInput = it },
                            label = { Text("Vault Password") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            enabled = !isLockedOut,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Button(
                            onClick = {
                                if (pinInput.length >= 4 && !isLockedOut) {
                                    if (motion.hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    if (vaultState.isSetupComplete) viewModel.unlockVaultWithCredential(pinInput)
                                    else viewModel.setupPrimaryVault(pinInput, VaultAuthMethod.PASSWORD)
                                    pinInput = ""
                                }
                            },
                            enabled = !isLockedOut && pinInput.length >= 4,
                            colors = ButtonDefaults.buttonColors(containerColor = palette.darkSurface, contentColor = palette.onDarkSurface),
                            modifier = Modifier.fillMaxWidth().pressScale(enabled = !isLockedOut && pinInput.length >= 4),
                        ) {
                            Text(if (vaultState.isSetupComplete) "Unlock" else "Initialize Vault")
                        }
                    }
                    VaultAuthMethod.PATTERN -> {
                        Text(
                            text = if (isLockedOut) "Locked · Wait ${remainingLockSec}s" else "Draw pattern (at least 4 dots)",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.secondaryText,
                        )
                    }
                }

                if (isLockedOut) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Too many incorrect attempts. Try again in ${remainingLockSec}s",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.accent,
                    )
                } else {
                    vaultState.errorMessage?.let { err ->
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(err, style = MaterialTheme.typography.bodySmall, color = palette.accent)
                    }
                }
            }

            if (authMethod == VaultAuthMethod.PIN) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    val rows = listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"))
                    rows.forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                            row.forEach { digit ->
                                KeypadButton(label = digit, enabled = !isLockedOut) {
                                    if (pinInput.length < 8) pinInput += digit
                                }
                            }
                        }
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(
                            onClick = {
                                if (pinInput.isNotEmpty()) {
                                    if (motion.hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    pinInput = pinInput.dropLast(1)
                                }
                            },
                            modifier = Modifier.size(66.dp).pressScale(enabled = pinInput.isNotEmpty()),
                        ) {
                            Icon(Icons.AutoMirrored.Outlined.Backspace, "Backspace", tint = palette.primaryText)
                        }
                        KeypadButton(label = "0", enabled = !isLockedOut) {
                            if (pinInput.length < 8) pinInput += "0"
                        }
                        Surface(
                            color = if (pinInput.length >= 4 && !isLockedOut) palette.accent else palette.cardBg,
                            shape = CircleShape,
                            modifier = Modifier
                                .size(66.dp)
                                .pressScale(enabled = pinInput.length >= 4 && !isLockedOut, pressedScale = 0.92f)
                                .clip(CircleShape)
                                .clickable(enabled = pinInput.length >= 4 && !isLockedOut) {
                                    if (motion.hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    if (vaultState.isSetupComplete) viewModel.unlockVaultWithCredential(pinInput)
                                    else viewModel.setupPrimaryVault(pinInput, VaultAuthMethod.PIN)
                                    pinInput = ""
                                }
                                .testTag("vault_unlock_button"),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.Outlined.LockOpen,
                                    "Unlock",
                                    tint = if (pinInput.length >= 4 && !isLockedOut) PureWhite else palette.secondaryText,
                                )
                            }
                        }
                    }
                }
            } else if (authMethod == VaultAuthMethod.PATTERN) {
                PatternLockView(
                    size = 232.dp,
                    onPatternComplete = { pattern ->
                        if (!isLockedOut) {
                            if (vaultState.isSetupComplete) viewModel.unlockVaultWithCredential(pattern)
                            else viewModel.setupPrimaryVault(pattern, VaultAuthMethod.PATTERN)
                        }
                    },
                )
            } else {
                Spacer(modifier = Modifier.height(12.dp))
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (vaultState.isSetupComplete) "AES-256 Protected" else "First-Time Setup",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.secondaryText,
                )
                if (vaultState.isSetupComplete && biometricAvailable && prefs.vaultBiometricEnabled && !isLockedOut) {
                    TextButton(
                        onClick = {
                            if (motion.hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            triggerBiometric()
                        },
                        modifier = Modifier.pressScale(),
                    ) {
                        Icon(Icons.Outlined.Fingerprint, null, tint = palette.accent, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Biometric", color = palette.accent)
                    }
                }
            }
        }
        }
            } else {
        // Unlocked Vault — 100% visually identical timing & layout in Genuine & Decoy sessions
        val folderItems = remember(vaultState.items, vaultState.currentFolder, vaultState.selectedCategory, vaultState.searchQuery) {
            vaultState.items.filter { item ->
                val inFolder = item.folderName == vaultState.currentFolder
                val inCat = vaultState.selectedCategory == FileCategory.ALL || item.category == vaultState.selectedCategory
                val inQuery = vaultState.searchQuery.isBlank() ||
                    item.originalName.contains(vaultState.searchQuery, ignoreCase = true)
                inFolder && inCat && inQuery
            }
        }
        val categories = listOf(
            FileCategory.ALL,
            FileCategory.IMAGES,
            FileCategory.VIDEOS,
            FileCategory.DOCUMENTS,
            FileCategory.AUDIO,
            FileCategory.ARCHIVES,
        )

        Box(
            modifier = modifier
                .fillMaxSize()
                .fileNodeSharedBounds("bento_container_vault", cornerRadius = 0.dp)
                .background(palette.primaryBg),
        ) {
        Column(
            modifier = Modifier.fillMaxSize()
        ) {
            // Header — Discreet long-press on Shield opens Owner Verification ONLY in Genuine Vault
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .combinedClickable(
                            onClick = {},
                            onLongClick = {
                                if (vaultState.sessionType == VaultSessionType.GENUINE) {
                                    showOwnerVerifyDialog = true
                                }
                            },
                        )
                        .padding(4.dp)
                        .testTag("vault_shield_button")
                ) {
                    Icon(Icons.Outlined.Shield, null, tint = palette.accent, modifier = Modifier.size(24.dp))
                }
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Private Vault", style = MaterialTheme.typography.headlineMedium, color = palette.primaryText)
                    Text(
                        "${vaultState.items.size} AES-256 encrypted file(s)",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.secondaryText,
                    )
                }
                IconButton(
                    onClick = {
                        if (motion.hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        showVaultSettingsSheet = true
                    },
                    modifier = Modifier.pressScale(),
                ) {
                    Icon(Icons.Outlined.Settings, "Vault Settings", tint = palette.primaryText)
                }
                IconButton(
                    onClick = {
                        if (motion.hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        viewModel.exportVaultBackup()
                    },
                    modifier = Modifier.pressScale(),
                ) {
                    Icon(Icons.Outlined.Backup, "Backup Vault", tint = palette.primaryText)
                }
                IconButton(
                    onClick = {
                        if (motion.hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        viewModel.lockVault()
                    },
                    modifier = Modifier.pressScale().testTag("vault_lock_button"),
                ) {
                    Icon(Icons.Outlined.Lock, "Lock Vault", tint = palette.primaryText)
                }
            }

            // Bento Action & Folder Summary Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Button(
                    onClick = {
                        if (motion.hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onRequestImportFile()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = PureWhite),
                    modifier = Modifier.weight(1f).pressScale(),
                ) {
                    Icon(Icons.Outlined.Add, null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Encrypt & Import")
                }
                OutlinedButton(
                    onClick = {
                        if (motion.hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        showNewFolderDialog = true
                    },
                    modifier = Modifier.pressScale(),
                ) {
                    Icon(Icons.Outlined.CreateNewFolder, null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Folder")
                }
            }

            // Search inside vault
            OutlinedTextField(
                value = vaultState.searchQuery,
                onValueChange = { viewModel.setVaultSearchQuery(it) },
                placeholder = { Text("Search encrypted files...") },
                leadingIcon = { Icon(Icons.Outlined.Search, null) },
                trailingIcon = {
                    AnimatedVisibility(
                        visible = vaultState.searchQuery.isNotEmpty(),
                        enter = if (motion.effectivelyReduced) fadeIn(snap()) else fadeIn(motion.fastTween(140)),
                        exit = if (motion.effectivelyReduced) fadeOut(snap()) else fadeOut(motion.fastTween(100)),
                    ) {
                        IconButton(onClick = { viewModel.setVaultSearchQuery("") }, modifier = Modifier.pressScale()) {
                            Icon(Icons.Outlined.Close, "Clear search")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
            )

            // Vault Folders strip
            LazyRow(
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(vaultState.folders) { folder ->
                    val active = vaultState.currentFolder == folder
                    FileNodeAnimatedChip(
                        label = folder,
                        icon = Icons.Outlined.Folder,
                        selected = active,
                        onClick = { viewModel.setVaultFolder(folder) },
                    )
                }
            }

            // Category Filter Chips
            LazyRow(
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(categories) { cat ->
                    val sel = cat == vaultState.selectedCategory
                    FileNodeAnimatedChip(
                        label = cat.label,
                        selected = sel,
                        onClick = { viewModel.setVaultCategoryFilter(cat) },
                    )
                }
            }

            // Multi-select bar
            AnimatedVisibility(
                visible = vaultState.selectedIds.isNotEmpty(),
                enter = if (motion.effectivelyReduced) fadeIn(snap()) else (fadeIn(motion.fastTween(160)) + expandVertically(motion.precisionSpring())),
                exit = if (motion.effectivelyReduced) fadeOut(snap()) else (fadeOut(motion.fastTween(120)) + shrinkVertically(motion.precisionSpring())),
            ) {
                Surface(
                    color = palette.darkSurface,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 4.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AnimatedCountLabel(
                            count = vaultState.selectedIds.size,
                            suffix = " selected",
                            style = MaterialTheme.typography.labelLarge,
                            color = palette.onDarkSurface,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(onClick = { showMoveFolderDialog = true }, modifier = Modifier.pressScale()) {
                            Icon(Icons.AutoMirrored.Outlined.DriveFileMove, "Move to folder", tint = palette.onDarkSurface)
                        }
                        IconButton(onClick = { viewModel.exportSelectedFromVault(viewModel.defaultAccessibleRoot()) }, modifier = Modifier.pressScale()) {
                            Icon(Icons.Outlined.Download, "Export selected", tint = palette.onDarkSurface)
                        }
                        IconButton(onClick = { viewModel.deleteSelectedFromVault() }, modifier = Modifier.pressScale()) {
                            Icon(Icons.Outlined.DeleteForever, "Shred selected", tint = palette.accent)
                        }
                        IconButton(onClick = { viewModel.clearVaultSelection() }, modifier = Modifier.pressScale()) {
                            Icon(Icons.Outlined.Close, "Clear selection", tint = palette.onDarkSurface)
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = vaultState.isProcessing,
                enter = if (motion.effectivelyReduced) fadeIn(snap()) else fadeIn(motion.fastTween(140)),
                exit = if (motion.effectivelyReduced) fadeOut(snap()) else fadeOut(motion.fastTween(100)),
            ) {
                NineDotLoadingIndicator(
                    size = 22.dp,
                    label = "Processing encrypted files...",
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
                )
            }

            AnimatedContent(
                targetState = folderItems.isEmpty(),
                transitionSpec = {
                    if (motion.effectivelyReduced) {
                        fadeIn(snap()) togetherWith fadeOut(snap())
                    } else {
                        fadeIn(motion.fastTween(180)) togetherWith fadeOut(motion.fastTween(130))
                    }
                },
                modifier = Modifier.weight(1f).fillMaxWidth(),
                label = "vaultItemsState",
            ) { empty ->
                if (empty) {
                    FileNodeEmptyState(
                        icon = Icons.Outlined.Shield,
                        title = "No files in ${vaultState.currentFolder}",
                        subtitle = "Import files here or use 'Move to Vault' from Files to encrypt with AES-256-GCM.",
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 24.dp),
                    ) {
                        items(folderItems, key = { it.id }) { item ->
                            val isSelected = item.id in vaultState.selectedIds
                            Column(modifier = Modifier.animateItem()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .pressScale(pressedScale = 0.985f)
                                        .background(if (isSelected) palette.cardBg else palette.primaryBg)
                                        .combinedClickable(
                                            onClick = {
                                                if (vaultState.selectedIds.isNotEmpty()) {
                                                    if (motion.hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    viewModel.toggleVaultItemSelection(item.id)
                                                } else {
                                                    scope.launch {
                                                        viewModel.decryptVaultPreviewFile(item)
                                                            .onSuccess { onOpenDecryptedPreview(it.absolutePath) }
                                                            .onFailure { viewModel.showMessage(it.message ?: "Unable to decrypt preview") }
                                                    }
                                                }
                                            },
                                            onLongClick = {
                                                if (motion.hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                viewModel.toggleVaultItemSelection(item.id)
                                            },
                                        )
                                        .padding(horizontal = 20.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    if (vaultState.selectedIds.isNotEmpty()) {
                                        Icon(
                                            imageVector = if (isSelected) Icons.Outlined.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                                            contentDescription = "Select",
                                            tint = if (isSelected) palette.accent else palette.secondaryText,
                                            modifier = Modifier.size(22.dp),
                                        )
                                    } else {
                                        Icon(
                                            imageVector = iconForFile(false, item.category, item.originalName.substringAfterLast('.', "")),
                                            contentDescription = item.originalName,
                                            tint = palette.primaryText,
                                            modifier = Modifier.size(24.dp),
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(14.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = item.originalName,
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = palette.primaryText,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = "AES-256 Encrypted · ${FormatUtils.formatBytes(item.sizeBytes)} · ${FormatUtils.formatShortDate(item.importedAt)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = palette.secondaryText,
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            if (motion.hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            viewModel.exportFromVault(item, viewModel.defaultAccessibleRoot())
                                        },
                                        modifier = Modifier.pressScale(),
                                    ) {
                                        Icon(Icons.Outlined.Download, "Decrypt & Export", tint = palette.primaryText, modifier = Modifier.size(20.dp))
                                    }
                                    IconButton(
                                        onClick = {
                                            if (motion.hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            deleteConfirmItem = item
                                        },
                                        modifier = Modifier.pressScale(),
                                    ) {
                                        Icon(Icons.Outlined.DeleteForever, "Secure Delete", tint = palette.accent, modifier = Modifier.size(20.dp))
                                    }
                                }
                                HorizontalDivider(color = palette.divider, thickness = 0.5.dp, modifier = Modifier.padding(horizontal = 20.dp))
                            }
                        }
                    }
                }
            }
        }
            }
        }

        val vaultFabActions = remember(vaultState.isUnlocked) {
            if (!vaultState.isUnlocked) {
                emptyList()
            } else {
                listOf(
                    FabMenuAction(
                        id = "vault_import_files",
                        label = "Import Private Files",
                        icon = Icons.Outlined.FileUpload,
                        testTag = "vault_fab_import_files",
                        onClick = { onRequestImportFile() },
                    ),
                    FabMenuAction(
                        id = "vault_create_folder",
                        label = "Create Private Folder",
                        icon = Icons.Outlined.CreateNewFolder,
                        testTag = "vault_fab_create_folder",
                        onClick = { showNewFolderDialog = true },
                    ),
                    FabMenuAction(
                        id = "vault_import_folder",
                        label = "Import Private Folder",
                        icon = Icons.Outlined.Folder,
                        testTag = "vault_fab_import_folder",
                        onClick = { showImportFolderPicker = true },
                    ),
                )
            }
        }

        ContextAwareFabMenu(
            actions = vaultFabActions,
            visible = vaultState.isUnlocked,
            expanded = fabExpanded,
            onExpandedChange = { fabExpanded = it },
            fabTestTag = "vault_fab_button",
            fabContentDescription = "Private Vault Actions",
        )
        }
    }

    if (deleteConfirmItem != null) {
        val target = deleteConfirmItem!!
        AlertDialog(
            onDismissRequest = { deleteConfirmItem = null },
            title = { Text("Securely Delete Vault File?") },
            text = { Text("Overwrites and removes '${target.originalName}' from the encrypted vault permanently.") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.deleteFromVault(target)
                    deleteConfirmItem = null
                }) { Text("Shred & Delete", color = palette.accent) }
            },
            dismissButton = { TextButton(onClick = { deleteConfirmItem = null }) { Text("Cancel") } },
        )
    }

    if (showVaultSettingsSheet) {
        VaultPreferencesSheet(
            viewModel = viewModel,
            onDismiss = { showVaultSettingsSheet = false },
            onOpenChangeCredential = { showChangeCredentialDialog = true },
            onRequestOwnerConsole = {
                if (vaultState.sessionType == VaultSessionType.GENUINE) {
                    showOwnerVerifyDialog = true
                }
            },
        )
    }

    if (showChangeCredentialDialog) {
        ChangeVaultCredentialDialog(viewModel = viewModel, onDismiss = { showChangeCredentialDialog = false })
    }

    if (showOwnerVerifyDialog && vaultState.sessionType == VaultSessionType.GENUINE) {
        OwnerVerificationDialog(
            viewModel = viewModel,
            initialMethod = authMethod,
            onDismiss = { showOwnerVerifyDialog = false },
            onVerified = {
                showOwnerVerifyDialog = false
                showConcealedConsole = true
            },
        )
    }

    if (showNewFolderDialog) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showNewFolderDialog = false },
            title = { Text("New Vault Folder") },
            text = {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Folder name") }, singleLine = true)
            },
            confirmButton = {
                TextButton(onClick = {
                    if (name.isNotBlank()) viewModel.createVaultFolder(name)
                    showNewFolderDialog = false
                }) { Text("Create") }
            },
            dismissButton = { TextButton(onClick = { showNewFolderDialog = false }) { Text("Cancel") } },
        )
    }

    if (showMoveFolderDialog) {
        AlertDialog(
            onDismissRequest = { showMoveFolderDialog = false },
            title = { Text("Move to Folder") },
            text = {
                Column {
                    vaultState.folders.forEach { folder ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    viewModel.moveSelectedVaultItemsToFolder(folder)
                                    showMoveFolderDialog = false
                                }
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Outlined.Folder, null, tint = palette.primaryText)
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(folder, style = MaterialTheme.typography.titleSmall)
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { showMoveFolderDialog = false }) { Text("Cancel") } },
        )
    }

    if (showImportFolderPicker && vaultState.isUnlocked) {
        UniversalFilePickerSheet(
            viewModel = viewModel,
            config = ToolPickerConfig(
                toolId = "vault_import_folder",
                title = "Import Private Folder",
                selectionMode = PickerSelectionMode.SINGLE_FOLDER,
                filterSpec = PickerFilterSpec(allowFiles = false, allowFolders = true),
                confirmButtonVerb = "Encrypt & Import",
                emptySelectionHint = "Select a folder to encrypt into Private Vault",
            ),
            onDismiss = { showImportFolderPicker = false },
            onConfirmSelection = { chosen ->
                showImportFolderPicker = false
                chosen.firstOrNull()?.let { folderPath ->
                    viewModel.importFolderToVault(folderPath, deleteOriginal = false)
                }
            },
        )
    }
}

@Composable
private fun KeypadButton(label: String, enabled: Boolean = true, onClick: () -> Unit) {
    val palette = LocalFileNodePalette.current
    val motion = LocalMotionConfig.current
    val haptic = LocalHapticFeedback.current
    Surface(
        color = palette.cardBg,
        shape = CircleShape,
        modifier = Modifier
            .size(66.dp)
            .pressScale(enabled = enabled, pressedScale = 0.90f)
            .clip(CircleShape)
            .clickable(enabled = enabled) {
                if (motion.hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            },
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                style = MaterialTheme.typography.headlineMedium,
                color = if (enabled) palette.primaryText else palette.secondaryText,
            )
        }
    }
}
