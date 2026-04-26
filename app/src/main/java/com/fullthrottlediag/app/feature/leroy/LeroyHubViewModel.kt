package com.fullthrottlediag.app.feature.leroy

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fullthrottlediag.app.core.model.LeroyHubItem
import com.fullthrottlediag.app.core.repository.LeroyStreamRepository
import com.fullthrottlediag.app.core.util.FtdResult
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject

/**
 * Filter tab on the Leroy Hub. Maps 1:1 to the `type` query param on
 * `GET /diagnostics/leroy/history`.
 */
enum class LeroyHubTab(val apiType: String) {
    Chats("chat"),
    Diagnoses("diagnosis");
}

/**
 * One page-worth of history for a tab. Kept as a flat list + `page` cursor
 * rather than a Paging3 source so the screen can stay dependency-free and the
 * "append on scroll" behaviour is trivially testable.
 */
data class LeroyHubPage(
    val items: List<LeroyHubItem> = emptyList(),
    val page: Int = 0,
    val hasMore: Boolean = true,
    val isLoading: Boolean = false,
    val error: String? = null,
)

@HiltViewModel
class LeroyHubViewModel @Inject constructor(
    private val leroyRepository: LeroyStreamRepository,
) : ViewModel() {

    private val _selectedTab = MutableStateFlow(LeroyHubTab.Chats)
    val selectedTab: StateFlow<LeroyHubTab> = _selectedTab.asStateFlow()

    private val _chats = MutableStateFlow(LeroyHubPage())
    val chats: StateFlow<LeroyHubPage> = _chats.asStateFlow()

    private val _diagnoses = MutableStateFlow(LeroyHubPage())
    val diagnoses: StateFlow<LeroyHubPage> = _diagnoses.asStateFlow()

    init {
        // Warm both tabs so switching is instant.
        loadMore(LeroyHubTab.Chats)
        loadMore(LeroyHubTab.Diagnoses)
    }

    fun selectTab(tab: LeroyHubTab) {
        _selectedTab.value = tab
        val page = stateFor(tab).value
        if (page.items.isEmpty() && page.hasMore && !page.isLoading) loadMore(tab)
    }

    fun refresh(tab: LeroyHubTab = _selectedTab.value) {
        stateFor(tab).value = LeroyHubPage()
        loadMore(tab)
    }

    fun loadMore(tab: LeroyHubTab = _selectedTab.value) {
        val flow = stateFor(tab)
        val current = flow.value
        if (current.isLoading || !current.hasMore) return

        val nextPage = current.page + 1
        flow.update { it.copy(isLoading = true, error = null) }

        viewModelScope.launch {
            when (val result = leroyRepository.fetchLeroyHubHistory(tab.apiType, nextPage, PAGE_SIZE)) {
                is FtdResult.Success -> {
                    val response = result.data
                    flow.update {
                        it.copy(
                            items = it.items + response.items,
                            page = response.page,
                            hasMore = response.hasMore,
                            isLoading = false,
                            error = null,
                        )
                    }
                }
                is FtdResult.Error -> {
                    Timber.tag("LeroyHub").w("loadMore failed: ${result.message}")
                    flow.update { it.copy(isLoading = false, error = result.message) }
                }
                FtdResult.Loading -> { /* unreachable — repo never returns Loading from a suspend */ }
            }
        }
    }

    private fun stateFor(tab: LeroyHubTab): MutableStateFlow<LeroyHubPage> = when (tab) {
        LeroyHubTab.Chats -> _chats
        LeroyHubTab.Diagnoses -> _diagnoses
    }

    companion object {
        private const val PAGE_SIZE = 20
    }
}
