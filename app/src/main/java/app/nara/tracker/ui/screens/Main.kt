package app.nara.tracker.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.nara.tracker.domain.*
import app.nara.tracker.ui.components.*
import app.nara.tracker.ui.theme.Space
import app.nara.tracker.ui.theme.nara

private val screenPad = Modifier.padding(horizontal = Space.md)

// ---------------- D. Home ----------------
@Composable
fun HomeScreen(onTimeline: () -> Unit, onAccounts: () -> Unit, onNotifications: () -> Unit, onFriends: () -> Unit, vm: HomeVM = hiltViewModel()) {
    val st by vm.state.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).then(screenPad)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { ScreenTitle("Hello, ${(st as? UiState.Content<HomeData>)?.data?.name ?: ""}".trimEnd(' ', ','), "Here's what your friends shared.") }
            val unread = (st as? UiState.Content<HomeData>)?.data?.unread ?: 0
            IconButton(onNotifications, Modifier.size(48.dp)) {
                BadgedBox({ if (unread > 0) Badge { Text("$unread") } }) { Icon(Icons.Filled.Notifications, "Notifications, $unread unread") }
            }
        }
        StateHost(st, vm::load, empty = {}, skeleton = { SkeletonList(4) }) { d ->
            Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                NaraCard(Modifier.weight(1f), onFriends) {
                    Icon(Icons.Filled.People, null, tint = MaterialTheme.nara.accent)
                    Text("${d.friendCount}", style = MaterialTheme.typography.displaySmall); Text("Friends sharing", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                NaraCard(Modifier.weight(1f), onNotifications) {
                    Icon(Icons.Filled.NotificationsActive, null, tint = MaterialTheme.nara.accent)
                    Text("${d.unread}", style = MaterialTheme.typography.displaySmall); Text("New alerts", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            SectionLabel("Recent activity")
            if (d.events.isEmpty()) EmptyState(Icons.Filled.Timeline, "Nothing yet", "Activity appears when a friend shares with you.")
            d.events.forEach { ActivityRow(it); Spacer(Modifier.height(Space.sm)) }
            TextButton(onTimeline) { Text("See full timeline") }
            SectionLabel("Connected platforms")
            NaraCard(Modifier.fillMaxWidth(), onAccounts) {
                d.accounts.forEach { a ->
                    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(a.platform.icon(), null, tint = MaterialTheme.colorScheme.onSurfaceVariant); Spacer(Modifier.width(12.dp))
                        Text(a.platform.label, Modifier.weight(1f)); StatusChip(a.status)
                    }
                }
            }
            Spacer(Modifier.height(Space.lg))
        }
    }
}

@Composable
fun StatusChip(s: LinkStatus) {
    val (t, c) = when (s) { LinkStatus.Connected -> "Connected" to MaterialTheme.nara.verified
        LinkStatus.Limited -> "User Shared only" to MaterialTheme.nara.userShared
        LinkStatus.Disconnected -> "Not connected" to MaterialTheme.colorScheme.onSurfaceVariant }
    Text(t, style = MaterialTheme.typography.labelMedium, color = c)
}

// ---------------- E. Timeline ----------------
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TimelineScreen(vm: TimelineVM = hiltViewModel()) {
    val st by vm.state.collectAsStateWithLifecycle(); val filter by vm.filter.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize().then(screenPad)) {
        ScreenTitle("Timeline")
        Row(Modifier.horizontalScrollSafe(), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
            FilterChip(filter == null, { vm.filter.value = null }, { Text("All") })
            Platform.entries.forEach { p -> FilterChip(filter == p, { vm.filter.value = p }, { Text(p.label) }, leadingIcon = { Icon(p.icon(), null, Modifier.size(18.dp)) }) }
        }
        Spacer(Modifier.height(Space.sm))
        StateHost(st, vm::load, empty = { EmptyState(Icons.Filled.Timeline, "No activity yet", "When a friend shares something with you, it shows up here.") }) { all ->
            val list = all.filter { filter == null || it.platform == filter }.sortedByDescending { it.occurredAt }
            if (list.isEmpty()) EmptyState(Icons.Filled.FilterAltOff, "No matches", "Try another platform filter.", "Show all") { vm.filter.value = null }
            else LazyColumn(verticalArrangement = Arrangement.spacedBy(Space.sm), contentPadding = PaddingValues(bottom = Space.lg)) {
                list.groupBy { dayGroup(it.occurredAt) }.forEach { (day, dayItems) ->
                    stickyHeader(key = "h$day") { Text(day, Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background).padding(vertical = Space.xs),
                        style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    items(dayItems, key = { it.id }) { ActivityRow(it) }
                }
            }
        }
    }
}
@Composable private fun Modifier.horizontalScrollSafe() = this.then(Modifier.horizontalScroll(rememberScrollState()))

// ---------------- F. Friends ----------------
@Composable
fun FriendsScreen(onPrivacy: () -> Unit, vm: FriendsVM = hiltViewModel()) {
    val st by vm.state.collectAsStateWithLifecycle()
    var q by remember { mutableStateOf("") }; var invite by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf<Pair<Friend, String>?>(null) }
    Column(Modifier.fillMaxSize().then(screenPad)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { ScreenTitle("Friends") }
            FilledTonalIconButton({ invite = true }, Modifier.size(48.dp)) { Icon(Icons.Filled.PersonAdd, "Add friend") }
        }
        OutlinedTextField(q, { q = it }, Modifier.fillMaxWidth(), placeholder = { Text("Search friends") }, singleLine = true,
            leadingIcon = { Icon(Icons.Filled.Search, null) }, shape = MaterialTheme.shapes.medium)
        Spacer(Modifier.height(Space.sm))
        StateHost(st, vm::load, empty = { EmptyState(Icons.Filled.People, "No friends yet", "Invite someone. Nothing is shared until you both agree.", "Invite a friend") { invite = true } }) { all ->
            val list = all.filter { it.name.contains(q, true) }
            LazyColumn(verticalArrangement = Arrangement.spacedBy(Space.sm), contentPadding = PaddingValues(bottom = Space.lg)) {
                val pending = list.filter { it.status == FriendStatus.PendingIncoming }
                if (pending.isNotEmpty()) item { SectionLabel("Requests") }
                items(pending, key = { "p" + it.id }) { f -> NaraCard(Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) { Avatar(f.name); Spacer(Modifier.width(12.dp)); Text(f.name, Modifier.weight(1f))
                        TextButton({ vm.respond(f.id, false) }) { Text("Decline") }; Button({ vm.respond(f.id, true) }) { Text("Accept") } } } }
                item { SectionLabel("Friends") }
                items(list.filter { it.status != FriendStatus.PendingIncoming }, key = { it.id }) { f -> FriendRow(f, onPrivacy,
                    { confirm = f to "remove" }, { confirm = f to "block" }, { vm.approve(f.id) }) }
            }
        }
    }
    if (invite) InviteDialog({ invite = false }) { vm.invite(it); invite = false }
    confirm?.let { (f, a) -> ConfirmDialog(if (a == "block") "Block ${f.name}?" else "Remove ${f.name}?",
        "Sharing with ${f.name} stops immediately.", if (a == "block") "Block" else "Remove",
        { if (a == "block") vm.block(f.id) else vm.remove(f.id); confirm = null }, { confirm = null }) }
}

