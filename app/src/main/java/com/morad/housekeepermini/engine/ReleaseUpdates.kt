package com.morad.housekeepermini.engine

import com.google.gson.GsonBuilder
import com.google.gson.JsonElement
import com.google.gson.Strictness
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URI
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.util.UUID

/** An updater may hand the system installer only the exact, reviewed repository/tag/package pair. */
internal object ReleaseUpdates {
    internal const val METADATA_LIMIT = 2 * 1024 * 1024
    internal const val SUMS_LIMIT = 1024 * 1024
    internal const val APK_LIMIT = 512L * 1024 * 1024
    internal val json = GsonBuilder().setStrictness(Strictness.STRICT).create()
    private val repoPart = Regex("[A-Za-z0-9_-][A-Za-z0-9._-]{0,99}")
    private val baseName = Regex("[A-Za-z0-9][A-Za-z0-9 ._+()-]{0,180}")
    private val stable = Regex("[0-9]{1,9}(?:\\.[0-9]{1,9}){0,6}")
    private val sumLine = Regex("^([a-fA-F0-9]{64})[ \\t]+\\*?(.+)$")
    private val cdn = setOf("objects.githubusercontent.com", "release-assets.githubusercontent.com")
    private val redirects = setOf(301, 302, 303, 307, 308)

    fun parseRepo(input: String): String? {
        val raw = input.trim().trimEnd('/')
        val repo = when {
            raw.startsWith("https://github.com/", true) -> {
                val u = runCatching { URI(raw) }.getOrNull() ?: return null
                if (!cleanOrigin(u) || !u.host.equals("github.com", true)) return null
                u.rawPath.trimStart('/').split('/').take(2)
            }
            raw.startsWith("github.com/", true) -> return parseRepo("https://$raw")
            else -> raw.split('/')
        }
        if (repo.size != 2 || !repo.all(repoPart::matches)) return null
        return repo.joinToString("/")
    }
    fun version(s: String): String? = s.trim().removePrefix("v").removePrefix("V").takeIf(stable::matches)
    fun compare(a: String, b: String): Int? {
        val x = version(a)?.split('.')?.map(String::toInt) ?: return null
        val y = version(b)?.split('.')?.map(String::toInt) ?: return null
        for (i in 0 until maxOf(x.size, y.size)) {
            val r = x.getOrElse(i) { 0 }.compareTo(y.getOrElse(i) { 0 })
            if (r != 0) return r
        }
        return 0
    }

    private fun cleanOrigin(u: URI) = u.scheme.equals("https", true) && u.host != null &&
        u.rawUserInfo == null && (u.port == -1 || u.port == 443) && u.rawFragment == null

    fun githubAssetOrigin(u: URI) = cleanOrigin(u) &&
        (u.host.equals("github.com", true) || u.host.lowercase() in cdn)

    data class Ref(val repo: String, val tag: String, val name: String)
    fun ref(url: String): Ref? {
        val u = runCatching { URI(url) }.getOrNull() ?: return null
        if (!cleanOrigin(u) || !u.host.equals("github.com", true) || u.rawQuery != null ||
            u.rawPath.contains(Regex("%(?:2f|5c)", RegexOption.IGNORE_CASE))) return null
        val p = u.path.removePrefix("/").split('/')
        if (p.size != 6 || p[2] != "releases" || p[3] != "download" ||
            p.take(2).any { !repoPart.matches(it) } || version(p[4]) == null || !baseName.matches(p[5])) return null
        return Ref(p.take(2).joinToString("/"), p[4], p[5])
    }
    fun reviewed(repo: String, tag: String, apk: String, sums: String): Ref? {
        val a = ref(apk) ?: return null
        val m = ref(sums) ?: return null
        return a.takeIf { a.repo.equals(repo, true) && a.repo.equals(m.repo, true) && a.tag == m.tag &&
            version(a.tag) == version(tag) && a.name.endsWith(".apk", true) &&
            (m.name.equals("SHA256SUMS.txt",true) || m.name.equals("CHECKSUMS.txt",true)) }
    }

    fun checksum(text: String, name: String): String? {
        if (!baseName.matches(name)) return null
        val matches = text.lineSequence().mapNotNull { sumLine.matchEntire(it.trimEnd('\r')) }
            .filter { it.groupValues[2] == name }.map { it.groupValues[1].lowercase() }.take(2).toList()
        return matches.singleOrNull()
    }

