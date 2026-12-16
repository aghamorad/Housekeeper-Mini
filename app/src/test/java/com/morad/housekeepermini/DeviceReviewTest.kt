package com.morad.housekeepermini

import com.morad.housekeepermini.ui.DeviceReview
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DeviceReviewTest {

    @Test
    fun storage_reportsLowHealthyAndInvalidCorrectly() {
        assertTrue(DeviceReview.storage(0L, 0L).contains("unavailable"))
        assertTrue(DeviceReview.storage(5L, 100L).contains("Less than 10%"))
        assertTrue(DeviceReview.storage(20L, 100L).contains("At least 10%"))
    }

    @Test
    fun permissions_mentionsBothAccessStates() {
        val granted = DeviceReview.permissions(full = true, usage = true)
        assertTrue(granted.contains("Broad file access is available"))
        assertTrue(granted.contains("Usage access is available"))

        val missing = DeviceReview.permissions(full = false, usage = false)
        assertTrue(missing.contains("Some folders may be missing"))
        assertTrue(missing.contains("Last-used dates may be missing"))
    }

    @Test
    fun model_respectsRamAndFreeStorageFloors() {
        assertNull(DeviceReview.model(2 * DeviceReview.gib, 10 * DeviceReview.gib))
        assertNull(DeviceReview.model(8 * DeviceReview.gib, 1 * DeviceReview.gib))
        assertEquals("Qwen2.5-0.5B-Instruct", DeviceReview.model(4 * DeviceReview.gib, 2 * DeviceReview.gib))
        assertEquals("Qwen2.5-1.5B-Instruct", DeviceReview.model(6 * DeviceReview.gib, 3 * DeviceReview.gib))
    }
}
