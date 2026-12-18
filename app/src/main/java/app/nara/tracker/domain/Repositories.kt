package app.nara.tracker.domain

data class DeviceSession(val id: String, val name: String, val current: Boolean)

sealed interface AuthLink {                                   // verified deep links from email
    data object Verified : AuthLink
    data object Recovery : AuthLink
}

interface AuthRepository {
    fun isSignedIn(): Boolean
    suspend fun displayName(): String
    suspend fun signIn(email: String, password: String): Result<Unit>
    suspend fun register(name: String, email: String, password: String): Result<Unit>
    suspend fun requestReset(email: String): Result<Unit>
    suspend fun resendVerification(): Result<Unit>
    suspend fun acceptLinkSession(accessToken: String, refreshToken: String): Result<Unit>
    suspend fun setNewPassword(password: String): Result<Unit>
    suspend fun signOut(everywhere: Boolean = false): Result<Unit>
    suspend fun sessions(): Result<List<DeviceSession>>
    suspend fun revokeSession(id: String): Result<Unit>
    suspend fun saveFcmToken(token: String)
}
interface ActivityRepository {
    suspend fun timeline(): Result<List<ActivityEvent>>
    /** Creates a User Shared event for the signed-in user. Content is never stored, only a link or a hash. */
    suspend fun createUserShared(platform: Platform, category: Category, text: String): Result<Unit>
}
interface FriendsRepository {
    suspend fun friends(): Result<List<Friend>>
    suspend fun respond(id: String, accept: Boolean): Result<Unit>
    suspend fun remove(id: String): Result<Unit>
    suspend fun block(id: String): Result<Unit>
    suspend fun invite(email: String): Result<Unit>
    /** Viewer-side consent: approve every pending grant this friend offered to me. */
    suspend fun approveIncoming(id: String): Result<Unit>
}
interface NotificationsRepository {
    suspend fun all(): Result<List<AppNotification>>
    suspend fun markAllRead(): Result<Unit>
}
interface AccountsRepository {
    suspend fun accounts(): Result<List<SocialAccount>>
    suspend fun connect(p: Platform): Result<Unit>     // opens provider consent (OAuth + PKCE + state, server-side)
    suspend fun disconnect(p: Platform): Result<Unit>
}
interface PrivacyRepository {
    suspend fun permissions(): Result<List<FriendPermission>>
    suspend fun setCategory(friendId: String, c: Category, on: Boolean): Result<Unit>
    suspend fun setPaused(friendId: String, paused: Boolean): Result<Unit>
    suspend fun revoke(friendId: String): Result<Unit>
    suspend fun deleteMyActivity(): Result<Unit>
    suspend fun exportData(): Result<String>
    suspend fun deleteAccount(): Result<Unit>
}
