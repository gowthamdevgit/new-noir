package com.company.noir.presentation.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircleOutline
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import coil.compose.SubcomposeAsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.company.noir.R
import com.company.noir.core.ExternalAudioMatcher
import com.company.noir.data.model.MediaItem
import com.company.noir.data.model.OttProviderInfo
import com.company.noir.data.model.WatchProgress
import com.company.noir.presentation.theme.LocalNoirAccent
import com.company.noir.presentation.theme.LocalNoirAccentSoft
import com.company.noir.presentation.theme.NoirColors
import com.company.noir.presentation.theme.parseHexColor
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

enum class BadgeTone {
    DEFAULT,
    ACCENT,
    SUCCESS,
    WARNING,
    ERROR,
    INFO,
    MUTED
}

@Composable
fun MediaBadge(
    text: String,
    modifier: Modifier = Modifier,
    tone: BadgeTone? = null,
    color: Color? = null,
    textColor: Color? = null,
    borderColor: Color? = null
) {
    val accent = LocalNoirAccent.current
    val accentSoft = LocalNoirAccentSoft.current
    val resolvedTone = tone ?: BadgeTone.DEFAULT

    val bg = color ?: when (resolvedTone) {
        BadgeTone.ACCENT -> accentSoft
        BadgeTone.SUCCESS -> NoirColors.SuccessSoft
        BadgeTone.WARNING -> NoirColors.WarningSoft
        BadgeTone.ERROR -> NoirColors.ErrorSoft
        BadgeTone.INFO -> NoirColors.InfoSoft
        BadgeTone.MUTED -> Color.White.copy(alpha = 0.06f)
        BadgeTone.DEFAULT -> Color.Black.copy(alpha = 0.72f)
    }
    val fg = textColor ?: when (resolvedTone) {
        BadgeTone.ACCENT -> accent
        BadgeTone.SUCCESS -> Color(0xFF4ADE80)
        BadgeTone.WARNING -> Color(0xFFFBBF24)
        BadgeTone.ERROR -> Color(0xFFF87171)
        BadgeTone.INFO -> Color(0xFF7DD3FC)
        BadgeTone.MUTED -> NoirColors.TextSecondary
        BadgeTone.DEFAULT -> Color.White
    }
    val stroke = borderColor ?: when (resolvedTone) {
        BadgeTone.ACCENT -> accent.copy(alpha = 0.42f)
        BadgeTone.SUCCESS -> NoirColors.Success.copy(alpha = 0.35f)
        BadgeTone.WARNING -> NoirColors.Warning.copy(alpha = 0.35f)
        BadgeTone.ERROR -> NoirColors.Error.copy(alpha = 0.35f)
        BadgeTone.INFO -> NoirColors.Info.copy(alpha = 0.35f)
        BadgeTone.MUTED -> Color.White.copy(alpha = 0.12f)
        BadgeTone.DEFAULT -> Color.White.copy(alpha = 0.16f)
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(5.dp))
            .background(bg)
            .border(0.75.dp, stroke, RoundedCornerShape(5.dp))
            .padding(horizontal = 6.dp, vertical = 2.5.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text.uppercase(Locale.getDefault()),
            color = fg,
            fontSize = 9.5.sp,
            lineHeight = 11.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.5.sp,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun TamilAudioBadge(modifier: Modifier = Modifier) {
    MediaBadge(
        text = "TAMIL",
        modifier = modifier,
        tone = BadgeTone.ACCENT
    )
}

@Composable
fun LivePulseBadge(modifier: Modifier = Modifier) {
    val accent = LocalNoirAccent.current
    val transition = rememberInfiniteTransition(label = "liveDot")
    val dotAlpha by transition.animateFloat(
        initialValue = 0.45f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(750), RepeatMode.Reverse),
        label = "dotAlpha"
    )
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(5.dp))
            .background(accent)
            .padding(horizontal = 6.dp, vertical = 2.5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(5.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = dotAlpha))
        )
        Text(
            text = "LIVE",
            color = Color.White,
            fontSize = 9.5.sp,
            lineHeight = 11.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.6.sp,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
fun NoirFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
    count: Int? = null
) {
    val accent = LocalNoirAccent.current
    val bg by animateColorAsState(
        targetValue = if (selected) accent else NoirColors.Card,
        animationSpec = tween(160),
        label = "chipBg"
    )
    val border by animateColorAsState(
        targetValue = if (selected) accent else NoirColors.Border,
        animationSpec = tween(160),
        label = "chipBorder"
    )
    val fg by animateColorAsState(
        targetValue = if (selected) Color.White else NoirColors.TextSecondary,
        animationSpec = tween(160),
        label = "chipFg"
    )

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(bg)
            .border(1.dp, border, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        if (leadingIcon != null) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(14.dp)
            )
        }
        Text(
            text = label,
            color = fg,
            fontSize = 12.sp,
            lineHeight = 15.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
        if (count != null && count > 0) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .background(if (selected) Color.Black.copy(alpha = 0.25f) else NoirColors.Elevated)
                    .padding(horizontal = 4.dp, vertical = 1.dp)
            ) {
                Text(
                    text = count.toString(),
                    color = fg,
                    fontSize = 10.sp,
                    lineHeight = 12.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}

@Composable
fun NoirShimmerBrush(): Brush {
    val transition = rememberInfiniteTransition(label = "shimmer")
    val xOffset by transition.animateFloat(
        initialValue = -400f,
        targetValue = 1200f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1250, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmerX"
    )
    return Brush.linearGradient(
        colors = listOf(
            NoirColors.SkeletonBase,
            NoirColors.SkeletonHighlight,
            NoirColors.SkeletonBase
        ),
        start = Offset(xOffset, 0f),
        end = Offset(xOffset + 320f, 180f)
    )
}

@Composable
fun NoirAsyncImage(
    url: String?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    fallbackIcon: ImageVector = Icons.Default.Movie,
    fallbackText: String? = null
) {
    val cleanUrl = url?.trim()?.takeIf { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }
    val context = LocalContext.current

    if (cleanUrl == null) {
        NoirImagePlaceholder(
            modifier = modifier,
            icon = fallbackIcon,
            label = fallbackText
        )
        return
    }

    val request = remember(cleanUrl) {
        ImageRequest.Builder(context)
            .data(cleanUrl)
            .crossfade(220)
            .memoryCachePolicy(CachePolicy.ENABLED)
            .diskCachePolicy(CachePolicy.ENABLED)
            .build()
    }

    SubcomposeAsyncImage(
        model = request,
        contentDescription = contentDescription,
        contentScale = contentScale,
        modifier = modifier,
        loading = {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(NoirShimmerBrush())
            )
        },
        error = {
            NoirImagePlaceholder(
                modifier = Modifier.fillMaxSize(),
                icon = fallbackIcon,
                label = fallbackText
            )
        }
    )
}

