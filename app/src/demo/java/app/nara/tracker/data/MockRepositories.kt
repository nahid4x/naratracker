package app.nara.tracker.data

// ⚠ MOCK DATA: `demo` flavor only. The demo flavor has no release variant (see app/build.gradle.kts).
import app.nara.tracker.domain.*
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.temporal.ChronoUnit
import javax.inject.Inject
import javax.inject.Singleton

private val now = Instant.now()
private fun ago(m: Long) = now.minus(m, ChronoUnit.MINUTES)
private suspend fun <T> fake(v: T): Result<T> { delay(450); return Result.success(v) }

@Singleton class MockAuth @Inject constructor() : AuthRepository {
    private var signed = false
    private val sess = mutableListOf(DeviceSession("d1","Pixel (this device)",true), DeviceSession("d2","Tablet",false))
    override fun isSignedIn() = signed
    override suspend fun displayName() = "Alex"
    override suspend fun signIn(email: String, password: String) = fake(Unit).also { signed = true }
    override suspend fun register(name: String, email: String, password: String) = fake(Unit)
    override suspend fun requestReset(email: String) = fake(Unit)
    override suspend fun resendVerification() = fake(Unit)
    override suspend fun acceptLinkSession(accessToken: String, refreshToken: String) = fake(Unit)
    override suspend fun setNewPassword(password: String) = fake(Unit)
    override suspend fun signOut(everywhere: Boolean) = fake(Unit).also { signed = false }
    override suspend fun sessions() = fake(sess.toList())
    override suspend fun revokeSession(id: String) = fake(Unit).also { sess.removeAll { it.id == id } }
    override suspend fun saveFcmToken(token: String) {}
}
@Singleton class MockActivity @Inject constructor() : ActivityRepository {
    override suspend fun createUserShared(platform: Platform, category: Category, text: String) = fake(Unit)
    override suspend fun timeline() = fake(listOf(
        ActivityEvent("1","u1","Maya Chen",Platform.Instagram,Category.Story,SourceType.UserShared,"share:1",ago(12)),
        ActivityEvent("2","u2","Jonas Weber",Platform.WhatsApp,Category.Status,SourceType.UserShared,"share:2",ago(95)),
        ActivityEvent("3","u1","Maya Chen",Platform.Facebook,Category.Post,SourceType.Verified,"fb:evt_88",ago(60*26)),
        ActivityEvent("4","u3","Priya Nair",Platform.Instagram,Category.SharedLink,SourceType.UserShared,"share:4",ago(60*30)),
        ActivityEvent("5","u2","Jonas Weber",Platform.Facebook,Category.Post,SourceType.Verified,"fb:evt_91",ago(60*24*3)),
    ))
}
@Singleton class MockFriends @Inject constructor() : FriendsRepository {
    private val list = mutableListOf(
        Friend("u1","Maya Chen",FriendStatus.Accepted,SharingState.Mutual),
        Friend("u2","Jonas Weber",FriendStatus.Accepted,SharingState.Paused),
        Friend("u3","Priya Nair",FriendStatus.Accepted,SharingState.WaitingForYou),
        Friend("u4","Leo Alvarez",FriendStatus.PendingIncoming,SharingState.Off),
        Friend("u5","Sam Okafor",FriendStatus.PendingOutgoing,SharingState.Off),
    )
    override suspend fun friends() = fake(list.toList())
    override suspend fun respond(id: String, accept: Boolean) = fake(Unit).also {
        val i = list.indexOfFirst { it.id == id }
        if (i >= 0) { if (accept) { list[i] = list[i].copy(status = FriendStatus.Accepted, sharing = SharingState.WaitingForYou) } else { list.removeAt(i) } }
    }
    override suspend fun remove(id: String) = fake(Unit).also { list.removeAll { it.id == id } }
    override suspend fun block(id: String) = fake(Unit).also { list.removeAll { it.id == id } }
    override suspend fun invite(email: String) = fake(Unit)
    override suspend fun approveIncoming(id: String) = fake(Unit).also {
        val i = list.indexOfFirst { it.id == id }; if (i >= 0) list[i] = list[i].copy(sharing = SharingState.Mutual) }
}
@Singleton class MockNotifications @Inject constructor() : NotificationsRepository {
    private var items = listOf(
        AppNotification("n1",Platform.Instagram,"Maya shared a story",ago(12),false),
        AppNotification("n2",Platform.WhatsApp,"Jonas shared a status",ago(95),false),
        AppNotification("n3",Platform.Facebook,"Maya posted on Facebook",ago(60*26),true),
    )
    override suspend fun all() = fake(items)
    override suspend fun markAllRead() = fake(Unit).also { items = items.map { it.copy(read = true) } }
}
@Singleton class MockAccounts @Inject constructor() : AccountsRepository {
    private val m = mutableMapOf(
        Platform.Instagram to LinkStatus.Limited, Platform.Facebook to LinkStatus.Connected, Platform.WhatsApp to LinkStatus.Limited)
    override suspend fun accounts() = fake(Platform.entries.map {
        SocialAccount(it, m.getValue(it),
            if (m.getValue(it) == LinkStatus.Limited) "Limited · User Shared only. No official activity API."
            else "Official OAuth. Only events you authorize.",
            if (it == Platform.Facebook) listOf("Your own posts (read)") else listOf("Share sheet"))
    })
    override suspend fun connect(p: Platform) = fake(Unit).also { m[p] = LinkStatus.Connected }
    override suspend fun disconnect(p: Platform) = fake(Unit).also { m[p] = LinkStatus.Disconnected }
}
@Singleton class MockPrivacy @Inject constructor(private val f: MockFriends) : PrivacyRepository {
    private val cats = mutableMapOf<String, MutableMap<Category, Boolean>>()
    private val paused = mutableSetOf<String>()
    override suspend fun permissions(): Result<List<FriendPermission>> {
        val fr = f.friends().getOrThrow().filter { it.status == FriendStatus.Accepted }
        return fake(fr.map { FriendPermission(it, cats.getOrPut(it.id) { Category.entries.associateWith { c -> c == Category.Story }.toMutableMap() }, it.id in paused) })
    }
    override suspend fun setCategory(friendId: String, c: Category, on: Boolean) = fake(Unit).also { cats.getOrPut(friendId) { mutableMapOf() }[c] = on }
    override suspend fun setPaused(friendId: String, paused: Boolean) = fake(Unit).also { if (paused) this.paused += friendId else this.paused -= friendId }
    override suspend fun revoke(friendId: String) = fake(Unit).also { cats[friendId]?.replaceAll { _, _ -> false } }
    override suspend fun deleteMyActivity() = fake(Unit)
    override suspend fun exportData() = fake("{\"demo\":true}")
    override suspend fun deleteAccount() = fake(Unit)
}

@Module @InstallIn(SingletonComponent::class)
object DebugRepositoryModule {
    @Provides fun auth(i: MockAuth): AuthRepository = i
    @Provides fun activity(i: MockActivity): ActivityRepository = i
    @Provides fun friends(i: MockFriends): FriendsRepository = i
    @Provides fun notifications(i: MockNotifications): NotificationsRepository = i
    @Provides fun accounts(i: MockAccounts): AccountsRepository = i
    @Provides fun privacy(i: MockPrivacy): PrivacyRepository = i
}
