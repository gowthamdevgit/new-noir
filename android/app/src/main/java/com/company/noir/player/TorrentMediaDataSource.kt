package com.company.noir.player

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import com.company.noir.core.NoirLogger
import java.io.IOException

/**
 * Seekable Media3 DataSource reading verified torrent file bytes directly from
 * [TorrentEngine] without waiting for full download and with immediate piece
 * wakeups for seeking (including EOF container atoms like MP4 moov / MKV Cues).
 */
@OptIn(UnstableApi::class)
class TorrentMediaDataSource(
    private val engine: TorrentEngine,
    private val media: ActiveTorrentMedia
) : BaseDataSource(/* isNetwork = */ true) {

    class Factory(
        private val engine: TorrentEngine,
        private val media: ActiveTorrentMedia
    ) : DataSource.Factory {
        override fun createDataSource(): DataSource = TorrentMediaDataSource(engine, media)
    }

    private var uri: Uri? = null
    private var bytesRemaining: Long = 0L
    private var currentPosition: Long = 0L
    private var opened = false

    @Throws(IOException::class)
    override fun open(dataSpec: DataSpec): Long {
        uri = dataSpec.uri
        transferInitializing(dataSpec)

        val totalSize = media.fileSizeBytes
        val requestedPos = dataSpec.position.coerceAtLeast(0L)
        if (requestedPos > totalSize) {
            throw IOException("Requested seek position $requestedPos exceeds torrent file length $totalSize")
        }

        currentPosition = requestedPos
        val remainingInFile = (totalSize - requestedPos).coerceAtLeast(0L)
        bytesRemaining = if (dataSpec.length != C.LENGTH_UNSET.toLong()) {
            minOf(dataSpec.length, remainingInFile)
        } else {
            remainingInFile
        }

        opened = true
        engine.notifyReadOrSeek(media.playbackSessionId, currentPosition)
        NoirLogger.d(
            NoirLogger.TAG_DATASOURCE,
            "Opened TorrentMediaDataSource session=${media.playbackSessionId} pos=$currentPosition len=${dataSpec.length} total=$totalSize"
        )
        transferStarted(dataSpec)
        return bytesRemaining
    }

    @Throws(IOException::class)
    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (bytesRemaining == 0L || currentPosition >= media.fileSizeBytes) {
            return C.RESULT_END_OF_INPUT
        }

        val bytesToRead = minOf(length.toLong(), bytesRemaining).toInt()
        val read = engine.readBlocking(
            media = media,
            bytePositionInFile = currentPosition,
            buffer = buffer,
            offset = offset,
            length = bytesToRead
        )
        if (read < 0) return C.RESULT_END_OF_INPUT

        currentPosition += read
        bytesRemaining -= read
        bytesTransferred(read)
        return read
    }

    override fun getUri(): Uri? = uri

    override fun close() {
        uri = null
        if (opened) {
            opened = false
            transferEnded()
            NoirLogger.d(NoirLogger.TAG_DATASOURCE, "Closed TorrentMediaDataSource at pos=$currentPosition")
        }
    }
}
