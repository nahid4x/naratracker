package app.nara.tracker.ui.components

import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.nara.tracker.domain.*
import app.nara.tracker.ui.theme.Space
import app.nara.tracker.ui.theme.nara
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

fun Platform.icon(): ImageVector = when (this) {
    Platform.Instagram -> Icons.Filled.CameraAlt
    Platform.Facebook -> Icons.Filled.Groups
    Platform.WhatsApp -> Icons.Filled.Chat
}

fun relative(t: Instant): String {
    val m = Duration.between(t, Instant.now()).toMinutes()
    return when { m < 1 -> "Just now"; m < 60 -> "$m min ago"; m < 1440 -> "${m / 60} h ago"
        else -> DateTimeFormatter.ofPattern("d MMM, HH:mm").withZone(ZoneId.systemDefault()).format(t) }
}
fun dayGroup(t: Instant): String {
    val d = Duration.between(t, Instant.now()).toDays()
    return when { d < 1 -> "Today"; d < 2 -> "Yesterday"; else -> DateTimeFormatter.ofPattern("EEEE, d MMM").withZone(ZoneId.systemDefault()).format(t) }
}

@Composable
fun NaraCard(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    val border = BorderStroke(1.dp, MaterialTheme.nara.outline)
    if (onClick != null) Card(onClick, modifier, shape = MaterialTheme.shapes.large, colors = colors, border = border) {
        Column(Modifier.padding(Space.md), content = content) }
    else Card(modifier, shape = MaterialTheme.shapes.large, colors = colors, border = border) {
        Column(Modifier.padding(Space.md), content = content) }
}

@Composable
fun Avatar(name: String, size: Int = 40) {
    Box(Modifier.size(size.dp).clip(CircleShape).background(MaterialTheme.nara.surfaceHigh)
        .semantics { contentDescription = "Avatar of $name" }, contentAlignment = Alignment.Center) {
        Text(name.take(1).uppercase(), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.nara.accent)
    }
}

@Composable
fun SourceBadge(s: SourceType) {
    val c = if (s == SourceType.Verified) MaterialTheme.nara.verified else MaterialTheme.nara.userShared
    val icon = if (s == SourceType.Verified) Icons.Filled.Verified else Icons.Filled.IosShare
    Row(Modifier.clip(RoundedCornerShape(50)).background(c.copy(alpha = .14f)).padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = c, modifier = Modifier.size(14.dp)); Spacer(Modifier.width(6.dp))
        Text(s.label, style = MaterialTheme.typography.labelMedium, color = c)
    }
}

@Composable
fun ActivityRow(e: ActivityEvent) {
    NaraCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Avatar(e.actorName)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("${e.actorName} · ${e.category.label.lowercase()}", style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(e.platform.icon(), e.platform.label, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.width(4.dp))
                    Text("${e.platform.label} · ${relative(e.occurredAt)}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        Spacer(Modifier.height(Space.sm)); SourceBadge(e.sourceType)
    }
}

// ---------- state scaffolding: skeleton / empty / error ----------
@Composable
fun Skeleton(modifier: Modifier = Modifier) {
    val a by rememberInfiniteTransition(label = "sk").animateFloat(.35f, .8f,
        infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "a")
    Box(modifier.clip(MaterialTheme.shapes.medium).alpha(a).background(MaterialTheme.nara.surfaceHigh))
}
@Composable
fun SkeletonList(rows: Int = 5) {
    Column(verticalArrangement = Arrangement.spacedBy(Space.sm), modifier = Modifier.semantics { contentDescription = "Loading" }) {
        repeat(rows) { Skeleton(Modifier.fillMaxWidth().height(84.dp)) }
    }
}
@Composable
fun EmptyState(icon: ImageVector, title: String, body: String, action: String? = null, onAction: () -> Unit = {}) {
    Column(Modifier.fillMaxWidth().padding(Space.xl), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(icon, null, Modifier.size(48.dp), tint = MaterialTheme.nara.accent)
        Spacer(Modifier.height(Space.md))
        Text(title, style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(Space.sm))
        Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (action != null) { Spacer(Modifier.height(Space.md)); PrimaryButton(action, onAction) }
    }
}
@Composable
fun ErrorState(message: String, onRetry: () -> Unit) =
    EmptyState(Icons.Filled.CloudOff, "Couldn't load this", "$message Check your connection and try again.", "Retry", onRetry)

@Composable
fun <T> StateHost(state: UiState<T>, onRetry: () -> Unit, empty: @Composable () -> Unit,
                  skeleton: @Composable () -> Unit = { SkeletonList() }, content: @Composable (T) -> Unit) {
    when (state) {
        UiState.Loading -> skeleton()
        UiState.Empty -> empty()
        is UiState.Error -> ErrorState(state.message, onRetry)
        is UiState.Content -> content(state.data)
    }
}

// ---------- buttons ----------
@Composable
fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, loading: Boolean = false) {
    val h = LocalHapticFeedback.current
    Button({ h.performHapticFeedback(HapticFeedbackType.TextHandleMove); onClick() }, modifier.heightIn(min = 52.dp),
        enabled = enabled && !loading, shape = MaterialTheme.shapes.medium) {
        if (loading) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
        else Text(text, style = MaterialTheme.typography.titleMedium)
    }
}
@Composable
fun SecondaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, destructive: Boolean = false) {
    val c = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
    OutlinedButton(onClick, modifier.heightIn(min = 48.dp), shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, if (destructive) c else MaterialTheme.nara.outline)) { Text(text, color = c) }
}

@Composable
fun ScreenTitle(title: String, subtitle: String? = null) {
    Column(Modifier.padding(bottom = Space.md)) {
        Text(title, style = MaterialTheme.typography.displaySmall)
        if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
@Composable
fun SectionLabel(text: String) = Text(text, style = MaterialTheme.typography.titleSmall,
    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = Space.md, bottom = Space.xs))

/** Confirmation for destructive actions. */
@Composable
fun ConfirmDialog(title: String, body: String, confirm: String, onConfirm: () -> Unit, onDismiss: () -> Unit) =
    AlertDialog(onDismissRequest = onDismiss, title = { Text(title) }, text = { Text(body) },
        confirmButton = { TextButton(onConfirm) { Text(confirm, color = MaterialTheme.colorScheme.error) } },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } })
