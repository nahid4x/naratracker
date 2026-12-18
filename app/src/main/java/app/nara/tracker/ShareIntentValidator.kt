package app.nara.tracker

import java.net.URI

/** Validates incoming share-sheet text before it can become a User Shared event. */
object ShareIntentValidator {
    private const val MAX = 2_000
    fun sanitize(raw: String?): String? {
        val t = raw?.trim()?.filter { !it.isISOControl() || it == '\n' } ?: return null
        return if (t.isEmpty() || t.length > MAX) null else t
    }
    /** Only https links are accepted as shared links. */
    fun isSafeLink(s: String): Boolean = runCatching { URI(s).let { it.scheme == "https" && !it.host.isNullOrBlank() } }.getOrDefault(false)
}

fun sha256Hex(s: String): String =
    java.security.MessageDigest.getInstance("SHA-256").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }
