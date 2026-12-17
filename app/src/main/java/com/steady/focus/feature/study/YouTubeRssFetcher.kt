package com.steady.focus.feature.study

import android.util.Xml
import com.steady.focus.core.data.StudyVideoItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.xmlpull.v1.XmlPullParser
import java.io.StringReader
import java.time.Instant

class YouTubeRssFetcher(
    private val client: OkHttpClient = OkHttpDownloader.defaultClient()
) {

    suspend fun fetchChannelFeed(
        channelId: String,
        fallbackChannelName: String
    ): List<StudyVideoItem> = withContext(Dispatchers.IO) {
        val url = "https://www.youtube.com/feeds/videos.xml?channel_id=$channelId"
        fetchAndParse(url = url, sourceLabel = fallbackChannelName, fallbackChannelId = channelId)
    }

    suspend fun fetchPlaylistFeed(
        playlistId: String,
        subjectLabel: String
    ): List<StudyVideoItem> = withContext(Dispatchers.IO) {
        val url = "https://www.youtube.com/feeds/videos.xml?playlist_id=$playlistId"
        fetchAndParse(url = url, sourceLabel = subjectLabel, fallbackChannelId = "")
    }

    private fun fetchAndParse(
        url: String,
        sourceLabel: String,
        fallbackChannelId: String
    ): List<StudyVideoItem> {
        val request = Request.Builder().url(url).build()
        val xmlBody = client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return emptyList()
            response.body?.string().orEmpty()
        }
        if (xmlBody.isBlank()) return emptyList()
        return parseAtomFeed(xmlBody, sourceLabel, fallbackChannelId)
    }

    private fun parseAtomFeed(
        xml: String,
        sourceLabel: String,
        fallbackChannelId: String
    ): List<StudyVideoItem> {
        val items = mutableListOf<StudyVideoItem>()
        val parser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        parser.setInput(StringReader(xml))

        var inEntry = false
        var inAuthor = false
        var currentTag = ""

        var videoId = ""
        var channelId = fallbackChannelId
        var title = ""
        var authorName = sourceLabel
        var publishedMillis = 0L
        var thumbnailUrl = ""
        var alternateHref = ""

        var eventType = parser.eventType
        while (eventType != XmlPullParser.END_DOCUMENT) {
            when (eventType) {
                XmlPullParser.START_TAG -> {
                    currentTag = parser.name.orEmpty()
                    when (currentTag) {
                        "entry" -> {
                            inEntry = true
                            videoId = ""
                            channelId = fallbackChannelId
                            title = ""
                            authorName = sourceLabel
                            publishedMillis = 0L
                            thumbnailUrl = ""
                            alternateHref = ""
                        }
                        "author" -> if (inEntry) inAuthor = true
                        "link" -> if (inEntry) {
                            val rel = parser.getAttributeValue(null, "rel")
                            if (rel == "alternate" || rel == null) {
                                alternateHref = parser.getAttributeValue(null, "href").orEmpty()
                            }
                        }
                        "media:thumbnail" -> if (inEntry) {
                            val urlAttr = parser.getAttributeValue(null, "url").orEmpty()
                            if (urlAttr.isNotBlank()) thumbnailUrl = urlAttr
                        }
                    }
                }

                XmlPullParser.TEXT -> {
                    val text = parser.text.orEmpty()
                    if (inEntry && text.isNotBlank()) {
                        when (currentTag) {
                            "yt:videoId" -> videoId = text.trim()
                            "yt:channelId" -> channelId = text.trim()
                            "title" -> if (title.isBlank()) title = text.trim()
                            "name" -> if (inAuthor) authorName = text.trim()
                            "published" -> {
                                publishedMillis = runCatching {
                                    Instant.parse(text.trim()).toEpochMilli()
                                }.getOrDefault(0L)
                            }
                        }
                    }
                }

                XmlPullParser.END_TAG -> {
                    when (parser.name) {
                        "author" -> inAuthor = false
                        "entry" -> {
                            if (inEntry && videoId.isNotBlank() && !alternateHref.contains("/shorts/")) {
                                val thumb = thumbnailUrl.ifBlank {
                                    "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"
                                }
                                items.add(
                                    StudyVideoItem(
                                        videoId = videoId,
                                        title = title.ifBlank { "Untitled Lecture" },
                                        channelName = authorName.ifBlank { sourceLabel },
                                        channelId = channelId,
                                        thumbnailUrl = thumb,
                                        publishedAtMillis = publishedMillis,
                                        sourceLabel = sourceLabel,
                                        videoUrl = "https://www.youtube.com/watch?v=$videoId"
                                    )
                                )
                            }
                            inEntry = false
                        }
                    }
                    currentTag = ""
                }
            }
            eventType = parser.next()
        }
        return items
    }
}
