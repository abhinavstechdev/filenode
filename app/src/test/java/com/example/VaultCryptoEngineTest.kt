package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.engine.DuressMode
import com.example.data.engine.VaultAuthMethod
import com.example.data.engine.VaultCryptoEngine
import com.example.data.engine.VaultSpace
import com.example.data.engine.VaultUnlockOutcome
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class VaultCryptoEngineTest {

    private fun newEngine(): VaultCryptoEngine {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        File(ctx.filesDir, ".filenode_vault").deleteRecursively()
        return VaultCryptoEngine(ctx)
    }

    @Test
    fun `mode A decoy isolates files while preserving genuine vault`() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val engine = newEngine()

        val (pHash, pSalt, gDek) = engine.initializePrimaryVault("1111", VaultAuthMethod.PIN).getOrThrow()
        val secretFile = File(ctx.cacheDir, "secret.txt").apply { writeText("TOP_SECRET_DATA") }
        engine.importAndEncryptWithDek(VaultSpace.GENUINE, secretFile, gDek, deleteOriginal = true).getOrThrow()

        // Secondary cannot match primary
        val sameReject = engine.configureDuressProtection(
            enabled = true,
            mode = DuressMode.DECOY_ONLY,
            newSecondarySecret = "1111",
            secondaryMethod = VaultAuthMethod.PIN,
            destructionAcknowledged = false,
            prefsPrimaryHash = pHash,
            prefsPrimarySalt = pSalt,
        )
        assertTrue(sameReject.isFailure)

        engine.configureDuressProtection(
            enabled = true,
            mode = DuressMode.DECOY_ONLY,
            newSecondarySecret = "9999",
            secondaryMethod = VaultAuthMethod.PIN,
            destructionAcknowledged = false,
            prefsPrimaryHash = pHash,
            prefsPrimarySalt = pSalt,
        ).getOrThrow()
        engine.ownerCreateDecoyNote("Grocery.txt", "Milk and bread", "Root").getOrThrow()

        // Secondary opens decoy only
        val decoyOut = engine.verifyAndUnlock("9999", pHash, pSalt)
        assertTrue(decoyOut is VaultUnlockOutcome.Decoy)
        val decoySnap = (decoyOut as VaultUnlockOutcome.Decoy).snapshot
        assertEquals(1, decoySnap.items.size)
        assertEquals("Grocery.txt", decoySnap.items.first().originalName)

        // Primary still opens genuine vault
        val genOut = engine.verifyAndUnlock("1111", pHash, pSalt)
        assertTrue(genOut is VaultUnlockOutcome.Genuine)
        assertEquals("secret.txt", (genOut as VaultUnlockOutcome.Genuine).snapshot.items.first().originalName)
    }

    @Test
    fun `mode C destroys genuine keys and files while preserving functional decoy`() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val engine = newEngine()

        val (pHash, pSalt, gDek) = engine.initializePrimaryVault("2580", VaultAuthMethod.PIN).getOrThrow()
        val secretFile = File(ctx.cacheDir, "private_doc.txt").apply { writeText("GENUINE_ONLY") }
        engine.importAndEncryptWithDek(VaultSpace.GENUINE, secretFile, gDek, deleteOriginal = true).getOrThrow()

        // Destruction requires explicit acknowledgment
        val unack = engine.configureDuressProtection(
            enabled = true,
            mode = DuressMode.DESTRUCTION_AND_DECOY,
            newSecondarySecret = "7410",
            secondaryMethod = VaultAuthMethod.PIN,
            destructionAcknowledged = false,
            prefsPrimaryHash = pHash,
            prefsPrimarySalt = pSalt,
        )
        assertTrue(unack.isFailure)

        engine.configureDuressProtection(
            enabled = true,
            mode = DuressMode.DESTRUCTION_AND_DECOY,
            newSecondarySecret = "7410",
            secondaryMethod = VaultAuthMethod.PIN,
            destructionAcknowledged = true,
            prefsPrimaryHash = pHash,
            prefsPrimarySalt = pSalt,
        ).getOrThrow()
        engine.ownerCreateDecoyNote("Holiday.txt", "Sunny beach plan", "Root").getOrThrow()

        // Trigger Mode C
        val out = engine.verifyAndUnlock("7410", pHash, pSalt)
        assertTrue(out is VaultUnlockOutcome.Decoy)
        val decoyOut = out as VaultUnlockOutcome.Decoy
        assertTrue(decoyOut.genuineWasDestroyed)
        assertEquals("Holiday.txt", decoyOut.snapshot.items.first().originalName)

        // Verify genuine files and key wrappers are completely wiped
        val gDir = File(ctx.filesDir, ".filenode_vault/g")
        val remainingFnv = gDir.listFiles()?.count { it.name.endsWith(".fnv") } ?: 0
        assertEquals(0, remainingFnv)
        assertFalse(File(ctx.filesDir, ".filenode_vault/.m/p.wrap").exists())

        // Subsequent unlocks still fail for wrong codes and open surviving decoy for secondary code
        assertTrue(engine.verifyAndUnlock("0000", null, null) is VaultUnlockOutcome.InvalidCredential)
        val decoyAgain = engine.verifyAndUnlock("7410", null, null)
        assertTrue(decoyAgain is VaultUnlockOutcome.Decoy)
        assertEquals(1, (decoyAgain as VaultUnlockOutcome.Decoy).snapshot.items.size)
    }

    @Test
    fun `mode B destroys genuine vault and shows ordinary empty vault`() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val engine = newEngine()

        val (pHash, pSalt, gDek) = engine.initializePrimaryVault("P:0-1-4-7", VaultAuthMethod.PATTERN).getOrThrow()
        val secretFile = File(ctx.cacheDir, "bank.txt").apply { writeText("ACCOUNT_999") }
        engine.importAndEncryptWithDek(VaultSpace.GENUINE, secretFile, gDek, deleteOriginal = true).getOrThrow()

        engine.configureDuressProtection(
            enabled = true,
            mode = DuressMode.EMERGENCY_DESTRUCTION,
            newSecondarySecret = "4321",
            secondaryMethod = VaultAuthMethod.PIN,
            destructionAcknowledged = true,
            prefsPrimaryHash = pHash,
            prefsPrimarySalt = pSalt,
        ).getOrThrow()

        val out = engine.verifyAndUnlock("4321", pHash, pSalt)
        assertTrue(out is VaultUnlockOutcome.EmptyAfterDestruction)

        val gDir = File(ctx.filesDir, ".filenode_vault/g")
        assertEquals(0, gDir.listFiles()?.count { it.name.endsWith(".fnv") } ?: 0)
    }
}
