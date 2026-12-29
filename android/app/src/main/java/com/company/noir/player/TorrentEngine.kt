package com.company.noir.player

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.StatFs
import com.company.noir.core.NoirLogger
import com.company.noir.core.ResolvedTorrentRequest
import com.company.noir.core.TorrentErrorCode
import com.company.noir.core.TorrentFileDescriptor
import com.company.noir.core.TorrentHealthChecker
import com.company.noir.core.TorrentMagnetResolver
import com.company.noir.core.TorrentPieceScheduler
import com.company.noir.data.model.StreamSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.libtorrent4j.AddTorrentParams
import org.libtorrent4j.AlertListener
import org.libtorrent4j.AnnounceEntry
import org.libtorrent4j.LibTorrent
import org.libtorrent4j.Priority
import org.libtorrent4j.SessionManager
import org.libtorrent4j.SessionParams
import org.libtorrent4j.SettingsPack
import org.libtorrent4j.Sha1Hash
import org.libtorrent4j.TorrentFlags
import org.libtorrent4j.TorrentHandle
import org.libtorrent4j.TorrentInfo
import org.libtorrent4j.alerts.AddTorrentAlert
import org.libtorrent4j.alerts.Alert
import org.libtorrent4j.alerts.AlertType
import org.libtorrent4j.alerts.MetadataFailedAlert
import org.libtorrent4j.alerts.MetadataReceivedAlert
import org.libtorrent4j.alerts.PieceFinishedAlert
import org.libtorrent4j.alerts.TorrentErrorAlert
import org.libtorrent4j.alerts.TrackerErrorAlert
import org.libtorrent4j.swig.settings_pack
import org.libtorrent4j.swig.torrent_flags_t
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

enum class TorrentPrepPhase(val label: String) {
    IDLE("Idle"),
    INITIALIZING("Initializing torrent engine..."),
    RETRIEVING_METADATA("Retrieving metadata..."),
    CONNECTING_PEERS("Connecting to peers..."),
    SELECTING_FILE("Selecting video file..."),
    PREPARING_CONTAINER("Preparing video..."),
    BUFFERING_INITIAL("Downloading initial buffer..."),
    READY("Starting playback..."),
    STREAMING("Streaming"),
    STALLED("Low peer activity — waiting for pieces..."),
    FAILED("Torrent playback failed"),
    CANCELLED("Cancelled")
}

data class TorrentTelemetrySnapshot(
    val playbackSessionId: Long = 0L,
    val infoHash: String = "",
    val phase: TorrentPrepPhase = TorrentPrepPhase.IDLE,
    val phaseMessage: String = TorrentPrepPhase.IDLE.label,
    val reportedSeeders: Int? = null,
    val reportedPeers: Int? = null,
    val connectedPeers: Int = 0,
    val connectedSeeders: Int = 0,
    val listPeers: Int = 0,
    val listSeeders: Int = 0,
    val dhtNodes: Long = 0L,
    val downloadRateBytesPerSec: Long = 0L,
    val uploadRateBytesPerSec: Long = 0L,
    val selectedFileIndex: Int = -1,
    val selectedFileName: String? = null,
    val selectedFileSizeBytes: Long = 0L,
    val fileDownloadedBytes: Long = 0L,
    val contiguousHeadBytes: Long = 0L,
    val estimatedBufferedDurationMs: Long = 0L,
    val availablePieceCount: Int = 0,
    val totalFilePieces: Int = 0,
    val trackerStatus: String = "Pending",
    val isPrivateTorrent: Boolean = false,
    val timedOutWaiting: Boolean = false,
    val timeoutKind: String? = null,
    val localStreamUrl: String? = null,
    val magnetUri: String? = null,
    val errorCode: TorrentErrorCode? = null,
    val errorMessage: String? = null,
    val technicalDetails: String? = null
)

data class ActiveTorrentMedia(
    val playbackSessionId: Long,
    val infoHash: String,
    val fileIndex: Int,
    val fileName: String,
    val fileSizeBytes: Long,
    val fileOffsetBytes: Long,
    val pieceLength: Int,
    val totalTorrentPieces: Int,
    val firstFilePiece: Int,
    val lastFilePiece: Int,
    val backingFile: File,
    val localHttpUrl: String,
    val streamToken: String,
    val magnetUri: String?,
    val isPrivateTorrent: Boolean
)

/**
 * Built-in libtorrent4j BitTorrent streaming engine for NOIR.
 * Handles magnet URIs, raw infoHashes, `.torrent` URLs, multi-file episode selection,
 * EOF container atom (`moov` / `Cues`) prioritization, seekable random-access reading,
 * and private torrent isolation without requiring any external torrent app.
 */
