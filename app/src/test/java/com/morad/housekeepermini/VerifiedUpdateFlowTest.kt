package com.morad.housekeepermini

import com.morad.housekeepermini.engine.NetworkAndUpdateEngine as Updater
import com.morad.housekeepermini.engine.ReleaseUpdates as Release
import com.morad.housekeepermini.model.TrackedRepoApp
import com.morad.housekeepermini.model.UpdateState
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.net.URI
import java.security.MessageDigest

class VerifiedUpdateFlowTest {
    @get:Rule val temp = TemporaryFolder()
    private val repo = "aghamorad/Housekeeper-Mini"
    private val root = "https://github.com/$repo/releases/download/v1.2.3/"
    private val name = "HousekeeperMini-v1.2.3.apk"
    private val bytes = byteArrayOf(21, 12, 3, 5)
    private val hash = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
    private val manifest = "$hash  $name\n"
    private fun metadata(vararg names: String) = """{"tag_name":"v1.2.3","body":null,"assets":[${names.joinToString(","){"""{"name":"$it","browser_download_url":"$root$it"}"""}}]}"""
    private fun check(api: String?, sums: String = manifest, installed: String = "1.1", supported: List<String> = listOf("arm64-v8a")) =
        Release.latest(repo, supported, installed, object: Release.Fetch {
            override fun latestTag(repo: String): String { assertEquals(this@VerifiedUpdateFlowTest.repo, repo); return "v1.2.3" }
            override fun text(url: String, limit: Int, hopAllowed: (URI) -> Boolean): String {
                assertTrue(hopAllowed(URI(url)))
                return when(url) {
                    "https://api.github.com/repos/$repo/releases/latest" -> api ?: error("Simulated unavailable release API")
                    root+"SHA256SUMS.txt" -> sums
                    else -> error("Unexpected request")
                }
            }
        })

    @Test fun apiAndRateLimitFallbackPinIdenticalReleaseWithoutManifestSelfEntry() {
        val standard = check(metadata(name, "SHA256SUMS.txt"))
        val fallback = check(null)
        assertEquals(standard, fallback)
        assertEquals(root+name, fallback.apk)
        assertEquals(hash, fallback.pin)
        val state = Updater.selfState(fallback, "0.5.0") as UpdateState.Available
        assertEquals(hash, state.expectedSha256)
        assertEquals(hash, Release.confirmPin(manifest, name, state.expectedSha256))
    }

    @Test fun changedChecksumRequiresAnotherReview() {
        val pin = check(null).pin
        assertThrows(IllegalStateException::class.java) { Release.confirmPin(manifest.replace(hash, "0".repeat(64)), name, pin) }
    }

    @Test fun newReleaseWithoutApkOrChecksumsNeverClaimsUpToDate() {
        assertTrue(Updater.selfState(check(metadata("SHA256SUMS.txt")), "1.2.2") is UpdateState.Error)
        assertTrue(Updater.selfState(check(metadata(name)), "1.2.2") is UpdateState.Error)
        assertTrue(Updater.selfState(check(metadata(name), installed="1.2.3"), "1.2.3") is UpdateState.UpToDate)
    }

    @Test fun brokenMetadataOrReleaseTagNeverClaimsSuccess() {
        assertThrows(Exception::class.java) { check("{") }
        assertThrows(Exception::class.java) { check("""{"assets":[]}""") }
        assertThrows(Exception::class.java) { check(metadata(name, "SHA256SUMS.txt"), sums="incomplete") }
        assertNull(Release.compare("release","1.2.1"))
    }

    @Test fun trackedErrorAndAlreadyCurrentClearOldInstallAction() {
        val old = TrackedRepoApp(repo, "Mini", packageName="com.example.mini", latestVersion="1.2.2",
             apkUrl=root+"old.apk", checksumsUrl=root+"SHA256SUMS.txt", expectedSha256=hash, hasUpdate=true)
        val states = listOf(Updater.unavailable(old, "1.2.2", "Offline"),
            Updater.trackedState(old, "1.2.3", check(null)),
            Updater.trackedState(old.copy(packageName=""), "", check(null)))
        states.forEach { assertFalse(it.hasUpdate); assertEquals("",it.apkUrl); assertEquals("",it.expectedSha256) }
        assertEquals(hash, Updater.trackedState(old, "1.2.2", check(null)).expectedSha256)
    }

    @Test fun doNotGuessAnAbiOrChooseBetweenCompetingArtifacts() {
        val unknown = check(metadata("demo-x86.apk","SHA256SUMS.txt"))
        assertEquals("",unknown.apk)
        val ambiguous = check(metadata("demo.apk","demo-debug.apk","SHA256SUMS.txt"))
        assertEquals("",ambiguous.apk)
        val expected = "demo-arm64-v8a.apk"
        val matched = check(metadata("demo-x86.apk",expected,"SHA256SUMS.txt"), sums = "$hash  $expected")
        assertEquals(root+expected,matched.apk)
    }

    @Test fun pairedRefsBindSameOwnerTagAndNameAndTrustedDestination() {
        assertNotNull(Release.reviewed(repo,"1.2.3",root+name,root+"SHA256SUMS.txt"))
        assertNull(Release.reviewed(repo,"1.2.4",root+name,root+"SHA256SUMS.txt"))
        assertNull(Release.reviewed(repo,"1.2.3",root+name,(root+"SHA256SUMS.txt").replace("/v1.2.3/","/v1.2.2/")))
        assertNull(Release.reviewed("other/mini","1.2.3",root+name,root+"SHA256SUMS.txt"))
        assertFalse(Release.assetHop(URI("https://example.org/release"), root+name))
        assertTrue(Release.assetHop(URI("https://release-assets.githubusercontent.com/staged?signature=fixture"), root+name))
        assertFalse(Release.assetHop(URI(root+"old.apk"), root+name))
    }

    @Test fun stagedBytesAreUniqueVerifiedAndPreviousInstallerFileIsNeverOverwritten() {
        val dir = temp.newFolder()
        fun good() = Release.verifiedApk(dir, hash, bytes.inputStream(), bytes.size.toLong()) {}
        val first = good(); val second = good()
        assertNotEquals(first, second)
        assertArrayEquals(bytes, first.readBytes())
        listOf<Pair<ByteArray, Long>>(bytes to 10L, byteArrayOf(0) to -1L, byteArrayOf() to 0L).forEach { (data, size) ->
            assertThrows(Exception::class.java) { Release.verifiedApk(dir, hash, data.inputStream(), size) {} }
        }
        assertThrows(Exception::class.java) { Release.verifiedApk(dir, hash, bytes.inputStream(), -1, 2) {} }
        assertThrows(Exception::class.java) { Release.verifiedApk(dir, hash, bytes.inputStream(), 4) { error("Canceled") } }
        assertEquals(setOf(first,second),dir.listFiles()!!.toSet())
    }

    @Test fun archiveMustMatchExpectedPackageAndVersionBeforeAndroidInstaller() {
        assertTrue(Release.packageMatches("com.example.mini","1.2.3","com.example.mini","v1.2.3"))
        assertFalse(Release.packageMatches("com.other.mini","1.2.3","com.example.mini","1.2.3"))
        assertFalse(Release.packageMatches("com.example.mini","1.2.2","com.example.mini","1.2.3"))
        assertFalse(Release.packageMatches(null,null,"com.example.mini","1.2.3"))
    }
}
