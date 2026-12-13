package com.example.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.PersonRemove
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.GroupAdd
import androidx.compose.material.icons.outlined.PersonRemove
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.screens.AddAccountDialog
import com.example.ui.screens.AdminScreen
import com.example.ui.screens.AutoFollowScreen
import com.example.ui.screens.CreatorFollowGateDialog
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.InstagramWebLoginDialog
import com.example.ui.screens.LoginScreen
import com.example.ui.screens.PersistentBalanceBar
import com.example.ui.screens.ProtectedProfilesScreen
import com.example.ui.screens.SavedAccountsDialog
import com.example.ui.screens.ServicesScreen
import com.example.ui.screens.TopUpDialog
import com.example.ui.screens.UnfollowScreen
import com.example.ui.screens.UserProfileAndTopUpScreen
import com.example.ui.theme.CoralPrimary
import com.example.ui.viewmodel.AuthUiState
import com.example.ui.viewmodel.MainViewModel

enum class MainTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val tag: String,
) {
    DASHBOARD("Tahlil", Icons.Filled.Analytics, Icons.Outlined.Analytics, "nav_dashboard"),
    AUTO_FOLLOW("Avto-obuna", Icons.Filled.GroupAdd, Icons.Outlined.GroupAdd, "nav_auto_follow"),
    UNFOLLOW("Uzish", Icons.Filled.PersonRemove, Icons.Outlined.PersonRemove, "nav_unfollow"),
    SERVICES("Xizmatlar", Icons.Filled.Storefront, Icons.Outlined.Storefront, "nav_services"),
    PROFILE("Profil", Icons.Filled.AccountCircle, Icons.Outlined.AccountCircle, "nav_profile"),
}

