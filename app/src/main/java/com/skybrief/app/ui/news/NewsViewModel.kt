package com.skybrief.app.ui.news

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.skybrief.app.data.model.NewsArticle
import com.skybrief.app.data.model.NewsCategory
import com.skybrief.app.data.repository.NewsRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class NewsUiState(
    val selectedCategory: NewsCategory = NewsCategory.TOP,
    val articles: List<NewsArticle> = emptyList(),
    val searchQuery: String = "",
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val errorMessage: String? = null,
    val selectedArticle: NewsArticle? = null,
) {
    val filteredArticles: List<NewsArticle>
        get() {
            val q = searchQuery.trim()
            if (q.isEmpty()) return articles
            return articles.filter { article ->
                article.title.contains(q, ignoreCase = true) ||
                    article.source.contains(q, ignoreCase = true) ||
                    article.summary.contains(q, ignoreCase = true)
            }
        }
}

class NewsViewModel(
    private val repository: NewsRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(NewsUiState())
    val uiState: StateFlow<NewsUiState> = _uiState.asStateFlow()

    private var fetchJob: Job? = null

    init {
        loadNews(NewsCategory.TOP, forceRefresh = false)
    }

    fun selectCategory(category: NewsCategory) {
        if (category == _uiState.value.selectedCategory && _uiState.value.articles.isNotEmpty()) return
        _uiState.update { it.copy(selectedCategory = category, errorMessage = null) }
        loadNews(category, forceRefresh = false)
    }

    fun refresh() {
        loadNews(_uiState.value.selectedCategory, forceRefresh = true)
    }

    fun onSearchQueryChange(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun openArticle(article: NewsArticle) {
        _uiState.update { it.copy(selectedArticle = article) }
    }

    fun dismissArticle() {
        _uiState.update { it.copy(selectedArticle = null) }
    }

    private fun loadNews(category: NewsCategory, forceRefresh: Boolean) {
        fetchJob?.cancel()
        fetchJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoading = !forceRefresh && it.articles.isEmpty(),
                    isRefreshing = forceRefresh || it.articles.isNotEmpty(),
                    errorMessage = null,
                )
            }
            runCatching { repository.fetchNews(category, forceRefresh = forceRefresh) }
                .onSuccess { articles ->
                    _uiState.update {
                        it.copy(
                            articles = articles,
                            isLoading = false,
                            isRefreshing = false,
                            errorMessage = if (articles.isEmpty()) "目前此分類沒有可顯示的新聞" else null,
                        )
                    }
                }
                .onFailure { error ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isRefreshing = false,
                            errorMessage = error.localizedMessage ?: "無法載入新聞，請檢查網路連線",
                        )
                    }
                }
        }
    }

    companion object {
        fun factory(repository: NewsRepository): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return NewsViewModel(repository) as T
                }
            }
    }
}
