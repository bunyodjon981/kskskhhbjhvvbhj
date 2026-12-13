package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Comment
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage
import com.example.data.model.CommentOrderMode
import com.example.data.model.IgUserItem
import com.example.data.model.OrderExecutionStatus
import com.example.data.model.ServicePackage
import com.example.data.model.ServiceType
import com.example.data.remote.formatSom
import com.example.ui.components.AvatarImage
import com.example.ui.components.StatusBadge
import com.example.ui.components.UserListRow
import com.example.ui.components.formatCompactCount
import com.example.ui.theme.AmberTertiary
import com.example.ui.theme.CoralContainer
import com.example.ui.theme.CoralPrimary
import com.example.ui.theme.ErrorContainerDark
import com.example.ui.theme.ErrorRed
import com.example.ui.theme.MintContainer
import com.example.ui.theme.MintSuccess
import com.example.ui.theme.VioletContainer
import com.example.ui.theme.VioletSecondary
import com.example.ui.viewmodel.ServiceOrderUiState

@Composable
fun ServicesScreen(
    services: List<ServicePackage>,
    orderState: ServiceOrderUiState,
    userBalanceSom: Long,
    onOpenService: (ServiceType) -> Unit,
    onCloseServiceDetail: () -> Unit,
    onSelectPackage: (ServicePackage) -> Unit,
    onClearSelectedPackage: () -> Unit,
    onTargetInputChange: (String) -> Unit,
    onSelectFollowUser: (IgUserItem) -> Unit,
    onSearchVideoMedia: () -> Unit,
    onCommentModeChange: (CommentOrderMode) -> Unit,
    onManualCommentChange: (Int, String) -> Unit,
    onStartOrder: () -> Unit,
    onCancelOrder: () -> Unit,
    onOpenTopUp: () -> Unit,
) {
    val activeType = orderState.selectedServiceType
    if (activeType == null) {
        ServicesCatalogList(
            services = services,
            onOpenService = onOpenService,
        )
    } else {
        BackHandler(enabled = orderState.executionStatus != OrderExecutionStatus.RUNNING) {
            if (orderState.selectedPackage != null) {
                onClearSelectedPackage()
            } else {
                onCloseServiceDetail()
            }
        }
        ServiceDetailView(
            serviceType = activeType,
            packages = services.filter { it.serviceType == activeType }.sortedBy { it.quantity },
            orderState = orderState,
            userBalanceSom = userBalanceSom,
            onBack = {
                if (orderState.selectedPackage != null && orderState.executionStatus != OrderExecutionStatus.RUNNING) {
                    onClearSelectedPackage()
                } else {
                    onCloseServiceDetail()
                }
            },
            onSelectPackage = onSelectPackage,
            onTargetInputChange = onTargetInputChange,
            onSelectFollowUser = onSelectFollowUser,
            onSearchVideoMedia = onSearchVideoMedia,
            onCommentModeChange = onCommentModeChange,
            onManualCommentChange = onManualCommentChange,
            onStartOrder = onStartOrder,
            onCancelOrder = onCancelOrder,
            onOpenTopUp = onOpenTopUp,
        )
    }
}

