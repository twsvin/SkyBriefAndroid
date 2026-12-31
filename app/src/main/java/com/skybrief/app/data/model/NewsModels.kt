package com.skybrief.app.data.model

enum class NewsCategory(
    val label: String,
    val feedUrl: String,
) {
    TOP(
        label = "焦點",
        feedUrl = "https://news.google.com/rss?hl=zh-HK&gl=HK&ceid=HK:zh-Hant",
    ),
    TECH(
        label = "科技",
        feedUrl = "https://news.google.com/rss/headlines/section/topic/TECHNOLOGY?hl=zh-HK&gl=HK&ceid=HK:zh-Hant",
    ),
    BUSINESS(
        label = "財經",
        feedUrl = "https://news.google.com/rss/headlines/section/topic/BUSINESS?hl=zh-HK&gl=HK&ceid=HK:zh-Hant",
    ),
    WORLD(
        label = "國際",
        feedUrl = "https://news.google.com/rss/headlines/section/topic/WORLD?hl=zh-HK&gl=HK&ceid=HK:zh-Hant",
    ),
}

data class NewsArticle(
    val id: String,
    val title: String,
    val summary: String,
    val link: String,
    val source: String,
    val publishedAtEpochMillis: Long?,
    val relativeTimeLabel: String,
    val category: NewsCategory,
)
