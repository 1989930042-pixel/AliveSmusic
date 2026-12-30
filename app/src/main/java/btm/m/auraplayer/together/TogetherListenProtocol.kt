// SPDX-License-Identifier: AGPL-3.0-or-later
package btm.m.auraplayer.together

import btm.m.auraplayer.data.Song
import org.json.JSONArray
import org.json.JSONObject
import java.util.Base64
import kotlin.math.abs

internal const val TOGETHER_NSD_TYPE = "_alivetogether._tcp."
internal const val TOGETHER_SERVICE_PREFIX = "AliveTogether-"
internal const val TOGETHER_HOST_ID = "host"
internal const val TOGETHER_ME_ID = "me"
internal const val TOGETHER_MAX_P2P_GUESTS = 4
internal const val TOGETHER_MAX_CONTROL_ID_LENGTH = 64
internal const val TOGETHER_KICKED_MESSAGE = "{\"type\":\"kicked\"}"
internal const val TOGETHER_MAX_QUEUE_SONGS = 150
internal const val TOGETHER_QUEUE_CHUNK_CHARS = 8000
internal const val TOGETHER_MAX_QUEUE_CHUNKS = 160
internal const val TOGETHER_PENDING_INVITE_TTL_MS = 10L * 60L * 1000L
/** 吸收自房间令牌方案的漂移策略：<1.2s 不处理，1.2~4s 等周期校准，>4s 立即对齐。 */
internal const val TOGETHER_DRIFT_IGNORE_MS = 1_200L
internal const val TOGETHER_DRIFT_HARD_MS = 4_000L
internal const val TOGETHER_DRIFT_CALIBRATION_INTERVAL_MS = 15_000L

internal fun togetherServiceName(code: String): String = "$TOGETHER_SERVICE_PREFIX$code"

internal fun togetherRoomCodeFromServiceName(name: String): String? {
    if (!name.startsWith(TOGETHER_SERVICE_PREFIX)) return null
    return name.removePrefix(TOGETHER_SERVICE_PREFIX).takeIf { it.matches(Regex("[0-9]{6}")) }
}

/** 一起听快照里携带的歌曲信息；只同步在线歌曲，接收端用自己的账号/音源重新取流。 */
internal data class TogetherSongDto(
    val id: Long,
    val title: String,
    val artist: String,
    val album: String,
    val albumId: Long,
    val artistId: Long,
    val duration: Long,
    val uri: String,
    val artwork: String,
    val cloud: Boolean,
    val provider: String,
    val albumRemoteId: String,
    val addedBy: String = "",
) {
    fun toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("title", title)
        .put("artist", artist)
        .put("album", album)
        .put("albumId", albumId)
        .put("artistId", artistId)
        .put("duration", duration)
        .put("uri", uri)
        .put("artwork", artwork)
        .put("cloud", cloud)
        .put("provider", provider)
        .put("albumRemoteId", albumRemoteId)
        .put("addedBy", addedBy.trim().take(24))

    fun toSong(): Song = Song(
        id = id,
        title = title,
        artist = artist,
        album = album,
        albumId = albumId,
        artistId = artistId,
        duration = duration,
        uri = uri,
        artwork = artwork,
        cloud = cloud,
        provider = provider,
        albumRemoteId = albumRemoteId,
    )

    companion object {
        fun fromSong(song: Song): TogetherSongDto = TogetherSongDto(
            id = song.id,
            title = song.title,
            artist = song.artist,
            album = song.album,
            albumId = song.albumId,
            artistId = song.artistId,
            duration = song.duration,
            uri = song.uri,
            artwork = song.artwork,
            cloud = song.cloud,
            provider = song.provider,
            albumRemoteId = song.albumRemoteId,
        )

        fun fromJson(json: JSONObject): TogetherSongDto? {
            // 只接受在线歌曲，并限制各字段长度，避免异常/恶意快照把超大字符串带进播放层。
            if (!json.optBoolean("cloud", false)) return null
            val id = json.optLong("id")
            val title = json.optString("title").trim().take(MAX_TITLE_LENGTH)
            val uri = json.optString("uri").trim().take(MAX_URI_LENGTH)
            if (id < 0L || title.isEmpty() || uri.isEmpty()) return null
            return TogetherSongDto(
                id = id,
                title = title,
                artist = json.optString("artist").trim().take(MAX_ARTIST_LENGTH),
                album = json.optString("album").trim().take(MAX_ALBUM_LENGTH),
                albumId = json.optLong("albumId").coerceAtLeast(0L),
                artistId = json.optLong("artistId").coerceAtLeast(0L),
                duration = json.optLong("duration").coerceIn(0L, MAX_DURATION_MS),
                uri = uri,
                artwork = json.optString("artwork").trim().take(MAX_URI_LENGTH),
                cloud = true,
                provider = json.optString("provider").trim().take(MAX_PROVIDER_LENGTH),
                albumRemoteId = json.optString("albumRemoteId").trim().take(MAX_REMOTE_ID_LENGTH),
                addedBy = json.optString("addedBy").trim().take(MAX_ADDED_BY_LENGTH),
            )
        }

        private const val MAX_TITLE_LENGTH = 200
        private const val MAX_ARTIST_LENGTH = 120
        private const val MAX_ALBUM_LENGTH = 200
        private const val MAX_URI_LENGTH = 2048
        private const val MAX_PROVIDER_LENGTH = 32
        private const val MAX_REMOTE_ID_LENGTH = 128
        private const val MAX_ADDED_BY_LENGTH = 24
        private const val MAX_DURATION_MS = 24L * 60 * 60 * 1000
    }
}

internal data class TogetherMember(
    val id: String,
    val name: String,
    val isHost: Boolean = false,
    val buffering: Boolean = false,
)

internal data class TogetherSnapshot(
    val song: TogetherSongDto? = null,
    val positionMs: Long = 0L,
    val playing: Boolean = false,
    val hostName: String = "",
    val members: List<TogetherMember> = emptyList(),
    val localOnly: Boolean = false,
) {
    fun toJson(): JSONObject = JSONObject()
        .put("type", "snapshot")
        .put("song", song?.toJson() ?: JSONObject.NULL)
        .put("positionMs", positionMs)
        .put("playing", playing)
        .put("hostName", hostName)
        .put("localOnly", localOnly)
        .put("members", JSONArray().apply {
            members.forEach { member ->
                put(
                    JSONObject()
                        .put("id", member.id)
                        .put("name", member.name)
                        .put("host", member.isHost)
                        .put("buffering", member.buffering),
                )
            }
        })

    companion object {
        fun fromJson(json: JSONObject): TogetherSnapshot? {
            if (json.optString("type") != "snapshot") return null
            val rawSong = json.optJSONObject("song")
            val parsedSong = rawSong?.let(TogetherSongDto::fromJson)
            // 歌曲字段异常时按“仅本地可播”处理，既不会误播，也不会让整条同步停摆。
            val localOnly = json.optBoolean("localOnly") || (rawSong != null && parsedSong == null)
            val song = if (localOnly) null else parsedSong
            val members = buildList {
                val array = json.optJSONArray("members")
                if (array != null) {
                    val count = minOf(array.length(), MAX_SNAPSHOT_MEMBERS)
                    for (i in 0 until count) {
                        val item = array.optJSONObject(i) ?: continue
                        val id = item.optString("id").trim().take(32)
                        if (id.isEmpty()) continue
                        add(
                            TogetherMember(
                                id = id,
                                name = sanitizeTogetherName(item.optString("name"), "朋友"),
                                isHost = item.optBoolean("host"),
                                buffering = item.optBoolean("buffering", false),
                            ),
                        )
                    }
                }
            }
            return TogetherSnapshot(
                song = song,
                positionMs = json.optLong("positionMs").coerceIn(0L, MAX_SNAPSHOT_POSITION_MS),
                playing = json.optBoolean("playing") && song != null,
                hostName = json.optString("hostName").trim().replace(Regex("\\s+"), " ").take(24),
                members = members,
                localOnly = localOnly,
            )
        }

        private const val MAX_SNAPSHOT_MEMBERS = 16
        private const val MAX_SNAPSHOT_POSITION_MS = 24L * 60 * 60 * 1000
    }
}

/** 跨网朋友端允许发送的最小控制集：只开放暂停/播放与「加入下一首」点歌。 */
internal sealed interface TogetherControlRequest {
    val id: String

    data class SetPlaying(override val id: String, val playing: Boolean) : TogetherControlRequest
    data class QueueNext(override val id: String, val song: TogetherSongDto) : TogetherControlRequest
}

internal fun parseTogetherControlRequest(json: JSONObject): TogetherControlRequest? {
    if (json.optString("type") != "control") return null
    val id = json.optString("id").trim()
    if (id.isEmpty() || id.length > TOGETHER_MAX_CONTROL_ID_LENGTH) return null
    return when (json.optString("action")) {
        "set_playing" -> TogetherControlRequest.SetPlaying(id, json.optBoolean("playing", false))
        "queue_next" -> json.optJSONObject("song")
            ?.let(TogetherSongDto::fromJson)
            ?.let { TogetherControlRequest.QueueNext(id, it) }
        else -> null
    }
}

internal fun togetherControlAckJson(id: String, ok: Boolean, error: String = ""): String = JSONObject()
    .put("type", "control_ack")
    .put("id", id.trim().take(TOGETHER_MAX_CONTROL_ID_LENGTH))
    .put("ok", ok)
    .put("error", error.trim().take(120))
    .toString()

internal data class TogetherRoom(
    val code: String,
    val hostName: String,
    val host: String,
    val port: Int,
)

internal fun sanitizeTogetherName(raw: String, fallback: String = "朋友"): String =
    raw.trim().replace(Regex("\\s+"), " ").take(24).ifBlank { fallback }

internal const val TOGETHER_LAN_QR_PREFIX = "aura-together-lan:1:"

internal fun encodeTogetherLanRoom(code: String, host: String, port: Int, hostName: String): String {
    val payload = JSONObject()
        .put("c", code.trim())
        .put("h", host.trim())
        .put("p", port)
        .put("n", sanitizeTogetherName(hostName, "房主"))
    val encoded = Base64.getUrlEncoder().withoutPadding()
        .encodeToString(payload.toString().toByteArray(Charsets.UTF_8))
    return TOGETHER_LAN_QR_PREFIX + encoded
}

internal fun decodeTogetherLanRoom(raw: String): TogetherRoom? {
    val trimmed = raw.trim()
    if (!trimmed.startsWith(TOGETHER_LAN_QR_PREFIX)) return null
    val encoded = trimmed.removePrefix(TOGETHER_LAN_QR_PREFIX)
    if (encoded.isEmpty() || encoded.length > TOGETHER_MAX_LAN_QR_CHARS) return null
    val payload = runCatching {
        String(Base64.getUrlDecoder().decode(encoded), Charsets.UTF_8)
    }.getOrNull() ?: return null
    val json = runCatching { JSONObject(payload) }.getOrNull() ?: return null
    val code = json.optString("c").trim()
    if (!Regex("^\\d{6}$").matches(code)) return null
    val host = json.optString("h").trim()
    if (host.isEmpty() || host.length > 64 || !Regex("^[0-9a-zA-Z.:-]+$").matches(host)) return null
    val port = json.optInt("p", -1)
    if (port !in 1..65_535) return null
    val name = sanitizeTogetherName(json.optString("n"), "房主")
    return TogetherRoom(code, name, host, port)
}

internal const val TOGETHER_MAX_LAN_QR_CHARS = 1024


internal enum class TogetherDriftAction {
    IGNORE,
    CALIBRATE,
    SEEK,
}

internal fun togetherDriftAction(driftMs: Long, sinceLastCalibrationMs: Long): TogetherDriftAction {
    val distance = abs(driftMs)
    return when {
        distance > TOGETHER_DRIFT_HARD_MS -> TogetherDriftAction.SEEK
        distance > TOGETHER_DRIFT_IGNORE_MS &&
            sinceLastCalibrationMs >= TOGETHER_DRIFT_CALIBRATION_INTERVAL_MS -> TogetherDriftAction.CALIBRATE
        else -> TogetherDriftAction.IGNORE
    }
}

internal fun togetherPendingInviteExpired(ageMs: Long): Boolean = ageMs >= TOGETHER_PENDING_INVITE_TTL_MS