class TorrentEngine(
    private val context: Context,
    private val okHttpClient: OkHttpClient
) {
    private val engineMutex = Mutex()
    private val pieceLock = ReentrantLock()
    private val pieceCondition = pieceLock.newCondition()
    private val engineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val torrentCacheRoot: File by lazy {
        File(context.cacheDir, "noir_torrents").apply { mkdirs() }
    }

    @Volatile
    private var sessionManager: SessionManager? = null

    @Volatile
    private var engineInitialized = false

    @Volatile
    private var nativeInitError: String? = null

    @Volatile
    private var activeStreamingSessionId: Long = 0L

    @Volatile
    private var activeStreamingHandle: TorrentHandle? = null

    @Volatile
    private var activeStreamingHash: String? = null

    @Volatile
    private var activeMedia: ActiveTorrentMedia? = null

    @Volatile
    private var waitExtensionUntilMs: Long = 0L

    @Volatile
    private var monitorJob: Job? = null

    // Protected hashes explicitly downloaded by user; never deleted on player session changes.
    private val protectedDownloadHashes = ConcurrentHashMap.newKeySet<String>()
    private val addHandlesByHash = ConcurrentHashMap<String, CompletableDeferred<TorrentHandle>>()
    private val metadataByHash = ConcurrentHashMap<String, CompletableDeferred<TorrentInfo>>()
    private val torrentErrorsByHash = ConcurrentHashMap<String, String>()
    private val trackerErrorsByHash = ConcurrentHashMap<String, String>()
    private val lastPriorityReadOffset = AtomicLong(-1L)

    private val _telemetry = MutableStateFlow(TorrentTelemetrySnapshot())
    val telemetry: StateFlow<TorrentTelemetrySnapshot> = _telemetry.asStateFlow()

    val localHttpServer = LocalTorrentHttpServer(this)

    fun protectDownloadHash(hash: String) {
        if (hash.isNotBlank()) protectedDownloadHashes.add(hash.lowercase(Locale.US))
    }

    fun getActiveMedia(playbackSessionId: Long): ActiveTorrentMedia? {
        val current = activeMedia ?: return null
        return if (current.playbackSessionId == playbackSessionId) current else null
    }

    fun getMediaByToken(token: String): ActiveTorrentMedia? {
        val current = activeMedia ?: return null
        return if (current.streamToken == token && current.playbackSessionId == activeStreamingSessionId) {
            current
        } else null
    }

    fun extendWait(playbackSessionId: Long, extraMs: Long = 25_000L) {
        if (playbackSessionId != activeStreamingSessionId) return
        waitExtensionUntilMs = System.currentTimeMillis() + extraMs
        _telemetry.value = _telemetry.value.copy(timedOutWaiting = false, timeoutKind = null)
        NoirLogger.i(NoirLogger.TAG_P2P, "Extended wait window by ${extraMs}ms for session=$playbackSessionId")
    }

    suspend fun ensureInitialized(): Result<String> = engineMutex.withLock {
        if (engineInitialized && sessionManager?.isRunning == true) {
            return@withLock Result.success(runCatching { LibTorrent.version() }.getOrDefault("libtorrent4j"))
        }
        val priorErr = nativeInitError
        if (priorErr != null && sessionManager == null) {
            // Allow retry once in case temporary condition cleared, otherwise surface crisp native error
            NoirLogger.w(NoirLogger.TAG_TORRENT_ENGINE, "Retrying native init after prior error: $priorErr")
        }

        return@withLock try {
            val ltVer = LibTorrent.version()
            val sm = SessionManager()
            val sp = SettingsPack().apply {
                setEnableDht(true)
                setEnableLsd(true)
                setDhtBootstrapNodes(
                    "router.bittorrent.com:6881,dht.transmissionbt.com:6881,router.utorrent.com:6881,dht.libtorrent.org:25401"
                )
                listenInterfaces("0.0.0.0:0,[::]:0")
                connectionsLimit(160)
                activeDownloads(4)
                activeLimit(8)
                downloadRateLimit(0)
                uploadRateLimit(256 * 1024)
                maxQueuedDiskBytes(8 * 1024 * 1024)
                try {
                    swig().set_bool(settings_pack.bool_types.enable_outgoing_utp.swigValue(), true)
                    swig().set_bool(settings_pack.bool_types.enable_incoming_utp.swigValue(), true)
                    swig().set_bool(settings_pack.bool_types.enable_outgoing_tcp.swigValue(), true)
                    swig().set_bool(settings_pack.bool_types.enable_incoming_tcp.swigValue(), true)
                    swig().set_bool(settings_pack.bool_types.prefer_udp_trackers.swigValue(), true)
                    swig().set_bool(settings_pack.bool_types.announce_to_all_trackers.swigValue(), true)
                    swig().set_bool(settings_pack.bool_types.announce_to_all_tiers.swigValue(), true)
                    swig().set_bool(settings_pack.bool_types.prioritize_partial_pieces.swigValue(), true)
                } catch (_: Throwable) {
                }
            }

            sm.addListener(createSessionAlertListener())
            sm.start(SessionParams(sp))
            if (!sm.isDhtRunning) {
                runCatching { sm.startDht() }
            }
            localHttpServer.ensureStarted()

            sessionManager = sm
            engineInitialized = true
            nativeInitError = null
            NoirLogger.i(
                NoirLogger.TAG_TORRENT_ENGINE,
                "Initialized libtorrent4j=$ltVer port=${localHttpServer.boundPort} interfaces=0.0.0.0:0,[::]:0"
            )
            Result.success(ltVer)
        } catch (ule: UnsatisfiedLinkError) {
            val msg = "Native libtorrent4j library failed to load (${android.os.Build.SUPPORTED_ABIS.joinToString()}): ${ule.message}"
            nativeInitError = msg
            NoirLogger.e(NoirLogger.TAG_TORRENT_ENGINE, msg, ule)
            Result.failure(IllegalStateException(msg, ule))
        } catch (t: Throwable) {
            val msg = "Torrent engine initialization failed: ${t.message ?: t.javaClass.simpleName}"
            nativeInitError = msg
            NoirLogger.e(NoirLogger.TAG_TORRENT_ENGINE, msg, t)
            Result.failure(t)
        }
    }

    private fun createSessionAlertListener(): AlertListener {
        return object : AlertListener {
            override fun types(): IntArray = intArrayOf(
                AlertType.ADD_TORRENT.swig(),
                AlertType.METADATA_RECEIVED.swig(),
                AlertType.METADATA_FAILED.swig(),
                AlertType.PIECE_FINISHED.swig(),
                AlertType.BLOCK_FINISHED.swig(),
                AlertType.STATE_CHANGED.swig(),
                AlertType.TORRENT_ERROR.swig(),
                AlertType.TRACKER_ERROR.swig()
            )

            override fun alert(alert: Alert<*>) {
                when (alert.type()) {
                    AlertType.ADD_TORRENT -> {
                        val a = alert as? AddTorrentAlert ?: return
                        val handle = a.handle() ?: return
                        val hashHex = runCatching { handle.infoHash()?.toHex()?.lowercase(Locale.US) }.getOrNull() ?: return
                        val err = a.error()
                        if (err != null && err.isError) {
                            torrentErrorsByHash[hashHex] = err.message
                            addHandlesByHash[hashHex]?.completeExceptionally(IOException(err.message))
                        } else {
                            addHandlesByHash[hashHex]?.complete(handle)
                        }
                    }

                    AlertType.METADATA_RECEIVED -> {
                        val a = alert as? MetadataReceivedAlert ?: return
                        val handle = a.handle() ?: return
                        val hashHex = runCatching { handle.infoHash()?.toHex()?.lowercase(Locale.US) }.getOrNull() ?: return
                        val ti = runCatching { handle.torrentFile() }.getOrNull()
                        if (ti != null && ti.isValid) {
                            NoirLogger.i(
                                NoirLogger.TAG_METADATA,
                                "Metadata received hash=$hashHex name=${ti.name()} files=${ti.numFiles()} pieceLen=${ti.pieceLength()}"
                            )
                            metadataByHash[hashHex]?.complete(ti)
                        }
                    }

                    AlertType.METADATA_FAILED -> {
                        val a = alert as? MetadataFailedAlert ?: return
                        val handle = a.handle() ?: return
                        val hashHex = runCatching { handle.infoHash()?.toHex()?.lowercase(Locale.US) }.getOrNull() ?: return
                        val msg = runCatching { a.error?.message }.getOrNull() ?: "Metadata exchange failed"
                        torrentErrorsByHash[hashHex] = msg
                        NoirLogger.w(NoirLogger.TAG_METADATA, "Metadata failed hash=$hashHex: $msg")
                    }

                    AlertType.PIECE_FINISHED -> {
                        val a = alert as? PieceFinishedAlert ?: return
                        val pieceIdx = a.pieceIndex()
                        pieceLock.withLock {
                            pieceCondition.signalAll()
                        }
                        if (pieceIdx % 8 == 0) {
                            NoirLogger.d(NoirLogger.TAG_PIECES, "Piece finished #$pieceIdx")
                        }
                    }

                    AlertType.TORRENT_ERROR -> {
                        val a = alert as? TorrentErrorAlert ?: return
                        val handle = a.handle() ?: return
                        val hashHex = runCatching { handle.infoHash()?.toHex()?.lowercase(Locale.US) }.getOrNull() ?: return
                        val msg = runCatching { a.error()?.message }.getOrNull() ?: "Torrent I/O error"
                        torrentErrorsByHash[hashHex] = msg
                        NoirLogger.e(NoirLogger.TAG_PLAYBACK_ERROR, "Torrent error hash=$hashHex: $msg")
                        pieceLock.withLock { pieceCondition.signalAll() }
                    }

                    AlertType.TRACKER_ERROR -> {
                        val a = alert as? TrackerErrorAlert ?: return
                        val handle = a.handle() ?: return
                        val hashHex = runCatching { handle.infoHash()?.toHex()?.lowercase(Locale.US) }.getOrNull() ?: return
                        val msg = runCatching { a.errorMessage()?.takeIf { it.isNotBlank() } ?: a.error()?.message }.getOrNull()
                        if (!msg.isNullOrBlank()) {
                            trackerErrorsByHash[hashHex] = msg
                            NoirLogger.d(NoirLogger.TAG_TRACKER, "Tracker error hash=$hashHex: $msg")
                        }
                    }

                    else -> Unit
                }
            }
        }
    }

    /**
     * Prepares and starts progressive streaming for [stream] under [playbackSessionId].
     * Emits real-time telemetry updates via [telemetry] and invokes [onMediaReadyForPlayback]
     * as soon as startup header pieces are buffered locally without waiting for the entire torrent.
     */
    suspend fun prepareAndStreamTorrent(
        playbackSessionId: Long,
        stream: StreamSource,
        targetSeason: Int?,
        targetEpisode: Int?,
        knownDurationMs: Long = 0L,
        allowLan: Boolean = false,
        onMediaReadyForPlayback: suspend (ActiveTorrentMedia) -> Unit
    ): Result<ActiveTorrentMedia> = withContext(Dispatchers.IO) {
        stopStreamingSession(exceptSessionId = playbackSessionId)
        activeStreamingSessionId = playbackSessionId
        lastPriorityReadOffset.set(-1L)
        waitExtensionUntilMs = 0L

        suspend fun isSessionCancelled(): Boolean =
            !coroutineContextIsActive() || activeStreamingSessionId != playbackSessionId

        val resolved = TorrentMagnetResolver.resolve(
            stream = stream,
            targetSeason = targetSeason,
            targetEpisode = targetEpisode,
            allowLan = allowLan
        )
        if (!resolved.isValid) {
            val code = resolved.errorCode ?: TorrentErrorCode.INVALID_MAGNET
            val msg = resolved.errorMessage ?: code.title
            publishFailure(playbackSessionId, "", code, msg, "Input validation failed: ${resolved.magnetUri.orEmpty()}")
            return@withContext Result.failure(TorrentSessionException(code, msg))
        }

        if (!hasNetworkConnection()) {
            val msg = "Network connection is unavailable. Connect to Wi-Fi or mobile data to stream P2P torrents."
            publishFailure(playbackSessionId, resolved.cacheKey, TorrentErrorCode.NETWORK_INTERRUPTED, msg, "ConnectivityManager reports no validated internet transport")
            return@withContext Result.failure(TorrentSessionException(TorrentErrorCode.NETWORK_INTERRUPTED, msg))
        }

        NoirLogger.i(
            NoirLogger.TAG_MAGNET,
            "Resolved torrent session=$playbackSessionId hash=${resolved.normalizedInfoHash ?: "torrentUrl"} trackers=${resolved.trackers.size} fileIdx=${resolved.requestedFileIdx} private=${resolved.isPrivateHint}",
            resolved.magnetUri ?: resolved.torrentFileUrl
        )

        updateTelemetry(
            playbackSessionId = playbackSessionId,
            infoHash = resolved.cacheKey,
            phase = TorrentPrepPhase.INITIALIZING,
            phaseMessage = TorrentPrepPhase.INITIALIZING.label,
            reportedSeeders = stream.seeders,
            magnetUri = resolved.magnetUri,
            isPrivateTorrent = resolved.isPrivateHint
        )

        val initRes = ensureInitialized()
        if (initRes.isFailure) {
            val err = initRes.exceptionOrNull()
            val code = if (err?.cause is UnsatisfiedLinkError) TorrentErrorCode.NATIVE_LIBRARY_FAILED else TorrentErrorCode.ENGINE_UNAVAILABLE
            val msg = err?.message ?: code.title
            publishFailure(playbackSessionId, resolved.cacheKey, code, msg, err?.stackTraceToString())
            return@withContext Result.failure(TorrentSessionException(code, msg, err))
        }

        if (!localHttpServer.isListening) {
            val msg = "Local 127.0.0.1 streaming server failed to bind."
            publishFailure(playbackSessionId, resolved.cacheKey, TorrentErrorCode.LOCAL_SERVER_UNAVAILABLE, msg, localHttpServer.lastError)
            return@withContext Result.failure(TorrentSessionException(TorrentErrorCode.LOCAL_SERVER_UNAVAILABLE, msg))
        }

        // Check available device storage cleanly before writing torrent data
        evictOldCacheDirsIfNeeded(currentKeepHash = resolved.cacheKey)
        val availBytes = availableCacheBytes()
        if (availBytes < 64L * 1024L * 1024L) {
            val msg = "Insufficient device storage (${availBytes / (1024 * 1024)} MB free). Free at least 64 MB to buffer torrent media."
            publishFailure(playbackSessionId, resolved.cacheKey, TorrentErrorCode.INSUFFICIENT_STORAGE, msg, "availableCacheBytes=$availBytes path=${torrentCacheRoot.absolutePath}")
            return@withContext Result.failure(TorrentSessionException(TorrentErrorCode.INSUFFICIENT_STORAGE, msg))
        }

        val sm = sessionManager ?: run {
            val msg = "Torrent SessionManager unavailable."
            publishFailure(playbackSessionId, resolved.cacheKey, TorrentErrorCode.ENGINE_UNAVAILABLE, msg, null)
            return@withContext Result.failure(TorrentSessionException(TorrentErrorCode.ENGINE_UNAVAILABLE, msg))
        }

        // Fetch `.torrent` bytes upfront when provided by URL, otherwise use magnet URI
        var preloadedTorrentInfo: TorrentInfo? = null
        var targetHashHex = normalizeHashToHex40(resolved.normalizedInfoHash)

        if (!resolved.torrentFileUrl.isNullOrBlank()) {
            updateTelemetry(
                playbackSessionId = playbackSessionId,
                infoHash = targetHashHex ?: resolved.cacheKey,
                phase = TorrentPrepPhase.RETRIEVING_METADATA,
                phaseMessage = "Downloading .torrent metadata...",
                reportedSeeders = stream.seeders,
                magnetUri = resolved.magnetUri
            )
            val bytes = downloadTorrentBytes(resolved.torrentFileUrl, resolved.headers)
            if (bytes != null) {
                val ti = runCatching { TorrentInfo(bytes) }.getOrNull()
                if (ti != null && ti.isValid) {
                    preloadedTorrentInfo = ti
                    targetHashHex = ti.infoHash().toHex().lowercase(Locale.US)
                }
            }
            if (preloadedTorrentInfo == null && resolved.magnetUri.isNullOrBlank()) {
                val msg = "Failed to fetch or parse .torrent metadata file."
                publishFailure(playbackSessionId, resolved.cacheKey, TorrentErrorCode.METADATA_TIMEOUT, msg, "URL=${resolved.torrentFileUrl}")
                return@withContext Result.failure(TorrentSessionException(TorrentErrorCode.METADATA_TIMEOUT, msg))
            }
        }

        val hashKey = targetHashHex ?: resolved.cacheKey
        val saveDir = File(torrentCacheRoot, hashKey).apply { mkdirs() }
        torrentErrorsByHash.remove(hashKey)
        trackerErrorsByHash.remove(hashKey)

        // Add torrent into libtorrent SessionManager
        val isPrivate = preloadedTorrentInfo?.isPrivate ?: resolved.isPrivateHint
        var flags = torrent_flags_t()
        if (isPrivate) {
            flags = TorrentFlags.DISABLE_DHT
                .or_(TorrentFlags.DISABLE_LSD)
                .or_(TorrentFlags.DISABLE_PEX)
        }

        val handle = try {
            obtainOrAddTorrentHandle(
                sm = sm,
                hashHex = targetHashHex,
                preloadedInfo = preloadedTorrentInfo,
                magnetUri = resolved.magnetUri,
                saveDir = saveDir,
                flags = flags,
                trackers = if (isPrivate) emptyList() else resolved.trackers,
                playbackSessionId = playbackSessionId
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            val code = TorrentErrorCode.INVALID_MAGNET
            val msg = t.message ?: "Failed to add torrent session"
            publishFailure(playbackSessionId, hashKey, code, msg, t.stackTraceToString())
            return@withContext Result.failure(TorrentSessionException(code, msg, t))
        }

        if (isSessionCancelled()) {
            return@withContext Result.failure(CancellationException("Session superseded"))
        }

        activeStreamingHandle = handle
        activeStreamingHash = hashKey
        runCatching {
            handle.unsetFlags(TorrentFlags.SEQUENTIAL_DOWNLOAD)
            handle.resume()
            handle.forceReannounce()
            if (!isPrivate && !(preloadedTorrentInfo?.isPrivate ?: false)) {
                handle.forceDHTAnnounce()
            }
        }

        // Wait for TorrentInfo metadata (instant for .torrent or cached handle, DHT/UT_METADATA for magnet)
        var torrentInfo = preloadedTorrentInfo ?: runCatching { handle.torrentFile() }.getOrNull()?.takeIf { it.isValid }
        if (torrentInfo == null) {
            val metaDeferred = metadataByHash.getOrPut(hashKey) { CompletableDeferred() }
            val startWaitMs = System.currentTimeMillis()
            var softTimeoutMs = 22_000L

            while (torrentInfo == null && !isSessionCancelled()) {
                torrentInfo = runCatching { handle.torrentFile() }.getOrNull()?.takeIf { it.isValid }
                    ?: if (metaDeferred.isCompleted) runCatching { metaDeferred.getCompleted() }.getOrNull() else null
                if (torrentInfo != null) break

                val nativeErr = torrentErrorsByHash[hashKey]
                if (!nativeErr.isNullOrBlank()) {
                    publishFailure(playbackSessionId, hashKey, TorrentErrorCode.METADATA_TIMEOUT, nativeErr, "hash=$hashKey")
                    return@withContext Result.failure(TorrentSessionException(TorrentErrorCode.METADATA_TIMEOUT, nativeErr))
                }

                val st = runCatching { handle.status() }.getOrNull()
                val now = System.currentTimeMillis()
                val timedOut = (now - startWaitMs) > softTimeoutMs && now > waitExtensionUntilMs
                val trackerMsg = trackerErrorsByHash[hashKey] ?: if (st?.announcingToTrackers() == true) "Announcing to trackers..." else "Querying DHT & peers..."

                _telemetry.value = _telemetry.value.copy(
                    playbackSessionId = playbackSessionId,
                    infoHash = hashKey,
                    phase = TorrentPrepPhase.RETRIEVING_METADATA,
                    phaseMessage = if (timedOut) "Metadata taking longer than expected..." else "Retrieving metadata...",
                    connectedPeers = st?.numPeers() ?: 0,
                    connectedSeeders = st?.numSeeds() ?: 0,
                    listPeers = st?.listPeers() ?: 0,
                    listSeeders = st?.listSeeds() ?: 0,
                    dhtNodes = sm.dhtNodes(),
                    downloadRateBytesPerSec = st?.downloadRate()?.toLong() ?: 0L,
                    trackerStatus = trackerMsg,
                    timedOutWaiting = timedOut,
                    timeoutKind = if (timedOut) "metadata" else null,
                    magnetUri = resolved.magnetUri ?: runCatching { handle.makeMagnetUri() }.getOrNull()
                )
                if (timedOut) {
                    // Keep pumping telemetry cleanly while waiting for user Retry/Continue Waiting/Cancel,
                    // extending loop rather than abruptly discarding live swarm connections!
                    delay(500)
                } else {
                    delay(350)
                }
            }
        }

        if (isSessionCancelled() || torrentInfo == null) {
            return@withContext Result.failure(CancellationException("Torrent preparation cancelled"))
        }

        // Enforce private torrent protection if metadata itself specifies private flag
        val confirmedPrivate = torrentInfo.isPrivate || isPrivate
        if (confirmedPrivate) {
            runCatching {
                handle.setFlags(TorrentFlags.DISABLE_DHT.or_(TorrentFlags.DISABLE_LSD).or_(TorrentFlags.DISABLE_PEX))
            }
        }

        // Select playable video file inside torrent
        updateTelemetry(
            playbackSessionId = playbackSessionId,
            infoHash = hashKey,
            phase = TorrentPrepPhase.SELECTING_FILE,
            phaseMessage = TorrentPrepPhase.SELECTING_FILE.label,
            reportedSeeders = stream.seeders,
            magnetUri = resolved.magnetUri,
            isPrivateTorrent = confirmedPrivate
        )

        val fs = torrentInfo.files()
        val descriptors = (0 until fs.numFiles()).map { idx ->
            TorrentFileDescriptor(
                index = idx,
                path = fs.filePath(idx),
                sizeBytes = fs.fileSize(idx)
            )
        }
        val selection = TorrentMagnetResolver.selectVideoFile(
            files = descriptors,
            requestedFileIdx = resolved.requestedFileIdx,
            requestedFileName = resolved.requestedFileName,
            targetSeason = resolved.targetSeason,
            targetEpisode = resolved.targetEpisode
        )
        val chosen = selection.selectedFile
        if (chosen == null) {
            val code = selection.errorCode ?: TorrentErrorCode.VIDEO_FILE_UNAVAILABLE
            val msg = selection.errorMessage ?: code.title
            publishFailure(playbackSessionId, hashKey, code, msg, "Files in torrent: ${descriptors.joinToString { it.path }}")
            return@withContext Result.failure(TorrentSessionException(code, msg))
        }

        val fileIdx = chosen.index
        val fileSize = chosen.sizeBytes
        val fileOffset = fs.fileOffset(fileIdx)
        val pieceLength = torrentInfo.pieceLength()
        val totalPieces = torrentInfo.numPieces()
        val fileRange = TorrentPieceScheduler.filePieceRange(fileOffset, fileSize, pieceLength, totalPieces)

        // Prioritize ONLY the chosen video file; ignore unrelated files & samples.
        val filePriorities = Array(fs.numFiles()) { idx ->
            if (idx == fileIdx) Priority.DEFAULT else Priority.IGNORE
        }
        runCatching { handle.prioritizeFiles(filePriorities) }

        // Resolve exact disk file path used by libtorrent storage
        val candidateA = File(fs.filePath(fileIdx, saveDir.absolutePath))
        val candidateB = File(saveDir, fs.filePath(fileIdx))
        val backingFile = if (candidateA.exists() || !candidateB.exists()) candidateA else candidateB

        // Prioritize initial header pieces (~4 MB) + container trailer pieces (~2 MB at EOF for MP4 moov / MKV Cues)
        val initialWindow = TorrentPieceScheduler.computeInitialStartupWindow(
            fileOffsetBytes = fileOffset,
            fileSizeBytes = fileSize,
            pieceLength = pieceLength,
            totalTorrentPieces = totalPieces
        )
        applyWindowPriorities(handle, initialWindow.headPieces, initialWindow.tailPieces)
        NoirLogger.i(
            NoirLogger.TAG_PIECES,
            "Selected file idx=$fileIdx '${chosen.fileName}' size=${fileSize / (1024 * 1024)}MB head=${initialWindow.headPieces.size} tail=${initialWindow.tailPieces.size} range=$fileRange"
        )

        val streamToken = UUID.randomUUID().toString().replace("-", "").take(20)
        val safeName = chosen.fileName.replace(Regex("""[^a-zA-Z0-9._\-]"""), "_")
        val localUrl = "http://127.0.0.1:${localHttpServer.boundPort}/stream/$streamToken/$safeName"
        val resolvedMagnet = resolved.magnetUri ?: runCatching { handle.makeMagnetUri() }.getOrNull()

        val mediaInfo = ActiveTorrentMedia(
            playbackSessionId = playbackSessionId,
            infoHash = hashKey,
            fileIndex = fileIdx,
            fileName = chosen.fileName,
            fileSizeBytes = fileSize,
            fileOffsetBytes = fileOffset,
            pieceLength = pieceLength,
            totalTorrentPieces = totalPieces,
            firstFilePiece = fileRange.first,
            lastFilePiece = fileRange.last,
            backingFile = backingFile,
            localHttpUrl = localUrl,
            streamToken = streamToken,
            magnetUri = resolvedMagnet,
            isPrivateTorrent = confirmedPrivate
        )
        activeMedia = mediaInfo

        // Wait until first startup bytes (~512 KB - 1.5 MB contiguous from byte 0) are verified on disk
        val minStartupBytes = minOf(fileSize, maxOf(pieceLength.toLong(), 768L * 1024L))
        val bufferStartMs = System.currentTimeMillis()
        var bufferSoftTimeoutMs = 28_000L

        while (!isSessionCancelled()) {
            val st = runCatching { handle.status(true) }.getOrNull()
            val contiguous = TorrentPieceScheduler.countContiguousAvailableBytes(
                fileOffsetBytes = fileOffset,
                fileSizeBytes = fileSize,
                fromBytePosition = 0L,
                pieceLength = pieceLength,
                totalTorrentPieces = totalPieces,
                havePiece = { p -> runCatching { handle.havePiece(p) }.getOrDefault(false) }
            )
            val fileDownloaded = runCatching { handle.fileProgress().getOrNull(fileIdx) }.getOrNull() ?: contiguous
            val availableCount = countPiecesInRange(fileRange) { p ->
                runCatching { handle.havePiece(p) }.getOrDefault(false)
            }
            val peers = st?.numPeers() ?: 0
            val seeds = st?.numSeeds() ?: 0
            val dlRate = st?.downloadRate()?.toLong() ?: 0L
            val estBufMs = TorrentPieceScheduler.estimateBufferedDurationMs(contiguous, fileSize, knownDurationMs)

            val nativeErr = torrentErrorsByHash[hashKey]
            if (!nativeErr.isNullOrBlank()) {
                publishFailure(playbackSessionId, hashKey, TorrentErrorCode.VIDEO_FILE_UNAVAILABLE, nativeErr, "file=${chosen.fileName}")
                return@withContext Result.failure(TorrentSessionException(TorrentErrorCode.VIDEO_FILE_UNAVAILABLE, nativeErr))
            }

            if (contiguous >= minStartupBytes && backingFile.exists()) {
                NoirLogger.i(
                    NoirLogger.TAG_BUFFER,
                    "Initial torrent buffer ready contiguous=${contiguous / 1024}KB peers=$peers seeds=$seeds rate=${dlRate / 1024}KB/s"
                )
                updateTelemetry(
                    playbackSessionId = playbackSessionId,
                    infoHash = hashKey,
                    phase = TorrentPrepPhase.READY,
                    phaseMessage = TorrentPrepPhase.READY.label,
                    reportedSeeders = stream.seeders,
                    connectedPeers = peers,
                    connectedSeeders = seeds,
                    listPeers = st?.listPeers() ?: 0,
                    listSeeders = st?.listSeeds() ?: 0,
                    dhtNodes = sm.dhtNodes(),
                    downloadRateBytesPerSec = dlRate,
                    uploadRateBytesPerSec = st?.uploadRate()?.toLong() ?: 0L,
                    selectedFileIndex = fileIdx,
                    selectedFileName = chosen.fileName,
                    selectedFileSizeBytes = fileSize,
                    fileDownloadedBytes = fileDownloaded,
                    contiguousHeadBytes = contiguous,
                    estimatedBufferedDurationMs = estBufMs,
                    availablePieceCount = availableCount,
                    totalFilePieces = (fileRange.last - fileRange.first + 1),
                    trackerStatus = formatTrackerStatus(st, trackerErrorsByHash[hashKey]),
                    isPrivateTorrent = confirmedPrivate,
                    localStreamUrl = localUrl,
                    magnetUri = resolvedMagnet
                )
                startAdaptiveMonitor(mediaInfo, handle, stream.seeders, knownDurationMs)
                onMediaReadyForPlayback(mediaInfo)
                return@withContext Result.success(mediaInfo)
            }

            val elapsed = System.currentTimeMillis() - bufferStartMs
            val timedOut = elapsed > bufferSoftTimeoutMs && System.currentTimeMillis() > waitExtensionUntilMs
            val currentPhase = when {
                peers == 0 && dlRate == 0L -> TorrentPrepPhase.CONNECTING_PEERS
                contiguous == 0L -> TorrentPrepPhase.PREPARING_CONTAINER
                else -> TorrentPrepPhase.BUFFERING_INITIAL
            }
            val pct = if (minStartupBytes > 0L) ((contiguous * 100L) / minStartupBytes).toInt().coerceIn(0, 99) else 0
            val phaseMsg = when {
                timedOut && peers == 0 -> "No connected peers yet (${stream.seeders ?: 0} reported)"
                timedOut -> "Buffering slowly ($pct%)..."
                currentPhase == TorrentPrepPhase.CONNECTING_PEERS -> "Connecting to peers..."
                currentPhase == TorrentPrepPhase.PREPARING_CONTAINER -> "Preparing video (${chosen.extension.uppercase()})..."
                else -> "Downloading initial buffer ($pct%)..."
            }

            _telemetry.value = TorrentTelemetrySnapshot(
                playbackSessionId = playbackSessionId,
                infoHash = hashKey,
                phase = currentPhase,
                phaseMessage = phaseMsg,
                reportedSeeders = stream.seeders,
                connectedPeers = peers,
                connectedSeeders = seeds,
                listPeers = st?.listPeers() ?: 0,
                listSeeders = st?.listSeeds() ?: 0,
                dhtNodes = sm.dhtNodes(),
                downloadRateBytesPerSec = dlRate,
                uploadRateBytesPerSec = st?.uploadRate()?.toLong() ?: 0L,
                selectedFileIndex = fileIdx,
                selectedFileName = chosen.fileName,
                selectedFileSizeBytes = fileSize,
                fileDownloadedBytes = fileDownloaded,
                contiguousHeadBytes = contiguous,
                estimatedBufferedDurationMs = estBufMs,
                availablePieceCount = availableCount,
                totalFilePieces = (fileRange.last - fileRange.first + 1),
                trackerStatus = formatTrackerStatus(st, trackerErrorsByHash[hashKey]),
                isPrivateTorrent = confirmedPrivate,
                timedOutWaiting = timedOut,
                timeoutKind = if (timedOut) (if (peers == 0) "no_peers" else "buffering") else null,
                localStreamUrl = localUrl,
                magnetUri = resolvedMagnet
            )

            delay(if (timedOut) 550L else 300L)
        }

        Result.failure(CancellationException("Torrent preparation cancelled"))
    }

    private fun startAdaptiveMonitor(
        media: ActiveTorrentMedia,
        handle: TorrentHandle,
        reportedSeeders: Int?,
        knownDurationMs: Long
    ) {
        monitorJob?.cancel()
        monitorJob = engineScope.launch {
            while (isActive && activeStreamingSessionId == media.playbackSessionId) {
                val st = runCatching { handle.status(false) }.getOrNull() ?: break
                val readAnchor = lastPriorityReadOffset.get().takeIf { it >= 0L } ?: 0L
                val contiguous = TorrentPieceScheduler.countContiguousAvailableBytes(
                    fileOffsetBytes = media.fileOffsetBytes,
                    fileSizeBytes = media.fileSizeBytes,
                    fromBytePosition = readAnchor,
                    pieceLength = media.pieceLength,
                    totalTorrentPieces = media.totalTorrentPieces,
                    havePiece = { p -> runCatching { handle.havePiece(p) }.getOrDefault(false) }
                )
                val fileRange = media.firstFilePiece..media.lastFilePiece
                val availableCount = countPiecesInRange(fileRange) { p ->
                    runCatching { handle.havePiece(p) }.getOrDefault(false)
                }
                val fileDl = runCatching { handle.fileProgress().getOrNull(media.fileIndex) }.getOrNull() ?: contiguous
                val dlRate = st.downloadRate().toLong()
                val estBufMs = TorrentPieceScheduler.estimateBufferedDurationMs(contiguous, media.fileSizeBytes, knownDurationMs)

                _telemetry.value = _telemetry.value.copy(
                    playbackSessionId = media.playbackSessionId,
                    infoHash = media.infoHash,
                    phase = if (st.numPeers() == 0 && dlRate == 0L && availableCount < fileRange.count()) TorrentPrepPhase.STALLED else TorrentPrepPhase.STREAMING,
                    phaseMessage = if (st.numPeers() == 0 && dlRate == 0L && availableCount < fileRange.count()) "Searching for peers..." else "Streaming P2P",
                    reportedSeeders = reportedSeeders,
                    connectedPeers = st.numPeers(),
                    connectedSeeders = st.numSeeds(),
                    listPeers = st.listPeers(),
                    listSeeders = st.listSeeds(),
                    dhtNodes = sessionManager?.dhtNodes() ?: 0L,
                    downloadRateBytesPerSec = dlRate,
                    uploadRateBytesPerSec = st.uploadRate().toLong(),
                    selectedFileIndex = media.fileIndex,
                    selectedFileName = media.fileName,
                    selectedFileSizeBytes = media.fileSizeBytes,
                    fileDownloadedBytes = fileDl,
                    contiguousHeadBytes = contiguous,
                    estimatedBufferedDurationMs = estBufMs,
                    availablePieceCount = availableCount,
                    totalFilePieces = (fileRange.last - fileRange.first + 1),
                    trackerStatus = formatTrackerStatus(st, trackerErrorsByHash[media.infoHash]),
                    isPrivateTorrent = media.isPrivateTorrent,
                    localStreamUrl = media.localHttpUrl,
                    magnetUri = media.magnetUri
                )
                delay(900L)
            }
        }
    }

    /**
     * Prioritizes pieces around [byteOffset] whenever ExoPlayer starts or seeks
     * (including EOF container seeks for MP4 `moov` or MKV `Cues`), updating deadlines.
     */
    fun notifyReadOrSeek(playbackSessionId: Long, byteOffset: Long) {
        val media = activeMedia ?: return
        if (playbackSessionId != activeStreamingSessionId || media.playbackSessionId != playbackSessionId) return
        val handle = activeStreamingHandle ?: return

        val prev = lastPriorityReadOffset.get()
        // Avoid spamming native piece deadline calls on small sequential reads inside the same piece
        val delta = kotlin.math.abs(byteOffset - prev)
        if (prev >= 0L && delta < (media.pieceLength / 2).coerceAtLeast(131_072)) return
        lastPriorityReadOffset.set(byteOffset)

        val dlRate = runCatching { handle.status().downloadRate().toLong() }.getOrDefault(0L)
        val pieces = TorrentPieceScheduler.computeAdaptiveReadAheadPieces(
            fileOffsetBytes = media.fileOffsetBytes,
            fileSizeBytes = media.fileSizeBytes,
            bytePositionInFile = byteOffset,
            pieceLength = media.pieceLength,
            totalTorrentPieces = media.totalTorrentPieces,
            downloadSpeedBytesPerSec = dlRate
        )
        runCatching {
            pieces.forEachIndexed { idx, p ->
                if (!handle.havePiece(p)) {
                    val prio = if (idx < 4) Priority.TOP_PRIORITY else Priority.SIX
                    handle.piecePriority(p, prio)
                    handle.setPieceDeadline(p, (idx * 75).coerceAtMost(3000), TorrentHandle.ALERT_WHEN_AVAILABLE)
                }
            }
        }
        if (delta > media.pieceLength * 4L) {
            NoirLogger.d(NoirLogger.TAG_PIECES, "Seek reprioritized offset=$byteOffset pieces=${pieces.firstOrNull()}..${pieces.lastOrNull()}")
        }
    }

    /**
     * Blocking random-access read into [media] waiting cleanly on `pieceCondition` until
     * the requested torrent piece verifies on disk or timeout / cancellation occurs.
     * Never reads unverified zeroed holes and never returns 0 premature EOF.
     */
    @Throws(IOException::class)
    fun readBlocking(
        media: ActiveTorrentMedia,
        bytePositionInFile: Long,
        buffer: ByteArray,
        offset: Int,
        length: Int,
        waitTimeoutMs: Long = 18_000L
    ): Int {
        if (length <= 0) return 0
        if (bytePositionInFile >= media.fileSizeBytes) return -1
        if (activeStreamingSessionId != media.playbackSessionId) {
            throw IOException("Torrent playback session closed or superseded")
        }

        notifyReadOrSeek(media.playbackSessionId, bytePositionInFile)

        val handle = activeStreamingHandle ?: throw IOException("Torrent engine handle unavailable")
        val targetPiece = TorrentPieceScheduler.byteToPieceIndex(
            fileOffsetBytes = media.fileOffsetBytes,
            bytePositionInFile = bytePositionInFile,
            pieceLength = media.pieceLength,
            totalTorrentPieces = media.totalTorrentPieces
        )

        val deadlineMs = System.currentTimeMillis() + waitTimeoutMs
        while (!runCatching { handle.havePiece(targetPiece) }.getOrDefault(false)) {
            if (activeStreamingSessionId != media.playbackSessionId) {
                throw IOException("Torrent read cancelled")
            }
            val nativeErr = torrentErrorsByHash[media.infoHash]
            if (!nativeErr.isNullOrBlank()) {
                throw IOException("Torrent error: $nativeErr")
            }
            if (System.currentTimeMillis() >= deadlineMs) {
                throw IOException("Torrent data unavailable at requested position ($bytePositionInFile / piece $targetPiece)")
            }
            // Ensure requested piece stays top priority with zero deadline
            runCatching {
                handle.piecePriority(targetPiece, Priority.TOP_PRIORITY)
                handle.setPieceDeadline(targetPiece, 0, TorrentHandle.ALERT_WHEN_AVAILABLE)
            }
            pieceLock.withLock {
                if (activeStreamingSessionId == media.playbackSessionId &&
                    !runCatching { handle.havePiece(targetPiece) }.getOrDefault(false)
                ) {
                    pieceCondition.await(150, TimeUnit.MILLISECONDS)
                }
            }
        }

        // Wait briefly for backing file creation if piece just flushed to disk
        if (!media.backingFile.exists()) {
            var checks = 0
            while (!media.backingFile.exists() && checks < 20 && activeStreamingSessionId == media.playbackSessionId) {
                Thread.sleep(25)
                checks++
            }
        }
        if (!media.backingFile.exists()) {
            throw IOException("Torrent cache file unavailable on disk: ${media.backingFile.name}")
        }

        val pieceEndInFile = ((targetPiece.toLong() + 1L) * media.pieceLength.toLong()) - media.fileOffsetBytes
        val maxContiguousFromPos = minOf(
            length.toLong(),
            media.fileSizeBytes - bytePositionInFile,
            (pieceEndInFile - bytePositionInFile).coerceAtLeast(1L)
        ).toInt()

        RandomAccessFile(media.backingFile, "r").use { raf ->
            raf.seek(bytePositionInFile)
            val bytesRead = raf.read(buffer, offset, maxContiguousFromPos)
            if (bytesRead <= 0) {
                throw IOException("Unexpected EOF reading verified piece $targetPiece at $bytePositionInFile")
            }
            return bytesRead
        }
    }

    /**
     * Stops only ephemeral streaming sessions while leaving explicitly user-protected
     * offline downloads running cleanly.
     */
    fun stopStreamingSession(exceptSessionId: Long? = null, clearCacheFiles: Boolean = false) {
        val currentId = activeStreamingSessionId
        if (exceptSessionId != null && currentId == exceptSessionId) return

        monitorJob?.cancel()
        monitorJob = null
        activeStreamingSessionId = 0L
        activeMedia = null

        val prevHandle = activeStreamingHandle
        val prevHash = activeStreamingHash
        activeStreamingHandle = null
        activeStreamingHash = null

        pieceLock.withLock { pieceCondition.signalAll() }

        if (prevHandle != null && prevHash != null && prevHash !in protectedDownloadHashes) {
            runCatching {
                sessionManager?.remove(prevHandle)
            }
            if (clearCacheFiles) {
                runCatching { File(torrentCacheRoot, prevHash).deleteRecursively() }
            }
            NoirLogger.i(NoirLogger.TAG_TORRENT_ENGINE, "Released previous torrent stream hash=$prevHash session=$currentId")
        }
        _telemetry.value = TorrentTelemetrySnapshot()
    }

    private suspend fun obtainOrAddTorrentHandle(
        sm: SessionManager,
        hashHex: String?,
        preloadedInfo: TorrentInfo?,
        magnetUri: String?,
        saveDir: File,
        flags: torrent_flags_t,
        trackers: List<String>,
        playbackSessionId: Long
    ): TorrentHandle {
        val sha1 = hashHex?.let { Sha1Hash.parseHex(it) }
        val existing = sha1?.let { runCatching { sm.find(it) }.getOrNull() }?.takeIf { it.isValid() }
        if (existing != null) {
            NoirLogger.i(NoirLogger.TAG_TORRENT_ENGINE, "Reusing existing valid TorrentHandle hash=$hashHex")
            trackers.forEach { tr -> runCatching { existing.addTracker(AnnounceEntry(tr)) } }
            return existing
        }

        val addKey = hashHex ?: preloadedInfo?.infoHash()?.toHex()?.lowercase(Locale.US) ?: ""
        val addDeferred = CompletableDeferred<TorrentHandle>()
        if (addKey.isNotEmpty()) addHandlesByHash[addKey] = addDeferred

        if (preloadedInfo != null) {
            val emptyPriority: Array<Priority>? = null
            sm.download(preloadedInfo, saveDir, null, emptyPriority, null, flags)
        } else if (!magnetUri.isNullOrBlank()) {
            sm.download(magnetUri, saveDir, flags)
        } else {
            error("No torrent metadata or magnet URI supplied")
        }

        val waitStart = System.currentTimeMillis()
        while (System.currentTimeMillis() - waitStart < 6_000L && activeStreamingSessionId == playbackSessionId) {
            if (addDeferred.isCompleted) {
                val h = addDeferred.await()
                trackers.forEach { tr -> runCatching { h.addTracker(AnnounceEntry(tr)) } }
                return h
            }
            if (sha1 != null) {
                val polled = runCatching { sm.find(sha1) }.getOrNull()?.takeIf { it.isValid() }
                if (polled != null) {
                    trackers.forEach { tr -> runCatching { polled.addTracker(AnnounceEntry(tr)) } }
                    return polled
                }
            }
            delay(80)
        }
        error("Timed out registering torrent handle in SessionManager")
    }

    private fun applyWindowPriorities(handle: TorrentHandle, headPieces: List<Int>, tailPieces: List<Int>) {
        runCatching {
            headPieces.forEachIndexed { idx, piece ->
                handle.piecePriority(piece, if (idx < 4) Priority.TOP_PRIORITY else Priority.SIX)
                handle.setPieceDeadline(piece, 80 + idx * 90, TorrentHandle.ALERT_WHEN_AVAILABLE)
            }
            tailPieces.forEachIndexed { idx, piece ->
                // Tail trailer pieces (MP4 moov at EOF / MKV Cues) prioritized aggressively for instant container open
                handle.piecePriority(piece, Priority.TOP_PRIORITY)
                handle.setPieceDeadline(piece, 120 + idx * 100, TorrentHandle.ALERT_WHEN_AVAILABLE)
            }
        }
    }

    private fun downloadTorrentBytes(url: String, headers: Map<String, String>): ByteArray? {
        return runCatching {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "NOIR-Android/1.0")
                .apply { headers.forEach { (k, v) -> header(k, v) } }
                .get()
                .build()
            okHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val stream = resp.body?.byteStream() ?: return null
                val bytes = stream.readBytes()
                if (bytes.size > 4 * 1024 * 1024) return null
                bytes
            }
        }.getOrNull()
    }

    private fun normalizeHashToHex40(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val bytes = TorrentHealthChecker.decodeInfoHash20(raw.trim()) ?: return null
        return bytes.joinToString("") { "%02x".format(it) }
    }

    private fun hasNetworkConnection(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return true
        val net = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(net) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun availableCacheBytes(): Long {
        return runCatching {
            val stat = StatFs(torrentCacheRoot.absolutePath)
            stat.availableBytes
        }.getOrDefault(1024L * 1024L * 1024L)
    }

    private fun evictOldCacheDirsIfNeeded(currentKeepHash: String) {
        runCatching {
            val dirs = torrentCacheRoot.listFiles()?.filter {
                it.isDirectory && it.name != currentKeepHash && it.name.lowercase(Locale.US) !in protectedDownloadHashes
            }.orEmpty()
            val sortedOldest = dirs.sortedBy { it.lastModified() }
            var totalSize = sortedOldest.sumOf { dirSize(it) }
            val maxCacheBytes = 1500L * 1024L * 1024L // 1.5 GB cap for temporary torrent streams
            for (dir in sortedOldest) {
                if (totalSize <= maxCacheBytes && availableCacheBytes() >= 256L * 1024L * 1024L) break
                val sz = dirSize(dir)
                if (dir.deleteRecursively()) {
                    totalSize -= sz
                }
            }
        }
    }

    private fun dirSize(dir: File): Long {
        return dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }

    private fun countPiecesInRange(range: IntRange, have: (Int) -> Boolean): Int {
        var count = 0
        for (p in range) {
            if (have(p)) count++
        }
        return count
    }

    private fun formatTrackerStatus(st: org.libtorrent4j.TorrentStatus?, err: String?): String {
        return when {
            st == null -> "Initializing"
            st.numSeeds() > 0 || st.numPeers() > 0 -> "Connected (${st.numSeeds()}S / ${st.numPeers()}P)"
            st.announcingToDht() -> "Querying DHT..."
            st.announcingToTrackers() -> "Contacting trackers..."
            !err.isNullOrBlank() -> err.take(64)
            else -> "Idle / Searching swarm"
        }
    }

    private fun updateTelemetry(
        playbackSessionId: Long,
        infoHash: String,
        phase: TorrentPrepPhase,
        phaseMessage: String,
        reportedSeeders: Int? = _telemetry.value.reportedSeeders,
        connectedPeers: Int = 0,
        connectedSeeders: Int = 0,
        listPeers: Int = 0,
        listSeeders: Int = 0,
        dhtNodes: Long = 0L,
        downloadRateBytesPerSec: Long = 0L,
        uploadRateBytesPerSec: Long = 0L,
        selectedFileIndex: Int = -1,
        selectedFileName: String? = null,
        selectedFileSizeBytes: Long = 0L,
        fileDownloadedBytes: Long = 0L,
        contiguousHeadBytes: Long = 0L,
        estimatedBufferedDurationMs: Long = 0L,
        availablePieceCount: Int = 0,
        totalFilePieces: Int = 0,
        trackerStatus: String = "Pending",
        isPrivateTorrent: Boolean = false,
        timedOutWaiting: Boolean = false,
        timeoutKind: String? = null,
        localStreamUrl: String? = null,
        magnetUri: String? = null
    ) {
        if (activeStreamingSessionId != playbackSessionId) return
        _telemetry.value = TorrentTelemetrySnapshot(
            playbackSessionId = playbackSessionId,
            infoHash = infoHash,
            phase = phase,
            phaseMessage = phaseMessage,
            reportedSeeders = reportedSeeders,
            connectedPeers = connectedPeers,
            connectedSeeders = connectedSeeders,
            listPeers = listPeers,
            listSeeders = listSeeders,
            dhtNodes = dhtNodes,
            downloadRateBytesPerSec = downloadRateBytesPerSec,
            uploadRateBytesPerSec = uploadRateBytesPerSec,
            selectedFileIndex = selectedFileIndex,
            selectedFileName = selectedFileName,
            selectedFileSizeBytes = selectedFileSizeBytes,
            fileDownloadedBytes = fileDownloadedBytes,
            contiguousHeadBytes = contiguousHeadBytes,
            estimatedBufferedDurationMs = estimatedBufferedDurationMs,
            availablePieceCount = availablePieceCount,
            totalFilePieces = totalFilePieces,
            trackerStatus = trackerStatus,
            isPrivateTorrent = isPrivateTorrent,
            timedOutWaiting = timedOutWaiting,
            timeoutKind = timeoutKind,
            localStreamUrl = localStreamUrl,
            magnetUri = magnetUri
        )
    }

    private fun publishFailure(
        playbackSessionId: Long,
        infoHash: String,
        code: TorrentErrorCode,
        message: String,
        technicalDetails: String?
    ) {
        if (activeStreamingSessionId != playbackSessionId) return
        NoirLogger.e(NoirLogger.TAG_PLAYBACK_ERROR, "Torrent failed [${code.name}] session=$playbackSessionId: $message")
        _telemetry.value = _telemetry.value.copy(
            playbackSessionId = playbackSessionId,
            infoHash = infoHash,
            phase = TorrentPrepPhase.FAILED,
            phaseMessage = code.title,
            errorCode = code,
            errorMessage = message,
            technicalDetails = technicalDetails
        )
    }

    private suspend fun coroutineContextIsActive(): Boolean = currentCoroutineContext().isActive
}

class TorrentSessionException(
    val code: TorrentErrorCode,
    override val message: String,
    cause: Throwable? = null
) : IOException(message, cause)
