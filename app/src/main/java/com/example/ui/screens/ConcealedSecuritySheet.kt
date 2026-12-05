package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.snap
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.NoteAdd
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.engine.DuressMode
import com.example.data.engine.VaultAuthMethod
import com.example.data.engine.VaultSessionType
import com.example.ui.FileNodeViewModel
import com.example.ui.components.FileNodeAnimatedChip
import com.example.ui.components.PatternLockView
import com.example.ui.components.SectionHeaderLabel
import com.example.ui.components.pressScale
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalFileNodePalette
import com.example.ui.theme.LocalMotionConfig
import com.example.ui.theme.PureWhite
import com.example.util.FormatUtils

@Composable
fun ConcealedSecurityScreen(
    viewModel: FileNodeViewModel,
    onRequestImportToDecoy: (folderName: String) -> Unit,
    onClose: () -> Unit,
) {
    val palette = LocalFileNodePalette.current
    val motion = LocalMotionConfig.current
    val haptic = LocalHapticFeedback.current
    val vaultState by viewModel.vaultState.collectAsStateWithLifecycle()
    val cfg by viewModel.ownerDuressConfig.collectAsStateWithLifecycle()
    val decoySnap by viewModel.ownerDecoySnapshot.collectAsStateWithLifecycle()
    val simLog by viewModel.duressSimulationLog.collectAsStateWithLifecycle()

    // Hard security gate: never render if not in verified Genuine Vault session
    val gateInvalid = vaultState.sessionType != VaultSessionType.GENUINE || !vaultState.ownerVerifiedForSecurity || cfg == null
    LaunchedEffect(gateInvalid) {
        if (gateInvalid) onClose()
    }
    if (gateInvalid) return

    val currentCfg = cfg!!
    var enabled by remember(currentCfg) { mutableStateOf(currentCfg.enabled) }
    var selectedMode by remember(currentCfg) { mutableStateOf(currentCfg.mode) }
    var secondaryMethod by remember(currentCfg) { mutableStateOf(currentCfg.secondaryAuthMethod) }
    var destructionAck by remember(currentCfg) { mutableStateOf(currentCfg.destructionAcknowledged) }

    var secInput1 by remember { mutableStateOf("") }
    var secInput2 by remember { mutableStateOf("") }
    var secStatusMsg by remember { mutableStateOf<String?>(null) }

    var showFinalSaveConfirm by remember { mutableStateOf(false) }
    var showResetConfirm by remember { mutableStateOf(false) }
    var showAdminDialog by remember { mutableStateOf(false) }
    var showDecoyFolderDialog by remember { mutableStateOf(false) }
    var showDecoyNoteDialog by remember { mutableStateOf(false) }
    var selectedDecoyFolder by remember { mutableStateOf("Root") }

    fun attemptSaveDuressConfig() {
        val enteringNew = secInput1.isNotEmpty() || secInput2.isNotEmpty()
        if (enteringNew) {
            if (secInput1.length < 4) {
                secStatusMsg = "Secondary credential must be at least 4 digits, characters, or nodes."
                return
            }
            if (secInput1 != secInput2) {
                secStatusMsg = "Secondary credentials do not match. Enter it twice identically."
                return
            }
        }
        val effectiveEnabled = enabled || enteringNew
        if (!effectiveEnabled && !currentCfg.hasSecondaryCredential) {
            secStatusMsg = "Enable Secondary Duress Lock and enter a secondary credential first."
            return
        }
        if (effectiveEnabled && !enteringNew && !currentCfg.hasSecondaryCredential) {
            secStatusMsg = "Enter and confirm a secondary credential below."
            return
        }
        if (effectiveEnabled && !enabled) {
            enabled = true
        }
        val needsDestructionConfirm =
            effectiveEnabled && (selectedMode == DuressMode.EMERGENCY_DESTRUCTION || selectedMode == DuressMode.DESTRUCTION_AND_DECOY)
        if (needsDestructionConfirm && !destructionAck) {
            secStatusMsg = "Please read and acknowledge the permanent consequences below."
            return
        }
        if (needsDestructionConfirm) {
            showFinalSaveConfirm = true
        } else {
            viewModel.saveDuressConfiguration(
                enabled = effectiveEnabled,
                mode = selectedMode,
                newSecondarySecret = secInput1.takeIf { it.isNotEmpty() },
                secondaryMethod = secondaryMethod,
                destructionAcknowledged = destructionAck,
            ) { res ->
                res.onSuccess { saved ->
                    secInput1 = ""
                    secInput2 = ""
                    secStatusMsg = if (saved.enabled) {
                        "Saved & active · ${saved.mode.title}"
                    } else {
                        "Secondary duress lock disabled."
                    }
                }.onFailure {
                    secStatusMsg = it.message ?: "Failed to save configuration."
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.primaryBg)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = {
                    if (motion.hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onClose()
                },
                modifier = Modifier.pressScale(),
            ) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back", tint = palette.primaryText)
            }
            Icon(Icons.Outlined.Shield, null, tint = palette.accent, modifier = Modifier.size(20.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text("Owner Security Console", style = MaterialTheme.typography.titleLarge, color = palette.primaryText)
                Text(
                    "Concealed · Hidden when locked or in decoy",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.secondaryText,
                )
            }
        }

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .testTag("concealed_security_list"),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // 1. Secondary Passcode Toggle & Mode
            item {
                Surface(color = palette.darkSurface, shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Secondary Duress Lock", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = palette.onDarkSurface)
                            Text(
                                if (enabled) "Active · ${selectedMode.title}" else "Disabled (default)",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.onDarkSurfaceSecondary,
                            )
                        }
                        Switch(
                            checked = enabled,
                            onCheckedChange = { enabled = it },
                            modifier = Modifier.testTag("duress_enabled_switch"),
                        )
                    }
                }
            }

            item {
                SectionHeaderLabel("1. Secondary Credential Behavior")
                Spacer(modifier = Modifier.height(6.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    DuressMode.entries.forEach { m ->
                        val selected = selectedMode == m
                        val cardBg by animateColorAsState(
                            targetValue = if (selected) palette.cardBg else palette.secondaryBg,
                            animationSpec = if (motion.effectivelyReduced) snap() else motion.fastTween(160),
                            label = "duressModeBg_${m.name}",
                        )
                        Surface(
                            color = cardBg,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .pressScale()
                                .clip(RoundedCornerShape(16.dp))
                                .clickable {
                                    if (motion.hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    selectedMode = m
                                },
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                RadioButton(
                                    selected = selected,
                                    onClick = {
                                        if (motion.hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        selectedMode = m
                                    },
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Column {
                                    Text(m.title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold), color = palette.primaryText)
                                    Text(m.subtitle, style = MaterialTheme.typography.bodySmall, color = palette.secondaryText)
                                }
                            }
                        }
                    }
                }
            }

            // 2. Secondary Credential Setup (Double Entry)
            item {
                SectionHeaderLabel("2. Secondary Credential (Must Differ From Primary)")
                Spacer(modifier = Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    VaultAuthMethod.entries.forEach { m ->
                        FileNodeAnimatedChip(
                            label = m.label,
                            selected = secondaryMethod == m,
                            onClick = {
                                secondaryMethod = m
                                secInput1 = ""
                                secInput2 = ""
                            },
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                if (secondaryMethod == VaultAuthMethod.PATTERN) {
                    Surface(color = palette.secondaryBg, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = when {
                                    secInput1.isEmpty() -> "Draw secondary pattern (min 4 dots)"
                                    secInput2.isEmpty() -> "Draw the same secondary pattern again to confirm"
                                    secInput1 == secInput2 -> "Secondary pattern confirmed"
                                    else -> "Patterns did not match — redraw confirmation"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (secInput1.isNotEmpty() && secInput1 == secInput2) palette.primaryText else palette.accent,
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            PatternLockView(size = 190.dp) { pattern ->
                                if (secInput1.isEmpty()) secInput1 = pattern else secInput2 = pattern
                            }
                            if (secInput1.isNotEmpty()) {
                                TextButton(onClick = { secInput1 = ""; secInput2 = "" }) {
                                    Text("Clear Pattern")
                                }
                            }
                        }
                    }
                } else {
                    OutlinedTextField(
                        value = secInput1,
                        onValueChange = { if (secondaryMethod != VaultAuthMethod.PIN || it.all(Char::isDigit)) secInput1 = it },
                        label = {
                            Text(
                                if (currentCfg.hasSecondaryCredential) "New Secondary ${secondaryMethod.label} (leave blank to keep)"
                                else "Enter Secondary ${secondaryMethod.label}"
                            )
                        },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = if (secondaryMethod == VaultAuthMethod.PIN) KeyboardType.NumberPassword else KeyboardType.Password,
                        ),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("duress_secondary_input_1"),
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = secInput2,
                        onValueChange = { if (secondaryMethod != VaultAuthMethod.PIN || it.all(Char::isDigit)) secInput2 = it },
                        label = { Text("Confirm Secondary ${secondaryMethod.label}") },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = if (secondaryMethod == VaultAuthMethod.PIN) KeyboardType.NumberPassword else KeyboardType.Password,
                        ),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("duress_secondary_input_2"),
                    )
                }
            }

            // 3. Destruction Safety Disclosures
            item {
                AnimatedVisibility(
                    visible = selectedMode == DuressMode.EMERGENCY_DESTRUCTION || selectedMode == DuressMode.DESTRUCTION_AND_DECOY,
                    enter = if (motion.effectivelyReduced) fadeIn(snap()) else (fadeIn(motion.fastTween(180)) + expandVertically(motion.precisionSpring())),
                    exit = if (motion.effectivelyReduced) fadeOut(snap()) else (fadeOut(motion.fastTween(120)) + shrinkVertically(motion.precisionSpring())),
                ) {
                    Surface(
                        color = palette.accent.copy(alpha = 0.08f),
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Outlined.WarningAmber, null, tint = palette.accent)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Destruction Scope & Limitations", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = palette.accent)
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                "• Will destroy: Genuine vault encrypted payloads, genuine encrypted index, genuine decryption keys & AndroidKeyStore wrapper, and cached previews.\n" +
                                    "• Unrelated device folders (DCIM, Download, etc.) are never modified.\n" +
                                    "• Limitations: Previously exported files, external backups, cloud sync copies, or data already copied elsewhere cannot be destroyed.",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.primaryText,
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .pressScale(pressedScale = 0.985f)
                                    .clickable {
                                        if (motion.hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        destructionAck = !destructionAck
                                    }
                                    .testTag("duress_destruction_ack"),
                            ) {
                                Checkbox(checked = destructionAck, onCheckedChange = { destructionAck = it })
                                Text(
                                    "I understand this triggers irreversible cryptographic erasure of genuine vault files without a confirmation prompt.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.primaryText,
                                )
                            }
                        }
                    }
                }
            }

            item {
                AnimatedVisibility(
                    visible = secStatusMsg != null,
                    enter = if (motion.effectivelyReduced) fadeIn(snap()) else fadeIn(motion.fastTween(150)),
                    exit = if (motion.effectivelyReduced) fadeOut(snap()) else fadeOut(motion.fastTween(110)),
                ) {
                    Column {
                        secStatusMsg?.let { msg ->
                            Text(msg, style = MaterialTheme.typography.bodySmall, color = palette.accent)
                            Spacer(modifier = Modifier.height(6.dp))
                        }
                    }
                }
                Button(
                    onClick = {
                        if (motion.hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        attemptSaveDuressConfig()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = PureWhite),
                    modifier = Modifier
                        .fillMaxWidth()
                        .pressScale()
                        .testTag("duress_save_button"),
                ) {
                    Text("Save Security Configuration")
                }
            }

            // 4. Manage Independent Decoy Vault
            item {
                HorizontalDivider(color = palette.divider)
                Spacer(modifier = Modifier.height(6.dp))
                SectionHeaderLabel("3. Manage Independent Decoy Vault")
                Spacer(modifier = Modifier.height(6.dp))
                val decoyFolders = decoySnap?.folders ?: listOf("Root")
                val decoyItems = decoySnap?.items ?: emptyList()

                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(decoyFolders) { folder ->
                        FileNodeAnimatedChip(
                            label = folder,
                            selected = selectedDecoyFolder == folder,
                            onClick = { selectedDecoyFolder = folder },
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            if (motion.hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onRequestImportToDecoy(selectedDecoyFolder)
                        },
                        modifier = Modifier.weight(1f).pressScale(),
                    ) {
                        Icon(Icons.Outlined.Add, null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Import File")
                    }
                    OutlinedButton(
                        onClick = {
                            if (motion.hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            showDecoyNoteDialog = true
                        },
                        modifier = Modifier.weight(1f).pressScale(),
                    ) {
                        Icon(Icons.Outlined.NoteAdd, null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Add Note")
                    }
                    IconButton(
                        onClick = {
                            if (motion.hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            showDecoyFolderDialog = true
                        },
                        modifier = Modifier.pressScale(),
                    ) {
                        Icon(Icons.Outlined.CreateNewFolder, "New Decoy Folder", tint = palette.primaryText)
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                if (decoyItems.isEmpty()) {
                    Text(
                        "Decoy vault is currently empty. Add realistic photos, documents, or folders here.",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.secondaryText,
                    )
                } else {
                    decoyItems.forEach { dItem ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(dItem.originalName, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${dItem.folderName} · ${FormatUtils.formatBytes(dItem.sizeBytes)}", style = MaterialTheme.typography.bodySmall, color = palette.secondaryText)
                            }
                            IconButton(
                                onClick = {
                                    if (motion.hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    viewModel.deleteDecoyItemFromOwnerConsole(dItem)
                                },
                                modifier = Modifier.pressScale(),
                            ) {
                                Icon(Icons.Outlined.DeleteOutline, "Remove from decoy", tint = palette.accent)
                            }
                        }
                        HorizontalDivider(color = palette.divider, thickness = 0.5.dp)
                    }
                }
            }

            // 5. Non-Destructive Behaviour Simulation & Admin Password & Reset
            item {
                HorizontalDivider(color = palette.divider)
                Spacer(modifier = Modifier.height(6.dp))
                SectionHeaderLabel("4. Test Mode & Administration")
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = {
                        if (motion.hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        viewModel.runDuressSimulationTest(selectedMode)
                    },
                    modifier = Modifier.fillMaxWidth().pressScale(),
                ) {
                    Icon(Icons.Outlined.PlayArrow, null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Test ${selectedMode.title} (Disposable Files)")
                }
                AnimatedVisibility(
                    visible = simLog.isNotEmpty(),
                    enter = if (motion.effectivelyReduced) fadeIn(snap()) else (fadeIn(motion.fastTween(180)) + expandVertically(motion.precisionSpring())),
                    exit = if (motion.effectivelyReduced) fadeOut(snap()) else (fadeOut(motion.fastTween(120)) + shrinkVertically(motion.precisionSpring())),
                ) {
                    Column {
                        Spacer(modifier = Modifier.height(8.dp))
                        Surface(color = palette.secondaryBg, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                simLog.forEach { line ->
                                    Text(line, fontFamily = JetBrainsMonoFontFamily, style = MaterialTheme.typography.bodySmall, color = palette.primaryText)
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            if (motion.hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            showAdminDialog = true
                        },
                        modifier = Modifier.weight(1f).pressScale(),
                    ) {
                        Text(if (currentCfg.hasAdminPassword) "Change Admin Pass" else "Set Admin Pass")
                    }
                    OutlinedButton(
                        onClick = {
                            if (motion.hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            showResetConfirm = true
                        },
                        modifier = Modifier.weight(1f).pressScale(),
                    ) {
                        Icon(Icons.Outlined.RestartAlt, null, tint = palette.accent, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Reset Protection", color = palette.accent)
                    }
                }
                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }

    if (showFinalSaveConfirm) {
        AlertDialog(
            onDismissRequest = { showFinalSaveConfirm = false },
            title = { Text("Confirm Emergency Destruction Setup") },
            text = {
                Text("Entering your secondary credential will immediately and permanently erase genuine vault decryption keys and protected files without asking again.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showFinalSaveConfirm = false
                        viewModel.saveDuressConfiguration(
                            enabled = true,
                            mode = selectedMode,
                            newSecondarySecret = secInput1.takeIf { it.isNotEmpty() },
                            secondaryMethod = secondaryMethod,
                            destructionAcknowledged = destructionAck,
                        ) { res ->
                            res.onSuccess { saved ->
                                secInput1 = ""
                                secInput2 = ""
                                secStatusMsg = "${saved.mode.title} enabled and active."
                            }.onFailure {
                                secStatusMsg = it.message ?: "Save failed"
                            }
                        }
                    },
                    modifier = Modifier.testTag("duress_confirm_save_button"),
                ) { Text("Confirm & Save", color = palette.accent) }
            },
            dismissButton = {
                TextButton(onClick = { showFinalSaveConfirm = false }) { Text("Cancel") }
            },
        )
    }

    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            title = { Text("Disable & Reset Advanced Protection?") },
            text = { Text("Removes secondary passcode configuration, admin password, and decoy vault contents. Your genuine vault stays intact.") },
            confirmButton = {
                TextButton(onClick = {
                    showResetConfirm = false
                    viewModel.resetAdvancedVaultProtection {
                        enabled = false
                        secInput1 = ""
                        secInput2 = ""
                        destructionAck = false
                    }
                }) { Text("Reset", color = palette.accent) }
            },
            dismissButton = { TextButton(onClick = { showResetConfirm = false }) { Text("Cancel") } },
        )
    }

    if (showAdminDialog) {
        var adminInput by remember { mutableStateOf("") }
        var adminErr by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { showAdminDialog = false },
            title = { Text("Owner Administration Password") },
            text = {
                Column {
                    Text(
                        "Optional separate credential required to open this Owner Security Console.",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.secondaryText,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = adminInput,
                        onValueChange = { adminInput = it },
                        label = { Text("Admin password (blank removes)") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                    )
                    adminErr?.let { Text(it, color = palette.accent, style = MaterialTheme.typography.bodySmall) }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.saveOwnerAdminPassword(adminInput.ifBlank { null }, VaultAuthMethod.PASSWORD) { res ->
                        res.onSuccess { showAdminDialog = false }.onFailure { adminErr = it.message }
                    }
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showAdminDialog = false }) { Text("Cancel") } },
        )
    }

    if (showDecoyFolderDialog) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showDecoyFolderDialog = false },
            title = { Text("New Decoy Folder") },
            text = {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Folder name (e.g. Travel)") }, singleLine = true)
            },
            confirmButton = {
                TextButton(onClick = {
                    if (name.isNotBlank()) {
                        viewModel.createDecoyFolderFromOwnerConsole(name)
                        selectedDecoyFolder = name.trim()
                    }
                    showDecoyFolderDialog = false
                }) { Text("Create") }
            },
            dismissButton = { TextButton(onClick = { showDecoyFolderDialog = false }) { Text("Cancel") } },
        )
    }

    if (showDecoyNoteDialog) {
        var title by remember { mutableStateOf("Travel_Itinerary.txt") }
        var body by remember { mutableStateOf("Flight confirmation & hotel check-in details.") }
        AlertDialog(
            onDismissRequest = { showDecoyNoteDialog = false },
            title = { Text("Add Realistic Decoy Document") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Filename") }, singleLine = true)
                    OutlinedTextField(value = body, onValueChange = { body = it }, label = { Text("Document content") }, minLines = 3)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.createDecoyNoteFromOwnerConsole(title, body, selectedDecoyFolder)
                    showDecoyNoteDialog = false
                }) { Text("Encrypt to Decoy") }
            },
            dismissButton = { TextButton(onClick = { showDecoyNoteDialog = false }) { Text("Cancel") } },
        )
    }
}
