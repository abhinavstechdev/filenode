package com.example.data.engine

import com.example.data.model.ArchiveEntryItem
import com.example.data.model.ArchiveFormat
import com.example.data.model.CompressionLevel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import net.lingala.zip4j.ZipFile
import net.lingala.zip4j.model.ZipParameters
import net.lingala.zip4j.model.enums.AesKeyStrength
import net.lingala.zip4j.model.enums.CompressionMethod
import net.lingala.zip4j.model.enums.EncryptionMethod
import org.apache.commons.compress.archivers.sevenz.SevenZArchiveEntry
import org.apache.commons.compress.archivers.sevenz.SevenZFile
import org.apache.commons.compress.archivers.sevenz.SevenZOutputFile
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorOutputStream
import org.apache.commons.compress.compressors.gzip.GzipCompressorInputStream
import org.apache.commons.compress.compressors.gzip.GzipCompressorOutputStream
import org.apache.commons.compress.compressors.xz.XZCompressorInputStream
import org.apache.commons.compress.compressors.xz.XZCompressorOutputStream
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.util.concurrent.atomic.AtomicBoolean

data class ArchiveProgress(
    val processedBytes: Long,
    val totalBytes: Long,
    val currentFile: String,
    val speedBytesPerSec: Long,
    val etaSeconds: Long,
)

class ArchiveEngine {

    fun detectFormat(file: File): ArchiveFormat? {
        val name = file.name.lowercase()
        return when {
            name.endsWith(".tar.gz") || name.endsWith(".tgz") -> ArchiveFormat.TAR_GZ
            name.endsWith(".tar.bz2") || name.endsWith(".tbz2") -> ArchiveFormat.TAR_BZ2
            name.endsWith(".tar.xz") || name.endsWith(".txz") -> ArchiveFormat.TAR_XZ
            name.endsWith(".tar") -> ArchiveFormat.TAR
            name.endsWith(".zip") -> ArchiveFormat.ZIP
            name.endsWith(".7z") -> ArchiveFormat.SEVEN_Z
            name.endsWith(".rar") -> ArchiveFormat.RAR
            else -> null
        }
    }

    suspend fun listEntries(archivePath: String, password: String? = null): Result<List<ArchiveEntryItem>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val file = File(archivePath)
                require(file.exists() && file.isFile) { "Archive not found" }
                val format = detectFormat(file)
                    ?: throw IllegalArgumentException("Unsupported archive extension: ${file.extension}")

