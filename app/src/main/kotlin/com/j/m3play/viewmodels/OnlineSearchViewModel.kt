/*
 * M3Play — Music, thoughtfully crafted.
 * SPDX-License-Identifier: GPL-3.0-only
 *
 * This file is part of M3Play. See the repository LICENSE for terms.
 * Existing copyright and attribution notices are preserved below.
 */

/*
 * M3Play - Modern Music Player
 *
 * Copyright (c) 2026 JAY01-CYBER
 * Signature: M3PLAY::GENERAL::V1
 */

package com.j.m3play.viewmodels

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.j.m3play.constants.HideExplicitKey
import com.j.m3play.constants.HideVideoKey
import com.j.m3play.innertube.YouTube
import com.j.m3play.innertube.models.filterExplicit
import com.j.m3play.innertube.models.filterVideo
import com.j.m3play.innertube.pages.SearchSummaryPage
import com.j.m3play.models.ItemsPage
import com.j.m3play.utils.dataStore
import com.j.m3play.utils.get
import com.j.m3play.utils.reportException
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

@HiltViewModel
class OnlineSearchViewModel
@Inject
constructor(
    @ApplicationContext val context: Context,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {
    val query: String = run {
        val raw = savedStateHandle.get<String>("query").orEmpty()
        val decoded = runCatching { Uri.decode(raw) }.getOrDefault(raw)
        if (!decoded.contains(' ') && decoded.contains('+')) decoded.replace('+', ' ') else decoded
    }.trim()

    val filter = MutableStateFlow<YouTube.SearchFilter?>(null)
    var summaryPage by mutableStateOf<SearchSummaryPage?>(null)
    val viewStateMap = mutableStateMapOf<String, ItemsPage?>()
    var errorMessage by mutableStateOf<String?>(null)
    var isLoading by mutableStateOf(false)

    private val retryTrigger = MutableStateFlow(0)

    init {
        viewModelScope.launch {
            filter.collectLatest { activeFilter ->
                retryTrigger.collectLatest {
                    loadForFilter(activeFilter)
                }
            }
        }
    }

    private suspend fun loadForFilter(activeFilter: YouTube.SearchFilter?) {
        val hideExplicit = context.dataStore.get(HideExplicitKey, false)
        val hideVideo = context.dataStore.get(HideVideoKey, false)

        if (activeFilter == null) {
            if (summaryPage != null) {
                errorMessage = null
                isLoading = false
                return
            }
            isLoading = true
            errorMessage = null
            val result = withContext(Dispatchers.IO) { YouTube.searchSummary(query) }
            result
                .onSuccess { page ->
                    summaryPage = page
                        .filterExplicit(hideExplicit)
                        .filterVideo(hideVideo)
                    errorMessage = null
                }
                .onFailure { err ->
                    reportException(err)
                    errorMessage = err.message ?: "Search failed"
                }
            isLoading = false
        } else {
            if (viewStateMap[activeFilter.value] != null) {
                errorMessage = null
                isLoading = false
                return
            }
            isLoading = true
            errorMessage = null
            val result = withContext(Dispatchers.IO) { YouTube.search(query, activeFilter) }
            result
                .onSuccess { searchResult ->
                    val shouldHideVideo = hideVideo && activeFilter != YouTube.SearchFilter.FILTER_VIDEO
                    viewStateMap[activeFilter.value] = ItemsPage(
                        searchResult.items
                            .distinctBy { it.id }
                            .filterExplicit(hideExplicit)
                            .filterVideo(shouldHideVideo),
                        searchResult.continuation,
                    )
                    errorMessage = null
                }
                .onFailure { err ->
                    reportException(err)
                    errorMessage = err.message ?: "Search failed"
                }
            isLoading = false
        }
    }

    fun retry() {
        val active = filter.value
        if (active == null) {
            summaryPage = null
        } else {
            viewStateMap.remove(active.value)
        }
        errorMessage = null
        retryTrigger.value += 1
    }

    private var isLoadingMore = false

    fun loadMore() {
        if (isLoadingMore) return
        val activeFilter = filter.value ?: return
        val selectedFilter = activeFilter.value
        val viewState = viewStateMap[selectedFilter] ?: return
        val continuation = viewState.continuation ?: return
        isLoadingMore = true
        viewModelScope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    YouTube.searchContinuation(continuation).getOrNull()
                } ?: return@launch
                val hideExplicit = context.dataStore.get(HideExplicitKey, false)
                val shouldHideVideo =
                    context.dataStore.get(HideVideoKey, false) && activeFilter != YouTube.SearchFilter.FILTER_VIDEO
                val items = result.items
                    .filterExplicit(hideExplicit)
                    .filterVideo(shouldHideVideo)
                viewStateMap[selectedFilter] = ItemsPage(
                    (viewState.items + items).distinctBy { it.id },
                    result.continuation,
                )
            } finally {
                isLoadingMore = false
            }
        }
    }
}
