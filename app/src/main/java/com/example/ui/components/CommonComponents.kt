package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage
import com.example.data.model.AccountAnalytics
import com.example.data.model.IgUserItem
import com.example.data.model.IgVideoPost
import com.example.ui.theme.AmberTertiary
import com.example.ui.theme.CoralPrimary
import com.example.ui.theme.MintSuccess
import com.example.ui.theme.VioletSecondary
import java.util.Locale

fun formatCompactCount(count: Long): String {
    return when {
        count >= 1_000_000L -> String.format(Locale.US, "%.1fM", count / 1_000_000.0)
        count >= 1_000L -> String.format(Locale.US, "%.1fK", count / 1_000.0)
        else -> count.toString()
    }
}

fun formatCompactCount(count: Int): String = formatCompactCount(count.toLong())

fun formatDuration(seconds: Double): String {
    if (seconds <= 0.0) return ""
    val total = seconds.toInt()
    val m = total / 60
    val s = total % 60
    return String.format(Locale.US, "%d:%02d", m, s)
}

@Composable
fun AvatarImage(
    url: String,
    username: String,
    size: Dp = 48.dp,
    showGradientRing: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val ringBrush = Brush.linearGradient(
        colors = listOf(CoralPrimary, AmberTertiary, VioletSecondary)
    )
    Box(
        modifier = modifier
            .size(size)
            .then(
                if (showGradientRing) {
                    Modifier
                        .border(2.dp, ringBrush, CircleShape)
                        .padding(3.dp)
                } else {
                    Modifier.border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                }
            )
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
        contentAlignment = Alignment.Center,
    ) {
        val initial = username.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "I"
        if (url.isBlank()) {
            Text(
                text = initial,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold,
            )
        } else {
            SubcomposeAsyncImage(
                model = url,
                contentDescription = "$username profil rasmi",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
                loading = {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = initial,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                error = {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = initial,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                },
            )
        }
    }
}

@Composable
fun StatusBadge(
    text: String,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        color = containerColor,
        contentColor = contentColor,
        shape = RoundedCornerShape(999.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun UserListRow(
    user: IgUserItem,
    badgeText: String? = null,
    badgeColor: Color = MaterialTheme.colorScheme.secondaryContainer,
    badgeTextColor: Color = MaterialTheme.colorScheme.onSecondaryContainer,
    onClick: (() -> Unit)? = null,
    trailingContent: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
            ),
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(16.dp),
        tonalElevation = 1.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AvatarImage(
                url = user.profilePicUrl,
                username = user.username,
                size = 46.dp,
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = "@${user.username}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (user.isVerified) {
                        Icon(
                            imageVector = Icons.Filled.Verified,
                            contentDescription = "Tasdiqlangan profil",
                            tint = VioletSecondary,
                            modifier = Modifier.size(15.dp),
                        )
                    }
                    if (user.isPrivate) {
                        Icon(
                            imageVector = Icons.Filled.Lock,
                            contentDescription = "Yopiq profil",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(13.dp),
                        )
                    }
                }
                if (user.fullName.isNotBlank()) {
                    Text(
                        text = user.fullName,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (!badgeText.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    StatusBadge(
                        text = badgeText,
                        containerColor = badgeColor,
                        contentColor = badgeTextColor,
                    )
                }
            }
            if (trailingContent != null) {
                Spacer(modifier = Modifier.width(8.dp))
                trailingContent()
            }
        }
    }
}

@Composable
fun AudienceDonutChart(
    analytics: AccountAnalytics,
    modifier: Modifier = Modifier,
) {
    val mutual = analytics.mutualCount.coerceAtLeast(0)
    val notFollowingBack = analytics.notFollowingBackCount.coerceAtLeast(0)
    val fans = analytics.fansCount.coerceAtLeast(0)
    val total = (mutual + notFollowingBack + fans).coerceAtLeast(1)

    val mutualSweep = (mutual.toFloat() / total) * 360f
    val notBackSweep = (notFollowingBack.toFloat() / total) * 360f
    val fansSweep = (fans.toFloat() / total) * 360f
    val trackColor = MaterialTheme.colorScheme.surfaceContainerHigh

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Box(
            modifier = Modifier.size(124.dp),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val stroke = Stroke(width = 22f, cap = StrokeCap.Butt)
                val inset = 14f
                val arcSize = Size(size.width - inset * 2, size.height - inset * 2)
                val topLeft = Offset(inset, inset)

                drawArc(
                    color = trackColor,
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = stroke,
                )

                var start = -90f
                if (mutualSweep > 0f) {
                    drawArc(
                        color = MintSuccess,
                        startAngle = start,
                        sweepAngle = mutualSweep,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = stroke,
                    )
                    start += mutualSweep
                }
                if (notBackSweep > 0f) {
                    drawArc(
                        color = CoralPrimary,
                        startAngle = start,
                        sweepAngle = notBackSweep,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = stroke,
                    )
                    start += notBackSweep
                }
                if (fansSweep > 0f) {
                    drawArc(
                        color = VioletSecondary,
                        startAngle = start,
                        sweepAngle = fansSweep,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = stroke,
                    )
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = String.format(Locale.US, "%.1fx", analytics.followerToFollowingRatio),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "Nisbat",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            LegendItem(color = MintSuccess, label = "O'zaro obunalar", value = mutual.toString())
            LegendItem(color = CoralPrimary, label = "Qaytarib obuna bo'lmagan", value = notFollowingBack.toString())
            LegendItem(color = VioletSecondary, label = "Siz obuna bo'lmagan muxlis", value = fans.toString())
        }
    }
}

@Composable
private fun LegendItem(color: Color, label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(color),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
fun VideoEngagementBarChart(
    videos: List<IgVideoPost>,
    modifier: Modifier = Modifier,
) {
    if (videos.isEmpty()) return
    val top = videos.take(5)
    val maxMetric = top.maxOf { maxOf(it.viewCount, it.likeCount, 1L) }.toFloat()

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        top.forEachIndexed { index, video ->
            val metric = if (video.viewCount > 0) video.viewCount else video.likeCount
            val fraction = (metric.toFloat() / maxMetric).coerceIn(0.06f, 1f)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = video.caption.ifBlank { "Video #${index + 1}" },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(end = 8.dp),
                    )
                    Text(
                        text = "${formatCompactCount(metric)} ${if (video.viewCount > 0) "ko'rish" else "layk"}",
                        style = MaterialTheme.typography.labelSmall,
                        color = AmberTertiary,
                    )
                }
                val trackBg = MaterialTheme.colorScheme.surfaceContainerHigh
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp),
                ) {
                    drawRoundRect(
                        color = trackBg,
                        cornerRadius = CornerRadius(8f, 8f),
                    )
                    drawRoundRect(
                        brush = Brush.horizontalGradient(listOf(CoralPrimary, AmberTertiary)),
                        size = Size(size.width * fraction, size.height),
                        cornerRadius = CornerRadius(8f, 8f),
                    )
                }
            }
        }
    }
}