@Composable
private fun NoirImagePlaceholder(
    modifier: Modifier = Modifier,
    icon: ImageVector,
    label: String?
) {
    Box(
        modifier = modifier.background(
            Brush.linearGradient(
                listOf(Color(0xFF19191F), Color(0xFF111115), Color(0xFF0A0A0C))
            )
        ),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = NoirColors.TextTertiary.copy(alpha = 0.6f),
                modifier = Modifier.size(24.dp)
            )
            if (!label.isNullOrBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodySmall,
                    color = NoirColors.TextTertiary,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun NoirWordmarkHeader(
    onExtensionsClick: () -> Unit,
    onRefreshClick: () -> Unit,
    onSearchClick: () -> Unit,
    modifier: Modifier = Modifier,
    isRefreshing: Boolean = false,
    extensionsIcon: ImageVector,
    searchIcon: ImageVector
) {
    val accent = LocalNoirAccent.current
    val transition = rememberInfiniteTransition(label = "wordmark")
    val shimmerX by transition.animateFloat(
        initialValue = -120f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "wordmarkX"
    )
    val wordmarkBrush = Brush.linearGradient(
        colors = listOf(Color.White, Color.White, accent, Color.White, Color.White),
        start = Offset(shimmerX - 80f, 0f),
        end = Offset(shimmerX + 100f, 20f)
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(Color.Black.copy(alpha = 0.88f))
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(60.dp)
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.noir_logo),
                    contentDescription = "NOIR",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(8.dp))
                )
                Text(
                    text = "NOIR",
                    style = TextStyle(
                        brush = wordmarkBrush,
                        fontSize = 20.sp,
                        lineHeight = 24.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 4.5.sp
                    ),
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                IconButton(onClick = onExtensionsClick) {
                    Icon(
                        imageVector = extensionsIcon,
                        contentDescription = "Extensions",
                        tint = NoirColors.TextSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(onClick = onRefreshClick) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = "Refresh",
                        tint = if (isRefreshing) accent else NoirColors.TextSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(onClick = onSearchClick) {
                    Icon(
                        imageVector = searchIcon,
                        contentDescription = "Search",
                        tint = NoirColors.TextSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
        HorizontalDivider(color = NoirColors.Hairline, thickness = 0.5.dp)
    }
}

@Composable
fun NoirProfileAvatar(
    photoUrl: String?,
    initials: String,
    colorHex: String,
    size: Dp = 36.dp,
    cornerRadius: Dp = 11.dp,
    borderWidth: Dp = 1.dp,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val cleanUrl = photoUrl?.trim()?.takeIf {
        it.isNotEmpty() && !it.equals("null", ignoreCase = true)
    }
    val shape = RoundedCornerShape(cornerRadius)
    val baseModifier = modifier
        .size(size)
        .clip(shape)
        .background(parseHexColor(colorHex))
        .border(borderWidth, Color.White.copy(alpha = 0.24f), shape)
        .let { m -> if (onClick != null) m.clickable(onClick = onClick) else m }

    Box(
        modifier = baseModifier,
        contentAlignment = Alignment.Center
    ) {
        val glyph = initials.trim().take(1).uppercase().ifBlank { "N" }
        val fontSp = (size.value * 0.40f).coerceIn(11f, 26f).sp

        if (cleanUrl == null) {
            Text(
                text = glyph,
                fontSize = fontSp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                maxLines = 1
            )
        } else {
            val context = LocalContext.current
            val request = remember(cleanUrl) {
                ImageRequest.Builder(context)
                    .data(cleanUrl)
                    .crossfade(200)
                    .memoryCachePolicy(CachePolicy.ENABLED)
                    .diskCachePolicy(CachePolicy.ENABLED)
                    .build()
            }
            SubcomposeAsyncImage(
                model = request,
                contentDescription = "User profile avatar",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
                loading = {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            text = glyph,
                            fontSize = fontSp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1
                        )
                    }
                },
                error = {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            text = glyph,
                            fontSize = fontSp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1
                        )
                    }
                }
            )
        }
    }
}

