// SPDX-License-Identifier: AGPL-3.0-or-later
package btm.m.auraplayer.together

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import btm.m.auraplayer.AuraViewModel
import btm.m.auraplayer.data.Song
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.io.PrintWriter
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.security.SecureRandom
import java.util.Base64
import java.util.Collections
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.abs

/**
 * 「一起听」v1：同一 Wi-Fi/热点下，房主通过 NSD 广播房间并开放本地 TCP 端口；
 * 成员自动发现房间、加入后跟随房主的当前歌曲、播放/暂停与进度。房主保持权威，
 * 成员端只做同步播放（不抢占控制权），适合离线/无后端的一起听场景。
 */
internal class TogetherListenManager(
    context: Context,
    private val model: AuraViewModel,
) {
    enum class Role { NONE, HOST, GUEST }
    enum class Mode { LAN, P2P }
    enum class P2PStage {
        IDLE,
        HOST_CREATING,
        HOST_WAITING_ANSWER,
        HOST_CONNECTING,
        GUEST_CREATING_ANSWER,
        GUEST_ANSWER_READY,
        CONNECTED,
        FAILED,
    }

    /** 播放页状态胶囊；HIDDEN 时不显示，其余状态供胶囊文案与点击展开弹窗使用。 */
    enum class CapsuleState { HIDDEN, WAITING_ANSWER, CONNECTING, LISTENING }

    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val executor = Executors.newCachedThreadPool { runnable ->
        Thread(runnable, "aura-together").apply { isDaemon = true }
    }
    private val p2pExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "aura-together-p2p").apply { isDaemon = true }
    }
    private val p2pLock = Any()
    /** 当前仅用于朋友端应答会话或房主端“正在邀请的新朋友”单个待应答会话。 */
    private var p2pSession: TogetherWebRtcSession? = null
    /** 跨网房主已直连的朋友会话（最多 4 位）；未连接的待应答邀请只占上面的 p2pSession。 */
    private val hostGuests = LinkedHashMap<String, HostGuest>()
    private val guestControlGuards = HashMap<String, GuestControlGuard>()
    private val localQueueAddedBy = HashMap<String, String>()
    /** 本次一起听的存档数据：成员按出现顺序累计，歌曲先记播放顺序，再补未播放的队列曲目。 */
    private val archiveMembers = LinkedHashMap<String, TogetherArchiveMember>()
    private val archiveSongs = LinkedHashMap<String, TogetherArchiveSong>()
    private val archivePlayedKeys = LinkedHashSet<String>()
    private var archiveStartedAtWallMs = 0L
    private var archiveStartedAtUptimeMs = 0L
    private var archiveLastCurrentKey: String? = null
    private var guestLastQueueRequestAtUptime = 0L
    private val pendingGuestControls = LinkedHashMap<String, String>()
    private var p2pRoomCode = ""
    private var p2pPairToken = ""
    @Volatile
    private var pendingInviteId = ""
    private var pendingGuestName = "朋友"
    private val secureRandom = SecureRandom()
    private val sessionToken = AtomicLong(0L)
    private val scanToken = AtomicLong(0L)
    private val hostRunning = AtomicBoolean(false)
    private val guestRunning = AtomicBoolean(false)

    var role by mutableStateOf(Role.NONE)
        private set
    var mode by mutableStateOf(Mode.LAN)
        private set
    var p2pStage by mutableStateOf(P2PStage.IDLE)
        private set
    /** 房主端当前“新朋友邀请”的进度；已有朋友在线时新增邀请不会影响整体 p2pStage=CONNECTED。 */
    var p2pPendingStage by mutableStateOf(P2PStage.IDLE)
        private set
    var p2pGuestCount by mutableIntStateOf(0)
        private set
    var p2pLocalSignal by mutableStateOf("")
        private set
    /** 当前待应答邀请的过期时刻（uptimeMillis）；0 表示当前没有待应答邀请。 */
    var inviteExpiresAtUptime by mutableLongStateOf(0L)
        private set
    var connected by mutableStateOf(false)
        private set
    var scanning by mutableStateOf(false)
        private set
    var roomCode by mutableStateOf("")
        private set
    var hostName by mutableStateOf("")
        private set
    var members by mutableStateOf<List<TogetherMember>>(emptyList())
        private set
    var discovered by mutableStateOf<List<TogetherRoom>>(emptyList())
        private set
    var statusMessage by mutableStateOf("")
        private set
    var remoteSongTitle by mutableStateOf("")
        private set
    var remotePlaying by mutableStateOf(false)
        private set
    /** 房间是否处于暂停态：房主或朋友端均用于成员面板的房主状态标签。 */
    val roomPaused: Boolean
        get() = when (role) {
            Role.HOST -> model.current != null && !model.playbackRequested
            Role.GUEST -> connected && (remoteSongTitle.isNotBlank() || remoteLocalOnly) && !remotePlaying
            else -> false
        }
    var remoteLocalOnly by mutableStateOf(false)
        private set

    /** 只要房间已创建、正在连接或已连上，播放页胶囊都要持续显示。 */
    val capsuleState: CapsuleState
        get() = when (role) {
            Role.NONE -> CapsuleState.HIDDEN
            Role.HOST -> if (mode == Mode.P2P) {
                when (p2pStage) {
                    P2PStage.HOST_WAITING_ANSWER -> CapsuleState.WAITING_ANSWER
                    P2PStage.HOST_CONNECTING -> CapsuleState.CONNECTING
                    P2PStage.CONNECTED -> CapsuleState.LISTENING
                    else -> CapsuleState.HIDDEN
                }
            } else {
                if (roomCode.isNotBlank()) CapsuleState.LISTENING else CapsuleState.HIDDEN
            }
            Role.GUEST -> if (mode == Mode.P2P) {
                when (p2pStage) {
                    P2PStage.GUEST_CREATING_ANSWER,
                    P2PStage.GUEST_ANSWER_READY -> CapsuleState.CONNECTING
                    P2PStage.CONNECTED -> CapsuleState.LISTENING
                    else -> CapsuleState.HIDDEN
                }
            } else {
                when {
                    connected -> CapsuleState.LISTENING
                    statusMessage.startsWith("正在连接") -> CapsuleState.CONNECTING
                    else -> CapsuleState.HIDDEN
                }
            }
        }

    val menuSummary: String
        get() = when {
            role == Role.HOST && mode == Mode.P2P -> when {
                connected -> "跨网直连 · 已连接 ${p2pGuestCount.coerceAtLeast(1)} 位朋友"
                p2pStage == P2PStage.HOST_CREATING -> "正在生成跨网邀请…"
                p2pStage == P2PStage.HOST_WAITING_ANSWER -> "跨网直连 · 等待朋友发回应答"
                p2pStage == P2PStage.HOST_CONNECTING -> "跨网直连 · 正在连接…"
                p2pStage == P2PStage.FAILED -> "跨网直连 · 连接未建立"
                else -> "跨网直连 · 房号 $roomCode"
            }
            role == Role.GUEST && mode == Mode.P2P -> when {
                connected -> "已加入 ${hostName.ifBlank { "朋友" }} 的跨网房间"
                p2pStage == P2PStage.GUEST_CREATING_ANSWER -> "正在生成跨网应答…"
                p2pStage == P2PStage.GUEST_ANSWER_READY -> "跨网应答已生成，等待房主确认"
                p2pStage == P2PStage.FAILED -> "跨网直连 · 连接失败"
                else -> "正在处理跨网邀请…"
            }
            role == Role.HOST -> roomCode.takeIf { it.isNotBlank() }?.let { "正在主持 · 房号 $it" } ?: "正在创建房间…"
            role == Role.GUEST && connected -> "已加入 ${hostName.ifBlank { "朋友" }} 的房间"
            role == Role.GUEST -> "正在连接房间…"
            else -> "和同一 Wi-Fi 或跨网的朋友同步播放"
        }

    private data class ClientConn(
        val socket: Socket,
        val writer: PrintWriter,
        val name: String,
    ) {
        @Synchronized
        fun send(line: String) {
            runCatching { writer.println(line) }
        }

        fun close() {
            runCatching { socket.close() }
        }
    }

    private data class HostGuest(
        val id: String,
        val token: String,
        var name: String,
        val session: TogetherWebRtcSession,
        @Volatile var buffering: Boolean = false,
    )

    private class GuestControlGuard {
        val times = ArrayDeque<Long>()
        val songRequestTimes = ArrayDeque<Long>()
        val ackCache = LinkedHashMap<String, String>()
    }

    private val clients = ConcurrentHashMap<String, ClientConn>()
    private val resolveQueue = ArrayDeque<NsdServiceInfo>()
    private val resolveLock = Any()
    private var resolving = false
    private var serverSocket: ServerSocket? = null
    private var guestSocket: Socket? = null
    private var nsdManager: NsdManager? = null
    private var registrationListener: NsdManager.RegistrationListener? = null
    private var registrationInfo: NsdServiceInfo? = null
    private var discoveryListener: NsdManager.DiscoveryListener? = null
    private var hostLoopJob: Job? = null
    private var latestSnapshotLine: String = ""
    private var guestLastSongKey: String? = null
    private var guestNewSongAtUptime: Long = 0L
    private var guestLastCalibrationAtUptime: Long = 0L
    private var guestPendingPlayingTarget: Boolean? = null
    private var guestPendingPlayingAtUptime: Long = 0L
    private var guestRemoteQueue: List<TogetherSongDto> = emptyList()
    private var guestQueueSyncId: String = ""
    private var guestQueueSyncTotal: Int = 0
    private var guestQueueSyncCount: Int = 0
    private var guestQueueSyncParts: Array<String?> = arrayOfNulls(TOGETHER_MAX_QUEUE_CHUNKS)
    private var lastPublishedQueueKeys: List<String>? = null
    private var hostQueueSyncSeq: Long = 0L
    private var hostPublishedQueueId: String = ""
    private var hostPublishedQueueSongs: List<TogetherSongDto> = emptyList()
    private var hasPublishedQueue = false
    private var guestLatencyMs: Long = 0L
    private var guestPingJob: Job? = null
    private var guestLastReportedBuffering: Boolean? = null
    private var lastHostSnapshotAtUptime: Long = 0L
    private var hostSnapshotScheduled = false
    private var pendingLanJoinCode: String? = null
    var lanRoomQrText by mutableStateOf(""); private set
    private var closed = false

    private fun selfName(): String = sanitizeTogetherName(Build.MODEL.orEmpty(), "Alive 用户")

    /** 房主同步给朋友的歌曲列表窗口：只保留在线歌曲，超长队列以当前曲为中心截取上限条数。 */
    private fun hostQueueSongsForSync(): List<Song> {
        val online = model.queue.filter { it.cloud }
        if (online.size <= TOGETHER_MAX_QUEUE_SONGS) return online
        val currentKey = model.current?.key
        val currentIndex = online.indexOfFirst { it.key == currentKey }
        val start = if (currentIndex < 0) 0 else (currentIndex - TOGETHER_MAX_QUEUE_SONGS / 2)
            .coerceIn(0, online.size - TOGETHER_MAX_QUEUE_SONGS)
        return online.subList(start, start + TOGETHER_MAX_QUEUE_SONGS)
    }

    private fun resetGuestSyncState() {
        guestLastQueueRequestAtUptime = 0L
        guestPingJob?.cancel()
        guestPingJob = null
        guestLatencyMs = 0L
        guestLastReportedBuffering = null
        guestRemoteQueue = emptyList()
        guestQueueSyncId = ""
        guestQueueSyncTotal = 0
        guestQueueSyncCount = 0
        guestQueueSyncParts = arrayOfNulls(TOGETHER_MAX_QUEUE_CHUNKS)
        guestPendingPlayingTarget = null
        guestPendingPlayingAtUptime = 0L
        guestLastCalibrationAtUptime = 0L
        model.exitTogetherGuestSync()
    }

    private fun resetHostQueuePublishState() {
        lastPublishedQueueKeys = null
        hostPublishedQueueId = ""
        hostPublishedQueueSongs = emptyList()
        hasPublishedQueue = false
    }

    private fun beginArchiveSession() {
        archiveMembers.clear()
        archiveSongs.clear()
        archivePlayedKeys.clear()
        archiveStartedAtWallMs = System.currentTimeMillis()
        archiveStartedAtUptimeMs = SystemClock.elapsedRealtime()
        archiveLastCurrentKey = null
    }

    private fun rememberArchiveMembers(list: List<TogetherMember>) {
        list.forEach { member ->
            val cleanName = sanitizeTogetherName(member.name, if (member.isHost) "房主" else "朋友")
            if (member.isHost) {
                // 房主名称可能在连接后由兜底值更新为设备名，始终保留最新名字。
                val entry = TogetherArchiveMember(cleanName, isHost = true)
                if (archiveMembers["host"] != entry) archiveMembers["host"] = entry
            } else if (cleanName != "朋友") {
                // 跨网握手前会暂时写入占位的「朋友」，等真实设备名到达后再计入存档，避免重复成员。
                archiveMembers.putIfAbsent("guest:$cleanName", TogetherArchiveMember(cleanName, isHost = false))
            }
        }
    }

    private fun rememberArchiveSong(song: Song, addedBy: String = "") {
        if (!song.cloud) return
        val cleanTitle = song.title.trim().take(80).ifBlank { "未知歌曲" }
        val cleanArtist = song.artist.trim().take(60).ifBlank { "未知歌手" }
        val cleanAddedBy = addedBy.trim().takeIf { it.isNotEmpty() }
            ?.let { sanitizeTogetherName(it, "朋友") }
            .orEmpty()
        val key = song.key
        val existing = archiveSongs[key]
        if (existing == null) {
            archiveSongs[key] = TogetherArchiveSong(
                key = key,
                title = cleanTitle,
                artist = cleanArtist,
                artwork = song.artwork.trim(),
                addedBy = cleanAddedBy,
            )
        } else if (existing.addedBy.isBlank() && cleanAddedBy.isNotBlank()) {
            archiveSongs[key] = existing.copy(addedBy = cleanAddedBy)
        }
    }

    private fun rememberArchivePlayed(song: Song, addedBy: String = "") {
        rememberArchiveSong(song, addedBy)
        if (archiveSongs.containsKey(song.key)) archivePlayedKeys.add(song.key)
    }

    /**
     * 在 [stopSession] 之前调用，生成只包含展示信息的本次一起听存档。
     * 房主从未真的有朋友连上时返回 null（不打扰单人空房间）；房间码/连接码不会被写入。
     */
    fun createArchive(): TogetherArchive? {
        if (role != Role.HOST || archiveStartedAtWallMs <= 0L) return null
        rememberArchiveMembers(members)
        model.current?.takeIf { it.cloud }?.let { current ->
            rememberArchivePlayed(current, localQueueAddedBy[current.key].orEmpty())
        }
        model.queue.forEach { song ->
            if (song.cloud) rememberArchiveSong(song, localQueueAddedBy[song.key].orEmpty())
        }
        // 极端情况下朋友端始终没有上报可用名称：用当前成员里的兜底名补一位，避免把有效房间判成单人房。
        if (archiveMembers.keys.none { it.startsWith("guest:") }) {
            members.firstOrNull { !it.isHost }?.let { guest ->
                val cleanName = sanitizeTogetherName(guest.name, "朋友")
                archiveMembers["guest:$cleanName"] = TogetherArchiveMember(cleanName, isHost = false)
            }
        }
        val people = archiveMembers.values.toList()
        if (people.size < 2) return null
        val played = archivePlayedKeys.mapNotNull { archiveSongs[it] }
        val remaining = archiveSongs.values.filter { it.key !in archivePlayedKeys }
        val orderedSongs = played + remaining
        val endedAt = System.currentTimeMillis()
        val durationMs = (SystemClock.elapsedRealtime() - archiveStartedAtUptimeMs).coerceAtLeast(0L)
        return TogetherArchive(
            mode = mode,
            startedAtWallMs = archiveStartedAtWallMs,
            endedAtWallMs = endedAt,
            durationMs = durationMs,
            hostName = hostName.ifBlank { "房主" },
            members = people,
            songs = orderedSongs.take(48),
            totalSongCount = orderedSongs.size,
        )
    }

    private fun handleGuestQueueSync(chunk: TogetherQueueSyncChunk) {
        if (chunk.queueId != guestQueueSyncId || chunk.total != guestQueueSyncTotal) {
            guestQueueSyncId = chunk.queueId
            guestQueueSyncTotal = chunk.total
            guestQueueSyncCount = 0
            guestQueueSyncParts = arrayOfNulls(TOGETHER_MAX_QUEUE_CHUNKS)
        }
        if (chunk.chunk !in 0 until guestQueueSyncTotal) return
        if (guestQueueSyncParts[chunk.chunk] == null) guestQueueSyncCount++
        guestQueueSyncParts[chunk.chunk] = chunk.data
        if (guestQueueSyncCount < guestQueueSyncTotal) return
        val encoded = buildString {
            for (i in 0 until guestQueueSyncTotal) {
                val part = guestQueueSyncParts.getOrNull(i) ?: return
                append(part)
            }
        }
        val decoded = decodeTogetherQueueSyncPayload(encoded) ?: run {
            guestQueueSyncId = ""
            guestQueueSyncParts = arrayOfNulls(TOGETHER_MAX_QUEUE_CHUNKS)
            guestQueueSyncCount = 0
            return
        }
        guestRemoteQueue = decoded
        publishGuestRemoteQueue()
    }

    private fun handleGuestQueueDelta(delta: TogetherQueueDelta) {
        if (guestQueueSyncId.isEmpty() || delta.queueId != guestQueueSyncId) return
        val applied = applyTogetherQueueDelta(guestRemoteQueue, delta) ?: run {
            // 差量基准不一致时丢弃当前列表，等待房主下一份整包队列重新建立基准。
            guestRemoteQueue = emptyList()
            guestQueueSyncId = ""
            publishGuestRemoteQueue()
            return
        }
        guestRemoteQueue = applied
        publishGuestRemoteQueue()
    }

    private fun publishGuestRemoteQueue() {
        val currentKey = guestLastSongKey ?: model.current?.key
        model.updateTogetherRemoteQueue(guestRemoteQueue.map { it.toSong() }, currentKey)
        val addedBy = buildMap {
            guestRemoteQueue.forEach { dto ->
                if (dto.addedBy.isNotBlank()) put(dto.toSong().key, dto.addedBy)
            }
        }
        model.updateTogetherQueueAddedBy(addedBy)
    }

    private fun buildHostQueueSyncLines(songs: List<TogetherSongDto>): List<String> {
        if (songs.isEmpty()) {
            if (hasPublishedQueue && hostPublishedQueueId.isNotBlank() && hostPublishedQueueSongs.isNotEmpty()) {
                val delta = TogetherQueueDelta(
                    queueId = hostPublishedQueueId,
                    ops = listOf(TogetherQueueOp.Remove(0, hostPublishedQueueSongs.size)),
                )
                hostPublishedQueueSongs = emptyList()
                return listOf(delta.toJson().toString())
            }
            hostPublishedQueueSongs = emptyList()
            hostPublishedQueueId = ""
            hasPublishedQueue = false
            return emptyList()
        }
        if (hasPublishedQueue && hostPublishedQueueId.isNotBlank()) {
            val ops = planTogetherQueueDelta(hostPublishedQueueSongs, songs)
            if (ops != null) {
                if (ops.isEmpty()) return emptyList()
                val deltaLine = TogetherQueueDelta(hostPublishedQueueId, ops).toJson().toString()
                // 单条差量过长时回退整包分片，避免超出 DataChannel 单条消息上限。
                if (deltaLine.length <= 6_000) {
                    hostPublishedQueueSongs = songs
                    return listOf(deltaLine)
                }
            }
        }
        val queueId = "${sessionToken.get().toString(36)}-${++hostQueueSyncSeq}"
        hostPublishedQueueId = queueId
        hostPublishedQueueSongs = songs
        hasPublishedQueue = true
        return encodeTogetherQueueSyncChunks(queueId, songs)
    }

    private fun newPairToken(): String {
        val bytes = ByteArray(16)
        secureRandom.nextBytes(bytes)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    }

    private fun postMain(block: () -> Unit) {
        if (closed) return
        mainHandler.post { if (!closed) block() }
    }

    /**
     * 把关闭 socket / 反注册 NSD 等可能走系统 Binder 的清理动作放到后台线程，避免点「结束一起听」时卡 UI。
     */
    private fun postBackground(block: () -> Unit) {
        val task = Runnable { runCatching(block) }
        if (runCatching { executor.execute(task) }.isFailure) {
            runCatching {
                Thread(task, "aura-together-cleanup").apply { isDaemon = true }.start()
            }
        }
    }

    fun startHost() {
        if (role != Role.NONE) return
        stopScan()
        val token = sessionToken.incrementAndGet()
        cleanupP2P()
        mode = Mode.LAN
        p2pStage = P2PStage.IDLE
        p2pLocalSignal = ""
        p2pPairToken = ""
        beginArchiveSession()
        role = Role.HOST
        connected = false
        roomCode = ""
        hostName = selfName()
        members = listOf(TogetherMember(TOGETHER_HOST_ID, hostName, isHost = true))
        rememberArchiveMembers(members)
        discovered = emptyList()
        statusMessage = "正在创建房间…"
        remoteSongTitle = ""
        localQueueAddedBy.clear()
        model.updateTogetherQueueAddedBy(emptyMap())
        resetHostQueuePublishState()
        resetGuestSyncState()
        hostRunning.set(true)

        executor.execute {
            try {
                val server = ServerSocket()
                server.reuseAddress = true
                server.bind(InetSocketAddress(0))
                serverSocket = server
                postMain {
                    if (token != sessionToken.get() || role != Role.HOST) return@postMain
                    roomCode = newRoomCode()
                    connected = true
                    statusMessage = ""
                    lanRoomQrText = localLanIpv4()?.let { ip ->
                        encodeTogetherLanRoom(roomCode, ip, server.localPort, hostName)
                    }.orEmpty()
                    registerNsd(roomCode, server.localPort)
                    startHostLoop(token)
                }
                while (hostRunning.get() && token == sessionToken.get() && !server.isClosed) {
                    val client = try {
                        server.accept()
                    } catch (e: Exception) {
                        Log.w("AuraTogether", "host accept stopped: ${e.message}")
                        break
                    }
                    acceptClient(client, token)
                }
            } catch (e: Exception) {
                Log.w("AuraTogether", "startHost failed", e)
                postMain {
                    if (token != sessionToken.get() || role != Role.HOST) return@postMain
                    statusMessage = "创建房间失败：${e.message ?: "请检查网络/本地网络权限"}"
                    cleanupHost()
                }
            }
        }
    }

    private fun newRoomCode(): String = (100000 + (System.nanoTime() % 900000 + 900000) % 900000).toString()

    private fun hostHeartbeatDelayMs(): Long {
        val hasLanClients = clients.isNotEmpty()
        val hasP2PGuests = synchronized(p2pLock) { hostGuests.isNotEmpty() }
        if (!hasLanClients && !hasP2PGuests) return 1_500L
        if (!model.playbackRequested) return 1_400L
        if (model.buffering) return 900L
        return 700L
    }

    private fun startHostLoop(token: Long) {
        hostLoopJob?.cancel()
        hostLoopJob = scope.launch {
            while (isActive && token == sessionToken.get() && hostRunning.get()) {
                postMain {
                    if (token == sessionToken.get() && role == Role.HOST) publishHostSnapshot()
                }
                delay(hostHeartbeatDelayMs())
            }
        }
    }

    /** 播放状态变化时由 ViewModel 触发，立即广播；80ms 内合并高频事件，心跳只负责兜底漂移校准。 */
    fun notifyHostStateChanged() {
        if (role != Role.HOST) return
        val token = sessionToken.get()
        if (Looper.myLooper() == Looper.getMainLooper()) {
            scheduleImmediateHostSnapshot(token)
        } else {
            postMain { scheduleImmediateHostSnapshot(token) }
        }
    }

    private fun scheduleImmediateHostSnapshot(token: Long) {
        if (role != Role.HOST || token != sessionToken.get()) return
        val now = SystemClock.uptimeMillis()
        val elapsed = now - lastHostSnapshotAtUptime
        if (elapsed >= 80L) {
            lastHostSnapshotAtUptime = now
            publishHostSnapshot()
            return
        }
        if (hostSnapshotScheduled) return
        hostSnapshotScheduled = true
        mainHandler.postDelayed({
            hostSnapshotScheduled = false
            if (!closed && role == Role.HOST && token == sessionToken.get()) {
                lastHostSnapshotAtUptime = SystemClock.uptimeMillis()
                publishHostSnapshot()
            }
        }, (80L - elapsed).coerceAtLeast(1L))
    }

    private fun acceptClient(socket: Socket, token: Long) {
        executor.execute {
            val clientId = UUID.randomUUID().toString().take(8)
            var name = "朋友"
            var registered = false
            var conn: ClientConn? = null
            try {
                val reader = BufferedReader(InputStreamReader(socket.getInputStream(), Charsets.UTF_8))
                val writer = PrintWriter(OutputStreamWriter(socket.getOutputStream(), Charsets.UTF_8), true)
                while (hostRunning.get() && token == sessionToken.get()) {
                    val line = reader.readLine() ?: break
                    if (line.length > 16_384) continue
                    val json = runCatching { JSONObject(line) }.getOrNull() ?: continue
                    if (json.optString("type") == "hello") {
                        name = sanitizeTogetherName(json.optString("name"), "朋友")
                        val built = ClientConn(socket, writer, name)
                        conn = built
                        clients[clientId] = built
                        registered = true
                        postMain {
                            if (token == sessionToken.get() && role == Role.HOST) {
                                refreshMembers()
                                publishHostSnapshot()
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                Log.d("AuraTogether", "client $name disconnected: ${e.message}")
            } finally {
                clients.remove(clientId)
                conn?.close() ?: runCatching { socket.close() }
                if (registered) {
                    postMain {
                        if (token == sessionToken.get() && role == Role.HOST) refreshMembers()
                    }
                }
            }
        }
    }

    private fun refreshMembers() {
        val list = ArrayList<TogetherMember>()
        list.add(TogetherMember(TOGETHER_HOST_ID, hostName.ifBlank { selfName() }, isHost = true))
        clients.values.sortedBy { it.name }.forEachIndexed { index, conn ->
            list.add(TogetherMember("guest$index", sanitizeTogetherName(conn.name, "朋友"), isHost = false))
        }
        members = list
        rememberArchiveMembers(list)
    }

    private fun publishHostSnapshot() {
        if (role != Role.HOST) return
        lastHostSnapshotAtUptime = SystemClock.uptimeMillis()
        val current = model.current
        val onlineSong = current?.takeIf { it.cloud }
        rememberArchiveMembers(members)
        if (onlineSong != null) {
            val addedBy = localQueueAddedBy[onlineSong.key].orEmpty()
            if (archiveLastCurrentKey != onlineSong.key) {
                archiveLastCurrentKey = onlineSong.key
                rememberArchivePlayed(onlineSong, addedBy)
            } else if (addedBy.isNotBlank()) {
                rememberArchiveSong(onlineSong, addedBy)
            }
        }
        model.queue.forEach { song ->
            if (song.cloud) rememberArchiveSong(song, localQueueAddedBy[song.key].orEmpty())
        }
        val dto = onlineSong?.let(TogetherSongDto::fromSong)
        val localOnly = current != null && !current.cloud
        val pos = if (dto != null) {
            val base = model.position.coerceAtLeast(0L)
            val delta = if (model.playbackRequested) {
                (SystemClock.uptimeMillis() - model.positionSampledAtUptime).coerceIn(0L, 1_500L)
            } else 0L
            base + delta
        } else 0L
        val snapshot = TogetherSnapshot(
            song = dto,
            positionMs = pos,
            playing = model.playbackRequested && dto != null,
            hostName = hostName.ifBlank { selfName() },
            members = members,
            localOnly = localOnly,
        )
        remotePlaying = snapshot.playing
        val queueKeySet = model.queue.mapTo(HashSet()) { it.key }
        if (localQueueAddedBy.keys.retainAll(queueKeySet)) {
            model.updateTogetherQueueAddedBy(localQueueAddedBy.toMap())
        }
        latestSnapshotLine = snapshot.toJson().toString()
        val line = latestSnapshotLine
        if (clients.isNotEmpty()) {
            executor.execute {
                clients.values.forEach { conn -> conn.send(line) }
            }
        }
        if (role == Role.HOST && mode == Mode.P2P) {
            val sessions = synchronized(p2pLock) { hostGuests.values.map { it.session } }
            if (sessions.isNotEmpty()) {
                val queueSongs = hostQueueSongsForSync()
                val queueKeys = queueSongs.map { it.key }
                val queueLines: List<String> = if (queueKeys != lastPublishedQueueKeys) {
                    lastPublishedQueueKeys = queueKeys
                    buildHostQueueSyncLines(
                        queueSongs.map { song ->
                            TogetherSongDto.fromSong(song).copy(addedBy = localQueueAddedBy[song.key].orEmpty())
                        },
                    )
                } else emptyList()
                runCatching {
                    p2pExecutor.execute {
                        sessions.forEach { session ->
                            queueLines.forEach { queueLine -> runCatching { session.send(queueLine) } }
                            runCatching { session.send(line) }
                        }
                    }
                }
            }
        }
    }

    private fun refreshP2PHostMembers() {
        val guests = synchronized(p2pLock) { hostGuests.values.toList() }
        val list = ArrayList<TogetherMember>(1 + guests.size)
        list.add(TogetherMember(TOGETHER_HOST_ID, hostName.ifBlank { selfName() }, isHost = true))
        guests.forEach { guest ->
            list.add(
                TogetherMember(
                    id = guest.id,
                    name = sanitizeTogetherName(guest.name, "朋友"),
                    isHost = false,
                    buffering = guest.buffering,
                ),
            )
        }
        members = list
        rememberArchiveMembers(list)
        p2pGuestCount = guests.size
    }

    private fun registerNsd(code: String, port: Int) {
        val manager = appContext.getSystemService(Context.NSD_SERVICE) as? NsdManager
        if (manager == null) {
            statusMessage = "房间已创建，但设备不支持本地网络发现；请确认在同一 Wi-Fi"
            return
        }
        nsdManager = manager
        val info = NsdServiceInfo().apply {
            serviceName = togetherServiceName(code)
            serviceType = TOGETHER_NSD_TYPE
            this.port = port
            runCatching { setAttribute("host", hostName) }
        }
        val listener = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(serviceInfo: NsdServiceInfo) {
                registrationInfo = serviceInfo
            }

            override fun onRegistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
                Log.w("AuraTogether", "NSD register failed code=$errorCode")
                postMain {
                    if (role == Role.HOST) {
                        statusMessage = "房间已创建，但附近发现广播失败（$errorCode）；请检查本地网络权限"
                    }
                }
            }

            override fun onServiceUnregistered(serviceInfo: NsdServiceInfo) {}
            override fun onUnregistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {}
        }
        registrationListener = listener
        runCatching {
            manager.registerService(info, NsdManager.PROTOCOL_DNS_SD, listener)
        }.onFailure {
            statusMessage = "房间已创建，但附近发现广播失败：${it.message ?: "请检查本地网络权限"}"
        }
    }

    fun stopScan() {
        scanToken.incrementAndGet()
        scanning = false
        pendingLanJoinCode = null
        synchronized(resolveLock) {
            resolveQueue.clear()
            resolving = false
        }
        val manager = nsdManager
        val listener = discoveryListener
        discoveryListener = null
        if (manager != null && listener != null) {
            runCatching { manager.stopServiceDiscovery(listener) }
        }
        if (role == Role.NONE && statusMessage.startsWith("正在搜索")) statusMessage = ""
    }

    fun startScan() {
        if (role != Role.NONE) return
        stopScan()
        val manager = appContext.getSystemService(Context.NSD_SERVICE) as? NsdManager
        if (manager == null) {
            statusMessage = "设备不支持本地网络发现"
            return
        }
        nsdManager = manager
        val token = scanToken.incrementAndGet()
        discovered = emptyList()
        statusMessage = "正在搜索附近房间…"
        val listener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(regType: String) {}
            override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                if (token != scanToken.get()) return
                if (serviceInfo.serviceType != TOGETHER_NSD_TYPE) return
                if (togetherRoomCodeFromServiceName(serviceInfo.serviceName) == null) return
                enqueueResolve(serviceInfo, token)
            }

            override fun onServiceLost(serviceInfo: NsdServiceInfo) {
                val code = togetherRoomCodeFromServiceName(serviceInfo.serviceName) ?: return
                postMain {
                    if (token == scanToken.get() && scanning) {
                        discovered = discovered.filterNot { it.code == code }
                    }
                }
            }

            override fun onDiscoveryStopped(serviceType: String) {
                postMain {
                    if (token == scanToken.get()) {
                        scanning = false
                        if (role == Role.NONE && statusMessage.startsWith("正在搜索")) statusMessage = ""
                    }
                }
            }

            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                postMain {
                    if (token == scanToken.get()) {
                        scanning = false
                        statusMessage = "无法开始搜索（错误码 $errorCode），请检查附近设备/本地网络权限"
                    }
                }
            }

            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {}
        }
        discoveryListener = listener
        scanning = true
        runCatching {
            manager.discoverServices(TOGETHER_NSD_TYPE, NsdManager.PROTOCOL_DNS_SD, listener)
        }.onFailure {
            scanning = false
            statusMessage = "无法开始搜索：${it.message ?: "请检查本地网络权限"}"
        }
        mainHandler.postDelayed({
            if (token == scanToken.get() && scanning) {
                val pendingCode = pendingLanJoinCode
                stopScan()
                if (role == Role.NONE) {
                    statusMessage = if (pendingCode != null) {
                        "未找到房号 $pendingCode，请确认同一 Wi-Fi、改用房间二维码或让房主重新创建"
                    } else if (discovered.isEmpty()) {
                        "未发现附近房间，请确认双方连接同一 Wi-Fi / 热点"
                    } else ""
                }
            }
        }, 9_000L)
    }

    private fun enqueueResolve(serviceInfo: NsdServiceInfo, token: Long) {
        synchronized(resolveLock) {
            if (resolveQueue.none { it.serviceName == serviceInfo.serviceName }) resolveQueue.addLast(serviceInfo)
            if (!resolving) {
                resolving = true
                resolveNext()
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun resolveNext() {
        val manager = nsdManager
        if (manager == null) {
            synchronized(resolveLock) { resolving = false }
            return
        }
        val info = synchronized(resolveLock) {
            if (resolveQueue.isEmpty() || !scanning) {
                resolving = false
                return
            }
            resolveQueue.removeFirst()
        }
        val token = scanToken.get()
        try {
            manager.resolveService(info, object : NsdManager.ResolveListener {
                override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
                    finishResolve()
                }

                override fun onServiceResolved(resolved: NsdServiceInfo) {
                    val code = togetherRoomCodeFromServiceName(resolved.serviceName)
                    val host = resolved.host?.hostAddress
                    if (code != null && !host.isNullOrBlank() && resolved.port > 0) {
                        val hostLabel = runCatching {
                            resolved.attributes?.get("host")?.toString(Charsets.UTF_8)
                        }.getOrNull()?.takeIf { it.isNotBlank() }?.let { sanitizeTogetherName(it, "房主") } ?: "房主"
                        val room = TogetherRoom(code, hostLabel, host, resolved.port)
                        postMain {
                            if (token == scanToken.get() && scanning) {
                                if (pendingLanJoinCode == room.code) {
                                    pendingLanJoinCode = null
                                    join(room)
                                } else {
                                    discovered = (discovered.filterNot { it.code == room.code } + room)
                                        .sortedBy { it.code }
                                }
                            }
                        }
                    }
                    finishResolve()
                }
            })
        } catch (e: Exception) {
            finishResolve()
        }
    }

    private fun finishResolve() {
        synchronized(resolveLock) { resolving = false }
        resolveNext()
    }

    private fun localLanIpv4(): String? {
        var fallback: String? = null
        try {
            val interfaces = NetworkInterface.getNetworkInterfaces() ?: return null
            for (ni in Collections.list(interfaces)) {
                if (!ni.isUp || ni.isLoopback) continue
                for (address in Collections.list(ni.inetAddresses)) {
                    if (address.isLoopbackAddress || address !is Inet4Address) continue
                    val ip = address.hostAddress ?: continue
                    if (ip.startsWith("169.254.")) {
                        if (fallback == null) fallback = ip
                        continue
                    }
                    if (address.isSiteLocalAddress) return ip
                    if (fallback == null) fallback = ip
                }
            }
        } catch (_: Exception) {
        }
        return fallback
    }

    /** 同一 Wi-Fi 下手动输入 6 位房号：直接匹配已发现房间，否则启动短时发现并在命中后自动加入。 */
    fun joinLanByCode(raw: String) {
        if (role != Role.NONE) return
        val code = raw.filter { it.isDigit() }.take(6)
        if (code.length != 6) {
            statusMessage = "请输入 6 位房号"
            return
        }
        val known = discovered.firstOrNull { it.code == code }
        if (known != null) {
            join(known)
            return
        }
        if (scanning && pendingLanJoinCode == code) return
        startScan()
        if (scanning) {
            pendingLanJoinCode = code
            statusMessage = "正在查找房间 $code…"
        }
    }

    fun join(room: TogetherRoom) {
        if (role != Role.NONE) return
        stopScan()
        val token = sessionToken.incrementAndGet()
        cleanupP2P()
        mode = Mode.LAN
        p2pStage = P2PStage.IDLE
        p2pLocalSignal = ""
        p2pPairToken = ""
        beginArchiveSession()
        role = Role.GUEST
        connected = false
        roomCode = room.code
        hostName = room.hostName
        members = listOf(
            TogetherMember(TOGETHER_HOST_ID, room.hostName, isHost = true),
            TogetherMember(TOGETHER_ME_ID, selfName(), isHost = false),
        )
        rememberArchiveMembers(members)
        statusMessage = "正在连接房间…"
        remoteSongTitle = ""
        guestLastSongKey = null
        resetGuestSyncState()
        guestRunning.set(true)
        executor.execute {
            var everConnected = false
            var retries = 0
            var lastError: String? = null
            while (guestRunning.get() && token == sessionToken.get() && role == Role.GUEST) {
                if (retries > 0) {
                    postMain {
                        if (token == sessionToken.get() && role == Role.GUEST) {
                            statusMessage = "正在连接房间（重连 $retries/2）…"
                        }
                    }
                    runCatching { Thread.sleep(if (retries == 1) 1_200L else 2_500L) }
                    if (!guestRunning.get() || token != sessionToken.get()) break
                }
                var socket: Socket? = null
                try {
                    val s = Socket()
                    s.connect(InetSocketAddress(room.host, room.port), 5_000)
                    s.soTimeout = 0
                    socket = s
                    guestSocket = s
                    val writer = PrintWriter(OutputStreamWriter(s.getOutputStream(), Charsets.UTF_8), true)
                    writer.println(JSONObject().put("type", "hello").put("name", selfName()).toString())
                    postMain {
                        if (token == sessionToken.get() && role == Role.GUEST) {
                            connected = true
                            statusMessage = ""
                        }
                    }
                    everConnected = true
                    retries = 0
                    val reader = BufferedReader(InputStreamReader(s.getInputStream(), Charsets.UTF_8))
                    while (guestRunning.get() && token == sessionToken.get()) {
                        val line = reader.readLine() ?: break
                        if (line.length > 24_000) continue
                        val json = runCatching { JSONObject(line) }.getOrNull() ?: continue
                        val snapshot = TogetherSnapshot.fromJson(json) ?: continue
                        postMain {
                            if (token == sessionToken.get() && role == Role.GUEST) applyRemoteSnapshot(snapshot)
                        }
                    }
                } catch (e: Exception) {
                    Log.w("AuraTogether", "join failed", e)
                    lastError = e.message
                } finally {
                    runCatching { socket?.close() }
                    if (guestSocket === socket) guestSocket = null
                    postMain {
                        if (token == sessionToken.get() && role == Role.GUEST) connected = false
                    }
                }
                if (!guestRunning.get() || token != sessionToken.get() || role != Role.GUEST) break
                val maxRetries = if (everConnected) 2 else 0
                if (retries >= maxRetries) break
                retries++
                // 重连期间保留 guestReadOnly 与当前页面状态，避免控制权限短暂解锁。
            }
            postMain {
                if (token == sessionToken.get() && role == Role.GUEST) {
                    connected = false
                    guestRunning.set(false)
                    statusMessage = if (everConnected) {
                        "连接已断开：房主可能已结束一起听"
                    } else {
                        "连接失败：${lastError ?: "请确认在同一 Wi-Fi 且房间仍开启"}"
                    }
                }
            }
        }
    }

    /**
     * 不依赖服务器的跨网一起听：房主生成 WebRTC Offer（二维码/文本），
     * 成员生成应答后发回房主即可直连。双方只需交换两段文本，不经过自建信令后端。
     */
    fun startP2PHost() {
        if (role != Role.NONE) return
        stopScan()
        val token = sessionToken.incrementAndGet()
        cleanupP2P()
        beginArchiveSession()
        mode = Mode.P2P
        role = Role.HOST
        connected = false
        p2pRoomCode = newRoomCode()
        roomCode = p2pRoomCode
        hostName = selfName()
        p2pPendingStage = P2PStage.IDLE
        p2pGuestCount = 0
        pendingInviteId = ""
        pendingGuestName = "朋友"
        members = listOf(TogetherMember(TOGETHER_HOST_ID, hostName, isHost = true))
        rememberArchiveMembers(members)
        discovered = emptyList()
        statusMessage = "正在生成跨网邀请…"
        p2pLocalSignal = ""
        inviteExpiresAtUptime = 0L
        p2pPairToken = ""
        p2pStage = P2PStage.HOST_CREATING
        remoteSongTitle = ""
        remotePlaying = false
        remoteLocalOnly = false
        localQueueAddedBy.clear()
        model.updateTogetherQueueAddedBy(emptyMap())
        resetHostQueuePublishState()
        resetGuestSyncState()
        hostRunning.set(true)
        startHostPendingInvite(token)
    }

    /** 已连接朋友时继续邀请下一位朋友：同一房号、新配对 token，最多 1 位房主 + 4 位朋友。 */
    fun inviteMoreP2PGuests() {
        if (role != Role.HOST || mode != Mode.P2P) return
        if (p2pGuestCount >= TOGETHER_MAX_P2P_GUESTS) {
            statusMessage = "房间已满：最多 1 位房主 + ${TOGETHER_MAX_P2P_GUESTS} 位朋友"
            return
        }
        when (p2pPendingStage) {
            P2PStage.IDLE -> Unit
            P2PStage.FAILED -> {
                cleanupPendingOnly()
                p2pLocalSignal = ""
                p2pPairToken = ""
                inviteExpiresAtUptime = 0L
                pendingInviteId = ""
                p2pPendingStage = P2PStage.IDLE
                statusMessage = ""
            }
            else -> return
        }
        startHostPendingInvite(sessionToken.get())
    }

    private fun startHostPendingInvite(token: Long) {
        if (token != sessionToken.get() || role != Role.HOST || mode != Mode.P2P || closed) return
        if (p2pGuestCount >= TOGETHER_MAX_P2P_GUESTS || p2pPendingStage != P2PStage.IDLE) return
        val code = p2pRoomCode
        val name = hostName
        val pairToken = newPairToken()
        val inviteId = UUID.randomUUID().toString().replace("-", "").take(12)
        pendingInviteId = inviteId
        pendingGuestName = "朋友"
        p2pPairToken = pairToken
        p2pLocalSignal = ""
        inviteExpiresAtUptime = 0L
        p2pPendingStage = P2PStage.HOST_CREATING
        updateHostOverallStage()
        statusMessage = if (p2pGuestCount > 0) "正在生成新朋友的邀请…" else "正在生成跨网邀请…"

        p2pExecutor.execute {
            try {
                val session = TogetherWebRtcSession(
                    context = appContext,
                    onSignalReady = { signal ->
                        if (signal.isOffer) {
                            // 压缩/编码放在 WebRTC 回调线程完成，避免出码瞬间在主线程做 I/O。
                            val encodedSignal = runCatching { TogetherP2PSignalCodec.encode(signal) }.getOrNull()
                            postMain {
                                if (token != sessionToken.get() || role != Role.HOST || mode != Mode.P2P) return@postMain
                                if (pendingInviteId != inviteId) return@postMain
                                if (encodedSignal.isNullOrBlank()) {
                                    failHostPending(token, inviteId, "生成跨网邀请失败，请重试")
                                    return@postMain
                                }
                                p2pLocalSignal = encodedSignal
                                p2pPendingStage = P2PStage.HOST_WAITING_ANSWER
                                updateHostOverallStage()
                                statusMessage = ""
                                startHostLoop(token)
                                val readyAt = SystemClock.uptimeMillis()
                                inviteExpiresAtUptime = readyAt + TOGETHER_PENDING_INVITE_TTL_MS
                                mainHandler.postDelayed({
                                    if (closed || token != sessionToken.get() || role != Role.HOST || mode != Mode.P2P) {
                                        return@postDelayed
                                    }
                                    if (pendingInviteId != inviteId || p2pPendingStage != P2PStage.HOST_WAITING_ANSWER) {
                                        return@postDelayed
                                    }
                                    if (!togetherPendingInviteExpired(SystemClock.uptimeMillis() - readyAt)) return@postDelayed
                                    failHostPending(token, inviteId, "邀请已过期，请重新生成")
                                }, TOGETHER_PENDING_INVITE_TTL_MS)
                            }
                        }
                    },
                    onMessage = { text -> handleHostP2PMessage(token, inviteId, text) },
                    onConnected = {
                        postMain { onHostGuestConnected(token, inviteId) }
                    },
                    onDisconnected = { message ->
                        postMain { onHostPeerLost(token, inviteId, message) }
                    },
                    onFailure = { message ->
                        postMain { onHostPeerLost(token, inviteId, message) }
                    },
                )
                if (!installHostPendingSession(token, inviteId, session)) {
                    runCatching { session.close() }
                    return@execute
                }
                session.createOffer(code, name, pairToken)
            } catch (e: Throwable) {
                Log.w("AuraTogether", "startHostPendingInvite failed", e)
                postMain {
                    if (token == sessionToken.get() && role == Role.HOST && mode == Mode.P2P && pendingInviteId == inviteId) {
                        failHostPending(token, inviteId, "创建跨网邀请失败：${e.message ?: "WebRTC 初始化失败"}")
                    }
                }
            }
        }
    }

    private fun updateHostOverallStage() {
        if (role != Role.HOST || mode != Mode.P2P) return
        connected = p2pGuestCount > 0
        p2pStage = when {
            p2pGuestCount > 0 -> P2PStage.CONNECTED
            p2pPendingStage != P2PStage.IDLE -> p2pPendingStage
            else -> P2PStage.HOST_CREATING
        }
    }

    private fun onHostGuestConnected(token: Long, inviteId: String) {
        if (token != sessionToken.get() || role != Role.HOST || mode != Mode.P2P) return
        if (pendingInviteId != inviteId) return
        val session = synchronized(p2pLock) {
            if (pendingInviteId != inviteId) return@synchronized null
            val current = p2pSession
            p2pSession = null
            current
        } ?: return
        val guest = HostGuest(
            id = inviteId,
            token = p2pPairToken,
            name = sanitizeTogetherName(pendingGuestName, "朋友"),
            session = session,
        )
        synchronized(p2pLock) { hostGuests[inviteId] = guest }
        p2pPairToken = ""
        p2pLocalSignal = ""
        inviteExpiresAtUptime = 0L
        p2pPendingStage = P2PStage.IDLE
        pendingInviteId = ""
        pendingGuestName = "朋友"
        statusMessage = ""
        refreshP2PHostMembers()
        updateHostOverallStage()
        // 新朋友需要完整队列作为基准，旧的差量状态整体作废。
        resetHostQueuePublishState()
        publishHostSnapshot()
    }

    private fun onHostPeerLost(token: Long, inviteId: String, message: String) {
        if (token != sessionToken.get() || role != Role.HOST || mode != Mode.P2P) return
        val isConnectedGuest = synchronized(p2pLock) { hostGuests.containsKey(inviteId) }
        if (isConnectedGuest) {
            removeHostGuest(inviteId, message)
        } else if (pendingInviteId == inviteId) {
            failHostPending(token, inviteId, message)
        }
    }

    private fun removeHostGuest(inviteId: String, message: String, noticeMessage: String? = null): Boolean {
        val guest = synchronized(p2pLock) { hostGuests.remove(inviteId) } ?: return false
        guestControlGuards.remove(inviteId)
        if (noticeMessage != null) {
            closeSessionAsync(guest.session, notifyPeer = true, noticeMessage = noticeMessage)
        } else {
            closeSessionAsync(guest.session, notifyPeer = false)
        }
        refreshP2PHostMembers()
        updateHostOverallStage()
        if (p2pGuestCount > 0) {
            flashStatus(message.ifBlank { "有朋友退出了一起听" })
            publishHostSnapshot()
            return true
        }
        statusMessage = message.ifBlank { "朋友已退出一起听" }
        // 房间还有房主：没有进行中的新邀请时自动补一份邀请，让房主可以直接邀请下一位朋友。
        if (p2pPendingStage == P2PStage.IDLE || p2pPendingStage == P2PStage.FAILED) {
            cleanupPendingOnly()
            p2pPendingStage = P2PStage.IDLE
            p2pLocalSignal = ""
            p2pPairToken = ""
            inviteExpiresAtUptime = 0L
            pendingInviteId = ""
            startHostPendingInvite(sessionToken.get())
        }
        return true
    }

    /**
     * 房主把指定跨网朋友移出一起听：只影响这一位朋友，其他朋友继续同步。
     * 先向被移除的朋友发送 kicked 通知再关闭会话；并发断开时幂等返回 false。
     */
    fun kickP2PGuest(inviteId: String): Boolean {
        if (role != Role.HOST || mode != Mode.P2P) return false
        val rawName = synchronized(p2pLock) { hostGuests[inviteId]?.name } ?: return false
        val displayName = sanitizeTogetherName(rawName, "朋友")
        val message = "已将「$displayName」移出一起听"
        val removed = removeHostGuest(inviteId, message, noticeMessage = TOGETHER_KICKED_MESSAGE)
        if (removed) {
            runCatching { Toast.makeText(appContext, message, Toast.LENGTH_SHORT).show() }
        }
        return removed
    }

    private fun failHostPending(token: Long, inviteId: String, message: String) {
        if (token != sessionToken.get() || role != Role.HOST || mode != Mode.P2P) return
        if (pendingInviteId != inviteId) return
        cleanupPendingOnly()
        pendingInviteId = ""
        pendingGuestName = "朋友"
        p2pPairToken = ""
        p2pLocalSignal = ""
        inviteExpiresAtUptime = 0L
        p2pPendingStage = P2PStage.FAILED
        updateHostOverallStage()
        statusMessage = message
    }

    private fun flashStatus(message: String) {
        if (message.isBlank()) return
        statusMessage = message
        val expected = message
        val token = sessionToken.get()
        mainHandler.postDelayed({
            if (!closed && token == sessionToken.get() && statusMessage == expected) statusMessage = ""
        }, 3_200L)
    }

    fun joinP2PWithOffer(raw: String) {
        if (role != Role.NONE) return
        val offer = TogetherP2PSignalCodec.decode(raw)
        if (offer == null || !offer.isOffer) {
            statusMessage = "邀请码无效或已损坏，请让房主重新复制/展示二维码"
            return
        }
        if (offer.candidates.isEmpty()) {
            statusMessage = "邀请码缺少直连地址，请让房主重新生成邀请码"
            return
        }
        stopScan()
        val token = sessionToken.incrementAndGet()
        cleanupP2P()
        beginArchiveSession()
        mode = Mode.P2P
        role = Role.GUEST
        connected = false
        resetGuestSyncState()
        roomCode = offer.code
        hostName = offer.name.ifBlank { "房主" }
        members = listOf(
            TogetherMember(TOGETHER_HOST_ID, hostName, isHost = true),
            TogetherMember(TOGETHER_ME_ID, selfName(), isHost = false),
        )
        rememberArchiveMembers(members)
        statusMessage = "正在生成跨网应答…"
        p2pLocalSignal = ""
        p2pStage = P2PStage.GUEST_CREATING_ANSWER
        remoteSongTitle = ""
        remotePlaying = false
        remoteLocalOnly = false
        guestLastSongKey = null
        guestNewSongAtUptime = 0L
        p2pPairToken = offer.token
        guestRunning.set(true)

        p2pExecutor.execute {
            try {
                val session = TogetherWebRtcSession(
                    context = appContext,
                    onSignalReady = { signal ->
                        if (signal.isAnswer) {
                            val encodedSignal = runCatching { TogetherP2PSignalCodec.encode(signal) }.getOrNull()
                            postMain {
                                if (token != sessionToken.get() || role != Role.GUEST || mode != Mode.P2P) return@postMain
                                if (encodedSignal.isNullOrBlank()) {
                                    markP2PFailed("生成跨网应答失败，请重试")
                                    return@postMain
                                }
                                p2pLocalSignal = encodedSignal
                                p2pStage = P2PStage.GUEST_ANSWER_READY
                                statusMessage = ""
                            }
                        }
                    },
                    onMessage = { text -> handleGuestP2PMessage(token, text) },
                    onConnected = {
                        postMain {
                            if (token != sessionToken.get() || role != Role.GUEST || mode != Mode.P2P) return@postMain
                            connected = true
                            p2pStage = P2PStage.CONNECTED
                            statusMessage = ""
                            model.enterTogetherGuestSync()
                            members = listOf(
                                TogetherMember(TOGETHER_HOST_ID, hostName.ifBlank { "房主" }, isHost = true),
                                TogetherMember(TOGETHER_ME_ID, selfName(), isHost = false),
                            )
                            val hello = JSONObject().put("type", "hello").put("name", selfName()).toString()
                            val current = synchronized(p2pLock) { p2pSession }
                            if (current != null) {
                                runCatching {
                                    p2pExecutor.execute { runCatching { current.send(hello) } }
                                }
                            }
                            startGuestPingLoop(token)
                            notifyGuestBuffering(model.buffering)
                        }
                    },
                    onDisconnected = { message ->
                        postMain {
                            if (token != sessionToken.get() || role != Role.GUEST || mode != Mode.P2P) return@postMain
                            markP2PFailed(message)
                        }
                    },
                    onFailure = { message ->
                        postMain {
                            if (token != sessionToken.get() || role != Role.GUEST || mode != Mode.P2P) return@postMain
                            markP2PFailed(message)
                        }
                    },
                )
                if (!installP2PSession(token, session)) {
                    runCatching { session.close() }
                    return@execute
                }
                session.acceptOfferAndCreateAnswer(offer)
            } catch (e: Throwable) {
                Log.w("AuraTogether", "joinP2PWithOffer failed", e)
                postMain {
                    if (token == sessionToken.get() && role == Role.GUEST && mode == Mode.P2P) {
                        markP2PFailed("生成跨网应答失败：${e.message ?: "邀请已失效"}")
                    }
                }
            }
        }
    }

    fun acceptP2PAnswer(raw: String) {
        if (role != Role.HOST || mode != Mode.P2P) return
        val answer = TogetherP2PSignalCodec.decode(raw)
        if (answer == null || !answer.isAnswer || answer.code != roomCode) {
            statusMessage = "应答码无效、已过期或不是发给当前房间的"
            return
        }
        if (answer.candidates.isEmpty()) {
            statusMessage = "应答码缺少直连地址，请让朋友重新生成应答码"
            return
        }
        if (p2pPendingStage == P2PStage.HOST_CONNECTING) {
            statusMessage = "正在连接朋友，请稍候…"
            return
        }
        if (p2pPendingStage != P2PStage.HOST_WAITING_ANSWER || synchronized(p2pLock) { p2pSession } == null) {
            statusMessage = "请先邀请朋友并生成新的邀请码，再粘贴朋友发回的应答码"
            return
        }
        if (p2pPairToken.isNotBlank() && answer.token != p2pPairToken) {
            statusMessage = "应答码与当前邀请不匹配或版本过旧，请朋友用最新邀请码重新生成应答码"
            return
        }
        val token = sessionToken.get()
        val inviteId = pendingInviteId
        p2pPendingStage = P2PStage.HOST_CONNECTING
        updateHostOverallStage()
        statusMessage = "正在连接朋友…"
        val session = synchronized(p2pLock) { p2pSession }
        if (session == null) {
            failHostPending(token, inviteId, "当前没有待连接的跨网邀请")
            return
        }
        p2pExecutor.execute {
            try {
                session.acceptAnswer(answer)
            } catch (e: Throwable) {
                Log.w("AuraTogether", "acceptP2PAnswer failed", e)
                postMain {
                    if (token == sessionToken.get() && role == Role.HOST && mode == Mode.P2P) {
                        failHostPending(token, inviteId, "连接信息处理失败")
                    }
                }
            }
        }
    }

    private fun handleHostP2PMessage(token: Long, inviteId: String, text: String) {
        postMain {
            if (token != sessionToken.get() || role != Role.HOST || mode != Mode.P2P) return@postMain
            if (text.length > 16_000) return@postMain
            val json = runCatching { JSONObject(text) }.getOrNull() ?: return@postMain
            when (json.optString("type")) {
                "hello" -> {
                    val name = sanitizeTogetherName(json.optString("name"), "朋友")
                    val guest = synchronized(p2pLock) { hostGuests[inviteId] }
                    if (guest != null) {
                        guest.name = name
                        refreshP2PHostMembers()
                        publishHostSnapshot()
                    } else if (pendingInviteId == inviteId) {
                        pendingGuestName = name
                    }
                }
                "client_state" -> {
                    val guest = synchronized(p2pLock) { hostGuests[inviteId] } ?: return@postMain
                    val buffering = json.optBoolean("buffering", false)
                    if (guest.buffering != buffering) {
                        guest.buffering = buffering
                        refreshP2PHostMembers()
                        publishHostSnapshot()
                    }
                }
                "ping" -> {
                    val guest = synchronized(p2pLock) { hostGuests[inviteId] } ?: return@postMain
                    val id = json.optString("id").trim()
                    val sentAt = json.optLong("t", 0L)
                    if (id.isEmpty() || id.length > TOGETHER_MAX_CONTROL_ID_LENGTH || sentAt <= 0L) return@postMain
                    sendHostMessage(guest.session, togetherPongJson(id, sentAt))
                }
                "bye" -> {
                    val connectedGuest = synchronized(p2pLock) { hostGuests.containsKey(inviteId) }
                    if (connectedGuest) {
                        removeHostGuest(inviteId, "朋友已退出一起听")
                    } else if (pendingInviteId == inviteId) {
                        failHostPending(token, inviteId, "朋友已退出一起听")
                    }
                }
                "control" -> {
                    val guest = synchronized(p2pLock) { hostGuests[inviteId] } ?: return@postMain
                    val request = parseTogetherControlRequest(json)
                    if (request == null) {
                        val rawId = json.optString("id").trim()
                        if (rawId.isNotEmpty()) {
                            sendHostControlAck(guest.session, togetherControlAckJson(rawId, false, "不支持的操作"))
                        }
                        return@postMain
                    }
                    val guard = guestControlGuards.getOrPut(inviteId) { GuestControlGuard() }
                    val cachedAck = guard.ackCache[request.id]
                    if (cachedAck != null) {
                        sendHostControlAck(guest.session, cachedAck)
                        return@postMain
                    }
                    val now = SystemClock.uptimeMillis()
                    while (guard.times.isNotEmpty() && now - guard.times.first() > 3_000L) {
                        guard.times.removeFirst()
                    }
                    if (guard.times.size >= 12) {
                        sendHostControlAck(guest.session, togetherControlAckJson(request.id, false, "操作太频繁，请稍后再试"))
                        return@postMain
                    }
                    guard.times.addLast(now)
                    val ack = when (request) {
                        is TogetherControlRequest.SetPlaying -> {
                            if (model.playbackRequested != request.playing) {
                                model.togglePlayback()
                            }
                            publishHostSnapshot()
                            flashStatus(if (request.playing) "朋友继续了播放" else "朋友暂停了播放")
                            togetherControlAckJson(request.id, true)
                        }
                        is TogetherControlRequest.QueueNext -> {
                            val song = request.song.toSong()
                            while (guard.songRequestTimes.isNotEmpty() && now - guard.songRequestTimes.first() > 10_000L) {
                                guard.songRequestTimes.removeFirst()
                            }
                            when {
                                guard.songRequestTimes.size >= 3 -> togetherControlAckJson(
                                    request.id,
                                    false,
                                    "点歌太频繁，请 10 秒后再试",
                                )
                                model.queue.size >= TOGETHER_MAX_QUEUE_SONGS -> togetherControlAckJson(
                                    request.id,
                                    false,
                                    "队列已达 ${TOGETHER_MAX_QUEUE_SONGS} 首上限，等播放一些再点歌吧",
                                )
                                else -> {
                                    guard.songRequestTimes.addLast(now)
                                    val ok = model.enqueueNext(song, startIfEmpty = false)
                                    if (ok) {
                                        val requester = sanitizeTogetherName(guest.name, "朋友")
                                        localQueueAddedBy[song.key] = requester
                                        model.updateTogetherQueueAddedBy(localQueueAddedBy.toMap())
                                        publishHostSnapshot()
                                        flashStatus("朋友「${requester.take(12)}」点播了《${song.title.take(16)}》，已加入下一首")
                                        togetherControlAckJson(request.id, true)
                                    } else {
                                        togetherControlAckJson(request.id, false, "房主播放器暂未就绪，请稍后重试")
                                    }
                                }
                            }
                        }
                    }
                    guard.ackCache[request.id] = ack
                    while (guard.ackCache.size > 16) {
                        val oldest = guard.ackCache.keys.first()
                        guard.ackCache.remove(oldest)
                    }
                    sendHostControlAck(guest.session, ack)
                }
            }
        }
    }

    private fun sendHostControlAck(session: TogetherWebRtcSession, ack: String) {
        sendHostMessage(session, ack)
    }

    private fun sendHostMessage(session: TogetherWebRtcSession, message: String) {
        runCatching {
            p2pExecutor.execute { runCatching { session.send(message) } }
        }
    }

    private fun handleGuestP2PMessage(token: Long, text: String) {
        postMain {
            if (token != sessionToken.get() || role != Role.GUEST || mode != Mode.P2P) return@postMain
            if (text.length > 16_000) return@postMain
            val json = runCatching { JSONObject(text) }.getOrNull() ?: return@postMain
            when (json.optString("type")) {
                "kicked" -> {
                    val kickedMessage = "你已被房主移出一起听"
                    // 先让本机停止跟随，再让旧会话的后续回调全部失效，避免断开回调覆盖提示或迟到快照重新起播。
                    if (model.playbackRequested) model.applyRemotePlayback(false)
                    sessionToken.incrementAndGet()
                    markP2PFailed(kickedMessage)
                    runCatching { Toast.makeText(appContext, kickedMessage, Toast.LENGTH_SHORT).show() }
                    return@postMain
                }
                "bye" -> {
                    markP2PFailed("连接已断开：房主已结束一起听")
                    return@postMain
                }
                "control_ack" -> {
                    handleGuestControlAck(json)
                    return@postMain
                }
                "queue_sync" -> {
                    if (!connected || p2pStage != P2PStage.CONNECTED) return@postMain
                    val chunk = TogetherQueueSyncChunk.fromJson(json) ?: return@postMain
                    handleGuestQueueSync(chunk)
                    return@postMain
                }
                "queue_delta" -> {
                    if (!connected || p2pStage != P2PStage.CONNECTED) return@postMain
                    val delta = TogetherQueueDelta.fromJson(json) ?: return@postMain
                    handleGuestQueueDelta(delta)
                    return@postMain
                }
                "pong" -> {
                    handleGuestPong(json)
                    return@postMain
                }
            }
            val snapshot = TogetherSnapshot.fromJson(json) ?: return@postMain
            applyRemoteSnapshot(snapshot)
        }
    }

    private fun handleGuestPong(json: JSONObject) {
        val sentAt = json.optLong("t", 0L)
        if (sentAt <= 0L) return
        val now = SystemClock.uptimeMillis()
        val rtt = now - sentAt
        if (rtt !in 0L..10_000L) return
        guestLatencyMs = if (guestLatencyMs <= 0L) rtt else (guestLatencyMs * 2L + rtt) / 3L
    }

    /** 朋友端缓冲状态变化时通知房主，用于成员面板显示「缓冲中」，不改变播放权限。 */
    fun notifyGuestBuffering(buffering: Boolean) {
        if (role != Role.GUEST || mode != Mode.P2P || !connected) return
        if (guestLastReportedBuffering == buffering) return
        guestLastReportedBuffering = buffering
        val session = synchronized(p2pLock) { p2pSession } ?: return
        val json = JSONObject().put("type", "client_state").put("buffering", buffering).toString()
        runCatching {
            p2pExecutor.execute { runCatching { session.send(json) } }
        }
    }

    private fun startGuestPingLoop(token: Long) {
        guestPingJob?.cancel()
        guestPingJob = scope.launch {
            while (isActive && token == sessionToken.get() && role == Role.GUEST && connected) {
                val session = synchronized(p2pLock) { p2pSession }
                if (session != null) {
                    val id = UUID.randomUUID().toString().take(16)
                    val ping = togetherPingJson(id, SystemClock.uptimeMillis())
                    runCatching { p2pExecutor.execute { runCatching { session.send(ping) } } }
                }
                delay(8_000L)
            }
        }
    }

    private fun handleGuestControlAck(json: JSONObject) {
        val id = json.optString("id").trim()
        val action = pendingGuestControls.remove(id) ?: return
        if (json.optBoolean("ok", false)) {
            statusMessage = when (action) {
                "queue_next" -> "已加入房主的下一首"
                else -> "已同步播放状态"
            }
            if (action == "queue_next") {
                runCatching { Toast.makeText(appContext, "已加入房主下一首", Toast.LENGTH_SHORT).show() }
            }
            return
        }
        val errorText = json.optString("error").trim().take(120).ifBlank { "房主未同意该操作" }
        statusMessage = errorText
        runCatching { Toast.makeText(appContext, errorText, Toast.LENGTH_SHORT).show() }
        if (action == "set_playing") guestPendingPlayingTarget = null
    }

    /**
     * 朋友端暂停/播放：仅在跨网房主房间已连接时拦截为请求，由房主执行并广播快照；
     * 返回 true 表示本次点击已被转发（不再走本机直接切换）。
     */
    fun requestGuestTogglePlayback(): Boolean {
        if (!guestControlAvailable()) return false
        val id = UUID.randomUUID().toString()
        val target = !model.playbackRequested
        val message = JSONObject()
            .put("type", "control")
            .put("id", id)
            .put("action", "set_playing")
            .put("playing", target)
            .toString()
        if (!sendGuestControl(id, "set_playing", message)) {
            statusMessage = "连接暂不可用，请稍后重试"
        } else {
            guestPendingPlayingTarget = target
            guestPendingPlayingAtUptime = SystemClock.uptimeMillis()
            remotePlaying = target
            model.applyRemotePlayback(target)
        }
        return true
    }

    /** 朋友端点歌：只允许在线歌曲，永远请求房主加入「下一首播放」，不进入朋友本机队列。 */
    fun requestGuestQueueNext(song: Song): Boolean {
        if (!guestControlAvailable()) return false
        if (!song.cloud) {
            statusMessage = "一起听点歌只支持在线歌曲"
            runCatching { Toast.makeText(appContext, statusMessage, Toast.LENGTH_SHORT).show() }
            return true
        }
        val now = SystemClock.uptimeMillis()
        if (now - guestLastQueueRequestAtUptime < 1_200L) {
            statusMessage = "点歌太快了，请稍后再试"
            runCatching { Toast.makeText(appContext, statusMessage, Toast.LENGTH_SHORT).show() }
            return true
        }
        guestLastQueueRequestAtUptime = now
        val id = UUID.randomUUID().toString()
        val message = JSONObject()
            .put("type", "control")
            .put("id", id)
            .put("action", "queue_next")
            .put("song", TogetherSongDto.fromSong(song).toJson())
            .toString()
        if (message.length > 12_000) {
            statusMessage = "歌曲信息过长，无法点歌"
            runCatching { Toast.makeText(appContext, statusMessage, Toast.LENGTH_SHORT).show() }
            return true
        }
        if (!sendGuestControl(id, "queue_next", message)) {
            statusMessage = "连接暂不可用，请稍后重试"
            runCatching { Toast.makeText(appContext, statusMessage, Toast.LENGTH_SHORT).show() }
        } else {
            statusMessage = "已请求房主将《${song.title.take(16)}》加入下一首"
            runCatching { Toast.makeText(appContext, "已点歌：将加入房主下一首播放", Toast.LENGTH_SHORT).show() }
        }
        return true
    }

    private fun guestControlAvailable(): Boolean =
        role == Role.GUEST && mode == Mode.P2P && connected && p2pStage == P2PStage.CONNECTED &&
            synchronized(p2pLock) { p2pSession != null }

    /** 朋友端弹窗里的点歌候选：优先本机播放队列和曲库中的在线歌曲，最多 12 首。 */
    fun guestPickCandidates(query: String = ""): List<Song> {
        val q = query.trim()
        val result = ArrayList<Song>()
        val seen = HashSet<String>()
        fun consider(songs: List<Song>) {
            for (song in songs) {
                if (result.size >= 12) return
                if (!song.cloud || !seen.add(song.key)) continue
                if (q.isNotEmpty() && !song.title.contains(q, ignoreCase = true) && !song.artist.contains(q, ignoreCase = true)) continue
                result.add(song)
            }
        }
        consider(model.queue)
        if (result.size < 12) consider(model.songs)
        return result
    }

    /** 朋友端点歌页的在线搜索：委托给 ViewModel 的独立一起听搜索状态，不污染全局搜索页。 */
    val guestPickSearching: Boolean get() = model.togetherPickSearching
    val guestPickSearchResults: List<Song> get() = model.togetherPickSearchResults
    val guestPickSearchError: String? get() = model.togetherPickSearchError
    fun searchGuestPickSongs(query: String) = model.searchTogetherPickSongs(query)
    fun clearGuestPickSearch() = model.clearTogetherPickSearch()

    private fun sendGuestControl(id: String, action: String, message: String): Boolean {
        val session = synchronized(p2pLock) { p2pSession } ?: return false
        pendingGuestControls[id] = action
        while (pendingGuestControls.size > 16) {
            val oldest = pendingGuestControls.keys.first()
            pendingGuestControls.remove(oldest)
        }
        val token = sessionToken.get()
        val queued = runCatching {
            p2pExecutor.execute { runCatching { session.send(message) } }
        }.isSuccess
        if (!queued) {
            pendingGuestControls.remove(id)
            return false
        }
        mainHandler.postDelayed({
            if (!closed && token == sessionToken.get() && role == Role.GUEST &&
                pendingGuestControls.remove(id) != null
            ) {
                statusMessage = "房主暂未响应，请稍后重试"
            }
        }, 3_000L)
        return true
    }

    private fun installP2PSession(token: Long, session: TogetherWebRtcSession): Boolean {
        synchronized(p2pLock) {
            if (token != sessionToken.get() || closed) return false
            p2pSession = session
            return true
        }
    }

    private fun installHostPendingSession(token: Long, inviteId: String, session: TogetherWebRtcSession): Boolean {
        synchronized(p2pLock) {
            if (token != sessionToken.get() || closed) return false
            if (role != Role.HOST || mode != Mode.P2P || pendingInviteId != inviteId) return false
            p2pSession = session
            return true
        }
    }

    private fun closeSessionAsync(
        session: TogetherWebRtcSession?,
        notifyPeer: Boolean,
        noticeMessage: String = TOGETHER_BYE_MESSAGE,
    ) {
        if (session == null) return
        val task = Runnable {
            if (notifyPeer) runCatching { session.send(noticeMessage) }
            runCatching { if (notifyPeer) session.closeAfterFlush() else session.close() }
        }
        // p2pExecutor 上按顺序执行：先排队的 bye/send 一定先于 close；close 自身同步部分不再碰原生对象，
        // 所以主线程立刻返回、不会卡死；旧会话清理也不会拖慢随后「重新生成邀请」的新会话。
        if (runCatching { p2pExecutor.execute(task) }.isFailure) {
            if (notifyPeer) runCatching { session.send(noticeMessage) }
            runCatching { session.close() }
        }
    }

    private fun cleanupPendingOnly() {
        val session = synchronized(p2pLock) {
            val current = p2pSession
            p2pSession = null
            current
        }
        closeSessionAsync(session, notifyPeer = false)
    }

    private fun cleanupP2P(notifyPeer: Boolean = false) {
        val sessions = synchronized(p2pLock) {
            val list = ArrayList<TogetherWebRtcSession>(1 + hostGuests.size)
            p2pSession?.let { list.add(it) }
            p2pSession = null
            hostGuests.values.forEach { list.add(it.session) }
            hostGuests.clear()
            list
        }
        if (sessions.isEmpty()) return
        sessions.forEach { session -> closeSessionAsync(session, notifyPeer) }
    }

    private fun markP2PFailed(message: String) {
        if (mode != Mode.P2P) return
        connected = false
        p2pStage = P2PStage.FAILED
        p2pPendingStage = P2PStage.IDLE
        statusMessage = message
        hostLoopJob?.cancel()
        hostLoopJob = null
        cleanupP2P()
        remotePlaying = false
        guestLastSongKey = null
        guestNewSongAtUptime = 0L
        resetGuestSyncState()
    }

    private fun applyRemoteSnapshot(snapshot: TogetherSnapshot) {
        if (role != Role.GUEST || mode != Mode.P2P) return
        hostName = snapshot.hostName.ifBlank { hostName }
        remoteSongTitle = snapshot.song?.title.orEmpty()
        remoteLocalOnly = snapshot.localOnly
        if (snapshot.members.isNotEmpty()) members = snapshot.members
        val dto = snapshot.song
        if (dto == null) {
            remotePlaying = false
            guestPendingPlayingTarget = null
            guestLastSongKey = null
            model.updateTogetherRemoteQueueCurrent(null)
            if (model.playbackRequested) model.applyRemotePlayback(false)
            return
        }
        val song = dto.toSong()
        val now = SystemClock.uptimeMillis()
        val latencyCompensation = if (snapshot.playing) (guestLatencyMs / 2L).coerceIn(0L, 800L) else 0L
        val targetPos = (snapshot.positionMs.coerceAtLeast(0L) + latencyCompensation)
            .coerceAtLeast(0L)
        val newSong = model.current?.key != song.key || guestLastSongKey != song.key
        if (newSong) {
            guestPendingPlayingTarget = null
            guestLastSongKey = song.key
            guestNewSongAtUptime = now
            guestLastCalibrationAtUptime = now
            remotePlaying = snapshot.playing
            model.play(listOf(song), 0)
            if (targetPos > 0L) model.seekTo(targetPos)
            if (!snapshot.playing) model.applyRemotePlayback(false)
            model.updateTogetherRemoteQueueCurrent(song.key)
            return
        }
        // 同一首歌：朋友刚点过暂停/播放时先保留本机乐观状态 1.8s，等待房主快照确认，避免旧快照把图标闪回去。
        var effectivePlaying = snapshot.playing
        val pending = guestPendingPlayingTarget
        if (pending != null) {
            when {
                snapshot.playing == pending -> {
                    guestPendingPlayingTarget = null
                }
                now - guestPendingPlayingAtUptime < 1_800L -> {
                    effectivePlaying = pending
                }
                else -> {
                    guestPendingPlayingTarget = null
                }
            }
        }
        remotePlaying = effectivePlaying
        model.updateTogetherRemoteQueueCurrent(song.key)
        if (effectivePlaying != model.playbackRequested) {
            model.applyRemotePlayback(effectivePlaying)
        }
        // 朋友端天然在缓冲时，纠偏 seek 只会让缓冲重新开始；等缓冲结束后的下一帧再对齐。
        if (model.buffering) return
        if (now - guestNewSongAtUptime < 2_800L) return
        // 吸收房间令牌方案的分级纠偏：<1.2s 不处理；1.2~4s 每 15s 校准一次；>4s 立即对齐。
        val currentPos = model.position
        val drift = currentPos - targetPos
        val sinceCalibration = (now - guestLastCalibrationAtUptime).coerceAtLeast(0L)
        when (togetherDriftAction(drift, sinceCalibration)) {
            TogetherDriftAction.SEEK, TogetherDriftAction.CALIBRATE -> {
                model.seekTo(targetPos)
                guestLastCalibrationAtUptime = now
            }
            TogetherDriftAction.IGNORE -> Unit
        }
    }

    fun stopSession() {
        sessionToken.incrementAndGet()
        hostRunning.set(false)
        guestRunning.set(false)
        hostLoopJob?.cancel()
        hostLoopJob = null
        mainHandler.removeCallbacksAndMessages(null)
        // 只有已经连上的跨网会话才需要先发 bye 通知对方立即结束，避免对方等宽限期。
        val notifyP2PPeer = mode == Mode.P2P && connected && p2pStage == P2PStage.CONNECTED
        // 所有资源摘除/关闭都在后台队列完成，UI 状态同步清零并立刻返回，点击「结束一起听」不再卡顿。
        cleanupHost()
        cleanupGuest()
        cleanupP2P(notifyPeer = notifyP2PPeer)
        stopScan()
        role = Role.NONE
        mode = Mode.LAN
        p2pStage = P2PStage.IDLE
        p2pPendingStage = P2PStage.IDLE
        p2pGuestCount = 0
        p2pLocalSignal = ""
        inviteExpiresAtUptime = 0L
        p2pRoomCode = ""
        p2pPairToken = ""
        pendingLanJoinCode = null
        lanRoomQrText = ""
        localQueueAddedBy.clear()
        model.updateTogetherQueueAddedBy(emptyMap())
        pendingInviteId = ""
        pendingGuestName = "朋友"
        pendingGuestControls.clear()
        guestControlGuards.clear()
        connected = false
        roomCode = ""
        hostName = ""
        members = emptyList()
        discovered = emptyList()
        statusMessage = ""
        remoteSongTitle = ""
        remotePlaying = false
        remoteLocalOnly = false
        latestSnapshotLine = ""
        guestLastSongKey = null
        guestNewSongAtUptime = 0L
        resetHostQueuePublishState()
        hostQueueSyncSeq = 0L
        lastHostSnapshotAtUptime = 0L
        hostSnapshotScheduled = false
        resetGuestSyncState()
    }

    private fun cleanupHost() {
        hostRunning.set(false)
        val conns = clients.values.toList()
        clients.clear()
        val server = serverSocket.also { serverSocket = null }
        val manager = nsdManager
        val listener = registrationListener
        registrationListener = null
        registrationInfo = null
        val portsToClose = conns.map { it.socket } + listOfNotNull(server)
        if (portsToClose.isNotEmpty() || (manager != null && listener != null)) {
            postBackground {
                portsToClose.forEach { socket -> runCatching { socket.close() } }
                if (manager != null && listener != null) {
                    runCatching { manager.unregisterService(listener) }
                }
            }
        }
    }

    private fun cleanupGuest() {
        guestRunning.set(false)
        val socket = guestSocket.also { guestSocket = null } ?: return
        postBackground { runCatching { socket.close() } }
    }

    fun close() {
        if (closed) return
        stopSession()
        closed = true
        runCatching { scope.cancel() }
        // 用 shutdown（非 shutdownNow）：已经排队的让 bye 发出与 session 原生关闭必须执行完，
        // 但都不阻塞主线程；守护线程在任务结束后自然退出。
        runCatching { executor.shutdown() }
        runCatching { p2pExecutor.shutdown() }
    }

    private companion object {
        const val TOGETHER_BYE_MESSAGE = "{\"type\":\"bye\"}"
    }
}
