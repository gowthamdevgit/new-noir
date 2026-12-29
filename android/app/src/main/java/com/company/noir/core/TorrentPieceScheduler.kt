package com.company.noir.core

import kotlin.math.ceil

data class TorrentPieceWindow(
    val headPieces: List<Int>,
    val tailPieces: List<Int>,
    val allInitialPieces: List<Int>
)

/**
 * Pure Kotlin progressive torrent piece scheduler that prioritizes:
 * 1. Startup header pieces at the start of the selected video file
 * 2. EOF container trailer pieces (~2 MB at end of file for MP4 moov atoms & MKV Cues)
 * 3. Adaptive sliding read-ahead window around the active playback/seek byte position.
 */
object TorrentPieceScheduler {

    fun byteToPieceIndex(
        fileOffsetBytes: Long,
        bytePositionInFile: Long,
        pieceLength: Int,
        totalTorrentPieces: Int
    ): Int {
        if (pieceLength <= 0 || totalTorrentPieces <= 0) return 0
        val absoluteOffset = (fileOffsetBytes + bytePositionInFile).coerceAtLeast(0L)
        return (absoluteOffset / pieceLength.toLong()).toInt().coerceIn(0, totalTorrentPieces - 1)
    }

    fun filePieceRange(
        fileOffsetBytes: Long,
        fileSizeBytes: Long,
        pieceLength: Int,
        totalTorrentPieces: Int
    ): IntRange {
        if (pieceLength <= 0 || totalTorrentPieces <= 0 || fileSizeBytes <= 0L) return 0..0
        val first = byteToPieceIndex(fileOffsetBytes, 0L, pieceLength, totalTorrentPieces)
        val last = byteToPieceIndex(
            fileOffsetBytes = fileOffsetBytes,
            bytePositionInFile = (fileSizeBytes - 1L).coerceAtLeast(0L),
            pieceLength = pieceLength,
            totalTorrentPieces = totalTorrentPieces
        )
        return first..last.coerceAtLeast(first)
    }

    fun computeInitialStartupWindow(
        fileOffsetBytes: Long,
        fileSizeBytes: Long,
        pieceLength: Int,
        totalTorrentPieces: Int,
        headBytesTarget: Long = 4L * 1024L * 1024L,
        tailBytesTarget: Long = 2L * 1024L * 1024L
    ): TorrentPieceWindow {
        if (pieceLength <= 0 || totalTorrentPieces <= 0 || fileSizeBytes <= 0L) {
            return TorrentPieceWindow(emptyList(), emptyList(), emptyList())
        }
        val range = filePieceRange(fileOffsetBytes, fileSizeBytes, pieceLength, totalTorrentPieces)
        val headCount = ceil(headBytesTarget.toDouble() / pieceLength.toDouble()).toInt().coerceIn(1, 24)
        val tailCount = ceil(tailBytesTarget.toDouble() / pieceLength.toDouble()).toInt().coerceIn(1, 10)

        val headPieces = (range.first..minOf(range.last, range.first + headCount - 1)).toList()
        val tailStart = maxOf(range.first, range.last - tailCount + 1)
        val tailPieces = (tailStart..range.last).filterNot { it in headPieces }
        return TorrentPieceWindow(
            headPieces = headPieces,
            tailPieces = tailPieces,
            allInitialPieces = (headPieces + tailPieces).distinct()
        )
    }

    /**
     * Computes adaptive read-ahead window (4 MB .. 18 MB scaled by download speed) starting from [bytePositionInFile].
     */
    fun computeAdaptiveReadAheadPieces(
        fileOffsetBytes: Long,
        fileSizeBytes: Long,
        bytePositionInFile: Long,
        pieceLength: Int,
        totalTorrentPieces: Int,
        downloadSpeedBytesPerSec: Long
    ): List<Int> {
        if (pieceLength <= 0 || totalTorrentPieces <= 0 || fileSizeBytes <= 0L) return emptyList()
        val range = filePieceRange(fileOffsetBytes, fileSizeBytes, pieceLength, totalTorrentPieces)
        val currentPiece = byteToPieceIndex(
            fileOffsetBytes = fileOffsetBytes,
            bytePositionInFile = bytePositionInFile.coerceIn(0L, (fileSizeBytes - 1L).coerceAtLeast(0L)),
            pieceLength = pieceLength,
            totalTorrentPieces = totalTorrentPieces
        ).coerceIn(range)

        val windowBytes = when {
            downloadSpeedBytesPerSec >= 6L * 1024L * 1024L -> 18L * 1024L * 1024L
            downloadSpeedBytesPerSec >= 2L * 1024L * 1024L -> 12L * 1024L * 1024L
            downloadSpeedBytesPerSec >= 512L * 1024L -> 8L * 1024L * 1024L
            else -> 4L * 1024L * 1024L
        }
        val pieceCount = ceil(windowBytes.toDouble() / pieceLength.toDouble()).toInt().coerceIn(2, 48)
        val endPiece = minOf(range.last, currentPiece + pieceCount - 1)
        return (currentPiece..endPiece).toList()
    }

    /**
     * Counts contiguous completed bytes from [fromBytePosition] forward without gaps.
     */
    fun countContiguousAvailableBytes(
        fileOffsetBytes: Long,
        fileSizeBytes: Long,
        fromBytePosition: Long,
        pieceLength: Int,
        totalTorrentPieces: Int,
        havePiece: (Int) -> Boolean
    ): Long {
        if (pieceLength <= 0 || totalTorrentPieces <= 0 || fileSizeBytes <= 0L) return 0L
        val safeFrom = fromBytePosition.coerceIn(0L, fileSizeBytes)
        if (safeFrom >= fileSizeBytes) return 0L

        val range = filePieceRange(fileOffsetBytes, fileSizeBytes, pieceLength, totalTorrentPieces)
        val startPiece = byteToPieceIndex(fileOffsetBytes, safeFrom, pieceLength, totalTorrentPieces)
        var contiguous = 0L

        for (p in startPiece..range.last) {
            if (!havePiece(p)) break
            val pieceAbsStart = p.toLong() * pieceLength.toLong()
            val pieceAbsEnd = pieceAbsStart + pieceLength.toLong()
            val fileAbsStart = fileOffsetBytes
            val fileAbsEnd = fileOffsetBytes + fileSizeBytes
            val overlapStart = maxOf(pieceAbsStart, fileAbsStart + safeFrom)
            val overlapEnd = minOf(pieceAbsEnd, fileAbsEnd)
            if (overlapEnd > overlapStart) {
                contiguous += (overlapEnd - overlapStart)
            }
        }
        return contiguous.coerceIn(0L, fileSizeBytes - safeFrom)
    }

    /**
     * Estimates real buffered duration from contiguous bytes using known stream bitrate or size/duration.
     * Returns 0L when duration/bitrate is genuinely unknown (never fabricates fake buffer time).
     */
    fun estimateBufferedDurationMs(
        contiguousBytes: Long,
        fileSizeBytes: Long,
        knownDurationMs: Long
    ): Long {
        if (contiguousBytes <= 0L || fileSizeBytes <= 0L || knownDurationMs <= 0L) return 0L
        val ratio = (contiguousBytes.toDouble() / fileSizeBytes.toDouble()).coerceIn(0.0, 1.0)
        return (ratio * knownDurationMs.toDouble()).toLong()
    }
}
