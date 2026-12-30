package btm.m.auraplayer.together

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TogetherP2PSignalCodecTest {
    @Test
    fun roundTripOfferAndAnswer() {
        val offer = TogetherP2PSignal(
            kind = TogetherP2PSignal.KIND_OFFER,
            code = "123456",
            name = "小米 17",
            sdp = "v=0\r\no=- 1 2 IN IP4 127.0.0.1\r\ns=-\r\nt=0 0\r\na=group:BUNDLE 0\r\n",
            candidates = listOf(
                "0|0|candidate:1 1 udp 2122260223 192.168.1.8 54321 typ host",
                "0|0|candidate:2 1 udp 1686052607 1.2.3.4 40000 typ srflx",
            ),
        )
        val encoded = TogetherP2PSignalCodec.encode(offer)
        assertTrue(encoded.startsWith("aura-together:1:"))
        val decoded = TogetherP2PSignalCodec.decode(encoded)
        assertEquals(offer, decoded)

        val answer = offer.copy(kind = TogetherP2PSignal.KIND_ANSWER, name = "朋友", candidates = emptyList())
        assertEquals(answer, TogetherP2PSignalCodec.decode(TogetherP2PSignalCodec.encode(answer)))
    }

    @Test
    fun rejectsInvalidPayloads() {
        assertNull(TogetherP2PSignalCodec.decode(""))
        assertNull(TogetherP2PSignalCodec.decode("not-a-signal"))
        assertNull(TogetherP2PSignalCodec.decode("aura-together:1:broken!!!"))
        assertNull(TogetherP2PSignalCodec.decode("aura-dsp:1:" + "A".repeat(30)))
    }

    @Test
    fun rejectsInvalidKindAndEmptyFields() {
        val badKind = TogetherP2PSignal("other", "123456", "房主", "v=0", emptyList())
        assertNull(TogetherP2PSignalCodec.decode(TogetherP2PSignalCodec.encode(badKind)))
        val badSdp = TogetherP2PSignal(TogetherP2PSignal.KIND_OFFER, "123456", "房主", "", emptyList())
        assertNull(TogetherP2PSignalCodec.decode(TogetherP2PSignalCodec.encode(badSdp)))
        val badCode = TogetherP2PSignal(TogetherP2PSignal.KIND_OFFER, "", "房主", "v=0", emptyList())
        assertNull(TogetherP2PSignalCodec.decode(TogetherP2PSignalCodec.encode(badCode)))
    }

    @Test
    fun toleratesChatWrappingAndSurroundingText() {
        val signal = TogetherP2PSignal(
            kind = TogetherP2PSignal.KIND_ANSWER,
            code = "654321",
            name = "朋友",
            sdp = "v=0\r\n" + (1..40).joinToString("\r\n") { "a=candidate-$it-0123456789" },
            candidates = listOf("0|0|candidate:2 1 udp 1686052607 1.2.3.4 40000 typ srflx"),
        )
        val encoded = TogetherP2PSignalCodec.encode(signal)
        assertTrue(encoded.length < 1_000)
        val wrapped = "这是应答码，请粘贴给房主：\n" + encoded.chunked(24).joinToString("\n") + "\n谢谢！"
        assertEquals(signal, TogetherP2PSignalCodec.decode(wrapped))
        val withZeroWidth = "\uFEFF" + encoded.substring(0, 18) + "\u200B" + encoded.substring(18)
        assertEquals(signal, TogetherP2PSignalCodec.decode(withZeroWidth))
    }

    @Test
    fun extractsEncodedSignalFromClipboardOrShareText() {
        val signal = TogetherP2PSignal(
            kind = TogetherP2PSignal.KIND_OFFER,
            code = "123456",
            name = "房主",
            sdp = "v=0",
            candidates = listOf("0|0|candidate:ok"),
        )
        val encoded = TogetherP2PSignalCodec.encode(signal)
        val wrapped = "AliveSmusic 邀请\n请打开 App 加入：\n" + encoded.chunked(18).joinToString("\n") + "\n谢谢"
        assertEquals(encoded, TogetherP2PSignalCodec.extractEncoded(wrapped))
        assertNull(TogetherP2PSignalCodec.extractEncoded("普通聊天内容"))
        assertNull(TogetherP2PSignalCodec.extractEncoded("aura-together:1:broken!!!"))
    }

    @Test
    fun trimsNameAndFiltersLongCandidates() {
        val noisy = TogetherP2PSignal(
            kind = TogetherP2PSignal.KIND_OFFER,
            code = "654321",
            name = "  一个特别特别特别特别长并且超过二十四个字符限制的房主名称  ",
            sdp = "v=0",
            candidates = listOf("", " ".repeat(3), "x".repeat(600), "0|0|candidate:ok"),
        )
        val decoded = TogetherP2PSignalCodec.decode(TogetherP2PSignalCodec.encode(noisy))
        assertEquals(24, decoded?.name?.length)
        assertEquals(listOf("0|0|candidate:ok"), decoded?.candidates)
    }
    @Test
    fun roundTripKeepsPairingToken() {
        val signal = TogetherP2PSignal(
            kind = TogetherP2PSignal.KIND_OFFER,
            code = "123456",
            name = "房主",
            sdp = "v=0",
            candidates = listOf("0|0|candidate:ok"),
            token = "AbCdEf-0123456789_xyz",
        )
        val decoded = TogetherP2PSignalCodec.decode(TogetherP2PSignalCodec.encode(signal))
        assertEquals(signal, decoded)
    }

    @Test
    fun rejectsNonSixDigitCodeAndSanitizesIllegalToken() {
        val badCode = TogetherP2PSignal(TogetherP2PSignal.KIND_OFFER, "12ab", "房主", "v=0", emptyList())
        assertNull(TogetherP2PSignalCodec.decode(TogetherP2PSignalCodec.encode(badCode)))
        val badToken = TogetherP2PSignal(
            kind = TogetherP2PSignal.KIND_OFFER,
            code = "123456",
            name = "房主",
            sdp = "v=0",
            candidates = listOf("0|0|candidate:ok"),
            token = "bad token!",
        )
        assertEquals("", TogetherP2PSignalCodec.decode(TogetherP2PSignalCodec.encode(badToken))?.token)
    }

}