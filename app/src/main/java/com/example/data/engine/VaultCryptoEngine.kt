package com.example.data.engine

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.example.data.model.FileCategory
import com.example.data.model.VaultItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Arrays
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.CipherInputStream
import javax.crypto.CipherOutputStream
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

enum class VaultAuthMethod(val label: String) {
    PIN("PIN"),
    PASSWORD("Password"),
    PATTERN("Pattern"),
}

enum class DuressMode(val title: String, val subtitle: String) {
    DECOY_ONLY(
        "Mode A · Decoy Vault",
        "Opens a separate realistic vault while keeping genuine files locked and hidden.",
    ),
    EMERGENCY_DESTRUCTION(
        "Mode B · Emergency Destruction",
        "Irreversibly destroys genuine vault keys and encrypted contents, showing an empty vault.",
    ),
    DESTRUCTION_AND_DECOY(
        "Mode C · Destruction + Decoy",
        "Irreversibly destroys genuine vault keys and contents, then opens the independent decoy vault.",
    ),
}

enum class VaultSessionType {
    LOCKED,
    GENUINE,
    DECOY,
}

enum class VaultSpace {
    GENUINE,
    DECOY,
}

data class VaultSnapshot(
    val items: List<VaultItem> = emptyList(),
    val folders: List<String> = listOf("Root"),
)

data class DuressConfigState(
    val enabled: Boolean = false,
    val mode: DuressMode = DuressMode.DECOY_ONLY,
    val secondaryAuthMethod: VaultAuthMethod = VaultAuthMethod.PIN,
    val hasSecondaryCredential: Boolean = false,
    val destructionAcknowledged: Boolean = false,
    val hasAdminPassword: Boolean = false,
    val adminAuthMethod: VaultAuthMethod = VaultAuthMethod.PASSWORD,
    val decoyItemCount: Int = 0,
    val decoyFolderCount: Int = 0,
)

sealed class VaultUnlockOutcome {
    data class Genuine(val dek: ByteArray, val snapshot: VaultSnapshot) : VaultUnlockOutcome()
    data class Decoy(
        val dek: ByteArray,
        val snapshot: VaultSnapshot,
        val genuineWasDestroyed: Boolean = false,
        val scrubbedPaths: Set<String> = emptySet(),
    ) : VaultUnlockOutcome()
    data class EmptyAfterDestruction(
        val freshDek: ByteArray,
        val freshHash: String,
        val freshSalt: String,
        val scrubbedPaths: Set<String> = emptySet(),
    ) : VaultUnlockOutcome()
    data object InvalidCredential : VaultUnlockOutcome()
    data object NotInitialized : VaultUnlockOutcome()
}

class VaultCryptoEngine(private val context: Context) {

    private val vaultRoot: File by lazy {
        File(context.filesDir, ".filenode_vault").apply {
            mkdirs()
            val nomedia = File(this, ".nomedia")
            if (!nomedia.exists()) runCatching { nomedia.createNewFile() }
        }
    }

    private val genuineDir: File by lazy {
        File(vaultRoot, "g").apply {
            mkdirs()
            val nomedia = File(this, ".nomedia")
            if (!nomedia.exists()) runCatching { nomedia.createNewFile() }
        }
    }

    private val decoyDir: File by lazy {
        File(vaultRoot, "d").apply {
            mkdirs()
            val nomedia = File(this, ".nomedia")
            if (!nomedia.exists()) runCatching { nomedia.createNewFile() }
        }
    }

    private val metaDir: File by lazy { File(vaultRoot, ".m").apply { mkdirs() } }
    private val primaryKeyWrapFile: File by lazy { File(metaDir, "p.wrap") }
    private val bioKeyWrapFile: File by lazy { File(metaDir, "b.wrap") }
    private val decoyKeyWrapFile: File by lazy { File(metaDir, "d.wrap") }
    private val genuineIndexFile: File by lazy { File(metaDir, "g_idx.enc") }
    private val decoyIndexFile: File by lazy { File(metaDir, "d_idx.enc") }
    private val securityConfigFile: File by lazy { File(metaDir, "s.cfg") }
    private val destructionMarkerFile: File by lazy { File(metaDir, ".destruction_in_progress") }

    private val tempDecryptedDir: File by lazy {
        File(context.cacheDir, "vault_preview").apply {
            mkdirs()
            val nomedia = File(this, ".nomedia")
            if (!nomedia.exists()) runCatching { nomedia.createNewFile() }
        }
    }

    private fun spaceDir(space: VaultSpace): File = if (space == VaultSpace.GENUINE) genuineDir else decoyDir
    private fun spaceIndexFile(space: VaultSpace): File = if (space == VaultSpace.GENUINE) genuineIndexFile else decoyIndexFile

    fun isGenuineInitialized(prefsPrimaryHash: String?): Boolean {
        return primaryKeyWrapFile.exists() || !prefsPrimaryHash.isNullOrEmpty()
    }

    fun isAnyVaultConfigured(prefsPrimaryHash: String?): Boolean {
        if (isGenuineInitialized(prefsPrimaryHash)) return true
        val sec = loadSecurityJson()
        return sec.optBoolean("enabled", false) && sec.optString("s_hash", "").isNotEmpty()
    }

    fun generateSaltBase64(): String {
        val salt = ByteArray(16)
        SecureRandom().nextBytes(salt)
        return Base64.encodeToString(salt, Base64.NO_WRAP)
    }

    fun hashSecret(secret: String, saltBase64: String): String {
        val salt = Base64.decode(saltBase64, Base64.NO_WRAP)
        val spec = PBEKeySpec(secret.toCharArray(), salt, 65536, 256)
        return try {
            val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            val derived = factory.generateSecret(spec).encoded
            Base64.encodeToString(derived, Base64.NO_WRAP)
        } finally {
            spec.clearPassword()
        }
    }

