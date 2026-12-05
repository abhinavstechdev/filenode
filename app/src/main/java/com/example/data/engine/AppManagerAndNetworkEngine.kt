package com.example.data.engine

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import com.example.data.model.FileCategory
import com.example.data.model.FileNodeItem
import com.example.data.model.InstalledAppInfo
import com.example.util.FormatUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStreamWriter
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

data class NetworkShareStatus(
    val isRunning: Boolean = false,
    val url: String = "",
    val sharedDirectory: String = "",
    val servedFilesCount: Int = 0,
    val transferLogs: List<String> = emptyList(),
)

class AppManagerAndNetworkEngine(
    private val context: Context,
    private val fileEngine: StorageAndFileEngine,
) {
    private var serverSocket: ServerSocket? = null
    private val executor = Executors.newCachedThreadPool()

    private val _shareStatus = MutableStateFlow(NetworkShareStatus())
    val shareStatus: StateFlow<NetworkShareStatus> = _shareStatus.asStateFlow()

    suspend fun getInstalledLauncherApps(): List<InstalledAppInfo> = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val resolveList = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_ALL.toLong()))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(intent, 0)
        }

        val seenPkgs = HashSet<String>()
        val results = mutableListOf<InstalledAppInfo>()

        for (ri in resolveList) {
            val pkgName = ri.activityInfo?.packageName ?: continue
            if (!seenPkgs.add(pkgName)) continue
            runCatching {
                val pkgInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.getPackageInfo(pkgName, PackageManager.PackageInfoFlags.of(PackageManager.GET_PERMISSIONS.toLong()))
                } else {
                    @Suppress("DEPRECATION")
                    pm.getPackageInfo(pkgName, PackageManager.GET_PERMISSIONS)
                }
                val appInfo = pkgInfo.applicationInfo ?: return@runCatching
                val apkFile = File(appInfo.sourceDir)
                results.add(
                    InstalledAppInfo(
                        packageName = pkgName,
                        appName = pm.getApplicationLabel(appInfo).toString(),
                        versionName = pkgInfo.versionName ?: "1.0",
                        apkPath = appInfo.sourceDir,
                        apkSizeBytes = if (apkFile.exists()) apkFile.length() else 0L,
                        installedAt = pkgInfo.firstInstallTime,
                        updatedAt = pkgInfo.lastUpdateTime,
                        permissions = pkgInfo.requestedPermissions?.toList() ?: emptyList(),
                        icon = pm.getApplicationIcon(appInfo),
                        isSystemApp = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0,
                    )
                )
            }
        }
        results.sortedBy { it.appName.lowercase() }
    }

    suspend fun scanDownloadedApks(roots: List<String>): List<FileNodeItem> = withContext(Dispatchers.IO) {
        val apks = mutableListOf<FileNodeItem>()
        fun walk(dir: File, depth: Int) {
            if (depth > 5 || !dir.exists() || !dir.canRead()) return
            dir.listFiles()?.forEach { f ->
                if (f.isDirectory) {
                    if (!f.absolutePath.contains("/Android/data/")) walk(f, depth + 1)
                } else if (f.extension.equals("apk", ignoreCase = true)) {
                    with(fileEngine) { apks.add(f.toFileNodeItem()) }
                }
            }
        }
        roots.forEach { walk(File(it), 0) }
        apks.sortedByDescending { it.lastModified }
    }

    suspend fun exportApk(app: InstalledAppInfo, destinationDir: File): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val src = File(app.apkPath)
            require(src.exists() && src.canRead()) { "APK source cannot be read on this device." }
            destinationDir.mkdirs()
            val cleanName = app.appName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
            val dst = File(destinationDir, "${cleanName}_v${app.versionName}.apk")
            FileInputStream(src).use { input ->
                FileOutputStream(dst).use { output ->
                    input.copyTo(output)
                }
            }
            dst
        }
    }

    fun openAppSystemSettings(packageName: String) {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    fun requestUninstallApp(packageName: String) {
        val intent = Intent(Intent.ACTION_DELETE).apply {
            data = Uri.parse("package:$packageName")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    fun getLocalIpAddress(): String {
        return runCatching {
            NetworkInterface.getNetworkInterfaces().toList()
                .flatMap { it.inetAddresses.toList() }
                .firstOrNull { !it.isLoopbackAddress && it is Inet4Address }
                ?.hostAddress ?: "127.0.0.1"
        }.getOrDefault("127.0.0.1")
    }

    fun startLocalHttpShare(directoryPath: String, port: Int = 8088): Result<String> {
        return runCatching {
            stopLocalHttpShare()
            val dir = File(directoryPath)
            require(dir.exists() && dir.isDirectory && dir.canRead()) {
                "Selected folder is not readable for sharing"
            }
            val socket = ServerSocket(port)
            serverSocket = socket
            val ip = getLocalIpAddress()
            val url = "http://$ip:$port"
            val displayRootName = friendlyDirName(dir)
            _shareStatus.value = NetworkShareStatus(
                isRunning = true,
                url = url,
                sharedDirectory = directoryPath,
                servedFilesCount = 0,
                transferLogs = listOf("Server listening at $url sharing $displayRootName"),
            )

            executor.execute {
                while (!socket.isClosed) {
                    runCatching {
                        val client = socket.accept()
                        executor.execute { handleHttpClient(client, dir) }
                    }
                }
            }
            url
        }
    }

    fun stopLocalHttpShare() {
        runCatching { serverSocket?.close() }
        serverSocket = null
        _shareStatus.value = _shareStatus.value.copy(
            isRunning = false,
            transferLogs = (_shareStatus.value.transferLogs + "Server stopped").takeLast(30),
        )
    }

    private fun friendlyDirName(dir: File): String {
        val primary = Environment.getExternalStorageDirectory()?.absolutePath
        return when {
            primary != null && dir.absolutePath == primary -> "Internal Storage"
            dir.absolutePath == fileEngine.getAppWorkspaceDir().absolutePath -> "App Workspace"
            else -> dir.name.ifEmpty { dir.absolutePath }
        }
    }

    private fun handleHttpClient(client: Socket, rootDir: File) {
        client.use { s ->
            val input = s.getInputStream()
            val headerBytes = readHttpHeaders(input) ?: return
            val headerText = headerBytes.toString(Charsets.ISO_8859_1)
            val lines = headerText.split("\r\n")
            val requestLine = lines.firstOrNull() ?: return
            val parts = requestLine.split(" ")
            if (parts.size < 2) return
            val method = parts[0].uppercase(Locale.US)
            val fullTarget = parts[1]

            val headersMap = HashMap<String, String>()
            lines.drop(1).forEach { line ->
                val colon = line.indexOf(':')
                if (colon > 0) {
                    headersMap[line.substring(0, colon).trim().lowercase(Locale.US)] =
                        line.substring(colon + 1).trim()
                }
            }

            val qIdx = fullTarget.indexOf('?')
            val rawRoute = URLDecoder.decode(if (qIdx >= 0) fullTarget.substring(0, qIdx) else fullTarget, "UTF-8")
            val queryParams = if (qIdx >= 0) parseQuery(fullTarget.substring(qIdx + 1)) else emptyMap()

            if (method == "POST" && rawRoute == "/upload") {
                handleFileUpload(s, input, headersMap, queryParams, rootDir)
                return
            }

            when {
                rawRoute == "/" || rawRoute.isEmpty() -> {
                    val relPath = queryParams["p"].orEmpty().trim('/')
                    val currentDir = resolveSafeChild(rootDir, relPath)
                    if (currentDir == null || !currentDir.exists() || !currentDir.isDirectory || !currentDir.canRead()) {
                        sendTextResponse(s, 403, "Directory is restricted or does not exist.")
                        return
                    }
                    val html = renderFileNodeWebUi(rootDir, currentDir, relPath)
                    val bytes = html.toByteArray(Charsets.UTF_8)
                    val out = s.getOutputStream()
                    val header = "HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: ${bytes.size}\r\nCache-Control: no-store\r\n\r\n"
                    out.write(header.toByteArray())
                    out.write(bytes)
                    out.flush()
                }
                rawRoute == "/view" || rawRoute == "/download" -> {
                    val relPath = queryParams["p"].orEmpty().trim('/')
                    val target = resolveSafeChild(rootDir, relPath)
                    if (target != null && target.exists() && target.isFile && target.canRead()) {
                        serveFile(s, target, inline = rawRoute == "/view")
                    } else {
                        sendTextResponse(s, 404, "File not found or restricted")
                    }
                }
                else -> {
                    val relPath = rawRoute.removePrefix("/")
                    val target = resolveSafeChild(rootDir, relPath)
                    if (target != null && target.exists() && target.isFile && target.canRead()) {
                        serveFile(s, target, inline = false)
                    } else if (target != null && target.exists() && target.isDirectory && target.canRead()) {
                        val html = renderFileNodeWebUi(rootDir, target, relPath)
                        val bytes = html.toByteArray(Charsets.UTF_8)
                        val out = s.getOutputStream()
                        val header = "HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: ${bytes.size}\r\n\r\n"
                        out.write(header.toByteArray())
                        out.write(bytes)
                        out.flush()
                    } else {
                        sendTextResponse(s, 404, "Not Found")
                    }
                }
            }
        }
    }

    private fun handleFileUpload(
        socket: Socket,
        input: InputStream,
        headers: Map<String, String>,
        queryParams: Map<String, String>,
        rootDir: File,
    ) {
        val relDir = queryParams["p"].orEmpty().trim('/')
        val rawFileName = queryParams["name"].orEmpty().ifBlank { "uploaded_${System.currentTimeMillis()}" }
        val safeName = File(rawFileName).name.replace(Regex("[/\\\\]"), "_")
        val destDir = resolveSafeChild(rootDir, relDir)
        val contentLength = headers["content-length"]?.toLongOrNull() ?: 0L

        if (destDir == null || !destDir.exists() || !destDir.isDirectory || !destDir.canWrite() || contentLength <= 0L) {
            sendTextResponse(socket, 400, "Cannot write to target folder or empty upload.")
            return
        }

        val outFile = File(destDir, safeName)
        var remaining = contentLength
        val buf = ByteArray(32 * 1024)
        FileOutputStream(outFile).use { fos ->
            while (remaining > 0) {
                val toRead = minOf(buf.size.toLong(), remaining).toInt()
                val read = input.read(buf, 0, toRead)
                if (read == -1) break
                fos.write(buf, 0, read)
                remaining -= read
            }
        }

        _shareStatus.value = _shareStatus.value.copy(
            transferLogs = (_shareStatus.value.transferLogs + "Received ${outFile.name} from ${socket.inetAddress.hostAddress}").takeLast(30),
        )
        sendTextResponse(socket, 200, "Uploaded ${outFile.name}")
    }

    private fun serveFile(socket: Socket, target: File, inline: Boolean) {
        val out = socket.getOutputStream()
        val mime = StorageAndFileEngine.guessMimeType(target.name, target.extension)
        val disp = if (inline) "inline" else "attachment"
        val safeAsciiName = target.name.replace("\"", "_")
        val encodedName = URLEncoder.encode(target.name, "UTF-8").replace("+", "%20")
        val header = "HTTP/1.1 200 OK\r\nContent-Type: $mime\r\nContent-Disposition: $disp; filename=\"$safeAsciiName\"; filename*=UTF-8''$encodedName\r\nContent-Length: ${target.length()}\r\n\r\n"
        out.write(header.toByteArray())
        BufferedInputStream(FileInputStream(target)).use { fis ->
            val buf = ByteArray(32 * 1024)
            var read: Int
            while (fis.read(buf).also { read = it } != -1) {
                out.write(buf, 0, read)
            }
        }
        out.flush()
        _shareStatus.value = _shareStatus.value.copy(
            servedFilesCount = _shareStatus.value.servedFilesCount + 1,
            transferLogs = (_shareStatus.value.transferLogs + "${if (inline) "Previewed" else "Sent"} ${target.name} to ${socket.inetAddress.hostAddress}").takeLast(30),
        )
    }

    private fun sendTextResponse(socket: Socket, code: Int, body: String) {
        val statusText = when (code) {
            200 -> "OK"
            400 -> "Bad Request"
            403 -> "Forbidden"
            else -> "Not Found"
        }
        val bytes = body.toByteArray(Charsets.UTF_8)
        val writer = OutputStreamWriter(socket.getOutputStream())
        writer.write("HTTP/1.1 $code $statusText\r\nContent-Type: text/plain; charset=utf-8\r\nContent-Length: ${bytes.size}\r\n\r\n$body")
        writer.flush()
    }

    private fun readHttpHeaders(input: InputStream): ByteArray? {
        val baos = ByteArrayOutputStream()
        var state = 0
        while (baos.size() < 65536) {
            val b = input.read()
            if (b == -1) return if (baos.size() > 0) baos.toByteArray() else null
            baos.write(b)
            state = when {
                state == 0 && b == '\r'.code -> 1
                state == 1 && b == '\n'.code -> 2
                state == 2 && b == '\r'.code -> 3
                state == 3 && b == '\n'.code -> return baos.toByteArray()
                b == '\r'.code -> 1
                else -> 0
            }
        }
        return baos.toByteArray()
    }

    private fun parseQuery(query: String): Map<String, String> {
        if (query.isBlank()) return emptyMap()
        val map = HashMap<String, String>()
        query.split('&').forEach { pair ->
            val eq = pair.indexOf('=')
            if (eq > 0) {
                val k = URLDecoder.decode(pair.substring(0, eq), "UTF-8")
                val v = URLDecoder.decode(pair.substring(eq + 1), "UTF-8")
                map[k] = v
            }
        }
        return map
    }

    private fun resolveSafeChild(rootDir: File, relPath: String): File? {
        val target = if (relPath.isBlank()) rootDir else File(rootDir, relPath)
        val rootCanon = rootDir.canonicalPath
        val targetCanon = target.canonicalPath
        return if (targetCanon == rootCanon || targetCanon.startsWith(rootCanon + File.separator)) target else null
    }

    private fun renderFileNodeWebUi(rootDir: File, currentDir: File, relPath: String): String {
        val rootLabel = friendlyDirName(rootDir)
        val (totalBytes, freeBytes) = fileEngine.readStatFs(currentDir.absolutePath)
        val usedBytes = (totalBytes - freeBytes).coerceAtLeast(0L)
        val usedPct = if (totalBytes > 0) ((usedBytes.toDouble() / totalBytes) * 100.0).toInt().coerceIn(0, 100) else 0

        val children = currentDir.listFiles()
            ?.filter { !it.name.startsWith(".") }
            ?.sortedWith(compareBy<File>({ !it.isDirectory }, { it.name.lowercase(Locale.getDefault()) }))
            ?: emptyList()

        val folderCount = children.count { it.isDirectory }
        val fileCount = children.count { it.isFile }
        val visibleFilesBytes = children.filter { it.isFile }.sumOf { it.length() }

        // Dotted storage ring SVG matching the app's Home Storage Card
        val ringSvg = buildString {
            append("<svg viewBox='0 0 110 110' width='98' height='98' aria-label='Storage usage'>")
            val outerCount = 28
            val innerCount = 24
            val usedOuter = (outerCount * (usedPct / 100f)).roundToInt()
            val usedInner = (innerCount * (usedPct / 100f)).roundToInt()
            for (i in 0 until outerCount) {
                val a = (-PI / 2.0) + (2.0 * PI * i / outerCount)
                val x = 55.0 + 46.0 * cos(a)
                val y = 55.0 + 46.0 * sin(a)
                val fill = if (i < usedOuter) "#FF292F" else "#4A4A4A"
                append("<circle cx='${"%.1f".format(Locale.US, x)}' cy='${"%.1f".format(Locale.US, y)}' r='3.6' fill='$fill'/>")
            }
            for (i in 0 until innerCount) {
                val a = (-PI / 2.0) + (2.0 * PI * i / innerCount)
                val x = 55.0 + 34.0 * cos(a)
                val y = 55.0 + 34.0 * sin(a)
                val fill = if (i < usedInner) "#FF292F" else "#383838"
                append("<circle cx='${"%.1f".format(Locale.US, x)}' cy='${"%.1f".format(Locale.US, y)}' r='3.1' fill='$fill'/>")
            }
            append("<rect x='46' y='47' width='18' height='16' rx='3' fill='none' stroke='#FFFFFF' stroke-width='1.8'/>")
            append("<line x1='49' y1='57' x2='61' y2='57' stroke='#FFFFFF' stroke-width='1.8'/>")
            append("</svg>")
        }

        // Breadcrumbs HTML
        val crumbsHtml = buildString {
            append("<a class='crumb' href='/?p='>${escapeHtml(rootLabel)}</a>")
            if (relPath.isNotBlank()) {
                val segs = relPath.split('/').filter { it.isNotEmpty() }
                val acc = StringBuilder()
                segs.forEachIndexed { idx, seg ->
                    if (idx > 0) acc.append('/')
                    acc.append(seg)
                    val enc = URLEncoder.encode(acc.toString(), "UTF-8")
                    append("<span class='crumb-sep'>&rsaquo;</span>")
                    append("<a class='crumb ${if (idx == segs.lastIndex) "active" else ""}' href='/?p=$enc'>${escapeHtml(seg)}</a>")
                }
            }
        }

        // Quick folders on root
        val quickFolderNames = listOf("Download", "Documents", "Pictures", "Movies", "Music", "DCIM")
        val quickFoldersHtml = buildString {
            quickFolderNames.forEach { name ->
                val sub = File(rootDir, name)
                if (sub.exists() && sub.isDirectory && sub.canRead()) {
                    val enc = URLEncoder.encode(name, "UTF-8")
                    append("<a class='quick-pill' href='/?p=$enc'>${escapeHtml(name)}</a>")
                }
            }
        }

        val rowsHtml = buildString {
            if (relPath.isNotBlank()) {
                val parentRel = relPath.substringBeforeLast('/', "")
                val encParent = URLEncoder.encode(parentRel, "UTF-8")
                append(
                    """
                    <a class='file-row folder-row' href='/?p=$encParent' data-name='..' data-cat='folders'>
                      <div class='row-icon'>
                        <svg viewBox='0 0 24 24' width='22' height='22' fill='none' stroke='currentColor' stroke-width='1.8'><path d='M15 18l-6-6 6-6'/></svg>
                      </div>
                      <div class='row-meta'>
                        <div class='row-title'>.. (Parent Folder)</div>
                        <div class='row-sub'>Return to parent directory</div>
                      </div>
                    </a>
                    """.trimIndent()
                )
            }
            if (children.isEmpty()) {
                append("<div class='empty-box'>This folder has no visible items.</div>")
            } else {
                children.forEach { item ->
                    val itemRel = if (relPath.isBlank()) item.name else "$relPath/${item.name}"
                    val encRel = URLEncoder.encode(itemRel, "UTF-8")
                    if (item.isDirectory) {
                        val subCount = if (item.canRead()) (item.list()?.count { !it.startsWith(".") } ?: 0) else 0
                        val dateStr = FormatUtils.formatShortDate(item.lastModified())
                        val restrictedTag = if (!item.canRead()) " · Restricted" else ""
                        append(
                            """
                            <a class='file-row folder-row' href='/?p=$encRel' data-name='${escapeAttr(item.name.lowercase())}' data-cat='folders'>
                              <div class='row-icon'>
                                <svg viewBox='0 0 24 24' width='22' height='22' fill='none' stroke='currentColor' stroke-width='1.8' stroke-linecap='round' stroke-linejoin='round'><path d='M3 7a2 2 0 0 1 2-2h4l2 2h8a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z'/></svg>
                              </div>
                              <div class='row-meta'>
                                <div class='row-title'>${escapeHtml(item.name)}</div>
                                <div class='row-sub'>$subCount items &middot; $dateStr$restrictedTag</div>
                              </div>
                              <div class='row-actions'>
                                <span class='arrow-icon'>&rsaquo;</span>
                              </div>
                            </a>
                            """.trimIndent()
                        )
                    } else {
                        val cat = StorageAndFileEngine.categorizeExtension(item.extension, false)
                        val catSlug = when (cat) {
                            FileCategory.IMAGES -> "images"
                            FileCategory.VIDEOS -> "videos"
                            FileCategory.AUDIO -> "audio"
                            FileCategory.DOCUMENTS -> "docs"
                            FileCategory.ARCHIVES -> "archives"
                            FileCategory.APK -> "apk"
                            else -> "other"
                        }
                        val sizeStr = FormatUtils.formatBytes(item.length())
                        val dateStr = FormatUtils.formatShortDate(item.lastModified())
                        val iconSvg = svgForCategory(catSlug)
                        val extLower = item.extension.lowercase(Locale.US)
                        val textExts = setOf("txt", "md", "csv", "json", "xml", "kt", "java", "py", "js", "ts", "html", "htm", "css", "c", "cpp", "h", "log", "yml", "yaml", "ini", "conf", "php", "sql", "sh")
                        val previewable = catSlug in setOf("images", "videos", "audio") || extLower == "pdf" || extLower in textExts
                        val jsUrl = escapeAttr("'/view?p=$encRel'")
                        val jsName = escapeAttr("'${escapeJs(item.name)}'")
                        val jsCat = escapeAttr("'$catSlug'")
                        val jsExt = escapeAttr("'${escapeJs(extLower)}'")
                        append(
                            """
                            <div class='file-row' data-name='${escapeAttr(item.name.lowercase())}' data-cat='$catSlug'>
                              <div class='row-icon'>$iconSvg</div>
                              <div class='row-meta'>
                                <div class='row-title'>${escapeHtml(item.name)}</div>
                                <div class='row-sub'>$sizeStr &middot; $dateStr</div>
                              </div>
                              <div class='row-actions'>
                                ${if (previewable) "<button class=\"act-btn\" onclick=\"openPreview($jsUrl,$jsName,$jsCat,$jsExt)\">Preview</button>" else ""}
                                <a class='act-btn primary' href='/download?p=$encRel'>Download</a>
                              </div>
                            </div>
                            """.trimIndent()
                        )
                    }
                }
            }
        }

        val uploadPathAttr = escapeAttr(URLEncoder.encode(relPath, "UTF-8"))
        val currentFolderTitle = if (relPath.isBlank()) rootLabel else currentDir.name

        return """
        <!DOCTYPE html>
        <html lang="en">
        <head>
          <meta charset="utf-8" />
          <meta name="viewport" content="width=device-width, initial-scale=1" />
          <title>FileNode · ${escapeHtml(currentFolderTitle)}</title>
          <style>
            :root {
              --bg: #F5F5F3;
              --sec: #ECECEA;
              --card: #E8E8E6;
              --dark: #151515;
              --on-dark: #FFFFFF;
              --on-dark-sub: #B3B3B0;
              --text: #111111;
              --sub: #666666;
              --div: #D8D8D6;
              --red: #FF292F;
            }
            [data-theme="dark"] {
              --bg: #101010;
              --sec: #181818;
              --card: #222222;
              --dark: #1A1A1A;
              --on-dark: #F5F5F5;
              --on-dark-sub: #A0A0A0;
              --text: #F5F5F5;
              --sub: #A0A0A0;
              --div: #303030;
              --red: #FF292F;
            }
            * { box-sizing: border-box; }
            body {
              margin: 0;
              background: var(--bg);
              color: var(--text);
              font-family: -apple-system, BlinkMacSystemFont, "Inter", "Segoe UI", Roboto, sans-serif;
              -webkit-font-smoothing: antialiased;
            }
            .shell {
              max-width: 980px;
              margin: 0 auto;
              padding: 20px 20px 48px;
            }
            .header {
              display: flex;
              align-items: center;
              justify-content: space-between;
              gap: 16px;
              margin-bottom: 18px;
            }
            .brand {
              display: flex;
              align-items: center;
              gap: 12px;
            }
            .brand-title {
              font-size: 20px;
              font-weight: 700;
              letter-spacing: -0.3px;
            }
            .brand-sub {
              font-size: 12px;
              color: var(--sub);
            }
            .header-actions {
              display: flex;
              align-items: center;
              gap: 8px;
            }
            .pill-btn {
              background: var(--card);
              color: var(--text);
              border: 1px solid var(--div);
              border-radius: 999px;
              padding: 8px 14px;
              font-size: 13px;
              font-weight: 600;
              cursor: pointer;
              display: inline-flex;
              align-items: center;
              gap: 6px;
            }
            .pill-btn.red {
              background: var(--red);
              color: #FFFFFF;
              border-color: var(--red);
            }
            .bento-top {
              display: grid;
              grid-template-columns: 1.25fr 1fr;
              gap: 14px;
              margin-bottom: 16px;
            }
            @media (max-width: 720px) {
              .bento-top { grid-template-columns: 1fr; }
            }
            .storage-card {
              background: var(--dark);
              color: var(--on-dark);
              border-radius: 24px;
              padding: 20px 22px;
              display: flex;
              align-items: center;
              justify-content: space-between;
              gap: 16px;
            }
            .storage-label { font-size: 14px; color: var(--on-dark-sub); }
            .storage-pct {
              font-family: "JetBrains Mono", ui-monospace, monospace;
              font-size: 38px;
              font-weight: 700;
              letter-spacing: 1px;
              margin: 4px 0;
            }
            .storage-sub { font-size: 12px; color: var(--on-dark-sub); }
            .info-card {
              background: var(--card);
              border-radius: 24px;
              padding: 18px 20px;
              display: flex;
              flex-direction: column;
              justify-content: space-between;
              gap: 10px;
            }
            .info-grid {
              display: grid;
              grid-template-columns: repeat(3, 1fr);
              gap: 8px;
            }
            .stat-box {
              background: var(--bg);
              border-radius: 14px;
              padding: 10px 12px;
            }
            .stat-val {
              font-weight: 700;
              font-size: 16px;
              font-family: "JetBrains Mono", ui-monospace, monospace;
            }
            .stat-lbl { font-size: 11px; color: var(--sub); text-transform: uppercase; letter-spacing: 0.8px; }
            .quick-row { display: flex; flex-wrap: wrap; gap: 6px; }
            .quick-pill {
              text-decoration: none;
              background: var(--bg);
              color: var(--text);
              padding: 5px 11px;
              border-radius: 999px;
              font-size: 12px;
              font-weight: 500;
            }
            .quick-pill:hover { background: var(--dark); color: var(--on-dark); }
            .toolbar {
              display: flex;
              flex-wrap: wrap;
              align-items: center;
              justify-content: space-between;
              gap: 12px;
              margin-bottom: 10px;
            }
            .crumbs {
              display: flex;
              flex-wrap: wrap;
              align-items: center;
              gap: 4px;
              font-size: 13px;
            }
            .crumb {
              color: var(--sub);
              text-decoration: none;
              padding: 4px 6px;
              border-radius: 8px;
            }
            .crumb.active { color: var(--text); font-weight: 700; }
            .crumb-sep { color: var(--sub); }
            .search-box {
              background: var(--sec);
              border: 1px solid var(--div);
              border-radius: 999px;
              padding: 8px 14px;
              color: var(--text);
              font-size: 13px;
              min-width: 220px;
              outline: none;
            }
            .chips {
              display: flex;
              flex-wrap: wrap;
              gap: 8px;
              margin-bottom: 14px;
            }
            .chip {
              border: none;
              background: var(--card);
              color: var(--text);
              padding: 7px 14px;
              border-radius: 999px;
              font-size: 12px;
              font-weight: 600;
              cursor: pointer;
            }
            .chip.active {
              background: var(--dark);
              color: var(--on-dark);
            }
            .list-surface {
              background: var(--bg);
              border-top: 1px solid var(--div);
            }
            .file-row {
              display: flex;
              align-items: center;
              gap: 14px;
              padding: 13px 6px;
              border-bottom: 1px solid var(--div);
              text-decoration: none;
              color: inherit;
              transition: background 0.12s ease;
            }
            .file-row:hover { background: var(--sec); }
            .row-icon {
              width: 28px;
              display: flex;
              align-items: center;
              justify-content: center;
              color: var(--text);
              flex-shrink: 0;
            }
            .row-meta { flex: 1; min-width: 0; }
            .row-title {
              font-size: 15px;
              font-weight: 600;
              white-space: nowrap;
              overflow: hidden;
              text-overflow: ellipsis;
            }
            .row-sub {
              font-size: 12px;
              color: var(--sub);
              margin-top: 2px;
            }
            .row-actions {
              display: flex;
              align-items: center;
              gap: 6px;
              flex-shrink: 0;
            }
            .act-btn {
              text-decoration: none;
              background: var(--card);
              color: var(--text);
              border: 1px solid var(--div);
              border-radius: 999px;
              padding: 6px 12px;
              font-size: 12px;
              font-weight: 600;
              cursor: pointer;
            }
            .act-btn.primary {
              background: var(--dark);
              color: var(--on-dark);
              border-color: var(--dark);
            }
            .arrow-icon { font-size: 20px; color: var(--sub); padding: 0 8px; }
            .empty-box { padding: 36px; text-align: center; color: var(--sub); font-size: 14px; }
            .modal {
              position: fixed;
              inset: 0;
              background: rgba(0,0,0,0.68);
              display: none;
              align-items: center;
              justify-content: center;
              padding: 20px;
              z-index: 50;
            }
            .modal.open { display: flex; }
            .modal-card {
              background: var(--bg);
              color: var(--text);
              border-radius: 22px;
              width: 100%;
              max-width: 820px;
              max-height: 88vh;
              display: flex;
              flex-direction: column;
              overflow: hidden;
            }
            .modal-head {
              padding: 14px 18px;
              border-bottom: 1px solid var(--div);
              display: flex;
              align-items: center;
              justify-content: space-between;
              font-weight: 700;
            }
            .modal-body {
              padding: 16px;
              overflow: auto;
              text-align: center;
            }
            .modal-body img { max-width: 100%; max-height: 70vh; border-radius: 12px; }
            .modal-body pre {
              text-align: left;
              font-family: "JetBrains Mono", ui-monospace, monospace;
              font-size: 12px;
              white-space: pre-wrap;
              word-break: break-word;
            }
          </style>
        </head>
        <body>
          <div class="shell">
            <div class="header">
              <div class="brand">
                <svg viewBox="0 0 24 24" width="26" height="26" aria-hidden="true">
                  <circle cx="4" cy="4" r="2.2" fill="currentColor"/>
                  <circle cx="12" cy="4" r="2.2" fill="currentColor"/>
                  <circle cx="20" cy="4" r="1.6" fill="#FF292F"/>
                  <circle cx="4" cy="12" r="2.2" fill="currentColor"/>
                  <circle cx="12" cy="12" r="2.6" fill="currentColor"/>
                  <circle cx="20" cy="12" r="2.2" fill="currentColor"/>
                  <circle cx="4" cy="20" r="2.2" fill="currentColor"/>
                  <circle cx="12" cy="20" r="2.2" fill="currentColor"/>
                  <circle cx="20" cy="20" r="2.2" fill="currentColor"/>
                </svg>
                <div>
                  <div class="brand-title">FileNode</div>
                  <div class="brand-sub">Wireless LAN Share &middot; ${escapeHtml(currentFolderTitle)}</div>
                </div>
              </div>
              <div class="header-actions">
                <input type="file" id="uploadInput" style="display:none" multiple onchange="uploadSelectedFiles(this.files)" />
                <button class="pill-btn red" onclick="document.getElementById('uploadInput').click()">+ Upload</button>
                <button class="pill-btn" onclick="toggleTheme()" id="themeBtn">Dark</button>
              </div>
            </div>

            <div class="bento-top">
              <div class="storage-card">
                <div>
                  <div class="storage-label">${escapeHtml(rootLabel)}</div>
                  <div class="storage-pct">$usedPct%</div>
                  <div class="storage-sub">${FormatUtils.formatBytes(usedBytes)} / ${FormatUtils.formatBytes(totalBytes)}</div>
                </div>
                $ringSvg
              </div>
              <div class="info-card">
                <div class="info-grid">
                  <div class="stat-box"><div class="stat-val">$folderCount</div><div class="stat-lbl">Folders</div></div>
                  <div class="stat-box"><div class="stat-val">$fileCount</div><div class="stat-lbl">Files</div></div>
                  <div class="stat-box"><div class="stat-val">${FormatUtils.formatBytes(visibleFilesBytes)}</div><div class="stat-lbl">Folder</div></div>
                </div>
                <div class="quick-row">$quickFoldersHtml</div>
              </div>
            </div>

            <div class="toolbar">
              <div class="crumbs">$crumbsHtml</div>
              <input class="search-box" id="searchBox" placeholder="Search current folder..." oninput="applyFilters()" />
            </div>

            <div class="chips">
              <button class="chip active" onclick="setCat('all', this)">All</button>
              <button class="chip" onclick="setCat('folders', this)">Folders</button>
              <button class="chip" onclick="setCat('images', this)">Images</button>
              <button class="chip" onclick="setCat('videos', this)">Videos</button>
              <button class="chip" onclick="setCat('audio', this)">Audio</button>
              <button class="chip" onclick="setCat('docs', this)">Docs</button>
              <button class="chip" onclick="setCat('archives', this)">Archives</button>
              <button class="chip" onclick="setCat('apk', this)">APK</button>
            </div>

            <div class="list-surface" id="fileList">
              $rowsHtml
            </div>
          </div>

          <div class="modal" id="previewModal" onclick="if(event.target===this) closePreview()">
            <div class="modal-card">
              <div class="modal-head">
                <span id="previewTitle">Preview</span>
                <button class="pill-btn" onclick="closePreview()">Close</button>
              </div>
              <div class="modal-body" id="previewBody"></div>
            </div>
          </div>

          <script>
            let activeCat = 'all';
            function applyTheme(t) {
              document.documentElement.setAttribute('data-theme', t);
              document.getElementById('themeBtn').textContent = t === 'dark' ? 'Light' : 'Dark';
              localStorage.setItem('fn_theme', t);
            }
            function toggleTheme() {
              const cur = document.documentElement.getAttribute('data-theme') || 'light';
              applyTheme(cur === 'dark' ? 'light' : 'dark');
            }
            applyTheme(localStorage.getItem('fn_theme') || 'light');

            function setCat(cat, btn) {
              activeCat = cat;
              document.querySelectorAll('.chip').forEach(c => c.classList.remove('active'));
              btn.classList.add('active');
              applyFilters();
            }

            function applyFilters() {
              const q = (document.getElementById('searchBox').value || '').toLowerCase();
              document.querySelectorAll('#fileList .file-row').forEach(row => {
                const name = row.getAttribute('data-name') || '';
                const cat = row.getAttribute('data-cat') || 'other';
                const matchName = !q || name.includes(q);
                const matchCat = activeCat === 'all' || cat === activeCat;
                row.style.display = (matchName && matchCat) ? 'flex' : 'none';
              });
            }

            async function openPreview(url, name, cat, ext) {
              const modal = document.getElementById('previewModal');
              const body = document.getElementById('previewBody');
              document.getElementById('previewTitle').textContent = name;
              body.innerHTML = 'Loading...';
              modal.classList.add('open');
              if (cat === 'images') {
                body.innerHTML = '';
                const img = document.createElement('img');
                img.src = url;
                img.alt = name;
                body.appendChild(img);
              } else if (cat === 'videos') {
                body.innerHTML = '';
                const v = document.createElement('video');
                v.controls = true;
                v.autoplay = true;
                v.style.maxWidth = '100%';
                v.style.maxHeight = '70vh';
                v.src = url;
                body.appendChild(v);
              } else if (cat === 'audio') {
                body.innerHTML = '';
                const a = document.createElement('audio');
                a.controls = true;
                a.autoplay = true;
                a.style.width = '100%';
                a.src = url;
                body.appendChild(a);
              } else if (ext === 'pdf') {
                body.innerHTML = '';
                const f = document.createElement('iframe');
                f.src = url;
                f.style.width = '100%';
                f.style.height = '70vh';
                f.style.border = 'none';
                body.appendChild(f);
              } else {
                const resp = await fetch(url);
                const txt = await resp.text();
                const pre = document.createElement('pre');
                pre.textContent = txt.slice(0, 60000);
                body.innerHTML = '';
                body.appendChild(pre);
              }
            }

            function closePreview() {
              document.getElementById('previewModal').classList.remove('open');
              document.getElementById('previewBody').innerHTML = '';
            }

            async function uploadSelectedFiles(files) {
              if (!files || !files.length) return;
              for (const f of files) {
                const url = '/upload?p=$uploadPathAttr&name=' + encodeURIComponent(f.name);
                await fetch(url, { method: 'POST', body: f });
              }
              location.reload();
            }
          </script>
        </body>
        </html>
        """.trimIndent()
    }

    private fun svgForCategory(catSlug: String): String = when (catSlug) {
        "images" -> "<svg viewBox='0 0 24 24' width='22' height='22' fill='none' stroke='currentColor' stroke-width='1.8'><rect x='3' y='3' width='18' height='18' rx='3'/><circle cx='8.5' cy='8.5' r='1.5'/><path d='m21 15-5-5L5 21'/></svg>"
        "videos" -> "<svg viewBox='0 0 24 24' width='22' height='22' fill='none' stroke='currentColor' stroke-width='1.8'><rect x='2' y='5' width='15' height='14' rx='2'/><path d='m17 10 5-3v10l-5-3z'/></svg>"
        "audio" -> "<svg viewBox='0 0 24 24' width='22' height='22' fill='none' stroke='currentColor' stroke-width='1.8'><path d='M9 18V5l12-2v13'/><circle cx='6' cy='18' r='3'/><circle cx='18' cy='16' r='3'/></svg>"
        "archives" -> "<svg viewBox='0 0 24 24' width='22' height='22' fill='none' stroke='currentColor' stroke-width='1.8'><rect x='4' y='3' width='16' height='18' rx='2'/><path d='M12 3v18M10 7h4M10 11h4'/></svg>"
        "docs" -> "<svg viewBox='0 0 24 24' width='22' height='22' fill='none' stroke='currentColor' stroke-width='1.8'><path d='M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8z'/><path d='M14 2v6h6M8 13h8M8 17h6'/></svg>"
        else -> "<svg viewBox='0 0 24 24' width='22' height='22' fill='none' stroke='currentColor' stroke-width='1.8'><path d='M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8z'/><path d='M14 2v6h6'/></svg>"
    }

    private fun escapeHtml(text: String): String = text
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&#39;")

    private fun escapeAttr(text: String): String = escapeHtml(text)

    private fun escapeJs(text: String): String = text
        .replace("\\", "\\\\")
        .replace("'", "\\'")
        .replace("\"", "\\\"")
}
