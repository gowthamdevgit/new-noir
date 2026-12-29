package com.company.noir.player

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import com.company.noir.core.NoirLogger
import java.nio.ByteBuffer
import kotlin.math.min

/**
 * Single-clock PCM delay line for positive audio offsets (0..5000 ms).
 * Allows delaying audio relative to video dynamically without recreating or restarting ExoPlayer.
 *
 * Keeps [isActive] true whenever configured so slider adjustments from 0 ms -> >0 ms take
 * effect immediately inside [androidx.media3.exoplayer.audio.DefaultAudioSink] without
 * requiring an AudioSink pipeline flush. Supports 16-bit, 24-bit, 32-bit, and float PCM.
 */
@OptIn(UnstableApi::class)
class AudioDelayProcessor : BaseAudioProcessor() {

    @Volatile
    private var requestedDelayMs: Long = 0L

    private var ringBuffer: ByteArray = ByteArray(0)
    private var readPos: Int = 0
    private var writePos: Int = 0
    private var bufferedBytes: Int = 0
    private var activeDelayBytes: Int = 0
    private var bytesPerFrame: Int = 4
    private var activeSampleRate: Int = 48_000

    @Synchronized
    fun setDelayMs(delayMs: Long) {
        val clamped = delayMs.coerceIn(0L, MAX_DELAY_MS)
        if (clamped == requestedDelayMs) return
        requestedDelayMs = clamped
        recomputeBufferLocked()
        NoirLogger.d(NoirLogger.TAG_AUDIO_SYNC, "AudioDelayProcessor delay=${clamped}ms bytes=$activeDelayBytes")
    }

    @Synchronized
    fun getDelayMs(): Long = requestedDelayMs

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        val supported = inputAudioFormat.encoding == C.ENCODING_PCM_16BIT ||
            inputAudioFormat.encoding == C.ENCODING_PCM_FLOAT ||
            inputAudioFormat.encoding == C.ENCODING_PCM_24BIT ||
            inputAudioFormat.encoding == C.ENCODING_PCM_32BIT
        if (!supported) {
            throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
        }
        bytesPerFrame = inputAudioFormat.bytesPerFrame.coerceAtLeast(1)
        activeSampleRate = inputAudioFormat.sampleRate.coerceAtLeast(8_000)
        synchronized(this) {
            recomputeBufferLocked()
        }
        return inputAudioFormat
    }

    override fun isActive(): Boolean {
        // Keep active whenever configured so changing 0ms <-> >0ms never stalls until flush.
        return super.isActive()
    }

    @Synchronized
    private fun recomputeBufferLocked() {
        val targetFrames = ((activeSampleRate.toLong() * requestedDelayMs) / 1000L).toInt().coerceAtLeast(0)
        val rawBytes = targetFrames * bytesPerFrame
        val newDelayBytes = (rawBytes - (rawBytes % bytesPerFrame)).coerceAtMost(MAX_BUFFER_BYTES)
        activeDelayBytes = newDelayBytes
        if (newDelayBytes <= 0) {
            readPos = 0
            writePos = 0
            bufferedBytes = 0
            return
        }
        val requiredCapacity = (newDelayBytes + EXTRA_HEADROOM_BYTES).coerceAtMost(MAX_BUFFER_BYTES + EXTRA_HEADROOM_BYTES)
        if (ringBuffer.size < requiredCapacity) {
            ringBuffer = ByteArray(requiredCapacity)
        }
        readPos = 0
        writePos = 0
        bufferedBytes = 0
    }

    @Synchronized
    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        val delayBytes = activeDelayBytes
        if (delayBytes <= 0 || ringBuffer.isEmpty()) {
            val out = replaceOutputBuffer(remaining)
            out.put(inputBuffer)
            out.flip()
            return
        }

        val out = replaceOutputBuffer(remaining)
        var bytesLeft = remaining
        val capacity = ringBuffer.size

        // Emit silence frames cleanly until the delay ring reaches target delayBytes.
        while (bytesLeft > 0) {
            if (bufferedBytes < delayBytes) {
                val needed = min(bytesLeft, delayBytes - bufferedBytes)
                val chunk = min(needed, capacity - writePos)
                inputBuffer.get(ringBuffer, writePos, chunk)
                writePos = (writePos + chunk) % capacity
                bufferedBytes += chunk
                repeat(chunk) { out.put(0.toByte()) }
                bytesLeft -= chunk
            } else {
                val chunk = min(bytesLeft, min(capacity - readPos, capacity - writePos))
                out.put(ringBuffer, readPos, chunk)
                inputBuffer.get(ringBuffer, writePos, chunk)
                readPos = (readPos + chunk) % capacity
                writePos = (writePos + chunk) % capacity
                bytesLeft -= chunk
            }
        }
        out.flip()
    }

    @Synchronized
    override fun onFlush() {
        readPos = 0
        writePos = 0
        bufferedBytes = 0
    }

    @Synchronized
    override fun onReset() {
        ringBuffer = ByteArray(0)
        readPos = 0
        writePos = 0
        bufferedBytes = 0
        activeDelayBytes = 0
    }

    companion object {
        const val MAX_DELAY_MS = 5_000L
        private const val MAX_BUFFER_BYTES = 12_000_000 // ~5s @ 48kHz 8ch float
        private const val EXTRA_HEADROOM_BYTES = 65_536
    }
}
