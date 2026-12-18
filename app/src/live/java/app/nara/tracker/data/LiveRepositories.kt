package app.nara.tracker.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import app.nara.tracker.ShareIntentValidator
import app.nara.tracker.domain.*
import app.nara.tracker.push.Push
import app.nara.tracker.sha256Hex
import dagger.hilt.android.qualifiers.ApplicationContext
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.OffsetDateTime
import javax.inject.Inject
import javax.inject.Singleton

private const val REDIRECT = "https%3A%2F%2Fnara.example.app%2Fauth"
internal fun Platform.db() = name.lowercase()
internal fun Category.db() = when (this) { Category.Story -> "story"; Category.Status -> "status"; Category.SharedLink -> "shared_link"; Category.Post -> "post" }
internal fun platformOf(s: String) = Platform.entries.first { it.db() == s }
internal fun categoryOf(s: String) = Category.entries.first { it.db() == s }
internal fun ts(o: JSONObject, k: String): Instant = OffsetDateTime.parse(o.getString(k)).toInstant()
private fun JSONArray.objects() = (0 until length()).map { getJSONObject(it) }
private inline fun <T> safe(block: () -> T): Result<T> = runCatching(block)

@Singleton
class LiveAuth @Inject constructor(private val api: Api, private val store: SessionStore) : AuthRepository {
    override fun isSignedIn() = store.signedIn
    override suspend fun displayName(): String = runCatching {
        api.array("/rest/v1/profiles?select=display_name&id=eq.${store.userId}").getJSONObject(0).getString("display_name")
    }.getOrDefault("there")

    override suspend fun signIn(email: String, password: String) = safe {
        val r = JSONObject(api.request("POST", "/auth/v1/token?grant_type=password",
            JSONObject().put("email", email).put("password", password).toString(), auth = false))
        api.storeSession(r); registerDevice()
    }
    override suspend fun register(name: String, email: String, password: String) = safe {
        store.pendingEmail = email
        val r = JSONObject(api.request("POST", "/auth/v1/signup?redirect_to=$REDIRECT",
            JSONObject().put("email", email).put("password", password)
                .put("data", JSONObject().put("display_name", name)).toString(), auth = false))
        if (r.has("access_token")) { api.storeSession(r); registerDevice() }   // only when confirmations are off
    }
    override suspend fun requestReset(email: String) = safe {
        api.request("POST", "/auth/v1/recover?redirect_to=$REDIRECT", JSONObject().put("email", email).toString(), auth = false); Unit
    }
    override suspend fun resendVerification() = safe {
        val e = store.pendingEmail ?: error("no email")
        api.request("POST", "/auth/v1/resend?redirect_to=$REDIRECT", JSONObject().put("type", "signup").put("email", e).toString(), auth = false); Unit
    }
    override suspend fun acceptLinkSession(accessToken: String, refreshToken: String) = safe {
        val u = JSONObject(api.request("GET", "/auth/v1/user", auth = false, headers = mapOf("Authorization" to "Bearer $accessToken")))
        store.save(accessToken, refreshToken, 900, u.getString("id")); registerDevice()
    }
    override suspend fun setNewPassword(password: String) = safe {
        api.request("PUT", "/auth/v1/user", JSONObject().put("password", password).toString()); Unit
    }
    override suspend fun signOut(everywhere: Boolean) = safe {
        runCatching {
            store.deviceId?.let { api.request("DELETE", "/rest/v1/user_devices?id=eq.$it") }
            api.request("POST", "/auth/v1/logout?scope=${if (everywhere) "global" else "local"}")
        }
        store.clear()
    }
    override suspend fun sessions() = safe {
        api.array("/rest/v1/user_devices?select=id,device_name&order=last_seen_at.desc").objects().map {
            DeviceSession(it.getString("id"), it.optString("device_name", "Device"), it.getString("id") == store.deviceId) }
    }
    override suspend fun revokeSession(id: String) = safe { api.request("DELETE", "/rest/v1/user_devices?id=eq.$id"); Unit }
    override suspend fun saveFcmToken(token: String) {
        store.fcmToken = token
        val d = store.deviceId ?: return
        runCatching { api.request("PATCH", "/rest/v1/user_devices?id=eq.$d", JSONObject().put("fcm_token", token).toString()) }
    }
    private suspend fun registerDevice() {
        val token = Push.currentToken()?.also { store.fcmToken = it }
        val body = JSONObject().put("user_id", store.userId).put("device_name", Build.MODEL.take(80))
            .put("fcm_token", token ?: JSONObject.NULL)
        val res = api.request("POST", "/rest/v1/user_devices", body.toString(), headers = mapOf("Prefer" to "return=representation"))
        store.deviceId = JSONArray(res).getJSONObject(0).getString("id")
    }
}