@Composable
private fun FriendRow(f: Friend, onPrivacy: () -> Unit, onRemove: () -> Unit, onBlock: () -> Unit, onApprove: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    NaraCard(Modifier.fillMaxWidth(), onPrivacy) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Avatar(f.name); Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) { Text(f.name, style = MaterialTheme.typography.titleSmall)
                Text(when (f.status) { FriendStatus.PendingOutgoing -> "Request sent"; else -> sharingLabel(f.sharing) },
                    style = MaterialTheme.typography.bodyMedium, color = if (f.sharing == SharingState.Mutual) MaterialTheme.nara.accent else MaterialTheme.colorScheme.onSurfaceVariant) }
            Box { IconButton({ menu = true }, Modifier.size(48.dp)) { Icon(Icons.Filled.MoreVert, "More for ${f.name}") }
                DropdownMenu(menu, { menu = false }) {
                    DropdownMenuItem({ Text("Remove friend") }, { menu = false; onRemove() })
                    DropdownMenuItem({ Text("Block", color = MaterialTheme.colorScheme.error) }, { menu = false; onBlock() }) } }
        }
        if (f.sharing == SharingState.WaitingForYou) {
            Spacer(Modifier.height(Space.sm))
            PrimaryButton("Approve ${f.name}'s sharing", onApprove, Modifier.fillMaxWidth())
        }
    }
}
fun sharingLabel(s: SharingState) = when (s) {
    SharingState.Mutual -> "Sharing both ways"; SharingState.WaitingForFriend -> "Waiting for friend to approve"
    SharingState.WaitingForYou -> "Waiting for your approval"; SharingState.Paused -> "Paused"; SharingState.Off -> "Not sharing" }

