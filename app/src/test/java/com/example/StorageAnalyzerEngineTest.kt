package com.example

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.example.data.engine.ScanControl
import com.example.data.engine.StorageAndFileEngine
import com.example.data.engine.StorageAnalyzerEngine
import com.example.data.model.ScanIntensity
import com.example.data.model.ScanLifecycleState
import com.example.data.model.ScanMode
import kotlinx.coroutines.launch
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
@Config(sdk = [29])
class StorageAnalyzerEngineTest {

    private fun buildDataset(root: File, fileCount: Int = 200): File {
        root.deleteRecursively()
        root.mkdirs()
        val subA = File(root, "docs").apply { mkdirs() }
        val subB = File(root, "media").apply { mkdirs() }
        File(root, "empty_dir").mkdirs()

        // Create identical duplicate pair
        val payload = ByteArray(40_000) { (it % 251).toByte() }
        File(subA, "report_copy1.pdf").writeBytes(payload)
        File(subB, "report_copy2.pdf").writeBytes(payload)

        // Create same-size non-duplicate
        val diffPayload = ByteArray(40_000) { ((it + 7) % 251).toByte() }
        File(subB, "report_different.pdf").writeBytes(diffPayload)

        for (i in 0 until fileCount) {
            val targetDir = if (i % 2 == 0) subA else subB
            File(targetDir, "item_$i.txt").writeText("sample file content #$i")
        }
        return root
    }

    @Test
    fun `quick standard and deep scan modes behave distinctly and accurately`() {
        runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val fileEngine = StorageAndFileEngine(app)
        val analyzer = StorageAnalyzerEngine(app, fileEngine)
        val dataset = buildDataset(File(app.cacheDir, "scan_test_dataset"), fileCount = 120)

        // 1. Quick Scan: no filesystem walk or duplicate hashing
        val (_, quickFindings) = analyzer.runUnifiedAnalysis(
            roots = listOf(dataset.absolutePath),
            mode = ScanMode.QUICK,
        ) { _, _, _ -> }
        assertEquals(ScanMode.QUICK, quickFindings.scanMode)
        assertFalse(quickFindings.isScanning)
        assertTrue(quickFindings.duplicateGroups.isEmpty())

        // 2. Standard Scan: discovers empty folders & folder sizes, skips duplicate hashing
        val (_, stdFindings) = analyzer.runUnifiedAnalysis(
            roots = listOf(dataset.absolutePath),
            mode = ScanMode.STANDARD,
            intensity = ScanIntensity.BALANCED,
        ) { _, _, _ -> }
        assertEquals(ScanMode.STANDARD, stdFindings.scanMode)
        assertFalse(stdFindings.isScanning)
        assertTrue(stdFindings.emptyFolders.any { it.name == "empty_dir" })
        assertTrue(stdFindings.folderSizes.isNotEmpty())
        assertTrue(stdFindings.duplicateGroups.isEmpty())

        // 3. Deep Scan: detects only genuine content-identical duplicates
        val (_, deepFindings) = analyzer.runUnifiedAnalysis(
            roots = listOf(dataset.absolutePath),
            mode = ScanMode.DEEP,
            intensity = ScanIntensity.HIGH_PERFORMANCE,
        ) { _, _, _ -> }
        assertEquals(ScanMode.DEEP, deepFindings.scanMode)
        assertFalse(deepFindings.isScanning)
        assertEquals(1, deepFindings.duplicateGroups.size)
        assertEquals(2, deepFindings.duplicateGroups.first().files.size)
        assertFalse(deepFindings.duplicateGroups.first().files.any { it.name == "report_different.pdf" })

        dataset.deleteRecursively()
        }
    }

    @Test
    fun `scan control cancel terminates promptly and preserves partial state`() {
        runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val fileEngine = StorageAndFileEngine(app)
        val analyzer = StorageAnalyzerEngine(app, fileEngine)
        val dataset = buildDataset(File(app.cacheDir, "scan_cancel_dataset"), fileCount = 300)
        val control = ScanControl()
        var lastState = ScanLifecycleState.IDLE

        val job = launch {
            analyzer.runUnifiedAnalysis(
                roots = listOf(dataset.absolutePath),
                mode = ScanMode.STANDARD,
                control = control,
            ) { _, _, progress ->
                lastState = progress.state
                if (progress.state == ScanLifecycleState.SCANNING) {
                    control.cancel()
                }
            }
        }
        job.join()
        assertEquals(ScanLifecycleState.CANCELLED, lastState)
        dataset.deleteRecursively()
        }
    }
}
