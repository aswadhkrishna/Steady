package com.steady.focus.core.data

import kotlinx.serialization.Serializable

@Serializable
data class WhitelistedChannel(
    val id: String,
    val name: String,
    val handleOrUrl: String,
    val avatarUrl: String = "",
    val addedAtMillis: Long = System.currentTimeMillis()
)

@Serializable
data class WhitelistedPlaylist(
    val id: String,
    val title: String,
    val url: String,
    val subject: String = "General",
    val thumbnailUrl: String = "",
    val addedAtMillis: Long = System.currentTimeMillis()
)

data class StudyVideoItem(
    val videoId: String,
    val title: String,
    val channelName: String,
    val channelId: String,
    val thumbnailUrl: String,
    val publishedAtMillis: Long,
    val durationSeconds: Long = -1L,
    val sourceLabel: String = "",
    val videoUrl: String = "https://www.youtube.com/watch?v=$videoId"
)

data class VideoStreamOption(
    val qualityLabel: String,
    val height: Int,
    val url: String,
    val isVideoOnly: Boolean
)

data class ResolvedStreams(
    val videoId: String,
    val title: String,
    val channelName: String,
    val durationSeconds: Long,
    val videoOptions: List<VideoStreamOption>,
    val bestAudioUrl: String?,
    val fallbackMuxedUrl: String?,
    val description: String = "",
    val transcriptText: String = ""
)
