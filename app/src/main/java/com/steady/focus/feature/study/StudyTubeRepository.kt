package com.steady.focus.feature.study

import android.net.Uri
import com.steady.focus.core.data.ResolvedStreams
import com.steady.focus.core.data.StudyVideoItem
import com.steady.focus.core.data.VideoStreamOption
import com.steady.focus.core.data.WhitelistedChannel
import com.steady.focus.core.data.WhitelistedPlaylist
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.schabi.newpipe.extractor.MediaFormat
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.channel.ChannelInfo
import org.schabi.newpipe.extractor.playlist.PlaylistInfo
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.extractor.stream.SubtitlesStream

object StudyTubeRepository {

    @Volatile
    private var initialized = false

    private val okHttpClient = OkHttpDownloader.defaultClient()
    private val rssFetcher = YouTubeRssFetcher(okHttpClient)

    fun ensureInitialized() {
        if (!initialized) {
            synchronized(this) {
                if (!initialized) {
                    NewPipe.init(OkHttpDownloader(okHttpClient))
                    initialized = true
                }
            }
        }
    }

    suspend fun resolveChannel(input: String): Result<WhitelistedChannel> = withContext(Dispatchers.IO) {
        runCatching {
            ensureInitialized()
            val normalizedUrl = normalizeChannelInput(input)
            val info = ChannelInfo.getInfo(ServiceList.YouTube, normalizedUrl)
            val channelId = info.id?.takeIf { it.isNotBlank() }
                ?: error("Could not resolve channel ID from input.")
            val avatar = info.avatars.firstOrNull()?.url.orEmpty()
            WhitelistedChannel(
                id = channelId,
                name = info.name.ifBlank { input.trim() },
                handleOrUrl = normalizedUrl,
                avatarUrl = avatar
            )
        }
    }

    suspend fun resolvePlaylist(
        input: String,
        subject: String
    ): Result<WhitelistedPlaylist> = withContext(Dispatchers.IO) {
        runCatching {
            ensureInitialized()
            val normalizedUrl = normalizePlaylistInput(input)
            val info = PlaylistInfo.getInfo(ServiceList.YouTube, normalizedUrl)
            val playlistId = info.id?.takeIf { it.isNotBlank() }
                ?: extractPlaylistIdFromUrl(normalizedUrl)
                ?: error("Could not resolve playlist ID from input.")
            val thumb = info.thumbnails.firstOrNull()?.url.orEmpty()
            WhitelistedPlaylist(
                id = playlistId,
                title = info.name.ifBlank { "Study Playlist" },
                url = "https://www.youtube.com/playlist?list=$playlistId",
                subject = subject.trim().ifBlank { "General" },
                thumbnailUrl = thumb
            )
        }
    }

    suspend fun fetchChannelFeed(channel: WhitelistedChannel): List<StudyVideoItem> {
        return runCatching {
            rssFetcher.fetchChannelFeed(channel.id, channel.name)
        }.getOrDefault(emptyList())
    }

    suspend fun fetchPlaylistVideos(playlist: WhitelistedPlaylist): List<StudyVideoItem> =
        withContext(Dispatchers.IO) {
            val rssItems = runCatching {
                rssFetcher.fetchPlaylistFeed(playlist.id, playlist.subject)
            }.getOrDefault(emptyList())
            if (rssItems.isNotEmpty()) return@withContext rssItems

            runCatching {
                ensureInitialized()
                val info = PlaylistInfo.getInfo(ServiceList.YouTube, playlist.url)
                info.relatedItems
                    .filterIsInstance<StreamInfoItem>()
                    .filter { !it.url.contains("/shorts/") }
                    .mapIndexed { index, item ->
                        val vid = extractVideoId(item.url)
                        StudyVideoItem(
                            videoId = vid,
                            title = item.name.orEmpty().ifBlank { "Untitled Lecture" },
                            channelName = item.uploaderName.orEmpty().ifBlank { playlist.title },
                            channelId = "",
                            thumbnailUrl = item.thumbnails.firstOrNull()?.url
                                ?: "https://i.ytimg.com/vi/$vid/hqdefault.jpg",
                            publishedAtMillis = System.currentTimeMillis() - index * 1000L,
                            durationSeconds = item.duration,
                            sourceLabel = playlist.subject,
                            videoUrl = item.url
                        )
                    }
                    .filter { it.videoId.isNotBlank() }
            }.getOrDefault(emptyList())
        }