@Composable
fun ProfilAnalizApp(
    viewModel: MainViewModel = viewModel(),
) {
    val context = LocalContext.current
    val authState by viewModel.authState.collectAsStateWithLifecycle()
    val loginError by viewModel.loginError.collectAsStateWithLifecycle()
    val loginPreview by viewModel.loginPreviewProfile.collectAsStateWithLifecycle()
    val isPreviewLoading by viewModel.isPreviewingLoginProfile.collectAsStateWithLifecycle()
    val webAuthDialog by viewModel.webAuthDialog.collectAsStateWithLifecycle()

    val dashboardState by viewModel.dashboardState.collectAsStateWithLifecycle()
    val autoFollowState by viewModel.autoFollowState.collectAsStateWithLifecycle()
    val unfollowState by viewModel.unfollowState.collectAsStateWithLifecycle()
    val protectedProfiles by viewModel.protectedProfiles.collectAsStateWithLifecycle()
    val protectedIds by viewModel.protectedIds.collectAsStateWithLifecycle()
    val protectedSearchState by viewModel.protectedSearchState.collectAsStateWithLifecycle()
    val actionLogs by viewModel.actionLogs.collectAsStateWithLifecycle()
    val savedAccounts by viewModel.savedAccounts.collectAsStateWithLifecycle()
    val showAccountsSheet by viewModel.showAccountsSheet.collectAsStateWithLifecycle()
    val addAccountState by viewModel.addAccountState.collectAsStateWithLifecycle()
    val actionGateState by viewModel.actionGateState.collectAsStateWithLifecycle()

    val userBalanceSom by viewModel.userBalanceSom.collectAsStateWithLifecycle()
    val showTopUpDialog by viewModel.showTopUpDialog.collectAsStateWithLifecycle()
    val services by viewModel.services.collectAsStateWithLifecycle()
    val serviceOrderState by viewModel.serviceOrderState.collectAsStateWithLifecycle()
    val notifications by viewModel.notifications.collectAsStateWithLifecycle()
    val adminState by viewModel.adminState.collectAsStateWithLifecycle()

    var currentTab by rememberSaveable { mutableStateOf(MainTab.DASHBOARD) }
    var showProtectedSubScreen by rememberSaveable { mutableStateOf(false) }
    var askedNotifPermission by rememberSaveable { mutableStateOf(false) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { _ -> }

    LaunchedEffect(authState) {
        if (authState is AuthUiState.Connected &&
            !askedNotifPermission &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
        ) {
            askedNotifPermission = true
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        when (authState) {
            AuthUiState.Checking -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(color = CoralPrimary)
                }
            }
            AuthUiState.LoggedOut, AuthUiState.Connecting -> {
                LoginScreen(
                    isConnecting = authState is AuthUiState.Connecting,
                    errorMessage = loginError,
                    previewProfile = loginPreview,
                    isPreviewLoading = isPreviewLoading,
                    onUsernameChange = {
                        viewModel.clearLoginError()
                        viewModel.previewAccountByUsername(it)
                    },
                    onLoginClick = viewModel::login,
                    onWebLoginClick = viewModel::openWebViewLogin,
                )
            }
            AuthUiState.Admin -> {
                AdminScreen(
                    state = adminState,
                    onRefresh = viewModel::refreshAdminData,
                    onClearBanner = viewModel::clearAdminBanner,
                    onSearchUsersChange = viewModel::updateAdminUserSearch,
                    onAdjustUserBalance = viewModel::adminAdjustUserBalance,
                    onSaveServicePackage = viewModel::adminSaveServicePackage,
                    onDeleteServicePackage = viewModel::adminDeleteServicePackage,
                    onAddPooledAccountWithCredentials = viewModel::adminAddPooledAccountWithCredentials,
                    onOpenAdminWebView = viewModel::openAdminWebViewLogin,
                    onOpenInstagramSignup = viewModel::openInstagramSignupInWebView,
                    onRemovePooledAccount = viewModel::adminRemovePooledAccount,
                    onLogout = viewModel::logoutAdmin,
                )
            }
            is AuthUiState.Connected -> {
                val connectedSession = (authState as AuthUiState.Connected).session
                val activeUsername = dashboardState.profile?.username?.ifBlank { connectedSession.username }
                    ?: connectedSession.username

                AndroidView(
                    factory = { ctx -> viewModel.getBridgeWebView(ctx) },
                    modifier = Modifier
                        .size(1.dp)
                        .alpha(0f),
                )
                if (showProtectedSubScreen) {
                    ProtectedProfilesScreen(
                        searchState = protectedSearchState,
                        followingList = dashboardState.following,
                        protectedProfiles = protectedProfiles,
                        protectedIds = protectedIds,
                        onSearchQueryChange = viewModel::updateProtectedSearchQuery,
                        onToggleProtect = viewModel::toggleProtectedProfile,
                        onBack = { showProtectedSubScreen = false },
                    )
                } else {
                    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                        val useRail = maxWidth >= 700.dp

                        Scaffold(
                            contentWindowInsets = WindowInsets.safeDrawing,
                            topBar = {
                                PersistentBalanceBar(
                                    username = activeUsername,
                                    balanceSom = userBalanceSom,
                                    onTopUpClick = viewModel::openTopUpDialog,
                                )
                            },
                            bottomBar = {
                                if (!useRail) {
                                    NavigationBar(
                                        containerColor = MaterialTheme.colorScheme.surface,
                                        windowInsets = WindowInsets.navigationBars,
                                    ) {
                                        MainTab.entries.forEach { tab ->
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
                                                        fontSize = 11.sp,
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
                                    .padding(innerPadding),
                            ) {
                                if (useRail) {
                                    NavigationRail(
                                        containerColor = MaterialTheme.colorScheme.surface,
                                        modifier = Modifier.fillMaxHeight(),
                                    ) {
                                        MainTab.entries.forEach { tab ->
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

                                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                                    when (currentTab) {
                                        MainTab.DASHBOARD -> DashboardScreen(
                                            state = dashboardState,
                                            protectedIds = protectedIds,
                                            recentLogs = actionLogs,
                                            fallbackUsername = connectedSession.username,
                                            savedAccountsCount = savedAccounts.size.coerceAtLeast(1),
                                            onRefresh = { viewModel.refreshDashboard(force = true, userInitiated = true) },
                                            onOpenAccounts = viewModel::openAccountsSheet,
                                            onLoadMoreFollowers = viewModel::loadMoreFollowers,
                                            onLoadMoreFollowing = viewModel::loadMoreFollowing,
                                            onToggleProtect = viewModel::toggleProtectedProfile,
                                            onReauthenticate = {
                                                viewModel.openWebViewLogin(
                                                    usernameHint = dashboardState.profile?.username.orEmpty(),
                                                    forceInteractive = true,
                                                )
                                            },
                                            onLogout = viewModel::logout,
                                        )
                                        MainTab.AUTO_FOLLOW -> AutoFollowScreen(
                                            state = autoFollowState,
                                            actionGateState = actionGateState,
                                            onOpenGateDialog = viewModel::openGateDialog,
                                            onInputChange = viewModel::updateTargetInput,
                                            onSearchTarget = viewModel::searchTargetProfile,
                                            onOpenTargetFollowers = viewModel::loadTargetFollowers,
                                            onStartAutoFollow = viewModel::startAutoFollow,
                                            onStopAutoFollow = viewModel::stopAutoFollow,
                                            onReauthenticate = { challengeUrl ->
                                                viewModel.openWebViewLogin(
                                                    usernameHint = dashboardState.profile?.username.orEmpty(),
                                                    customUrl = challengeUrl,
                                                    forceInteractive = true,
                                                )
                                            },
                                        )
                                        MainTab.UNFOLLOW -> UnfollowScreen(
                                            state = unfollowState,
                                            protectedCount = protectedProfiles.size,
                                            actionGateState = actionGateState,
                                            onOpenGateDialog = viewModel::openGateDialog,
                                            onSelectMode = viewModel::selectUnfollowMode,
                                            onOpenProtectedProfiles = { showProtectedSubScreen = true },
                                            onStartUnfollow = viewModel::startUnfollow,
                                            onStopUnfollow = viewModel::stopUnfollow,
                                            onReauthenticate = { challengeUrl ->
                                                viewModel.openWebViewLogin(
                                                    usernameHint = dashboardState.profile?.username.orEmpty(),
                                                    customUrl = challengeUrl,
                                                    forceInteractive = true,
                                                )
                                            },
                                        )
                                        MainTab.SERVICES -> ServicesScreen(
                                            services = services,
                                            orderState = serviceOrderState,
                                            userBalanceSom = userBalanceSom,
                                            onOpenService = viewModel::openService,
                                            onCloseServiceDetail = viewModel::closeServiceDetail,
                                            onSelectPackage = viewModel::selectServicePackage,
                                            onClearSelectedPackage = viewModel::clearSelectedServicePackage,
                                            onTargetInputChange = viewModel::updateServiceTargetInput,
                                            onSelectFollowUser = viewModel::selectFollowTargetUser,
                                            onSearchVideoMedia = viewModel::searchServiceVideoMedia,
                                            onCommentModeChange = viewModel::setServiceCommentMode,
                                            onManualCommentChange = viewModel::updateServiceManualComment,
                                            onStartOrder = viewModel::startServiceOrder,
                                            onCancelOrder = viewModel::cancelServiceOrder,
                                            onOpenTopUp = viewModel::openTopUpDialog,
                                        )
                                        MainTab.PROFILE -> UserProfileAndTopUpScreen(
                                            username = activeUsername,
                                            profile = dashboardState.profile,
                                            balanceSom = userBalanceSom,
                                            savedAccountsCount = savedAccounts.size.coerceAtLeast(1),
                                            notifications = notifications,
                                            onSyncNow = viewModel::syncNow,
                                            onOpenTopUp = viewModel::openTopUpDialog,
                                            onOpenAccounts = viewModel::openAccountsSheet,
                                            onLogout = viewModel::logout,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (showAccountsSheet) {
                    SavedAccountsDialog(
                        savedAccounts = savedAccounts,
                        activeUserId = connectedSession.userId,
                        onSwitchAccount = viewModel::switchAccount,
                        onRemoveAccount = viewModel::removeSavedAccount,
                        onAddAccount = viewModel::openAddAccountDialog,
                        onDismiss = viewModel::dismissAccountsSheet,
                    )
                }

                if (addAccountState.isVisible) {
                    AddAccountDialog(
                        state = addAccountState,
                        onUsernameChange = viewModel::previewAddAccountByUsername,
                        onSubmitCredentials = viewModel::addAccountWithCredentials,
                        onOpenWebView = viewModel::openWebViewForNewAccount,
                        onOpenSignup = viewModel::openInstagramSignupInWebView,
                        onDismiss = viewModel::dismissAddAccountDialog,
                    )
                }

                if (actionGateState.isGateDialogVisible) {
                    CreatorFollowGateDialog(
                        state = actionGateState,
                        onFollowCreator = viewModel::followCreatorToUnlock,
                        onRecheckFollow = viewModel::recheckCreatorFollowStatus,
                        onDismiss = viewModel::dismissGateDialog,
                    )
                }

                if (showTopUpDialog) {
                    TopUpDialog(
                        username = activeUsername,
                        onDismiss = viewModel::dismissTopUpDialog,
                    )
                }
            }
        }

        webAuthDialog?.let { dialogState ->
            InstagramWebLoginDialog(
                dialogState = dialogState,
                onSessionCaptured = viewModel::onWebViewSessionCaptured,
                onDismiss = viewModel::dismissWebAuthDialog,
            )
        }
    }
}
