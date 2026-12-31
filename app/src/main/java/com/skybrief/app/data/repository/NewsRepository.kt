package com.skybrief.app.data.repository

import com.skybrief.app.data.model.NewsArticle
import com.skybrief.app.data.model.NewsCategory
import com.skybrief.app.data.network.RssParser
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

class NewsRepository(
    private val httpClient: OkHttpClient,
) {
    private val memoryCache = ConcurrentHashMap<NewsCategory, List<NewsArticle>>()

    suspend fun fetchNews(
        category: NewsCategory,
        forceRefresh: Boolean = false,
    ): List<NewsArticle> = withContext(Dispatchers.IO) {
        if (!forceRefresh) {
            memoryCache[category]?.takeIf { it.isNotEmpty() }?.let { return@withContext it }
        }

        val request = Request.Builder()
            .url(category.feedUrl)
            .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) SkyBrief/1.0")
            .header("Accept", "application/rss+xml, application/xml, text/xml")
            .build()

        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("新聞來源回應錯誤（HTTP ${response.code}）")
            }
            val xml = response.body?.string()
                ?: throw IOException("無法讀取新聞內容")
            val parsed = RssParser.parse(xml, category)
            if (parsed.isNotEmpty()) {
                memoryCache[category] = parsed
            }
            parsed
        }
    }
}
