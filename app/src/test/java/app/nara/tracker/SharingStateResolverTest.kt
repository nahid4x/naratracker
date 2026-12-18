package app.nara.tracker

import app.nara.tracker.domain.*
import org.junit.Assert.assertEquals
import org.junit.Test

class SharingStateResolverTest {
    private val me = "me"; private val f = "f"
    private fun p(owner: String, viewer: String, ownerOk: Boolean = true, viewerOk: Boolean = false,
                  paused: Boolean = false, revoked: Boolean = false, enabled: Boolean = true) =
        Perm(owner, viewer, Category.Story, enabled, ownerOk, viewerOk, paused, revoked)
    private fun r(vararg l: Perm) = SharingStateResolver.resolve(me, f, l.toList())

    @Test fun noGrantsIsOff() = assertEquals(SharingState.Off, r())
    @Test fun myGrantAwaitingFriend() = assertEquals(SharingState.WaitingForFriend, r(p(me, f)))
    @Test fun theirGrantAwaitingMe() = assertEquals(SharingState.WaitingForYou, r(p(f, me)))
    @Test fun bothApprovedIsMutual() = assertEquals(SharingState.Mutual, r(p(me, f, viewerOk = true)))
    @Test fun pausedGrant() = assertEquals(SharingState.Paused, r(p(me, f, viewerOk = true, paused = true)))
    @Test fun revokedGrantIsOff() = assertEquals(SharingState.Off, r(p(me, f, viewerOk = true, revoked = true)))
    @Test fun disabledGrantIsOff() = assertEquals(SharingState.Off, r(p(me, f, viewerOk = true, enabled = false)))
    @Test fun unrelatedUserIgnored() = assertEquals(SharingState.Off, r(p("x", f, viewerOk = true)))
}