@Singleton
class LiveActivity @Inject constructor(private val api: Api, private val store: SessionStore) : ActivityRepository {
    override suspend fun timeline() = safe {
        api.array("/rest/v1/activity_events?select=id,actor_id,platform,category,source_type,source_ref,occurred_at,profiles(display_name)&order=occurred_at.desc&limit=100")
            .objects().map {
                ActivityEvent(it.getString("id"), it.getString("actor_id"),
                    it.optJSONObject("profiles")?.optString("display_name") ?: "Friend",
                    platformOf(it.getString("platform")), categoryOf(it.getString("category")),
                    if (it.getString("source_type") == "verified") SourceType.Verified else SourceType.UserShared,
                    it.getString("source_ref"), ts(it, "occurred_at"))
            }
    }
    override suspend fun createUserShared(platform: Platform, category: Category, text: String) = safe {
        val clean = ShareIntentValidator.sanitize(text) ?: error("invalid")
        val ref = if (ShareIntentValidator.isSafeLink(clean) && clean.length <= 512) clean else "text:" + sha256Hex(clean).take(16)
        val now = Instant.now()
        val uid = store.userId!!
        val body = JSONObject().put("actor_id", uid).put("platform", platform.db()).put("category", category.db())
            .put("source_type", "user_shared").put("source_ref", ref).put("occurred_at", now.toString())
            .put("dedupe_key", sha256Hex("$uid|${platform.db()}|${category.db()}|$clean|${now.toEpochMilli()}").take(40))
        api.request("POST", "/rest/v1/activity_events", body.toString(), headers = mapOf("Prefer" to "return=minimal")); Unit
    }
}

internal fun parsePerms(a: JSONArray) = a.objects().map {
    Perm(it.getString("owner_id"), it.getString("viewer_id"), categoryOf(it.getString("category")), it.getBoolean("enabled"),
        !it.isNull("owner_approved_at"), !it.isNull("viewer_approved_at"), it.getBoolean("paused"), !it.isNull("revoked_at"))
}
private const val PERM_COLS = "owner_id,viewer_id,category,enabled,owner_approved_at,viewer_approved_at,paused,revoked_at"

@Singleton
class LiveFriends @Inject constructor(private val api: Api, private val store: SessionStore) : FriendsRepository {
    private val me get() = store.userId!!
    private fun pair(id: String) = "or=(and(requester_id.eq.$me,addressee_id.eq.$id),and(requester_id.eq.$id,addressee_id.eq.$me))"

    override suspend fun friends() = safe {
        val rows = api.array("/rest/v1/friendships?select=requester_id,addressee_id,status").objects().filter { it.getString("status") != "blocked" }
        if (rows.isEmpty()) return@safe emptyList()
        val others = rows.map { if (it.getString("requester_id") == me) it.getString("addressee_id") else it.getString("requester_id") }
        val names = api.array("/rest/v1/profiles?select=id,display_name&id=in.(${others.joinToString(",")})").objects()
            .associate { it.getString("id") to it.getString("display_name") }
        val perms = parsePerms(api.array("/rest/v1/sharing_permissions?select=$PERM_COLS"))
        rows.map { r ->
            val other = if (r.getString("requester_id") == me) r.getString("addressee_id") else r.getString("requester_id")
            val status = when {
                r.getString("status") == "accepted" -> FriendStatus.Accepted
                r.getString("addressee_id") == me -> FriendStatus.PendingIncoming
                else -> FriendStatus.PendingOutgoing
            }
            Friend(other, names[other] ?: "Friend", status,
                if (status == FriendStatus.Accepted) SharingStateResolver.resolve(me, other, perms) else SharingState.Off)
        }.sortedBy { it.name.lowercase() }
    }
    override suspend fun respond(id: String, accept: Boolean) = safe {
        val f = "requester_id=eq.$id&addressee_id=eq.$me&status=eq.pending"
        if (accept) api.request("PATCH", "/rest/v1/friendships?$f", """{"status":"accepted"}""") else api.request("DELETE", "/rest/v1/friendships?$f"); Unit
    }
    override suspend fun remove(id: String) = safe { api.request("DELETE", "/rest/v1/friendships?${pair(id)}"); Unit }
    override suspend fun block(id: String) = safe {
        api.request("PATCH", "/rest/v1/friendships?${pair(id)}", JSONObject().put("status", "blocked").put("blocked_by", me).toString()); Unit
    }
    override suspend fun invite(email: String) = safe {
        api.request("POST", "/rest/v1/rpc/invite_friend", JSONObject().put("p_email", email).toString()); Unit
    }
    override suspend fun approveIncoming(id: String) = safe {
        api.array("/rest/v1/sharing_permissions?select=category&owner_id=eq.$id&viewer_id=eq.$me&viewer_approved_at=is.null&revoked_at=is.null&enabled=eq.true")
            .objects().forEach { api.request("POST", "/rest/v1/rpc/approve_share", JSONObject().put("p_owner", id).put("p_category", it.getString("category")).toString()) }
    }
}