@Composable
private fun InviteDialog(onDismiss: () -> Unit, onSend: (String) -> Unit) {
    var e by remember { mutableStateOf("") }
    AlertDialog(onDismiss, title = { Text("Invite a friend") },
        text = { OutlinedTextField(e, { e = it }, label = { Text("Their email") }, singleLine = true) },
        confirmButton = { TextButton({ onSend(e.trim()) }, enabled = e.contains("@")) { Text("Send invite") } },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } })
}

// ---------------- G. Notifications ----------------
@Composable
fun NotificationsScreen(vm: NotificationsVM = hiltViewModel()) {
    val st by vm.state.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize().then(screenPad)) {
        Row(verticalAlignment = Alignment.CenterVertically) { Box(Modifier.weight(1f)) { ScreenTitle("Notifications") }
            TextButton(vm::markAllRead) { Text("Mark all read") } }
        StateHost(st, vm::load, empty = { EmptyState(Icons.Filled.NotificationsNone, "All caught up", "New friend activity will appear here.") }) { list ->
            LazyColumn(verticalArrangement = Arrangement.spacedBy(Space.sm), contentPadding = PaddingValues(bottom = Space.lg)) {
                items(list, key = { it.id }) { n -> NaraCard(Modifier.fillMaxWidth().semantics { contentDescription = (if (n.read) "" else "Unread. ") + n.text }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(n.platform.icon(), null, tint = MaterialTheme.nara.accent); Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) { Text(n.text, style = MaterialTheme.typography.titleSmall); Text("${n.platform.label} · ${relative(n.at)}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        if (!n.read) Surface(Modifier.size(10.dp), shape = MaterialTheme.shapes.small, color = MaterialTheme.nara.accent) {}
                    } } }
            }
        }
    }
}

// ---------------- H. Social accounts ----------------
@Composable
fun AccountsScreen(onBack: () -> Unit, vm: AccountsVM = hiltViewModel()) {
    val st by vm.state.collectAsStateWithLifecycle(); var confirm by remember { mutableStateOf<Platform?>(null) }
    Column(Modifier.fillMaxSize().then(screenPad)) {
        BackRow(onBack); ScreenTitle("Social accounts", "We only use official, authorized connections.")
        StateHost(st, vm::load, empty = {}) { list ->
            LazyColumn(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                items(list, key = { it.platform.name }) { a -> NaraCard(Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) { Icon(a.platform.icon(), null, tint = MaterialTheme.nara.accent); Spacer(Modifier.width(12.dp))
                        Text(a.platform.label, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium); StatusChip(a.status) }
                    Spacer(Modifier.height(Space.sm))
                    Text(a.capability, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("Permissions: " + a.scopes.joinToString(), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(Space.sm))
                    when (a.status) {
                        LinkStatus.Connected -> SecondaryButton("Disconnect", { confirm = a.platform }, destructive = true)
                        LinkStatus.Disconnected -> PrimaryButton("Connect with ${a.platform.label}", { vm.connect(a.platform) })
                        LinkStatus.Limited -> Text("Use the Android share sheet to add activity yourself.", style = MaterialTheme.typography.bodyMedium)
                    } } }
            }
        }
    }
    confirm?.let { p -> ConfirmDialog("Disconnect ${p.label}?", "We'll stop receiving events and delete the stored access token.", "Disconnect", { vm.disconnect(p); confirm = null }, { confirm = null }) }
}
@Composable fun BackRow(onBack: () -> Unit) = IconButton(onBack, Modifier.size(48.dp)) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }

// ---------------- I. Privacy Center ----------------
@Composable
fun PrivacyScreen(onBack: () -> Unit, vm: PrivacyVM = hiltViewModel()) {
    val st by vm.state.collectAsStateWithLifecycle(); var revoke by remember { mutableStateOf<Friend?>(null) }; var wipe by remember { mutableStateOf(false) }
    SecureWindow()
    Column(Modifier.fillMaxSize().then(screenPad)) {
        BackRow(onBack); ScreenTitle("Privacy Center", "Control exactly who sees what. Changes apply immediately.")
        StateHost(st, vm::load, empty = { EmptyState(Icons.Filled.Shield, "No friends to manage", "Add a friend to choose what you share.") }) { list ->
            LazyColumn(verticalArrangement = Arrangement.spacedBy(Space.sm), contentPadding = PaddingValues(bottom = Space.lg)) {
                items(list, key = { it.friend.id }) { fp -> NaraCard(Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) { Avatar(fp.friend.name); Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) { Text(fp.friend.name, style = MaterialTheme.typography.titleMedium); Text(sharingLabel(fp.friend.sharing), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) } }
                    Category.entries.forEach { c -> Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(c.label, Modifier.weight(1f)); Switch(fp.categories[c] == true, { vm.setCategory(fp.friend.id, c, it) }) } }
                    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Pause all sharing", Modifier.weight(1f)); Switch(fp.paused, { vm.pause(fp.friend.id, it) }) }
                    SecondaryButton("Revoke access", { revoke = fp.friend }, Modifier.fillMaxWidth(), destructive = true) } }
                item { SectionLabel("Your data"); SecondaryButton("Delete my activity history", { wipe = true }, Modifier.fillMaxWidth(), destructive = true) }
            }
        }
    }
    revoke?.let { f -> ConfirmDialog("Revoke ${f.name}'s access?", "They'll stop seeing your activity immediately. You can share again later.", "Revoke", { vm.revoke(f.id); revoke = null }, { revoke = null }) }
    if (wipe) ConfirmDialog("Delete activity history?", "This permanently removes the events you've shared.", "Delete", { vm.deleteActivity(); wipe = false }, { wipe = false })
}

/** FLAG_SECURE only on genuinely sensitive screens. */
@Composable
fun SecureWindow() {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    DisposableEffect(Unit) {
        val w = (ctx as? android.app.Activity)?.window
        w?.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
        onDispose { w?.clearFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE) }
    }
}