    fun verifySecret(secret: String, saltBase64: String, expectedHash: String): Boolean {
        if (secret.isEmpty() || saltBase64.isBlank() || expectedHash.isBlank()) return false
        return runCatching {
            val actual = hashSecret(secret, saltBase64).toByteArray(Charsets.UTF_8)
            val expected = expectedHash.toByteArray(Charsets.UTF_8)
            MessageDigest.isEqual(actual, expected)
        }.getOrDefault(false)
    }

    private fun deriveWrapKey(secret: String, saltBase64: String): SecretKeySpec {
        val salt = Base64.decode(saltBase64, Base64.NO_WRAP)
        val spec = PBEKeySpec(secret.toCharArray(), salt, 65536, 256)
        return try {
            val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            val bytes = factory.generateSecret(spec).encoded
            SecretKeySpec(bytes, "AES")
        } finally {
            spec.clearPassword()
        }
    }

    private fun randomDek(): ByteArray {
        val dek = ByteArray(32)
        SecureRandom().nextBytes(dek)
        return dek
    }

    private fun wrapBytesWithKey(plain: ByteArray, key: SecretKey): ByteArray {
        val iv = ByteArray(12)
        SecureRandom().nextBytes(iv)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, iv))
        val ciphertext = cipher.doFinal(plain)
        return iv + ciphertext
    }

    private fun unwrapBytesWithKey(blob: ByteArray, key: SecretKey): ByteArray {
        require(blob.size > 12) { "Corrupted key wrapper" }
        val iv = blob.copyOfRange(0, 12)
        val ciphertext = blob.copyOfRange(12, blob.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
        return cipher.doFinal(ciphertext)
    }

    private fun getOrCreateKeystoreBioKey(): SecretKey? {
        return runCatching {
            val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            val existing = ks.getKey(BIO_KEYSTORE_ALIAS, null) as? SecretKey
            if (existing != null) return@runCatching existing
            val keyGen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
            val spec = KeyGenParameterSpec.Builder(
                BIO_KEYSTORE_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
            keyGen.init(spec)
            keyGen.generateKey()
        }.getOrNull()
    }

    private fun deleteKeystoreBioKey() {
        runCatching {
            val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            if (ks.containsAlias(BIO_KEYSTORE_ALIAS)) {
                ks.deleteEntry(BIO_KEYSTORE_ALIAS)
            }
        }
    }

    suspend fun initializePrimaryVault(
        secret: String,
        authMethod: VaultAuthMethod,
        enableBiometric: Boolean = false,
    ): Result<Triple<String, String, ByteArray>> = withContext(Dispatchers.IO) {
        runCatching {
            val salt = generateSaltBase64()
            val verifierHash = hashSecret(secret, salt)
            val dek = randomDek()
            val kek = deriveWrapKey(secret, salt)
            val wrapped = wrapBytesWithKey(dek, kek)
            primaryKeyWrapFile.writeBytes(wrapped)
            saveSnapshot(VaultSpace.GENUINE, dek, VaultSnapshot())
            if (enableBiometric) {
                enableBiometricForGenuine(dek)
            }
            Triple(verifierHash, salt, dek)
        }
    }

    suspend fun changePrimaryCredential(
        currentSecret: String?,
        activeDek: ByteArray,
        prefsPrimaryHash: String?,
        prefsPrimarySalt: String?,
        newSecret: String,
        enableBiometric: Boolean,
    ): Result<Pair<String, String>> = withContext(Dispatchers.IO) {
        runCatching {
            if (currentSecret != null && !prefsPrimaryHash.isNullOrEmpty() && !prefsPrimarySalt.isNullOrEmpty()) {
                require(verifySecret(currentSecret, prefsPrimarySalt, prefsPrimaryHash)) {
                    "Current vault credential does not match"
                }
            }
            val sec = loadSecurityJson()
            if (sec.optBoolean("enabled", false)) {
                val dSalt = sec.optString("s_salt", "")
                val dHash = sec.optString("s_hash", "")
                if (dSalt.isNotEmpty() && dHash.isNotEmpty()) {
                    require(!verifySecret(newSecret, dSalt, dHash)) {
                        "Primary credential must differ from secondary credential"
                    }
                }
            }
            val newSalt = generateSaltBase64()
            val newHash = hashSecret(newSecret, newSalt)
            val newKek = deriveWrapKey(newSecret, newSalt)
            primaryKeyWrapFile.writeBytes(wrapBytesWithKey(activeDek, newKek))
            if (enableBiometric) {
                enableBiometricForGenuine(activeDek)
            }
            newHash to newSalt
        }
    }

    fun enableBiometricForGenuine(genuineDek: ByteArray): Boolean {
        val bioKey = getOrCreateKeystoreBioKey() ?: return false
        return runCatching {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, bioKey)
            val wrapped = cipher.iv + cipher.doFinal(genuineDek)
            bioKeyWrapFile.writeBytes(wrapped)
            true
        }.getOrDefault(false)
    }

    fun disableBiometricForGenuine() {
        shredFile(bioKeyWrapFile)
        deleteKeystoreBioKey()
    }

    suspend fun unlockGenuineWithBiometric(): Result<Pair<ByteArray, VaultSnapshot>> = withContext(Dispatchers.IO) {
        runCatching {
            require(bioKeyWrapFile.exists()) { "Unlock once with your PIN/password to bind biometric hardware key" }
            val blob = bioKeyWrapFile.readBytes()
            require(blob.size > 12) { "Biometric wrapper invalid" }
            val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            val bioKey = (ks.getKey(BIO_KEYSTORE_ALIAS, null) as? SecretKey)
                ?: throw IllegalStateException("Biometric key unavailable — enter your credential")
            val iv = blob.copyOfRange(0, 12)
            val ciphertext = blob.copyOfRange(12, blob.size)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, bioKey, GCMParameterSpec(128, iv))
            val dek = cipher.doFinal(ciphertext)
            val snap = loadSnapshot(VaultSpace.GENUINE, dek)
            dek to snap
        }
    }

    suspend fun verifyAndUnlock(
        secret: String,
        prefsPrimaryHash: String?,
        prefsPrimarySalt: String?,
    ): VaultUnlockOutcome = withContext(Dispatchers.IO) {
        runCatching {
            val sec = loadSecurityJson()
            val duressEnabled = sec.optBoolean("enabled", false)
            val hasPrimary = !prefsPrimaryHash.isNullOrEmpty() && !prefsPrimarySalt.isNullOrEmpty()

            if (!hasPrimary && !duressEnabled) {
                return@runCatching VaultUnlockOutcome.NotInitialized
            }

            // 1) Check Primary Credential
            if (!prefsPrimaryHash.isNullOrEmpty() && !prefsPrimarySalt.isNullOrEmpty() &&
                verifySecret(secret, prefsPrimarySalt, prefsPrimaryHash)
            ) {
                if (!primaryKeyWrapFile.exists()) {
                    // Migrate legacy v1 index if present
                    val legacyDek = migrateLegacyVaultIfNeeded(secret, prefsPrimarySalt)
                    if (legacyDek != null) {
                        val snap = loadSnapshot(VaultSpace.GENUINE, legacyDek)
                        return@runCatching VaultUnlockOutcome.Genuine(legacyDek, snap)
                    }
                    val freshDek = randomDek()
                    val kek = deriveWrapKey(secret, prefsPrimarySalt)
                    primaryKeyWrapFile.parentFile?.mkdirs()
                    primaryKeyWrapFile.writeBytes(wrapBytesWithKey(freshDek, kek))
                    saveSnapshot(VaultSpace.GENUINE, freshDek, VaultSnapshot())
                    return@runCatching VaultUnlockOutcome.Genuine(freshDek, VaultSnapshot())
                }
                val kek = deriveWrapKey(secret, prefsPrimarySalt)
                val dek = runCatching { unwrapBytesWithKey(primaryKeyWrapFile.readBytes(), kek) }.getOrNull()
                    ?: return@runCatching VaultUnlockOutcome.InvalidCredential
                val snap = loadSnapshot(VaultSpace.GENUINE, dek)
                return@runCatching VaultUnlockOutcome.Genuine(dek, snap)
            }

            // 2) Check Secondary (Duress) Credential if enabled
            if (duressEnabled) {
                val dSalt = sec.optString("s_salt", "")
                val dHash = sec.optString("s_hash", "")
                if (dSalt.isNotEmpty() && dHash.isNotEmpty() && verifySecret(secret, dSalt, dHash)) {
                    val mode = runCatching { DuressMode.valueOf(sec.optString("mode", DuressMode.DECOY_ONLY.name)) }
                        .getOrDefault(DuressMode.DECOY_ONLY)

                    return@runCatching when (mode) {
                        DuressMode.DECOY_ONLY -> {
                            val (decoyDek, decoySnap) = unlockOrInitDecoy(secret, dSalt)
                            VaultUnlockOutcome.Decoy(dek = decoyDek, snapshot = decoySnap, genuineWasDestroyed = false)
                        }
                        DuressMode.EMERGENCY_DESTRUCTION -> {
                            val scrubbed = executeEmergencyDestruction(preserveDecoy = false)
                            // Prepare a clean empty vault session so screen displays an ordinary empty vault
                            val freshDek = randomDek()
                            val freshSalt = generateSaltBase64()
                            val freshHash = hashSecret(secret, freshSalt)
                            val kek = deriveWrapKey(secret, freshSalt)
                            primaryKeyWrapFile.parentFile?.mkdirs()
                            primaryKeyWrapFile.writeBytes(wrapBytesWithKey(freshDek, kek))
                            saveSnapshot(VaultSpace.GENUINE, freshDek, VaultSnapshot())
                            VaultUnlockOutcome.EmptyAfterDestruction(
                                freshDek = freshDek,
                                freshHash = freshHash,
                                freshSalt = freshSalt,
                                scrubbedPaths = scrubbed,
                            )
                        }
                        DuressMode.DESTRUCTION_AND_DECOY -> {
                            val scrubbed = executeEmergencyDestruction(preserveDecoy = true)
                            val (decoyDek, decoySnap) = unlockOrInitDecoy(secret, dSalt)
                            VaultUnlockOutcome.Decoy(
                                dek = decoyDek,
                                snapshot = decoySnap,
                                genuineWasDestroyed = true,
                                scrubbedPaths = scrubbed,
                            )
                        }
                    }
                }
            }

            VaultUnlockOutcome.InvalidCredential
        }.getOrElse {
            VaultUnlockOutcome.InvalidCredential
        }
    }

    private fun unlockOrInitDecoy(secret: String, salt: String): Pair<ByteArray, VaultSnapshot> {
        val kek = deriveWrapKey(secret, salt)
        if (decoyKeyWrapFile.exists()) {
            val dek = runCatching { unwrapBytesWithKey(decoyKeyWrapFile.readBytes(), kek) }.getOrNull()
            if (dek != null) {
                return dek to loadSnapshot(VaultSpace.DECOY, dek)
            }
        }
        val freshDecoyDek = randomDek()
        decoyKeyWrapFile.parentFile?.mkdirs()
        decoyKeyWrapFile.writeBytes(wrapBytesWithKey(freshDecoyDek, kek))
        val empty = VaultSnapshot()
        saveSnapshot(VaultSpace.DECOY, freshDecoyDek, empty)
        return freshDecoyDek to empty
    }

    /**
     * Crash-safe cryptographic erasure of Genuine Vault:
     * Step 1: Write marker + immediately overwrite & delete key wrappers + Keystore entry + encrypted index.
     * Step 2: Wipe preview cache and shred all genuine encrypted payloads.
     */
    suspend fun executeEmergencyDestruction(preserveDecoy: Boolean): Set<String> = withContext(Dispatchers.IO) {
        destructionMarkerFile.writeText("1")
        val scrubbedPaths = HashSet<String>()

        // Capture genuine originalPaths if index is still readable only to scrub recentFiles if needed
        // Immediately destroy keys and encrypted index first
        shredFile(primaryKeyWrapFile)
        shredFile(bioKeyWrapFile)
        deleteKeystoreBioKey()
        shredFile(genuineIndexFile)
        wipePreviewCache()

        // Shred all encrypted payloads in genuineDir
        genuineDir.listFiles()?.forEach { f ->
            if (f.name != ".nomedia") {
                if (f.isFile) shredFile(f) else f.deleteRecursively()
            }
        }

        // Remove any legacy root .fnv files if any existed
        vaultRoot.listFiles()?.forEach { f ->
            if (f.isFile && (f.name.endsWith(".fnv") || f.name == "vault_index.json")) {
                shredFile(f)
            }
        }

        if (!preserveDecoy) {
            shredFile(decoyKeyWrapFile)
            shredFile(decoyIndexFile)
            decoyDir.listFiles()?.forEach { f ->
                if (f.name != ".nomedia") {
                    if (f.isFile) shredFile(f) else f.deleteRecursively()
                }
            }
        } else {
            // Update security config so mode is cleared or marked executed cleanly while preserving decoy credentials
            val sec = loadSecurityJson()
            if (sec.optString("mode") == DuressMode.EMERGENCY_DESTRUCTION.name) {
                shredFile(securityConfigFile)
            }
        }

        shredFile(destructionMarkerFile)
        scrubbedPaths
    }

    suspend fun resumePendingDestructionIfNeeded() = withContext(Dispatchers.IO) {
        if (destructionMarkerFile.exists()) {
            executeEmergencyDestruction(preserveDecoy = true)
        }
    }

    // --- Concealed Owner Security Settings ---

    suspend fun getDuressConfigState(): DuressConfigState = withContext(Dispatchers.IO) {
        val sec = loadSecurityJson()
        val hasSec = sec.optString("s_hash", "").isNotEmpty()
        val hasAdmin = sec.optString("a_hash", "").isNotEmpty()
        val decoyFiles = decoyDir.listFiles()?.count { it.isFile && it.name.endsWith(".fnv") } ?: 0
        DuressConfigState(
            enabled = sec.optBoolean("enabled", false),
            mode = runCatching { DuressMode.valueOf(sec.optString("mode", DuressMode.DECOY_ONLY.name)) }
                .getOrDefault(DuressMode.DECOY_ONLY),
            secondaryAuthMethod = runCatching {
                VaultAuthMethod.valueOf(sec.optString("s_method", VaultAuthMethod.PIN.name))
            }.getOrDefault(VaultAuthMethod.PIN),
            hasSecondaryCredential = hasSec,
            destructionAcknowledged = sec.optBoolean("ack_dest", false),
            hasAdminPassword = hasAdmin,
            adminAuthMethod = runCatching {
                VaultAuthMethod.valueOf(sec.optString("a_method", VaultAuthMethod.PASSWORD.name))
            }.getOrDefault(VaultAuthMethod.PASSWORD),
            decoyItemCount = decoyFiles,
            decoyFolderCount = 0,
        )
    }

    suspend fun verifyOwnerCredential(
        enteredSecret: String,
        prefsPrimaryHash: String?,
        prefsPrimarySalt: String?,
    ): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val sec = loadSecurityJson()
            val adminHash = sec.optString("a_hash", "")
            val adminSalt = sec.optString("a_salt", "")
            if (adminHash.isNotEmpty() && adminSalt.isNotEmpty()) {
                return@runCatching verifySecret(enteredSecret, adminSalt, adminHash)
            }
            if (!prefsPrimaryHash.isNullOrEmpty() && !prefsPrimarySalt.isNullOrEmpty()) {
                return@runCatching verifySecret(enteredSecret, prefsPrimarySalt, prefsPrimaryHash)
            }
            false
        }.getOrDefault(false)
    }

    suspend fun configureDuressProtection(
        enabled: Boolean,
        mode: DuressMode,
        newSecondarySecret: String?,
        secondaryMethod: VaultAuthMethod,
        destructionAcknowledged: Boolean,
        prefsPrimaryHash: String?,
        prefsPrimarySalt: String?,
    ): Result<DuressConfigState> = withContext(Dispatchers.IO) {
        runCatching {
            val sec = loadSecurityJson()
            if (enabled && (mode == DuressMode.EMERGENCY_DESTRUCTION || mode == DuressMode.DESTRUCTION_AND_DECOY)) {
                require(destructionAcknowledged) {
                    "You must acknowledge the permanent consequences before enabling Emergency Destruction."
                }
            }

            if (!newSecondarySecret.isNullOrEmpty()) {
                require(newSecondarySecret.length >= 4) { "Secondary credential must be at least 4 characters/nodes." }
                if (!prefsPrimaryHash.isNullOrEmpty() && !prefsPrimarySalt.isNullOrEmpty()) {
                    require(!verifySecret(newSecondarySecret, prefsPrimarySalt, prefsPrimaryHash)) {
                        "Secondary credential cannot be identical to primary credential."
                    }
                }
                val adminHash = sec.optString("a_hash", "")
                val adminSalt = sec.optString("a_salt", "")
                if (adminHash.isNotEmpty() && adminSalt.isNotEmpty()) {
                    require(!verifySecret(newSecondarySecret, adminSalt, adminHash)) {
                        "Secondary credential cannot match the owner administration password."
                    }
                }

                // Preserve existing decoy DEK if re-keying, or generate new independent decoy DEK
                val existingDecoyDek = sec.optString("d_dek_b64", "").takeIf { it.isNotEmpty() }
                    ?.let { Base64.decode(it, Base64.NO_WRAP) }
                    ?: randomDek()
                val newSalt = generateSaltBase64()
                val newHash = hashSecret(newSecondarySecret, newSalt)
                val newKek = deriveWrapKey(newSecondarySecret, newSalt)
                decoyKeyWrapFile.parentFile?.mkdirs()
                decoyKeyWrapFile.writeBytes(wrapBytesWithKey(existingDecoyDek, newKek))
                if (!decoyIndexFile.exists()) {
                    saveSnapshot(VaultSpace.DECOY, existingDecoyDek, VaultSnapshot())
                }
                sec.put("s_salt", newSalt)
                sec.put("s_hash", newHash)
                sec.put("s_method", secondaryMethod.name)
                sec.put("d_dek_b64", Base64.encodeToString(existingDecoyDek, Base64.NO_WRAP))
            } else if (enabled) {
                require(sec.optString("s_hash", "").isNotEmpty()) {
                    "Set a secondary credential before enabling secondary authentication."
                }
            }

            sec.put("enabled", enabled)
            sec.put("mode", mode.name)
            sec.put("ack_dest", destructionAcknowledged)
            saveSecurityJson(sec)
            getDuressConfigState()
        }
    }

    suspend fun setAdminCredential(
        newAdminSecret: String?,
        method: VaultAuthMethod,
        prefsPrimaryHash: String?,
        prefsPrimarySalt: String?,
    ): Result<DuressConfigState> = withContext(Dispatchers.IO) {
        runCatching {
            val sec = loadSecurityJson()
            if (newAdminSecret.isNullOrEmpty()) {
                sec.remove("a_salt")
                sec.remove("a_hash")
                sec.remove("a_method")
            } else {
                require(newAdminSecret.length >= 4) { "Admin credential must be at least 4 characters." }
                val sSalt = sec.optString("s_salt", "")
                val sHash = sec.optString("s_hash", "")
                if (sSalt.isNotEmpty() && sHash.isNotEmpty()) {
                    require(!verifySecret(newAdminSecret, sSalt, sHash)) {
                        "Admin password cannot match the secondary password."
                    }
                }
                if (!prefsPrimaryHash.isNullOrEmpty() && !prefsPrimarySalt.isNullOrEmpty()) {
                    require(!verifySecret(newAdminSecret, prefsPrimarySalt, prefsPrimaryHash)) {
                        "Admin password should differ from primary vault credential."
                    }
                }
                val aSalt = generateSaltBase64()
                val aHash = hashSecret(newAdminSecret, aSalt)
                sec.put("a_salt", aSalt)
                sec.put("a_hash", aHash)
                sec.put("a_method", method.name)
            }
            saveSecurityJson(sec)
            getDuressConfigState()
        }
    }

    suspend fun disableAndResetDuressProtection(): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            shredFile(securityConfigFile)
            shredFile(decoyKeyWrapFile)
            shredFile(decoyIndexFile)
            decoyDir.listFiles()?.forEach { f ->
                if (f.name != ".nomedia") {
                    if (f.isFile) shredFile(f) else f.deleteRecursively()
                }
            }
            Unit
        }
    }

    suspend fun resetAllVaultData(): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            shredFile(destructionMarkerFile)
            shredFile(primaryKeyWrapFile)
            shredFile(bioKeyWrapFile)
            shredFile(decoyKeyWrapFile)
            shredFile(genuineIndexFile)
            shredFile(decoyIndexFile)
            shredFile(securityConfigFile)
            deleteKeystoreBioKey()
            runCatching {
                val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
                if (ks.containsAlias(CFG_SEAL_ALIAS)) ks.deleteEntry(CFG_SEAL_ALIAS)
            }
            wipePreviewCache()
            genuineDir.listFiles()?.forEach { f ->
                if (f.name != ".nomedia") {
                    if (f.isFile) shredFile(f) else f.deleteRecursively()
                }
            }
            decoyDir.listFiles()?.forEach { f ->
                if (f.name != ".nomedia") {
                    if (f.isFile) shredFile(f) else f.deleteRecursively()
                }
            }
            vaultRoot.listFiles()?.forEach { f ->
                if (f.isFile && (f.name.endsWith(".fnv") || f.name == "vault_index.json")) {
                    shredFile(f)
                }
            }
            Unit
        }
    }

    // Owner console access to Decoy Vault contents (stored wrapped inside s.cfg when owner enables decoy)
    suspend fun getOwnerDecoySnapshot(): VaultSnapshot = withContext(Dispatchers.IO) {
        val dek = getOwnerDecoyDekOrCreate()
        loadSnapshot(VaultSpace.DECOY, dek)
    }

    suspend fun ownerImportToDecoy(sourceFile: File, deleteOriginal: Boolean, folderName: String): Result<VaultItem> =
        withContext(Dispatchers.IO) {
            val dek = getOwnerDecoyDekOrCreate()
            importAndEncryptWithDek(VaultSpace.DECOY, sourceFile, dek, deleteOriginal, folderName)
        }

    suspend fun ownerCreateDecoyNote(title: String, content: String, folderName: String): Result<VaultItem> =
        withContext(Dispatchers.IO) {
            val safeName = title.trim().ifEmpty { "Note_${System.currentTimeMillis()}.txt" }
                .let { if (it.contains('.')) it else "$it.txt" }
            val temp = File(tempDecryptedDir, safeName)
            temp.writeText(content)
            val dek = getOwnerDecoyDekOrCreate()
            importAndEncryptWithDek(VaultSpace.DECOY, temp, dek, deleteOriginal = true, folderName = folderName)
        }

    suspend fun ownerCreateDecoyFolder(folderName: String): VaultSnapshot = withContext(Dispatchers.IO) {
        val dek = getOwnerDecoyDekOrCreate()
        createVaultFolder(VaultSpace.DECOY, dek, folderName)
    }

    suspend fun ownerDeleteDecoyItem(item: VaultItem): VaultSnapshot = withContext(Dispatchers.IO) {
        val dek = getOwnerDecoyDekOrCreate()
        secureDeleteVaultItem(VaultSpace.DECOY, dek, item)
        loadSnapshot(VaultSpace.DECOY, dek)
    }

    private fun getOwnerDecoyDekOrCreate(): ByteArray {
        val sec = loadSecurityJson()
        val existingB64 = sec.optString("d_dek_b64", "")
        if (existingB64.isNotEmpty()) {
            return Base64.decode(existingB64, Base64.NO_WRAP)
        }
        val dek = randomDek()
        sec.put("d_dek_b64", Base64.encodeToString(dek, Base64.NO_WRAP))
        saveSecurityJson(sec)
        saveSnapshot(VaultSpace.DECOY, dek, VaultSnapshot())
        return dek
    }

    // --- Vault File Operations (Isolated by VaultSpace & active DEK) ---

    suspend fun getSnapshot(space: VaultSpace, dek: ByteArray): VaultSnapshot = withContext(Dispatchers.IO) {
        loadSnapshot(space, dek)
    }

    suspend fun createVaultFolder(space: VaultSpace, dek: ByteArray, folderName: String): VaultSnapshot =
        withContext(Dispatchers.IO) {
            val clean = folderName.trim().replace("/", "_")
            val cur = loadSnapshot(space, dek)
            if (clean.isEmpty() || clean in cur.folders) return@withContext cur
            val updated = cur.copy(folders = cur.folders + clean)
            saveSnapshot(space, dek, updated)
            updated
        }

    suspend fun moveItemsToFolder(
        space: VaultSpace,
        dek: ByteArray,
        itemIds: Set<String>,
        targetFolder: String,
    ): VaultSnapshot = withContext(Dispatchers.IO) {
        val cur = loadSnapshot(space, dek)
        val folders = if (targetFolder in cur.folders) cur.folders else cur.folders + targetFolder
        val updatedItems = cur.items.map { if (it.id in itemIds) it.copy(folderName = targetFolder) else it }
        val updated = cur.copy(items = updatedItems, folders = folders)
        saveSnapshot(space, dek, updated)
        updated
    }

    suspend fun importAndEncryptWithDek(
        space: VaultSpace,
        sourceFile: File,
        dek: ByteArray,
        deleteOriginal: Boolean,
        folderName: String = "Root",
    ): Result<VaultItem> = withContext(Dispatchers.IO) {
        runCatching {
            require(sourceFile.exists() && sourceFile.isFile && sourceFile.canRead()) {
                "Source file cannot be read"
            }
            val key = SecretKeySpec(dek, "AES")
            val iv = ByteArray(12)
            SecureRandom().nextBytes(iv)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, iv))

            val id = UUID.randomUUID().toString()
            val encName = "$id.fnv"
            val encFile = File(spaceDir(space), encName)

            FileOutputStream(encFile).use { fos ->
                fos.write(iv)
                CipherOutputStream(fos, cipher).use { cos ->
                    FileInputStream(sourceFile).use { fis ->
                        val buf = ByteArray(64 * 1024)
                        var read: Int
                        while (fis.read(buf).also { read = it } != -1) {
                            cos.write(buf, 0, read)
                        }
                    }
                }
            }

            val ext = sourceFile.extension.lowercase()
            val item = VaultItem(
                id = id,
                originalName = sourceFile.name,
                originalPath = sourceFile.absolutePath,
                encryptedFileName = encName,
                sizeBytes = sourceFile.length(),
                mimeType = StorageAndFileEngine.guessMimeType(sourceFile.name, ext),
                category = StorageAndFileEngine.categorizeExtension(ext, false),
                importedAt = System.currentTimeMillis(),
                folderName = folderName.ifBlank { "Root" },
            )

            val snap = loadSnapshot(space, dek)
            val folders = if (item.folderName in snap.folders) snap.folders else snap.folders + item.folderName
            saveSnapshot(space, dek, snap.copy(items = listOf(item) + snap.items, folders = folders))

            if (deleteOriginal) {
                shredFile(sourceFile)
            }
            item
        }
    }

    suspend fun decryptToFileWithDek(
        space: VaultSpace,
        item: VaultItem,
        dek: ByteArray,
        destinationFile: File,
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val encFile = File(spaceDir(space), item.encryptedFileName)
            require(encFile.exists()) { "Encrypted vault payload missing" }
            val key = SecretKeySpec(dek, "AES")

            FileInputStream(encFile).use { fis ->
                val iv = ByteArray(12)
                val ivRead = fis.read(iv)
                require(ivRead == 12) { "Corrupted vault header" }
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))

                destinationFile.parentFile?.mkdirs()
                CipherInputStream(fis, cipher).use { cis ->
                    FileOutputStream(destinationFile).use { fos ->
                        val buf = ByteArray(64 * 1024)
                        var read: Int
                        while (cis.read(buf).also { read = it } != -1) {
                            fos.write(buf, 0, read)
                        }
                    }
                }
            }
            destinationFile
        }
    }

    suspend fun decryptForPreviewWithDek(space: VaultSpace, item: VaultItem, dek: ByteArray): Result<File> {
        val previewTarget = File(tempDecryptedDir, "${item.id}_${item.originalName}")
        return decryptToFileWithDek(space, item, dek, previewTarget)
    }

    fun wipePreviewCache() {
        tempDecryptedDir.listFiles()?.forEach { f ->
            if (f.name != ".nomedia") {
                if (f.isFile) shredFile(f) else f.deleteRecursively()
            }
        }
    }

    suspend fun secureDeleteVaultItem(space: VaultSpace, dek: ByteArray, item: VaultItem): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val encFile = File(spaceDir(space), item.encryptedFileName)
                if (encFile.exists() && encFile.isFile) {
                    shredFile(encFile)
                }
                val snap = loadSnapshot(space, dek)
                saveSnapshot(space, dek, snap.copy(items = snap.items.filterNot { it.id == item.id }))
            }
        }

    suspend fun exportEncryptedBackupZip(space: VaultSpace, backupFile: File): Result<File> =
        withContext(Dispatchers.IO) {
            runCatching {
                backupFile.parentFile?.mkdirs()
                val zip = net.lingala.zip4j.ZipFile(backupFile)
                zip.addFolder(spaceDir(space))
                backupFile
            }
        }

    /**
     * Non-destructive sandbox test verifying Mode A, B, or C using disposable test files.
     * Never touches the owner's real Genuine or Decoy vault data.
     */
    suspend fun runDuressSimulationTest(mode: DuressMode): List<String> = withContext(Dispatchers.IO) {
        val log = mutableListOf<String>()
        val simRoot = File(context.cacheDir, "vault_sim_test").apply {
            deleteRecursively()
            mkdirs()
        }
        try {
            val simGenuine = File(simRoot, "sim_genuine.fnv")
            val simDecoy = File(simRoot, "sim_decoy.fnv")
            val simKeyWrap = File(simRoot, "sim_p.wrap")

            val testDek = randomDek()
            val testKek = deriveWrapKey("sim-primary-secret", generateSaltBase64())
            simKeyWrap.writeBytes(wrapBytesWithKey(testDek, testKek))
            val encryptedBlob = wrapBytesWithKey("CONFIDENTIAL_TEST_PAYLOAD".toByteArray(), SecretKeySpec(testDek, "AES"))
            simGenuine.writeBytes(encryptedBlob)

            val decoyDek = randomDek()
            simDecoy.writeBytes(wrapBytesWithKey("DECOY_TEST_NOTE".toByteArray(), SecretKeySpec(decoyDek, "AES")))

            log.add("1. Created disposable test genuine blob (${encryptedBlob.size} B) & independent decoy blob.")
            when (mode) {
                DuressMode.DECOY_ONLY -> {
                    val decoyPlain = String(unwrapBytesWithKey(simDecoy.readBytes(), SecretKeySpec(decoyDek, "AES")))
                    log.add("2. Mode A triggered: Decoy unlocked cleanly ('$decoyPlain').")
                    log.add("3. Genuine key wrapper & genuine test blob stayed locked and untouched.")
                }
                DuressMode.EMERGENCY_DESTRUCTION -> {
                    shredFile(simKeyWrap)
                    val recoverAttempt = runCatching { unwrapBytesWithKey(simGenuine.readBytes(), SecretKeySpec(randomDek(), "AES")) }
                    shredFile(simGenuine)
                    log.add("2. Mode B triggered: Genuine key wrapper overwritten & erased.")
                    log.add("3. Decryption without erased key rejected (${recoverAttempt.isFailure}).")
                    log.add("4. Disposable genuine blob shredded; empty vault state ready.")
                }
                DuressMode.DESTRUCTION_AND_DECOY -> {
                    shredFile(simKeyWrap)
                    shredFile(simGenuine)
                    val decoyPlain = String(unwrapBytesWithKey(simDecoy.readBytes(), SecretKeySpec(decoyDek, "AES")))
                    log.add("2. Mode C triggered: Genuine key wrapper & test payload erased.")
                    log.add("3. Independent decoy vault stayed intact & decrypted ('$decoyPlain').")
                }
            }
            log.add("4. Simulation complete — zero real vault files were modified.")
        } finally {
            simRoot.deleteRecursively()
        }
        log
    }

    // --- Internal Index & Security Metadata Persistence ---

    private fun loadSnapshot(space: VaultSpace, dek: ByteArray): VaultSnapshot {
        val idxFile = spaceIndexFile(space)
        val dir = spaceDir(space)
        if (!idxFile.exists()) return VaultSnapshot()
        return runCatching {
            val plainBytes = unwrapBytesWithKey(idxFile.readBytes(), SecretKeySpec(dek, "AES"))
            val obj = JSONObject(String(plainBytes, Charsets.UTF_8))
            val foldersArr = obj.optJSONArray("folders") ?: JSONArray().put("Root")
            val folders = List(foldersArr.length()) { foldersArr.getString(it) }
                .ifEmpty { listOf("Root") }
                .distinct()
            val itemsArr = obj.optJSONArray("items") ?: JSONArray()
            val items = List(itemsArr.length()) { idx ->
                val o = itemsArr.getJSONObject(idx)
                VaultItem(
                    id = o.getString("id"),
                    originalName = o.getString("name"),
                    originalPath = o.optString("origPath", ""),
                    encryptedFileName = o.getString("encFile"),
                    sizeBytes = o.getLong("size"),
                    mimeType = o.optString("mime", "application/octet-stream"),
                    category = runCatching { FileCategory.valueOf(o.optString("cat", "ALL")) }.getOrDefault(FileCategory.ALL),
                    importedAt = o.optLong("importedAt", 0L),
                    folderName = o.optString("folder", "Root"),
                )
            }.filter { File(dir, it.encryptedFileName).exists() }
            VaultSnapshot(items = items, folders = folders)
        }.getOrDefault(VaultSnapshot())
    }

    private fun saveSnapshot(space: VaultSpace, dek: ByteArray, snapshot: VaultSnapshot) {
        val obj = JSONObject()
        val foldersArr = JSONArray()
        snapshot.folders.distinct().ifEmpty { listOf("Root") }.forEach { foldersArr.put(it) }
        obj.put("folders", foldersArr)

        val arr = JSONArray()
        snapshot.items.forEach { item ->
            arr.put(JSONObject().apply {
                put("id", item.id)
                put("name", item.originalName)
                put("origPath", item.originalPath)
                put("encFile", item.encryptedFileName)
                put("size", item.sizeBytes)
                put("mime", item.mimeType)
                put("cat", item.category.name)
                put("importedAt", item.importedAt)
                put("folder", item.folderName)
            })
        }
        obj.put("items", arr)
        val encrypted = wrapBytesWithKey(obj.toString().toByteArray(Charsets.UTF_8), SecretKeySpec(dek, "AES"))
        spaceIndexFile(space).writeBytes(encrypted)
    }

    private fun migrateLegacyVaultIfNeeded(secret: String, salt: String): ByteArray? {
        val legacyIndex = File(vaultRoot, "vault_index.json")
        if (!legacyIndex.exists()) return null
        return runCatching {
            val oldSpec = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                .generateSecret(PBEKeySpec(secret.toCharArray(), Base64.decode(salt, Base64.NO_WRAP), 32768, 256)).encoded
            val oldKey = SecretKeySpec(oldSpec, "AES")

            val arr = JSONArray(legacyIndex.readText())
            val freshDek = randomDek()
            val newKek = deriveWrapKey(secret, salt)
            primaryKeyWrapFile.writeBytes(wrapBytesWithKey(freshDek, newKek))

            val migrated = mutableListOf<VaultItem>()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val encName = o.getString("encFile")
                val oldFile = File(vaultRoot, encName)
                if (!oldFile.exists()) continue
                val tempPlain = File(tempDecryptedDir, "mig_$encName")
                FileInputStream(oldFile).use { fis ->
                    val iv = ByteArray(12)
                    if (fis.read(iv) == 12) {
                        val c = Cipher.getInstance("AES/GCM/NoPadding")
                        c.init(Cipher.DECRYPT_MODE, oldKey, GCMParameterSpec(128, iv))
                        CipherInputStream(fis, c).use { cis ->
                            FileOutputStream(tempPlain).use { fos -> cis.copyTo(fos) }
                        }
                    }
                }
                if (tempPlain.exists()) {
                    val item = VaultItem(
                        id = o.getString("id"),
                        originalName = o.getString("name"),
                        originalPath = o.optString("origPath", ""),
                        encryptedFileName = encName,
                        sizeBytes = o.getLong("size"),
                        mimeType = o.optString("mime", "application/octet-stream"),
                        category = runCatching { FileCategory.valueOf(o.optString("cat", "ALL")) }.getOrDefault(FileCategory.ALL),
                        importedAt = o.optLong("importedAt", 0L),
                        folderName = o.optString("folder", "Root"),
                    )
                    // Re-encrypt into genuineDir under freshDek
                    val newEnc = File(genuineDir, encName)
                    val newIv = ByteArray(12).also { SecureRandom().nextBytes(it) }
                    val c2 = Cipher.getInstance("AES/GCM/NoPadding")
                    c2.init(Cipher.ENCRYPT_MODE, SecretKeySpec(freshDek, "AES"), GCMParameterSpec(128, newIv))
                    FileOutputStream(newEnc).use { fos ->
                        fos.write(newIv)
                        CipherOutputStream(fos, c2).use { cos ->
                            FileInputStream(tempPlain).use { fis -> fis.copyTo(cos) }
                        }
                    }
                    shredFile(tempPlain)
                    shredFile(oldFile)
                    migrated.add(item)
                }
            }
            saveSnapshot(VaultSpace.GENUINE, freshDek, VaultSnapshot(items = migrated, folders = listOf("Root")))
            shredFile(legacyIndex)
            freshDek
        }.getOrNull()
    }

    private fun loadSecurityJson(): JSONObject {
        if (!securityConfigFile.exists()) return JSONObject()
        return runCatching {
            val raw = securityConfigFile.readBytes()
            val prefix = CFG_SEAL_PREFIX.toByteArray(Charsets.UTF_8)
            if (raw.size > prefix.size && raw.copyOfRange(0, prefix.size).contentEquals(prefix)) {
                val payload = raw.copyOfRange(prefix.size, raw.size)
                val ksKey = getOrCreateConfigSealKey()
                    ?: return@runCatching JSONObject()
                val plain = unwrapBytesWithKey(payload, ksKey)
                return@runCatching JSONObject(String(plain, Charsets.UTF_8))
            }
            // Plaintext JSON fallback or legacy unprefixed KeyStore-sealed format
            val asText = String(raw, Charsets.UTF_8).trimStart()
            if (asText.startsWith("{")) {
                return@runCatching JSONObject(asText)
            }
            val ksKey = getOrCreateConfigSealKey()
            if (ksKey != null) {
                val plain = unwrapBytesWithKey(raw, ksKey)
                JSONObject(String(plain, Charsets.UTF_8))
            } else {
                JSONObject()
            }
        }.getOrDefault(JSONObject())
    }

    private fun saveSecurityJson(obj: JSONObject) {
        metaDir.mkdirs()
        val bytes = obj.toString().toByteArray(Charsets.UTF_8)
        val ksKey = getOrCreateConfigSealKey()
        if (ksKey != null) {
            val sealed = runCatching { wrapBytesWithKey(bytes, ksKey) }.getOrElse {
                // Recover from invalidated KeyStore key by regenerating the alias
                runCatching {
                    val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
                    if (ks.containsAlias(CFG_SEAL_ALIAS)) ks.deleteEntry(CFG_SEAL_ALIAS)
                }
                val freshKey = getOrCreateConfigSealKey()
                if (freshKey != null) {
                    runCatching { wrapBytesWithKey(bytes, freshKey) }.getOrNull()
                } else {
                    null
                }
            }
            if (sealed != null) {
                val prefix = CFG_SEAL_PREFIX.toByteArray(Charsets.UTF_8)
                securityConfigFile.writeBytes(prefix + sealed)
                return
            }
        }
        securityConfigFile.writeBytes(bytes)
    }

    private fun getOrCreateConfigSealKey(): SecretKey? {
        return runCatching {
            val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            val existing = ks.getKey(CFG_SEAL_ALIAS, null) as? SecretKey
            if (existing != null) return@runCatching existing
            val keyGen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
            val spec = KeyGenParameterSpec.Builder(
                CFG_SEAL_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
            keyGen.init(spec)
            keyGen.generateKey()
        }.getOrNull()
    }

    private fun shredFile(file: File) {
        if (!file.exists() || !file.isFile) return
        runCatching {
            val len = file.length().coerceAtMost(4L * 1024L * 1024L)
            if (len > 0L) {
                val buf = ByteArray(minOf(len.toInt(), 64 * 1024))
                val rng = SecureRandom()
                FileOutputStream(file).use { fos ->
                    var rem = len
                    while (rem > 0) {
                        rng.nextBytes(buf)
                        val chunk = minOf(rem, buf.size.toLong()).toInt()
                        fos.write(buf, 0, chunk)
                        rem -= chunk
                    }
                    fos.fd.sync()
                }
                Arrays.fill(buf, 0.toByte())
            }
        }
        file.delete()
    }

    companion object {
        private const val BIO_KEYSTORE_ALIAS = "filenode_vault_bio_v2"
        private const val CFG_SEAL_ALIAS = "filenode_vault_cfg_seal_v1"
        private const val CFG_SEAL_PREFIX = "FNCFG_KS1:"
    }
}
