package btm.m.auraplayer.ui

import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AuraColdStartClaimsTest {
    @After fun tearDown() {
        AuraColdStartClaims.resetForTest()
    }

    @Test fun claimsOnlyOncePerScopeUntilFinished() {
        assertTrue(AuraColdStartClaims.tryBegin("home"))
        assertFalse("second home during the same cold start must not replay", AuraColdStartClaims.tryBegin("home"))
        AuraColdStartClaims.complete("home")
        assertTrue(AuraColdStartClaims.isDone("home"))
        assertFalse("switching home later in the same process must not replay", AuraColdStartClaims.tryBegin("home"))
    }

    @Test fun releasedClaimCanRunAgainAfterLeavingBeforeReveal() {
        assertTrue(AuraColdStartClaims.tryBegin("home"))
        AuraColdStartClaims.release("home")
        assertFalse(AuraColdStartClaims.isDone("home"))
        assertTrue(AuraColdStartClaims.tryBegin("home"))
        AuraColdStartClaims.complete("home")
        AuraColdStartClaims.release("home")
        assertTrue("release must not undo a completed cold start", AuraColdStartClaims.isDone("home"))
    }

    @Test fun scopesAreIndependent() {
        assertTrue(AuraColdStartClaims.tryBegin("home"))
        assertTrue(AuraColdStartClaims.tryBegin("other"))
        AuraColdStartClaims.complete("home")
        assertFalse(AuraColdStartClaims.isDone("other"))
    }
}
