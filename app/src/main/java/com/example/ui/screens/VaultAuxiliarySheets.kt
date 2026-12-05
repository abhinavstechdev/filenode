package com.example.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.engine.VaultAuthMethod
import com.example.data.engine.VaultSessionType
import com.example.ui.FileNodeViewModel
import com.example.ui.components.PatternLockView
import com.example.ui.components.pressScale
import com.example.ui.theme.LocalFileNodePalette
import com.example.ui.theme.LocalMotionConfig
import com.example.ui.theme.PureWhite

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VaultPreferencesSheet(
    viewModel: FileNodeViewModel,
    onDismiss: () -> Unit,
    onOpenChangeCredential: () -> Unit,
    onRequestOwnerConsole: () -> Unit,
) {
    val palette = LocalFileNodePalette.current
    val motion = LocalMotionConfig.current
    val haptic = LocalHapticFeedback.current
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val vaultState by viewModel.vaultState.collectAsStateWithLifecycle()
    var showResetVaultConfirm by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = palette.secondaryBg,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("Vault Settings", style = MaterialTheme.typography.titleLarge, color = palette.primaryText)

            VaultSwitchItem(
                title = "Lock When App Enters Background",
                subtitle = "Immediately seal vault and clear previews when leaving app",
                checked = prefs.vaultLockOnBackground,
                onCheckedChange = { viewModel.updateBooleanPref("vault_lock_on_bg", it) },
            )
            VaultSwitchItem(
                title = "Biometric Unlock",
                subtitle = "Hardware-backed Keystore fingerprint / face unlock",
                checked = prefs.vaultBiometricEnabled,
                onCheckedChange = { viewModel.setBiometricEnabled(it) },
            )
            VaultSwitchItem(
                title = "Sensitive Screen Protection",
                subtitle = "Block screenshots & recent app previews",
                checked = prefs.vaultSensitivePreviewProtection,
                onCheckedChange = { viewModel.updateBooleanPref("vault_preview_protect", it) },
            )
            VaultSwitchItem(
                title = "Neutral Lock Screen Title",
                subtitle = "Display generic storage label when locked",
                checked = prefs.vaultDisguisedMode,
                onCheckedChange = { viewModel.updateBooleanPref("vault_disguised", it) },
            )

            Text("Auto-Lock Timeout", style = MaterialTheme.typography.titleSmall, color = palette.primaryText)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(15 to "15s", 60 to "1m", 300 to "5m", 0 to "Manual").forEach { (sec, lbl) ->
                    FilterChip(
                        selected = prefs.vaultAutoLockSeconds == sec,
                        onClick = { viewModel.setVaultAutoLock(sec) },
                        label = { Text(lbl) },
                    )
                }
            }

            if (vaultState.sessionType == VaultSessionType.GENUINE) {
                OutlinedButton(
                    onClick = {
                        if (motion.hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onDismiss()
                        onOpenChangeCredential()
                    },
                    modifier = Modifier.fillMaxWidth().pressScale(),
                ) {
                    Icon(Icons.Outlined.Key, null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Change Vault Credential")
                }

                HorizontalDivider(color = palette.divider)

                // Concealed entry — ONLY rendered when Genuine Vault is unlocked, never in Decoy or Locked state
                Surface(
                    color = palette.cardBg,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .pressScale()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable {
                            if (motion.hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onDismiss()
                            onRequestOwnerConsole()
                        }
                        .testTag("owner_security_console_item"),
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Outlined.Shield, null, tint = palette.primaryText)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Owner Security Console", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold))
                            Text("Requires additional owner verification", style = MaterialTheme.typography.bodySmall, color = palette.secondaryText)
                        }
                        Icon(Icons.Outlined.ChevronRight, null, tint = palette.secondaryText)
                    }
                }
            }

            HorizontalDivider(color = palette.divider)

            OutlinedButton(
                onClick = {
                    if (motion.hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    showResetVaultConfirm = true
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .pressScale()
                    .testTag("vault_reset_fresh_button"),
            ) {
                Icon(Icons.Outlined.DeleteForever, null, tint = palette.accent)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Reset Private Vault", color = palette.accent)
            }

            Spacer(modifier = Modifier.height(14.dp))
        }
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
                        onDismiss()
                        viewModel.resetEntireVaultForFreshSetup()
                    },
                    modifier = Modifier.testTag("vault_reset_fresh_confirm"),
                ) { Text("Reset Vault", color = palette.accent) }
            },
            dismissButton = {
                TextButton(onClick = { showResetVaultConfirm = false }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun VaultSwitchItem(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val palette = LocalFileNodePalette.current
    val motion = LocalMotionConfig.current
    val haptic = LocalHapticFeedback.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .pressScale(pressedScale = 0.985f)
            .clickable {
                if (motion.hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onCheckedChange(!checked)
            }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold), color = palette.primaryText)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = palette.secondaryText)
        }
        Spacer(modifier = Modifier.width(10.dp))
        Switch(checked = checked, onCheckedChange = {
            if (motion.hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onCheckedChange(it)
        })
    }
}

