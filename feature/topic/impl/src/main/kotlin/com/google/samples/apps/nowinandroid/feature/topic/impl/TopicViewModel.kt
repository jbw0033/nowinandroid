/*
 * Copyright 2021 The Android Open Source Project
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

package com.google.samples.apps.nowinandroid.feature.topic.impl

import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.samples.apps.nowinandroid.core.data.repository.NewsResourceQuery
import com.google.samples.apps.nowinandroid.core.data.repository.TopicsRepository
import com.google.samples.apps.nowinandroid.core.data.repository.UserDataRepository
import com.google.samples.apps.nowinandroid.core.data.repository.UserNewsResourceRepository
import com.google.samples.apps.nowinandroid.core.model.data.FollowableTopic
import com.google.samples.apps.nowinandroid.core.model.data.Topic
import com.google.samples.apps.nowinandroid.core.model.data.UserNewsResource
import androidx.appstate.transform.transform
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch

@HiltViewModel(assistedFactory = TopicViewModel.Factory::class)
class TopicViewModel @AssistedInject constructor(
    private val userDataRepository: UserDataRepository,
    topicsRepository: TopicsRepository,
    userNewsResourceRepository: UserNewsResourceRepository,
    @Assisted val topicId: String,
) : ViewModel() {

    val topicUiState: State<TopicUiState> = transform(
        defaultValue = TopicUiState.Loading as TopicUiState,
        scope = viewModelScope,
    ) {
        val userDataFlow = remember { userDataRepository.userData }
        val topicFlow = remember(topicId) { topicsRepository.getTopic(id = topicId) }
        val followedTopics = userDataFlow.collectAsState(initial = null).value?.followedTopics
        val topic = topicFlow.collectAsState(initial = null).value
        if (followedTopics == null || topic == null) {
            TopicUiState.Loading
        } else {
            TopicUiState.Success(
                followableTopic = FollowableTopic(
                    topic = topic,
                    isFollowed = topicId in followedTopics,
                ),
            )
        }
    }

    val newsUiState: State<NewsUiState> = transform(
        defaultValue = NewsUiState.Loading as NewsUiState,
        scope = viewModelScope,
    ) {
        val newsFlow = remember(topicId) {
            userNewsResourceRepository.observeAll(
                NewsResourceQuery(filterTopicIds = setOf(topicId)),
            )
        }
        val news = newsFlow.collectAsState(initial = null).value
        if (news == null) {
            NewsUiState.Loading
        } else {
            NewsUiState.Success(news)
        }
    }

    fun followTopicToggle(followed: Boolean) {
        viewModelScope.launch {
            userDataRepository.setTopicIdFollowed(topicId, followed)
        }
    }

    fun bookmarkNews(newsResourceId: String, bookmarked: Boolean) {
        viewModelScope.launch {
            userDataRepository.setNewsResourceBookmarked(newsResourceId, bookmarked)
        }
    }

    fun setNewsResourceViewed(newsResourceId: String, viewed: Boolean) {
        viewModelScope.launch {
            userDataRepository.setNewsResourceViewed(newsResourceId, viewed)
        }
    }

    @AssistedFactory
    interface Factory {
        fun create(
            topicId: String,
        ): TopicViewModel
    }
}



sealed interface TopicUiState {
    data class Success(val followableTopic: FollowableTopic) : TopicUiState
    data object Error : TopicUiState
    data object Loading : TopicUiState
}

sealed interface NewsUiState {
    data class Success(val news: List<UserNewsResource>) : NewsUiState
    data object Error : NewsUiState
    data object Loading : NewsUiState
}
