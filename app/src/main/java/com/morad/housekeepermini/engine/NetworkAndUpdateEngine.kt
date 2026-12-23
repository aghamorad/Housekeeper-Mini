package com.morad.housekeepermini.engine

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.morad.housekeepermini.BuildConfig
import com.morad.housekeepermini.model.DetectedVpnClient
import com.morad.housekeepermini.model.RouteProbeResult
import com.morad.housekeepermini.model.SpeedTestResult
import com.morad.housekeepermini.model.TrackedRepoApp
import com.morad.housekeepermini.model.UpdateState
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URL
import java.security.MessageDigest
import kotlin.math.abs

data class NetworkSummary(
    val connected: Boolean,
    val transportLabel: String,
    val localIp: String,
    val dnsServers: String
)

object NetworkAndUpdateEngine {

    private const val LATEST_RELEASE_API =
        "https://api.github.com/repos/aghamorad/Housekeeper-Mini/releases/latest"

    fun readNetworkSummary(context: Context): NetworkSummary {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val active = cm.activeNetwork
        val caps = active?.let { cm.getNetworkCapabilities(it) }
        val links = active?.let { cm.getLinkProperties(it) }

        val transport = when {
            caps == null -> "Offline"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Mobile Data"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> "VPN"
            else -> "Connected"
        }

        val ip = links?.linkAddresses
            ?.map { it.address }
            ?.firstOrNull { it is Inet4Address && !it.isLoopbackAddress }
            ?.hostAddress ?: "Unavailable"

        val dns = links?.dnsServers
            ?.mapNotNull { it.hostAddress }
            ?.take(2)
            ?.joinToString(", ")
            ?.ifEmpty { "Auto" } ?: "Auto"

        return NetworkSummary(
            connected = caps != null,
            transportLabel = transport,
            localIp = ip,
            dnsServers = dns
        )
    }

    fun detectInstalledVpnClients(context: Context): List<DetectedVpnClient> {
        val pm = context.packageManager
        val known = listOf(
            "Surfshark" to "com.surfshark.vpnclient.android",
            "Windscribe" to "com.windscribe.vpn",
            "ExpressVPN" to "com.expressvpn.vpn",
            "AmneziaVPN" to "org.amnezia.vpn"
        )
        return known.map { (name, pkg) ->
            val version = try {
                pm.getPackageInfo(pkg, 0).versionName ?: ""
            } catch (_: Exception) {
                null
            }
            DetectedVpnClient(
                displayName = name,
                packageName = pkg,
                installed = version != null,
                versionName = version ?: ""
            )
        }
    }

    fun runRouteSweep(customLanHost: String): List<RouteProbeResult> {
        val targets = mutableListOf(
            "Cloudflare DNS" to "https://1.1.1.1/cdn-cgi/trace",
            "Google" to "https://www.google.com/generate_204",
            "GitHub API" to "https://api.github.com"
        )

        val results = mutableListOf<RouteProbeResult>()
        for ((name, url) in targets) {
            results.add(probeHttp(name, url))
        }

        // Direct non-destructive Surfshark cluster probes (TCP 1443/443 with hard 2.2s timeout,
        // leaving any active VPN completely untouched).
        val surfsharkNodes = listOf(
            "Surfshark · Turkey (Istanbul)" to "tr-ist.prod.surfshark.com",
            "Surfshark · UAE (Dubai)" to "ae-dub.prod.surfshark.com",
            "Surfshark · Germany (Frankfurt)" to "de-fra.prod.surfshark.com",
            "Surfshark · Netherlands (Amsterdam)" to "nl-ams.prod.surfshark.com"
        )
        for ((label, host) in surfsharkNodes) {
            results.add(probeTcpPorts(label, host, listOf(443, 1443), timeoutMs = 2200))
        }

        val trimmed = customLanHost.trim()
        if (trimmed.isNotEmpty()) {
            results.add(probeLanEndpoint("Custom LAN Host", trimmed))
        }

        return results
    }

