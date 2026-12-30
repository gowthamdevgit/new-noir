package com.company.noir.presentation.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.company.noir.data.model.MediaItem
import com.company.noir.presentation.theme.LocalReducedMotion
import com.company.noir.presentation.theme.NoirColors
import com.company.noir.presentation.theme.NoirMotion
import com.company.noir.presentation.theme.NoirRadii

/**
 * Reusable iOS 26 Liquid Glass surface.
 *
 * Uses a semi-transparent black base, crisp specular top edge highlight, and subtle
 * inner reflection gradient without blurring foreground content or incurring per-item
 * RenderEffect blur overhead inside scrolling lists.
 */
@Composable
fun NoirGlassSurface(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(NoirRadii.Card),
    backgroundColor: Color = NoirColors.GlassBackground,
    borderColor: Color = NoirColors.GlassBorder,
    borderWidth: Dp = 0.75.dp,
    elevation: Dp = 0.dp,
    showReflection: Boolean = true,
    contentAlignment: Alignment = Alignment.Center,
    content: @Composable BoxScope.() -> Unit
) {
    val shadowMod = if (elevation > 0.dp) {
        modifier.shadow(
            elevation = elevation,
            shape = shape,
            ambientColor = Color.Black.copy(alpha = 0.65f),
            spotColor = Color.Black.copy(alpha = 0.75f)
        )
    } else {
        modifier
    }

    Box(
        modifier = shadowMod
            .clip(shape)
            .background(backgroundColor)
            .let { m ->
                if (showReflection) {
                    m.drawWithContent {
                        drawContent()
                        // Subtle top-to-bottom specular inner lighting across glass plane
                        drawRect(
                            brush = Brush.verticalGradient(
                                0f to Color.White.copy(alpha = 0.11f),
                                0.35f to Color.White.copy(alpha = 0.03f),
                                1f to Color.Transparent
                            )
                        )
                        // Crisp thin top edge reflection line
                        drawLine(
                            brush = Brush.horizontalGradient(
                                0f to Color.Transparent,
                                0.25f to Color.White.copy(alpha = 0.22f),
                                0.75f to Color.White.copy(alpha = 0.22f),
                                1f to Color.Transparent
                            ),
                            start = Offset(0f, 0.75f),
                            end = Offset(size.width, 0.75f),
                            strokeWidth = 1.25f
                        )
                    }
                } else m
            }
            .border(BorderStroke(borderWidth, borderColor), shape),
        contentAlignment = contentAlignment,
        content = content
    )
}

/**
 * Capsule or rounded glass button with spring-settled press scaling and light haptic feedback.
 */
@Composable
fun NoirGlassButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = CircleShape,
    backgroundColor: Color = NoirColors.GlassBackground,
    borderColor: Color = NoirColors.GlassBorder,
    contentPadding: PaddingValues = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
    content: @Composable () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val reducedMotion = LocalReducedMotion.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && !reducedMotion) 0.95f else 1f,
        animationSpec = NoirMotion.pressSpring(),
        label = "glassBtnScale"
    )

    NoirGlassSurface(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                alpha = if (enabled) 1f else 0.45f
            }
            .clip(shape)
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null
            ) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            },
        shape = shape,
        backgroundColor = backgroundColor,
        borderColor = borderColor,
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .padding(contentPadding),
            contentAlignment = Alignment.Center
        ) {
            content()
        }
    }
}

/**
 * Floating circular glass icon button (Header, Hero Info, Details Back/Fav, Player Controls).
 */
@Composable
fun NoirGlassIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    iconSize: Dp = 20.dp,
    tint: Color = Color.White,
    backgroundColor: Color = NoirColors.GlassBackground,
    borderColor: Color = NoirColors.GlassBorder
) {
    NoirGlassButton(
        onClick = onClick,
        modifier = modifier.size(size),
        shape = CircleShape,
        backgroundColor = backgroundColor,
        borderColor = borderColor,
        contentPadding = PaddingValues(0.dp)
    ) {
        Box(
            modifier = Modifier.size(size),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = tint,
                modifier = Modifier.size(iconSize)
            )
        }
    }
}

/**
 * High-contrast pure white capsule primary action button (Hero Play, Details Play, Auth CTAs).
 */