    suspend fun resolveStreams(videoUrl: String): Result<ResolvedStreams> = withContext(Dispatchers.IO) {
        runCatching {
            ensureInitialized()
            val info = StreamInfo.getInfo(ServiceList.YouTube, videoUrl)

            val bestAudioUrl = info.audioStreams
                .filter { !it.content.isNullOrBlank() }
                .maxByOrNull { it.averageBitrate }
                ?.content

            val videoOnlyOptions = info.videoOnlyStreams
                .filter { !it.content.isNullOrBlank() }
                .mapNotNull { stream ->
                    val label = stream.resolution.orEmpty()
                    val height = parseHeight(label)
                    if (height in 240..1080) {
                        VideoStreamOption(
                            qualityLabel = "${height}p",
                            height = height,
                            url = stream.content,
                            isVideoOnly = true
                        )
                    } else {
                        null
                    }
                }
                .distinctBy { it.height }
                .sortedByDescending { it.height }

            val muxedOptions = info.videoStreams
                .filter { !it.content.isNullOrBlank() }
                .mapNotNull { stream ->
                    val label = stream.resolution.orEmpty()
                    val height = parseHeight(label)
                    if (height in 240..1080) {
                        VideoStreamOption(
                            qualityLabel = "${height}p",
                            height = height,
                            url = stream.content,
                            isVideoOnly = false
                        )
                    } else {
                        null
                    }
                }
                .distinctBy { it.height }
                .sortedByDescending { it.height }

            val combinedOptions = if (bestAudioUrl != null && videoOnlyOptions.isNotEmpty()) {
                videoOnlyOptions
            } else {
                muxedOptions
            }

            val fallbackMuxedUrl = muxedOptions.firstOrNull()?.url
            val cleanedDescription = extractCleanedDescription(info)
            val transcriptText = extractBestCaptions(info)

            ResolvedStreams(
                videoId = info.id.orEmpty().ifBlank { extractVideoId(videoUrl) },
                title = info.name.orEmpty().ifBlank { "Study Lecture" },
                channelName = info.uploaderName.orEmpty(),
                durationSeconds = info.duration,
                videoOptions = combinedOptions,
                bestAudioUrl = bestAudioUrl,
                fallbackMuxedUrl = fallbackMuxedUrl,
                description = cleanedDescription,
                transcriptText = transcriptText
            )
        }
    }

    private fun extractCleanedDescription(info: StreamInfo): String {
        return runCatching {
            val raw = info.description?.content.orEmpty()
            raw.replace(Regex("<[^>]+>"), " ")
                .replace(Regex("\\s+"), " ")
                .trim()
                .take(1200)
        }.getOrDefault("")
    }

    private fun extractBestCaptions(info: StreamInfo): String {
        return runCatching {
            val streams = info.subtitles.orEmpty()
                .filter { !it.content.isNullOrBlank() }
            if (streams.isEmpty()) return@runCatching ""

            val preferred = pickPreferredSubtitle(streams) ?: return@runCatching ""
            val url = preferred.content ?: return@runCatching ""
            val request = Request.Builder().url(url).build()
            val body = okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@runCatching ""
                response.body?.string().orEmpty()
            }
            cleanSubtitleText(body).take(3500)
        }.getOrDefault("")
    }

    private fun pickPreferredSubtitle(streams: List<SubtitlesStream>): SubtitlesStream? {
        fun score(stream: SubtitlesStream): Int {
            val lang = stream.languageTag.orEmpty().lowercase()
            val langScore = when {
                lang == "en" || lang.startsWith("en-") -> 40
                lang == "ml" || lang.startsWith("ml-") -> 30
                else -> 10
            }
            val manualScore = if (!stream.isAutoGenerated) 20 else 0
            val formatScore = when (stream.format) {
                MediaFormat.VTT -> 5
                MediaFormat.SRT -> 4
                MediaFormat.TTML -> 3
                else -> 1
            }
            return langScore + manualScore + formatScore
        }
        return streams.maxByOrNull(::score)
    }

    private fun cleanSubtitleText(raw: String): String {
        if (raw.isBlank()) return ""
        return raw
            .replace(Regex("(?i)WEBVTT.*?\\n"), " ")
            .replace(Regex("(?m)^\\d+\\s*$"), " ")
            .replace(Regex("\\d{1,2}:\\d{2}:\\d{2}[.,]\\d{3}\\s*-->\\s*\\d{1,2}:\\d{2}:\\d{2}[.,]\\d{3}[^\\n]*"), " ")
            .replace(Regex("\\d{1,2}:\\d{2}[.,]\\d{3}\\s*-->\\s*\\d{1,2}:\\d{2}[.,]\\d{3}[^\\n]*"), " ")
            .replace(Regex("<[^>]+>"), " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun parseHeight(resolution: String): Int {
        val match = Regex("(\\d{3,4})").find(resolution)
        return match?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
    }

    private fun normalizeChannelInput(raw: String): String {
        val trimmed = raw.trim()
        return when {
            trimmed.startsWith("http://", ignoreCase = true) ||
                trimmed.startsWith("https://", ignoreCase = true) -> trimmed
            trimmed.startsWith("UC") && trimmed.length == 24 && !trimmed.contains("/") ->
                "https://www.youtube.com/channel/$trimmed"
            trimmed.startsWith("@") -> "https://www.youtube.com/$trimmed"
            else -> "https://www.youtube.com/@$trimmed"
        }
    }

    private fun normalizePlaylistInput(raw: String): String {
        val trimmed = raw.trim()
        return when {
            trimmed.startsWith("http://", ignoreCase = true) ||
                trimmed.startsWith("https://", ignoreCase = true) -> trimmed
            else -> "https://www.youtube.com/playlist?list=$trimmed"
        }
    }

    private fun extractPlaylistIdFromUrl(url: String): String? {
        return runCatching { Uri.parse(url).getQueryParameter("list") }.getOrNull()
    }

    private fun extractVideoId(url: String): String {
        return runCatching {
            val uri = Uri.parse(url)
            uri.getQueryParameter("v")
                ?: uri.lastPathSegment.orEmpty()
        }.getOrDefault("")
    }
}
