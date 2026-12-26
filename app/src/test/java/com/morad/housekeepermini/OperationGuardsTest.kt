package com.morad.housekeepermini

import com.morad.housekeepermini.model.TrackedRepoApp
import com.morad.housekeepermini.model.UpdateState
import com.morad.housekeepermini.ui.*
import org.junit.Assert.*
import org.junit.Test

class OperationGuardsTest {
    private val app = TrackedRepoApp("owner/repo", "Test", "dev.test.app", "1.0", "2.0",
        "https://github.com/owner/repo/releases/download/v2.0/app.apk",
        "https://github.com/owner/repo/releases/download/v2.0/SHA256SUMS.txt", hasUpdate = true, expectedSha256 = "a".repeat(64))

    @Test fun lateCancelledSweepCannotOverwriteNewResults() {
        val cancelled = HousekeeperUiState(sweepRunId = null, isSweepingSurfshark = false)
        val current = cancelled.copy(sweepRunId = 2L, isSweepingSurfshark = true, surfsharkDone = 2)
        assertSame(cancelled, applySweepEvent(cancelled, 1L) { error("must not run") })
        assertSame(current, applySweepEvent(current, 1L) { error("must not run") })
        assertEquals(3, applySweepEvent(current, 2L) { it.copy(surfsharkDone = 3) }.surfsharkDone)
    }

    @Test fun onlyExactReviewedInstallRecordIsActionable() {
        assertTrue(canInstallTracked(listOf(app), app))
        listOf(app.copy(latestVersion = "3.0"), app.copy(packageName = "dev.other.app"),
            app.copy(checksumsUrl = ""), app.copy(expectedSha256 = ""), app.copy(hasUpdate = false), app.copy(apkUrl = "")).forEach {
            assertFalse(canInstallTracked(listOf(app), it))
        }
        val unknown = app.copy(packageName = "")
        assertFalse(canInstallTracked(listOf(unknown), unknown))
        val current = app.copy(hasUpdate = false)
        assertFalse(canInstallTracked(listOf(current), current))
        assertFalse(canInstallTracked(emptyList(), app))
    }

    @Test fun lateRefreshNeverReplacesNewOrRemovedEntries() {
        val before = app.copy(hasUpdate = false)
        val changed = before.copy(packageName = "dev.changed.app")
        val added = before.copy(repo = "another/repo")
        assertEquals(listOf(changed, added), reconcileTrackedChecks(listOf(changed, added), listOf(before), listOf(app)))
        assertEquals(emptyList<TrackedRepoApp>(), reconcileTrackedChecks(emptyList(), listOf(before), listOf(app)))
        assertEquals(listOf(app, added), reconcileTrackedChecks(listOf(before, added), listOf(before), listOf(app)))
        assertEquals(listOf(before), reconcileTrackedChecks(listOf(before), listOf(before), listOf(app, app)))
    }

    @Test fun checksAndInstallsExcludeEachOther() {
        assertFalse(updateBusy(HousekeeperUiState()))
        assertTrue(updateBusy(HousekeeperUiState(isCheckingTrackedApps = true)))
        assertTrue(updateBusy(HousekeeperUiState(updateState = UpdateState.Checking)))
        assertTrue(updateBusy(HousekeeperUiState(updateState = UpdateState.Downloading(0))))
    }
}
