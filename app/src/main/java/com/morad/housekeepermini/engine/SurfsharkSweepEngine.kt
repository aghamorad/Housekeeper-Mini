package com.morad.housekeepermini.engine

import android.content.Context
import com.morad.housekeepermini.model.RouteVerdict
import com.morad.housekeepermini.model.SurfsharkCluster
import com.morad.housekeepermini.model.SurfsharkPortMode
import com.morad.housekeepermini.model.SurfsharkRegion
import com.morad.housekeepermini.model.SurfsharkSweepResult
import java.io.File
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URL
import java.util.concurrent.Executors
import java.util.concurrent.Future
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.abs

object SurfsharkSweepEngine {

    private const val ASSET_FILE = "surfshark_clusters.json"
    private const val CACHE_FILE = "surfshark_clusters_cache.json"
    private const val CLUSTERS_API = "https://api.surfshark.com/v4/server/clusters/all"

    // Nearby low-latency hubs commonly reachable from Iran / Middle East.
    internal val nearbyCountryCodes: Set<String> = setOf(
        "TR", "AE", "DE", "NL", "GB", "FR", "AT", "CH", "IT", "PL",
        "SE", "FI", "RO", "BG", "CY", "GR", "AM", "GE", "AZ"
    )

    fun loadClusters(context: Context): List<SurfsharkCluster> {
        val cached = File(context.filesDir, CACHE_FILE)
        if (cached.isFile) {
            val parsed = parseClustersJson(runCatching { cached.readText() }.getOrDefault(""))
            if (parsed.isNotEmpty()) return parsed
        }
        val bundled = runCatching {
            context.assets.open(ASSET_FILE).bufferedReader().use { it.readText() }
        }.getOrDefault("")
        return parseClustersJson(bundled)
    }

    fun refreshClusters(context: Context): Result<Int> {
        return runCatching {
            val conn = (URL(CLUSTERS_API).openConnection() as HttpURLConnection).apply {
                connectTimeout = 8000
                readTimeout = 10000
                requestMethod = "GET"
                setRequestProperty("User-Agent", "HousekeeperMini/0.5")
            }
            val code = conn.responseCode
            if (code !in 200..299) {
                conn.disconnect()
                error("Surfshark returned HTTP $code")
            }
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            conn.disconnect()
            val parsed = parseClustersJson(body)
            if (parsed.isEmpty()) error("No clusters found in response")
            File(context.filesDir, CACHE_FILE).writeText(body)
            parsed.size
        }
    }

    /**
     * Pure-Kotlin parser supporting both the compact bundled asset (`host`)
     * and the live Surfshark API schema (`connectionName`) without Android `org.json`
     * dependencies so JVM unit tests execute cleanly.
     */
    internal fun parseClustersJson(raw: String): List<SurfsharkCluster> {
        if (raw.isBlank()) return emptyList()
        val objectRegex = Regex("""\{[^{}]*(?:\{[^{}]*\}[^{}]*)*\}""")
        val seen = HashSet<String>()
        val result = ArrayList<SurfsharkCluster>()

        for (match in objectRegex.findAll(raw)) {
            val obj = match.value
            val host = (jsonString(obj, "host") ?: jsonString(obj, "connectionName"))?.trim().orEmpty()
            if (host.isEmpty() || !seen.add(host)) continue
            val country = jsonString(obj, "country")?.trim().orEmpty()
            val countryCode = jsonString(obj, "countryCode")?.trim()?.uppercase().orEmpty()
            val location = jsonString(obj, "location")?.trim().orEmpty()
            val regionCode = jsonString(obj, "regionCode")?.trim()?.uppercase().orEmpty()
            val type = jsonString(obj, "type")?.trim().orEmpty().ifEmpty { "generic" }
            val load = jsonInt(obj, "load") ?: 0
            result.add(
                SurfsharkCluster(
                    host = host,
                    country = country.ifEmpty { host },
                    countryCode = countryCode,
                    location = location,
                    regionCode = regionCode,
                    load = load.coerceIn(0, 100),
                    type = type
                )
            )
        }
        return result.sortedWith(compareBy({ it.country }, { it.location }, { it.host }))
    }