@Composable
fun HomeOverlayHeader(
    isScrolled: Boolean,
    profileInitials: String,
    profileColorHex: String,
    profilePhotoUrl: String? = null,
    hasNotifications: Boolean,
    onLogoClick: () -> Unit,
    onSearchClick: () -> Unit,
    onNotificationsClick: () -> Unit,
    onProfileClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bgColor by animateColorAsState(
        targetValue = if (isScrolled) Color(0xF2060609) else Color.Transparent,
        animationSpec = tween(220),
        label = "homeHeaderBg"
    )
    val borderAlpha by animateFloatAsState(
        targetValue = if (isScrolled) 0.10f else 0f,
        animationSpec = tween(220),
        label = "homeHeaderBorder"
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(
                if (isScrolled) {
                    Brush.verticalGradient(listOf(bgColor, bgColor))
                } else {
                    Brush.verticalGradient(
                        listOf(
                            Color.Black.copy(alpha = 0.72f),
                            Color.Black.copy(alpha = 0.34f),
                            Color.Transparent
                        )
                    )
                }
            )
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Left: Official Noir PNG logo
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onLogoClick)
                    .padding(vertical = 2.dp, horizontal = 2.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.noir_logo),
                    contentDescription = "NOIR Logo",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.size(36.dp)
                )
            }

            // Right: Search, Notifications, Profile avatar with balanced spacing
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(end = 2.dp)
            ) {
                IconButton(
                    onClick = onSearchClick,
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(if (isScrolled) Color.White.copy(alpha = 0.06f) else Color.Black.copy(alpha = 0.42f))
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Search,
                        contentDescription = "Search",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Box {
                    IconButton(
                        onClick = onNotificationsClick,
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(if (isScrolled) Color.White.copy(alpha = 0.06f) else Color.Black.copy(alpha = 0.42f))
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Notifications,
                            contentDescription = "Notifications",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    if (hasNotifications) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(top = 7.dp, end = 7.dp)
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(LocalNoirAccent.current)
                        )
                    }
                }
                NoirProfileAvatar(
                    photoUrl = profilePhotoUrl,
                    initials = profileInitials,
                    colorHex = profileColorHex,
                    size = 34.dp,
                    cornerRadius = 11.dp,
                    onClick = onProfileClick
                )
            }
        }
        if (borderAlpha > 0f) {
            HorizontalDivider(color = Color.White.copy(alpha = borderAlpha), thickness = 0.5.dp)
        }
    }
}

@Composable
fun NoirTopAppBar(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {}
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(Color.Black.copy(alpha = 0.92f))
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(60.dp)
                .padding(horizontal = if (onBack != null) 6.dp else 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (onBack != null) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = Color.White
                    )
                }
                Spacer(Modifier.width(2.dp))
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineMedium,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = NoirColors.TextTertiary,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                content = actions
            )
        }
        HorizontalDivider(color = NoirColors.Hairline, thickness = 0.5.dp)
    }
}

