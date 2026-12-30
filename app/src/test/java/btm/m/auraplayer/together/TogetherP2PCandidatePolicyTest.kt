package btm.m.auraplayer.together

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TogetherP2PCandidatePolicyTest {
    private val privateHost = "0|0|candidate:1 1 udp 2122260223 192.168.1.8 54321 typ host generation 0"
    private val linkLocalV6Host = "0|0|candidate:2 1 udp 2122194687 fe80::1234:5678 54322 typ host generation 0"
    private val publicV6Host = "0|0|candidate:3 1 udp 2122194687 2408:8207:1234::1 54323 typ host generation 0"
    private val mdnsHost = "0|0|candidate:4 1 udp 2122260223 8f3a2c.local 54324 typ host generation 0"
    private val srflx = "0|0|candidate:5 1 udp 1686052607 203.0.113.9 40000 typ srflx raddr 192.168.1.8 rport 54321 generation 0"
    private val relay = "0|0|candidate:6 1 udp 41885439 198.51.100.7 50000 typ relay raddr 203.0.113.9 rport 40000 generation 0"

    @Test
    fun keepsPrivateHostForLanFallbackAlongsideExternal() {
        val selected = TogetherP2PCandidatePolicy.selectForSignal(
            listOf(privateHost, linkLocalV6Host, mdnsHost, srflx, relay),
        )
        assertEquals(listOf(srflx, relay, privateHost), selected)
    }

    @Test
    fun ordersExternalThenPublicHostThenPrivateHost() {
        val selected = TogetherP2PCandidatePolicy.selectForSignal(
            listOf(privateHost, publicV6Host, srflx),
        )
        assertEquals(listOf(srflx, publicV6Host, privateHost), selected)
    }

    @Test
    fun keepsHostCandidatesWhenNoExternalCandidateWasGathered() {
        val selected = TogetherP2PCandidatePolicy.selectForSignal(listOf(privateHost))
        assertEquals(listOf(privateHost), selected)
    }

    @Test
    fun dropsOnlyUnreachableHostCandidates() {
        assertFalse(TogetherP2PCandidatePolicy.isUnusableHostCandidate(privateHost))
        assertFalse(TogetherP2PCandidatePolicy.isUnusableHostCandidate(publicV6Host))
        assertFalse(TogetherP2PCandidatePolicy.isUnusableHostCandidate(srflx))
        assertTrue(TogetherP2PCandidatePolicy.isUnusableHostCandidate(mdnsHost))
        assertTrue(TogetherP2PCandidatePolicy.isUnusableHostCandidate(linkLocalV6Host))
        assertTrue(
            TogetherP2PCandidatePolicy.isUnusableHostCandidate(
                "0|0|candidate:7 1 udp 2122260223 127.0.0.1 54325 typ host generation 0",
            ),
        )
    }

    @Test
    fun deduplicatesCandidates() {
        val selected = TogetherP2PCandidatePolicy.selectForSignal(
            listOf(srflx, privateHost, srflx),
        )
        assertEquals(listOf(srflx, privateHost), selected)
    }

    @Test
    fun classifiesCandidateTypesAndPrivateAddresses() {
        assertTrue(TogetherP2PCandidatePolicy.isExternallyReachable(srflx))
        assertTrue(TogetherP2PCandidatePolicy.isExternallyReachable(relay))
        assertFalse(TogetherP2PCandidatePolicy.isExternallyReachable(privateHost))
        assertTrue(TogetherP2PCandidatePolicy.isPrivateOrLocalHost(privateHost))
        assertTrue(TogetherP2PCandidatePolicy.isPrivateOrLocalHost(mdnsHost))
        assertTrue(TogetherP2PCandidatePolicy.isPrivateOrLocalHost(linkLocalV6Host))
        assertFalse(TogetherP2PCandidatePolicy.isPrivateOrLocalHost(publicV6Host))
        assertTrue(TogetherP2PCandidatePolicy.isPrivateOrLocalAddress("10.1.2.3"))
        assertTrue(TogetherP2PCandidatePolicy.isPrivateOrLocalAddress("172.31.255.1"))
        assertFalse(TogetherP2PCandidatePolicy.isPrivateOrLocalAddress("172.32.0.1"))
        assertTrue(TogetherP2PCandidatePolicy.isPrivateOrLocalAddress("100.100.1.1"))
        assertFalse(TogetherP2PCandidatePolicy.isPrivateOrLocalAddress("8.8.8.8"))
        assertTrue(TogetherP2PCandidatePolicy.isPrivateOrLocalAddress("::ffff:192.168.1.3"))
    }
}