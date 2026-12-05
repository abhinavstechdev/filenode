package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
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
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.platform.LocalContext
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
import com.example.ui.components.PatternLockView
import com.example.ui.components.iconForFile
import com.example.ui.theme.LocalFileNodePalette
import com.example.ui.theme.PureWhite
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
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }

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
    } else if (!vaultState.isUnlocked) {
        val remainingLockSec = ((vaultState.lockoutUntilMillis - nowMillis) / 1000L).coerceAtLeast(0L)
        val isLockedOut = remainingLockSec > 0L

        BoxWithConstraints(
            modifier = modifier
                .fillMaxSize()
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
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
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
                            modifier = Modifier.size(32.dp),
                        )
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = if (prefs.vaultDisguisedMode) "Diagnostic Storage" else "Private Vault",
                    style = MaterialTheme.typography.headlineMedium,
                    color = palette.primaryText,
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
                                Box(
                                    modifier = Modifier
                                        .size(14.dp)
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
                                    if (vaultState.isSetupComplete) viewModel.unlockVaultWithCredential(pinInput)
                                    else viewModel.setupPrimaryVault(pinInput, VaultAuthMethod.PASSWORD)
                                    pinInput = ""
                                }
                            },
                            enabled = !isLockedOut && pinInput.length >= 4,
                            colors = ButtonDefaults.buttonColors(containerColor = palette.darkSurface, contentColor = palette.onDarkSurface),
                            modifier = Modifier.fillMaxWidth(),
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
                            onClick = { if (pinInput.isNotEmpty()) pinInput = pinInput.dropLast(1) },
                            modifier = Modifier.size(66.dp),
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
                                .clip(CircleShape)
                                .clickable(enabled = pinInput.length >= 4 && !isLockedOut) {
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
                    TextButton(onClick = { triggerBiometric() }) {
                        Icon(Icons.Outlined.Fingerprint, null, tint = palette.accent, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Biometric", color = palette.accent)
                    }
                }
            }
        }
        }
    } else {
        // Unlocked Vault — 100% visually identical in Genuine & Decoy sessions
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

        Column(
            modifier = modifier
                .fillMaxSize()
                .background(palette.primaryBg)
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
                IconButton(onClick = { showVaultSettingsSheet = true }) {
                    Icon(Icons.Outlined.Settings, "Vault Settings", tint = palette.primaryText)
                }
                IconButton(onClick = { viewModel.exportVaultBackup() }) {
                    Icon(Icons.Outlined.Backup, "Backup Vault", tint = palette.primaryText)
                }
                IconButton(onClick = { viewModel.lockVault() }, modifier = Modifier.testTag("vault_lock_button")) {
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
                    onClick = onRequestImportFile,
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = PureWhite),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Outlined.Add, null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Encrypt & Import")
                }
                OutlinedButton(onClick = { showNewFolderDialog = true }) {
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
                    if (vaultState.searchQuery.isNotEmpty()) {
                        IconButton(onClick = { viewModel.setVaultSearchQuery("") }) {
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
                    Surface(
                        color = if (active) palette.darkSurface else palette.secondaryBg,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { viewModel.setVaultFolder(folder) },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Outlined.Folder, null, tint = if (active) palette.onDarkSurface else palette.primaryText, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(folder, style = MaterialTheme.typography.labelSmall, color = if (active) palette.onDarkSurface else palette.primaryText)
                        }
                    }
                }
            }

            // Category Filter Chips
            LazyRow(
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(categories) { cat ->
                    val sel = cat == vaultState.selectedCategory
                    Surface(
                        color = if (sel) palette.activeChipBg else palette.cardBg,
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(18.dp))
                            .clickable { viewModel.setVaultCategoryFilter(cat) },
                    ) {
                        Text(
                            text = cat.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (sel) palette.activeChipText else palette.primaryText,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                        )
                    }
                }
            }

            // Multi-select bar
            if (vaultState.selectedIds.isNotEmpty()) {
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
                        Text(
                            "${vaultState.selectedIds.size} selected",
                            style = MaterialTheme.typography.labelLarge,
                            color = palette.onDarkSurface,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(onClick = { showMoveFolderDialog = true }) {
                            Icon(Icons.AutoMirrored.Outlined.DriveFileMove, "Move to folder", tint = palette.onDarkSurface)
                        }
                        IconButton(onClick = { viewModel.exportSelectedFromVault(viewModel.defaultAccessibleRoot()) }) {
                            Icon(Icons.Outlined.Download, "Export selected", tint = palette.onDarkSurface)
                        }
                        IconButton(onClick = { viewModel.deleteSelectedFromVault() }) {
                            Icon(Icons.Outlined.DeleteForever, "Shred selected", tint = palette.accent)
                        }
                        IconButton(onClick = { viewModel.clearVaultSelection() }) {
                            Icon(Icons.Outlined.Close, "Clear selection", tint = palette.onDarkSurface)
                        }
                    }
                }
            }

            if (vaultState.isProcessing) {
                LinearProgressIndicator(color = palette.accent, modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp))
            }

            if (folderItems.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(Icons.Outlined.Shield, null, tint = palette.secondaryText, modifier = Modifier.size(40.dp))
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("No files in ${vaultState.currentFolder}", style = MaterialTheme.typography.titleMedium, color = palette.primaryText)
                    Text(
                        "Import files here or use 'Move to Vault' from Files to encrypt with AES-256-GCM.",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.secondaryText,
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 24.dp),
                ) {
                    items(folderItems, key = { it.id }) { item ->
                        val isSelected = item.id in vaultState.selectedIds
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(if (isSelected) palette.cardBg else palette.primaryBg)
                                .combinedClickable(
                                    onClick = {
                                        if (vaultState.selectedIds.isNotEmpty()) {
                                            viewModel.toggleVaultItemSelection(item.id)
                                        } else {
                                            scope.launch {
                                                viewModel.decryptVaultPreviewFile(item)
                                                    .onSuccess { onOpenDecryptedPreview(it.absolutePath) }
                                                    .onFailure { viewModel.showMessage(it.message ?: "Unable to decrypt preview") }
                                            }
                                        }
                                    },
                                    onLongClick = { viewModel.toggleVaultItemSelection(item.id) },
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
                            IconButton(onClick = { viewModel.exportFromVault(item, viewModel.defaultAccessibleRoot()) }) {
                                Icon(Icons.Outlined.Download, "Decrypt & Export", tint = palette.primaryText, modifier = Modifier.size(20.dp))
                            }
                            IconButton(onClick = { deleteConfirmItem = item }) {
                                Icon(Icons.Outlined.DeleteForever, "Secure Delete", tint = palette.accent, modifier = Modifier.size(20.dp))
                            }
                        }
                        HorizontalDivider(color = palette.divider, thickness = 0.5.dp, modifier = Modifier.padding(horizontal = 20.dp))
                    }
                }
            }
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
}

@Composable
private fun KeypadButton(label: String, enabled: Boolean = true, onClick: () -> Unit) {
    val palette = LocalFileNodePalette.current
    Surface(
        color = palette.cardBg,
        shape = CircleShape,
        modifier = Modifier
            .size(66.dp)
            .clip(CircleShape)
            .clickable(enabled = enabled, onClick = onClick),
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
