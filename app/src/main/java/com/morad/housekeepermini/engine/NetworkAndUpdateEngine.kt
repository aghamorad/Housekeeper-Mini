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
import java.net.URI
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URL
import kotlin.math.abs

data class NetworkSummary(
    val connected: Boolean,
    val transportLabel: String,
    val localIp: String,
    val dnsServers: String
)

object NetworkAndUpdateEngine {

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

    fun checkForUpdate(): UpdateState = try {
        selfState(ReleaseUpdates.latest(BUILT_IN_REPO, Build.SUPPORTED_ABIS.toList(), BuildConfig.VERSION_NAME), BuildConfig.VERSION_NAME)
    } catch (e: Exception) {
        UpdateState.Error(e.localizedMessage ?: "Unable to verify the latest release.")
    }

    internal fun selfState(release: ReleaseUpdates.Release, installed: String): UpdateState {
        val tag = ReleaseUpdates.version(release.tag) ?: return UpdateState.Error("Unsupported release version.")
        val order = ReleaseUpdates.compare(tag, installed) ?: return UpdateState.Error("Version could not be compared.")
        if (order <= 0) return UpdateState.UpToDate(installed)
        if (ReleaseUpdates.reviewed(BUILT_IN_REPO, tag, release.apk, release.sums) == null || !ReleaseUpdates.validPin(release.pin))
            return UpdateState.Error("Version $tag is newer, but no matching APK and checksum could be verified.")
        return UpdateState.Available(tag, release.notes.ifBlank { "New update available on GitHub." }, release.apk, release.sums, release.pin)
    }

    internal fun isAllowedUpdateUrl(rawUrl: String) =
        runCatching { ReleaseUpdates.githubAssetOrigin(URI(rawUrl)) }.getOrDefault(false)

    internal fun parseExpectedSha256(sumsText: String, assetName: String): String? =
        ReleaseUpdates.checksum(sumsText, assetName)

    fun downloadAndInstallApk(
        context: Context, apkUrl: String, checksumsUrl: String, expectedRepo: String = "",
        expectedVersion: String = "", expectedPackage: String = "", expectedSha256: String = "", onProgress: (Int) -> Unit
    ): String? {
        val reviewed = ReleaseUpdates.reviewed(expectedRepo, expectedVersion, apkUrl, checksumsUrl)
            ?: return "The selected APK and checksum do not match the reviewed GitHub repository and release."
        if (!ReleaseUpdates.validPin(expectedSha256)) return "No reviewed file checksum. Check for updates again."
        if (expectedPackage.isBlank()) return "Specify the Android package name before installing this app."
        // Prompt first, not after staging an APK which cannot yet be opened.
        if (!context.packageManager.canRequestPackageInstalls()) {
            try {
                context.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${context.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (_: ActivityNotFoundException) { /* Quest may not provide this shortcut. */ }
            return "Allow 'Install unknown apps' for Housekeeper Mini, then tap Install again."
        }
        var pending: File? = null
        return try {
            val sums = ReleaseUpdates.Http.text(checksumsUrl, ReleaseUpdates.SUMS_LIMIT) {
                ReleaseUpdates.assetHop(it, checksumsUrl)
            }
            val hash = ReleaseUpdates.confirmPin(sums, reviewed.name, expectedSha256)
            val dir = File(context.cacheDir, "updates")
            // Expire only files created by this updater; do not overwrite a previous installer URI.
            val expiry = System.currentTimeMillis() - 7L * 24L * 3600000L
            dir.listFiles()?.filter { it.isFile && it.lastModified() < expiry &&
                (it.name.startsWith("verified-") && it.name.endsWith(".apk") ||
                 it.name.startsWith(".receiving-") && it.name.endsWith(".part")) }?.forEach { it.delete() }
            val apk = ReleaseUpdates.Http.read(apkUrl, ReleaseUpdates.APK_LIMIT, { ReleaseUpdates.assetHop(it, apkUrl) }) { input, len ->
                ReleaseUpdates.verifiedApk(dir, hash, input, len, onProgress = onProgress)
            }
            pending = apk
            @Suppress("DEPRECATION")
            val archive = context.packageManager.getPackageArchiveInfo(apk.absolutePath, 0)
            check(ReleaseUpdates.packageMatches(archive?.packageName, archive?.versionName, expectedPackage, expectedVersion)) {
                "Downloaded package name or version did not match your selection; nothing installed."
            }
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apk)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            onProgress(100)
            context.startActivity(intent) // Android independently verifies signatures and asks the user.
            pending = null // The Android installer can read this unique, immutable file asynchronously.
            null
        } catch (_: ActivityNotFoundException) {
            "No Android package installer found."
        } catch (e: Exception) {
            e.localizedMessage ?: "Could not verify or open the update."
        } finally {
            pending?.delete()
        }
    }

    private const val PREFS_NAME = "housekeeper_mini_updater"
    private const val KEY_TRACKED_APPS = "tracked_apps_json"
    private const val BUILT_IN_REPO = "aghamorad/Housekeeper-Mini"

    fun parseGitHubRepo(input: String): String? = ReleaseUpdates.parseRepo(input)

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
            trackedState(app, installed, ReleaseUpdates.latest(app.repo, Build.SUPPORTED_ABIS.toList(), installed))
        } catch (e: Exception) {
            unavailable(app, installed, e.localizedMessage ?: "Unable to verify the latest release.")
        }
    }

    internal fun unavailable(app: TrackedRepoApp, installed: String, message: String) = app.copy(
        installedVersion = installed, latestVersion = "", apkUrl = "", checksumsUrl = "", expectedSha256 = "", hasUpdate = false,
        statusText = message
    )

    internal fun trackedState(app: TrackedRepoApp, installed: String, release: ReleaseUpdates.Release): TrackedRepoApp {
        val tag = ReleaseUpdates.version(release.tag)
            ?: return unavailable(app, installed, "Cannot verify the latest version.")
        val order = if (installed.isEmpty()) 1 else ReleaseUpdates.compare(tag, installed)
            ?: return unavailable(app, installed, "Cannot compare the installed and published versions.")
        if (order <= 0) return unavailable(app, installed, "Installed v$installed; no newer release.").copy(latestVersion = tag)
        if (ReleaseUpdates.reviewed(app.repo, tag, release.apk, release.sums) == null || !ReleaseUpdates.validPin(release.pin))
            return unavailable(app, installed, "Latest v$tag: no unambiguous compatible APK and checksum.")
        if (app.packageName.isBlank())
            return unavailable(app, installed, "Found v$tag. Specify its Android package name to install.").copy(latestVersion = tag)
        return app.copy(installedVersion = installed, latestVersion = tag, apkUrl = release.apk, checksumsUrl = release.sums, expectedSha256 = release.pin,
            hasUpdate = true, statusText = if (installed.isEmpty()) "Ready to install v$tag" else "Update available: v$installed → v$tag")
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

    internal fun isNewerVersion(remote: String, local: String) = (ReleaseUpdates.compare(remote, local) ?: 0) > 0
}