/** 房主队列同步分片：队列只在变化时通过分片消息下发，避免心跳快照反复携带整份列表。 */
internal data class TogetherQueueSyncChunk(
    val queueId: String,
    val chunk: Int,
    val total: Int,
    val data: String,
) {
    fun toJson(): JSONObject = JSONObject()
        .put("type", "queue_sync")
        .put("queueId", queueId)
        .put("chunk", chunk)
        .put("total", total)
        .put("data", data)

    companion object {
        fun fromJson(json: JSONObject): TogetherQueueSyncChunk? {
            if (json.optString("type") != "queue_sync") return null
            val queueId = json.optString("queueId").trim()
            if (queueId.isEmpty() || queueId.length > TOGETHER_MAX_CONTROL_ID_LENGTH) return null
            val total = json.optInt("total", 0)
            val chunk = json.optInt("chunk", -1)
            val data = json.optString("data")
            if (total !in 1..TOGETHER_MAX_QUEUE_CHUNKS) return null
            if (chunk !in 0 until total) return null
            if (data.isEmpty() || data.length > TOGETHER_QUEUE_CHUNK_CHARS + 8) return null
            if (!data.all { it.isLetterOrDigit() || it == '-' || it == '_' || it == '=' }) return null
            return TogetherQueueSyncChunk(queueId = queueId, chunk = chunk, total = total, data = data)
        }
    }
}

internal fun encodeTogetherQueueSyncChunks(
    queueId: String,
    songs: List<TogetherSongDto>,
    chunkChars: Int = TOGETHER_QUEUE_CHUNK_CHARS,
): List<String> {
    val safeQueueId = queueId.trim().take(TOGETHER_MAX_CONTROL_ID_LENGTH)
    if (safeQueueId.isEmpty() || songs.isEmpty()) return emptyList()
    val bounded = songs.take(TOGETHER_MAX_QUEUE_SONGS)
    val payload = JSONArray().apply { bounded.forEach { put(it.toJson()) } }.toString()
    val encoded = Base64.getUrlEncoder().withoutPadding()
        .encodeToString(payload.toByteArray(Charsets.UTF_8))
    val partSize = chunkChars.coerceIn(256, TOGETHER_QUEUE_CHUNK_CHARS)
    val parts = encoded.chunked(partSize)
    if (parts.isEmpty() || parts.size > TOGETHER_MAX_QUEUE_CHUNKS) return emptyList()
    return parts.mapIndexed { index, part ->
        TogetherQueueSyncChunk(queueId = safeQueueId, chunk = index, total = parts.size, data = part)
            .toJson()
            .toString()
    }
}

internal fun decodeTogetherQueueSyncPayload(encoded: String): List<TogetherSongDto>? {
    if (encoded.isEmpty() || encoded.length > TOGETHER_QUEUE_CHUNK_CHARS * TOGETHER_MAX_QUEUE_CHUNKS) return null
    return runCatching {
        val bytes = Base64.getUrlDecoder().decode(encoded)
        val array = JSONArray(String(bytes, Charsets.UTF_8))
        val count = minOf(array.length(), TOGETHER_MAX_QUEUE_SONGS)
        buildList {
            for (i in 0 until count) {
                val item = array.optJSONObject(i) ?: continue
                TogetherSongDto.fromJson(item)?.let(::add)
            }
        }
    }.getOrNull()?.takeIf { it.isNotEmpty() }
}


internal const val TOGETHER_MAX_QUEUE_OPS = 64

internal sealed interface TogetherQueueOp {
    data class Remove(val index: Int, val count: Int) : TogetherQueueOp
    data class Insert(val index: Int, val songs: List<TogetherSongDto>) : TogetherQueueOp
}

