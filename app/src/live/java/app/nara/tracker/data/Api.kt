package app.nara.tracker.data

import app.nara.tracker.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/** Never carries response bodies: errors expose only the status code, so no private data reaches logs. */
class ApiException(val code: Int) : Exception("HTTP $code")

@Singleton
class Api @Inject constructor(private val store: SessionStore) {
    private val http = OkHttpClient.Builder().connectTimeout(15, TimeUnit.SECONDS).readTimeout(20, TimeUnit.SECONDS).build()
    private val base = BuildConfig.SUPABASE_URL.trimEnd('/')
    private val anon = BuildConfig.SUPABASE_ANON_KEY
    private val json = "application/json".toMediaType()
    private val lock = Mutex()

    suspend fun request(
        method: String, path: String, body: String? = null, auth: Boolean = true,
        headers: Map<String, String> = emptyMap(), retry: Boolean = true,
    ): String {
        if (auth && store.signedIn && store.expiresAtMs - System.currentTimeMillis() < 60_000) refresh()
        return withContext(Dispatchers.IO) {
            val b = Request.Builder().url(base + path).header("apikey", anon)
            b.header("Authorization", "Bearer " + (if (auth) store.access ?: anon else anon))
            headers.forEach { (k, v) -> b.header(k, v) }
            val rb = body?.toRequestBody(json) ?: if (method == "GET" || method == "DELETE") null else "".toRequestBody(json)
            b.method(method, rb)
            http.newCall(b.build()).execute().use { r ->
                if (r.code == 401 && auth && retry && refresh()) return@withContext request(method, path, body, auth, headers, false)
                if (!r.isSuccessful) throw ApiException(r.code)
                r.body?.string().orEmpty()
            }
        }
    }
    suspend fun array(path: String) = JSONArray(request("GET", path).ifBlank { "[]" })

    /** Single-flight refresh. On rejection the session is cleared (forces re-login). */
    suspend fun refresh(): Boolean {
        return lock.withLock {
            if (store.expiresAtMs - System.currentTimeMillis() >= 60_000) return@withLock true   // someone else refreshed
            val rt = store.refresh ?: return@withLock false
            withContext(Dispatchers.IO) {
                val req = Request.Builder().url("$base/auth/v1/token?grant_type=refresh_token").header("apikey", anon)
                    .post(JSONObject().put("refresh_token", rt).toString().toRequestBody(json)).build()
                runCatching {
                    http.newCall(req).execute().use { r ->
                        if (!r.isSuccessful) {
                            if (r.code in 400..401) store.clear()
                            false
                        } else {
                            storeSession(JSONObject(r.body!!.string()))
                            true
                        }
                    }
                }.getOrDefault(false)
            }
        }
    }
    fun storeSession(o: JSONObject) = store.save(o.getString("access_token"), o.getString("refresh_token"),
        o.optLong("expires_in", 900), o.getJSONObject("user").getString("id"))
}
