package com.company.noir.player

import com.company.noir.core.NoirLogger
import java.io.BufferedOutputStream
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.nio.charset.StandardCharsets
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Loopback-only (`127.0.0.1`) HTTP/1.1 streaming server with full RFC 7233 Byte-Range (`206 Partial Content`),
 * `HEAD`, concurrent connection handling, and piece-aware blocking reads.
 * Primary video uses direct [TorrentMediaDataSource] cleanly, while [LocalTorrentHttpServer] serves
 * MediaExtractor-based external audio extraction and diagnostic inspection locally on `127.0.0.1`.
 */
class LocalTorrentHttpServer(
    private val engine: TorrentEngine
) {
    private val running = AtomicBoolean(false)
    private val lock = Any()
    private val executor = Executors.newCachedThreadPool()

    @Volatile
    private var serverSocket: ServerSocket? = null

    @Volatile
    var boundPort: Int = -1
        private set

    @Volatile
    var lastError: String? = null
        private set

    val isListening: Boolean
        get() = running.get() && boundPort > 0 && serverSocket?.isClosed == false

    fun ensureStarted(): Boolean {
        if (isListening) return true
        synchronized(lock) {
            if (isListening) return true
            return try {
                val loopback = InetAddress.getByName("127.0.0.1")
                val ss = ServerSocket(0, 32, loopback).apply {
                    reuseAddress = true
                }
                serverSocket = ss
                boundPort = ss.localPort
                running.set(true)
                lastError = null
                executor.execute { acceptLoop(ss) }
                NoirLogger.i(NoirLogger.TAG_LOCAL_SERVER, "Listening strictly on 127.0.0.1:$boundPort")
                true
            } catch (t: Throwable) {
                lastError = t.message ?: t.javaClass.simpleName
                running.set(false)
                NoirLogger.e(NoirLogger.TAG_LOCAL_SERVER, "Failed to bind loopback HTTP server", t)
                false
            }
        }
    }

    fun stop() {
        running.set(false)
        runCatching { serverSocket?.close() }
        serverSocket = null
        boundPort = -1
    }

    private fun acceptLoop(ss: ServerSocket) {
        while (running.get() && !ss.isClosed) {
            try {
                val client = ss.accept()
                executor.execute { handleClient(client) }
            } catch (_: Exception) {
                if (!running.get() || ss.isClosed) break
            }
        }
    }

    private fun handleClient(socket: Socket) {
        socket.use { s ->
            runCatching { s.soTimeout = 30_000 }
            val reader = BufferedReader(InputStreamReader(s.getInputStream(), StandardCharsets.US_ASCII))
            val out = BufferedOutputStream(s.getOutputStream())

            val requestLine = reader.readLine() ?: return
            val parts = requestLine.split(' ')
            if (parts.size < 2) {
                writeSimpleStatus(out, "400 Bad Request")
                return
            }
            val method = parts[0].uppercase(Locale.US)
            val path = parts[1].substringBefore('?')

            val headers = HashMap<String, String>()
            while (true) {
                val line = reader.readLine() ?: break
                if (line.isBlank()) break
                val colon = line.indexOf(':')
                if (colon > 0) {
                    headers[line.substring(0, colon).trim().lowercase(Locale.US)] =
                        line.substring(colon + 1).trim()
                }
            }

            if (method != "GET" && method != "HEAD") {
                writeSimpleStatus(out, "405 Method Not Allowed")
                return
            }

            // Expected path: /stream/<sessionToken>/<fileName>
            val segments = path.trimStart('/').split('/')
            if (segments.size < 2 || segments[0] != "stream") {
                writeSimpleStatus(out, "404 Not Found")
                return
            }
            val token = segments[1]
            val media = engine.getMediaByToken(token)
            if (media == null) {
                writeSimpleStatus(out, "404 Not Found")
                return
            }

            val totalSize = media.fileSizeBytes
            val mimeType = inferMimeType(media.fileName)
            val rangeHeader = headers["range"]

            val (startByte, endByte, isPartial) = if (rangeHeader != null) {
                val parsed = parseHttpRange(rangeHeader, totalSize)
                if (parsed == null) {
                    out.write(
                        (
                            "HTTP/1.1 416 Range Not Satisfiable\r\n" +
                                "Content-Range: bytes */$totalSize\r\n" +
                                "Connection: close\r\n\r\n"
                            ).toByteArray(StandardCharsets.US_ASCII)
                    )
                    out.flush()
                    return
                }
                Triple(parsed.first, parsed.second, true)
            } else {
                Triple(0L, (totalSize - 1L).coerceAtLeast(0L), false)
            }

            val contentLength = (endByte - startByte + 1L).coerceAtLeast(0L)
            val statusLine = if (isPartial) "HTTP/1.1 206 Partial Content" else "HTTP/1.1 200 OK"
            val headerBlock = buildString {
                append(statusLine).append("\r\n")
                append("Content-Type: ").append(mimeType).append("\r\n")
                append("Accept-Ranges: bytes\r\n")
                append("Content-Length: ").append(contentLength).append("\r\n")
                if (isPartial) {
                    append("Content-Range: bytes ").append(startByte).append("-").append(endByte)
                        .append("/").append(totalSize).append("\r\n")
                }
                append("Connection: close\r\n\r\n")
            }
            out.write(headerBlock.toByteArray(StandardCharsets.US_ASCII))
            out.flush()

            if (method == "HEAD" || contentLength == 0L) return

            val buf = ByteArray(64 * 1024)
            var cursor = startByte
            var remaining = contentLength
            var stallRetries = 0
            val maxStallRetries = 6

            android.util.Log.i(
                "NOIR_HTTP_RANGE",
                "Serving $method ${if (isPartial) "206" else "200"} bytes=$startByte-$endByte/$totalSize (len=$contentLength)"
            )

            while (remaining > 0L) {
                val chunkReq = minOf(buf.size.toLong(), remaining).toInt()
                val read = try {
                    engine.readBlocking(
                        media = media,
                        bytePositionInFile = cursor,
                        buffer = buf,
                        offset = 0,
                        length = chunkReq
                    )
                } catch (e: Exception) {
                    stallRetries++
                    android.util.Log.w(
                        "NOIR_TORRENT_PIECE",
                        "readBlocking failed at byte=$cursor remaining=$remaining retry=$stallRetries/$maxStallRetries: ${e.javaClass.simpleName}: ${e.message}"
                    )
                    if (stallRetries <= maxStallRetries && running.get()) {
                        runCatching { Thread.sleep(500L) }
                        continue
                    }
                    android.util.Log.e(
                        "NOIR_TORRENT_HTTP",
                        "Closing socket early after $stallRetries retries at byte=$cursor/$totalSize (delivered=${cursor - startByte}/$contentLength)"
                    )
                    break
                }
                if (read <= 0) {
                    stallRetries++
                    android.util.Log.w(
                        "NOIR_TORRENT_PIECE",
                        "readBlocking returned $read at byte=$cursor retry=$stallRetries/$maxStallRetries"
                    )
                    if (stallRetries <= maxStallRetries && running.get()) {
                        runCatching { Thread.sleep(500L) }
                        continue
                    }
                    android.util.Log.e(
                        "NOIR_TORRENT_HTTP",
                        "Premature EOF at byte=$cursor/$totalSize (delivered=${cursor - startByte}/$contentLength)"
                    )
                    break
                }
                stallRetries = 0
                try {
                    out.write(buf, 0, read)
                } catch (_: Exception) {
                    android.util.Log.d("NOIR_TORRENT_HTTP", "Client closed socket at byte=$cursor")
                    break // Client seek/abort closed socket
                }
                cursor += read
                remaining -= read
            }
            runCatching { out.flush() }
        }
    }

    private fun writeSimpleStatus(out: BufferedOutputStream, status: String) {
        val resp = "HTTP/1.1 $status\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"
        out.write(resp.toByteArray(StandardCharsets.US_ASCII))
        out.flush()
    }

    companion object {
        fun parseHttpRange(header: String, totalLength: Long): Pair<Long, Long>? {
            if (totalLength <= 0L) return null
            val clean = header.trim()
            if (!clean.startsWith("bytes=", ignoreCase = true)) return null
            val spec = clean.substringAfter('=').substringBefore(',').trim()
            val dash = spec.indexOf('-')
            if (dash < 0) return null
            val startStr = spec.substring(0, dash).trim()
            val endStr = spec.substring(dash + 1).trim()

            return if (startStr.isEmpty()) {
                val suffixLen = endStr.toLongOrNull()?.takeIf { it > 0L } ?: return null
                val start = (totalLength - suffixLen).coerceAtLeast(0L)
                start to (totalLength - 1L)
            } else {
                val start = startStr.toLongOrNull()?.takeIf { it in 0L until totalLength } ?: return null
                val rawEnd = if (endStr.isEmpty()) totalLength - 1L else endStr.toLongOrNull() ?: return null
                val end = rawEnd.coerceAtMost(totalLength - 1L)
                if (end < start) null else (start to end)
            }
        }

        fun inferMimeType(fileName: String): String {
            return when (fileName.substringAfterLast('.', "").lowercase(Locale.US)) {
                "mp4", "m4v" -> "video/mp4"
                "webm" -> "video/webm"
                "mov" -> "video/quicktime"
                "ts", "m2ts" -> "video/mp2t"
                else -> "video/x-matroska"
            }
        }
    }
}
