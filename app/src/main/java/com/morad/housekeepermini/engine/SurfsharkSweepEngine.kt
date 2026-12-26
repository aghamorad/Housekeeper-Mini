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
import java.util.concurrent.ExecutorCompletionService
import java.util.concurrent.TimeUnit
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import com.google.gson.JsonElement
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

    private const val CATALOG_LIMIT = 4 * 1024 * 1024
    private val clusterHost = Regex("(?:[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?\\.)+prod\\.surfshark\\.com")
    // Vendor AP includes Oceania and EA includes Africa. The label promises Asia, not these buckets.
    private val asianCountries = "AF AM AZ BH BD BT BN KH CN CY GE HK IN ID IR IQ IL JP JO KZ KW KG LA LB MO MY MV MN MM NP KP KR OM PK PS PH QA SA SG LK SY TW TJ TH TL TR TM AE UZ VN YE".split(' ').toSet()

    fun loadClusters(context: Context): List<SurfsharkCluster> {
        val cached = File(context.filesDir, CACHE_FILE)
        if (cached.isFile && cached.length() in 1..CATALOG_LIMIT.toLong()) {
            val parsed = parseClustersJson(runCatching { cached.readText() }.getOrDefault(""))
            if (parsed.isNotEmpty()) return parsed
        }
        val bundled = runCatching { context.assets.open(ASSET_FILE).bufferedReader().use { it.readText() } }.getOrDefault("")
        return parseClustersJson(bundled)
    }

    fun refreshClusters(context: Context): Result<Int> = runCatching {
        // No off-origin catalog redirects, unbounded payload, or half-written cache.
        val body = ReleaseUpdates.Http.text(CLUSTERS_API, CATALOG_LIMIT) { it.toString() == CLUSTERS_API }
        saveCatalog(File(context.filesDir, CACHE_FILE), body)
    }

    internal fun saveCatalog(file: File, body: String): Int {
        val parsed = parseClustersJson(body)
        check(parsed.isNotEmpty()) { "Unrecognized server catalog; keeping the previous list." }
        val stage = File.createTempFile(".clusters-", ".tmp", file.parentFile)
        try {
            stage.writeText(body)
            Files.move(stage.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } finally { stage.delete() }
        return parsed.size
    }

    internal fun parseClustersJson(raw: String): List<SurfsharkCluster> {
        if (raw.isBlank() || raw.length > CATALOG_LIMIT) return emptyList()
        return runCatching {
            val rows = ReleaseUpdates.json.fromJson(raw, JsonElement::class.java).asJsonArray
            require(rows.size() in 1..4096)
            val clusters = linkedMapOf<String, SurfsharkCluster>()
            for (row in rows) {
                val o = row.asJsonObject
                fun string(key: String) = o.get(key)?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isString }?.asString?.trim().orEmpty()
                val host = string("host").ifEmpty { string("connectionName") }.lowercase()
                require(host.length <= 253 && clusterHost.matches(host))
                val code = string("countryCode").uppercase()
                require(code.matches(Regex("[A-Z]{2}")))
                val location = string("location")
                val item = SurfsharkCluster(host, string("country").ifEmpty { code }, code,
                    location, string("regionCode").uppercase(),
                    o.get("load")?.takeIf { it.isJsonPrimitive }?.asString?.toIntOrNull()?.coerceIn(0,100) ?: 0,
                    string("type").lowercase().ifEmpty { "generic" })
                val existing = clusters[host]
                if (existing == null) clusters[host] = item
                else require(existing.countryCode == item.countryCode && existing.location == item.location)
            }
            clusters.values.sortedWith(compareBy({ it.country }, { it.location }, { it.host }))
        }.getOrDefault(emptyList())
    }

    fun filterClusters(
        clusters: List<SurfsharkCluster>, region: SurfsharkRegion, includeStatic: Boolean = false
    ): List<SurfsharkCluster> {
        val base = if (includeStatic) clusters else clusters.filterNot { it.type.equals("static", true) }
        return when (region) {
            SurfsharkRegion.NEARBY -> base.filter { it.countryCode in nearbyCountryCodes }
            SurfsharkRegion.EUROPE -> base.filter { it.regionCode == "EU" }
            SurfsharkRegion.ASIA -> base.filter { it.countryCode in asianCountries }
            SurfsharkRegion.ALL -> base
        }
    }

    fun sweepClusters(
        clusters: List<SurfsharkCluster>, portMode: SurfsharkPortMode, samples: Int = 3,
        timeoutMs: Int = 1800, concurrency: Int = 8, cancelled: AtomicBoolean = AtomicBoolean(false),
        onProgress: (done: Int, total: Int, latest: List<SurfsharkSweepResult>) -> Unit = { _, _, _ -> }
    ) = collectSweep(clusters, concurrency, cancelled, onProgress) { c ->
        probeCluster(c, portMode, samples.coerceIn(1,10), timeoutMs.coerceIn(1,10000), cancelled)
    }

    internal fun collectSweep(
        clusters: List<SurfsharkCluster>, concurrency: Int, cancelled: AtomicBoolean,
        onProgress: (Int, Int, List<SurfsharkSweepResult>) -> Unit,
        probe: (SurfsharkCluster) -> SurfsharkSweepResult
    ): List<SurfsharkSweepResult> {
        if (clusters.isEmpty() || cancelled.get()) return emptyList()
        val pool = Executors.newFixedThreadPool(concurrency.coerceIn(1, 12))
        val queue = ExecutorCompletionService<SurfsharkSweepResult?>(pool)
        val futures = mutableListOf<Future<SurfsharkSweepResult?>>()
        val collected = mutableListOf<SurfsharkSweepResult>()
        try {
            for (c in clusters) {
                if (cancelled.get()) break
                futures.add(queue.submit(java.util.concurrent.Callable { if (cancelled.get()) null else probe(c) }))
            }
            var completed = 0
            while (completed < futures.size && !cancelled.get()) {
                val next = queue.poll(50, TimeUnit.MILLISECONDS) ?: continue
                val result = next.get() // Never convert a worker failure into a successful partial scan.
                completed++
                if (result != null && !cancelled.get()) {
                    collected.add(result)
                    // Publish in one thread, in order, and with an immutable matching snapshot.
                    onProgress(collected.size, clusters.size, rankResults(collected))
                }
            }
        } finally {
            futures.forEach { if (!it.isDone) it.cancel(true) }
            pool.shutdownNow()
        }
        return rankResults(collected)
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
        val sampleCount = samples.coerceIn(1, 10)
        val rtts = ArrayList<Long>(sampleCount)
        var attempts = 0

        for (port in ports) {
            if (cancelled.get() || Thread.currentThread().isInterrupted) break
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
        for (i in 1 until sampleCount) {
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
                sock.connect(InetSocketAddress(host, port), timeoutMs.coerceIn(1, 10000))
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
