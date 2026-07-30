/*
 * Copyright 2022 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.google.samples.apps.nowinandroid.feature.foryou.impl

import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.samples.apps.nowinandroid.core.analytics.AnalyticsEvent
import com.google.samples.apps.nowinandroid.core.analytics.AnalyticsEvent.Param
import com.google.samples.apps.nowinandroid.core.analytics.AnalyticsHelper
import com.google.samples.apps.nowinandroid.core.data.repository.NewsResourceQuery
import com.google.samples.apps.nowinandroid.core.data.repository.UserDataRepository
import com.google.samples.apps.nowinandroid.core.data.repository.UserNewsResourceRepository
import com.google.samples.apps.nowinandroid.core.data.util.SyncManager
import com.google.samples.apps.nowinandroid.core.domain.GetFollowableTopicsUseCase
import com.google.samples.apps.nowinandroid.core.model.data.UserNewsResource
import com.google.samples.apps.nowinandroid.core.notifications.DEEP_LINK_NEWS_RESOURCE_ID_KEY
import com.google.samples.apps.nowinandroid.core.ui.NewsFeedUiState
import androidx.appstate.transform.transform
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ForYouViewModel @Inject constructor(
    private val savedStateHandle: SavedStateHandle,
    syncManager: SyncManager,
    private val analyticsHelper: AnalyticsHelper,
    private val userDataRepository: UserDataRepository,
    userNewsResourceRepository: UserNewsResourceRepository,
    getFollowableTopics: GetFollowableTopicsUseCase,
) : ViewModel() {

    val deepLinkedNewsResource: State<UserNewsResource?> = transform(
        defaultValue = null,
        scope = viewModelScope,
    ) {
        val newsResourceId = savedStateHandle.getStateFlow<String?>(
            key = DEEP_LINK_NEWS_RESOURCE_ID_KEY,
            null,
        ).collectAsState(initial = null).value
        if (newsResourceId == null) {
            null
        } else {
            val flow = remember(newsResourceId) {
                userNewsResourceRepository.observeAll(
                    NewsResourceQuery(filterNewsIds = setOf(newsResourceId)),
                )
            }
            val list = flow.collectAsState(initial = emptyList()).value
            list.firstOrNull()
        }
    }

    val isSyncing: State<Boolean> = transform(
        defaultValue = false,
        scope = viewModelScope,
    ) {
        val flow = remember { syncManager.isSyncing }
        flow.collectAsState(initial = false).value
    }

    val feedState: State<NewsFeedUiState> = transform(
        defaultValue = NewsFeedUiState.Loading as NewsFeedUiState,
        scope = viewModelScope,
    ) {
        val flow = remember { userNewsResourceRepository.observeAllForFollowedTopics() }
        val news = flow.collectAsState(initial = null).value
        if (news == null) NewsFeedUiState.Loading else NewsFeedUiState.Success(news)
    }

    val onboardingUiState: State<OnboardingUiState> = transform(
        defaultValue = OnboardingUiState.Loading as OnboardingUiState,
        scope = viewModelScope,
    ) {
        val userDataFlow = remember { userDataRepository.userData }
        val topicsFlow = remember { getFollowableTopics() }
        val userData = userDataFlow.collectAsState(initial = null).value
        val topics = topicsFlow.collectAsState(initial = null).value
        if (userData == null || topics == null) {
            OnboardingUiState.Loading
        } else {
            if (!userData.shouldHideOnboarding) {
                OnboardingUiState.Shown(topics = topics)
            } else {
                OnboardingUiState.NotShown
            }
        }
    }

    fun updateTopicSelection(topicId: String, isChecked: Boolean) {
        viewModelScope.launch {
            userDataRepository.setTopicIdFollowed(topicId, isChecked)
        }
    }

    fun updateNewsResourceSaved(newsResourceId: String, isChecked: Boolean) {
        viewModelScope.launch {
            userDataRepository.setNewsResourceBookmarked(newsResourceId, isChecked)
        }
    }

    fun setNewsResourceViewed(newsResourceId: String, viewed: Boolean) {
        viewModelScope.launch {
            userDataRepository.setNewsResourceViewed(newsResourceId, viewed)
        }
    }

    fun onDeepLinkOpened(newsResourceId: String) {
        if (newsResourceId == deepLinkedNewsResource.value?.id) {
            savedStateHandle[DEEP_LINK_NEWS_RESOURCE_ID_KEY] = null
        }
        analyticsHelper.logNewsDeepLinkOpen(newsResourceId = newsResourceId)
        viewModelScope.launch {
            userDataRepository.setNewsResourceViewed(
                newsResourceId = newsResourceId,
                viewed = true,
            )
        }
    }

    fun dismissOnboarding() {
        viewModelScope.launch {
            userDataRepository.setShouldHideOnboarding(true)
        }
    }
}

private fun AnalyticsHelper.logNewsDeepLinkOpen(newsResourceId: String) =
    logEvent(
        AnalyticsEvent(
            type = "news_deep_link_opened",
            extras = listOf(
                Param(
                    key = DEEP_LINK_NEWS_RESOURCE_ID_KEY,
                    value = newsResourceId,
                ),
            ),
        ),
    )
