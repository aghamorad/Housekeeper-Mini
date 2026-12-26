package com.morad.housekeepermini

import com.morad.housekeepermini.engine.SurfsharkSweepEngine as Sweep
import com.morad.housekeepermini.model.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

class SweepCompletionTest {
    @get:Rule val temp = TemporaryFolder()
    private val sample = SurfsharkCluster("jp-tky.prod.surfshark.com","Japan","JP","Tokyo","AP",37,"generic")
    private val raw = """[{"host":"jp-tky.prod.surfshark.com","country":"Japan","countryCode":"JP","location":"Tokyo","regionCode":"AP","metadata":{"nested":{"host":"ignore"}}}]"""
    private fun row(c: SurfsharkCluster) = SurfsharkSweepResult(c,443,25,0.0,0,RouteVerdict.EXCELLENT)

    @Test fun properJsonStrictlyReadsDirectFieldsAndPreservesPreviousCatalogOnFailure() {
        val file = temp.newFile()
        assertEquals(1,Sweep.saveCatalog(file,raw))
        assertEquals("Tokyo", Sweep.parseClustersJson(file.readText()).single().location)
        assertThrows(Exception::class.java) { Sweep.saveCatalog(file,raw.dropLast(1)) }
        assertEquals(raw,file.readText()); assertEquals(listOf(file),file.parentFile!!.listFiles()!!.toList())
    }

    @Test fun fullBundledCatalogHasAllUniqueEndpointsAndRoundTripsUnicodeEscapes() {
        val file = java.io.File("src/main/assets/surfshark_clusters.json")
        val source = file.readText()
        val expected = com.google.gson.JsonParser.parseString(source).asJsonArray
            .map { it.asJsonObject.get("host").asString.lowercase() }.toSet()
        val parsed = Sweep.parseClustersJson(source)
        assertTrue(expected.size >= 100); assertEquals(expected.size,parsed.size); assertEquals(expected,parsed.map { it.host }.toSet())
        val escaped = raw.replace("Tokyo", "T" + "\\u014d" + "ky" + "\\u014d")
        assertEquals("Tōkyō",Sweep.parseClustersJson(escaped).single().location)
    }
    @Test fun asiaFilterDoesNotReturnAustraliaOrSouthAfrica() {
        val x = listOf(sample, sample.copy(countryCode="AU"), sample.copy(countryCode="ZA",regionCode="EA"),sample.copy(countryCode="AE",regionCode="EA"))
        assertEquals(setOf("JP","AE"),Sweep.filterClusters(x,SurfsharkRegion.ASIA).map { it.countryCode }.toSet())
    }
    @Test fun monoProgressAlwaysMatchesCompletedRowsIncludingFailureAndTerminalCount() {
        val clusters = (0 until 150).map { sample.copy(location="City $it") }
        val events = mutableListOf<Int>()
        val rows = Sweep.collectSweep(clusters,10,AtomicBoolean(false),{ n,total,results ->
            assertEquals(150,total);assertEquals(n,results.size);events += n
        }) { if(it.location.endsWith("0")) row(it).copy(medianMs=-1,verdict=RouteVerdict.FAILED) else row(it) }
        assertEquals((1..150).toList(),events)
        assertEquals(150,rows.size);assertEquals(15,rows.count { it.medianMs < 0 })
    }
    @Test fun cancellationReturnsWithoutStaleProgressOrWaitingForUnrelatedSlowChild() {
        val cancelled = AtomicBoolean(); val began = CountDownLatch(1)
        val runner = Executors.newSingleThreadExecutor()
        val progress = mutableListOf<Int>()
        try {
            val result = runner.submit<List<SurfsharkSweepResult>> {
                Sweep.collectSweep(listOf(sample,sample),1,cancelled,{done,_,_->progress += done}) {
                    began.countDown(); Thread.sleep(10000); row(it)
                }
            }
            assertTrue(began.await(1,TimeUnit.SECONDS));cancelled.set(true)
            assertTrue(result.get(2,TimeUnit.SECONDS).isEmpty()); assertTrue(progress.isEmpty())
        } finally { cancelled.set(true); runner.shutdownNow() }
    }
    @Test fun workerErrorCannotBecomeSuccessfulEmptySet() {
        assertThrows(java.util.concurrent.ExecutionException::class.java) {
            Sweep.collectSweep(listOf(sample),1,AtomicBoolean(),{_,_,_->}) { error("fixture interrupted") }
        }
    }
}
