package app.nara.tracker.domain

data class Perm(
    val owner: String, val viewer: String, val category: Category, val enabled: Boolean,
    val ownerApproved: Boolean, val viewerApproved: Boolean, val paused: Boolean, val revoked: Boolean,
) { val live get() = enabled && !revoked }
 
/** Pure: derives the sharing indicator for a friend from the raw grants in both directions. */
object SharingStateResolver {
    fun resolve(me: String, friend: String, perms: List<Perm>): SharingState {
        val mine = perms.filter { it.owner == me && it.viewer == friend && it.live }
        val theirs = perms.filter { it.owner == friend && it.viewer == me && it.live }
        if (theirs.any { it.ownerApproved && !it.viewerApproved }) return SharingState.WaitingForYou
        fun mutual(l: List<Perm>) = l.any { it.ownerApproved && it.viewerApproved && !it.paused }
        if (mutual(mine) || mutual(theirs)) return SharingState.Mutual
        if (mine.any { it.paused }) return SharingState.Paused
        if (mine.any { it.ownerApproved && !it.viewerApproved }) return SharingState.WaitingForFriend
        return SharingState.Off
    }
}