@Singleton
class LiveNotifications @Inject constructor(private val api: Api) : NotificationsRepository {
    override suspend fun all() = safe {
        api.array("/rest/v1/notifications?select=id,read_at,created_at,activity_events(platform,category,profiles(display_name))&order=created_at.desc&limit=100")
            .objects().map {
                val ev = it.optJSONObject("activity_events")      // null once access is revoked: nothing leaks
                val name = ev?.optJSONObject("profiles")?.optString("display_name") ?: "A friend"
                val text = when (ev?.optString("category")) {
                    "story" -> "$name shared a story"; "status" -> "$name shared a status"
                    "shared_link" -> "$name shared a link"; "post" -> "$name posted"
                    else -> "Activity is no longer available" }
                AppNotification(it.getString("id"), ev?.let { e -> platformOf(e.getString("platform")) } ?: Platform.Instagram,
                    text, ts(it, "created_at"), !it.isNull("read_at"))
            }
    }
    override suspend fun markAllRead() = safe {
        api.request("PATCH", "/rest/v1/notifications?read_at=is.null", JSONObject().put("read_at", Instant.now().toString()).toString()); Unit
    }
}

@Singleton
class LiveAccounts @Inject constructor(private val api: Api, private val store: SessionStore, @ApplicationContext private val ctx: Context) : AccountsRepository {
    override suspend fun accounts() = safe {
        val rows = api.array("/rest/v1/social_accounts?select=platform,status,scopes").objects().associateBy { it.getString("platform") }
        Platform.entries.map { p ->
            val row = rows[p.db()]
            when {
                p != Platform.Facebook -> SocialAccount(p, LinkStatus.Limited, "Limited · User Shared only. This platform has no official activity API.", listOf("Android share sheet"))
                row?.getString("status") == "connected" -> SocialAccount(p, LinkStatus.Connected, "Official OAuth. Only events you authorize.",
                    (0 until row.getJSONArray("scopes").length()).map { row.getJSONArray("scopes").getString(it) })
                else -> SocialAccount(p, LinkStatus.Disconnected, "Official OAuth available. Verified events need Meta app review.", listOf("Android share sheet"))
            }
        }
    }
    override suspend fun connect(p: Platform) = safe {
        require(p == Platform.Facebook)
        val url = JSONObject(api.request("POST", "/functions/v1/oauth-start", JSONObject().put("platform", p.db()).toString())).getString("url")
        require(url.startsWith("https://www.facebook.com/"))          // never open arbitrary URLs
        ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
    override suspend fun disconnect(p: Platform) = safe {
        api.request("DELETE", "/rest/v1/social_accounts?platform=eq.${p.db()}&user_id=eq.${store.userId}"); Unit   // tokens cascade
    }
}

@Singleton
class LivePrivacy @Inject constructor(private val api: Api, private val store: SessionStore, private val friends: LiveFriends) : PrivacyRepository {
    private val me get() = store.userId!!
    override suspend fun permissions() = safe {
        val mine = parsePerms(api.array("/rest/v1/sharing_permissions?select=$PERM_COLS&owner_id=eq.$me"))
        friends.friends().getOrThrow().filter { it.status == FriendStatus.Accepted }.map { f ->
            val g = mine.filter { it.viewer == f.id }
            FriendPermission(f, Category.entries.associateWith { c -> g.any { it.category == c && it.live } }, g.any { it.live && it.paused })
        }
    }
    private fun key(f: String, c: Category? = null) = "owner_id=eq.$me&viewer_id=eq.$f" + (c?.let { "&category=eq.${it.db()}" } ?: "")
    override suspend fun setCategory(friendId: String, c: Category, on: Boolean) = safe {
        val now = Instant.now().toString()
        if (!on) { api.request("PATCH", "/rest/v1/sharing_permissions?${key(friendId, c)}", """{"enabled":false}"""); return@safe }
        val patched = api.request("PATCH", "/rest/v1/sharing_permissions?${key(friendId, c)}",
            JSONObject().put("enabled", true).put("owner_approved_at", now).put("revoked_at", JSONObject.NULL).toString(),
            headers = mapOf("Prefer" to "return=representation"))
        if (JSONArray(patched.ifBlank { "[]" }).length() == 0)
            api.request("POST", "/rest/v1/sharing_permissions", JSONObject().put("owner_id", me).put("viewer_id", friendId)
                .put("category", c.db()).put("enabled", true).put("owner_approved_at", now).toString())
        Unit
    }
    override suspend fun setPaused(friendId: String, paused: Boolean) = safe {
        api.request("PATCH", "/rest/v1/sharing_permissions?${key(friendId)}", JSONObject().put("paused", paused).toString()); Unit
    }
    override suspend fun revoke(friendId: String) = safe {
        api.request("PATCH", "/rest/v1/sharing_permissions?${key(friendId)}",
            JSONObject().put("enabled", false).put("revoked_at", Instant.now().toString()).toString()); Unit
    }
    override suspend fun deleteMyActivity() = safe { api.request("DELETE", "/rest/v1/activity_events?actor_id=eq.$me"); Unit }
    override suspend fun exportData() = safe { api.request("POST", "/functions/v1/export-data", "{}") }
    override suspend fun deleteAccount() = safe { api.request("POST", "/functions/v1/delete-account", "{}"); store.clear() }
}