    data class Asset(val name: String, val url: String)
    data class Release(val tag: String, val apk: String, val sums: String, val notes: String, val pin: String = "")
    private fun choose(repo: String, tag: String, assets: List<Asset>, supported: List<String>, notes: String): Release {
        require(version(tag) != null) { "Latest release has an unsupported version; cannot compare safely." }
        val candidates = assets.filter { a -> ref(a.url)?.let {
            it.repo.equals(repo, true) && it.tag == tag && it.name == a.name
        } == true }
        val apks = candidates.filter { it.name.endsWith(".apk", true) }
        val abis = listOf("arm64-v8a", "armeabi-v7a", "x86_64", "x86")
        fun arch(name: String) = abis.firstOrNull { name.contains(it, true) }
        val ordered = supported.map { abi -> apks.filter { arch(it.name).equals(abi, true) } } +
            listOf(apks.filter { it.name.contains("universal", true) }, apks.filter { arch(it.name) == null })
        val tier = ordered.firstOrNull { it.isNotEmpty() } ?: emptyList()
        val apk = tier.singleOrNull()?.url.orEmpty()
        val sums = listOf("SHA256SUMS.txt", "CHECKSUMS.txt").map { n -> candidates.filter { it.name.equals(n,true) } }
            .firstOrNull { it.isNotEmpty() }?.singleOrNull()?.url.orEmpty()
        return Release(tag, apk, sums, notes)
    }

    internal interface Fetch {
        fun text(url: String, limit: Int, hopAllowed: (URI) -> Boolean): String
        fun latestTag(repo: String): String
    }
    private fun parsed(raw: String): JsonElement = json.fromJson(raw, JsonElement::class.java)
    fun latest(repo: String, supported: List<String>, installed: String = "", fetch: Fetch = Http): Release {
        fun pin(release: Release, manifest: String? = null): Release {
            val ref = reviewed(repo, release.tag, release.apk, release.sums) ?: return release
            if (installed.isNotEmpty() && (compare(release.tag, installed) ?: 0) <= 0) return release
            val body = manifest ?: fetch.text(release.sums, SUMS_LIMIT) { assetHop(it, release.sums) }
            val hash = checksum(body, ref.name) ?: error("No single verified checksum for the selected APK.")
            return release.copy(pin = hash)
        }
        require(parseRepo(repo) == repo) { "Invalid GitHub repository." }
        val api = "https://api.github.com/repos/$repo/releases/latest"
        val payload = try { fetch.text(api, METADATA_LIMIT) { it.toString() == api } } catch (e: Exception) {
            // Metadata unavailable does not mean up-to-date. The fallback uses its actual tag
            // redirect and a release-bound manifest; checksum files need not list themselves.
            val tag = fetch.latestTag(repo)
            require(version(tag) != null) { "Could not identify the latest stable release." }
            val base = "https://github.com/$repo/releases/download/$tag/"
            val sums = base + "SHA256SUMS.txt"
            val body = fetch.text(sums, SUMS_LIMIT) { assetHop(it, sums) }
            val assets = body.lineSequence().mapNotNull { sumLine.matchEntire(it.trimEnd('\r'))?.groupValues?.get(2) }
                .filter(baseName::matches).map { Asset(it, base + URI(null, null, it, null).toASCIIString()) }.toList() +
                Asset("SHA256SUMS.txt", sums)
            return pin(choose(repo, tag, assets, supported, ""), body)
        }
        val root = parsed(payload).asJsonObject
        val tag = root.get("tag_name")?.asString.orEmpty()
        val assets = root.getAsJsonArray("assets")?.mapNotNull { row ->
            if (!row.isJsonObject) null else row.asJsonObject.let {
                Asset(it.get("name")?.asString.orEmpty(), it.get("browser_download_url")?.asString.orEmpty())
            }
        }.orEmpty()
        return pin(choose(repo, tag, assets, supported, root.get("body")?.takeUnless { it.isJsonNull }?.asString.orEmpty()))
    }

    internal fun assetHop(next: URI, initial: String): Boolean =
        githubAssetOrigin(next) && (next.host.lowercase() in cdn || next.toString() == initial)