    internal fun probeTcpPorts(
        name: String,
        host: String,
        ports: List<Int>,
        timeoutMs: Int = 2200
    ): RouteProbeResult {
        for (port in ports) {
            val start = System.nanoTime()
            try {
                Socket().use { sock ->
                    sock.connect(InetSocketAddress(host, port), timeoutMs)
                }
                val ms = (System.nanoTime() - start) / 1_000_000L
                return RouteProbeResult(
                    name = name,
                    target = "$host:$port",
                    reachable = true,
                    latencyMs = ms,
                    detail = "Reachable TCP:$port • ${ms} ms"
                )
            } catch (_: Exception) {
                // Try next fallback port
            }
        }
        return RouteProbeResult(
            name = name,
            target = host,
            reachable = false,
            latencyMs = -1,
            detail = "Timed out or filtered"
        )
    }

    fun runSpeedTest(
        onProgress: (phase: String, dlMbps: Double?, ulMbps: Double?, pingMs: Double?, jitterMs: Double?) -> Unit
    ): SpeedTestResult {
        var finalPing = 0.0
        var finalJitter = 0.0
        var finalDownload = 0.0
        var finalUpload = 0.0
        return try {
            // 1. Ping & jitter (5 lightweight requests)
            onProgress("Measuring ping and jitter…", null, null, null, null)
            val rtts = mutableListOf<Double>()
            for (i in 0 until 5) {
                val t0 = System.nanoTime()
                val conn = (URL("https://speed.cloudflare.com/__down?bytes=0").openConnection() as HttpURLConnection).apply {
                    connectTimeout = 5000
                    readTimeout = 5000
                    useCaches = false
                    requestMethod = "GET"
                }
                val code = conn.responseCode
                conn.inputStream.use { it.readBytes() }
                conn.disconnect()
                val ms = (System.nanoTime() - t0) / 1_000_000.0
                if (code in 200..399) {
                    rtts.add(ms)
                    finalPing = median(rtts)
                    finalJitter = jitter(rtts)
                    onProgress("Measuring ping and jitter…", null, null, finalPing, finalJitter)
                }
            }
            if (rtts.isEmpty()) {
                return SpeedTestResult(0.0, 0.0, 0.0, 0.0, error = "Could not reach speed test server. Check your internet or VPN.")
            }

            // 2. Streaming download (15 MB cap or 8 seconds max)
            onProgress("Testing download speed…", 0.0, null, finalPing, finalJitter)
            val downConn = (URL("https://speed.cloudflare.com/__down?bytes=15728640").openConnection() as HttpURLConnection).apply {
                connectTimeout = 8000
                readTimeout = 10000
                useCaches = false
            }
            val downStart = System.nanoTime()
            var lastUiNs = downStart
            var totalDownBytes = 0L
            downConn.inputStream.use { input ->
                val buf = ByteArray(16 * 1024)
                var read = input.read(buf)
                while (read != -1) {
                    totalDownBytes += read
                    val now = System.nanoTime()
                    val elapsedSec = (now - downStart) / 1_000_000_000.0
                    if ((now - lastUiNs) >= 180_000_000L && elapsedSec > 0.05) {
                        lastUiNs = now
                        finalDownload = (totalDownBytes * 8.0) / (elapsedSec * 1_000_000.0)
                        onProgress("Testing download speed…", finalDownload, null, finalPing, finalJitter)
                    }
                    if (elapsedSec >= 8.0) break
                    read = input.read(buf)
                }
            }
            downConn.disconnect()
            val downElapsed = ((System.nanoTime() - downStart) / 1_000_000_000.0).coerceAtLeast(0.05)
            finalDownload = (totalDownBytes * 8.0) / (downElapsed * 1_000_000.0)
            onProgress("Testing upload speed…", finalDownload, 0.0, finalPing, finalJitter)

            // 3. Timed upload (3 MB payload)
            val uploadBytes = 3 * 1024 * 1024
            val upConn = (URL("https://speed.cloudflare.com/__up").openConnection() as HttpURLConnection).apply {
                connectTimeout = 8000
                readTimeout = 12000
                doOutput = true
                requestMethod = "POST"
                setFixedLengthStreamingMode(uploadBytes)
                setRequestProperty("Content-Type", "application/octet-stream")
            }
            val upStart = System.nanoTime()
            var lastUpUiNs = upStart
            upConn.outputStream.use { out ->
                val chunk = ByteArray(32 * 1024) { 0x5A }
                var sent = 0
                while (sent < uploadBytes) {
                    val toWrite = minOf(chunk.size, uploadBytes - sent)
                    out.write(chunk, 0, toWrite)
                    sent += toWrite
                    val now = System.nanoTime()
                    val elapsedSec = (now - upStart) / 1_000_000_000.0
                    if ((now - lastUpUiNs) >= 180_000_000L && elapsedSec > 0.05) {
                        lastUpUiNs = now
                        finalUpload = (sent * 8.0) / (elapsedSec * 1_000_000.0)
                        onProgress("Testing upload speed…", finalDownload, finalUpload, finalPing, finalJitter)
                    }
                }
                out.flush()
            }
            val upCode = upConn.responseCode
            upConn.disconnect()
            val upElapsed = ((System.nanoTime() - upStart) / 1_000_000_000.0).coerceAtLeast(0.05)
            if (upCode in 200..399) {
                finalUpload = (uploadBytes * 8.0) / (upElapsed * 1_000_000.0)
            }

            SpeedTestResult(
                downloadMbps = finalDownload,
                uploadMbps = finalUpload,
                pingMs = finalPing,
                jitterMs = finalJitter
            )
        } catch (e: Exception) {
            SpeedTestResult(
                downloadMbps = finalDownload,
                uploadMbps = finalUpload,
                pingMs = finalPing,
                jitterMs = finalJitter,
                error = e.localizedMessage ?: "Speed test timed out or connection dropped."
            )
        }
    }

