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
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.j.m3play.constants.HideExplicitKey
import com.j.m3play.constants.HideVideoKey
import com.j.m3play.db.MusicDatabase
import com.j.m3play.db.entities.SearchHistory
import com.j.m3play.innertube.YouTube
import com.j.m3play.innertube.models.YTItem
import com.j.m3play.innertube.models.filterExplicit
import com.j.m3play.innertube.models.filterVideo
import com.j.m3play.utils.RecentSearchItemsStore
import com.j.m3play.utils.dataStore
import com.j.m3play.utils.get
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
@HiltViewModel
class OnlineSearchSuggestionViewModel
@Inject
constructor(
    @ApplicationContext val context: Context,
    database: MusicDatabase,
) : ViewModel() {
    val query = MutableStateFlow("")
    private val _viewState = MutableStateFlow(SearchSuggestionViewState())
    val viewState = _viewState.asStateFlow()

    init {
        RecentSearchItemsStore.ensureLoaded(context)
        viewModelScope.launch {
            query
                .debounce { if (it.isBlank()) 0L else 150L }
                .flatMapLatest { rawQuery ->
                    val q = rawQuery.trim()
                    val hideExplicit = context.dataStore.get(HideExplicitKey, false)
                    val hideVideo = context.dataStore.get(HideVideoKey, false)

                    if (q.isEmpty()) {
                        combine(
                            database.searchHistory(),
                            RecentSearchItemsStore.items,
                        ) { history, recent ->
                            SearchSuggestionViewState(
                                history = history,
                                recentItems = recent
                                    .filterExplicit(hideExplicit)
                                    .filterVideo(hideVideo),
                            )
                        }
                    } else {
                        val suggestionsFlow = flow {
                            emit(null)
                            val fetched = withContext(Dispatchers.IO) {
                                YouTube.searchSuggestions(q).getOrNull()
                            }
                            emit(fetched)
                        }
                        combine(
                            database.searchHistory(q).map { it.take(3) },
                            suggestionsFlow,
                        ) { history, result ->
                            SearchSuggestionViewState(
                                history = history,
                                suggestions = result
                                    ?.queries
                                    ?.filter { s ->
                                        history.none { it.query.equals(s, ignoreCase = true) }
                                    }
                                    .orEmpty(),
                                items = result
                                    ?.recommendedItems
                                    ?.filterExplicit(hideExplicit)
                                    ?.filterVideo(hideVideo)
                                    .orEmpty(),
                            )
                        }
                    }
                }
                .collect {
                    _viewState.value = it
                }
        }
    }

    fun removeRecentItem(itemId: String) {
        RecentSearchItemsStore.remove(context, itemId)
    }

    fun clearRecentItems() {
        RecentSearchItemsStore.clear(context)
    }
}

data class SearchSuggestionViewState(
    val history: List<SearchHistory> = emptyList(),
    val recentItems: List<YTItem> = emptyList(),
    val suggestions: List<String> = emptyList(),
    val items: List<YTItem> = emptyList(),
)