    internal object Http : Fetch {
        private fun connection(u: URI, method: String) = (u.toURL().openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = false
            requestMethod = method
            connectTimeout = 8_000
            readTimeout = 20_000
            useCaches = false
            setRequestProperty("User-Agent", "Housekeeper-Mini")
            setRequestProperty("Accept-Encoding", "identity")
        }
        override fun latestTag(repo: String): String {
            val start = URI("https://github.com/$repo/releases/latest")
            val c = connection(start, "HEAD")
            try {
                check(c.responseCode in redirects) { "No published latest release was confirmed." }
                val u = start.resolve(c.getHeaderField("Location") ?: error("Missing release redirect."))
                val prefix = "/$repo/releases/tag/"
                check(cleanOrigin(u) && u.host.equals("github.com", true) && u.rawQuery == null &&
                    u.rawPath.startsWith(prefix, true)) { "Latest release did not match the reviewed repository." }
                return u.rawPath.substring(prefix.length).also { require(version(it) != null) }
            } finally { c.disconnect() }
        }
        fun <T> read(url: String, limit: Long, allowed: (URI) -> Boolean, consume: (InputStream, Long) -> T): T {
            var u = URI(url)
            repeat(6) {
                check(allowed(u)) { "Unrecognized download location; nothing installed." }
                val c = connection(u, "GET")
                try {
                    val status = c.responseCode
                    if (status in redirects) {
                        u = u.resolve(c.getHeaderField("Location") ?: error("Missing download redirect."))
                    } else {
                        check(status == 200) { "Download returned HTTP $status." }
                        val length = c.contentLengthLong
                        check(length <= limit) { "Download exceeds size limit." }
                        return c.inputStream.use { input -> consume(input, length) }
                    }
                } finally { c.disconnect() }
            }
            error("Too many download redirects.")
        }
        override fun text(url: String, limit: Int, hopAllowed: (URI) -> Boolean) = read(url, limit.toLong(), hopAllowed) { stream, _ ->
            val out = ByteArrayOutputStream()
            transfer(stream, limit.toLong()) { buffer, count, _ -> out.write(buffer, 0, count) }
            out.toString("UTF-8")
        }
    }

    private inline fun transfer(input: InputStream, limit: Long, part: (ByteArray, Int, Long) -> Unit): Long {
        val bytes = ByteArray(16 * 1024)
        var total = 0L
        while (true) {
            check(!Thread.currentThread().isInterrupted) { "Download interrupted." }
            val n = input.read(bytes)
            if (n < 0) return total
            if (n == 0) continue
            total += n
            check(total <= limit) { "Download exceeds size limit." }
            part(bytes, n, total)
        }
    }

    fun verifiedApk(dir: File, expected: String, input: InputStream, size: Long, limit: Long = APK_LIMIT,
                    onProgress: (Int) -> Unit): File {
        require(size <= limit && (dir.isDirectory || dir.mkdirs())) { "Could not prepare download." }
        val stage = File.createTempFile(".receiving-", ".part", dir)
        try {
            val digest = MessageDigest.getInstance("SHA-256")
            val n = stage.outputStream().use { out -> transfer(input, limit) { buf, count, total ->
                out.write(buf, 0, count)
                digest.update(buf, 0, count)
                if (size > 0) onProgress(((total * 100) / size).coerceIn(0, 99).toInt())
            } }
            check(n > 0 && (size < 0 || size == n)) { "Download incomplete; nothing installed." }
            check(digest.digest().joinToString("") { "%02x".format(it) } == expected) { "Downloaded APK failed SHA-256 verification." }
            val file = File(dir, "verified-${UUID.randomUUID()}.apk")
            Files.move(stage.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE)
            return file
        } finally { stage.delete() }
    }

    fun validPin(pin: String) = pin.matches(Regex("[a-f0-9]{64}"))
    fun confirmPin(manifest: String, asset: String, pin: String): String {
        check(validPin(pin) && checksum(manifest, asset) == pin) {
            "The release checksum changed or was ambiguous. Check for updates again; nothing installed."
        }
        return pin
    }

    fun packageMatches(actualPkg: String?, actualVersion: String?, expectedPkg: String, reviewedVersion: String) =
        expectedPkg.isNotBlank() && actualPkg == expectedPkg && actualVersion != null &&
            compare(actualVersion, reviewedVersion) == 0
}
