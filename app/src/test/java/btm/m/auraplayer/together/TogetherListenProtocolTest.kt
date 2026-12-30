package btm.m.auraplayer.together

import btm.m.auraplayer.data.PROVIDER_SODA
import btm.m.auraplayer.data.Song
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TogetherListenProtocolTest {
    @Test
    fun snapshotRoundTripKeepsCloudSongAndMembers() {
        val song = Song(
            id = 12345678901L,
            title = "晴天",
            artist = "周杰伦",
            album = "叶惠美",
            albumId = 42L,
            artistId = 7L,
            duration = 269_000L,
            uri = "aura://soda/12345678901",
            artwork = "https://img.example/cover.jpg",
            cloud = true,
            provider = PROVIDER_SODA,
            albumRemoteId = "album-42",
        )
        val snapshot = TogetherSnapshot(
            song = TogetherSongDto.fromSong(song),
            positionMs = 42_000L,
            playing = true,
            hostName = "房主的手机",
            members = listOf(
                TogetherMember("host", "房主的手机", isHost = true),
                TogetherMember("guest0", "朋友的手机"),
            ),
            localOnly = false,
        )
        val restored = TogetherSnapshot.fromJson(snapshot.toJson())
        assertNotNull(restored)
        restored!!
        assertEquals(42_000L, restored.positionMs)
        assertTrue(restored.playing)
        assertEquals("房主的手机", restored.hostName)
        assertEquals(2, restored.members.size)
        assertTrue(restored.members[0].isHost)
        assertFalse(restored.members[1].isHost)
        val restoredSong = restored.song!!.toSong()
        assertEquals(song.key, restoredSong.key)
        assertEquals(song.title, restoredSong.title)
        assertEquals(song.artwork, restoredSong.artwork)
        assertEquals(song.duration, restoredSong.duration)
        assertEquals(PROVIDER_SODA, restoredSong.provider)
        assertEquals("album-42", restoredSong.albumRemoteId)
    }

    @Test
    fun emptySnapshotAndLocalOnlyFlagRoundTrip() {
        val snapshot = TogetherSnapshot(
            song = null,
            positionMs = 0L,
            playing = false,
            hostName = "房主",
            members = listOf(TogetherMember("host", "房主", isHost = true)),
            localOnly = true,
        )
        val restored = TogetherSnapshot.fromJson(snapshot.toJson())
        assertNotNull(restored)
        assertEquals(null, restored!!.song)
        assertTrue(restored.localOnly)
    }

    @Test
    fun serviceNameCarriesSixDigitRoomCode() {
        assertEquals("123456", togetherRoomCodeFromServiceName(togetherServiceName("123456")))
        assertNull(togetherRoomCodeFromServiceName("AliveTogether-12345"))
        assertNull(togetherRoomCodeFromServiceName("Other-123456"))
        assertFalse(togetherRoomCodeFromServiceName("AliveTogether-abcdef") != null)
    }

    @Test
    fun sanitizeNameFallsBackAndClampsLength() {
        assertEquals("朋友", sanitizeTogetherName("   "))
        assertEquals("a b", sanitizeTogetherName("a\n\tb"))
        assertEquals(24, sanitizeTogetherName("x".repeat(60)).length)
    }
    @Test
    fun snapshotClampsOversizedFieldsAndMemberCount() {
        val longText = "x".repeat(5_000)
        val json = JSONObject()
            .put("type", "snapshot")
            .put(
                "song",
                JSONObject()
                    .put("id", 7L)
                    .put("title", longText)
                    .put("artist", longText)
                    .put("album", longText)
                    .put("duration", Long.MAX_VALUE)
                    .put("uri", "aura://soda/7")
                    .put("artwork", longText)
                    .put("cloud", true)
                    .put("provider", longText)
                    .put("albumRemoteId", longText),
            )
            .put("positionMs", Long.MAX_VALUE)
            .put("playing", true)
            .put("hostName", "  " + "h".repeat(80))
            .put("localOnly", false)
            .put(
                "members",
                JSONArray().apply {
                    repeat(40) { index ->
                        put(JSONObject().put("id", "id-$index").put("name", "n".repeat(60)))
                    }
                },
            )
        val restored = TogetherSnapshot.fromJson(json)
        assertNotNull(restored)
        restored!!
        assertEquals(200, restored.song!!.title.length)
        assertEquals(120, restored.song!!.artist.length)
        assertEquals(2_048, restored.song!!.artwork.length)
        assertEquals(32, restored.song!!.provider.length)
        assertEquals(24L * 60 * 60 * 1000, restored.positionMs)
        assertEquals(24, restored.hostName.length)
        assertEquals(16, restored.members.size)
        assertEquals(24, restored.members[0].name.length)
        assertTrue(restored.playing)
    }

    @Test
    fun snapshotTreatsInvalidOrLocalSongAsLocalOnly() {
        val invalidCloud = JSONObject()
            .put("type", "snapshot")
            .put("song", JSONObject().put("id", 1L).put("title", "x").put("uri", "").put("cloud", true))
            .put("playing", true)
        val restoredInvalid = TogetherSnapshot.fromJson(invalidCloud)!!
        assertNull(restoredInvalid.song)
        assertTrue(restoredInvalid.localOnly)
        assertFalse(restoredInvalid.playing)

        val localSong = JSONObject()
            .put("type", "snapshot")
            .put("song", JSONObject().put("id", 1L).put("title", "本地").put("uri", "file:///a.mp3").put("cloud", false))
            .put("playing", true)
        val restoredLocal = TogetherSnapshot.fromJson(localSong)!!
        assertNull(restoredLocal.song)
        assertTrue(restoredLocal.localOnly)
        assertFalse(restoredLocal.playing)
    }

    @Test
    fun controlRequestOnlyAcceptsSetPlayingAndQueueNext() {
        val setPlaying = parseTogetherControlRequest(
            JSONObject()
                .put("type", "control")
                .put("id", "req-1")
                .put("action", "set_playing")
                .put("playing", false),
        )
        assertEquals(TogetherControlRequest.SetPlaying("req-1", false), setPlaying)

        val song = TogetherSongDto(
            id = 9L,
            title = "稻香",
            artist = "周杰伦",
            album = "魔杰座",
            albumId = 1L,
            artistId = 2L,
            duration = 223_000L,
            uri = "aura://soda/9",
            artwork = "",
            cloud = true,
            provider = "soda",
            albumRemoteId = "",
        )
        val queueNext = parseTogetherControlRequest(
            JSONObject()
                .put("type", "control")
                .put("id", "req-2")
                .put("action", "queue_next")
                .put("song", song.toJson()),
        )
        assertEquals(TogetherControlRequest.QueueNext("req-2", song), queueNext)

        // 只开放最小控制集：切歌、调音量、删队列、空/超长 requestId 均被拒绝。
        assertNull(parseTogetherControlRequest(JSONObject().put("type", "control").put("id", "r").put("action", "next")))
        assertNull(parseTogetherControlRequest(JSONObject().put("type", "control").put("id", "r").put("action", "set_volume").put("volume", 10)))
        assertNull(parseTogetherControlRequest(JSONObject().put("type", "control").put("id", "").put("action", "set_playing").put("playing", true)))
        assertNull(parseTogetherControlRequest(JSONObject().put("type", "control").put("id", "x".repeat(80)).put("action", "set_playing").put("playing", true)))
        assertNull(
            parseTogetherControlRequest(
                JSONObject()
                    .put("type", "control")
                    .put("id", "req-3")
                    .put("action", "queue_next")
                    .put("song", JSONObject().put("id", 1L).put("title", "本地").put("uri", "file:///a.mp3").put("cloud", false)),
            ),
        )
    }

    @Test
    fun controlAckRoundTripClampsError() {
        val ack = JSONObject(togetherControlAckJson(" req-1 ", false, "e".repeat(200)))
        assertEquals("control_ack", ack.optString("type"))
        assertEquals("req-1", ack.optString("id"))
        assertFalse(ack.optBoolean("ok"))
        assertEquals(120, ack.optString("error").length)
        assertEquals(4, TOGETHER_MAX_P2P_GUESTS)
    }

    @Test
    fun kickedMessageIsValidHostNotice() {
        val json = JSONObject(TOGETHER_KICKED_MESSAGE)
        assertEquals("kicked", json.optString("type"))
    }

    @Test
    fun queueSyncChunksRoundTripAndReassemble() {
        val songs = (1..6).map { i ->
            TogetherSongDto(
                id = 100L + i,
                title = "很长的在线歌曲标题「$i」".repeat(4),
                artist = "歌手$i",
                album = "专辑$i",
                albumId = i.toLong(),
                artistId = i.toLong(),
                duration = 180_000L + i,
                uri = "aura://soda/${100 + i}",
                artwork = "https://img.example/${100 + i}.jpg",
                cloud = true,
                provider = PROVIDER_SODA,
                albumRemoteId = "album-$i",
            )
        }
        val lines = encodeTogetherQueueSyncChunks("q-1", songs, chunkChars = 320)
        assertTrue(lines.size > 1)
        val chunks = lines.mapNotNull { TogetherQueueSyncChunk.fromJson(JSONObject(it)) }
        assertEquals(lines.size, chunks.size)
        assertEquals(chunks.size, chunks.first().total)
        val encoded = chunks.sortedBy { it.chunk }.joinToString("") { it.data }
        assertEquals(songs, decodeTogetherQueueSyncPayload(encoded))
        assertEquals(songs, decodeTogetherQueueSyncPayload(encoded)!!.take(songs.size))
    }

    @Test
    fun queueSyncRejectsMalformedChunks() {
        assertNull(TogetherQueueSyncChunk.fromJson(JSONObject().put("type", "snapshot").put("queueId", "q").put("chunk", 0).put("total", 1).put("data", "abc")))
        assertNull(TogetherQueueSyncChunk.fromJson(JSONObject().put("type", "queue_sync").put("queueId", "q").put("chunk", 0).put("total", 0).put("data", "abc")))
        assertNull(TogetherQueueSyncChunk.fromJson(JSONObject().put("type", "queue_sync").put("queueId", "q").put("chunk", 1).put("total", 1).put("data", "abc")))
        assertNull(TogetherQueueSyncChunk.fromJson(JSONObject().put("type", "queue_sync").put("queueId", "q").put("chunk", 0).put("total", 1).put("data", "not/base64!")))
        assertNull(TogetherQueueSyncChunk.fromJson(JSONObject().put("type", "queue_sync").put("queueId", "").put("chunk", 0).put("total", 1).put("data", "abc")))
        assertNull(decodeTogetherQueueSyncPayload(""))
        assertNull(decodeTogetherQueueSyncPayload("%%%"))
    }

    @Test
    fun driftStrategyMatchesRoomTokenTiers() {
        assertEquals(TogetherDriftAction.IGNORE, togetherDriftAction(800L, 60_000L))
        assertEquals(TogetherDriftAction.IGNORE, togetherDriftAction(-1_200L, 60_000L))
        assertEquals(TogetherDriftAction.IGNORE, togetherDriftAction(1_500L, 14_999L))
        assertEquals(TogetherDriftAction.CALIBRATE, togetherDriftAction(1_500L, 15_000L))
        assertEquals(TogetherDriftAction.CALIBRATE, togetherDriftAction(-4_000L, 15_000L))
        assertEquals(TogetherDriftAction.SEEK, togetherDriftAction(4_001L, 0L))
        assertEquals(TogetherDriftAction.SEEK, togetherDriftAction(-4_500L, 0L))
    }

    @Test
    fun pendingInviteExpiresAfterTtl() {
        assertFalse(togetherPendingInviteExpired(0L))
        assertFalse(togetherPendingInviteExpired(TOGETHER_PENDING_INVITE_TTL_MS - 1L))
        assertTrue(togetherPendingInviteExpired(TOGETHER_PENDING_INVITE_TTL_MS))
    }


    @Test
    fun memberBufferingRoundTripAndLegacyDefault() {
        val snapshot = TogetherSnapshot(
            song = null,
            positionMs = 0L,
            playing = false,
            hostName = "房主",
            members = listOf(
                TogetherMember("host", "房主", isHost = true),
                TogetherMember("g1", "朋友", buffering = true),
            ),
        )
        val parsed = TogetherSnapshot.fromJson(JSONObject(snapshot.toJson().toString()))!!
        assertEquals(listOf(false, true), parsed.members.map { it.buffering })
        val legacy = snapshot.toJson()
        legacy.getJSONArray("members").getJSONObject(1).remove("buffering")
        val parsedLegacy = TogetherSnapshot.fromJson(legacy)!!
        assertFalse(parsedLegacy.members[1].buffering)
    }

    @Test
    fun queueDeltaPlansAndAppliesInsertRemoveAndClear() {
        fun dto(i: Int) = TogetherSongDto(
            id = i.toLong(),
            title = "歌曲$i",
            artist = "歌手",
            album = "专辑",
            albumId = 0L,
            artistId = 0L,
            duration = 180_000L,
            uri = "aura://soda/$i",
            artwork = "",
            cloud = true,
            provider = PROVIDER_SODA,
            albumRemoteId = "",
        )
        val old = listOf(dto(1), dto(2), dto(3), dto(4))
        val inserted = listOf(dto(1), dto(2), dto(9), dto(3), dto(4))
        val insertOps = planTogetherQueueDelta(old, inserted)!!
        val insertJson = TogetherQueueDelta("q-1", insertOps).toJson()
        val parsed = TogetherQueueDelta.fromJson(JSONObject(insertJson.toString()))!!
        assertEquals(inserted, applyTogetherQueueDelta(old, parsed))

        val removed = listOf(dto(1), dto(4))
        val removeOps = planTogetherQueueDelta(inserted, removed)!!
        assertEquals(removed, applyTogetherQueueDelta(inserted, TogetherQueueDelta("q-1", removeOps)))

        val clear = TogetherQueueDelta("q-1", listOf(TogetherQueueOp.Remove(0, removed.size)))
        assertEquals(emptyList<TogetherSongDto>(), applyTogetherQueueDelta(removed, clear))

        val moved = listOf(dto(4), dto(2), dto(9), dto(3), dto(1))
        val moveOps = planTogetherQueueDelta(inserted, moved)!!
        assertEquals(moved, applyTogetherQueueDelta(inserted, TogetherQueueDelta("q-1", moveOps)))
    }

    @Test
    fun queueDeltaRejectsInvalidBoundsAndPayload() {
        val one = TogetherSongDto(
            id = 1L, title = "a", artist = "b", album = "c",
            albumId = 0L, artistId = 0L, duration = 1L,
            uri = "aura://soda/1", artwork = "", cloud = true, provider = PROVIDER_SODA,
            albumRemoteId = "",
        )
        val invalidRemove = TogetherQueueDelta("q", listOf(TogetherQueueOp.Remove(0, 2)))
        assertNull(applyTogetherQueueDelta(listOf(one), invalidRemove))
        val invalidInsert = TogetherQueueDelta("q", listOf(TogetherQueueOp.Insert(2, listOf(one))))
        assertNull(applyTogetherQueueDelta(listOf(one), invalidInsert))
        assertNull(TogetherQueueDelta.fromJson(JSONObject().put("type", "queue_delta").put("queueId", "q").put("ops", JSONArray())))
        assertNull(
            TogetherQueueDelta.fromJson(
                JSONObject().put("type", "queue_delta").put("queueId", "q").put(
                    "ops",
                    JSONArray().put(JSONObject().put("op", "remove").put("index", -1).put("count", 1)),
                ),
            ),
        )
    }

    @Test
    fun pingPongMessagesRoundTrip() {
        val ping = JSONObject(togetherPingJson("abc", 12345L))
        assertEquals("ping", ping.optString("type"))
        assertEquals("abc", ping.optString("id"))
        assertEquals(12345L, ping.optLong("t"))
        val pong = JSONObject(togetherPongJson("abc".repeat(100), 99L))
        assertEquals("pong", pong.optString("type"))
        assertEquals(TOGETHER_MAX_CONTROL_ID_LENGTH, pong.optString("id").length)
    }

    @Test
    fun lanRoomQrRoundTripAndRejectsTamperedPayload() {
        val raw = encodeTogetherLanRoom("123456", "192.168.1.20", 45678, "房主的手机")
        assertTrue(raw.startsWith(TOGETHER_LAN_QR_PREFIX))
        val room = decodeTogetherLanRoom(raw)!!
        assertEquals("123456", room.code)
        assertEquals("192.168.1.20", room.host)
        assertEquals(45678, room.port)
        assertEquals("房主的手机", room.hostName)
        assertNull(decodeTogetherLanRoom("aura-together:1:abc"))
        assertNull(decodeTogetherLanRoom("aura-together-lan:1:!!!"))
        val badPort = TOGETHER_LAN_QR_PREFIX + java.util.Base64.getUrlEncoder().withoutPadding()
            .encodeToString("{\"c\":\"123456\",\"h\":\"192.168.1.2\",\"p\":70000,\"n\":\"x\"}".toByteArray())
        assertNull(decodeTogetherLanRoom(badPort))
    }

    @Test
    fun songDtoAddedByRoundTripAndLegacyDefault() {
        val source = JSONObject()
            .put("id", 7L)
            .put("title", "晴天")
            .put("artist", "周杰伦")
            .put("album", "叶惠美")
            .put("duration", 200_000L)
            .put("uri", "aura://soda/7")
            .put("cloud", true)
            .put("provider", PROVIDER_SODA)
        val legacy = TogetherSongDto.fromJson(source)!!
        assertEquals("", legacy.addedBy)
        val tagged = TogetherSongDto.fromJson(source.put("addedBy", "小明的手机"))!!
        assertEquals("小明的手机", tagged.addedBy)
        assertEquals("小明的手机", TogetherSongDto.fromJson(JSONObject(tagged.toJson().toString()))!!.addedBy)
    }
}