internal data class TogetherQueueDelta(
    val queueId: String,
    val ops: List<TogetherQueueOp>,
) {
    fun toJson(): JSONObject = JSONObject()
        .put("type", "queue_delta")
        .put("queueId", queueId)
        .put("ops", JSONArray().apply {
            ops.forEach { op ->
                when (op) {
                    is TogetherQueueOp.Remove -> put(
                        JSONObject()
                            .put("op", "remove")
                            .put("index", op.index)
                            .put("count", op.count),
                    )
                    is TogetherQueueOp.Insert -> put(
                        JSONObject()
                            .put("op", "insert")
                            .put("index", op.index)
                            .put("songs", JSONArray().apply { op.songs.forEach { put(it.toJson()) } }),
                    )
                }
            }
        })

    companion object {
        fun fromJson(json: JSONObject): TogetherQueueDelta? {
            if (json.optString("type") != "queue_delta") return null
            val queueId = json.optString("queueId").trim()
            if (queueId.isEmpty() || queueId.length > TOGETHER_MAX_CONTROL_ID_LENGTH) return null
            val array = json.optJSONArray("ops") ?: return null
            if (array.length() <= 0 || array.length() > TOGETHER_MAX_QUEUE_OPS) return null
            val ops = buildList {
                for (i in 0 until array.length()) {
                    val item = array.optJSONObject(i) ?: return null
                    when (item.optString("op")) {
                        "remove" -> {
                            val index = item.optInt("index", -1)
                            val count = item.optInt("count", -1)
                            if (index < 0 || count <= 0 || count > TOGETHER_MAX_QUEUE_SONGS) return null
                            add(TogetherQueueOp.Remove(index, count))
                        }
                        "insert" -> {
                            val index = item.optInt("index", -1)
                            val songsArray = item.optJSONArray("songs") ?: return null
                            if (index < 0 || songsArray.length() <= 0 || songsArray.length() > TOGETHER_MAX_QUEUE_SONGS) return null
                            val songs = ArrayList<TogetherSongDto>(songsArray.length())
                            for (j in 0 until songsArray.length()) {
                                val songJson = songsArray.optJSONObject(j) ?: return null
                                val song = TogetherSongDto.fromJson(songJson) ?: return null
                                songs.add(song)
                            }
                            add(TogetherQueueOp.Insert(index, songs))
                        }
                        else -> return null
                    }
                }
            }
            return TogetherQueueDelta(queueId, ops)
        }
    }
}

/** 把队列变化折算为一次中间段替换；无变化返回空列表，变化过大返回 null 让调用方回退整包同步。 */
internal fun planTogetherQueueDelta(
    old: List<TogetherSongDto>,
    new: List<TogetherSongDto>,
): List<TogetherQueueOp>? {
    if (old.size > TOGETHER_MAX_QUEUE_SONGS || new.size > TOGETHER_MAX_QUEUE_SONGS) return null
    if (old == new) return emptyList()
    var prefix = 0
    while (prefix < old.size && prefix < new.size && old[prefix] == new[prefix]) prefix++
    var suffix = 0
    while (suffix < old.size - prefix && suffix < new.size - prefix &&
        old[old.size - 1 - suffix] == new[new.size - 1 - suffix]
    ) {
        suffix++
    }
    val removed = old.size - prefix - suffix
    val inserted = new.subList(prefix, new.size - suffix).toList()
    if (removed > TOGETHER_MAX_QUEUE_SONGS || inserted.size > TOGETHER_MAX_QUEUE_SONGS) return null
    val ops = ArrayList<TogetherQueueOp>(2)
    if (removed > 0) ops.add(TogetherQueueOp.Remove(prefix, removed))
    if (inserted.isNotEmpty()) ops.add(TogetherQueueOp.Insert(prefix, inserted))
    if (ops.size > TOGETHER_MAX_QUEUE_OPS) return null
    return ops
}

internal fun applyTogetherQueueDelta(
    current: List<TogetherSongDto>,
    delta: TogetherQueueDelta,
): List<TogetherSongDto>? {
    if (current.size > TOGETHER_MAX_QUEUE_SONGS) return null
    val list = ArrayList(current)
    for (op in delta.ops) {
        when (op) {
            is TogetherQueueOp.Remove -> {
                if (op.index < 0 || op.count <= 0 || op.index + op.count > list.size) return null
                repeat(op.count) { if (op.index < list.size) list.removeAt(op.index) else return null }
            }
            is TogetherQueueOp.Insert -> {
                if (op.index < 0 || op.index > list.size || op.songs.isEmpty()) return null
                if (list.size + op.songs.size > TOGETHER_MAX_QUEUE_SONGS) return null
                list.addAll(op.index, op.songs)
            }
        }
    }
    return list
}

internal fun togetherPingJson(id: String, sentAtUptime: Long): String = JSONObject()
    .put("type", "ping")
    .put("id", id.take(TOGETHER_MAX_CONTROL_ID_LENGTH))
    .put("t", sentAtUptime)
    .toString()

internal fun togetherPongJson(id: String, sentAtUptime: Long): String = JSONObject()
    .put("type", "pong")
    .put("id", id.take(TOGETHER_MAX_CONTROL_ID_LENGTH))
    .put("t", sentAtUptime)
    .toString()