                when (format) {
                    ArchiveFormat.ZIP -> {
                        val zip = if (!password.isNullOrEmpty()) ZipFile(file, password.toCharArray()) else ZipFile(file)
                        zip.fileHeaders.map { h ->
                            ArchiveEntryItem(
                                name = h.fileName,
                                isDirectory = h.isDirectory,
                                uncompressedSize = h.uncompressedSize,
                                compressedSize = h.compressedSize,
                                lastModified = h.lastModifiedTimeEpoch,
                                isEncrypted = h.isEncrypted,
                            )
                        }
                    }
                    ArchiveFormat.SEVEN_Z -> {
                        val builder = SevenZFile.builder().setFile(file)
                        if (!password.isNullOrEmpty()) builder.setPassword(password.toCharArray())
                        builder.get().use { sz ->
                            val list = mutableListOf<ArchiveEntryItem>()
                            var entry: SevenZArchiveEntry? = sz.nextEntry
                            while (entry != null) {
                                list.add(
                                    ArchiveEntryItem(
                                        name = entry.name,
                                        isDirectory = entry.isDirectory,
                                        uncompressedSize = entry.size,
                                        compressedSize = entry.size,
                                        lastModified = if (entry.hasLastModifiedDate) entry.lastModifiedDate.time else 0L,
                                        isEncrypted = false,
                                    )
                                )
                                entry = sz.nextEntry
                            }
                            list
                        }
                    }
                    ArchiveFormat.TAR, ArchiveFormat.TAR_GZ, ArchiveFormat.TAR_BZ2, ArchiveFormat.TAR_XZ -> {
                        openTarInputStream(file, format).use { tis ->
                            val list = mutableListOf<ArchiveEntryItem>()
                            var entry = tis.nextEntry
                            while (entry != null) {
                                list.add(
                                    ArchiveEntryItem(
                                        name = entry.name,
                                        isDirectory = entry.isDirectory,
                                        uncompressedSize = entry.size,
                                        compressedSize = entry.size,
                                        lastModified = entry.lastModifiedDate?.time ?: 0L,
                                        isEncrypted = false,
                                    )
                                )
                                entry = tis.nextEntry
                            }
                            list
                        }
                    }
                    ArchiveFormat.RAR -> {
                        // Inspect magic signature honestly without claiming unsupported RAR extraction
                        val magic = ByteArray(8)
                        FileInputStream(file).use { it.read(magic) }
                        val isRar5 = magic.take(7) == listOf<Byte>(0x52, 0x61, 0x72, 0x21, 0x1A, 0x07, 0x01)
                        val isRar4 = magic.take(6) == listOf<Byte>(0x52, 0x61, 0x72, 0x21, 0x1A, 0x07)
                        if (!isRar4 && !isRar5) {
                            throw IllegalStateException("File does not have a valid RAR signature.")
                        }
                        throw UnsupportedOperationException(
                            "RAR (${if (isRar5) "RAR5" else "RAR4"}) container verified. Built-in extraction is available for ZIP, 7Z, TAR, GZIP, BZIP2, and XZ; RAR requires an external unarchiver."
                        )
                    }
                }
            }
        }

    suspend fun createArchive(
        sourcePaths: List<String>,
        destinationFile: File,
        format: ArchiveFormat,
        compressionLevel: CompressionLevel,
        password: String?,
        splitSizeBytes: Long?,
        cancelFlag: AtomicBoolean,
        pauseFlag: AtomicBoolean,
        onProgress: (ArchiveProgress) -> Unit,
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            require(format.supportsCreation) { "${format.displayName} does not support creation in this utility." }
            val sources = sourcePaths.map { File(it) }.filter { it.exists() }
            require(sources.isNotEmpty()) { "Select at least one valid file or folder to compress." }

            val allFiles = collectFilesForProgress(sources)
            val totalBytes = allFiles.sumOf { if (it.isFile) it.length() else 0L }.coerceAtLeast(1L)
            destinationFile.parentFile?.mkdirs()
            if (destinationFile.exists()) destinationFile.delete()

            val startTime = System.currentTimeMillis()
            var processedBytes = 0L

            when (format) {
                ArchiveFormat.ZIP -> {
                    val zip = if (!password.isNullOrEmpty()) {
                        ZipFile(destinationFile, password.toCharArray())
                    } else {
                        ZipFile(destinationFile)
                    }
                    val params = ZipParameters().apply {
                        compressionMethod = if (compressionLevel == CompressionLevel.STORE) {
                            CompressionMethod.STORE
                        } else {
                            CompressionMethod.DEFLATE
                        }
                        this.compressionLevel = when (compressionLevel) {
                            CompressionLevel.STORE -> net.lingala.zip4j.model.enums.CompressionLevel.NO_COMPRESSION
                            CompressionLevel.FAST -> net.lingala.zip4j.model.enums.CompressionLevel.FAST
                            CompressionLevel.NORMAL -> net.lingala.zip4j.model.enums.CompressionLevel.NORMAL
                            CompressionLevel.MAXIMUM -> net.lingala.zip4j.model.enums.CompressionLevel.MAXIMUM
                            CompressionLevel.ULTRA -> net.lingala.zip4j.model.enums.CompressionLevel.ULTRA
                        }
                        if (!password.isNullOrEmpty()) {
                            isEncryptFiles = true
                            encryptionMethod = EncryptionMethod.AES
                            aesKeyStrength = AesKeyStrength.KEY_STRENGTH_256
                        }
                    }

                    val splitBytes = splitSizeBytes?.takeIf { it >= 65536L }
                    if (splitBytes != null && sources.none { it.isDirectory }) {
                        zip.createSplitZipFile(sources, params, true, splitBytes)
                        processedBytes = totalBytes
                        onProgress(buildProgress(processedBytes, totalBytes, destinationFile.name, startTime))
                    } else {
                        for (src in sources) {
                            waitIfPaused(pauseFlag, cancelFlag)
                            checkCancelled(cancelFlag)
                            if (src.isDirectory) {
                                zip.addFolder(src, params)
                                processedBytes += folderSize(src)
                            } else {
                                zip.addFile(src, params)
                                processedBytes += src.length()
                            }
                            onProgress(buildProgress(processedBytes.coerceAtMost(totalBytes), totalBytes, src.name, startTime))
                        }
                    }
                }
                ArchiveFormat.SEVEN_Z -> {
                    SevenZOutputFile(destinationFile).use { szOut ->
                        for (src in sources) {
                            val baseRoot = src.parentFile
                            addFileToSevenZ(szOut, src, baseRoot, cancelFlag, pauseFlag) { bytes, name ->
                                processedBytes += bytes
                                onProgress(buildProgress(processedBytes.coerceAtMost(totalBytes), totalBytes, name, startTime))
                            }
                        }
                    }
                }
                ArchiveFormat.TAR, ArchiveFormat.TAR_GZ, ArchiveFormat.TAR_BZ2, ArchiveFormat.TAR_XZ -> {
                    openTarOutputStream(destinationFile, format).use { tos ->
                        for (src in sources) {
                            val baseRoot = src.parentFile
                            addFileToTar(tos, src, baseRoot, cancelFlag, pauseFlag) { bytes, name ->
                                processedBytes += bytes
                                onProgress(buildProgress(processedBytes.coerceAtMost(totalBytes), totalBytes, name, startTime))
                            }
                        }
                        tos.finish()
                    }
                }
                ArchiveFormat.RAR -> throw UnsupportedOperationException("RAR creation is proprietary and not supported.")
            }
            destinationFile
        }
    }

    suspend fun extractArchive(
        archiveFile: File,
        destinationDir: File,
        password: String?,
        selectedEntryNames: Set<String>? = null,
        cancelFlag: AtomicBoolean,
        pauseFlag: AtomicBoolean,
        onProgress: (ArchiveProgress) -> Unit,
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val format = detectFormat(archiveFile)
                ?: throw IllegalArgumentException("Unsupported archive format")
            require(format.supportsExtraction) { "${format.displayName} extraction is not supported built-in." }
            destinationDir.mkdirs()

            val startTime = System.currentTimeMillis()
            val totalSize = archiveFile.length().coerceAtLeast(1L)
            var processed = 0L

            when (format) {
                ArchiveFormat.ZIP -> {
                    val zip = if (!password.isNullOrEmpty()) ZipFile(archiveFile, password.toCharArray()) else ZipFile(archiveFile)
                    val headers = zip.fileHeaders
                    val estTotal = headers.sumOf { it.uncompressedSize }.coerceAtLeast(totalSize)
                    if (selectedEntryNames.isNullOrEmpty()) {
                        for (h in headers) {
                            waitIfPaused(pauseFlag, cancelFlag)
                            checkCancelled(cancelFlag)
                            ensureSafeChildPath(destinationDir, h.fileName)
                            zip.extractFile(h, destinationDir.absolutePath)
                            processed += h.uncompressedSize
                            onProgress(buildProgress(processed.coerceAtMost(estTotal), estTotal, h.fileName, startTime))
                        }
                    } else {
                        for (name in selectedEntryNames) {
                            waitIfPaused(pauseFlag, cancelFlag)
                            checkCancelled(cancelFlag)
                            ensureSafeChildPath(destinationDir, name)
                            zip.extractFile(name, destinationDir.absolutePath)
                            val hSize = headers.firstOrNull { it.fileName == name }?.uncompressedSize ?: 0L
                            processed += hSize
                            onProgress(buildProgress(processed.coerceAtMost(estTotal), estTotal, name, startTime))
                        }
                    }
                }
                ArchiveFormat.SEVEN_Z -> {
                    SevenZFile.builder().setFile(archiveFile).get().use { sz ->
                        var entry = sz.nextEntry
                        val buf = ByteArray(64 * 1024)
                        while (entry != null) {
                            waitIfPaused(pauseFlag, cancelFlag)
                            checkCancelled(cancelFlag)
                            val shouldExtract = selectedEntryNames.isNullOrEmpty() || entry.name in selectedEntryNames
                            if (shouldExtract) {
                                val outFile = ensureSafeChildPath(destinationDir, entry.name)
                                if (entry.isDirectory) {
                                    outFile.mkdirs()
                                } else {
                                    outFile.parentFile?.mkdirs()
                                    FileOutputStream(outFile).use { fos ->
                                        var read: Int
                                        while (sz.read(buf).also { read = it } > 0) {
                                            fos.write(buf, 0, read)
                                            processed += read
                                            onProgress(buildProgress(processed, maxOf(processed, totalSize), entry.name, startTime))
                                        }
                                    }
                                }
                            }
                            entry = sz.nextEntry
                        }
                    }
                }
                ArchiveFormat.TAR, ArchiveFormat.TAR_GZ, ArchiveFormat.TAR_BZ2, ArchiveFormat.TAR_XZ -> {
                    openTarInputStream(archiveFile, format).use { tis ->
                        var entry = tis.nextEntry
                        val buf = ByteArray(64 * 1024)
                        while (entry != null) {
                            waitIfPaused(pauseFlag, cancelFlag)
                            checkCancelled(cancelFlag)
                            val shouldExtract = selectedEntryNames.isNullOrEmpty() || entry.name in selectedEntryNames
                            if (shouldExtract) {
                                val outFile = ensureSafeChildPath(destinationDir, entry.name)
                                if (entry.isDirectory) {
                                    outFile.mkdirs()
                                } else {
                                    outFile.parentFile?.mkdirs()
                                    FileOutputStream(outFile).use { fos ->
                                        var read: Int
                                        while (tis.read(buf).also { read = it } > 0) {
                                            fos.write(buf, 0, read)
                                            processed += read
                                            onProgress(buildProgress(processed, maxOf(processed, totalSize), entry.name, startTime))
                                        }
                                    }
                                }
                            }
                            entry = tis.nextEntry
                        }
                    }
                }
                ArchiveFormat.RAR -> throw UnsupportedOperationException("RAR extraction unsupported")
            }
            destinationDir
        }
    }

    suspend fun testIntegrity(archiveFile: File, password: String? = null): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val format = detectFormat(archiveFile) ?: throw IllegalArgumentException("Unknown archive format")
            when (format) {
                ArchiveFormat.ZIP -> {
                    val zip = if (!password.isNullOrEmpty()) ZipFile(archiveFile, password.toCharArray()) else ZipFile(archiveFile)
                    if (!zip.isValidZipFile) throw IllegalStateException("Corrupted ZIP header")
                    val headers = zip.fileHeaders
                    val buf = ByteArray(32 * 1024)
                    var checked = 0
                    for (h in headers) {
                        if (!h.isDirectory) {
                            zip.getInputStream(h).use { stream ->
                                while (stream.read(buf) != -1) {
                                    // Reading full stream validates CRC32 / AES auth tag
                                }
                            }
                            checked++
                        }
                    }
                    "Integrity OK: verified $checked entries in ${archiveFile.name}"
                }
                ArchiveFormat.SEVEN_Z -> {
                    SevenZFile.builder().setFile(archiveFile).get().use { sz ->
                        var count = 0
                        val buf = ByteArray(32 * 1024)
                        var entry = sz.nextEntry
                        while (entry != null) {
                            if (!entry.isDirectory) {
                                while (sz.read(buf) > 0) { /* verify stream */ }
                                count++
                            }
                            entry = sz.nextEntry
                        }
                        "Integrity OK: verified $count entries in 7Z archive"
                    }
                }
                ArchiveFormat.TAR, ArchiveFormat.TAR_GZ, ArchiveFormat.TAR_BZ2, ArchiveFormat.TAR_XZ -> {
                    openTarInputStream(archiveFile, format).use { tis ->
                        var count = 0
                        val buf = ByteArray(32 * 1024)
                        var entry = tis.nextEntry
                        while (entry != null) {
                            if (!entry.isDirectory) {
                                while (tis.read(buf) > 0) { /* verify stream */ }
                                count++
                            }
                            entry = tis.nextEntry
                        }
                        "Integrity OK: verified $count entries in ${format.displayName}"
                    }
                }
                ArchiveFormat.RAR -> "RAR header detected; full CRC test requires external unarchiver."
            }
        }
    }

    suspend fun removeZipEntry(archiveFile: File, entryName: String, password: String? = null): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val zip = if (!password.isNullOrEmpty()) ZipFile(archiveFile, password.toCharArray()) else ZipFile(archiveFile)
                zip.removeFile(entryName)
            }
        }

    suspend fun renameZipEntry(archiveFile: File, oldName: String, newName: String, password: String? = null): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val zip = if (!password.isNullOrEmpty()) ZipFile(archiveFile, password.toCharArray()) else ZipFile(archiveFile)
                zip.renameFile(oldName, newName)
            }
        }

    suspend fun addFilesToZip(archiveFile: File, filesToAdd: List<File>, password: String? = null): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val zip = if (!password.isNullOrEmpty()) ZipFile(archiveFile, password.toCharArray()) else ZipFile(archiveFile)
                val params = ZipParameters()
                filesToAdd.forEach { f ->
                    if (f.isDirectory) zip.addFolder(f, params) else zip.addFile(f, params)
                }
            }
        }

    private fun openTarInputStream(file: File, format: ArchiveFormat): TarArchiveInputStream {
        val raw: InputStream = BufferedInputStream(FileInputStream(file))
        val decompressed: InputStream = when (format) {
            ArchiveFormat.TAR -> raw
            ArchiveFormat.TAR_GZ -> GzipCompressorInputStream(raw)
            ArchiveFormat.TAR_BZ2 -> BZip2CompressorInputStream(raw)
            ArchiveFormat.TAR_XZ -> XZCompressorInputStream(raw)
            else -> raw
        }
        return TarArchiveInputStream(decompressed)
    }

    private fun openTarOutputStream(file: File, format: ArchiveFormat): TarArchiveOutputStream {
        val raw = BufferedOutputStream(FileOutputStream(file))
        val compressed = when (format) {
            ArchiveFormat.TAR -> raw
            ArchiveFormat.TAR_GZ -> GzipCompressorOutputStream(raw)
            ArchiveFormat.TAR_BZ2 -> BZip2CompressorOutputStream(raw)
            ArchiveFormat.TAR_XZ -> XZCompressorOutputStream(raw)
            else -> raw
        }
        return TarArchiveOutputStream(compressed).apply {
            setLongFileMode(TarArchiveOutputStream.LONGFILE_POSIX)
            setBigNumberMode(TarArchiveOutputStream.BIGNUMBER_POSIX)
        }
    }

    private fun addFileToTar(
        tos: TarArchiveOutputStream,
        file: File,
        baseRoot: File?,
        cancelFlag: AtomicBoolean,
        pauseFlag: AtomicBoolean,
        onBytes: (Long, String) -> Unit,
    ) {
        waitIfPaused(pauseFlag, cancelFlag)
        checkCancelled(cancelFlag)
        val rel = if (baseRoot != null) file.relativeTo(baseRoot).path else file.name
        val entryName = if (file.isDirectory && !rel.endsWith("/")) "$rel/" else rel
        val entry = TarArchiveEntry(file, entryName)
        tos.putArchiveEntry(entry)
        if (file.isFile) {
            val buf = ByteArray(64 * 1024)
            FileInputStream(file).use { fis ->
                var read: Int
                while (fis.read(buf).also { read = it } != -1) {
                    waitIfPaused(pauseFlag, cancelFlag)
                    checkCancelled(cancelFlag)
                    tos.write(buf, 0, read)
                    onBytes(read.toLong(), file.name)
                }
            }
        }
        tos.closeArchiveEntry()
        if (file.isDirectory) {
            file.listFiles()?.forEach { addFileToTar(tos, it, baseRoot, cancelFlag, pauseFlag, onBytes) }
        }
    }

    private fun addFileToSevenZ(
        szOut: SevenZOutputFile,
        file: File,
        baseRoot: File?,
        cancelFlag: AtomicBoolean,
        pauseFlag: AtomicBoolean,
        onBytes: (Long, String) -> Unit,
    ) {
        waitIfPaused(pauseFlag, cancelFlag)
        checkCancelled(cancelFlag)
        val rel = if (baseRoot != null) file.relativeTo(baseRoot).path else file.name
        val entry = szOut.createArchiveEntry(file, rel)
        szOut.putArchiveEntry(entry)
        if (file.isFile) {
            val buf = ByteArray(64 * 1024)
            FileInputStream(file).use { fis ->
                var read: Int
                while (fis.read(buf).also { read = it } != -1) {
                    waitIfPaused(pauseFlag, cancelFlag)
                    checkCancelled(cancelFlag)
                    szOut.write(buf, 0, read)
                    onBytes(read.toLong(), file.name)
                }
            }
        }
        szOut.closeArchiveEntry()
        if (file.isDirectory) {
            file.listFiles()?.forEach { addFileToSevenZ(szOut, it, baseRoot, cancelFlag, pauseFlag, onBytes) }
        }
    }

    private fun ensureSafeChildPath(destDir: File, entryName: String): File {
        val out = File(destDir, entryName)
        val canonicalDest = destDir.canonicalPath + File.separator
        val canonicalOut = out.canonicalPath
        if (!canonicalOut.startsWith(canonicalDest) && canonicalOut != destDir.canonicalPath) {
            throw SecurityException("Blocked unsafe archive path traversal: $entryName")
        }
        return out
    }

    private fun collectFilesForProgress(roots: List<File>): List<File> {
        val all = mutableListOf<File>()
        fun walk(f: File) {
            all.add(f)
            if (f.isDirectory) f.listFiles()?.forEach { walk(it) }
        }
        roots.forEach { walk(it) }
        return all
    }

    private fun folderSize(dir: File): Long {
        if (dir.isFile) return dir.length()
        return dir.listFiles()?.sumOf { folderSize(it) } ?: 0L
    }

    private fun waitIfPaused(pauseFlag: AtomicBoolean, cancelFlag: AtomicBoolean) {
        while (pauseFlag.get() && !cancelFlag.get()) {
            Thread.sleep(150)
        }
    }

    private fun checkCancelled(cancelFlag: AtomicBoolean) {
        if (cancelFlag.get()) throw InterruptedException("Archive operation cancelled by user")
    }

    private fun buildProgress(processed: Long, total: Long, current: String, startTimeMs: Long): ArchiveProgress {
        val elapsedSec = ((System.currentTimeMillis() - startTimeMs) / 1000.0).coerceAtLeast(0.2)
        val speed = (processed / elapsedSec).toLong()
        val remaining = (total - processed).coerceAtLeast(0L)
        val eta = if (speed > 0) remaining / speed else -1L
        return ArchiveProgress(
            processedBytes = processed,
            totalBytes = total,
            currentFile = current,
            speedBytesPerSec = speed,
            etaSeconds = eta,
        )
    }
}