@Composable
fun NoirSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    actionText: String? = null,
    onActionClick: (() -> Unit)? = null,
    trailingContent: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 12.dp, top = 6.dp, bottom = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 8.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = NoirColors.TextTertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            if (actionText != null && onActionClick != null) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onActionClick)
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = actionText,
                        style = MaterialTheme.typography.labelMedium,
                        color = NoirColors.TextSecondary,
                        maxLines = 1,
                        softWrap = false
                    )
                    Icon(
                        imageVector = Icons.Default.ChevronRight,
                        contentDescription = null,
                        tint = NoirColors.TextSecondary,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
            trailingContent?.invoke()
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NoirPosterCard(
    item: MediaItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    width: Dp? = 140.dp,
    landscape: Boolean = false,
    progressFraction: Float? = null,
    subtitle: String? = null,
    inWatchlist: Boolean = false,
    onToggleWatchlist: (() -> Unit)? = null
) {
    val accent = LocalNoirAccent.current
    val widthMod = if (width != null) modifier.width(width) else modifier.fillMaxWidth()
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.96f else 1f,
        animationSpec = spring(stiffness = 550f, dampingRatio = 0.72f),
        label = "posterScale"
    )
    val imdbScore = item.ratings.imdb?.takeIf { it > 0.0 }
    val tmdbScore = item.ratings.tmdb?.takeIf { it > 0.0 }
    val displayRating = imdbScore ?: item.primaryRating
    val isImdbRating = imdbScore != null
    val primaryProvider = item.ottProviders.firstOrNull()
    val displaySub = subtitle ?: listOfNotNull(
        item.year?.toString(),
        primaryProvider?.providerName ?: item.origin?.sourceName?.takeIf { it.isNotBlank() }
    ).joinToString(" · ").ifBlank { item.type.name }

    Column(
        modifier = widthMod
            .scale(scale)
            .clip(RoundedCornerShape(14.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(if (landscape) 16f / 9f else 2f / 3f)
                .clip(RoundedCornerShape(14.dp))
                .background(NoirColors.Card)
                .border(0.75.dp, NoirColors.Border, RoundedCornerShape(14.dp))
        ) {
            val imageUrl = if (landscape) item.backdropUrl ?: item.posterUrl else item.posterUrl ?: item.backdropUrl
            NoirAsyncImage(
                url = imageUrl,
                contentDescription = item.title,
                contentScale = ContentScale.Crop,
                fallbackIcon = Icons.Default.Movie,
                fallbackText = item.title,
                modifier = Modifier.fillMaxSize()
            )

            // Top & bottom gradient scrims for badge legibility
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .align(Alignment.TopCenter)
                    .background(
                        Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.74f), Color.Transparent))
                    )
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.78f)))
                    )
            )

            // Top overlay row with weight-safe spacing so left badges and right rating NEVER overlap
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .padding(7.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                FlowRow(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = if (displayRating != null && displayRating > 0.0) 6.dp else 0.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    maxLines = 1
                ) {
                    if (item.isTamilNative || item.isTamilDubbed) {
                        TamilAudioBadge()
                    }
                }

                if (displayRating != null && displayRating > 0.0) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (isImdbRating) Color(0xD91A1405) else Color.Black.copy(alpha = 0.76f))
                            .border(
                                0.75.dp,
                                if (isImdbRating) Color(0x99F5C518) else Color.White.copy(alpha = 0.14f),
                                RoundedCornerShape(6.dp)
                            )
                            .padding(horizontal = 5.dp, vertical = 2.5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        if (isImdbRating) {
                            Text(
                                text = "IMDb",
                                color = Color(0xFFF5C518),
                                fontSize = 8.5.sp,
                                lineHeight = 10.sp,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                                softWrap = false
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.Star,
                                contentDescription = null,
                                tint = NoirColors.Warning,
                                modifier = Modifier.size(10.dp)
                            )
                        }
                        Text(
                            text = String.format(Locale.US, "%.1f", displayRating),
                            color = Color.White,
                            fontSize = 9.5.sp,
                            lineHeight = 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            // Bottom overlay: OTT platform logo + optional watchlist toggle
            if ((primaryProvider?.logoUrl != null || onToggleWatchlist != null) && (progressFraction == null || progressFraction <= 0f)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 7.dp, vertical = 7.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom
                ) {
                    if (!primaryProvider?.logoUrl.isNullOrBlank()) {
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(Color.Black.copy(alpha = 0.65f))
                                .border(0.75.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(6.dp))
                        ) {
                            NoirAsyncImage(
                                url = primaryProvider?.logoUrl,
                                contentDescription = primaryProvider?.providerName,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    } else {
                        Spacer(Modifier.width(1.dp))
                    }

                    if (onToggleWatchlist != null) {
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(if (inWatchlist) accent.copy(alpha = 0.9f) else Color.Black.copy(alpha = 0.65f))
                                .border(0.75.dp, Color.White.copy(alpha = 0.2f), CircleShape)
                                .clickable(onClick = onToggleWatchlist),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (inWatchlist) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                                contentDescription = if (inWatchlist) "Saved" else "Save",
                                tint = Color.White,
                                modifier = Modifier.size(13.dp)
                            )
                        }
                    }
                }
            }

            // Optional resume progress bar
            if (progressFraction != null && progressFraction > 0f) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .align(Alignment.BottomCenter)
                        .background(Color.White.copy(alpha = 0.18f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(progressFraction.coerceIn(0.04f, 1f))
                            .fillMaxHeight()
                            .background(accent)
                    )
                }
            }
        }

        Spacer(Modifier.height(7.dp))
        Text(
            text = item.title,
            style = MaterialTheme.typography.titleMedium.copy(fontSize = 13.sp, lineHeight = 17.sp),
            color = NoirColors.TextPrimary,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 2.dp)
        )
        Spacer(Modifier.height(1.dp))
        Text(
            text = displaySub,
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp, lineHeight = 14.sp),
            color = NoirColors.TextTertiary,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 2.dp)
        )
    }
}

