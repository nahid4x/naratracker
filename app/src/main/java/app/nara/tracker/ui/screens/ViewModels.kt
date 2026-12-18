package app.nara.tracker.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.nara.tracker.domain.*
import app.nara.tracker.ui.theme.ThemeMode
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/** Base: loads a list, exposes Loading/Content/Empty/Error and a retry. */
abstract class ListVM<T> : ViewModel() {
    private val _state = MutableStateFlow<UiState<List<T>>>(UiState.Loading)
    val state: StateFlow<UiState<List<T>>> = _state
    protected abstract suspend fun fetch(): Result<List<T>>
    fun load() { _state.value = UiState.Loading; viewModelScope.launch {
        _state.value = fetch().fold({ if (it.isEmpty()) UiState.Empty else UiState.Content(it) },
            { UiState.Error("Something went wrong.") }) } }
    protected fun act(block: suspend () -> Result<*>) = viewModelScope.launch { block(); load() }
}

@HiltViewModel class TimelineVM @Inject constructor(private val r: ActivityRepository) : ListVM<ActivityEvent>() {
    init { load() }
    val filter = MutableStateFlow<Platform?>(null)
    override suspend fun fetch() = r.timeline()
}
@HiltViewModel class FriendsVM @Inject constructor(private val r: FriendsRepository) : ListVM<Friend>() {
    init { load() }
    override suspend fun fetch() = r.friends()
    fun respond(id: String, ok: Boolean) = act { r.respond(id, ok) }
    fun remove(id: String) = act { r.remove(id) }
    fun block(id: String) = act { r.block(id) }
    fun invite(email: String) = act { r.invite(email) }
    fun approve(id: String) = act { r.approveIncoming(id) }
}
@HiltViewModel class NotificationsVM @Inject constructor(private val r: NotificationsRepository) : ListVM<AppNotification>() {
    init { load() }
    override suspend fun fetch() = r.all()
    fun markAllRead() = act { r.markAllRead() }
}
@HiltViewModel class AccountsVM @Inject constructor(private val r: AccountsRepository) : ListVM<SocialAccount>() {
    init { load() }
    override suspend fun fetch() = r.accounts()
    fun connect(p: Platform) = act { r.connect(p) }
    fun disconnect(p: Platform) = act { r.disconnect(p) }
}
@HiltViewModel class PrivacyVM @Inject constructor(private val r: PrivacyRepository) : ListVM<FriendPermission>() {
    init { load() }
    override suspend fun fetch() = r.permissions()
    fun setCategory(id: String, c: Category, on: Boolean) = act { r.setCategory(id, c, on) }
    fun pause(id: String, p: Boolean) = act { r.setPaused(id, p) }
    fun revoke(id: String) = act { r.revoke(id) }
    fun deleteActivity() = act { r.deleteMyActivity() }
}

data class HomeData(val name: String, val events: List<ActivityEvent>, val unread: Int, val accounts: List<SocialAccount>, val friendCount: Int)
@HiltViewModel class HomeVM @Inject constructor(
    private val a: ActivityRepository, private val n: NotificationsRepository,
    private val s: AccountsRepository, private val f: FriendsRepository, private val auth: AuthRepository,
) : ViewModel() {
    private val _state = MutableStateFlow<UiState<HomeData>>(UiState.Loading)
    val state: StateFlow<UiState<HomeData>> = _state
    fun load() { _state.value = UiState.Loading; viewModelScope.launch {
        val name = auth.displayName(); val ev = a.timeline(); val no = n.all(); val ac = s.accounts(); val fr = f.friends()
        _state.value = if (listOf(ev, no, ac, fr).any { it.isFailure }) UiState.Error("Something went wrong.")
        else UiState.Content(HomeData(name, ev.getOrThrow().take(3), no.getOrThrow().count { !it.read }, ac.getOrThrow(),
            fr.getOrThrow().count { it.status == FriendStatus.Accepted }))
    } }
    init { load() }
}

data class AuthUi(val loading: Boolean = false, val error: String? = null, val done: Boolean = false)
@HiltViewModel class AuthVM @Inject constructor(private val r: AuthRepository) : ViewModel() {
    private val _ui = MutableStateFlow(AuthUi()); val ui: StateFlow<AuthUi> = _ui
    private fun run(block: suspend () -> Result<*>) { _ui.value = AuthUi(loading = true); viewModelScope.launch {
        _ui.value = block().fold({ AuthUi(done = true) }, { AuthUi(error = "Couldn't complete that. Try again.") }) } }
    fun signIn(e: String, p: String) = run { r.signIn(e, p) }
    fun register(n: String, e: String, p: String) = run { r.register(n, e, p) }
    fun reset(e: String) = run { r.requestReset(e) }
    fun resend() = run { r.resendVerification() }
    fun newPassword(p: String) = run { r.setNewPassword(p) }
    fun consume() { _ui.value = AuthUi() }
}

@HiltViewModel class SettingsVM @Inject constructor(
    val prefs: AppPrefs, private val auth: AuthRepository, private val priv: PrivacyRepository,
) : ViewModel() {
    val sessions = MutableStateFlow<List<DeviceSession>>(emptyList())
    val message = MutableStateFlow<String?>(null)
    val exportJson = MutableStateFlow<String?>(null)
    init { refresh() }
    fun refresh() { viewModelScope.launch { auth.sessions().onSuccess { sessions.value = it } } }
    fun revoke(id: String) { viewModelScope.launch { auth.revokeSession(id); refresh() } }
    fun logout(everywhere: Boolean, done: () -> Unit) { viewModelScope.launch { auth.signOut(everywhere); done() } }
    fun export() { viewModelScope.launch { priv.exportData().fold({ exportJson.value = it }, { message.value = "Export failed. Try again." }) } }
    fun exportConsumed() { exportJson.value = null }
    fun deleteAccount(done: () -> Unit) { viewModelScope.launch { priv.deleteAccount().fold({ done() }, { message.value = "Couldn't delete the account. Try again." }) } }
}

data class ShareUi(val sending: Boolean = false, val error: Boolean = false, val done: Boolean = false)
@HiltViewModel class ShareVM @Inject constructor(private val r: ActivityRepository, val inbox: ShareInbox) : ViewModel() {
    private val _ui = MutableStateFlow(ShareUi()); val ui: StateFlow<ShareUi> = _ui
    fun share(p: Platform, c: Category) { val t = inbox.pending.value ?: return; _ui.value = ShareUi(sending = true)
        viewModelScope.launch { r.createUserShared(p, c, t).fold({ inbox.pending.value = null; _ui.value = ShareUi(done = true) }, { _ui.value = ShareUi(error = true) }) } }
    fun cancel() { inbox.pending.value = null }
}

@HiltViewModel class StartVM @Inject constructor(private val auth: AuthRepository, val inbox: ShareInbox, val links: AuthLinkBus) : ViewModel() {
    fun signedIn() = auth.isSignedIn()
}