    private fun jsonString(obj: String, key: String): String? {
        val m = Regex(""""${Regex.escape(key)}"\s*:\s*"((?:\\.|[^"\\])*)"""").find(obj) ?: return null
        return m.groupValues[1]
            .replace("\\\"", "\"")
            .replace("\\\\", "\\")
            .replace("\\/", "/")
    }

    private fun jsonInt(obj: String, key: String): Int? {
        val m = Regex(""""${Regex.escape(key)}"\s*:\s*(\d+)""").find(obj) ?: return null
        return m.groupValues[1].toIntOrNull()
    }

    fun filterClusters(
        clusters: List<SurfsharkCluster>,
        region: SurfsharkRegion,
        includeStatic: Boolean = false
    ): List<SurfsharkCluster> {
        val base = if (includeStatic) clusters else clusters.filter { it.type != "static" }.ifEmpty { clusters }
        return when (region) {
            SurfsharkRegion.NEARBY -> {
                val hits = base.filter { it.countryCode in nearbyCountryCodes }
                if (hits.isNotEmpty()) hits else base.take(20)
            }
            SurfsharkRegion.EUROPE -> base.filter { it.regionCode == "EU" }
            SurfsharkRegion.ASIA -> base.filter { it.regionCode == "AP" || it.regionCode == "EA" }
            SurfsharkRegion.ALL -> base
        }
    }

    fun sweepClusters(
        clusters: List<SurfsharkCluster>,
        portMode: SurfsharkPortMode,
        samples: Int = 3,
        timeoutMs: Int = 1800,
        concurrency: Int = 8,
        cancelled: AtomicBoolean = AtomicBoolean(false),
        onProgress: (done: Int, total: Int, latest: List<SurfsharkSweepResult>) -> Unit = { _, _, _ -> }
    ): List<SurfsharkSweepResult> {
        if (clusters.isEmpty()) return emptyList()
        val pool = Executors.newFixedThreadPool(concurrency.coerceIn(1, 12))
        val done = AtomicInteger(0)
        val collected = java.util.concurrent.CopyOnWriteArrayList<SurfsharkSweepResult>()
        val futures = ArrayList<Future<*>>(clusters.size)

        try {
            for (cluster in clusters) {
                futures.add(pool.submit {
                    if (cancelled.get()) return@submit
                    val res = probeCluster(cluster, portMode, samples = samples, timeoutMs = timeoutMs, cancelled = cancelled)
                    if (!cancelled.get()) {
                        collected.add(res)
                        val count = done.incrementAndGet()
                        onProgress(count, clusters.size, rankResults(collected.toList()))
                    }
                })
            }
            for (f in futures) {
                if (cancelled.get()) f.cancel(true)
                else runCatching { f.get() }
            }
        } finally {
            pool.shutdownNow()
        }
        return rankResults(collected.toList())
    }

    fun probeCluster(
        cluster: SurfsharkCluster,
        portMode: SurfsharkPortMode,
        samples: Int = 3,
        timeoutMs: Int = 1800,
        cancelled: AtomicBoolean = AtomicBoolean(false)
    ): SurfsharkSweepResult {
        val ports = when (portMode) {
            SurfsharkPortMode.TLS_443 -> listOf(443)
            SurfsharkPortMode.OPENVPN_1443 -> listOf(1443, 443)
        }

        // First probe chooses the reachable port (primary or fallback).
        var chosenPort: Int? = null
        val rtts = ArrayList<Long>(samples)
        var attempts = 0

        for (port in ports) {
            if (cancelled.get()) break
            val ms = tcpHandshakeMs(cluster.host, port, timeoutMs)
            attempts = 1
            if (ms >= 0L) {
                chosenPort = port
                rtts.add(ms)
                break
            }
        }

        if (chosenPort == null) {
            return SurfsharkSweepResult(
                cluster = cluster,
                portUsed = ports.first(),
                medianMs = -1L,
                jitterMs = 0.0,
                lossPercent = 100,
                verdict = RouteVerdict.FAILED
            )
        }

        var failed = 0
        for (i in 1 until samples.coerceAtLeast(1)) {
            if (cancelled.get()) break
            attempts++
            val ms = tcpHandshakeMs(cluster.host, chosenPort, timeoutMs)
            if (ms >= 0L) rtts.add(ms) else failed++
        }

        val lossPct = if (attempts > 0) (failed * 100) / attempts else 100
        val med = medianLong(rtts)
        val jit = jitterMs(rtts)
        return SurfsharkSweepResult(
            cluster = cluster,
            portUsed = chosenPort,
            medianMs = med,
            jitterMs = jit,
            lossPercent = lossPct,
            verdict = computeVerdict(med, lossPct)
        )
    }

    private fun tcpHandshakeMs(host: String, port: Int, timeoutMs: Int): Long {
        val start = System.nanoTime()
        return try {
            Socket().use { sock ->
                sock.connect(InetSocketAddress(host, port), timeoutMs)
            }
            ((System.nanoTime() - start) / 1_000_000L).coerceAtLeast(1L)
        } catch (_: Exception) {
            -1L
        }
    }

    internal fun medianLong(values: List<Long>): Long {
        if (values.isEmpty()) return -1L
        val s = values.sorted()
        val m = s.size / 2
        return if (s.size % 2 == 0) (s[m - 1] + s[m]) / 2L else s[m]
    }

    internal fun jitterMs(values: List<Long>): Double {
        if (values.size < 2) return 0.0
        var sum = 0.0
        for (i in 1 until values.size) {
            sum += abs(values[i] - values[i - 1]).toDouble()
        }
        return sum / (values.size - 1)
    }

    internal fun computeVerdict(medianMs: Long, lossPercent: Int): RouteVerdict = when {
        medianMs < 0L || lossPercent >= 100 -> RouteVerdict.FAILED
        lossPercent == 0 && medianMs <= 140L -> RouteVerdict.EXCELLENT
        lossPercent <= 34 && medianMs <= 260L -> RouteVerdict.GOOD
        lossPercent <= 34 && medianMs <= 500L -> RouteVerdict.USABLE
        else -> RouteVerdict.POOR
    }

    internal fun rankResults(results: List<SurfsharkSweepResult>): List<SurfsharkSweepResult> =
        results.sortedWith(
            compareBy<SurfsharkSweepResult> { it.verdict.rank }
                .thenBy { it.lossPercent }
                .thenBy { if (it.medianMs >= 0L) it.medianMs else Long.MAX_VALUE }
                .thenBy { it.cluster.displayName }
        )
}
