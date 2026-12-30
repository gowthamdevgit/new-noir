package com.company.noir.presentation.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class NoirNotificationType(val defaultDurationMs: Long) {
    SUCCESS(3000L),
    INFO(3000L),
    WARNING(4000L),
    ERROR(5000L),
    LOADING(0L) // Stays until dismissed/replaced
}

data class NoirNotificationData(
    val id: Long = System.nanoTime(),
    val type: NoirNotificationType = NoirNotificationType.INFO,
    val title: String,
    val message: String,
    val actionLabel: String? = null,
    val onAction: (() -> Unit)? = null,
    val durationMs: Long = type.defaultDurationMs
)

object NoirTopNotificationManager {
    private val _current = MutableStateFlow<NoirNotificationData?>(null)
    val current: StateFlow<NoirNotificationData?> = _current.asStateFlow()

    fun show(notification: NoirNotificationData) {
        val existing = _current.value
        // Suppress identical back-to-back duplicate notifications
        if (existing != null && existing.title == notification.title && existing.message == notification.message && existing.type == notification.type) {
            return
        }
        android.util.Log.d("NOIR_TOP_NOTIFICATION", "[${notification.type}] ${notification.title}: ${notification.message}")
        _current.value = notification
    }

    fun success(title: String, message: String) =
        show(NoirNotificationData(type = NoirNotificationType.SUCCESS, title = title, message = message))

    fun error(title: String, message: String) =
        show(NoirNotificationData(type = NoirNotificationType.ERROR, title = title, message = message))

    fun warning(title: String, message: String) =
        show(NoirNotificationData(type = NoirNotificationType.WARNING, title = title, message = message))

    fun info(title: String, message: String) =
        show(NoirNotificationData(type = NoirNotificationType.INFO, title = title, message = message))

    fun dismiss(id: Long? = null) {
        if (id == null || _current.value?.id == id) {
            _current.value = null
        }
    }
}

@Composable
fun NoirTopNotificationHost(
    notification: NoirNotificationData?,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val progress = remember(notification?.id) { Animatable(1f) }

    LaunchedEffect(notification?.id) {
        val n = notification ?: return@LaunchedEffect
        if (n.durationMs > 0L) {
            progress.snapTo(1f)
            progress.animateTo(
                targetValue = 0f,
                animationSpec = tween(durationMillis = n.durationMs.toInt(), easing = LinearEasing)
            )
            onDismiss()
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .displayCutoutPadding()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        contentAlignment = Alignment.TopCenter
    ) {
        AnimatedVisibility(
            visible = notification != null,
            enter = slideInVertically(
                initialOffsetY = { -it - 40 },
                animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = 0.85f)
            ) + fadeIn(tween(180)),
            exit = slideOutVertically(
                targetOffsetY = { -it - 40 },
                animationSpec = tween(220)
            ) + fadeOut(tween(160))
        ) {
            notification?.let { n ->
                val accent = when (n.type) {
                    NoirNotificationType.SUCCESS -> Color(0xFF4ADE80)
                    NoirNotificationType.ERROR -> Color(0xFFF87171)
                    NoirNotificationType.WARNING -> Color(0xFFFBBF24)
                    NoirNotificationType.INFO -> Color(0xFF60A5FA)
                    NoirNotificationType.LOADING -> Color(0xFF60A5FA)
                }

                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = Color(0xF0141418),
                    border = BorderStroke(0.75.dp, accent.copy(alpha = 0.45f)),
                    shadowElevation = 18.dp,
                    modifier = Modifier
                        .widthIn(max = 520.dp)
                        .fillMaxWidth()
                        .pointerInput(n.id) {
                            detectVerticalDragGestures { _, dragAmount ->
                                if (dragAmount < -18f) {
                                    onDismiss()
                                }
                            }
                        }
                ) {
                    Column {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 14.dp, end = 6.dp, top = 12.dp, bottom = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (n.type == NoirNotificationType.LOADING) {
                                CircularProgressIndicator(
                                    color = accent,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(20.dp)
                                )
                            } else {
                                Icon(
                                    imageVector = when (n.type) {
                                        NoirNotificationType.SUCCESS -> Icons.Default.CheckCircle
                                        NoirNotificationType.ERROR -> Icons.Default.Error
                                        NoirNotificationType.WARNING -> Icons.Default.Warning
                                        else -> Icons.Default.Info
                                    },
                                    contentDescription = null,
                                    tint = accent,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                if (n.title.isNotBlank()) {
                                    Text(
                                        text = n.title,
                                        color = Color.White,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = n.message,
                                    color = Color(0xFFD4D4D8),
                                    fontSize = 12.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (!n.actionLabel.isNullOrBlank() && n.onAction != null) {
                                TextButton(onClick = {
                                    n.onAction.invoke()
                                    onDismiss()
                                }) {
                                    Text(n.actionLabel, color = accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                            IconButton(onClick = onDismiss, modifier = Modifier.size(34.dp)) {
                                Icon(Icons.Default.Close, contentDescription = "Dismiss", tint = Color(0xFFA1A1AA), modifier = Modifier.size(16.dp))
                            }
                        }
                        if (n.durationMs > 0L) {
                            LinearProgressIndicator(
                                progress = { progress.value },
                                color = accent,
                                trackColor = Color.Transparent,
                                modifier = Modifier.fillMaxWidth().height(2.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
