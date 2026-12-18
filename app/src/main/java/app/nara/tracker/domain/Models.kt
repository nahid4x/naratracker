package app.nara.tracker.domain

import java.time.Instant

enum class Platform(val label: String) { Instagram("Instagram"), Facebook("Facebook"), WhatsApp("WhatsApp") }
enum class SourceType(val label: String) { Verified("Verified"), UserShared("User Shared") }
enum class Category(val label: String) { Story("Stories"), Status("Status"), SharedLink("Shared links"), Post("Posts") }

/** Every event carries a source; the UI always shows the matching label. */
data class ActivityEvent(
    val id: String, val actorId: String, val actorName: String,
    val platform: Platform, val category: Category,
    val sourceType: SourceType, val sourceRef: String, val occurredAt: Instant,
)

enum class FriendStatus { Accepted, PendingIncoming, PendingOutgoing, Blocked }
enum class SharingState { Mutual, WaitingForFriend, WaitingForYou, Paused, Off }

data class Friend(val id: String, val name: String, val status: FriendStatus, val sharing: SharingState)

data class AppNotification(
    val id: String, val platform: Platform, val text: String, val at: Instant, val read: Boolean,
)

enum class LinkStatus { Connected, Disconnected, Limited }
data class SocialAccount(
    val platform: Platform, val status: LinkStatus,
    val capability: String,                // what the platform officially allows
    val scopes: List<String>,
)

data class FriendPermission(
    val friend: Friend, val categories: Map<Category, Boolean>, val paused: Boolean,
)

/** Loading / content / empty / error: every screen renders all four. */
sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Content<T>(val data: T) : UiState<T>
    data object Empty : UiState<Nothing>
    data class Error(val message: String) : UiState<Nothing>
}
