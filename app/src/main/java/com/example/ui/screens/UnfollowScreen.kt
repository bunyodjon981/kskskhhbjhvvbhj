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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.AutomationStatus
import com.example.data.model.UnfollowMode
import com.example.ui.components.AvatarImage
import com.example.ui.components.StatusBadge
import com.example.ui.theme.AmberTertiary
import com.example.ui.theme.CoralContainer
import com.example.ui.theme.CoralPrimary
import com.example.ui.theme.MintContainer
import com.example.ui.theme.MintSuccess
import com.example.ui.theme.VioletSecondary
import androidx.compose.material.icons.filled.Lock
import com.example.ui.theme.ErrorContainerDark
import com.example.ui.theme.ErrorRed
import com.example.ui.viewmodel.ActionGateUiState
import com.example.ui.viewmodel.UnfollowUiState

@Composable
fun UnfollowScreen(
    state: UnfollowUiState,
    protectedCount: Int,
    actionGateState: ActionGateUiState = ActionGateUiState(),
    onOpenGateDialog: () -> Unit = {},
    onSelectMode: (UnfollowMode) -> Unit,
    onOpenProtectedProfiles: () -> Unit,
    onStartUnfollow: () -> Unit,
    onStopUnfollow: () -> Unit,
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
                        text = "Obunalarni uzish",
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
                    text = "Qaysi obunalarni uzishni tanlang. Himoyalangan (uzmaydigan) profillarga tegilmaydi.",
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
                                .testTag("unfollow_unlock_button"),
                        ) {
                            Text("@${actionGateState.requiredCreatorUsername} ga obuna bo'lish")
                        }
                    }
                }
            }
        }

        // Protected Profiles ("Obunani uzmaydigan profillar") Entry Card
        item {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MintSuccess.copy(alpha = 0.45f), RoundedCornerShape(18.dp))
                    .clip(RoundedCornerShape(18.dp))
                    .clickable(onClick = onOpenProtectedProfiles)
                    .testTag("open_protected_profiles_button"),
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MintContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Shield,
                            contentDescription = null,
                            tint = MintSuccess,
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Obunani uzmaydigan profillar",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "Qidiruv orqali profil topib belgilang (pitichka qo'ying)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    StatusBadge(
                        text = "$protectedCount ta",
                        containerColor = MintContainer,
                        contentColor = MintSuccess,
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        // Mode Picker ("Qaysi obunalarni?")
        item {
            Text(
                text = "Qaysi obunalarni uzish?",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
        }

        items(UnfollowMode.entries) { mode ->
            val selected = state.selectedMode == mode
            Surface(
                color = if (selected) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surfaceContainer,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        width = if (selected) 1.5.dp else 1.dp,
                        color = if (selected) CoralPrimary else MaterialTheme.colorScheme.outlineVariant,
                        shape = RoundedCornerShape(18.dp),
                    )
                    .clip(RoundedCornerShape(18.dp))
                    .clickable(enabled = !isRunning) { onSelectMode(mode) }
                    .testTag("unfollow_mode_${mode.name.lowercase()}"),
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(
                        selected = selected,
                        onClick = { if (!isRunning) onSelectMode(mode) },
                        colors = RadioButtonDefaults.colors(selectedColor = CoralPrimary),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = mode.title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = mode.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        // Execution Card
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
                                text = "Tanlangan rejim: ${state.selectedMode.title}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = "Tekshirilgan: ${state.checkedCount} ta profil",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (isRunning && state.countdownSeconds > 0) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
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
                                            .testTag("unfollow_reauth_button"),
                                    ) {
                                        Text("Brauzerda tasdiqlash / Qayta ulash")
                                    }
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        MiniCounterBox("Uzildi", state.unfollowedCount, CoralPrimary, Modifier.weight(1f))
                        MiniCounterBox("Himoyalangan", state.skippedProtectedCount, MintSuccess, Modifier.weight(1f))
                        MiniCounterBox("Qoldirildi", state.skippedConditionCount, VioletSecondary, Modifier.weight(1f))
                    }

                    if (isRunning) {
                        Button(
                            onClick = onStopUnfollow,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.error,
                                contentColor = Color.White,
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("unfollow_stop_button"),
                        ) {
                            Icon(imageVector = Icons.Filled.Stop, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("To'xtatish", style = MaterialTheme.typography.labelLarge)
                        }
                    } else {
                        Button(
                            onClick = {
                                if (actionGateState.isLocked) onOpenGateDialog() else onStartUnfollow()
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (actionGateState.isLocked) ErrorRed else CoralPrimary,
                                contentColor = Color.White,
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("unfollow_start_button"),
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
                                    "Boshlash"
                                },
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                    }
                }
            }
        }

        if (state.logs.isNotEmpty()) {
            item {
                Text(
                    text = "Tekshiruv va uzish jurnali",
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
                                    log.isSuccess -> CoralPrimary
                                    log.isSkipped -> MintSuccess
                                    else -> AmberTertiary
                                },
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}
