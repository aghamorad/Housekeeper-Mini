package com.morad.housekeepermini.ui

import com.morad.housekeepermini.model.TrackedRepoApp
import com.morad.housekeepermini.model.UpdateState

/** A cancelled or superseded run cannot publish results for the current run. */
internal fun applySweepEvent(state: HousekeeperUiState, runId: Long,
                             change: (HousekeeperUiState) -> HousekeeperUiState): HousekeeperUiState =
    if (state.isSweepingSurfshark && state.sweepRunId == runId) change(state) else state

internal fun updateBusy(state: HousekeeperUiState): Boolean =
    state.isCheckingTrackedApps || state.updateState is UpdateState.Checking ||
        state.updateState is UpdateState.Downloading

/** A click is approval for the actual checked release record, not a mutable URL or latest tag. */
internal fun canInstallTracked(current: List<TrackedRepoApp>, approved: TrackedRepoApp): Boolean =
    current.any { it == approved } && approved.hasUpdate && approved.packageName.isNotBlank() &&
        approved.latestVersion.isNotBlank() && approved.apkUrl.isNotBlank() && approved.checksumsUrl.isNotBlank() && approved.expectedSha256.matches(Regex("[0-9a-fA-F]{64}"))

/** Keep additions, removals and changed identities rather than replacing the entire current list. */
internal fun reconcileTrackedChecks(current: List<TrackedRepoApp>, requested: List<TrackedRepoApp>,
                                   results: List<TrackedRepoApp>): List<TrackedRepoApp> =
    current.map { entry ->
        if (requested.none { it == entry }) entry
        else results.singleOrNull { it.repo.equals(entry.repo, ignoreCase = true) &&
            it.packageName == entry.packageName && it.isBuiltIn == entry.isBuiltIn } ?: entry
    }
