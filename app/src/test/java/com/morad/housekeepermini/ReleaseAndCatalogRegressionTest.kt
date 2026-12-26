package com.morad.housekeepermini

import com.morad.housekeepermini.engine.NetworkAndUpdateEngine as Updater
import com.morad.housekeepermini.engine.SurfsharkSweepEngine as Sweep
import com.morad.housekeepermini.model.SurfsharkRegion
import org.junit.Assert.*
import org.junit.Test

class ReleaseAndCatalogRegressionTest {
    private val hash = "a".repeat(64)
    private val jp = """{"host":"jp-tyo.prod.surfshark.com","country":"Japan","countryCode":"JP","location":"Tokyo","regionCode":"AP","type":"generic"}"""

    @Test fun ambiguousMatchingChecksumsAreNotInstallable() {
        assertNull(Updater.parseExpectedSha256("$hash  app.apk\n${"b".repeat(64)}  app.apk", "app.apk"))
    }
    @Test fun checksumFilenameMustBeExactNotBasename() {
        assertNull(Updater.parseExpectedSha256("$hash  old/app.apk", "app.apk"))
        assertNull(Updater.parseExpectedSha256("$hash  APP.apk", "app.apk"))
    }
    @Test fun nearbyWithNoMatchingCountryIsActuallyEmpty() {
        assertEquals(0, Sweep.filterClusters(Sweep.parseClustersJson("[$jp]"), SurfsharkRegion.NEARBY).size)
    }
    @Test fun disabledStaticDoesNotFallBackToStatic() {
        assertEquals(0, Sweep.filterClusters(Sweep.parseClustersJson("[${jp.replace("generic", "static")}]"), SurfsharkRegion.ALL).size)
    }
    @Test fun truncatedCatalogIsNeverAValidRefresh() {
        assertTrue(Sweep.parseClustersJson("[$jp,").isEmpty())
    }
    @Test fun nestedMetadataIsNotACluster() {
        val raw = """[{"metadata":$jp}]"""
        assertTrue(Sweep.parseClustersJson(raw).isEmpty())
    }
}
