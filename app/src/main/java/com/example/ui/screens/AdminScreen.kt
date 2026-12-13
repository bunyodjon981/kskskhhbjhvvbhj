package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.AlternateEmail
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.People
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.AdminStats
import com.example.data.model.FirebaseUserRecord
import com.example.data.model.PooledIgAccount
import com.example.data.model.ServicePackage
import com.example.data.model.ServiceType
import com.example.data.remote.formatSom
import com.example.ui.components.AvatarImage
import com.example.ui.components.StatusBadge
import com.example.ui.theme.AmberTertiary
import com.example.ui.theme.CoralContainer
import com.example.ui.theme.CoralPrimary
import com.example.ui.theme.ErrorContainerDark
import com.example.ui.theme.ErrorRed
import com.example.ui.theme.MintContainer
import com.example.ui.theme.MintSuccess
import com.example.ui.theme.VioletContainer
import com.example.ui.theme.VioletSecondary
import com.example.ui.viewmodel.AdminUiState

private enum class AdminTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val tag: String,
) {
    STATS("Statistika", Icons.Filled.Analytics, Icons.Outlined.Analytics, "admin_tab_stats"),
    SERVICES("Xizmatlar", Icons.Filled.Tune, Icons.Outlined.Tune, "admin_tab_services"),
    USERS("Foydalanuvchilar", Icons.Filled.People, Icons.Outlined.People, "admin_tab_users"),
    ACCOUNTS("Akkauntlar", Icons.Filled.AccountCircle, Icons.Outlined.AccountCircle, "admin_tab_accounts"),
}