    internal fun median(values: List<Double>): Double {
        if (values.isEmpty()) return 0.0
        val sorted = values.sorted()
        val mid = sorted.size / 2
        return if (sorted.size % 2 == 0) (sorted[mid - 1] + sorted[mid]) / 2.0 else sorted[mid]
    }

    internal fun jitter(values: List<Double>): Double {
        if (values.size < 2) return 0.0
        var sum = 0.0
        for (i in 1 until values.size) {
            sum += abs(values[i] - values[i - 1])
        }
        return sum / (values.size - 1)
    }

    private fun probeHttp(name: String, targetUrl: String): RouteProbeResult {
        val start = System.nanoTime()
        return try {
            val conn = (URL(targetUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 4000
                readTimeout = 4000
                requestMethod = "HEAD"
            }
            val code = conn.responseCode
            val ms = (System.nanoTime() - start) / 1_000_000L
            conn.disconnect()
            RouteProbeResult(
                name = name,
                target = targetUrl,
                reachable = code in 200..399,
                latencyMs = ms,
                detail = "HTTP $code • ${ms} ms"
            )
        } catch (e: Exception) {
            RouteProbeResult(
                name = name,
                target = targetUrl,
                reachable = false,
                latencyMs = -1,
                detail = e.javaClass.simpleName
            )
        }
    }

    private fun probeLanEndpoint(name: String, hostPort: String): RouteProbeResult {
        val parts = hostPort.removePrefix("http://").removePrefix("https://").split(":")
        val host = parts.firstOrNull()?.trim().orEmpty()
        val port = parts.getOrNull(1)?.toIntOrNull() ?: 80
        if (host.isEmpty()) {
            return RouteProbeResult(name, hostPort, false, -1, "Invalid host")
        }
        val start = System.nanoTime()
        return try {
            Socket().use { sock ->
                sock.connect(InetSocketAddress(host, port), 2500)
            }
            val ms = (System.nanoTime() - start) / 1_000_000L
            RouteProbeResult(name, "$host:$port", true, ms, "Open • ${ms} ms")
        } catch (e: Exception) {
            RouteProbeResult(name, "$host:$port", false, -1, "Unreachable")
        }
    }

    fun checkForUpdate(): UpdateState {
        return try {
            val conn = (URL(LATEST_RELEASE_API).openConnection() as HttpURLConnection).apply {
                connectTimeout = 6000
                readTimeout = 6000
                setRequestProperty("Accept", "application/vnd.github+json")
            }
            val code = conn.responseCode
            if (code == 404) {
                conn.disconnect()
                return UpdateState.UpToDate(BuildConfig.VERSION_NAME)
            }
            if (code !in 200..299) {
                conn.disconnect()
                return checkSelfUpdateViaRedirect() ?: UpdateState.Error("GitHub returned HTTP $code")
            }
            val body = conn.inputStream.bufferedReader().readText()
            conn.disconnect()

            val json = JSONObject(body)
            val tag = json.optString("tag_name").removePrefix("v").trim()
            val notes = json.optString("body").ifBlank { "New update available on GitHub." }
            val assets = json.optJSONArray("assets")
            var apkUrl = ""
            var checksumsUrl = ""
            if (assets != null) {
                for (i in 0 until assets.length()) {
                    val asset = assets.getJSONObject(i)
                    val name = asset.optString("name")
                    val url = asset.optString("browser_download_url")
                    if (name.equals("SHA256SUMS.txt", ignoreCase = true) ||
                        name.equals("CHECKSUMS.txt", ignoreCase = true)
                    ) {
                        checksumsUrl = url
                    } else if (url.endsWith(".apk", ignoreCase = true)) {
                        apkUrl = url
                    }
                }
            }

            if (tag.isNotEmpty() && isNewerVersion(tag, BuildConfig.VERSION_NAME) && apkUrl.isNotEmpty()) {
                UpdateState.Available(version = tag, notes = notes, apkUrl = apkUrl, checksumsUrl = checksumsUrl)
            } else {
                UpdateState.UpToDate(BuildConfig.VERSION_NAME)
            }
        } catch (e: Exception) {
            checkSelfUpdateViaRedirect() ?: UpdateState.Error(e.localizedMessage ?: "Could not check GitHub")
        }
    }

    private fun checkSelfUpdateViaRedirect(): UpdateState? {
        val dummy = TrackedRepoApp(
            repo = "aghamorad/Housekeeper-Mini",
            displayName = "Housekeeper Mini",
            packageName = "",
            isBuiltIn = true
        )
        val res = checkTrackedAppViaRedirect(dummy, BuildConfig.VERSION_NAME) ?: return null
        return if (res.hasUpdate && res.apkUrl.isNotEmpty()) {
            UpdateState.Available(
                version = res.latestVersion,
                notes = "New update available on GitHub.",
                apkUrl = res.apkUrl,
                checksumsUrl = res.checksumsUrl
            )
        } else {
            UpdateState.UpToDate(BuildConfig.VERSION_NAME)
        }
    }

    internal fun isAllowedUpdateUrl(rawUrl: String): Boolean {
        return try {
            val u = URL(rawUrl)
            val host = u.host.lowercase()
            u.protocol.equals("https", ignoreCase = true) && (
                host == "github.com" ||
                    host == "objects.githubusercontent.com" ||
                    host == "release-assets.githubusercontent.com"
                )
        } catch (_: Exception) {
            false
        }
    }

    internal fun parseExpectedSha256(sumsText: String, assetName: String): String? {
        val target = assetName.trim()
        for (raw in sumsText.replace("\r\n", "\n").split('\n')) {
            val parts = raw.trim().split(Regex("\\s+"))
            if (parts.size < 2) continue
            val hash = parts[0].lowercase()
            val file = parts[1].trimStart('*').substringAfterLast('/')
            if (hash.length == 64 && hash.all { it in '0'..'9' || it in 'a'..'f' } &&
                file.equals(target, ignoreCase = true)
            ) {
                return hash
            }
        }
        return null
    }

    fun downloadAndInstallApk(
        context: Context,
        apkUrl: String,
        checksumsUrl: String = "",
        onProgress: (Int) -> Unit
    ): String? {
        if (!isAllowedUpdateUrl(apkUrl)) {
            return "Update link is not from an official GitHub HTTPS host; update aborted safely."
        }
        if (checksumsUrl.isBlank() || !isAllowedUpdateUrl(checksumsUrl)) {
            return "This release is missing SHA256SUMS.txt; refusing to install an unverified update."
        }
        return try {
            val assetName = URL(apkUrl).path.substringAfterLast('/')
            val sumConn = (URL(checksumsUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 8000
                readTimeout = 8000
                instanceFollowRedirects = true
            }
            val sumCode = sumConn.responseCode
            if (sumCode !in 200..299) {
                sumConn.disconnect()
                return "Could not download SHA256SUMS.txt (HTTP $sumCode); update aborted safely."
            }
            val sumsText = sumConn.inputStream.bufferedReader().readText()
            sumConn.disconnect()
            val expectedHash = parseExpectedSha256(sumsText, assetName)
                ?: return "SHA256SUMS.txt does not list $assetName; update aborted safely."

            val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
            val apkFile = File(updatesDir, "HousekeeperMini-update.apk")

            val conn = (URL(apkUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 10000
                readTimeout = 20000
                instanceFollowRedirects = true
            }
            val total = conn.contentLengthLong
            val digest = MessageDigest.getInstance("SHA-256")
            conn.inputStream.use { input ->
                FileOutputStream(apkFile).use { output ->
                    val buf = ByteArray(16 * 1024)
                    var downloaded = 0L
                    var read = input.read(buf)
                    while (read != -1) {
                        digest.update(buf, 0, read)
                        output.write(buf, 0, read)
                        downloaded += read
                        if (total > 0) {
                            onProgress(((downloaded * 100) / total).toInt().coerceIn(0, 100))
                        }
                        read = input.read(buf)
                    }
                }
            }
            conn.disconnect()

            val actualHash = digest.digest().joinToString("") { "%02x".format(it) }
            if (!actualHash.equals(expectedHash, ignoreCase = true)) {
                apkFile.delete()
                return "Downloaded APK failed SHA-256 verification and was discarded."
            }

            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile
            )

            if (!context.packageManager.canRequestPackageInstalls()) {
                val permIntent = Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${context.packageName}")
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                try {
                    context.startActivity(permIntent)
                } catch (_: ActivityNotFoundException) {
                    // Fallback on Quest / stripped Android
                }
                return "Allow 'Install unknown apps' for Housekeeper Mini, then tap Install again."
            }

            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            try {
                context.startActivity(installIntent)
                null
            } catch (_: ActivityNotFoundException) {
                "No package installer found on this device."
            }
        } catch (e: Exception) {
            e.localizedMessage ?: "Download failed"
        }
    }

    private const val PREFS_NAME = "housekeeper_mini_updater"
    private const val KEY_TRACKED_APPS = "tracked_apps_json"
    private const val BUILT_IN_REPO = "aghamorad/Housekeeper-Mini"

    fun parseGitHubRepo(input: String): String? {
        val cleaned = input.trim()
            .removePrefix("https://github.com/")
            .removePrefix("http://github.com/")
            .removePrefix("github.com/")
            .trim('/')
        val parts = cleaned.split("/")
        if (parts.size < 2) return null
        val owner = parts[0].trim()
        val repo = parts[1].trim()
        if (owner.isEmpty() || repo.isEmpty()) return null
        return "$owner/$repo"
    }

    fun loadTrackedApps(context: Context): List<TrackedRepoApp> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_TRACKED_APPS, null)
        val list = mutableListOf<TrackedRepoApp>()
        if (!raw.isNullOrBlank()) {
            try {
                val arr = JSONArray(raw)
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val repo = obj.optString("repo")
                    if (repo.isBlank() || repo.equals(BUILT_IN_REPO, ignoreCase = true)) continue
                    val pkg = obj.optString("packageName")
                    list.add(
                        TrackedRepoApp(
                            repo = repo,
                            displayName = obj.optString("displayName").ifBlank { repo.substringAfter("/") },
                            packageName = pkg,
                            installedVersion = readInstalledVersion(context, pkg),
                            isBuiltIn = false
                        )
                    )
                }
            } catch (_: Exception) {
                // Ignore corrupt prefs and start clean
            }
        }
        val self = TrackedRepoApp(
            repo = BUILT_IN_REPO,
            displayName = "Housekeeper Mini",
            packageName = context.packageName,
            installedVersion = BuildConfig.VERSION_NAME,
            isBuiltIn = true,
            statusText = "Installed v${BuildConfig.VERSION_NAME}"
        )
        return listOf(self) + list
    }

    fun saveTrackedApps(context: Context, apps: List<TrackedRepoApp>) {
        val arr = JSONArray()
        for (app in apps) {
            if (app.isBuiltIn) continue
            arr.put(
                JSONObject().apply {
                    put("repo", app.repo)
                    put("displayName", app.displayName)
                    put("packageName", app.packageName)
                }
            )
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_TRACKED_APPS, arr.toString())
            .apply()
    }

    fun checkTrackedApp(context: Context, app: TrackedRepoApp): TrackedRepoApp {
        val installed = if (app.isBuiltIn) {
            BuildConfig.VERSION_NAME
        } else {
            readInstalledVersion(context, app.packageName)
        }
        return try {
            val apiUrl = "https://api.github.com/repos/${app.repo}/releases/latest"
            val conn = (URL(apiUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 6000
                readTimeout = 6000
                setRequestProperty("Accept", "application/vnd.github+json")
            }
            val code = conn.responseCode
            if (code == 404) {
                conn.disconnect()
                return app.copy(
                    installedVersion = installed,
                    hasUpdate = false,
                    statusText = "No GitHub releases published yet"
                )
            }
            if (code !in 200..299) {
                conn.disconnect()
                return checkTrackedAppViaRedirect(app, installed)
                    ?: app.copy(installedVersion = installed, statusText = "GitHub HTTP $code")
            }
            val body = conn.inputStream.bufferedReader().readText()
            conn.disconnect()

            val json = JSONObject(body)
            val tag = json.optString("tag_name").removePrefix("v").trim()
            val assets = json.optJSONArray("assets")
            val apkUrl = pickBestApkAsset(assets)
            val checksumsUrl = pickChecksumAsset(assets)

            if (apkUrl.isEmpty()) {
                return app.copy(
                    installedVersion = installed,
                    latestVersion = tag,
                    hasUpdate = false,
                    statusText = if (tag.isNotEmpty()) "Latest v$tag (no APK asset)" else "No APK asset found"
                )
            }

            val updateAvailable = when {
                installed.isNotEmpty() -> isNewerVersion(tag, installed)
                else -> true
            }
            val status = when {
                installed.isEmpty() -> "Ready to install v$tag"
                updateAvailable -> "Update available: v$installed → v$tag"
                else -> "Up to date (v$installed)"
            }
            app.copy(
                installedVersion = installed,
                latestVersion = tag,
                apkUrl = apkUrl,
                checksumsUrl = checksumsUrl,
                hasUpdate = updateAvailable,
                statusText = status
            )
        } catch (e: Exception) {
            checkTrackedAppViaRedirect(app, installed) ?: app.copy(
                installedVersion = installed,
                statusText = e.localizedMessage ?: "Check failed"
            )
        }
    }

    private fun checkTrackedAppViaRedirect(app: TrackedRepoApp, installed: String): TrackedRepoApp? {
        return try {
            val latestPage = "https://github.com/${app.repo}/releases/latest"
            val conn = (URL(latestPage).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = true
                requestMethod = "HEAD"
                connectTimeout = 6000
                readTimeout = 6000
                setRequestProperty("User-Agent", "Housekeeper-Mini")
            }
            val finalUrl = conn.url.toString()
            conn.disconnect()
            val marker = "/releases/tag/"
            val idx = finalUrl.indexOf(marker)
            if (idx < 0) return null
            val rawTag = finalUrl.substring(idx + marker.length).substringBefore('?').trim('/')
            val tag = rawTag.removePrefix("v").removePrefix("V").trim()
            if (tag.isEmpty()) return null

            val sumsUrl = "https://github.com/${app.repo}/releases/download/$rawTag/SHA256SUMS.txt"
            val sConn = (URL(sumsUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 6000
                readTimeout = 6000
                setRequestProperty("User-Agent", "Housekeeper-Mini")
            }
            if (sConn.responseCode !in 200..299) {
                sConn.disconnect()
                return null
            }
            val sumsText = sConn.inputStream.bufferedReader().readText()
            sConn.disconnect()

            val assets = JSONArray()
            for (raw in sumsText.lines()) {
                val parts = raw.trim().split(Regex("\\s+"))
                if (parts.size < 2) continue
                val name = parts.last().trimStart('*')
                assets.put(JSONObject().apply {
                    put("name", name)
                    put("browser_download_url", "https://github.com/${app.repo}/releases/download/$rawTag/$name")
                })
            }
            val apkUrl = pickBestApkAsset(assets)
            val checksumsUrl = pickChecksumAsset(assets)
            if (apkUrl.isEmpty()) return null
            val updateAvailable = installed.isEmpty() || isNewerVersion(tag, installed)
            val status = when {
                installed.isEmpty() -> "Ready to install v$tag"
                updateAvailable -> "Update available: v$installed → v$tag"
                else -> "Up to date (v$installed)"
            }
            app.copy(
                installedVersion = installed,
                latestVersion = tag,
                apkUrl = apkUrl,
                checksumsUrl = checksumsUrl,
                hasUpdate = updateAvailable,
                statusText = status
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun pickBestApkAsset(assets: JSONArray?): String {
        if (assets == null) return ""
        val urls = mutableListOf<String>()
        for (i in 0 until assets.length()) {
            val url = assets.getJSONObject(i).optString("browser_download_url")
            if (url.endsWith(".apk", ignoreCase = true)) {
                urls.add(url)
            }
        }
        if (urls.isEmpty()) return ""
        val arch = Build.SUPPORTED_ABIS.firstOrNull()?.lowercase().orEmpty()
        return urls.firstOrNull { arch.isNotEmpty() && it.lowercase().contains(arch) }
            ?: urls.firstOrNull { it.lowercase().contains("universal") }
            ?: urls.first()
    }

    private fun pickChecksumAsset(assets: JSONArray?): String {
        if (assets == null) return ""
        for (i in 0 until assets.length()) {
            val asset = assets.getJSONObject(i)
            val name = asset.optString("name")
            if (name.equals("SHA256SUMS.txt", ignoreCase = true) ||
                name.equals("CHECKSUMS.txt", ignoreCase = true)
            ) {
                return asset.optString("browser_download_url")
            }
        }
        return ""
    }

    private fun readInstalledVersion(context: Context, packageName: String): String {
        if (packageName.isBlank()) return ""
        return try {
            @Suppress("DEPRECATION")
            val info = context.packageManager.getPackageInfo(packageName, 0)
            (info.versionName ?: "").removePrefix("v").trim()
        } catch (_: Exception) {
            ""
        }
    }

    internal fun isNewerVersion(remote: String, local: String): Boolean {
        val r = remote.split(".").map { it.toIntOrNull() ?: 0 }
        val l = local.split(".").map { it.toIntOrNull() ?: 0 }
        val max = maxOf(r.size, l.size)
        for (i in 0 until max) {
            val rv = r.getOrElse(i) { 0 }
            val lv = l.getOrElse(i) { 0 }
            if (rv != lv) return rv > lv
        }
        return false
    }
}
