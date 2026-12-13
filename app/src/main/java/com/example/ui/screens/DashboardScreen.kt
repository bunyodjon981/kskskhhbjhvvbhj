package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.ActionLogEntity
import com.example.data.model.IgUserItem
import com.example.ui.components.AudienceDonutChart
import com.example.ui.components.AvatarImage
import com.example.ui.components.StatusBadge
import com.example.ui.components.UserListRow
import com.example.ui.components.VideoEngagementBarChart
import com.example.ui.components.formatCompactCount
import com.example.ui.theme.AmberTertiary
import com.example.ui.theme.CoralContainer
import com.example.ui.theme.CoralPrimary
import com.example.ui.theme.MintContainer
import com.example.ui.theme.MintSuccess
import com.example.ui.theme.OnCoralContainer
import com.example.ui.theme.VioletContainer
import com.example.ui.theme.VioletSecondary
import com.example.ui.viewmodel.DashboardUiState
import java.util.Locale

@Composable
fun DashboardScreen(
    state: DashboardUiState,
    protectedIds: Set<String>,
    recentLogs: List<ActionLogEntity>,
    fallbackUsername: String = "",
    savedAccountsCount: Int = 1,
    onRefresh: () -> Unit,
    onOpenAccounts: () -> Unit = {},
    onLoadMoreFollowers: () -> Unit,
    onLoadMoreFollowing: () -> Unit,
    onToggleProtect: (IgUserItem, Boolean) -> Unit,
    onReauthenticate: () -> Unit,
    onLogout: () -> Unit,
) {
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    val tabs = listOf("Statistika", "Obunachilar", "Obuna bo'lganlar")

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        // Top Header Card
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp,
            shape = RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 14.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val profile = state.profile
                    val headerUsername = profile?.username?.takeIf { it.isNotBlank() }
                        ?: fallbackUsername.trim().removePrefix("@")
                    AvatarImage(
                        url = profile?.profilePicUrl.orEmpty(),
                        username = headerUsername.ifBlank { "ig" },
                        size = 58.dp,
                        showGradientRing = true,
                    )
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = if (headerUsername.isNotBlank()) "@$headerUsername" else "Yuklanmoqda...",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (profile?.isVerified == true) {
                                Spacer(modifier = Modifier.width(4.dp))
                                Icon(
                                    imageVector = Icons.Filled.Verified,
                                    contentDescription = "Tasdiqlangan",
                                    tint = VioletSecondary,
                                    modifier = Modifier.size(17.dp),
                                )
                            }
                        }
                        if (!profile?.fullName.isNullOrBlank()) {
                            Text(
                                text = profile?.fullName.orEmpty(),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (!profile?.biography.isNullOrBlank()) {
                            Text(
                                text = profile?.biography.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    IconButton(
                        onClick = onRefresh,
                        modifier = Modifier.testTag("dashboard_refresh_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = "Yangilash",
                            tint = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    Box {
                        IconButton(
                            onClick = onOpenAccounts,
                            modifier = Modifier.testTag("dashboard_add_account_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Add,
                                contentDescription = "Hisoblar ro'yxati va hisob qo'shish",
                                tint = VioletSecondary,
                            )
                        }
                        if (savedAccountsCount > 1) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(top = 6.dp, end = 6.dp)
                                    .size(16.dp)
                                    .clip(CircleShape)
                                    .background(CoralPrimary),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = savedAccountsCount.coerceAtMost(9).toString(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }
                    IconButton(
                        onClick = onLogout,
                        modifier = Modifier.testTag("dashboard_logout_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Logout,
                            contentDescription = "Chiqish",
                            tint = CoralPrimary,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // 2 Key Metric Pills (Obunachilar & Obuna bo'lgan)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    ProfileCounterPill(
                        label = "Obunachilar",
                        value = formatCompactCount(state.profile?.followersCount ?: 0),
                        accent = CoralPrimary,
                        onClick = { selectedTab = 1 },
                        modifier = Modifier.weight(1f),
                    )
                    ProfileCounterPill(
                        label = "Obuna bo'lgan",
                        value = formatCompactCount(state.profile?.followingCount ?: 0),
                        accent = VioletSecondary,
                        onClick = { selectedTab = 2 },
                        modifier = Modifier.weight(1f),
                    )
                }

                if (state.isLoading) {
                    Spacer(modifier = Modifier.height(10.dp))
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp)
                            .clip(RoundedCornerShape(999.dp)),
                        color = CoralPrimary,
                    )
                }
            }
        }

        if (!state.errorMessage.isNullOrBlank()) {
            Surface(
                color = MaterialTheme.colorScheme.errorContainer,
                contentColor = MaterialTheme.colorScheme.onErrorContainer,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = state.errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f),
                    )
                    if (state.sessionExpiredWarning) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(onClick = onReauthenticate) {
                            Text("Qayta ulash")
                        }
                    }
                }
            }
        }

        ScrollableTabRow(
            selectedTabIndex = selectedTab,
            containerColor = MaterialTheme.colorScheme.background,
            contentColor = MaterialTheme.colorScheme.primary,
            edgePadding = 16.dp,
            divider = {},
        ) {
            tabs.forEachIndexed { idx, title ->
                Tab(
                    selected = selectedTab == idx,
                    onClick = {
                        selectedTab = idx
                        searchQuery = ""
                    },
                    text = {
                        Text(
                            text = title,
                            fontWeight = if (selectedTab == idx) FontWeight.Bold else FontWeight.Medium,
                        )
                    },
                )
            }
        }

        val onSecondaryText = MaterialTheme.colorScheme.onSecondaryContainer
        when (selectedTab) {
            0 -> AnalyticsTabContent(
                state = state,
                recentLogs = recentLogs,
            )
            1 -> UsersTabContent(
                users = state.followers,
                searchQuery = searchQuery,
                onSearchChange = { searchQuery = it },
                emptyText = "Obunachilar ro'yxati bo'sh yoki hali yuklanmoqda.",
                hasMore = state.followersNextMaxId != null,
                isLoadingMore = state.isLoadingMoreFollowers,
                onLoadMore = onLoadMoreFollowers,
                badgeProvider = { user ->
                    if (user.followedByMe) {
                        Triple("O'zaro obuna", MintContainer, MintSuccess)
                    } else {
                        Triple("Sizning obunachingiz", VioletContainer, onSecondaryText)
                    }
                },
                trailingAction = null,
            )
            2 -> UsersTabContent(
                users = state.following,
                searchQuery = searchQuery,
                onSearchChange = { searchQuery = it },
                emptyText = "Obuna bo'lganlar ro'yxati bo'sh yoki hali yuklanmoqda.",
                hasMore = state.followingNextMaxId != null,
                isLoadingMore = state.isLoadingMoreFollowing,
                onLoadMore = onLoadMoreFollowing,
                badgeProvider = { user ->
                    if (user.followsMe) {
                        Triple("Sizga obuna bo'lgan", MintContainer, MintSuccess)
                    } else {
                        Triple("Sizga obuna emas", CoralContainer, OnCoralContainer)
                    }
                },
                trailingAction = { user ->
                    val isProtected = user.userId in protectedIds
                    IconButton(onClick = { onToggleProtect(user, !isProtected) }) {
                        Icon(
                            imageVector = if (isProtected) Icons.Filled.Shield else Icons.Outlined.Shield,
                            contentDescription = if (isProtected) "Himoyadan olish" else "Obunani uzmaslik uchun belgilash",
                            tint = if (isProtected) MintSuccess else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
            )
            else -> {
                selectedTab = 0
                AnalyticsTabContent(state = state, recentLogs = recentLogs)
            }
        }
    }
}

@Composable
private fun ProfileCounterPill(
    label: String,
    value: String,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(16.dp),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = accent,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun AnalyticsTabContent(
    state: DashboardUiState,
    recentLogs: List<ActionLogEntity>,
) {
    val analytics = state.analytics
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(20.dp)),
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.Analytics,
                            contentDescription = null,
                            tint = CoralPrimary,
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Obunachilar va tahlil",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Yuklangan ${analytics.loadedFollowersCount} obunachi va ${analytics.loadedFollowingCount} obuna asosida tahlil",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    AudienceDonutChart(analytics = analytics)
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                KpiMetricCard(
                    title = "Faollik (ER)",
                    value = String.format(Locale.US, "%.2f%%", analytics.engagementRatePercent),
                    subtitle = "O'rtacha jalb qilish",
                    accent = MintSuccess,
                    modifier = Modifier.weight(1f),
                )
                KpiMetricCard(
                    title = "O'rtacha ko'rish",
                    value = formatCompactCount(analytics.averageVideoViews),
                    subtitle = "Har bir videoda",
                    accent = AmberTertiary,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                KpiMetricCard(
                    title = "O'rtacha layklar",
                    value = formatCompactCount(analytics.averageLikes),
                    subtitle = "Videolar bo'yicha",
                    accent = CoralPrimary,
                    modifier = Modifier.weight(1f),
                )
                KpiMetricCard(
                    title = "Jami ko'rishlar",
                    value = formatCompactCount(analytics.totalVideoViews),
                    subtitle = "${analytics.videoCount} ta video",
                    accent = VioletSecondary,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        if (analytics.topVideos.isNotEmpty()) {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(20.dp)),
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "Eng ko'p ko'rilgan videolar",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        VideoEngagementBarChart(videos = analytics.topVideos)
                    }
                }
            }
        }

        if (recentLogs.isNotEmpty()) {
            item {
                Text(
                    text = "So'nggi amallar tarixi",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            items(recentLogs.take(15), key = { it.id }) { log ->
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AvatarImage(
                            url = log.targetAvatarUrl,
                            username = log.targetUsername,
                            size = 36.dp,
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "@${log.targetUsername}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = log.note,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        StatusBadge(
                            text = when (log.actionType) {
                                "FOLLOW" -> "Obuna"
                                "UNFOLLOW" -> "Uzildi"
                                "SKIP_PROTECTED" -> "Himoyalangan"
                                "ERROR" -> "Xato"
                                else -> "O'tkazildi"
                            },
                            containerColor = when (log.actionType) {
                                "FOLLOW" -> MintContainer
                                "UNFOLLOW" -> CoralContainer
                                "SKIP_PROTECTED" -> VioletContainer
                                else -> MaterialTheme.colorScheme.surfaceContainerHigh
                            },
                            contentColor = when (log.actionType) {
                                "FOLLOW" -> MintSuccess
                                "UNFOLLOW" -> OnCoralContainer
                                "SKIP_PROTECTED" -> MaterialTheme.colorScheme.onSecondaryContainer
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun KpiMetricCard(
    title: String,
    value: String,
    subtitle: String,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(18.dp),
        modifier = modifier.border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp)),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = accent,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun UsersTabContent(
    users: List<IgUserItem>,
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    emptyText: String,
    hasMore: Boolean,
    isLoadingMore: Boolean,
    onLoadMore: () -> Unit,
    badgeProvider: (IgUserItem) -> Triple<String, Color, Color>,
    trailingAction: (@Composable (IgUserItem) -> Unit)?,
) {
    val filtered = remember(users, searchQuery) {
        if (searchQuery.isBlank()) users
        else {
            val q = searchQuery.trim().lowercase()
            users.filter {
                it.username.lowercase().contains(q) || it.fullName.lowercase().contains(q)
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchChange,
            placeholder = { Text("Ro'yxatdan qidirish...") },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
        )

        if (filtered.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize().padding(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = emptyText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                items(filtered, key = { it.userId }) { user ->
                    val (badge, bg, fg) = badgeProvider(user)
                    UserListRow(
                        user = user,
                        badgeText = badge,
                        badgeColor = bg,
                        badgeTextColor = fg,
                        trailingContent = trailingAction?.let { action -> { action(user) } },
                    )
                }
                if (hasMore && searchQuery.isBlank()) {
                    item {
                        OutlinedButton(
                            onClick = onLoadMore,
                            enabled = !isLoadingMore,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                        ) {
                            if (isLoadingMore) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Yuklanmoqda...")
                            } else {
                                Text("Yana ko'proq yuklash")
                            }
                        }
                    }
                }
            }
        }
    }
}