@Composable
fun AdminScreen(
    state: AdminUiState,
    onRefresh: () -> Unit,
    onClearBanner: () -> Unit,
    onSearchUsersChange: (String) -> Unit,
    onAdjustUserBalance: (FirebaseUserRecord, Boolean, Long) -> Unit,
    onSaveServicePackage: (String?, ServiceType, Int, Long) -> Unit,
    onDeleteServicePackage: (ServicePackage) -> Unit,
    onAddPooledAccountWithCredentials: (String, String, () -> Unit) -> Unit,
    onOpenAdminWebView: () -> Unit,
    onOpenInstagramSignup: () -> Unit,
    onRemovePooledAccount: (String) -> Unit,
    onLogout: () -> Unit,
) {
    var currentTab by rememberSaveable { mutableStateOf(AdminTab.STATS) }
    var editingPackage by remember { mutableStateOf<ServicePackage?>(null) }
    var showCreatePackageDialog by rememberSaveable { mutableStateOf(false) }
    var selectedUserForBalance by remember { mutableStateOf<FirebaseUserRecord?>(null) }
    var showAddPoolAccountDialog by rememberSaveable { mutableStateOf(false) }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 700.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            topBar = {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 2.dp,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .windowInsetsPadding(WindowInsets.statusBars),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(CoralContainer),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.AdminPanelSettings,
                                    contentDescription = null,
                                    tint = CoralPrimary,
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Admin Panel",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    text = "Firebase boshqaruvi • @admin2009",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            IconButton(
                                onClick = onRefresh,
                                modifier = Modifier.testTag("admin_refresh_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Refresh,
                                    contentDescription = "Yangilash",
                                )
                            }
                            IconButton(
                                onClick = onLogout,
                                modifier = Modifier.testTag("admin_logout_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Logout,
                                    contentDescription = "Admin paneldan chiqish",
                                    tint = CoralPrimary,
                                )
                            }
                        }
                        if (state.isLoading || state.isSubmittingAction) {
                            LinearProgressIndicator(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(3.dp),
                                color = CoralPrimary,
                            )
                        }
                    }
                }
            },
            floatingActionButton = {
                if (currentTab == AdminTab.SERVICES) {
                    FloatingActionButton(
                        onClick = { showCreatePackageDialog = true },
                        containerColor = CoralPrimary,
                        contentColor = Color.White,
                        modifier = Modifier.testTag("admin_add_package_fab"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = "Yangi tarif qo'shish",
                        )
                    }
                }
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        windowInsets = WindowInsets.navigationBars,
                    ) {
                        AdminTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label,
                                    )
                                },
                                label = {
                                    Text(
                                        text = tab.label,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = CoralPrimary,
                                    selectedTextColor = CoralPrimary,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                ),
                                modifier = Modifier.testTag(tab.tag),
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .background(MaterialTheme.colorScheme.background),
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxHeight(),
                    ) {
                        AdminTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label,
                                    )
                                },
                                label = { Text(tab.label, maxLines = 1) },
                                modifier = Modifier.testTag(tab.tag),
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize(),
                ) {
                    AnimatedVisibility(visible = !state.statusMessage.isNullOrBlank() || !state.errorMessage.isNullOrBlank()) {
                        val isError = !state.errorMessage.isNullOrBlank()
                        val text = state.errorMessage ?: state.statusMessage.orEmpty()
                        Surface(
                            color = if (isError) ErrorContainerDark else MintContainer,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 8.dp)
                                .border(
                                    1.dp,
                                    if (isError) ErrorRed else MintSuccess,
                                    RoundedCornerShape(14.dp),
                                ),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = text,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (isError) ErrorRed else MintSuccess,
                                    modifier = Modifier.weight(1f),
                                )
                                IconButton(onClick = onClearBanner) {
                                    Icon(
                                        imageVector = Icons.Filled.Close,
                                        contentDescription = "Xabarni yopish",
                                        tint = if (isError) ErrorRed else MintSuccess,
                                    )
                                }
                            }
                        }
                    }

                    when (currentTab) {
                        AdminTab.STATS -> AdminStatsContent(
                            stats = state.stats,
                            servicesCount = state.services.size,
                            onRefresh = onRefresh,
                        )
                        AdminTab.SERVICES -> AdminServicesContent(
                            services = state.services,
                            onEdit = { editingPackage = it },
                            onDelete = onDeleteServicePackage,
                        )
                        AdminTab.USERS -> AdminUsersContent(
                            users = state.users,
                            searchQuery = state.userSearchQuery,
                            onSearchChange = onSearchUsersChange,
                            onSelectUser = { selectedUserForBalance = it },
                        )
                        AdminTab.ACCOUNTS -> AdminAccountsContent(
                            accounts = state.pooledAccounts,
                            onOpenAddCredentials = { showAddPoolAccountDialog = true },
                            onOpenSignup = onOpenInstagramSignup,
                            onRemoveAccount = onRemovePooledAccount,
                        )
                    }
                }
            }
        }
    }

    if (showCreatePackageDialog || editingPackage != null) {
        ServicePackageEditorDialog(
            existing = editingPackage,
            isSaving = state.isSubmittingAction,
            onSave = { type, qty, price ->
                onSaveServicePackage(editingPackage?.id, type, qty, price)
                showCreatePackageDialog = false
                editingPackage = null
            },
            onDismiss = {
                showCreatePackageDialog = false
                editingPackage = null
            },
        )
    }

    selectedUserForBalance?.let { targetUser ->
        UserBalanceAdjustDialog(
            user = targetUser,
            isSubmitting = state.isSubmittingAction,
            onConfirm = { isAdd, amount ->
                onAdjustUserBalance(targetUser, isAdd, amount)
                selectedUserForBalance = null
            },
            onDismiss = { selectedUserForBalance = null },
        )
    }

    if (showAddPoolAccountDialog) {
        AdminLinkIgAccountDialog(
            isSubmitting = state.isSubmittingAction,
            onSubmitCredentials = { user, pass ->
                onAddPooledAccountWithCredentials(user, pass) {
                    showAddPoolAccountDialog = false
                }
            },
            onOpenWebView = {
                showAddPoolAccountDialog = false
                onOpenAdminWebView()
            },
            onDismiss = { showAddPoolAccountDialog = false },
        )
    }
}

