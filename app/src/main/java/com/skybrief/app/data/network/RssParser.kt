package com.skybrief.app.data.network

import com.skybrief.app.data.model.NewsArticle
import com.skybrief.app.data.model.NewsCategory
import java.io.StringReader
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory

object RssParser {
    private val htmlTagRegex = Regex("<[^>]*>")
    private val whitespaceRegex = Regex("\\s+")

    fun parse(
        xmlContent: String,
        category: NewsCategory,
        nowMillis: Long = System.currentTimeMillis(),
    ): List<NewsArticle> {
        val factory = XmlPullParserFactory.newInstance().apply {
            isNamespaceAware = false
        }
        val parser = factory.newPullParser()
        parser.setInput(StringReader(xmlContent.trim()))

        val articles = mutableListOf<NewsArticle>()
        var eventType = parser.eventType

        var inItem = false
        var currentTag: String? = null
        var rawTitle = ""
        var rawDescription = ""
        var rawLink = ""
        var rawSource = ""
        var rawPubDate = ""
        var rawGuid = ""

        while (eventType != XmlPullParser.END_DOCUMENT) {
            when (eventType) {
                XmlPullParser.START_TAG -> {
                    val name = parser.name.lowercase(Locale.ROOT)
                    if (name == "item" || name == "entry") {
                        inItem = true
                        rawTitle = ""
                        rawDescription = ""
                        rawLink = ""
                        rawSource = ""
                        rawPubDate = ""
                        rawGuid = ""
                    } else if (inItem) {
                        currentTag = name
                        if (name == "link" && rawLink.isBlank()) {
                            val href = parser.getAttributeValue(null, "href")
                            if (!href.isNullOrBlank()) {
                                rawLink = href.trim()
                            }
                        }
                    }
                }

                XmlPullParser.TEXT, XmlPullParser.CDSECT -> {
                    if (inItem && currentTag != null) {
                        val text = parser.text ?: ""
                        when (currentTag) {
                            "title" -> rawTitle += text
                            "description", "summary" -> rawDescription += text
                            "link" -> rawLink += text
                            "source" -> rawSource += text
                            "pubdate", "published", "updated" -> rawPubDate += text
                            "guid", "id" -> rawGuid += text
                        }
                    }
                }

                XmlPullParser.END_TAG -> {
                    val name = parser.name.lowercase(Locale.ROOT)
                    if (name == "item" || name == "entry") {
                        inItem = false
                        val cleanedTitleAndSource = splitTitleAndSource(
                            cleanText(rawTitle),
                            cleanText(rawSource),
                        )
                        val title = cleanedTitleAndSource.first
                        val source = cleanedTitleAndSource.second.ifBlank { "即時新聞" }
                        val link = rawLink.trim()

                        if (title.isNotBlank() && link.isNotBlank()) {
                            val epochMillis = parsePublishedDate(rawPubDate.trim())
                            val summary = cleanHtmlDescription(rawDescription, title, source)
                            val id = rawGuid.trim().ifBlank { "${category.name}_${link.hashCode()}" }

                            articles.add(
                                NewsArticle(
                                    id = id,
                                    title = title,
                                    summary = summary,
                                    link = link,
                                    source = source,
                                    publishedAtEpochMillis = epochMillis,
                                    relativeTimeLabel = formatRelativeTime(epochMillis, nowMillis),
                                    category = category,
                                )
                            )
                        }
                    }
                    currentTag = null
                }
            }
            eventType = parser.next()
        }

        return articles
    }

    internal fun splitTitleAndSource(title: String, explicitSource: String): Pair<String, String> {
        val separator = " - "
        val idx = title.lastIndexOf(separator)
        if (idx > 0 && idx + separator.length < title.length) {
            val headline = title.substring(0, idx).trim()
            val trailingSource = title.substring(idx + separator.length).trim()
            val chosenSource = explicitSource.ifBlank { trailingSource }
            if (explicitSource.isBlank() || trailingSource.equals(explicitSource, ignoreCase = true)) {
                return headline to chosenSource
            }
        }
        return title to explicitSource
    }

    internal fun cleanHtmlDescription(rawHtml: String, title: String, source: String): String {
        val stripped = cleanText(htmlTagRegex.replace(decodeHtmlEntities(rawHtml), " "))
        if (stripped.isBlank()) return ""
        // Google News descriptions often just repeat "<title> <source>"
        val normalized = stripped
            .removePrefix(title)
            .trim()
            .removeSuffix(source)
            .trim()
            .removePrefix("-")
            .trim()
        return if (normalized.length < 8) "" else normalized.take(180)
    }

    internal fun cleanText(input: String): String {
        return whitespaceRegex.replace(decodeHtmlEntities(input), " ").trim()
    }

    internal fun decodeHtmlEntities(input: String): String {
        return input
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&apos;", "'")
    }

    internal fun parsePublishedDate(rawDate: String): Long? {
        if (rawDate.isBlank()) return null
        val formatters = listOf(
            DateTimeFormatter.RFC_1123_DATE_TIME,
            DateTimeFormatter.ISO_OFFSET_DATE_TIME,
            DateTimeFormatter.ISO_ZONED_DATE_TIME,
        )
        for (formatter in formatters) {
            val parsed = runCatching {
                ZonedDateTime.parse(rawDate, formatter).toInstant().toEpochMilli()
            }.getOrNull()
            if (parsed != null) return parsed
        }
        return null
    }

    internal fun formatRelativeTime(publishedMillis: Long?, nowMillis: Long): String {
        if (publishedMillis == null) return "最新"
        val diffSeconds = ((nowMillis - publishedMillis) / 1000L).coerceAtLeast(0L)
        return when {
            diffSeconds < 60 -> "剛剛"
            diffSeconds < 3600 -> "${diffSeconds / 60} 分鐘前"
            diffSeconds < 86_400 -> "${diffSeconds / 3600} 小時前"
            diffSeconds < 604_800 -> "${diffSeconds / 86_400} 天前"
            else -> "${diffSeconds / 604_800} 週前"
        }
    }
}