// ---------------- J. Settings ----------------
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(onAccounts: () -> Unit, onPrivacy: () -> Unit, onLoggedOut: () -> Unit, vm: SettingsVM = hiltViewModel()) {
    val theme by vm.prefs.theme.collectAsStateWithLifecycle(); val lock by vm.prefs.appLock.collectAsStateWithLifecycle()
    val hide by vm.prefs.hideLockScreenContent.collectAsStateWithLifecycle()
    val sessions by vm.sessions.collectAsStateWithLifecycle(); val msg by vm.message.collectAsStateWithLifecycle()
    var logout by remember { mutableStateOf(false) }; var del by remember { mutableStateOf(false) }
    val exportJson by vm.exportJson.collectAsStateWithLifecycle()
    val ctx = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(exportJson) { exportJson?.let { shareExport(ctx, it); vm.exportConsumed() } }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).then(screenPad)) {
        ScreenTitle("Settings")
        SectionLabel("Appearance")
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            app.nara.tracker.ui.theme.ThemeMode.entries.forEachIndexed { i, m ->
                SegmentedButton(theme == m, { vm.prefs.setTheme(m) }, SegmentedButtonDefaults.itemShape(i, 3)) { Text(m.name) } } }
        SectionLabel("Security")
        ToggleRow("App lock (biometric or device PIN)", lock) { vm.prefs.setAppLock(it) }
        ToggleRow("Hide notification content on lock screen", hide) { vm.prefs.setHide(it) }
        SectionLabel("Active sessions")
        sessions.forEach { s -> Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(if (s.current) s.name + " (this device)" else s.name, Modifier.weight(1f)); if (!s.current) TextButton({ vm.revoke(s.id) }) { Text("Remove") } } }
        SecondaryButton("Sign out of all devices", { vm.logout(true, onLoggedOut) }, Modifier.fillMaxWidth())
        SectionLabel("Privacy")
        NavRow("Privacy Center", onPrivacy); NavRow("Social accounts", onAccounts)
        SecondaryButton("Export my data", vm::export, Modifier.fillMaxWidth()); msg?.let { Text(it, color = MaterialTheme.nara.accent) }
        Spacer(Modifier.height(Space.lg))
        SecondaryButton("Log out", { logout = true }, Modifier.fillMaxWidth())
        Spacer(Modifier.height(Space.sm))
        SecondaryButton("Delete account", { del = true }, Modifier.fillMaxWidth(), destructive = true)
        Spacer(Modifier.height(Space.xl))
    }
    if (logout) ConfirmDialog("Log out?", "You'll need to sign in again.", "Log out", { vm.logout(false, onLoggedOut) }, { logout = false })
    if (del) ConfirmDialog("Delete your account?", "This permanently deletes your profile, activity, permissions and connections. It can't be undone.", "Delete forever", { vm.deleteAccount(onLoggedOut) }, { del = false })
}
@Composable private fun ToggleRow(label: String, v: Boolean, on: (Boolean) -> Unit) =
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) { Text(label, Modifier.weight(1f)); Switch(v, on) }
@Composable private fun NavRow(label: String, onClick: () -> Unit) =
    TextButton(onClick, Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(label, Modifier.weight(1f)); Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null) }

private fun shareExport(ctx: android.content.Context, json: String) {
    val f = java.io.File(ctx.cacheDir, "exports").apply { mkdirs() }.resolve("nara-export.json").apply { writeText(json) }
    val uri = androidx.core.content.FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
    ctx.startActivity(android.content.Intent.createChooser(android.content.Intent(android.content.Intent.ACTION_SEND)
        .setType("application/json").putExtra(android.content.Intent.EXTRA_STREAM, uri)
        .addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION), "Export your data"))
}

// ---------------- Share sheet receiver ----------------
@Composable
fun ShareScreen(onDone: () -> Unit, vm: ShareVM = hiltViewModel()) {
    val ui by vm.ui.collectAsStateWithLifecycle(); val text by vm.inbox.pending.collectAsStateWithLifecycle()
    var platform by remember { mutableStateOf(Platform.Instagram) }; var cat by remember { mutableStateOf(Category.Story) }
    LaunchedEffect(ui.done) { if (ui.done) onDone() }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).then(screenPad)) {
        ScreenTitle("Share to friends", "Friends you've both approved can see it.")
        NaraCard(Modifier.fillMaxWidth()) {
            Text((text ?: "").take(140), style = MaterialTheme.typography.bodyMedium, maxLines = 3)
            Spacer(Modifier.height(Space.sm))
            Text("Only a link or a fingerprint is saved. Your text is never stored.", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        SectionLabel("Platform")
        Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) { Platform.entries.forEach { p ->
            FilterChip(platform == p, { platform = p }, { Text(p.label) }, leadingIcon = { Icon(p.icon(), null, Modifier.size(18.dp)) }) } }
        SectionLabel("Type")
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(Space.sm)) { Category.entries.forEach { c ->
            FilterChip(cat == c, { cat = c }, { Text(c.label) }) } }
        Spacer(Modifier.height(Space.md))
        if (ui.error) Text("Couldn't share. Check your connection and try again.", color = MaterialTheme.colorScheme.error)
        PrimaryButton("Share", { vm.share(platform, cat) }, Modifier.fillMaxWidth(), loading = ui.sending)
        Spacer(Modifier.height(Space.sm))
        SecondaryButton("Cancel", { vm.cancel(); onDone() }, Modifier.fillMaxWidth())
    }
}