@Composable
private fun AdminStatsContent(
    stats: AdminStats,
    servicesCount: Int,
    onRefresh: () -> Unit,
) {
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item {
            Text(
                text = "Umumiy statistika",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
        }
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                AdminStatCard(
                    title = "Jami foydalanuvchilar",
                    value = stats.totalUsers.toString(),
                    icon = Icons.Filled.People,
                    accent = VioletSecondary,
                    modifier = Modifier.weight(1f),
                )
                AdminStatCard(
                    title = "Faol IG hisoblar",
                    value = stats.activeIgAccounts.toString(),
                    icon = Icons.Filled.AccountCircle,
                    accent = MintSuccess,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                AdminStatCard(
                    title = "Jami buyurtmalar",
                    value = stats.totalOrders.toString(),
                    icon = Icons.Filled.ShoppingBag,
                    accent = AmberTertiary,
                    modifier = Modifier.weight(1f),
                )
                AdminStatCard(
                    title = "Bajarilgan buyurtmalar",
                    value = stats.completedOrders.toString(),
                    icon = Icons.Filled.CheckCircle,
                    accent = CoralPrimary,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        item {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp)),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "Tizim holati",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "Faol xizmat tariflari soni: $servicesCount ta. Xizmat narxlari, foydalanuvchi balanslari va ulangan Instagram hisoblari real vaqtda Firebase bazasiga saqlanadi.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedButton(
                        onClick = onRefresh,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.height(48.dp),
                    ) {
                        Icon(imageVector = Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Ma'lumotlarni yangilash")
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminStatCard(
    title: String,
    value: String,
    icon: ImageVector,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(18.dp),
        modifier = modifier.border(1.dp, accent.copy(alpha = 0.4f), RoundedCornerShape(18.dp)),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = accent)
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = accent,
            )
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun AdminServicesContent(
    services: List<ServicePackage>,
    onEdit: (ServicePackage) -> Unit,
    onDelete: (ServicePackage) -> Unit,
) {
    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 88.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        ServiceType.entries.forEach { type ->
            val group = services.filter { it.serviceType == type }.sortedBy { it.quantity }
            item(key = "header_${type.idKey}") {
                Text(
                    text = type.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = CoralPrimary,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            if (group.isEmpty()) {
                item(key = "empty_${type.idKey}") {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = "Bu xizmatda tariflar yo'q. '+' tugmasi orqali qo'shing.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(14.dp),
                        )
                    }
                }
            } else {
                items(group, key = { it.id }) { pkg ->
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp)),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${pkg.quantity} ${type.shortUnit}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    text = formatSom(pkg.priceSom),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MintSuccess,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                            IconButton(
                                onClick = { onEdit(pkg) },
                                modifier = Modifier.testTag("admin_edit_pkg_${pkg.id}"),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Edit,
                                    contentDescription = "Narxni tahrirlash",
                                    tint = VioletSecondary,
                                )
                            }
                            IconButton(
                                onClick = { onDelete(pkg) },
                                modifier = Modifier.testTag("admin_delete_pkg_${pkg.id}"),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.DeleteOutline,
                                    contentDescription = "Tarifni o'chirish",
                                    tint = ErrorRed,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminUsersContent(
    users: List<FirebaseUserRecord>,
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    onSelectUser: (FirebaseUserRecord) -> Unit,
) {
    val filtered = remember(users, searchQuery) {
        if (searchQuery.isBlank()) users
        else {
            val q = searchQuery.trim().removePrefix("@").lowercase()
            users.filter {
                it.username.lowercase().contains(q) ||
                    it.fullName.lowercase().contains(q) ||
                    it.userId.contains(q)
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchChange,
            placeholder = { Text("@username bo'yicha qidirish...") },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp)
                .testTag("admin_user_search_input"),
        )

        if (filtered.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize().padding(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "Foydalanuvchilar topilmadi",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                items(filtered, key = { it.userId }) { user ->
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { onSelectUser(user) }
                            .testTag("admin_user_row_${user.userId}"),
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            AvatarImage(
                                url = user.profilePicUrl,
                                username = user.username.ifBlank { "ig" },
                                size = 44.dp,
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (user.username.isNotBlank()) "@${user.username}" else "ID: ${user.userId}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (user.fullName.isNotBlank()) {
                                    Text(
                                        text = user.fullName,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            StatusBadge(
                                text = formatSom(user.balanceSom),
                                containerColor = MintContainer,
                                contentColor = MintSuccess,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminAccountsContent(
    accounts: List<PooledIgAccount>,
    onOpenAddCredentials: () -> Unit,
    onOpenSignup: () -> Unit,
    onRemoveAccount: (String) -> Unit,
) {
    val activeCount = accounts.count { it.isActive }
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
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
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "Ulangan IG hisoblar bazasi",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        StatusBadge(
                            text = "$activeCount / ${accounts.size} faol",
                            containerColor = MintContainer,
                            contentColor = MintSuccess,
                        )
                    }
                    Text(
                        text = "Bu hisoblar foydalanuvchilarning like, obuna va izoh buyurtmalarini avtomatik bajarish uchun ishlatiladi.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Button(
                        onClick = onOpenAddCredentials,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = CoralPrimary,
                            contentColor = Color.White,
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("admin_link_ig_button"),
                    ) {
                        Icon(imageVector = Icons.Filled.Add, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Hisob ulash (Login / Brauzer)")
                    }
                    OutlinedButton(
                        onClick = onOpenSignup,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("admin_signup_ig_button"),
                    ) {
                        Icon(imageVector = Icons.Filled.PersonAdd, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Yangi Instagram akkaunt ochish")
                    }
                }
            }
        }

        if (accounts.isEmpty()) {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "Hozircha bazada Instagram hisoblar yo'q.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(18.dp),
                    )
                }
            }
        } else {
            items(accounts, key = { it.userId }) { acc ->
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp)),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AvatarImage(
                            url = acc.profilePicUrl,
                            username = acc.username.ifBlank { "ig" },
                            size = 42.dp,
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (acc.username.isNotBlank()) "@${acc.username}" else "ID: ${acc.userId}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = acc.fullName.ifBlank { "ID: ${acc.userId}" },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        StatusBadge(
                            text = if (acc.isActive) "Faol" else "Nofaol",
                            containerColor = if (acc.isActive) MintContainer else ErrorContainerDark,
                            contentColor = if (acc.isActive) MintSuccess else ErrorRed,
                        )
                        IconButton(
                            onClick = { onRemoveAccount(acc.userId) },
                            modifier = Modifier.testTag("admin_remove_pool_${acc.userId}"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.DeleteOutline,
                                contentDescription = "Hisobni bazadan o'chirish",
                                tint = ErrorRed,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ServicePackageEditorDialog(
    existing: ServicePackage?,
    isSaving: Boolean,
    onSave: (ServiceType, Int, Long) -> Unit,
    onDismiss: () -> Unit,
) {
    var selectedType by remember { mutableStateOf(existing?.serviceType ?: ServiceType.VIDEO_LIKE) }
    var quantityText by rememberSaveable(existing?.id) { mutableStateOf(existing?.quantity?.toString() ?: "5") }
    var priceText by rememberSaveable(existing?.id) { mutableStateOf(existing?.priceSom?.toString() ?: "1000") }
    var validationError by rememberSaveable { mutableStateOf<String?>(null) }

    Dialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .widthIn(max = 460.dp)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(24.dp)),
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = if (existing == null) "Yangi tarif qo'shish" else "Tarifni tahrirlash",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                    IconButton(onClick = onDismiss, enabled = !isSaving) {
                        Icon(imageVector = Icons.Filled.Close, contentDescription = "Yopish")
                    }
                }

                Text(
                    text = "Xizmat turi",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ServiceType.entries.forEach { type ->
                        FilterChip(
                            selected = selectedType == type,
                            enabled = existing == null && !isSaving,
                            onClick = { selectedType = type },
                            label = {
                                Text(
                                    when (type) {
                                        ServiceType.VIDEO_LIKE -> "Like"
                                        ServiceType.FOLLOWERS -> "Obuna"
                                        ServiceType.COMMENTS -> "Izoh"
                                    }
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = CoralContainer,
                                selectedLabelColor = CoralPrimary,
                            ),
                        )
                    }
                }

                OutlinedTextField(
                    value = quantityText,
                    onValueChange = {
                        quantityText = it.filter { ch -> ch.isDigit() }
                        validationError = null
                    },
                    enabled = !isSaving,
                    label = { Text("Soni (${selectedType.shortUnit})") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                )

                OutlinedTextField(
                    value = priceText,
                    onValueChange = {
                        priceText = it.filter { ch -> ch.isDigit() }
                        validationError = null
                    },
                    enabled = !isSaving,
                    label = { Text("Narxi (so'm)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                )

                if (!validationError.isNullOrBlank()) {
                    Text(
                        text = validationError.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = ErrorRed,
                    )
                }

                Button(
                    onClick = {
                        val qty = quantityText.toIntOrNull() ?: 0
                        val price = priceText.toLongOrNull() ?: -1L
                        if (qty <= 0 || price < 0L) {
                            validationError = "Miqdor va narxni to'g'ri kiriting"
                        } else {
                            onSave(selectedType, qty, price)
                        }
                    },
                    enabled = !isSaving,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CoralPrimary,
                        contentColor = Color.White,
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp),
                ) {
                    Text("Saqlash")
                }
            }
        }
    }
}

@Composable
private fun UserBalanceAdjustDialog(
    user: FirebaseUserRecord,
    isSubmitting: Boolean,
    onConfirm: (Boolean, Long) -> Unit,
    onDismiss: () -> Unit,
) {
    var isAdd by rememberSaveable { mutableStateOf(true) }
    var amountText by rememberSaveable { mutableStateOf("5000") }
    var errorText by rememberSaveable { mutableStateOf<String?>(null) }

    Dialog(
        onDismissRequest = { if (!isSubmitting) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .widthIn(max = 460.dp)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(24.dp)),
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "@${user.username.ifBlank { user.userId }}",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                    IconButton(onClick = onDismiss, enabled = !isSubmitting) {
                        Icon(imageVector = Icons.Filled.Close, contentDescription = "Yopish")
                    }
                }

                Text(
                    text = "Joriy balans: ${formatSom(user.balanceSom)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MintSuccess,
                    fontWeight = FontWeight.SemiBold,
                )

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    FilterChip(
                        selected = isAdd,
                        onClick = { isAdd = true },
                        label = { Text("Pul qo'shish") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MintContainer,
                            selectedLabelColor = MintSuccess,
                        ),
                    )
                    FilterChip(
                        selected = !isAdd,
                        onClick = { isAdd = false },
                        label = { Text("Pul ayirish") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = ErrorContainerDark,
                            selectedLabelColor = ErrorRed,
                        ),
                    )
                }

                OutlinedTextField(
                    value = amountText,
                    onValueChange = {
                        amountText = it.filter { ch -> ch.isDigit() }
                        errorText = null
                    },
                    enabled = !isSubmitting,
                    label = { Text("Summa (so'm)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                )

                if (!errorText.isNullOrBlank()) {
                    Text(
                        text = errorText.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = ErrorRed,
                    )
                }

                Button(
                    onClick = {
                        val amount = amountText.toLongOrNull() ?: 0L
                        if (amount <= 0L) {
                            errorText = "Summani kiriting"
                        } else {
                            onConfirm(isAdd, amount)
                        }
                    },
                    enabled = !isSubmitting,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isAdd) MintSuccess else ErrorRed,
                        contentColor = Color.White,
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp),
                ) {
                    Text(if (isAdd) "Balansga qo'shish" else "Balansdan ayirish")
                }
            }
        }
    }
}

@Composable
private fun AdminLinkIgAccountDialog(
    isSubmitting: Boolean,
    onSubmitCredentials: (String, String) -> Unit,
    onOpenWebView: () -> Unit,
    onDismiss: () -> Unit,
) {
    var username by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var passwordVisible by rememberSaveable { mutableStateOf(false) }

    Dialog(
        onDismissRequest = { if (!isSubmitting) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .widthIn(max = 460.dp)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(24.dp)),
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Bazaga IG hisob ulash",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                    IconButton(onClick = onDismiss, enabled = !isSubmitting) {
                        Icon(imageVector = Icons.Filled.Close, contentDescription = "Yopish")
                    }
                }

                Text(
                    text = "Ushbu hisob faqat xizmatlar bazasiga qo'shiladi va buyurtmalarni bajarishda ishlatiladi.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it },
                    enabled = !isSubmitting,
                    label = { Text("Instagram username") },
                    leadingIcon = { Icon(Icons.Filled.AlternateEmail, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                )

                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    enabled = !isSubmitting,
                    label = { Text("Parol") },
                    leadingIcon = { Icon(Icons.Filled.Lock, contentDescription = null) },
                    trailingIcon = {
                        IconButton(onClick = { passwordVisible = !passwordVisible }) {
                            Icon(
                                imageVector = if (passwordVisible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                contentDescription = if (passwordVisible) "Parolni yashirish" else "Parolni ko'rsatish",
                            )
                        }
                    },
                    singleLine = true,
                    visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                )

                Button(
                    onClick = { onSubmitCredentials(username, password) },
                    enabled = !isSubmitting && username.isNotBlank() && password.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CoralPrimary,
                        contentColor = Color.White,
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp),
                ) {
                    if (isSubmitting) {
                        CircularProgressIndicator(
                            color = Color.White,
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Ulanmoqda...")
                    } else {
                        Text("Hisobni bazaga ulash")
                    }
                }

                OutlinedButton(
                    onClick = onOpenWebView,
                    enabled = !isSubmitting,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                ) {
                    Icon(imageVector = Icons.Filled.Language, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Brauzer orqali ulash (Captcha / 2FA)")
                }
            }
        }
    }
}
