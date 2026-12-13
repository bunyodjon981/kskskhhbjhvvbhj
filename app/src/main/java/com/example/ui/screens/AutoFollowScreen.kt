package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.AutomationStatus
import com.example.ui.components.AvatarImage
import com.example.ui.components.StatusBadge
import com.example.ui.components.UserListRow
import com.example.ui.components.formatCompactCount
import com.example.ui.theme.AmberTertiary
import com.example.ui.theme.CoralContainer
import com.example.ui.theme.CoralPrimary
import com.example.ui.theme.MintContainer
import com.example.ui.theme.MintSuccess
import com.example.ui.theme.OnCoralContainer
import com.example.ui.theme.VioletSecondary
import androidx.compose.material.icons.filled.Lock
import com.example.ui.theme.ErrorContainerDark
import com.example.ui.theme.ErrorRed
import com.example.ui.viewmodel.ActionGateUiState
import com.example.ui.viewmodel.AutoFollowUiState

@Composable
fun AutoFollowScreen(
    state: AutoFollowUiState,
    actionGateState: ActionGateUiState = ActionGateUiState(),
    onOpenGateDialog: () -> Unit = {},
    onInputChange: (String) -> Unit,
    onSearchTarget: () -> Unit,
    onOpenTargetFollowers: () -> Unit,
    onStartAutoFollow: () -> Unit,
    onStopAutoFollow: () -> Unit,
    onReauthenticate: (String?) -> Unit = {},
) {
    val isRunning = state.status == AutomationStatus.RUNNING

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Boshqa profilga obuna bo'lish",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f),
                    )
                    if (!actionGateState.isFollowVerified) {
                        StatusBadge(
                            text = "${actionGateState.completedActions.coerceAtMost(actionGateState.freeLimit)}/${actionGateState.freeLimit}",
                            containerColor = if (actionGateState.isLocked) ErrorContainerDark else CoralContainer,
                            contentColor = if (actionGateState.isLocked) ErrorRed else CoralPrimary,
                        )
                    }
                }
                Text(
                    text = "Profil havolasini yoki username kiriting. Topilgan profil ustiga bosib uning obunachilariga 5 soniyalik interval bilan avtomatik obuna bo'ling.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        if (actionGateState.isLocked) {
            item {
                Surface(
                    color = ErrorContainerDark,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.5.dp, ErrorRed, RoundedCornerShape(18.dp)),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.Lock,
                                contentDescription = null,
                                tint = ErrorRed,
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "10 ta limit tugadi — cheksiz foydalanish uchun @${actionGateState.requiredCreatorUsername} hisobiga obuna bo'ling",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = ErrorRed,
                            )
                        }
                        Button(
                            onClick = onOpenGateDialog,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = CoralPrimary,
                                contentColor = Color.White,
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("auto_follow_unlock_button"),
                        ) {
                            Text("@${actionGateState.requiredCreatorUsername} ga obuna bo'lish")
                        }
                    }
                }
            }
        }

        // Input Card
        item {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(20.dp)),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedTextField(
                        value = state.targetInput,
                        onValueChange = onInputChange,
                        enabled = !isRunning,
                        label = { Text("Profil havolasini yoki username kiriting") },
                        placeholder = { Text("https://instagram.com/username yoki @username") },
                        leadingIcon = {
                            Icon(imageVector = Icons.Filled.Link, contentDescription = null)
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { onSearchTarget() }),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("target_profile_input"),
                    )

                    Button(
                        onClick = onSearchTarget,
                        enabled = !isRunning && !state.isSearchingTarget && state.targetInput.isNotBlank(),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("target_profile_search_button"),
                    ) {
                        if (state.isSearchingTarget) {
                            CircularProgressIndicator(
                                color = Color.White,
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Qidirilmoqda...")
                        } else {
                            Icon(imageVector = Icons.Filled.Search, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Profilni topish")
                        }
                    }

                    if (!state.targetError.isNullOrBlank()) {
                        Text(
                            text = state.targetError,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
        }

        // Found Target Profile Card (clickable to open its followers)
        if (state.foundTarget != null) {
            val target = state.foundTarget
            val followersLoaded = state.targetFollowersLoadedForId == target.userId
            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(
                            1.5.dp,
                            Brush.horizontalGradient(listOf(CoralPrimary, VioletSecondary)),
                            RoundedCornerShape(20.dp),
                        )
                        .clip(RoundedCornerShape(20.dp))
                        .clickable(enabled = !isRunning) { onOpenTargetFollowers() }
                        .testTag("target_profile_result_card"),
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            AvatarImage(
                                url = target.profilePicUrl,
                                username = target.username,
                                size = 60.dp,
                                showGradientRing = true,
                            )
                            Spacer(modifier = Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = "@${target.username}",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    if (target.isVerified) {
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Icon(
                                            imageVector = Icons.Filled.Verified,
                                            contentDescription = null,
                                            tint = VioletSecondary,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                }
                                if (target.fullName.isNotBlank()) {
                                    Text(
                                        text = target.fullName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Text(
                                    text = "${formatCompactCount(target.followersCount)} obunachi • ${formatCompactCount(target.followingCount)} obuna",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = AmberTertiary,
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        if (target.isPrivate) {
                            StatusBadge(
                                text = "Yopiq profil — obunachilarni faqat obuna bo'lsangiz ko'rish mumkin",
                                containerColor = CoralContainer,
                                contentColor = OnCoralContainer,
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                        }

                        Surface(
                            color = if (followersLoaded) MintContainer else MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                            ) {
                                if (state.isLoadingTargetFollowers) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "Obunachilar yuklanmoqda...",
                                        style = MaterialTheme.typography.labelLarge,
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Filled.GroupAdd,
                                        contentDescription = null,
                                        tint = if (followersLoaded) MintSuccess else CoralPrimary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = if (followersLoaded) {
                                            "Obunachilari ochildi (${state.targetFollowers.size} ta yuklandi)"
                                        } else {
                                            "Ustiga bosing — obunachilariga kirish"
                                        },
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (followersLoaded) MintSuccess else MaterialTheme.colorScheme.onPrimaryContainer,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Automation Control & 5-Second Countdown Panel
        if (state.foundTarget != null && state.targetFollowersLoadedForId == state.foundTarget.userId) {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(20.dp)),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Avtomatik obuna (5 soniya)",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    text = "Sizga obuna bo'lganlar va allaqachon obunalar o'tkazib yuboriladi",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (isRunning && state.countdownSeconds > 0) {
                                Box(
                                    modifier = Modifier
                                        .size(46.dp)
                                        .clip(CircleShape)
                                        .background(CoralContainer),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = "${state.countdownSeconds}s",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = CoralPrimary,
                                    )
                                }
                            }
                        }

                        if (isRunning && state.countdownSeconds > 0) {
                            LinearProgressIndicator(
                                progress = { (6 - state.countdownSeconds) / 5f },
                                color = CoralPrimary,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(999.dp)),
                            )
                        }

                        AnimatedVisibility(visible = state.statusMessage.isNotBlank()) {
                            Surface(
                                color = when (state.status) {
                                    AutomationStatus.COMPLETED -> MintContainer
                                    AutomationStatus.RATE_LIMITED, AutomationStatus.ERROR -> CoralContainer
                                    else -> MaterialTheme.colorScheme.surfaceContainerHigh
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = if (state.status == AutomationStatus.COMPLETED) {
                                                Icons.Filled.CheckCircle
                                            } else {
                                                Icons.Filled.Timer
                                            },
                                            contentDescription = null,
                                            tint = if (state.status == AutomationStatus.COMPLETED) MintSuccess else AmberTertiary,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = state.statusMessage,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (state.status == AutomationStatus.COMPLETED) MintSuccess else MaterialTheme.colorScheme.onSurface,
                                        )
                                    }
                                    if (state.needsReauth) {
                                        Button(
                                            onClick = { onReauthenticate(state.challengeUrl) },
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("auto_follow_reauth_button"),
                                        ) {
                                            Text("Brauzerda tasdiqlash / Qayta ulash")
                                        }
                                    }
                                }
                            }
                        }

                        // Counters
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            MiniCounterBox("Obuna bo'lindi", state.followedCount, MintSuccess, Modifier.weight(1f))
                            MiniCounterBox("O'tkazildi", state.skippedCount, AmberTertiary, Modifier.weight(1f))
                            MiniCounterBox("Xato", state.errorCount, CoralPrimary, Modifier.weight(1f))
                        }

                        if (isRunning) {
                            Button(
                                onClick = onStopAutoFollow,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.error,
                                    contentColor = Color.White,
                                ),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                                    .testTag("auto_follow_stop_button"),
                            ) {
                                Icon(imageVector = Icons.Filled.Stop, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("To'xtatish", style = MaterialTheme.typography.labelLarge)
                            }
                        } else {
                            Button(
                                onClick = {
                                    if (actionGateState.isLocked) onOpenGateDialog() else onStartAutoFollow()
                                },
                                enabled = state.targetFollowers.isNotEmpty() || actionGateState.isLocked,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (actionGateState.isLocked) ErrorRed else CoralPrimary,
                                    contentColor = Color.White,
                                ),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                                    .testTag("auto_follow_start_button"),
                            ) {
                                Icon(
                                    imageVector = if (actionGateState.isLocked) Icons.Filled.Lock else Icons.Filled.PlayArrow,
                                    contentDescription = null,
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (actionGateState.isLocked) {
                                        "Limit tugadi — Obuna bo'lish"
                                    } else {
                                        "Avtomatik obunani boshlash"
                                    },
                                    style = MaterialTheme.typography.labelLarge,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Live Action Logs
        if (state.logs.isNotEmpty()) {
            item {
                Text(
                    text = "Jarayon jurnali",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
            }
            items(state.logs, key = { it.id }) { log ->
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AvatarImage(
                            url = log.avatarUrl,
                            username = log.username,
                            size = 38.dp,
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "@${log.username}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = log.statusLabel,
                                style = MaterialTheme.typography.bodySmall,
                                color = when {
                                    log.isSuccess -> MintSuccess
                                    log.isSkipped -> AmberTertiary
                                    else -> CoralPrimary
                                },
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }

        // Target Followers Preview List
        if (state.targetFollowers.isNotEmpty()) {
            item {
                Text(
                    text = "Profil obunachilari (${state.targetFollowers.size}${if (state.targetFollowersNextMaxId != null) "+" else ""})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            items(state.targetFollowers.take(40), key = { "tf_${it.userId}" }) { user ->
                UserListRow(
                    user = user,
                    badgeText = if (state.currentUser?.userId == user.userId) "Hozir tekshirilmoqda" else null,
                    badgeColor = CoralContainer,
                    badgeTextColor = OnCoralContainer,
                )
            }
        }
    }
}

@Composable
fun MiniCounterBox(
    label: String,
    count: Int,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(12.dp),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = count.toString(),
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
