package com.fullthrottlediag.app.ui.components

import androidx.lifecycle.ViewModel
import com.fullthrottlediag.app.core.bt.MockDataManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject

/**
 * Thin ViewModel used only by [MockDataBanner] so the banner reacts
 * to runtime mock-mode changes without polling.
 */
@HiltViewModel
class MockDataViewModel @Inject constructor(
    mockDataManager: MockDataManager,
) : ViewModel() {
    val isMockEnabled: StateFlow<Boolean> = mockDataManager.isMockEnabled
}
