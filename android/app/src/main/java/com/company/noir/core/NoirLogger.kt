package com.company.noir.core

import android.util.Log

/**
 * Structured, redacted logger for playback, session lifecycle, audio/video source switching,
 * sync, gestures, buffering, and watch history. Never logs tokens, credentials, or raw
 * sensitive stream URLs.
 */
object NoirLogger {
    const val TAG_PLAYER = "NOIR_PLAYER"
    const val TAG_SESSION = "NOIR_SESSION"
    const val TAG_TORRENT = "NOIR_TORRENT"
    const val TAG_P2P = "NOIR_P2P"
    const val TAG_MAGNET = "NOIR_MAGNET"
    const val TAG_TORRENT_ENGINE = "NOIR_TORRENT_ENGINE"
    const val TAG_METADATA = "NOIR_METADATA"
    const val TAG_TRACKER = "NOIR_TRACKER"
    const val TAG_PEERS = "NOIR_PEERS"
    const val TAG_PIECES = "NOIR_PIECES"
    const val TAG_LOCAL_SERVER = "NOIR_LOCAL_SERVER"
    const val TAG_DATASOURCE = "NOIR_DATASOURCE"
    const val TAG_EXOPLAYER = "NOIR_EXOPLAYER"
    const val TAG_LIVE_TV = "NOIR_LIVE_TV"
    const val TAG_VIDEO_SOURCE = "NOIR_VIDEO_SOURCE"
    const val TAG_AUDIO_SOURCE = "NOIR_AUDIO_SOURCE"
    const val TAG_AUDIO_EXTRACT = "NOIR_AUDIO_EXTRACT"
    const val TAG_AUDIO_CACHE = "NOIR_AUDIO_CACHE"
    const val TAG_AUDIO_MERGE = "NOIR_AUDIO_MERGE"
    const val TAG_AUDIO_SYNC = "NOIR_AUDIO_SYNC"
    const val TAG_AUDIO_RENDERER = "NOIR_AUDIO_RENDERER"
    const val TAG_MEDIA_CLOCK = "NOIR_MEDIA_CLOCK"
    const val TAG_PLAYER_UI = "NOIR_PLAYER_UI"
    const val TAG_GESTURES = "NOIR_GESTURES"
    const val TAG_HISTORY = "NOIR_HISTORY"
    const val TAG_BUFFER = "NOIR_BUFFER"
    const val TAG_PLAYBACK_ERROR = "NOIR_PLAYBACK_ERROR"

    @Volatile
    var isDebugEnabled: Boolean = true

    /**
     * Optional sink hook for unit tests without Robolectric.
     */
    @Volatile
    var testSink: ((level: String, tag: String, message: String) -> Unit)? = null

    fun formatRedacted(message: String, url: String? = null): String {
        val safeMsg = LogRedactor.redactText(message)
        return if (!url.isNullOrBlank()) {
            "$safeMsg | url=${LogRedactor.redactUrl(url)}"
        } else {
            safeMsg
        }
    }

    fun d(tag: String, message: String, url: String? = null) {
        if (!isDebugEnabled) return
        val formatted = formatRedacted(message, url)
        val sink = testSink
        if (sink != null) {
            sink("D", tag, formatted)
        } else {
            runCatching { Log.d(tag, formatted) }
        }
    }

    fun i(tag: String, message: String, url: String? = null) {
        val formatted = formatRedacted(message, url)
        val sink = testSink
        if (sink != null) {
            sink("I", tag, formatted)
        } else {
            runCatching { Log.i(tag, formatted) }
        }
    }

    fun w(tag: String, message: String, url: String? = null) {
        val formatted = formatRedacted(message, url)
        val sink = testSink
        if (sink != null) {
            sink("W", tag, formatted)
        } else {
            runCatching { Log.w(tag, formatted) }
        }
    }

    fun e(tag: String, message: String, throwable: Throwable? = null, url: String? = null) {
        val formatted = formatRedacted(message, url)
        val sink = testSink
        if (sink != null) {
            val suffix = throwable?.message?.let { " | err=${LogRedactor.redactText(it)}" }.orEmpty()
            sink("E", tag, formatted + suffix)
        } else {
            runCatching {
                if (throwable != null) {
                    Log.e(tag, formatted, throwable)
                } else {
                    Log.e(tag, formatted)
                }
            }
        }
    }
}