@Composable
fun NoirWhiteCapsuleButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
    enabled: Boolean = true,
    minHeight: Dp = 48.dp
) {
    val haptic = LocalHapticFeedback.current
    val reducedMotion = LocalReducedMotion.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && !reducedMotion) 0.96f else 1f,
        animationSpec = NoirMotion.pressSpring(),
        label = "whiteCapsuleScale"
    )

    Row(
        modifier = modifier
            .heightIn(min = minHeight)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                alpha = if (enabled) 1f else 0.45f
            }
            .clip(CircleShape)
            .background(Color.White)
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null
            ) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
            .padding(horizontal = 22.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        if (leadingIcon != null) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                tint = Color.Black,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(6.dp))
        }
        Text(
            text = text,
            color = Color.Black,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Reusable shimmer skeleton block.
 */
@Composable
fun NoirSkeleton(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(NoirRadii.Poster)
) {
    Box(
        modifier = modifier
            .clip(shape)
            .background(NoirShimmerBrush())
    )
}

/**
 * iOS-style grouped settings container (#1C1C1E rounded 18dp on pure #000000 canvas).
 */
@Composable
fun NoirGroupedSection(
    modifier: Modifier = Modifier,
    header: String? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(modifier = modifier.fillMaxWidth()) {
        if (!header.isNullOrBlank()) {
            Text(
                text = header.uppercase(),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.8.sp
                ),
                color = NoirColors.TextMuted,
                modifier = Modifier.padding(start = 14.dp, end = 14.dp, bottom = 8.dp)
            )
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(NoirRadii.Card))
                .background(NoirColors.GroupedSurface),
            content = content
        )
    }
}

@Composable
fun NoirGroupedDivider(startPadding: Dp = 58.dp) {
    HorizontalDivider(
        color = NoirColors.Divider,
        thickness = 0.5.dp,
        modifier = Modifier.padding(start = startPadding, end = 16.dp)
    )
}

@Composable
fun NoirGroupedRow(
    icon: ImageVector,
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    iconBg: Color = Color.White.copy(alpha = 0.12f),
    iconTint: Color = Color.White,
    titleColor: Color = Color.White,
    trailingText: String? = null,
    showChevron: Boolean = true,
    onClick: () -> Unit
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(iconBg),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(17.dp)
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 8.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium),
                color = titleColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(Modifier.height(1.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                    color = NoirColors.TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (!trailingText.isNullOrBlank()) {
            Text(
                text = trailingText,
                style = MaterialTheme.typography.bodySmall,
                color = NoirColors.TextMuted,
                maxLines = 1,
                modifier = Modifier.padding(end = 6.dp)
            )
        }
        if (showChevron) {
            Icon(
                imageVector = Icons.Default.ChevronRight,
                contentDescription = null,
                tint = NoirColors.TextMuted.copy(alpha = 0.7f),
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

/**
 * Convenience design-system aliases keeping the full centralized NOIR naming contract.
 */
@Composable
fun NoirMovieCard(
    item: MediaItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    width: Dp? = 136.dp,
    inWatchlist: Boolean = false,
    onToggleWatchlist: (() -> Unit)? = null,
    onPlay: (() -> Unit)? = null,
    onToggleFavorite: (() -> Unit)? = null,
    onShare: (() -> Unit)? = null
) {
    NoirPosterCard(
        item = item,
        onClick = onClick,
        modifier = modifier,
        width = width,
        inWatchlist = inWatchlist,
        onToggleWatchlist = onToggleWatchlist,
        onPlay = onPlay,
        onToggleFavorite = onToggleFavorite,
        onShare = onShare
    )
}

@Composable
fun NoirFloatingNavigation(
    currentRoute: String,
    onSelectRoute: (String) -> Unit,
    onReselectRoute: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    FloatingBottomNavBar(
        currentRoute = currentRoute,
        onSelectRoute = onSelectRoute,
        onReselectRoute = onReselectRoute,
        modifier = modifier
    )
}

@Composable
fun NoirTopNotification(
    notification: NoirNotificationData?,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    NoirTopNotificationHost(
        notification = notification,
        onDismiss = onDismiss,
        modifier = modifier
    )
}

/**
 * Rounded 28dp pure-AMOLED / dark glass drawer content wrapper.
 */
@Composable
fun NoirBottomSheetSurface(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(topStart = NoirRadii.BottomSheet, topEnd = NoirRadii.BottomSheet))
            .background(NoirColors.SurfaceSecondary),
        content = content
    )
}
