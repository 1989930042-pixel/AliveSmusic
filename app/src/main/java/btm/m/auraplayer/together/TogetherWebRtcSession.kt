// SPDX-License-Identifier: AGPL-3.0-or-later
package btm.m.auraplayer.together

import android.content.Context
import android.util.Log
import org.webrtc.DataChannel
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import java.nio.ByteBuffer
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit

/**
 * 单条跨网一起听 WebRTC DataChannel 会话：只协商一条可靠有序的数据通道，
 * 无视频/音频轨，不采集麦克风，不经过信令服务器。
 *
 * 线程模型（重要）：
 * - [stateLock] 只保护纯 Kotlin 状态，绝不在持锁时调用任何可能阻塞在 WebRTC signaling 线程上的
 *   原生方法（createOffer/setLocalDescription/setRemoteDescription/addIceCandidate/send/close/dispose）。
 *   否则会出现：主线程持有 stateLock 调 native close → 等 signaling 线程 → signaling 线程回调
 *   等 stateLock 的经典死锁，表现为点「结束一起听」后界面卡死并被系统杀掉。
 * - 所有 manager 回调（onSignalReady/onMessage/onConnected/onDisconnected/onFailure）都在锁外触发。
 * - [close] 只做内存状态摘除，原生 close/dispose 永远放到独立后台线程执行，调用方（包括主线程）
 *   立即返回；这样既不会冻 UI，也不会让旧会话的原生清理阻塞下一次邀请/应答生成。
 */
