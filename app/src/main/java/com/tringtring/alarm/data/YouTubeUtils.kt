package com.tringtring.alarm.data

object YouTubeUtils {
    private val patterns = listOf(
        Regex("""(?:youtube\.com/(?:watch\?(?:.*&)?v=|embed/|shorts/|live/|v/)|youtu\.be/|music\.youtube\.com/watch\?(?:.*&)?v=)([A-Za-z0-9_-]{11})"""),
    )

    /** Haalt het 11-tekens video-id uit een YouTube-link, of null als het geen geldige link is. */
    fun extractVideoId(url: String): String? {
        val trimmed = url.trim()
        if (Regex("^[A-Za-z0-9_-]{11}$").matches(trimmed)) return trimmed
        for (p in patterns) p.find(trimmed)?.let { return it.groupValues[1] }
        return null
    }

    /** Playlist-id (list=...), indien aanwezig. */
    fun extractPlaylistId(url: String): String? =
        Regex("""[?&]list=([A-Za-z0-9_-]+)""").find(url)?.groupValues?.get(1)

    fun isValid(url: String): Boolean = extractVideoId(url) != null || extractPlaylistId(url) != null
}