@Composable
fun OwnerVerificationDialog(
    viewModel: FileNodeViewModel,
    initialMethod: VaultAuthMethod = VaultAuthMethod.PIN,
    onDismiss: () -> Unit,
    onVerified: () -> Unit,
) {
    val palette = LocalFileNodePalette.current
    var method by remember(initialMethod) { mutableStateOf(initialMethod) }
    var input by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Owner Verification") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Enter your owner administration password (if set) or primary vault credential.",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.secondaryText,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    VaultAuthMethod.entries.forEach { m ->
                        FilterChip(
                            selected = method == m,
                            onClick = {
                                method = m
                                input = ""
                                error = null
                            },
                            label = { Text(m.label) },
                        )
                    }
                }
                if (method == VaultAuthMethod.PATTERN) {
                    PatternLockView(size = 185.dp) { p ->
                        viewModel.verifyOwnerForSecuritySettings(p) { ok ->
                            if (ok) onVerified() else error = "Verification failed"
                        }
                    }
                } else {
                    OutlinedTextField(
                        value = input,
                        onValueChange = {
                            if (method != VaultAuthMethod.PIN || it.all(Char::isDigit)) {
                                input = it
                                error = null
                            }
                        },
                        label = { Text("Owner ${method.label}") },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = if (method == VaultAuthMethod.PIN) KeyboardType.NumberPassword else KeyboardType.Password,
                        ),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("owner_verify_input"),
                    )
                }
                error?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = palette.accent) }
            }
        },
        confirmButton = {
            if (method != VaultAuthMethod.PATTERN) {
                Button(
                    onClick = {
                        viewModel.verifyOwnerForSecuritySettings(input) { ok ->
                            if (ok) onVerified() else error = "Verification failed"
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = PureWhite),
                    modifier = Modifier.testTag("owner_verify_submit"),
                ) { Text("Verify") }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
fun ChangeVaultCredentialDialog(
    viewModel: FileNodeViewModel,
    onDismiss: () -> Unit,
) {
    val palette = LocalFileNodePalette.current
    var curSecret by remember { mutableStateOf("") }
    var newMethod by remember { mutableStateOf(VaultAuthMethod.PIN) }
    var newSecret by remember { mutableStateOf("") }
    var confirmSecret by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Change Vault Credential") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = curSecret,
                    onValueChange = { curSecret = it },
                    label = { Text("Current credential") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    VaultAuthMethod.entries.forEach { m ->
                        FilterChip(
                            selected = newMethod == m,
                            onClick = { newMethod = m; newSecret = ""; confirmSecret = "" },
                            label = { Text(m.label) },
                        )
                    }
                }
                if (newMethod == VaultAuthMethod.PATTERN) {
                    Text(
                        if (newSecret.isEmpty()) "Draw new pattern" else if (confirmSecret.isEmpty()) "Redraw to confirm" else "Pattern matched",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.secondaryText,
                    )
                    PatternLockView(size = 180.dp) { p ->
                        if (newSecret.isEmpty()) newSecret = p else confirmSecret = p
                    }
                } else {
                    OutlinedTextField(
                        value = newSecret,
                        onValueChange = { if (newMethod != VaultAuthMethod.PIN || it.all(Char::isDigit)) newSecret = it },
                        label = { Text("New ${newMethod.label}") },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = if (newMethod == VaultAuthMethod.PIN) KeyboardType.NumberPassword else KeyboardType.Password,
                        ),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = confirmSecret,
                        onValueChange = { if (newMethod != VaultAuthMethod.PIN || it.all(Char::isDigit)) confirmSecret = it },
                        label = { Text("Confirm new ${newMethod.label}") },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = if (newMethod == VaultAuthMethod.PIN) KeyboardType.NumberPassword else KeyboardType.Password,
                        ),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                error?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = palette.accent) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (newSecret.length < 4) {
                    error = "Minimum 4 digits, characters, or nodes"
                    return@TextButton
                }
                if (newSecret != confirmSecret) {
                    error = "New credentials do not match"
                    return@TextButton
                }
                viewModel.changePrimaryVaultCredential(curSecret, newSecret, newMethod) { res ->
                    res.onSuccess { onDismiss() }.onFailure { error = it.message }
                }
            }) { Text("Update", color = palette.accent) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