internal class TogetherWebRtcSession(
    context: Context,
    private val onSignalReady: (TogetherP2PSignal) -> Unit,
    private val onMessage: (String) -> Unit,
    private val onConnected: () -> Unit,
    private val onDisconnected: (String) -> Unit,
    private val onFailure: (String) -> Unit,
) {
    private val appContext = context.applicationContext
    private val stateLock = Any()
    private val initLock = Any()
    private val scheduler: ScheduledExecutorService =
        Executors.newSingleThreadScheduledExecutor { runnable ->
            Thread(runnable, "TogetherWebRtc").apply { isDaemon = true }
        }

    @Volatile
    private var closed = false
    private var peerConnection: PeerConnection? = null
    private var dataChannel: DataChannel? = null

    private var localCode = ""
    private var localName = ""
    private var localToken = ""
    private var localType: SessionDescription.Type? = null
    private var localSdp: String? = null
    private val localCandidates = ArrayList<String>()
    private var localDescriptionSet = false
    private var gatheringComplete = false
    private var gatherTimeoutArmed = false
    private var earlyV4TimerScheduled = false
    private var earlyV6TimerScheduled = false
    private var signalSent = false
    private var connectedSent = false
    private var failureSent = false
    private var expectedAnswer = false
    private var lastIceState: PeerConnection.IceConnectionState? = null
    private var lastPeerState: PeerConnection.PeerConnectionState? = null
    private var disconnectCheckPending = false
    private var disconnectToken = 0
    private var connectTimeoutToken = 0
    // 应答端在 setLocalDescription(answer) 成功后再加入房主候选，确保此时 ICE 传输已经启动，
    // 不会因为信令状态仍停留在 HAVE_REMOTE_OFFER 而丢弃 addIceCandidate。
    private var pendingRemoteAfterLocalDescription: List<IceCandidate> = emptyList()

    private val channelObserver = object : DataChannel.Observer {
        override fun onBufferedAmountChange(previousAmount: Long) = Unit

        override fun onStateChange() {
            var notifyConnected = false
            synchronized(stateLock) {
                if (closed) return
                val channel = dataChannel ?: return
                when (channel.state()) {
                    DataChannel.State.OPEN -> {
                        cancelDisconnectCheckLocked()
                        notifyConnected = markConnectedLocked()
                    }
                    DataChannel.State.CLOSED, DataChannel.State.CLOSING -> {
                        if (connectedSent && !failureSent) {
                            // 通道先于 PeerConnection 状态变化关闭时，也留出短暂恢复窗口，
                            // 避免网络闪断导致一起听直接结束。
                            scheduleDisconnectCheckLocked()
                        }
                    }
                    else -> Unit
                }
            }
            if (notifyConnected) onConnected()
        }

        override fun onMessage(buffer: DataChannel.Buffer?) {
            val data = buffer?.data ?: return
            val remaining = data.remaining()
            if (remaining <= 0) return
            if (remaining > MAX_INCOMING_MESSAGE_BYTES) {
                Log.w(TAG, "drop oversized incoming message bytes=$remaining")
                return
            }
            val bytes = ByteArray(remaining)
            data.get(bytes)
            val text = String(bytes, Charsets.UTF_8)
            if (text.isBlank()) return
            val deliver = synchronized(stateLock) { !closed }
            if (deliver) onMessage(text)
        }
    }

    private val pcObserver = object : PeerConnection.Observer {
        override fun onSignalingChange(newState: PeerConnection.SignalingState?) = Unit

        override fun onIceConnectionChange(newState: PeerConnection.IceConnectionState?) {
            handleIceConnectionChange(newState)
        }

        override fun onConnectionChange(newState: PeerConnection.PeerConnectionState?) {
            handleConnectionChange(newState)
        }

        override fun onIceConnectionReceivingChange(receiving: Boolean) = Unit

        override fun onIceGatheringChange(newState: PeerConnection.IceGatheringState?) {
            if (newState != PeerConnection.IceGatheringState.COMPLETE) return
            val signal = synchronized(stateLock) {
                if (closed || signalSent) return
                gatheringComplete = true
                takeSignalToDeliverLocked()
            }
            if (signal != null) onSignalReady(signal)
        }

        override fun onIceCandidate(candidate: IceCandidate?) {
            if (candidate == null || candidate.sdp.isNullOrBlank()) return
            var earlyDelayMs = 0L
            synchronized(stateLock) {
                if (closed || signalSent) return
                if (localCandidates.size >= MAX_CANDIDATES) return
                val encoded = encodeCandidate(candidate)
                if (localCandidates.none { it == encoded }) {
                    localCandidates.add(encoded)
                    // 跨网连接真正需要的是 srflx/relay 这类外网可达地址。IPv4 外网候选一到，
                    // 留一个很短的收集窗口就立刻出码；若先到的是 IPv6 外网候选，多等一会儿
                    // 给 IPv4 srflx 留机会（避免只剩 IPv6 导致对方无 IPv6 时连不上），
                    // 不再等所有 STUN 服务器（含不可达的）逐个超时。
                    if (TogetherP2PCandidatePolicy.isExternallyReachable(encoded)) {
                        val address = TogetherP2PCandidatePolicy.candidateAddress(encoded).orEmpty()
                        val isIpv4 = address.isNotEmpty() && !address.contains(':')
                        if (isIpv4) {
                            if (!earlyV4TimerScheduled) {
                                earlyV4TimerScheduled = true
                                earlyDelayMs = EARLY_V4_DELIVER_DELAY_MS
                            }
                        } else if (!earlyV6TimerScheduled) {
                            earlyV6TimerScheduled = true
                            earlyDelayMs = EARLY_V6_ONLY_DELIVER_DELAY_MS
                        }
                    }
                }
            }
            if (earlyDelayMs > 0L) scheduleGatherTimer(earlyDelayMs)
        }

        override fun onIceCandidatesRemoved(candidates: Array<IceCandidate>?) = Unit

        override fun onAddStream(stream: org.webrtc.MediaStream?) = Unit

        override fun onRemoveStream(stream: org.webrtc.MediaStream?) = Unit

        override fun onDataChannel(channel: DataChannel?) {
            if (channel == null) return
            installIncomingChannel(channel)
        }

        override fun onRenegotiationNeeded() = Unit
    }

    fun createOffer(code: String, hostName: String, token: String = "") {
        synchronized(stateLock) {
            if (closed) return
            localCode = code
            localName = hostName
            localToken = token
            expectedAnswer = true
            armSignalDeadlineLocked("生成邀请超时，请重试")
        }
        val pc = ensurePeerConnection() ?: return
        if (isClosed()) return
        val init = DataChannel.Init().apply {
            ordered = true
            maxRetransmits = -1
            maxRetransmitTimeMs = -1
            negotiated = false
        }
        val channel = try {
            pc.createDataChannel(CHANNEL_LABEL, init)
        } catch (error: Throwable) {
            Log.w(TAG, "createDataChannel failed", error)
            null
        }
        if (channel == null) {
            if (!isClosed()) fireFailure("创建数据通道失败")
            return
        }
        val installed = synchronized(stateLock) {
            if (closed) false else {
                dataChannel = channel
                true
            }
        }
        if (!installed) {
            spawnTeardown(channel, null)
            return
        }
        val registered = runCatching { channel.registerObserver(channelObserver) }.isSuccess
        if (!registered) {
            Log.w(TAG, "registerObserver(host channel) failed")
            if (!isClosed()) fireFailure("创建数据通道失败")
            return
        }
        if (isClosed()) return
        try {
            pc.createOffer(
                object : SimpleSdpObserver() {
                    override fun onCreateSuccess(sdp: SessionDescription?) {
                        if (isClosed()) return
                        onLocalDescriptionCreated(
                            pc = pc,
                            sdp = sdp,
                            type = SessionDescription.Type.OFFER,
                        )
                    }

                    override fun onCreateFailure(error: String?) {
                        Log.w(TAG, "createOffer failed: $error")
                        fireFailure("生成邀请失败")
                    }
                },
                MediaConstraints(),
            )
        } catch (error: Throwable) {
            Log.w(TAG, "createOffer threw", error)
            fireFailure("生成邀请失败")
        }
    }

    fun acceptOfferAndCreateAnswer(offer: TogetherP2PSignal) {
        // 应答端也必须接收房主候选并主动向房主发起 ICE 检查：
        // 否则应答端 NAT 不会向房主方向开洞，房主单方面发来的检查会被端口受限/对称 NAT 丢弃，
        // 跨网直连几乎必然失败。房主若尚未粘贴应答码，应答端会持续检查并等待房主加入。
        val hostCandidates = TogetherP2PCandidatePolicy.selectForSignal(offer.candidates)
            .mapNotNull(::parseCandidate)
        synchronized(stateLock) {
            if (closed) return
            localCode = offer.code
            localName = offer.name
            localToken = offer.token
            localType = SessionDescription.Type.ANSWER
            expectedAnswer = false
            pendingRemoteAfterLocalDescription = hostCandidates
            armSignalDeadlineLocked("生成应答超时，请重试")
        }
        val pc = ensurePeerConnection() ?: return
        setRemote(
            pc = pc,
            type = SessionDescription.Type.OFFER,
            sdp = offer.sdp,
            candidates = emptyList(),
        ) { createAnswer(pc) }
    }

    fun acceptAnswer(answer: TogetherP2PSignal) {
        synchronized(stateLock) {
            if (closed) return
            expectedAnswer = false
            // 从收到应答码这一刻起就开始计时，即使原生 setRemoteDescription 回调迟迟不返回也能给出超时提示。
            armConnectTimeoutLocked()
        }
        val pc = synchronized(stateLock) { peerConnection } ?: run {
            fireFailure("当前没有待连接的邀请")
            return
        }
        setRemote(
            pc = pc,
            type = SessionDescription.Type.ANSWER,
            sdp = answer.sdp,
            // 新版应答码包含真实局域网 host 候选；只做不可用地址过滤并保持外网候选优先。
            candidates = TogetherP2PCandidatePolicy.selectForSignal(answer.candidates),
        ) {
            Log.i(TAG, "answer applied, waiting for ICE/DTLS")
        }
    }

    fun send(text: String): Boolean {
        val channel = synchronized(stateLock) {
            if (closed) null else dataChannel
        } ?: return false
        val bytes = text.toByteArray(Charsets.UTF_8)
        if (bytes.isEmpty() || bytes.size > MAX_MESSAGE_BYTES) return false
        return try {
            if (channel.state() != DataChannel.State.OPEN) {
                false
            } else if (channel.bufferedAmount() > MAX_BUFFERED_BYTES) {
                // 网络抖动导致 send 队列堆积时丢弃这一帧状态快照，下一轮 700ms 后会发送最新状态，
                // 避免队列无限增长拖慢恢复或造成内存占用。
                false
            } else {
                channel.send(DataChannel.Buffer(ByteBuffer.wrap(bytes), false))
            }
        } catch (error: Throwable) {
            Log.w(TAG, "send failed", error)
            false
        }
    }

    /**
     * 立即停止会话状态（同步、无阻塞），原生 close/dispose 在独立后台线程完成。
     */
    fun close() {
        val channel: DataChannel?
        val pc: PeerConnection?
        synchronized(stateLock) {
            if (closed) return
            closed = true
            cancelDisconnectCheckLocked()
            connectTimeoutToken++
            channel = dataChannel
            pc = peerConnection
            dataChannel = null
            peerConnection = null
            localCandidates.clear()
        }
        runCatching { scheduler.shutdownNow() }
        spawnTeardown(channel, pc)
    }

    /**
     * 先把排队的 bye 等消息交给 SCTP 发送，再延迟关闭，避免结束一起听的对端等宽限期超时。
     */
    fun closeAfterFlush(delayMs: Long = 140L) {
        val scheduled = runCatching {
            scheduler.schedule({
                runCatching { close() }
            }, delayMs.coerceAtLeast(0L), TimeUnit.MILLISECONDS)
        }.isSuccess
        if (!scheduled) close()
    }

    private fun installIncomingChannel(channel: DataChannel) {
        val installed = synchronized(stateLock) {
            if (closed) false else {
                dataChannel = channel
                true
            }
        }
        if (!installed) {
            spawnTeardown(channel, null)
            return
        }
        val registered = runCatching { channel.registerObserver(channelObserver) }.isSuccess
        if (!registered) {
            Log.w(TAG, "registerObserver(incoming channel) failed")
            return
        }
        val open = synchronized(stateLock) {
            !closed && dataChannel === channel && channel.state() == DataChannel.State.OPEN
        }
        if (open) {
            val notifyConnected = synchronized(stateLock) {
                cancelDisconnectCheckLocked()
                markConnectedLocked()
            }
            if (notifyConnected) onConnected()
        }
    }

    private fun handleIceConnectionChange(newState: PeerConnection.IceConnectionState?) {
        var notifyConnected = false
        var failureMessage: String? = null
        var disconnectedMessage: String? = null
        var guestWaitingFailed = false
        synchronized(stateLock) {
            if (closed) return
            lastIceState = newState
            Log.i(TAG, "iceState=$newState connectedSent=$connectedSent guest=${localType == SessionDescription.Type.ANSWER}")
            when (newState) {
                PeerConnection.IceConnectionState.CONNECTED,
                PeerConnection.IceConnectionState.COMPLETED,
                -> {
                    cancelDisconnectCheckLocked()
                    notifyConnected = markConnectedLocked()
                }
                PeerConnection.IceConnectionState.FAILED -> {
                    if (connectedSent) {
                        scheduleDisconnectCheckLocked()
                    } else if (isGuestWaitingForHostLocked()) {
                        // 应答端在房主粘贴应答码前就会开始 ICE 检查，期间检查失败不能直接关闭
                        // 会话（否则应答二维码会消失）。保持应答页打开，等待房主侧稍后发起检查。
                        guestWaitingFailed = true
                    } else if (!failureSent) {
                        failureSent = true
                        failureMessage = "无法建立直连：当前网络限制较严格（如对称 NAT / 防火墙），请尝试切换 Wi-Fi/移动网络后重新生成邀请码"
                    }
                }
                PeerConnection.IceConnectionState.CLOSED -> {
                    if (!failureSent) {
                        failureSent = true
                        if (connectedSent) disconnectedMessage = "连接已关闭"
                        else failureMessage = "连接已关闭"
                    }
                }
                PeerConnection.IceConnectionState.DISCONNECTED -> {
                    if (connectedSent) scheduleDisconnectCheckLocked()
                }
                else -> Unit
            }
        }
        if (guestWaitingFailed) Log.w(TAG, "guest ICE failed before host accepted answer; keep answer ready")
        if (notifyConnected) onConnected()
        failureMessage?.let(onFailure)
        disconnectedMessage?.let(onDisconnected)
    }

    private fun handleConnectionChange(newState: PeerConnection.PeerConnectionState?) {
        var notifyConnected = false
        var failureMessage: String? = null
        var disconnectedMessage: String? = null
        var guestWaitingFailed = false
        synchronized(stateLock) {
            if (closed) return
            lastPeerState = newState
            Log.i(TAG, "peerState=$newState connectedSent=$connectedSent guest=${localType == SessionDescription.Type.ANSWER}")
            when (newState) {
                PeerConnection.PeerConnectionState.CONNECTED -> {
                    cancelDisconnectCheckLocked()
                    notifyConnected = markConnectedLocked()
                }
                PeerConnection.PeerConnectionState.FAILED -> {
                    if (connectedSent) {
                        scheduleDisconnectCheckLocked()
                    } else if (isGuestWaitingForHostLocked()) {
                        guestWaitingFailed = true
                    } else if (!failureSent) {
                        failureSent = true
                        failureMessage = "无法建立直连：当前网络限制较严格（如对称 NAT / 防火墙），请尝试切换 Wi-Fi/移动网络后重新生成邀请码"
                    }
                }
                PeerConnection.PeerConnectionState.CLOSED -> {
                    if (!failureSent) {
                        if (connectedSent) {
                            failureSent = true
                            disconnectedMessage = "连接已关闭"
                        } else if (!expectedAnswer) {
                            failureSent = true
                            failureMessage = "连接已关闭"
                        }
                    }
                }
                PeerConnection.PeerConnectionState.DISCONNECTED -> {
                    if (connectedSent) scheduleDisconnectCheckLocked()
                }
                else -> Unit
            }
        }
        if (guestWaitingFailed) Log.w(TAG, "guest peer connection failed before host accepted answer; keep answer ready")
        if (notifyConnected) onConnected()
        failureMessage?.let(onFailure)
        disconnectedMessage?.let(onDisconnected)
    }

    private fun isGuestWaitingForHostLocked(): Boolean {
        return localType == SessionDescription.Type.ANSWER && !connectedSent
    }

    private fun ensurePeerConnection(): PeerConnection? {
        synchronized(initLock) {
            val existing = synchronized(stateLock) { if (closed) null else peerConnection }
            if (existing != null) return existing
            if (isClosed()) return null
            val pc = try {
                val factory = FactoryHolder.get(appContext)
                val config = PeerConnection.RTCConfiguration(ICE_SERVER_URLS.map { url ->
                    PeerConnection.IceServer.builder(url).createIceServer()
                })
                config.sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
                config.continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_ONCE
                factory.createPeerConnection(config, pcObserver)
            } catch (error: Throwable) {
                Log.w(TAG, "createPeerConnection failed", error)
                null
            }
            if (pc == null) {
                fireFailure("WebRTC 初始化失败")
                return null
            }
            val installed = synchronized(stateLock) {
                if (closed) false else {
                    peerConnection = pc
                    true
                }
            }
            if (!installed) {
                spawnTeardown(null, pc)
                return null
            }
            return pc
        }
    }

    private fun onLocalDescriptionCreated(
        pc: PeerConnection,
        sdp: SessionDescription?,
        type: SessionDescription.Type,
    ) {
        if (sdp == null || sdp.description.isBlank()) {
            fireFailure("生成连接信息失败")
            return
        }
        val sdpText = sdp.description
        val proceed = synchronized(stateLock) {
            if (closed) false else {
                localType = type
                localSdp = sdpText
                true
            }
        }
        if (!proceed) return
        val observer = object : SimpleSdpObserver() {
            override fun onSetSuccess() {
                var remoteToAdd: List<IceCandidate> = emptyList()
                var signal: TogetherP2PSignal? = null
                synchronized(stateLock) {
                    if (!closed) {
                        localDescriptionSet = true
                        if (pendingRemoteAfterLocalDescription.isNotEmpty()) {
                            remoteToAdd = pendingRemoteAfterLocalDescription
                            pendingRemoteAfterLocalDescription = emptyList()
                        }
                        armGatherTimeoutLocked()
                        signal = takeSignalToDeliverLocked()
                    }
                }
                // 应答端：本地 Answer 生效后再加入房主候选并主动发起 ICE 检查，打开本端 NAT 映射。
                if (remoteToAdd.isNotEmpty()) addRemoteCandidates(pc, remoteToAdd)
                if (signal != null) onSignalReady(signal)
            }

            override fun onSetFailure(error: String?) {
                Log.w(TAG, "setLocalDescription failed: $error")
                fireFailure("设置本地连接信息失败")
            }
        }
        try {
            pc.setLocalDescription(observer, sdp)
        } catch (error: Throwable) {
            Log.w(TAG, "setLocalDescription threw", error)
            fireFailure("设置本地连接信息失败")
        }
    }

    private fun createAnswer(pc: PeerConnection) {
        if (isClosed()) return
        try {
            pc.createAnswer(
                object : SimpleSdpObserver() {
                    override fun onCreateSuccess(sdp: SessionDescription?) {
                        if (isClosed()) return
                        onLocalDescriptionCreated(
                            pc = pc,
                            sdp = sdp,
                            type = SessionDescription.Type.ANSWER,
                        )
                    }

                    override fun onCreateFailure(error: String?) {
                        Log.w(TAG, "createAnswer failed: $error")
                        fireFailure("生成应答失败")
                    }
                },
                MediaConstraints(),
            )
        } catch (error: Throwable) {
            Log.w(TAG, "createAnswer threw", error)
            fireFailure("生成应答失败")
        }
    }

    private fun setRemote(
        pc: PeerConnection,
        type: SessionDescription.Type,
        sdp: String,
        candidates: List<String>,
        onRemoteSet: () -> Unit,
    ) {
        if (sdp.isBlank()) {
            fireFailure("连接信息无效或已过期")
            return
        }
        val parsedCandidates = candidates.mapNotNull { parseCandidate(it) }
        val description = SessionDescription(type, sdp)
        val observer = object : SimpleSdpObserver() {
            override fun onSetSuccess() {
                if (isClosed()) return
                addRemoteCandidates(pc, parsedCandidates)
                if (!isClosed()) onRemoteSet()
            }

            override fun onSetFailure(error: String?) {
                Log.w(TAG, "setRemoteDescription failed: $error")
                fireFailure("连接信息无效或已过期")
            }
        }
        try {
            pc.setRemoteDescription(observer, description)
        } catch (error: Throwable) {
            Log.w(TAG, "setRemoteDescription threw", error)
            fireFailure("连接信息无效或已过期")
        }
    }

    private fun addRemoteCandidates(pc: PeerConnection, candidates: List<IceCandidate>) {
        if (candidates.isEmpty()) {
            Log.w(TAG, "no remote ICE candidates to add")
            return
        }
        var added = 0
        candidates.forEachIndexed { index, candidate ->
            if (isClosed()) return
            val ok = runCatching { pc.addIceCandidate(candidate) }.getOrElse { error ->
                // 日志不输出候选 SDP（含 IP/端口），只记录索引和异常类型，保护地址隐私。
                Log.w(TAG, "addIceCandidate threw at index=$index (${error.javaClass.simpleName})")
                false
            }
            if (ok) {
                added++
            } else {
                Log.w(TAG, "addIceCandidate rejected at index=$index")
            }
        }
        Log.i(TAG, "remote ICE candidates added $added/${candidates.size}")
    }

    private fun armGatherTimeoutLocked() {
        if (gatherTimeoutArmed) return
        gatherTimeoutArmed = true
        scheduleGatherTimer(GATHER_TIMEOUT_MS)
    }

    private fun armSignalDeadlineLocked(message: String) {
        runCatching {
            scheduler.schedule({
                val shouldNotify = synchronized(stateLock) {
                    if (closed || signalSent || failureSent) false else {
                        failureSent = true
                        true
                    }
                }
                if (shouldNotify) {
                    Log.w(TAG, "signal deadline reached before local signal was ready")
                    onFailure(message)
                }
            }, SIGNAL_DEADLINE_MS, TimeUnit.MILLISECONDS)
        }.onFailure {
            Log.w(TAG, "schedule signal deadline failed", it)
        }
    }

    private fun scheduleGatherTimer(delayMs: Long) {
        runCatching {
            scheduler.schedule({
                val signal = synchronized(stateLock) {
                    if (closed || signalSent || gatheringComplete) null
                    else {
                        gatheringComplete = true
                        takeSignalToDeliverLocked()
                    }
                }
                if (signal != null) onSignalReady(signal)
            }, delayMs, TimeUnit.MILLISECONDS)
        }.onFailure {
            Log.w(TAG, "schedule gather timer failed", it)
        }
    }

    private fun armConnectTimeoutLocked() {
        val token = ++connectTimeoutToken
        runCatching {
            scheduler.schedule({
                val timedOut = synchronized(stateLock) {
                    if (!closed && !failureSent && !connectedSent && token == connectTimeoutToken) {
                        failureSent = true
                        true
                    } else {
                        false
                    }
                }
                if (timedOut) onFailure("连接超时：未能打通点对点直连，请重新生成邀请码和应答码后重试")
            }, CONNECT_TIMEOUT_MS, TimeUnit.MILLISECONDS)
        }.onFailure {
            Log.w(TAG, "schedule connect timeout failed", it)
        }
    }

    private fun cancelDisconnectCheckLocked() {
        disconnectCheckPending = false
        disconnectToken++
    }

    private fun scheduleDisconnectCheckLocked() {
        if (closed || failureSent || disconnectCheckPending) return
        disconnectCheckPending = true
        val token = ++disconnectToken
        runCatching {
            scheduler.schedule({
                val message = synchronized(stateLock) {
                    if (token != disconnectToken) {
                        null
                    } else {
                        disconnectCheckPending = false
                        if (closed || failureSent) {
                            null
                        } else {
                            val channelOpen = dataChannel?.state() == DataChannel.State.OPEN
                            val transportConnected =
                                lastPeerState == PeerConnection.PeerConnectionState.CONNECTED ||
                                    lastIceState == PeerConnection.IceConnectionState.CONNECTED ||
                                    lastIceState == PeerConnection.IceConnectionState.COMPLETED
                            if (!channelOpen || !transportConnected) {
                                failureSent = true
                                "连接已断开，对方可能已离线"
                            } else {
                                null
                            }
                        }
                    }
                }
                if (message != null) onDisconnected(message)
            }, DISCONNECT_GRACE_MS, TimeUnit.MILLISECONDS)
        }.onFailure {
            synchronized(stateLock) {
                if (token == disconnectToken) disconnectCheckPending = false
            }
        }
    }

    private fun markConnectedLocked(): Boolean {
        if (closed || connectedSent) return false
        if (dataChannel?.state() != DataChannel.State.OPEN) return false
        connectedSent = true
        connectTimeoutToken++
        return true
    }

    private fun takeSignalToDeliverLocked(): TogetherP2PSignal? {
        if (closed || signalSent || !localDescriptionSet || !gatheringComplete) return null
        val type = localType ?: return null
        val sdp = localSdp ?: return null
        if (localCode.isBlank()) return null
        val kind = when (type) {
            SessionDescription.Type.OFFER -> TogetherP2PSignal.KIND_OFFER
            SessionDescription.Type.ANSWER -> TogetherP2PSignal.KIND_ANSWER
            else -> return null
        }
        signalSent = true
        val selected = TogetherP2PCandidatePolicy.selectForSignal(localCandidates)
        val external = selected.count(TogetherP2PCandidatePolicy::isExternallyReachable)
        val host = selected.size - external
        Log.i(TAG, "signal ready kind=$kind candidates=${selected.size} (external=$external host=$host)")
        return TogetherP2PSignal(
            kind = kind,
            code = localCode,
            name = localName,
            sdp = sdp,
            candidates = selected,
            token = localToken,
        )
    }

    private fun fireFailure(message: String) {
        val shouldNotify = synchronized(stateLock) {
            if (closed || failureSent) false else {
                failureSent = true
                true
            }
        }
        if (shouldNotify) onFailure(message)
    }

    private fun spawnTeardown(channel: DataChannel?, pc: PeerConnection?) {
        if (channel == null && pc == null) return
        val teardown = Runnable {
            runCatching { channel?.unregisterObserver() }
            runCatching { channel?.close() }
            runCatching { channel?.dispose() }
            runCatching { pc?.close() }
            runCatching { pc?.dispose() }
        }
        val thread = Thread(teardown, "TogetherWebRtcRelease")
        thread.isDaemon = true
        runCatching { thread.start() }.onFailure {
            Log.w(TAG, "start teardown thread failed", it)
            teardown.run()
        }
    }

    private fun isClosed(): Boolean = synchronized(stateLock) { closed }

    private fun encodeCandidate(candidate: IceCandidate): String {
        return "${candidate.sdpMid.orEmpty()}|${candidate.sdpMLineIndex}|${candidate.sdp}"
    }

    private fun parseCandidate(encoded: String): IceCandidate? {
        val parts = encoded.split('|', limit = 3)
        if (parts.size != 3) return null
        val mid = parts[0].takeIf { it.isNotEmpty() }
        val index = parts[1].toIntOrNull() ?: return null
        val sdp = parts[2]
        if (sdp.isBlank()) return null
        return IceCandidate(mid, index, sdp)
    }

    private open class SimpleSdpObserver : SdpObserver {
        override fun onCreateSuccess(sdp: SessionDescription?) = Unit
        override fun onSetSuccess() = Unit
        override fun onCreateFailure(error: String?) = Unit
        override fun onSetFailure(error: String?) = Unit
    }

    internal object FactoryHolder {
        private var initialized = false
        private var factory: PeerConnectionFactory? = null

        @Synchronized
        fun get(context: Context): PeerConnectionFactory {
            factory?.let { return it }
            if (!initialized) {
                PeerConnectionFactory.initialize(
                    PeerConnectionFactory.InitializationOptions.builder(context)
                        .setEnableInternalTracer(false)
                        .createInitializationOptions(),
                )
                initialized = true
            }
            val created = PeerConnectionFactory.builder().createPeerConnectionFactory()
            factory = created
            return created
        }
    }

    companion object {
        private const val TAG = "TogetherWebRtc"
        private const val CHANNEL_LABEL = "aura-together"
        private const val MAX_CANDIDATES = 24
        private const val MAX_MESSAGE_BYTES = 16_000
        private const val MAX_INCOMING_MESSAGE_BYTES = 24_000
        private const val MAX_BUFFERED_BYTES = 48_000L
        private const val SIGNAL_DEADLINE_MS = 6_000L
        // 没有任何外网候选时的兜底等待；正常情况下收到外网候选后几百毫秒内就会出码。
        private const val GATHER_TIMEOUT_MS = 2_000L
        // 首个 IPv4 外网候选到达后再留一小段窗口收集 IPv6/其他 STUN 候选，避免只拿到单一协议栈；
        // 若只先到 IPv6 外网候选，则最多再等 800ms 给 IPv4 srflx 留机会。
        private const val EARLY_V4_DELIVER_DELAY_MS = 280L
        private const val EARLY_V6_ONLY_DELIVER_DELAY_MS = 800L
        private const val CONNECT_TIMEOUT_MS = 20_000L
        private const val DISCONNECT_GRACE_MS = 7_000L
        private val ICE_SERVER_URLS = listOf(
            "stun:stun.miwifi.com:3478",
            "stun:stun.chat.bilibili.com:3478",
            "stun:stun.qq.com:3478",
            "stun:stun.l.google.com:19302",
            "stun:stun.cloudflare.com:3478",
        )

        /** 打开一起听面板/更多面板时在后台预热 WebRTC 工厂，真正点击生成邀请/应答时不用再等原生初始化。 */
        fun warmUp(context: Context) {
            runCatching { FactoryHolder.get(context.applicationContext) }
                .onFailure { Log.w(TAG, "warmUp failed", it) }
        }
    }
}