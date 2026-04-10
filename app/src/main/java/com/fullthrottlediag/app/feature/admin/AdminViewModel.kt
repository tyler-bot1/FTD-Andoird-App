package com.fullthrottlediag.app.feature.admin

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fullthrottlediag.app.core.api.FtdApiService
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class AdminViewModel @Inject constructor(
    private val api: FtdApiService,
) : ViewModel() {

    private val _status = MutableStateFlow<String?>(null)
    val status: StateFlow<String?> = _status.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    fun checkHealth() {
        viewModelScope.launch {
            _isLoading.value = true
            try {
                val r = api.health()
                _status.value = if (r.isSuccessful) "API is healthy" else "API returned ${r.code()}"
            } catch (e: Exception) {
                _status.value = "API unreachable: ${e.message}"
            }
            _isLoading.value = false
        }
    }
}