@Composable
fun Top10IndiaCard(
    rank: Int,
    item: MediaItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.96f else 1f,
        animationSpec = spring(stiffness = 550f, dampingRatio = 0.72f),
        label = "top10Scale"
    )
    val accent = LocalNoirAccent.current
    val rankLabel = rank.toString()

    Row(
        modifier = modifier
            .scale(scale)
            .width(172.dp)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            ),
        verticalAlignment = Alignment.Bottom
    ) {
        Box(
            modifier = Modifier
                .width(if (rank >= 10) 56.dp else 44.dp)
                .height(184.dp),
            contentAlignment = Alignment.BottomStart
        ) {
            // Large dark backing fill
            Text(
                text = rankLabel,
                style = TextStyle(
                    fontSize = if (rank >= 10) 64.sp else 78.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = (-4).sp,
                    color = Color(0xFF0A0A0D)
                ),
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.offset(x = 2.dp, y = 4.dp)
            )
            // Crisp outlined stroke
            Text(
                text = rankLabel,
                style = TextStyle(
                    fontSize = if (rank >= 10) 64.sp else 78.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = (-4).sp,
                    color = Color.White.copy(alpha = 0.85f),
                    drawStyle = Stroke(width = 4.5f, join = StrokeJoin.Round)
                ),
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.offset(x = 2.dp, y = 4.dp)
            )
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .offset(x = (-10).dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(2f / 3f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(NoirColors.Card)
                    .border(0.9.dp, if (rank <= 3) accent.copy(alpha = 0.55f) else NoirColors.Border, RoundedCornerShape(14.dp))
            ) {
                NoirAsyncImage(
                    url = item.posterUrl ?: item.backdropUrl,
                    contentDescription = item.title,
                    contentScale = ContentScale.Crop,
                    fallbackIcon = Icons.Default.Movie,
                    fallbackText = item.title,
                    modifier = Modifier.fillMaxSize()
                )
                item.ratings.imdb?.takeIf { it > 0.0 }?.let { imdb ->
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(Color(0xD91A1405))
                            .border(0.75.dp, Color(0x99F5C518), RoundedCornerShape(5.dp))
                            .padding(horizontal = 5.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = "IMDb ${String.format(Locale.US, "%.1f", imdb)}",
                            color = Color(0xFFF5C518),
                            fontSize = 8.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1
                        )
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = item.title,
                style = MaterialTheme.typography.titleMedium.copy(fontSize = 12.5.sp),
                color = NoirColors.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun OttPlatformLogoCard(
    provider: OttProviderInfo,
    isFavorite: Boolean,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val accent = LocalNoirAccent.current
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.92f else 1f,
        animationSpec = spring(stiffness = 600f, dampingRatio = 0.7f),
        label = "ottCardScale"
    )
    val providerAccent = provider.accentHex?.let { parseHexColor(it, accent) } ?: accent

    Column(
        modifier = modifier
            .scale(scale)
            .width(84.dp)
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
                onLongClick = {
                    if (onLongClick != null) {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onLongClick()
                    }
                }
            ),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(80.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(NoirColors.Card)
                .border(
                    width = if (isFavorite) 1.4.dp else 0.85.dp,
                    color = if (isFavorite) providerAccent.copy(alpha = 0.85f) else NoirColors.Border,
                    shape = RoundedCornerShape(16.dp)
                )
        ) {
            NoirAsyncImage(
                url = provider.logoUrl,
                contentDescription = provider.providerName,
                contentScale = ContentScale.Crop,
                fallbackIcon = Icons.Default.LiveTv,
                fallbackText = provider.providerName,
                modifier = Modifier.fillMaxSize()
            )
            if (isFavorite) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(5.dp)
                        .size(18.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.72f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Star,
                        contentDescription = "Favourite platform",
                        tint = NoirColors.Warning,
                        modifier = Modifier.size(11.dp)
                    )
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = provider.providerName,
            fontSize = 11.sp,
            fontWeight = if (isFavorite) FontWeight.SemiBold else FontWeight.Medium,
            color = if (isFavorite) Color.White else NoirColors.TextSecondary,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
fun SkeletonOttPlatformRow(modifier: Modifier = Modifier) {
    val brush = NoirShimmerBrush()
    LazyRow(
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        items((1..6).toList()) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.width(84.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(80.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(brush)
                        .border(0.75.dp, NoirColors.BorderSubtle, RoundedCornerShape(16.dp))
                )
                Spacer(Modifier.height(6.dp))
                Box(
                    modifier = Modifier
                        .width(56.dp)
                        .height(10.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(brush)
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ContinueWatchingCard(
    progress: WatchProgress,
    onResume: () -> Unit,
    modifier: Modifier = Modifier,
    onStartFromBeginning: (() -> Unit)? = null,
    onViewDetails: (() -> Unit)? = null,
    onMarkAsWatched: (() -> Unit)? = null,
    onRemove: (() -> Unit)? = null,
    onLongPress: (() -> Unit)? = null,
    selectionMode: Boolean = false,
    selected: Boolean = false,
    onToggleSelect: (() -> Unit)? = null
) {
    val accent = LocalNoirAccent.current
    val haptic = LocalHapticFeedback.current
    val frac = (progress.percentage / 100.0).toFloat().coerceIn(0f, 1f)
    var menuExpanded by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .width(236.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(NoirColors.Card)
            .border(
                width = if (selected) 1.5.dp else 0.75.dp,
                color = if (selected) accent else NoirColors.Border,
                shape = RoundedCornerShape(14.dp)
            )
            .combinedClickable(
                onClick = {
                    if (selectionMode) onToggleSelect?.invoke() else onResume()
                },
                onLongClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    if (selectionMode) onToggleSelect?.invoke() else onLongPress?.invoke()
                }
            )
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .background(NoirColors.Elevated)
        ) {
            AsyncImage(
                model = progress.backdropUrl ?: progress.posterUrl,
                contentDescription = progress.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.35f), Color.Transparent, Color.Black.copy(alpha = 0.7f)))
                    )
            )
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.92f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Default.PlayArrow,
                    contentDescription = "Resume",
                    tint = Color.White,
                    modifier = Modifier.size(22.dp)
                )
            }

            if (selectionMode) {
                Checkbox(
                    checked = selected,
                    onCheckedChange = { onToggleSelect?.invoke() },
                    colors = CheckboxDefaults.colors(
                        checkedColor = accent,
                        uncheckedColor = Color.White
                    ),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(4.dp)
                )
            } else {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(7.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(Color(0x9E0B0B10))
                            .border(0.6.dp, Color.White.copy(alpha = 0.2f), CircleShape)
                            .clickable { menuExpanded = true },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.MoreVert,
                            contentDescription = "Options",
                            tint = Color.White,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                        shape = RoundedCornerShape(16.dp),
                        containerColor = Color(0xF5111116),
                        tonalElevation = 0.dp,
                        shadowElevation = 18.dp,
                        border = BorderStroke(0.75.dp, Color.White.copy(alpha = 0.14f)),
                        modifier = Modifier.widthIn(min = 210.dp)
                    ) {
                        DropdownMenuItem(
                            leadingIcon = {
                                Icon(Icons.Default.PlayArrow, null, tint = Color.White, modifier = Modifier.size(17.dp))
                            },
                            text = { Text("Resume Playback", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium) },
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 2.dp),
                            onClick = { menuExpanded = false; onResume() }
                        )
                        if (onStartFromBeginning != null) {
                            DropdownMenuItem(
                                leadingIcon = {
                                    Icon(Icons.Default.Replay, null, tint = NoirColors.TextSecondary, modifier = Modifier.size(16.dp))
                                },
                                text = { Text("Start from Beginning", color = Color(0xFFE4E4E7), fontSize = 13.sp) },
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 2.dp),
                                onClick = { menuExpanded = false; onStartFromBeginning() }
                            )
                        }
                        if (onViewDetails != null) {
                            DropdownMenuItem(
                                leadingIcon = {
                                    Icon(Icons.Default.Info, null, tint = NoirColors.TextSecondary, modifier = Modifier.size(16.dp))
                                },
                                text = { Text("View Details", color = Color(0xFFE4E4E7), fontSize = 13.sp) },
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 2.dp),
                                onClick = { menuExpanded = false; onViewDetails() }
                            )
                        }
                        if (onMarkAsWatched != null) {
                            DropdownMenuItem(
                                leadingIcon = {
                                    Icon(Icons.Default.CheckCircleOutline, null, tint = NoirColors.TextSecondary, modifier = Modifier.size(16.dp))
                                },
                                text = { Text("Mark as Watched", color = Color(0xFFE4E4E7), fontSize = 13.sp) },
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 2.dp),
                                onClick = { menuExpanded = false; onMarkAsWatched() }
                            )
                        }
                        if (onRemove != null) {
                            HorizontalDivider(
                                color = Color.White.copy(alpha = 0.08f),
                                thickness = 0.5.dp,
                                modifier = Modifier.padding(vertical = 4.dp)
                            )
                            DropdownMenuItem(
                                leadingIcon = {
                                    Icon(Icons.Default.DeleteOutline, null, tint = Color(0xFFF87171), modifier = Modifier.size(16.dp))
                                },
                                text = { Text("Remove from Continue Watching", color = Color(0xFFF87171), fontSize = 13.sp, fontWeight = FontWeight.Medium) },
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 2.dp),
                                onClick = { menuExpanded = false; onRemove() }
                            )
                        }
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .align(Alignment.BottomCenter)
                    .background(Color.White.copy(alpha = 0.18f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(frac.coerceAtLeast(0.04f))
                        .fillMaxHeight()
                        .background(accent)
                )
            }
        }
        Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(
                text = progress.title,
                style = MaterialTheme.typography.titleMedium.copy(fontSize = 13.sp),
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            val subtitle = if (progress.season != null && progress.episode != null) {
                "S${progress.season} E${progress.episode} · ${progress.percentage.toInt()}% watched"
            } else {
                "${progress.percentage.toInt()}% watched"
            }
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                color = NoirColors.TextTertiary,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CinematicHeroCarousel(
    items: List<MediaItem>,
    watchlistIds: Set<String>,
    onPlay: (MediaItem) -> Unit,
    onDetails: (MediaItem) -> Unit,
    onToggleWatchlist: (MediaItem) -> Unit,
    modifier: Modifier = Modifier,
    onOttProviderClick: ((OttProviderInfo) -> Unit)? = null
) {
    if (items.isEmpty()) return
    val accent = LocalNoirAccent.current
    val accentSoft = LocalNoirAccentSoft.current
    val pagerState = rememberPagerState(pageCount = { items.size })
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current
    var isAppForeground by remember { mutableStateOf(true) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> isAppForeground = true
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> isAppForeground = false
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(items.size, isAppForeground, pagerState.isScrollInProgress) {
        if (items.size <= 1 || !isAppForeground || pagerState.isScrollInProgress) return@LaunchedEffect
        while (true) {
            delay(6000L)
            if (!pagerState.isScrollInProgress && isAppForeground) {
                val next = (pagerState.currentPage + 1) % items.size
                pagerState.animateScrollToPage(next, animationSpec = tween(520, easing = FastOutSlowInEasing))
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(NoirColors.SurfaceSecondary)
            .height(446.dp)
    ) {
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize()
        ) { page ->
            val item = items[page]
            val saved = watchlistIds.contains(item.id)
            val imdbScore = item.ratings.imdb?.takeIf { it > 0.0 }
            val tmdbScore = item.ratings.tmdb?.takeIf { it > 0.0 }
            val heroProvider = item.ottProviders.firstOrNull()
            val origLangDisplay = item.originalLanguage
                ?.takeIf { it.isNotBlank() }
                ?.let { ExternalAudioMatcher.languageDisplayName(it) }
                ?.takeUnless { it == "Unknown" }

            Box(modifier = Modifier.fillMaxSize()) {
                NoirAsyncImage(
                    url = item.backdropUrl ?: item.posterUrl,
                    contentDescription = item.title,
                    contentScale = ContentScale.Crop,
                    fallbackIcon = Icons.Default.Movie,
                    modifier = Modifier.fillMaxSize()
                )
                // Smooth top + bottom + left cinematic AMOLED gradients
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0f to Color.Black.copy(alpha = 0.56f),
                                0.30f to Color.Black.copy(alpha = 0.14f),
                                0.62f to Color.Black.copy(alpha = 0.62f),
                                1f to NoirColors.Background
                            )
                        )
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(
                                    Color.Black.copy(alpha = 0.84f),
                                    Color.Black.copy(alpha = 0.32f),
                                    Color.Transparent
                                )
                            )
                        )
                )

                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .padding(start = 18.dp, end = 18.dp, bottom = 36.dp, top = 76.dp)
                ) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (!heroProvider?.logoUrl.isNullOrBlank()) {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(Color.Black.copy(alpha = 0.72f))
                                    .border(0.75.dp, Color.White.copy(alpha = 0.2f), RoundedCornerShape(7.dp))
                                    .clickable(enabled = onOttProviderClick != null && heroProvider != null) {
                                        heroProvider?.let { onOttProviderClick?.invoke(it) }
                                    }
                                    .padding(horizontal = 6.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                AsyncImage(
                                    model = heroProvider?.logoUrl,
                                    contentDescription = heroProvider?.providerName,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(16.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                )
                                Text(
                                    text = heroProvider?.providerName.orEmpty(),
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color.White,
                                    maxLines = 1
                                )
                            }
                        }
                        if (item.isTamilNative || item.isTamilDubbed) TamilAudioBadge()
                        if (imdbScore != null) {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(Color(0xD91A1405))
                                    .border(0.75.dp, Color(0x99F5C518), RoundedCornerShape(5.dp))
                                    .padding(horizontal = 6.dp, vertical = 2.5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "IMDb",
                                    color = Color(0xFFF5C518),
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                                Text(
                                    text = String.format(Locale.US, "%.1f", imdbScore),
                                    color = Color.White,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        } else if (tmdbScore != null) {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(Color.Black.copy(alpha = 0.74f))
                                    .border(0.75.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(5.dp))
                                    .padding(horizontal = 6.dp, vertical = 2.5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Icon(Icons.Default.Star, null, tint = NoirColors.Warning, modifier = Modifier.size(11.dp))
                                Text(
                                    text = "TMDB ${String.format(Locale.US, "%.1f", tmdbScore)}",
                                    color = Color.White,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        item.year?.let { MediaBadge(it.toString()) }
                        origLangDisplay?.let { MediaBadge(it, tone = BadgeTone.MUTED) }
                    }

                    Spacer(Modifier.height(10.dp))
                    if (!item.logoUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = item.logoUrl,
                            contentDescription = item.title,
                            contentScale = ContentScale.Fit,
                            alignment = Alignment.CenterStart,
                            modifier = Modifier
                                .fillMaxWidth(0.74f)
                                .heightIn(max = 64.dp)
                                .clickable { onDetails(item) }
                        )
                    } else {
                        Text(
                            text = item.title,
                            style = MaterialTheme.typography.displaySmall.copy(fontSize = 25.sp, lineHeight = 30.sp),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.clickable { onDetails(item) }
                        )
                    }

                    if (item.genres.isNotEmpty()) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = item.genres.take(3).joinToString("  ·  "),
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                            color = Color(0xFFD4D4D8),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    if (item.overview.isNotBlank()) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = item.overview,
                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp, lineHeight = 18.sp),
                            color = Color(0xD9D4D4D8),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Spacer(Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = { onPlay(item) },
                            colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color.White),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                            modifier = Modifier.height(42.dp)
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(5.dp))
                            Text(
                                text = "Play",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                        Surface(
                            onClick = { onDetails(item) },
                            shape = RoundedCornerShape(12.dp),
                            color = Color.White.copy(alpha = 0.12f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f)),
                            modifier = Modifier.height(42.dp)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 14.dp)
                            ) {
                                Text(
                                    text = "More Details",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = Color.White,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                        Surface(
                            onClick = { onToggleWatchlist(item) },
                            shape = RoundedCornerShape(12.dp),
                            color = if (saved) accentSoft else Color.White.copy(alpha = 0.12f),
                            border = BorderStroke(
                                1.dp,
                                if (saved) accent.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.2f)
                            ),
                            modifier = Modifier.size(42.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (saved) Icons.Default.Check else Icons.Default.Bookmark,
                                    contentDescription = if (saved) "Saved" else "Add to Watchlist",
                                    tint = if (saved) accent else Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Smooth pill dot indicators
        if (items.size > 1) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 18.dp, bottom = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items.indices.forEach { idx ->
                    val selected = pagerState.currentPage == idx
                    val dotWidth by animateDpAsState(
                        targetValue = if (selected) 20.dp else 6.dp,
                        animationSpec = spring(stiffness = 500f),
                        label = "dotWidth"
                    )
                    Box(
                        modifier = Modifier
                            .height(5.dp)
                            .width(dotWidth)
                            .clip(CircleShape)
                            .background(if (selected) accent else Color.White.copy(alpha = 0.35f))
                            .clickable {
                                scope.launch { pagerState.animateScrollToPage(idx) }
                            }
                    )
                }
            }
        }
    }
}

@Composable
fun CinematicHeroCard(
    item: MediaItem,
    onPlay: () -> Unit,
    onDetails: () -> Unit,
    modifier: Modifier = Modifier
) {
    CinematicHeroCarousel(
        items = listOf(item),
        watchlistIds = emptySet(),
        onPlay = { onPlay() },
        onDetails = { onDetails() },
        onToggleWatchlist = {},
        modifier = modifier
    )
}

@Composable
fun SkeletonHeroCard(modifier: Modifier = Modifier) {
    val brush = NoirShimmerBrush()
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .height(388.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(brush)
            .border(0.75.dp, NoirColors.BorderSubtle, RoundedCornerShape(20.dp))
    )
}

@Composable
fun SkeletonPosterRow(modifier: Modifier = Modifier) {
    val brush = NoirShimmerBrush()
    LazyRow(
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        items((1..5).toList()) {
            Column(Modifier.width(140.dp)) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .aspectRatio(2f / 3f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(brush)
                        .border(0.5.dp, NoirColors.BorderSubtle, RoundedCornerShape(12.dp))
                )
                Spacer(Modifier.height(8.dp))
                Box(
                    Modifier
                        .fillMaxWidth(0.78f)
                        .height(12.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(brush)
                )
                Spacer(Modifier.height(5.dp))
                Box(
                    Modifier
                        .fillMaxWidth(0.45f)
                        .height(10.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(brush)
                )
            }
        }
    }
}

@Composable
fun NoirEmptyState(
    title: String,
    subtitle: String,
    icon: ImageVector = Icons.Default.Bookmark,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(NoirColors.SurfaceSecondary.copy(alpha = 0.7f))
            .border(1.dp, NoirColors.Border, RoundedCornerShape(18.dp))
            .padding(horizontal = 24.dp, vertical = 38.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(NoirColors.Card)
                .border(0.75.dp, NoirColors.Border, RoundedCornerShape(14.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = NoirColors.TextSecondary,
                modifier = Modifier.size(22.dp)
            )
        }
        Spacer(Modifier.height(14.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.sp),
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall.copy(lineHeight = 18.sp),
            color = NoirColors.TextSecondary,
            textAlign = TextAlign.Center
        )
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = onAction,
                colors = ButtonDefaults.buttonColors(containerColor = LocalNoirAccent.current),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp)
            ) {
                Text(actionLabel, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
            }
        }
    }
}

@Composable
fun NoirErrorBanner(
    message: String,
    onRetry: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val accent = LocalNoirAccent.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(NoirColors.ErrorBannerBg)
            .border(1.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = Icons.Default.ErrorOutline,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(18.dp)
        )
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            color = Color(0xFFE4E4E7),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (onRetry != null) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color.White.copy(alpha = 0.1f))
                    .clickable(onClick = onRetry)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Refresh,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(13.dp)
                )
                Text(
                    text = "Retry",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}

@Composable
fun NoirSwitchRow(
    title: String,
    subtitle: String? = null,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = LocalNoirAccent.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(
            Modifier
                .weight(1f)
                .padding(end = 14.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = NoirColors.TextTertiary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = accent,
                checkedBorderColor = accent,
                uncheckedThumbColor = NoirColors.TextSecondary,
                uncheckedTrackColor = NoirColors.Elevated,
                uncheckedBorderColor = NoirColors.Border
            )
        )
    }
}