@Composable
private fun ServicesCatalogList(
    services: List<ServicePackage>,
    onOpenService: (ServiceType) -> Unit,
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Xizmatlar",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "Jonli o'zbek foydalanuvchilar orqali video like, obuna va izohlarni xavfsiz yig'ing.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        items(ServiceType.entries) { type ->
            val typePackages = services.filter { it.serviceType == type }.sortedBy { it.quantity }
            val minPrice = typePackages.minOfOrNull { it.priceSom }
            val icon = serviceIcon(type)
            val accent = serviceAccent(type)
            val containerColor = serviceContainer(type)

            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(22.dp))
                    .clip(RoundedCornerShape(22.dp))
                    .clickable { onOpenService(type) }
                    .testTag("service_card_${type.idKey.lowercase()}"),
            ) {
                Row(
                    modifier = Modifier.padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(54.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(containerColor),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = type.title,
                            tint = accent,
                            modifier = Modifier.size(28.dp),
                        )
                    }
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = type.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = type.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (minPrice != null) {
                                StatusBadge(
                                    text = "${formatSom(minPrice)} dan",
                                    containerColor = containerColor,
                                    contentColor = accent,
                                )
                            }
                            StatusBadge(
                                text = "${typePackages.size} ta tarif",
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun ServiceDetailView(
    serviceType: ServiceType,
    packages: List<ServicePackage>,
    orderState: ServiceOrderUiState,
    userBalanceSom: Long,
    onBack: () -> Unit,
    onSelectPackage: (ServicePackage) -> Unit,
    onTargetInputChange: (String) -> Unit,
    onSelectFollowUser: (IgUserItem) -> Unit,
    onSearchVideoMedia: () -> Unit,
    onCommentModeChange: (CommentOrderMode) -> Unit,
    onManualCommentChange: (Int, String) -> Unit,
    onStartOrder: () -> Unit,
    onCancelOrder: () -> Unit,
    onOpenTopUp: () -> Unit,
) {
    val isRunning = orderState.executionStatus == OrderExecutionStatus.RUNNING
    val accent = serviceAccent(serviceType)
    val selectedPkg = orderState.selectedPackage

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = onBack,
                    enabled = !isRunning,
                    modifier = Modifier.testTag("service_detail_back_button"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Orqaga",
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = serviceType.title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = serviceType.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        if (selectedPkg == null) {
            // Description Card
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(20.dp)),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.Shield,
                                contentDescription = null,
                                tint = MintSuccess,
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Xizmat haqida ma'lumot",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        Text(
                            text = serviceType.detailDescription,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StatusBadge(
                                text = "Jonli O'zbek odamlar",
                                containerColor = MintContainer,
                                contentColor = MintSuccess,
                            )
                            StatusBadge(
                                text = "Ban bermaydi",
                                containerColor = VioletContainer,
                                contentColor = VioletSecondary,
                            )
                        }
                    }
                }
            }

            if (!orderState.balanceError.isNullOrBlank()) {
                item {
                    Surface(
                        color = ErrorContainerDark,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, ErrorRed, RoundedCornerShape(16.dp)),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = orderState.balanceError,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = ErrorRed,
                            )
                            Button(
                                onClick = onOpenTopUp,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = CoralPrimary,
                                    contentColor = Color.White,
                                ),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(46.dp)
                                    .testTag("service_insufficient_topup_button"),
                            ) {
                                Text("Hisobni to'ldirish")
                            }
                        }
                    }
                }
            }

            item {
                Text(
                    text = "Tarifni tanlang (Balans: ${formatSom(userBalanceSom)})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
            }

            if (packages.isEmpty()) {
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = "Hozircha bu xizmat uchun tariflar qo'shilmagan.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp),
                        )
                    }
                }
            } else {
                items(packages, key = { it.id }) { pkg ->
                    val canAfford = userBalanceSom >= pkg.priceSom
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(
                                1.dp,
                                if (canAfford) accent.copy(alpha = 0.5f) else MaterialTheme.colorScheme.outlineVariant,
                                RoundedCornerShape(18.dp),
                            )
                            .clip(RoundedCornerShape(18.dp))
                            .clickable { onSelectPackage(pkg) }
                            .testTag("service_package_${pkg.id}"),
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column {
                                Text(
                                    text = "${pkg.quantity} ${serviceType.shortUnit}",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                )
                                if (serviceType == ServiceType.VIDEO_LIKE) {
                                    Text(
                                        text = "+ ${pkg.quantity} ta video prasmotr",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MintSuccess,
                                    )
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                StatusBadge(
                                    text = formatSom(pkg.priceSom),
                                    containerColor = if (canAfford) serviceContainer(serviceType) else ErrorContainerDark,
                                    contentColor = if (canAfford) accent else ErrorRed,
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        } else {
            // Package Order Step
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, accent.copy(alpha = 0.5f), RoundedCornerShape(18.dp)),
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column {
                            Text(
                                text = "Tanlangan tarif: ${selectedPkg.quantity} ${serviceType.shortUnit}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = "Narxi: ${formatSom(selectedPkg.priceSom)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = accent,
                            )
                        }
                        if (!isRunning) {
                            TextButton(onClick = onBack) {
                                Text("O'zgartirish")
                            }
                        }
                    }
                }
            }

            // Target Input Section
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
                        val isFollow = serviceType == ServiceType.FOLLOWERS
                        OutlinedTextField(
                            value = orderState.targetInput,
                            onValueChange = onTargetInputChange,
                            enabled = !isRunning,
                            label = {
                                Text(
                                    if (isFollow) "Instagram username yoki havolangizni kiriting"
                                    else "Video havolasini kiriting"
                                )
                            },
                            placeholder = {
                                Text(
                                    if (isFollow) "@username yoki https://instagram.com/username"
                                    else "https://www.instagram.com/reel/..."
                                )
                            },
                            leadingIcon = { Icon(Icons.Filled.Link, contentDescription = null) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(
                                onSearch = { if (!isFollow) onSearchVideoMedia() }
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("service_target_input"),
                        )

                        if (!isFollow) {
                            OutlinedButton(
                                onClick = onSearchVideoMedia,
                                enabled = !isRunning && !orderState.isSearchingTarget && orderState.targetInput.isNotBlank(),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("service_search_video_button"),
                            ) {
                                if (orderState.isSearchingTarget) {
                                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Video qidirilmoqda...")
                                } else {
                                    Icon(Icons.Filled.Search, contentDescription = null)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Videoni tekshirish")
                                }
                            }
                        } else if (orderState.isSearchingTarget) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Qidirilmoqda...",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }

                        if (!orderState.targetSearchMessage.isNullOrBlank()) {
                            val isFound = orderState.foundMedia != null || orderState.selectedFollowTarget != null
                            Text(
                                text = orderState.targetSearchMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (isFound) MintSuccess else AmberTertiary,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }

            // Live Auto-Search Results for Followers
            if (serviceType == ServiceType.FOLLOWERS && orderState.autoSearchProfiles.isNotEmpty() && !isRunning) {
                items(orderState.autoSearchProfiles, key = { "follow_res_${it.userId}" }) { user ->
                    UserListRow(
                        user = user,
                        badgeText = "Tanlash",
                        badgeColor = MintContainer,
                        badgeTextColor = MintSuccess,
                        onClick = { onSelectFollowUser(user) },
                    )
                }
            }

            // Selected Follow Target Preview
            if (serviceType == ServiceType.FOLLOWERS && orderState.selectedFollowTarget != null) {
                val target = orderState.selectedFollowTarget
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.5.dp, MintSuccess.copy(alpha = 0.65f), RoundedCornerShape(18.dp)),
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            AvatarImage(
                                url = target.profilePicUrl,
                                username = target.username,
                                size = 54.dp,
                                showGradientRing = true,
                            )
                            Spacer(modifier = Modifier.width(12.dp))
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
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Text(
                                    text = "${formatCompactCount(target.followersCount)} obunachi • Topildi",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MintSuccess,
                                )
                            }
                        }
                    }
                }
            }

            // Found Video Thumbnail Preview (Video Like & Comments)
            if (serviceType != ServiceType.FOLLOWERS && orderState.foundMedia != null) {
                val media = orderState.foundMedia
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.5.dp, MintSuccess.copy(alpha = 0.65f), RoundedCornerShape(20.dp)),
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                StatusBadge(
                                    text = "Video topildi",
                                    containerColor = MintContainer,
                                    contentColor = MintSuccess,
                                )
                                if (media.ownerUsername.isNotBlank()) {
                                    Text(
                                        text = "@${media.ownerUsername}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            if (media.thumbnailUrl.isNotBlank()) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(16f / 9f)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                                ) {
                                    SubcomposeAsyncImage(
                                        model = media.thumbnailUrl,
                                        contentDescription = "Tanlangan video rasmi",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(
                                                Brush.verticalGradient(
                                                    listOf(Color.Transparent, Color.Black.copy(alpha = 0.55f))
                                                )
                                            ),
                                    )
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.Center)
                                            .size(46.dp)
                                            .clip(CircleShape)
                                            .background(Color.Black.copy(alpha = 0.55f)),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.PlayArrow,
                                            contentDescription = null,
                                            tint = Color.White,
                                        )
                                    }
                                }
                            }
                            if (media.caption.isNotBlank()) {
                                Text(
                                    text = media.caption,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }

            // Comment Mode Picker (Avto Emoji vs Qo'lda)
            if (serviceType == ServiceType.COMMENTS) {
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp)),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = "Izoh yozish turi",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                CommentOrderMode.entries.forEach { mode ->
                                    val selected = orderState.commentMode == mode
                                    FilterChip(
                                        selected = selected,
                                        enabled = !isRunning,
                                        onClick = { onCommentModeChange(mode) },
                                        label = { Text(mode.label) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = CoralContainer,
                                            selectedLabelColor = CoralPrimary,
                                        ),
                                    )
                                }
                            }
                            if (orderState.commentMode == CommentOrderMode.AUTO_EMOJI) {
                                Text(
                                    text = "Avto rejimda har bir akkountdan 3–7 ta chiroyli emoji avtomatik izoh sifatida yoziladi.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            } else {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    orderState.manualComments.forEachIndexed { idx, value ->
                                        OutlinedTextField(
                                            value = value,
                                            onValueChange = { onManualCommentChange(idx, it) },
                                            enabled = !isRunning,
                                            label = { Text("${idx + 1}-izoh matni") },
                                            placeholder = { Text("Masalan: Juda zo'r video!") },
                                            singleLine = true,
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Execution Progress & Action Buttons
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
                        if (isRunning || orderState.completedCount > 0 || orderState.statusMessage.isNotBlank()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = if (orderState.executionStatus == OrderExecutionStatus.COMPLETED) {
                                            Icons.Filled.CheckCircle
                                        } else {
                                            Icons.Filled.Timer
                                        },
                                        contentDescription = null,
                                        tint = when (orderState.executionStatus) {
                                            OrderExecutionStatus.COMPLETED -> MintSuccess
                                            OrderExecutionStatus.FAILED,
                                            OrderExecutionStatus.CANCELLED,
                                            OrderExecutionStatus.COOLDOWN_24H -> ErrorRed
                                            else -> AmberTertiary
                                        },
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "${orderState.completedCount}/${orderState.targetCount}",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                                if (isRunning && orderState.countdownSeconds > 0) {
                                    StatusBadge(
                                        text = "${orderState.countdownSeconds} soniya",
                                        containerColor = CoralContainer,
                                        contentColor = CoralPrimary,
                                    )
                                }
                            }

                            if (orderState.targetCount > 0) {
                                LinearProgressIndicator(
                                    progress = {
                                        (orderState.completedCount.toFloat() / orderState.targetCount.toFloat()).coerceIn(0f, 1f)
                                    },
                                    color = if (orderState.executionStatus == OrderExecutionStatus.COMPLETED) MintSuccess else CoralPrimary,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(999.dp)),
                                )
                            }

                            AnimatedVisibility(visible = orderState.statusMessage.isNotBlank()) {
                                Surface(
                                    color = when (orderState.executionStatus) {
                                        OrderExecutionStatus.COMPLETED -> MintContainer
                                        OrderExecutionStatus.FAILED,
                                        OrderExecutionStatus.CANCELLED,
                                        OrderExecutionStatus.COOLDOWN_24H -> ErrorContainerDark
                                        else -> MaterialTheme.colorScheme.surfaceContainerHigh
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        text = orderState.statusMessage,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = when (orderState.executionStatus) {
                                            OrderExecutionStatus.COMPLETED -> MintSuccess
                                            OrderExecutionStatus.FAILED,
                                            OrderExecutionStatus.CANCELLED,
                                            OrderExecutionStatus.COOLDOWN_24H -> ErrorRed
                                            else -> MaterialTheme.colorScheme.onSurface
                                        },
                                        modifier = Modifier.padding(12.dp),
                                    )
                                }
                            }
                        }

                        if (!orderState.balanceError.isNullOrBlank()) {
                            Text(
                                text = orderState.balanceError,
                                style = MaterialTheme.typography.bodySmall,
                                color = ErrorRed,
                            )
                        }

                        if (isRunning) {
                            if (orderState.canCancel) {
                                Button(
                                    onClick = onCancelOrder,
                                    enabled = !orderState.isCancelling,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.error,
                                        contentColor = Color.White,
                                    ),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(50.dp)
                                        .testTag("service_cancel_order_button"),
                                ) {
                                    Icon(imageVector = Icons.Filled.Cancel, contentDescription = null)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        if (orderState.isCancelling) "Bekor qilinmoqda..." else "Buyurtmani bekor qilish",
                                        style = MaterialTheme.typography.labelLarge,
                                    )
                                }
                            }
                        } else {
                            Button(
                                onClick = onStartOrder,
                                enabled = !orderState.isCancelling && orderState.targetInput.isNotBlank(),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = CoralPrimary,
                                    contentColor = Color.White,
                                ),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp)
                                    .testTag("service_start_order_button"),
                            ) {
                                Icon(imageVector = serviceIcon(serviceType), contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Buyurtma berish • ${formatSom(selectedPkg.priceSom)}",
                                    style = MaterialTheme.typography.labelLarge,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun serviceIcon(type: ServiceType): ImageVector = when (type) {
    ServiceType.VIDEO_LIKE -> Icons.Filled.Favorite
    ServiceType.FOLLOWERS -> Icons.Filled.GroupAdd
    ServiceType.COMMENTS -> Icons.Filled.Comment
}

private fun serviceAccent(type: ServiceType): Color = when (type) {
    ServiceType.VIDEO_LIKE -> CoralPrimary
    ServiceType.FOLLOWERS -> MintSuccess
    ServiceType.COMMENTS -> AmberTertiary
}

private fun serviceContainer(type: ServiceType): Color = when (type) {
    ServiceType.VIDEO_LIKE -> CoralContainer
    ServiceType.FOLLOWERS -> MintContainer
    ServiceType.COMMENTS -> VioletContainer
}
