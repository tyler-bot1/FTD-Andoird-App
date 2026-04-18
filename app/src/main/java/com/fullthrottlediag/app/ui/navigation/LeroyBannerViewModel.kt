package com.fullthrottlediag.app.ui.navigation

import androidx.lifecycle.ViewModel
import com.fullthrottlediag.app.core.tracking.ActiveLeroyTracker
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

/** Activity-scoped ViewModel that exposes the active Leroy analysis state to the global banner. */
@HiltViewModel
class LeroyBannerViewModel @Inject constructor(
    tracker: ActiveLeroyTracker,
) : ViewModel() {
    val activeLeroyInfo = tracker.info
}