data class NavTabItem(
    val route: String,
    val label: String,
    val icon: ImageVector
)

val PRIMARY_NAV_TABS = listOf(
    NavTabItem("home", "Home", Icons.Default.Home),
    NavTabItem("explore", "Explore", Icons.Default.Explore),
    NavTabItem("live", "Live", Icons.Default.LiveTv),
    NavTabItem("library", "Library", Icons.Default.VideoLibrary),
    NavTabItem("profile", "Profile", Icons.Default.Person)
)

@Composable
fun FloatingBottomNavBar(
    currentRoute: String,
    onSelectRoute: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = LocalNoirAccent.current
    val accentSoft = LocalNoirAccentSoft.current

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 14.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 440.dp),
            shape = RoundedCornerShape(20.dp),
            color = NoirColors.GlassSurface,
            border = BorderStroke(1.dp, NoirColors.Border),
            shadowElevation = 18.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                PRIMARY_NAV_TABS.forEach { tab ->
                    val active = currentRoute == tab.route
                    val tabBg by animateColorAsState(
                        targetValue = if (active) accentSoft else Color.Transparent,
                        animationSpec = tween(180),
                        label = "navBg"
                    )
                    val tabFg by animateColorAsState(
                        targetValue = if (active) accent else NoirColors.TextTertiary,
                        animationSpec = tween(180),
                        label = "navFg"
                    )

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(tabBg)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) { onSelectRoute(tab.route) }
                            .padding(vertical = 8.dp, horizontal = 2.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = tab.icon,
                            contentDescription = tab.label,
                            tint = tabFg,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = tab.label,
                            fontSize = 10.sp,
                            lineHeight = 12.sp,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                            color = tabFg,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}
