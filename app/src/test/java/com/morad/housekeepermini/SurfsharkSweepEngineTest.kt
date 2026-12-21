package com.morad.housekeepermini

import com.morad.housekeepermini.engine.SurfsharkSweepEngine
import com.morad.housekeepermini.model.RouteVerdict
import com.morad.housekeepermini.model.SurfsharkCluster
import com.morad.housekeepermini.model.SurfsharkRegion
import com.morad.housekeepermini.model.SurfsharkSweepResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SurfsharkSweepEngineTest {

    @Test
    fun parseClustersJson_supportsCompactAndApiSchemas_andDeduplicates() {
        val sample = """
            [
              {"host":"de-fra.prod.surfshark.com","country":"Germany","countryCode":"DE","location":"Frankfurt","regionCode":"EU","load":22,"type":"generic"},
              {"connectionName":"tr-ist.prod.surfshark.com","country":"Turkey","countryCode":"TR","location":"Istanbul","regionCode":"EU","load":18,"type":"generic"},
              {"host":"de-fra.prod.surfshark.com","country":"Germany","countryCode":"DE","location":"Frankfurt","regionCode":"EU","load":99,"type":"generic"},
              {"host":"us-nyc-st001.prod.surfshark.com","country":"United States","countryCode":"US","location":"New York","regionCode":"AM","load":30,"type":"static"}
            ]
        """.trimIndent()
        val parsed = SurfsharkSweepEngine.parseClustersJson(sample)
        assertEquals(3, parsed.size)
        assertEquals("Germany", parsed[0].country)
        assertEquals(22, parsed[0].load)
        assertEquals("Turkey", parsed[1].country)
        assertEquals("United States", parsed[2].country)
    }

    @Test
    fun filterClusters_appliesRegionPresets_andSkipsStaticByDefault() {
        val list = listOf(
            SurfsharkCluster("de-fra.prod.surfshark.com", "Germany", "DE", "Frankfurt", "EU", 20, "generic"),
            SurfsharkCluster("sg-sng.prod.surfshark.com", "Singapore", "SG", "Singapore", "AP", 25, "generic"),
            SurfsharkCluster("de-fra-st.prod.surfshark.com", "Germany", "DE", "Frankfurt", "EU", 10, "static")
        )
        assertEquals(1, SurfsharkSweepEngine.filterClusters(list, SurfsharkRegion.NEARBY).size)
        assertEquals(1, SurfsharkSweepEngine.filterClusters(list, SurfsharkRegion.EUROPE).size)
        assertEquals(1, SurfsharkSweepEngine.filterClusters(list, SurfsharkRegion.ASIA).size)
        assertEquals(2, SurfsharkSweepEngine.filterClusters(list, SurfsharkRegion.ALL).size)
        assertEquals(3, SurfsharkSweepEngine.filterClusters(list, SurfsharkRegion.ALL, includeStatic = true).size)
    }

    @Test
    fun statsVerdictsAndRanking_sortBestReachableFirst() {
        assertEquals(120L, SurfsharkSweepEngine.medianLong(listOf(200L, 90L, 120L)))
        assertEquals(25.0, SurfsharkSweepEngine.jitterMs(listOf(100L, 130L, 110L)), 0.01)

        assertEquals(RouteVerdict.EXCELLENT, SurfsharkSweepEngine.computeVerdict(95L, 0))
        assertEquals(RouteVerdict.GOOD, SurfsharkSweepEngine.computeVerdict(180L, 0))
        assertEquals(RouteVerdict.USABLE, SurfsharkSweepEngine.computeVerdict(410L, 33))
        assertEquals(RouteVerdict.POOR, SurfsharkSweepEngine.computeVerdict(650L, 33))
        assertEquals(RouteVerdict.FAILED, SurfsharkSweepEngine.computeVerdict(-1L, 100))

        val de = SurfsharkCluster("de-fra.prod.surfshark.com", "Germany", "DE", "Frankfurt", "EU", 20, "generic")
        val tr = SurfsharkCluster("tr-ist.prod.surfshark.com", "Turkey", "TR", "Istanbul", "EU", 15, "generic")
        val sg = SurfsharkCluster("sg-sng.prod.surfshark.com", "Singapore", "SG", "Singapore", "AP", 30, "generic")

        val ranked = SurfsharkSweepEngine.rankResults(
            listOf(
                SurfsharkSweepResult(sg, 443, -1L, 0.0, 100, RouteVerdict.FAILED),
                SurfsharkSweepResult(de, 443, 180L, 12.0, 0, RouteVerdict.GOOD),
                SurfsharkSweepResult(tr, 443, 85L, 4.0, 0, RouteVerdict.EXCELLENT)
            )
        )
        assertEquals("tr-ist.prod.surfshark.com", ranked[0].cluster.host)
        assertEquals("de-fra.prod.surfshark.com", ranked[1].cluster.host)
        assertEquals("sg-sng.prod.surfshark.com", ranked[2].cluster.host)
        assertTrue(ranked[0].verdict.rank < ranked[2].verdict.rank)
    }
}
