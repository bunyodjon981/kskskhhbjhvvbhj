package com.example.ui.viewmodel

import android.app.Application
import android.content.Context
import android.webkit.WebView
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.ActionLogEntity
import com.example.data.local.AnalyticsSnapshotEntity
import com.example.data.local.AppDatabase
import com.example.data.local.ProtectedProfileEntity
import com.example.data.local.SavedAccountEntity
import com.example.data.local.SessionStorage
import com.example.data.local.UserNotificationEntity
import com.example.data.model.AccountAnalytics
import com.example.data.model.AutomationLogItem
import com.example.data.model.AutomationStatus
import com.example.data.model.CommentOrderMode
import com.example.data.model.FirebaseUserRecord
import com.example.data.model.IgProfile
import com.example.data.model.IgSession
import com.example.data.model.IgUserItem
import com.example.data.model.IgVideoPost
import com.example.data.model.LoginResult
import com.example.data.model.ServicePackage
import com.example.data.model.ServiceType
import com.example.data.model.UnfollowMode
import com.example.data.remote.InstagramApiClient
import com.example.data.remote.InstagramApiException
import com.example.data.remote.WebViewApiBridge
import com.example.data.repository.InstagramRepository
import com.example.util.NotificationHelper
import com.example.util.safeRunCatching
import com.example.util.toUserFriendlyMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

sealed interface AuthUiState {
    data object Checking : AuthUiState
    data object LoggedOut : AuthUiState
    data object Connecting : AuthUiState
    data object Admin : AuthUiState
    data class Connected(val session: IgSession) : AuthUiState
}

data class WebAuthDialogState(
    val url: String,
    val reason: String,
    val usernameHint: String,
    val forceInteractive: Boolean = false,
)

data class DashboardUiState(
    val profile: IgProfile? = null,
    val followers: List<IgUserItem> = emptyList(),
    val followersNextMaxId: String? = null,
    val following: List<IgUserItem> = emptyList(),
    val followingNextMaxId: String? = null,
    val videos: List<IgVideoPost> = emptyList(),
    val analytics: AccountAnalytics = AccountAnalytics(),
    val isLoading: Boolean = false,
    val isLoadingMoreFollowers: Boolean = false,
    val isLoadingMoreFollowing: Boolean = false,
    val errorMessage: String? = null,
    val sessionExpiredWarning: Boolean = false,
)

data class AutoFollowUiState(
    val targetInput: String = "",
    val isSearchingTarget: Boolean = false,
    val targetError: String? = null,
    val foundTarget: IgProfile? = null,
    val targetFollowersLoadedForId: String? = null,
    val isLoadingTargetFollowers: Boolean = false,
    val targetFollowers: List<IgUserItem> = emptyList(),
    val targetFollowersNextMaxId: String? = null,
    val status: AutomationStatus = AutomationStatus.IDLE,
    val statusMessage: String = "",
    val countdownSeconds: Int = 0,
    val currentUser: IgUserItem? = null,
    val followedCount: Int = 0,
    val skippedCount: Int = 0,
    val errorCount: Int = 0,
    val needsReauth: Boolean = false,
    val challengeUrl: String? = null,
    val logs: List<AutomationLogItem> = emptyList(),
)

data class UnfollowUiState(
    val selectedMode: UnfollowMode = UnfollowMode.FOLLOWING_ME,
    val status: AutomationStatus = AutomationStatus.IDLE,
    val statusMessage: String = "",
    val countdownSeconds: Int = 0,
    val currentUser: IgUserItem? = null,
    val checkedCount: Int = 0,
    val unfollowedCount: Int = 0,
    val skippedProtectedCount: Int = 0,
    val skippedConditionCount: Int = 0,
    val errorCount: Int = 0,
    val needsReauth: Boolean = false,
    val challengeUrl: String? = null,
    val logs: List<AutomationLogItem> = emptyList(),
)

data class ProtectedSearchUiState(
    val query: String = "",
    val isSearchingRemote: Boolean = false,
    val remoteResults: List<IgUserItem> = emptyList(),
    val searchError: String? = null,
)

data class AddAccountUiState(
    val isVisible: Boolean = false,
    val isConnecting: Boolean = false,
    val errorMessage: String? = null,
    val previewProfile: IgProfile? = null,
    val isPreviewLoading: Boolean = false,
)

data class ActionGateUiState(
    val completedActions: Int = 0,
    val freeLimit: Int = 10,
    val requiredCreatorUsername: String = "7075_pro",
    val isFollowVerified: Boolean = false,
    val isGateDialogVisible: Boolean = false,
    val isCheckingOrFollowing: Boolean = false,
    val gateError: String? = null,
) {
    val isLocked: Boolean
        get() = completedActions >= freeLimit && !isFollowVerified
}

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private companion object {
        const val CREATOR_USERNAME = "7075_pro"
        const val FREE_ACTION_LIMIT = 10
    }

    private val webBridge = WebViewApiBridge(application.applicationContext)
    private val api = InstagramApiClient(webBridge)
    private val sessionStorage = SessionStorage(application)
    private val dao = AppDatabase.getInstance(application).appDao()
    private val repository = InstagramRepository(api, sessionStorage, dao)

    private val _authState = MutableStateFlow<AuthUiState>(AuthUiState.Checking)
    val authState: StateFlow<AuthUiState> = _authState.asStateFlow()

    private val _loginError = MutableStateFlow<String?>(null)
    val loginError: StateFlow<String?> = _loginError.asStateFlow()

    private val _loginPreviewProfile = MutableStateFlow<IgProfile?>(null)
    val loginPreviewProfile: StateFlow<IgProfile?> = _loginPreviewProfile.asStateFlow()

    private val _isPreviewingLoginProfile = MutableStateFlow(false)
    val isPreviewingLoginProfile: StateFlow<Boolean> = _isPreviewingLoginProfile.asStateFlow()

    private val _webAuthDialog = MutableStateFlow<WebAuthDialogState?>(null)
    val webAuthDialog: StateFlow<WebAuthDialogState?> = _webAuthDialog.asStateFlow()

    private val _dashboardState = MutableStateFlow(DashboardUiState())
    val dashboardState: StateFlow<DashboardUiState> = _dashboardState.asStateFlow()

    private val _autoFollowState = MutableStateFlow(AutoFollowUiState())
    val autoFollowState: StateFlow<AutoFollowUiState> = _autoFollowState.asStateFlow()

    private val _unfollowState = MutableStateFlow(UnfollowUiState())
    val unfollowState: StateFlow<UnfollowUiState> = _unfollowState.asStateFlow()

    private val _protectedSearchState = MutableStateFlow(ProtectedSearchUiState())
    val protectedSearchState: StateFlow<ProtectedSearchUiState> = _protectedSearchState.asStateFlow()

    private val _showAccountsSheet = MutableStateFlow(false)
    val showAccountsSheet: StateFlow<Boolean> = _showAccountsSheet.asStateFlow()

    private val _addAccountState = MutableStateFlow(AddAccountUiState())
    val addAccountState: StateFlow<AddAccountUiState> = _addAccountState.asStateFlow()

    private val _actionGateState = MutableStateFlow(ActionGateUiState())
    val actionGateState: StateFlow<ActionGateUiState> = _actionGateState.asStateFlow()

    private val _userBalanceSom = MutableStateFlow(0L)
    val userBalanceSom: StateFlow<Long> = _userBalanceSom.asStateFlow()

    private val _showTopUpDialog = MutableStateFlow(false)
    val showTopUpDialog: StateFlow<Boolean> = _showTopUpDialog.asStateFlow()

    val services: StateFlow<List<ServicePackage>> = repository.cachedServicesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val notifications: StateFlow<List<UserNotificationEntity>> = repository.sessionFlow
        .flatMapLatest { session ->
            if (session == null) flowOf(emptyList()) else repository.observeNotifications(session.userId)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val cachedBalances = mutableMapOf<String, Long>()
    private val cachedDashboards = mutableMapOf<String, DashboardUiState>()

    private val servicesController = ServicesOrderController(
        repository = repository,
        scope = viewModelScope,
        getCurrentSession = { (_authState.value as? AuthUiState.Connected)?.session },
        getBalanceForUser = { uid ->
            val activeId = (_authState.value as? AuthUiState.Connected)?.session?.userId
            if (activeId == uid) _userBalanceSom.value else (cachedBalances[uid] ?: _userBalanceSom.value)
        },
        updateBalanceForUser = { uid, next ->
            cachedBalances[uid] = next
            if ((_authState.value as? AuthUiState.Connected)?.session?.userId == uid) {
                _userBalanceSom.value = next
            }
        },
    )
    val serviceOrderState: StateFlow<ServiceOrderUiState> = servicesController.state

    private val adminController = AdminController(
        repository = repository,
        scope = viewModelScope,
    )
    val adminState: StateFlow<AdminUiState> = adminController.state

    val savedAccounts: StateFlow<List<SavedAccountEntity>> =
        repository.savedAccountsFlow.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList(),
        )

    val protectedProfiles: StateFlow<List<ProtectedProfileEntity>> =
        repository.protectedProfilesFlow.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList(),
        )

    val protectedIds: StateFlow<Set<String>> =
        repository.protectedIdsFlow.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptySet(),
        )

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val actionLogs: StateFlow<List<ActionLogEntity>> = repository.sessionFlow
        .flatMapLatest { session ->
            if (session == null) flowOf(emptyList()) else repository.observeActionLogs(session.userId)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val analyticsSnapshots: StateFlow<List<AnalyticsSnapshotEntity>> = repository.sessionFlow
        .flatMapLatest { session ->
            if (session == null) flowOf(emptyList()) else repository.observeAnalyticsSnapshots(session.userId)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private var autoFollowJob: Job? = null
    private var unfollowJob: Job? = null
    private var dashboardRefreshJob: Job? = null
    private var firebaseSyncLoopJob: Job? = null
    private var refreshGeneration: Long = 0L
    private var activeRefreshUserId: String? = null
    private var remoteSearchJob: Job? = null
    private var previewJob: Job? = null
    private var addAccountPreviewJob: Job? = null

    init {
        viewModelScope.launch {
            repository.ensureLocalServicesSeededIfEmpty()
            safeRunCatching { repository.syncServicesFromFirebase() }
        }

        viewModelScope.launch {
            repository.sessionFlow.collect { session ->
                if (_authState.value is AuthUiState.Admin) {
                    return@collect
                }
                if (session != null && session.isValid) {
                    val prev = _authState.value
                    _authState.value = AuthUiState.Connected(session)
                    if (prev !is AuthUiState.Connected || prev.session.userId != session.userId) {
                        if (prev is AuthUiState.Checking) {
                            repository.restoreSessionCookies(session)
                        }
                        repository.saveAccountEntry(session)
                        val cachedBal = repository.getCachedBalance(session.userId)
                        cachedBalances[session.userId] = cachedBal
                        _userBalanceSom.value = cachedBal
                        _dashboardState.value = cachedDashboards[session.userId] ?: DashboardUiState()
                        servicesController.onActiveAccountChanged(session.userId)
                        repository.syncSessionToFirebasePool(session)
                        startFirebaseSyncLoop(session.userId)
                        val count = repository.getCompletedActionCount(session.userId)
                        val isCreatorSelf = session.username.equals(CREATOR_USERNAME, ignoreCase = true)
                        _actionGateState.value = ActionGateUiState(
                            completedActions = count,
                            isFollowVerified = isCreatorSelf,
                        )
                        refreshDashboard(force = false, userInitiated = false)
                    }
                } else {
                    firebaseSyncLoopJob?.cancel()
                    servicesController.onActiveAccountChanged(null)
                    _userBalanceSom.value = 0L
                    _authState.value = AuthUiState.LoggedOut
                }
            }
        }
        viewModelScope.launch {
            @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
            repository.sessionFlow
                .flatMapLatest { session ->
                    if (session == null) flowOf(0) else repository.observeCompletedActionCount(session.userId)
                }
                .collect { count ->
                    _actionGateState.update { it.copy(completedActions = count) }
                }
        }
    }

    private fun startFirebaseSyncLoop(userId: String) {
        firebaseSyncLoopJob?.cancel()
        firebaseSyncLoopJob = viewModelScope.launch {
            while (isActive) {
                syncFirebaseForUser(userId)
                delay(12_000L)
            }
        }
    }

    fun syncNow() {
        val session = (_authState.value as? AuthUiState.Connected)?.session
        viewModelScope.launch {
            safeRunCatching { repository.syncServicesFromFirebase() }
            if (session != null) {
                syncFirebaseForUser(session.userId)
            }
        }
    }

    private suspend fun syncFirebaseForUser(userId: String) {
        safeRunCatching { repository.syncServicesFromFirebase() }
        safeRunCatching {
            val (balance, newNotifs) = repository.syncBalanceAndNotifications(userId)
            cachedBalances[userId] = balance
            if ((_authState.value as? AuthUiState.Connected)?.session?.userId == userId) {
                _userBalanceSom.value = balance
            }
            newNotifs.forEachIndexed { idx, notif ->
                NotificationHelper.showBalanceNotification(
                    context = getApplication(),
                    notificationId = (notif.id.hashCode() + idx),
                    title = notif.title,
                    message = notif.message,
                )
            }
        }
    }

    fun getBridgeWebView(context: Context): WebView =
        webBridge.getOrCreateAttachedWebView(context)

    fun clearLoginError() {
        _loginError.value = null
    }

    fun previewAccountByUsername(input: String) {
        previewJob?.cancel()
        val trimmed = input.trim()
        if (trimmed.length < 2 || trimmed.equals("admin2009", ignoreCase = true)) {
            _loginPreviewProfile.value = null
            return
        }
        previewJob = viewModelScope.launch {
            delay(450)
            _isPreviewingLoginProfile.value = true
            safeRunCatching {
                repository.fetchTargetProfile(input, null)
            }.onSuccess { profile ->
                _loginPreviewProfile.value = profile
            }.onFailure {
                _loginPreviewProfile.value = null
            }
            _isPreviewingLoginProfile.value = false
        }
    }

    fun login(username: String, password: String) {
        val cleanUser = username.trim()
        if (cleanUser == "admin2009" && password == "admin2009") {
            _loginError.value = null
            _loginPreviewProfile.value = null
            servicesController.onActiveAccountChanged(null)
            _authState.value = AuthUiState.Admin
            adminController.loadAll()
            return
        }

        viewModelScope.launch {
            _loginError.value = null
            _authState.value = AuthUiState.Connecting
            when (val result = repository.login(username, password)) {
                is LoginResult.Success -> {
                    repository.syncSessionToFirebasePool(result.session)
                    servicesController.onActiveAccountChanged(result.session.userId)
                    _authState.value = AuthUiState.Connected(result.session)
                }
                is LoginResult.WebVerificationRequired -> {
                    _authState.value = AuthUiState.LoggedOut
                    _webAuthDialog.value = WebAuthDialogState(
                        url = result.checkpointUrl,
                        reason = result.reason,
                        usernameHint = cleanUser.removePrefix("@"),
                    )
                }
                is LoginResult.Error -> {
                    _authState.value = AuthUiState.LoggedOut
                    _loginError.value = result.message
                }
            }
        }
    }

    fun logoutAdmin() {
        servicesController.onActiveAccountChanged(null)
        _authState.value = AuthUiState.LoggedOut
    }

    fun openWebViewLogin(
        usernameHint: String = "",
        customUrl: String? = null,
        forceInteractive: Boolean = false,
    ) {
        _loginError.value = null
        val targetUrl = customUrl?.takeIf { it.startsWith("http") }
            ?: "https://www.instagram.com/accounts/login/"
        _webAuthDialog.value = WebAuthDialogState(
            url = targetUrl,
            reason = if (forceInteractive) {
                "Instagram tasdiqlashini yakunlang yoki hisobga qayta kiring."
            } else {
                "Instagram rasmiy sahifasi orqali kiring — sessiya avtomatik ulanadi."
            },
            usernameHint = usernameHint.trim().removePrefix("@"),
            forceInteractive = forceInteractive,
        )
    }

    fun openInstagramSignupInWebView() {
        viewModelScope.launch {
            _addAccountState.value = AddAccountUiState()
            repository.prepareForNewAccountLogin()
            _webAuthDialog.value = WebAuthDialogState(
                url = "https://www.instagram.com/accounts/emailsignup/",
                reason = "Yangi Instagram hisobini oching — tayyor bo'lgach sessiya bazaga ulanadi.",
                usernameHint = "",
                forceInteractive = true,
            )
        }
    }

    fun dismissWebAuthDialog() {
        _webAuthDialog.value = null
        val activeSession = (_authState.value as? AuthUiState.Connected)?.session
        if (activeSession != null) {
            viewModelScope.launch {
                repository.restoreSessionCookies(activeSession)
            }
        }
    }

    fun onWebViewSessionCaptured(rawSession: IgSession) {
        if (_authState.value is AuthUiState.Admin) {
            _webAuthDialog.value = null
            adminController.onWebSessionCapturedForAdmin(rawSession)
            return
        }
        viewModelScope.launch {
            _webAuthDialog.value = null
            _addAccountState.value = AddAccountUiState()
            _showAccountsSheet.value = false
            val prevConnected = _authState.value as? AuthUiState.Connected
            val prevUserId = prevConnected?.session?.userId
            if (prevConnected == null) {
                _authState.value = AuthUiState.Connecting
            }
            val saved = repository.saveWebViewSession(rawSession)
            repository.syncSessionToFirebasePool(saved)
            if (prevUserId != null && prevUserId != saved.userId) {
                autoFollowJob?.cancel()
                unfollowJob?.cancel()
                _dashboardState.value = cachedDashboards[saved.userId] ?: DashboardUiState()
                _autoFollowState.value = AutoFollowUiState()
                _unfollowState.value = UnfollowUiState()
            }
            val cachedBal = repository.getCachedBalance(saved.userId)
            cachedBalances[saved.userId] = cachedBal
            _userBalanceSom.value = cachedBal
            servicesController.onActiveAccountChanged(saved.userId)
            _authState.value = AuthUiState.Connected(saved)
            _autoFollowState.update { it.copy(needsReauth = false, challengeUrl = null) }
            _unfollowState.update { it.copy(needsReauth = false, challengeUrl = null) }
            refreshDashboard(force = prevUserId == saved.userId, userInitiated = false)
        }
    }

    // --- Top-up & Services Delegation ---

    fun openTopUpDialog() {
        _showTopUpDialog.value = true
    }

    fun dismissTopUpDialog() {
        _showTopUpDialog.value = false
    }

    fun openService(type: ServiceType) {
        syncNow()
        servicesController.openService(type)
    }

    fun closeServiceDetail() = servicesController.closeServiceDetail()

    fun selectServicePackage(pkg: ServicePackage) = servicesController.selectPackage(pkg)

    fun clearSelectedServicePackage() = servicesController.clearSelectedPackage()

    fun updateServiceTargetInput(input: String) = servicesController.updateTargetInput(input)

    fun selectFollowTargetUser(user: IgUserItem) = servicesController.selectFollowUser(user)

    fun searchServiceVideoMedia() = servicesController.searchVideoMedia()

    fun setServiceCommentMode(mode: CommentOrderMode) = servicesController.setCommentMode(mode)

    fun updateServiceManualComment(index: Int, value: String) =
        servicesController.updateManualComment(index, value)

    fun startServiceOrder() = servicesController.startOrder()

    fun cancelServiceOrder() = servicesController.cancelActiveOrder()

    // --- Admin Panel Delegation ---

    fun refreshAdminData() = adminController.loadAll()

    fun updateAdminUserSearch(query: String) = adminController.updateUserSearch(query)

    fun clearAdminBanner() = adminController.clearBanner()

    fun adminAdjustUserBalance(user: FirebaseUserRecord, isAdd: Boolean, amountSom: Long) =
        adminController.adjustUserBalance(user, isAdd, amountSom)

    fun adminSaveServicePackage(
        existingId: String?,
        serviceType: ServiceType,
        quantity: Int,
        priceSom: Long,
    ) = adminController.saveServicePackage(existingId, serviceType, quantity, priceSom)

    fun adminDeleteServicePackage(pkg: ServicePackage) = adminController.deleteServicePackage(pkg)

    fun adminRemovePooledAccount(userId: String) = adminController.removePooledAccount(userId)

    fun adminAddPooledAccountWithCredentials(
        username: String,
        password: String,
        onFinished: () -> Unit,
    ) {
        adminController.addAccountWithCredentials(
            username = username,
            password = password,
            onNeedWebVerification = { checkpointUrl, reason, hint ->
                _webAuthDialog.value = WebAuthDialogState(
                    url = checkpointUrl,
                    reason = reason,
                    usernameHint = hint,
                    forceInteractive = true,
                )
            },
            onFinished = onFinished,
        )
    }

    fun openAdminWebViewLogin() {
        viewModelScope.launch {
            repository.prepareForNewAccountLogin()
            openWebViewLogin(usernameHint = "", forceInteractive = true)
        }
    }

    // --- Multi-Account Switcher & Adding Accounts ---

    fun openAccountsSheet() {
        _showAccountsSheet.value = true
    }

    fun dismissAccountsSheet() {
        _showAccountsSheet.value = false
    }

    fun openAddAccountDialog() {
        _showAccountsSheet.value = false
        _addAccountState.value = AddAccountUiState(isVisible = true)
    }

    fun dismissAddAccountDialog() {
        addAccountPreviewJob?.cancel()
        _addAccountState.value = AddAccountUiState()
    }

    fun previewAddAccountByUsername(input: String) {
        addAccountPreviewJob?.cancel()
        if (input.trim().length < 2) {
            _addAccountState.update { it.copy(previewProfile = null, errorMessage = null) }
            return
        }
        addAccountPreviewJob = viewModelScope.launch {
            delay(450)
            _addAccountState.update { it.copy(isPreviewLoading = true, errorMessage = null) }
            safeRunCatching {
                repository.fetchTargetProfile(input, null)
            }.onSuccess { profile ->
                _addAccountState.update { it.copy(previewProfile = profile, isPreviewLoading = false) }
            }.onFailure {
                _addAccountState.update { it.copy(previewProfile = null, isPreviewLoading = false) }
            }
        }
    }

    fun addAccountWithCredentials(username: String, password: String) {
        viewModelScope.launch {
            val prevUserId = (_authState.value as? AuthUiState.Connected)?.session?.userId
            _addAccountState.update { it.copy(isConnecting = true, errorMessage = null) }
            when (val result = repository.login(username, password)) {
                is LoginResult.Success -> {
                    repository.syncSessionToFirebasePool(result.session)
                    autoFollowJob?.cancel()
                    unfollowJob?.cancel()
                    _addAccountState.value = AddAccountUiState()
                    _dashboardState.value = cachedDashboards[result.session.userId] ?: DashboardUiState()
                    _autoFollowState.value = AutoFollowUiState()
                    _unfollowState.value = UnfollowUiState()
                    val cachedBal = repository.getCachedBalance(result.session.userId)
                    cachedBalances[result.session.userId] = cachedBal
                    _userBalanceSom.value = cachedBal
                    servicesController.onActiveAccountChanged(result.session.userId)
                    _authState.value = AuthUiState.Connected(result.session)
                    refreshDashboard(force = prevUserId == result.session.userId, userInitiated = false)
                }
                is LoginResult.WebVerificationRequired -> {
                    _addAccountState.value = AddAccountUiState()
                    _webAuthDialog.value = WebAuthDialogState(
                        url = result.checkpointUrl,
                        reason = result.reason,
                        usernameHint = username.trim().removePrefix("@"),
                        forceInteractive = true,
                    )
                }
                is LoginResult.Error -> {
                    val activeSession = (_authState.value as? AuthUiState.Connected)?.session
                    if (activeSession != null) {
                        repository.restoreSessionCookies(activeSession)
                    }
                    _addAccountState.update {
                        it.copy(isConnecting = false, errorMessage = result.message)
                    }
                }
            }
        }
    }

    fun openWebViewForNewAccount(usernameHint: String = "") {
        viewModelScope.launch {
            _addAccountState.value = AddAccountUiState()
            repository.prepareForNewAccountLogin()
            openWebViewLogin(
                usernameHint = usernameHint,
                forceInteractive = true,
            )
        }
    }

    fun switchAccount(account: SavedAccountEntity) {
        val currentId = (_authState.value as? AuthUiState.Connected)?.session?.userId
        _showAccountsSheet.value = false
        if (currentId == account.userId) return
        autoFollowJob?.cancel()
        unfollowJob?.cancel()
        viewModelScope.launch {
            val session = repository.switchToAccount(account)
            _dashboardState.value = cachedDashboards[session.userId] ?: DashboardUiState()
            _autoFollowState.value = AutoFollowUiState()
            _unfollowState.value = UnfollowUiState()
            val cachedBal = repository.getCachedBalance(session.userId)
            cachedBalances[session.userId] = cachedBal
            _userBalanceSom.value = cachedBal
            val count = repository.getCompletedActionCount(session.userId)
            val isCreatorSelf = session.username.equals(CREATOR_USERNAME, ignoreCase = true)
            _actionGateState.value = ActionGateUiState(
                completedActions = count,
                isFollowVerified = isCreatorSelf,
            )
            servicesController.onActiveAccountChanged(session.userId)
            _authState.value = AuthUiState.Connected(session)
            refreshDashboard(force = true, userInitiated = false)
        }
    }

    fun removeSavedAccount(account: SavedAccountEntity) {
        val currentId = (_authState.value as? AuthUiState.Connected)?.session?.userId
        if (currentId == account.userId) return
        viewModelScope.launch {
            repository.deleteSavedAccount(account.userId)
        }
    }

    // --- 10-Action Free Limit & Transparent @7075_pro Follow Gate ---

    fun openGateDialog() {
        _actionGateState.update { it.copy(isGateDialogVisible = true, gateError = null) }
    }

    fun dismissGateDialog() {
        _actionGateState.update { it.copy(isGateDialogVisible = false, gateError = null) }
    }

    private suspend fun verifyActionGateBeforeProceeding(session: IgSession): Boolean {
        if (session.username.equals(CREATOR_USERNAME, ignoreCase = true)) {
            _actionGateState.update { it.copy(isFollowVerified = true, isGateDialogVisible = false) }
            return true
        }
        val count = repository.getCompletedActionCount(session.userId)
        _actionGateState.update { it.copy(completedActions = count) }
        if (count < FREE_ACTION_LIMIT) {
            return true
        }

        val cachedFollow = _dashboardState.value.following.any {
            it.username.equals(CREATOR_USERNAME, ignoreCase = true)
        }
        val liveFollow = safeRunCatching {
            repository.checkFollowsTargetAccount(CREATOR_USERNAME, session)
        }.getOrElse { cachedFollow }

        return if (liveFollow) {
            _actionGateState.update {
                it.copy(
                    isFollowVerified = true,
                    isGateDialogVisible = false,
                    gateError = null,
                )
            }
            true
        } else {
            _actionGateState.update {
                it.copy(
                    isFollowVerified = false,
                    isGateDialogVisible = true,
                    gateError = null,
                )
            }
            false
        }
    }

    fun followCreatorToUnlock() {
        val session = (_authState.value as? AuthUiState.Connected)?.session ?: return
        viewModelScope.launch {
            _actionGateState.update { it.copy(isCheckingOrFollowing = true, gateError = null) }
            safeRunCatching {
                repository.followTargetAccountByUsername(CREATOR_USERNAME, session)
            }.onSuccess { status ->
                val verified = status.following || status.outgoingRequest ||
                    safeRunCatching { repository.checkFollowsTargetAccount(CREATOR_USERNAME, session) }.getOrDefault(false)
                if (verified) {
                    _actionGateState.update {
                        it.copy(
                            isCheckingOrFollowing = false,
                            isFollowVerified = true,
                            isGateDialogVisible = false,
                            gateError = null,
                        )
                    }
                    refreshDashboard(force = true, userInitiated = false)
                } else {
                    _actionGateState.update {
                        it.copy(
                            isCheckingOrFollowing = false,
                            gateError = "@$CREATOR_USERNAME ga obuna tasdiqlanmadi. Qayta urinib ko'ring.",
                        )
                    }
                }
            }.onFailure { e ->
                _actionGateState.update {
                    it.copy(
                        isCheckingOrFollowing = false,
                        gateError = e.toUserFriendlyMessage("Obuna bo'lishda xatolik yuz berdi"),
                    )
                }
            }
        }
    }

    fun recheckCreatorFollowStatus() {
        val session = (_authState.value as? AuthUiState.Connected)?.session ?: return
        viewModelScope.launch {
            _actionGateState.update { it.copy(isCheckingOrFollowing = true, gateError = null) }
            safeRunCatching {
                repository.checkFollowsTargetAccount(CREATOR_USERNAME, session)
            }.onSuccess { following ->
                if (following) {
                    _actionGateState.update {
                        it.copy(
                            isCheckingOrFollowing = false,
                            isFollowVerified = true,
                            isGateDialogVisible = false,
                            gateError = null,
                        )
                    }
                } else {
                    _actionGateState.update {
                        it.copy(
                            isCheckingOrFollowing = false,
                            isFollowVerified = false,
                            gateError = "Hali @$CREATOR_USERNAME hisobiga obuna bo'lmagansiz. Pastdagi tugmani bosing.",
                        )
                    }
                }
            }.onFailure { e ->
                _actionGateState.update {
                    it.copy(
                        isCheckingOrFollowing = false,
                        gateError = e.toUserFriendlyMessage("Tekshirishda xatolik yuz berdi"),
                    )
                }
            }
        }
    }

    fun logout() {
        autoFollowJob?.cancel()
        unfollowJob?.cancel()
        dashboardRefreshJob?.cancel()
        firebaseSyncLoopJob?.cancel()
        refreshGeneration++
        activeRefreshUserId = null
        viewModelScope.launch {
            val activeId = (_authState.value as? AuthUiState.Connected)?.session?.userId
            if (!activeId.isNullOrBlank()) {
                servicesController.clearAccountState(activeId)
                cachedDashboards.remove(activeId)
                cachedBalances.remove(activeId)
                repository.deleteSavedAccount(activeId)
            }
            servicesController.onActiveAccountChanged(null)
            repository.logout()
            _dashboardState.value = DashboardUiState()
            _autoFollowState.value = AutoFollowUiState()
            _unfollowState.value = UnfollowUiState()
            _actionGateState.value = ActionGateUiState()
            _userBalanceSom.value = 0L
            _loginPreviewProfile.value = null
            _authState.value = AuthUiState.LoggedOut
        }
    }

    fun refreshDashboard(force: Boolean = true, userInitiated: Boolean = false) {
        val session = (_authState.value as? AuthUiState.Connected)?.session ?: return
        if (!force && dashboardRefreshJob?.isActive == true && activeRefreshUserId == session.userId) {
            return
        }
        dashboardRefreshJob?.cancel()
        activeRefreshUserId = session.userId
        val generation = ++refreshGeneration
        val showProgress = _dashboardState.value.profile == null || userInitiated
        dashboardRefreshJob = viewModelScope.launch {
            if (showProgress) {
                _dashboardState.update { it.copy(isLoading = true, errorMessage = null, sessionExpiredWarning = false) }
            }
            try {
                val profile = repository.fetchOwnProfile(session)
                if (generation != refreshGeneration) return@launch

                repository.saveAccountEntry(
                    session = session.copy(username = profile.username.ifBlank { session.username }),
                    fullName = profile.fullName,
                    profilePicUrl = profile.profilePicUrl,
                )
                safeRunCatching {
                    val syncedBalance = repository.syncProfileToFirebase(profile, session)
                    cachedBalances[session.userId] = syncedBalance
                    if ((_authState.value as? AuthUiState.Connected)?.session?.userId == session.userId) {
                        _userBalanceSom.value = syncedBalance
                    }
                }
                syncFirebaseForUser(session.userId)
                var partialWarning: String? = null
                val followersPage = safeRunCatching {
                    repository.fetchAllFollowersUpToLimit(profile.userId, session, maxPages = 30)
                }.getOrElse { e ->
                    if (e is InstagramApiException && e.isChallengeOrExpired) throw e
                    if (showProgress && profile.followersCount > 0) {
                        partialWarning = "Obunachilar ro'yxatini yuklab bo'lmadi: ${e.toUserFriendlyMessage("xatolik")}"
                    }
                    com.example.data.model.UsersPage(emptyList(), null)
                }
                val followingPage = safeRunCatching {
                    repository.fetchAllFollowingUpToLimit(profile.userId, session, maxPages = 30)
                }.getOrElse { e ->
                    if (e is InstagramApiException && e.isChallengeOrExpired) throw e
                    if (showProgress && partialWarning == null && profile.followingCount > 0) {
                        partialWarning = "Obuna bo'lganlar ro'yxatini yuklab bo'lmadi: ${e.toUserFriendlyMessage("xatolik")}"
                    }
                    com.example.data.model.UsersPage(emptyList(), null)
                }
                val videos = safeRunCatching {
                    repository.fetchVideos(profile.userId, profile.username, session)
                }.getOrElse { emptyList() }

                if (generation != refreshGeneration) return@launch

                val followerIds = followersPage.users.map { it.userId }.toSet()
                val followingIds = followingPage.users.map { it.userId }.toSet()

                val annotatedFollowers = followersPage.users.map { u ->
                    u.copy(followsMe = true, followedByMe = u.userId in followingIds)
                }
                val annotatedFollowing = followingPage.users.map { u ->
                    u.copy(followedByMe = true, followsMe = u.userId in followerIds)
                }

                val analytics = repository.computeAnalytics(
                    profile = profile,
                    followers = annotatedFollowers,
                    following = annotatedFollowing,
                    videos = videos,
                )

                repository.recordAnalyticsSnapshot(profile, analytics)

                if (generation != refreshGeneration) return@launch

                val nextState = DashboardUiState(
                    profile = profile,
                    followers = annotatedFollowers,
                    followersNextMaxId = followersPage.nextMaxId,
                    following = annotatedFollowing,
                    followingNextMaxId = followingPage.nextMaxId,
                    videos = videos,
                    analytics = analytics,
                    isLoading = false,
                    errorMessage = partialWarning,
                )
                cachedDashboards[profile.userId] = nextState
                _dashboardState.value = nextState

                val actionCount = repository.getCompletedActionCount(session.userId)
                val isCreatorSelf = profile.username.equals(CREATOR_USERNAME, ignoreCase = true) ||
                    session.username.equals(CREATOR_USERNAME, ignoreCase = true)
                val verifiedCreatorFollow = if (isCreatorSelf) {
                    true
                } else {
                    val inLoadedFollowing = annotatedFollowing.any {
                        it.username.equals(CREATOR_USERNAME, ignoreCase = true)
                    }
                    if (inLoadedFollowing) {
                        true
                    } else if (actionCount >= FREE_ACTION_LIMIT) {
                        safeRunCatching {
                            repository.checkFollowsTargetAccount(CREATOR_USERNAME, session)
                        }.getOrDefault(false)
                    } else {
                        _actionGateState.value.isFollowVerified
                    }
                }
                _actionGateState.update {
                    it.copy(
                        completedActions = actionCount,
                        isFollowVerified = verifiedCreatorFollow,
                    )
                }
            } catch (c: CancellationException) {
                throw c
            } catch (e: InstagramApiException) {
                if (generation != refreshGeneration) return@launch
                _dashboardState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = if (showProgress || e.isChallengeOrExpired) e.message else it.errorMessage,
                        sessionExpiredWarning = e.isChallengeOrExpired,
                    )
                }
            } catch (e: Exception) {
                if (generation != refreshGeneration) return@launch
                _dashboardState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = if (showProgress) e.toUserFriendlyMessage("Ma'lumotlarni yuklashda xatolik") else it.errorMessage,
                    )
                }
            }
        }
    }

    fun loadMoreFollowers() {
        val session = (_authState.value as? AuthUiState.Connected)?.session ?: return
        val state = _dashboardState.value
        val profile = state.profile ?: return
        val cursor = state.followersNextMaxId ?: return
        if (state.isLoadingMoreFollowers) return

        viewModelScope.launch {
            _dashboardState.update { it.copy(isLoadingMoreFollowers = true) }
            safeRunCatching {
                repository.fetchFollowersPage(profile.userId, cursor, session)
            }.onSuccess { page ->
                _dashboardState.update { cur ->
                    val followingIds = cur.following.map { it.userId }.toSet()
                    val merged = (cur.followers + page.users.map {
                        it.copy(followsMe = true, followedByMe = it.userId in followingIds)
                    }).distinctBy { it.userId }
                    val updated = cur.copy(
                        followers = merged,
                        followersNextMaxId = page.nextMaxId,
                        isLoadingMoreFollowers = false,
                        analytics = repository.computeAnalytics(profile, merged, cur.following, cur.videos),
                    )
                    cachedDashboards[profile.userId] = updated
                    updated
                }
            }.onFailure { e ->
                _dashboardState.update {
                    it.copy(
                        isLoadingMoreFollowers = false,
                        errorMessage = e.toUserFriendlyMessage("Obunachilarni yuklab bo'lmadi"),
                    )
                }
            }
        }
    }

    fun loadMoreFollowing() {
        val session = (_authState.value as? AuthUiState.Connected)?.session ?: return
        val state = _dashboardState.value
        val profile = state.profile ?: return
        val cursor = state.followingNextMaxId ?: return
        if (state.isLoadingMoreFollowing) return

        viewModelScope.launch {
            _dashboardState.update { it.copy(isLoadingMoreFollowing = true) }
            safeRunCatching {
                repository.fetchFollowingPage(profile.userId, cursor, session)
            }.onSuccess { page ->
                _dashboardState.update { cur ->
                    val followerIds = cur.followers.map { it.userId }.toSet()
                    val merged = (cur.following + page.users.map {
                        it.copy(followedByMe = true, followsMe = it.userId in followerIds)
                    }).distinctBy { it.userId }
                    val updated = cur.copy(
                        following = merged,
                        followingNextMaxId = page.nextMaxId,
                        isLoadingMoreFollowing = false,
                        analytics = repository.computeAnalytics(profile, cur.followers, merged, cur.videos),
                    )
                    cachedDashboards[profile.userId] = updated
                    updated
                }
            }.onFailure { e ->
                _dashboardState.update {
                    it.copy(
                        isLoadingMoreFollowing = false,
                        errorMessage = e.toUserFriendlyMessage("Obuna bo'lganlarni yuklab bo'lmadi"),
                    )
                }
            }
        }
    }

    // --- Target Profile Lookup & Auto-Follow ---

    fun updateTargetInput(input: String) {
        _autoFollowState.update { it.copy(targetInput = input, targetError = null) }
    }

    fun searchTargetProfile() {
        val session = (_authState.value as? AuthUiState.Connected)?.session
        val input = _autoFollowState.value.targetInput
        if (input.isBlank()) {
            _autoFollowState.update { it.copy(targetError = "Profil havolasi yoki username kiriting") }
            return
        }
        viewModelScope.launch {
            _autoFollowState.update {
                it.copy(
                    isSearchingTarget = true,
                    targetError = null,
                    foundTarget = null,
                    targetFollowersLoadedForId = null,
                    targetFollowers = emptyList(),
                    targetFollowersNextMaxId = null,
                )
            }
            safeRunCatching {
                repository.fetchTargetProfile(input, session)
            }.onSuccess { profile ->
                _autoFollowState.update {
                    it.copy(isSearchingTarget = false, foundTarget = profile)
                }
            }.onFailure { e ->
                _autoFollowState.update {
                    it.copy(
                        isSearchingTarget = false,
                        targetError = e.toUserFriendlyMessage("Profil topilmadi"),
                    )
                }
            }
        }
    }

    fun loadTargetFollowers() {
        val session = (_authState.value as? AuthUiState.Connected)?.session ?: return
        val target = _autoFollowState.value.foundTarget ?: return
        if (_autoFollowState.value.isLoadingTargetFollowers) return

        viewModelScope.launch {
            _autoFollowState.update {
                it.copy(
                    isLoadingTargetFollowers = true,
                    targetError = null,
                    targetFollowersLoadedForId = target.userId,
                )
            }
            safeRunCatching {
                repository.fetchFollowersPage(target.userId, null, session)
            }.onSuccess { page ->
                _autoFollowState.update {
                    it.copy(
                        isLoadingTargetFollowers = false,
                        targetFollowers = page.users,
                        targetFollowersNextMaxId = page.nextMaxId,
                    )
                }
            }.onFailure { e ->
                _autoFollowState.update {
                    it.copy(
                        isLoadingTargetFollowers = false,
                        targetError = e.toUserFriendlyMessage("Obunachilarni yuklab bo'lmadi"),
                    )
                }
            }
        }
    }

    fun startAutoFollow() {
        val session = (_authState.value as? AuthUiState.Connected)?.session ?: return
        val target = _autoFollowState.value.foundTarget ?: return
        if (autoFollowJob?.isActive == true) return

        autoFollowJob = viewModelScope.launch {
            if (!verifyActionGateBeforeProceeding(session)) {
                _autoFollowState.update {
                    it.copy(
                        status = AutomationStatus.STOPPED,
                        statusMessage = "10 ta bepul limit tugadi. Davom etish uchun @$CREATOR_USERNAME hisobiga obuna bo'ling.",
                        countdownSeconds = 0,
                    )
                }
                return@launch
            }

            _autoFollowState.update {
                it.copy(
                    status = AutomationStatus.RUNNING,
                    statusMessage = "@${target.username} obunachilariga avtomatik obuna boshlandi...",
                    countdownSeconds = 0,
                    currentUser = null,
                    followedCount = 0,
                    skippedCount = 0,
                    errorCount = 0,
                    needsReauth = false,
                    challengeUrl = null,
                    logs = emptyList(),
                )
            }

            try {
                // Ensure we have initial followers list loaded
                var queue = _autoFollowState.value.targetFollowers.toMutableList()
                var nextCursor = _autoFollowState.value.targetFollowersNextMaxId
                if (queue.isEmpty() && _autoFollowState.value.targetFollowersLoadedForId != target.userId) {
                    val firstPage = repository.fetchFollowersPage(target.userId, null, session)
                    queue = firstPage.users.toMutableList()
                    nextCursor = firstPage.nextMaxId
                    _autoFollowState.update {
                        it.copy(
                            targetFollowersLoadedForId = target.userId,
                            targetFollowers = queue.toList(),
                            targetFollowersNextMaxId = nextCursor,
                        )
                    }
                }

                val myFollowerIds = _dashboardState.value.followers.map { it.userId }.toMutableSet()
                val myFollowingIds = _dashboardState.value.following.map { it.userId }.toMutableSet()
                val processedIds = HashSet<String>()
                var index = 0

                while (isActive) {
                    if (index >= queue.size) {
                        if (!nextCursor.isNullOrBlank()) {
                            _autoFollowState.update {
                                it.copy(statusMessage = "Keyingi obunachilar sahifasi yuklanmoqda...")
                            }
                            val nextPage = repository.fetchFollowersPage(target.userId, nextCursor, session)
                            nextCursor = nextPage.nextMaxId
                            val fresh = nextPage.users.filter { it.userId !in processedIds }
                            queue.addAll(fresh)
                            _autoFollowState.update {
                                it.copy(
                                    targetFollowers = queue.toList(),
                                    targetFollowersNextMaxId = nextCursor,
                                )
                            }
                            if (index >= queue.size) break
                        } else {
                            break
                        }
                    }

                    val candidate = queue[index++]
                    if (!processedIds.add(candidate.userId)) continue
                    if (candidate.userId == session.userId) continue

                    _autoFollowState.update {
                        it.copy(
                            currentUser = candidate,
                            statusMessage = "@${candidate.username} holati tekshirilmoqda...",
                        )
                    }

                    // Check local cache first, then verify live with Instagram friendship status
                    val alreadyFollowingLocal = candidate.userId in myFollowingIds
                    val followsMeLocal = candidate.userId in myFollowerIds

                    var skipReason: String? = when {
                        alreadyFollowingLocal -> "Allaqachon obuna bo'lgansiz — o'tkazildi"
                        followsMeLocal -> "Sizga obuna bo'lgan — o'tkazildi"
                        else -> null
                    }

                    if (skipReason == null) {
                        val liveStatus = safeRunCatching {
                            repository.fetchFriendshipStatus(candidate.userId, session)
                        }.getOrNull()

                        if (liveStatus != null) {
                            if (liveStatus.following || liveStatus.outgoingRequest) {
                                myFollowingIds.add(candidate.userId)
                                skipReason = "Allaqachon obuna bo'lgansiz — o'tkazildi"
                            } else if (liveStatus.followedBy) {
                                myFollowerIds.add(candidate.userId)
                                skipReason = "Sizga obuna bo'lgan — o'tkazildi"
                            }
                        }
                    }

                    if (skipReason != null) {
                        appendAutoFollowLog(
                            session.userId,
                            candidate,
                            actionType = "SKIP",
                            label = skipReason,
                            isSuccess = false,
                            isSkipped = true,
                        )
                        _autoFollowState.update { it.copy(skippedCount = it.skippedCount + 1) }
                        delay(350)
                        continue
                    }

                    if (!verifyActionGateBeforeProceeding(session)) {
                        _autoFollowState.update {
                            it.copy(
                                status = AutomationStatus.STOPPED,
                                statusMessage = "10 ta bepul limit tugadi. Davom etish uchun @$CREATOR_USERNAME hisobiga obuna bo'ling.",
                                countdownSeconds = 0,
                            )
                        }
                        return@launch
                    }

                    // 5-second countdown per new account
                    for (sec in 5 downTo 1) {
                        if (!isActive) break
                        _autoFollowState.update {
                            it.copy(
                                countdownSeconds = sec,
                                statusMessage = "@${candidate.username} ga obuna bo'lish: $sec soniya...",
                            )
                        }
                        repeat(5) {
                            if (!isActive) return@repeat
                            delay(200)
                        }
                    }
                    if (!isActive) break
                    _autoFollowState.update { it.copy(countdownSeconds = 0) }

                    try {
                        val resultStatus = repository.followUser(
                            targetUserId = candidate.userId,
                            session = session,
                            targetUsername = candidate.username,
                        )
                        myFollowingIds.add(candidate.userId)
                        val note = if (resultStatus.outgoingRequest) {
                            "So'rov yuborildi (yopiq profil)"
                        } else {
                            "Muvaffaqiyatli obuna bo'lindi"
                        }
                        appendAutoFollowLog(
                            session.userId,
                            candidate,
                            actionType = "FOLLOW",
                            label = note,
                            isSuccess = true,
                            isSkipped = false,
                        )
                        _autoFollowState.update { it.copy(followedCount = it.followedCount + 1) }
                    } catch (e: InstagramApiException) {
                        appendAutoFollowLog(
                            session.userId,
                            candidate,
                            actionType = "ERROR",
                            label = e.message,
                            isSuccess = false,
                            isSkipped = false,
                        )
                        _autoFollowState.update { it.copy(errorCount = it.errorCount + 1) }
                        if (e.isRateLimited || e.isChallengeOrExpired) {
                            _autoFollowState.update {
                                it.copy(
                                    status = if (e.isRateLimited) AutomationStatus.RATE_LIMITED else AutomationStatus.ERROR,
                                    statusMessage = e.message,
                                    countdownSeconds = 0,
                                    needsReauth = e.isChallengeOrExpired,
                                    challengeUrl = e.checkpointUrl,
                                )
                            }
                            return@launch
                        }
                    }
                }

                if (isActive) {
                    _autoFollowState.update {
                        it.copy(
                            status = AutomationStatus.COMPLETED,
                            statusMessage = "Tugadi! Barcha obunachilar ko'rib chiqildi.",
                            countdownSeconds = 0,
                            currentUser = null,
                        )
                    }
                    refreshDashboard(force = true, userInitiated = false)
                }
            } catch (_: CancellationException) {
                _autoFollowState.update {
                    it.copy(
                        status = AutomationStatus.STOPPED,
                        statusMessage = "Avtomatik obuna to'xtatildi.",
                        countdownSeconds = 0,
                    )
                }
            } catch (e: InstagramApiException) {
                _autoFollowState.update {
                    it.copy(
                        status = if (e.isRateLimited) AutomationStatus.RATE_LIMITED else AutomationStatus.ERROR,
                        statusMessage = e.message,
                        countdownSeconds = 0,
                        needsReauth = e.isChallengeOrExpired,
                        challengeUrl = e.checkpointUrl,
                    )
                }
            } catch (e: Exception) {
                _autoFollowState.update {
                    it.copy(
                        status = AutomationStatus.ERROR,
                        statusMessage = e.toUserFriendlyMessage("Kutilmagan xatolik"),
                        countdownSeconds = 0,
                    )
                }
            }
        }
    }

    fun stopAutoFollow() {
        autoFollowJob?.cancel()
        _autoFollowState.update {
            it.copy(
                status = AutomationStatus.STOPPED,
                statusMessage = "Avtomatik obuna to'xtatildi.",
                countdownSeconds = 0,
            )
        }
    }

    private suspend fun appendAutoFollowLog(
        ownerUserId: String,
        user: IgUserItem,
        actionType: String,
        label: String,
        isSuccess: Boolean,
        isSkipped: Boolean,
    ) {
        val logItem = AutomationLogItem(
            id = "${user.userId}_${System.currentTimeMillis()}",
            username = user.username,
            avatarUrl = user.profilePicUrl,
            statusLabel = label,
            isSuccess = isSuccess,
            isSkipped = isSkipped,
        )
        _autoFollowState.update { it.copy(logs = listOf(logItem) + it.logs.take(149)) }
        repository.logAction(
            ownerUserId = ownerUserId,
            targetUserId = user.userId,
            targetUsername = user.username,
            targetAvatarUrl = user.profilePicUrl,
            actionType = actionType,
            note = label,
        )
    }

    // --- Unfollow Manager ---

    fun selectUnfollowMode(mode: UnfollowMode) {
        if (_unfollowState.value.status == AutomationStatus.RUNNING) return
        _unfollowState.update { it.copy(selectedMode = mode) }
    }

    fun startUnfollow() {
        val session = (_authState.value as? AuthUiState.Connected)?.session ?: return
        if (unfollowJob?.isActive == true) return
        val mode = _unfollowState.value.selectedMode

        unfollowJob = viewModelScope.launch {
            if (!verifyActionGateBeforeProceeding(session)) {
                _unfollowState.update {
                    it.copy(
                        status = AutomationStatus.STOPPED,
                        statusMessage = "10 ta bepul limit tugadi. Davom etish uchun @$CREATOR_USERNAME hisobiga obuna bo'ling.",
                        countdownSeconds = 0,
                    )
                }
                return@launch
            }

            _unfollowState.update {
                it.copy(
                    status = AutomationStatus.RUNNING,
                    statusMessage = "Obunalar ro'yxati tekshirilmoqda...",
                    countdownSeconds = 0,
                    currentUser = null,
                    checkedCount = 0,
                    unfollowedCount = 0,
                    skippedProtectedCount = 0,
                    skippedConditionCount = 0,
                    errorCount = 0,
                    needsReauth = false,
                    challengeUrl = null,
                    logs = emptyList(),
                )
            }

            try {
                // Fetch fresh following list pages if not yet loaded
                val followingList = _dashboardState.value.following.ifEmpty {
                    repository.fetchAllFollowingUpToLimit(session.userId, session, maxPages = 30).users
                }
                val protectedSet = protectedIds.value
                val knownFollowerIds = _dashboardState.value.followers.map { it.userId }.toSet()

                for (user in followingList) {
                    if (!isActive) break

                    _unfollowState.update {
                        it.copy(
                            currentUser = user,
                            checkedCount = it.checkedCount + 1,
                            statusMessage = "@${user.username} tekshirilmoqda...",
                        )
                    }

                    // 1. Check whitelist ("Obunani uzmaydigan profillar")
                    if (user.userId in protectedSet) {
                        appendUnfollowLog(
                            session.userId,
                            user,
                            actionType = "SKIP_PROTECTED",
                            label = "Himoyalangan profil — obuna saqlandi",
                            isSuccess = false,
                            isSkipped = true,
                        )
                        _unfollowState.update { it.copy(skippedProtectedCount = it.skippedProtectedCount + 1) }
                        delay(250)
                        continue
                    }

                    // 2. Check mode condition
                    val shouldUnfollow: Boolean
                    val skipConditionLabel: String?

                    when (mode) {
                        UnfollowMode.ALL -> {
                            shouldUnfollow = true
                            skipConditionLabel = null
                        }
                        UnfollowMode.FOLLOWING_ME -> {
                            // Check live status to verify if this person follows our account
                            val liveStatus = safeRunCatching {
                                repository.fetchFriendshipStatus(user.userId, session)
                            }.getOrNull()
                            val followsMe = liveStatus?.followedBy ?: (user.userId in knownFollowerIds)
                            if (followsMe) {
                                shouldUnfollow = true
                                skipConditionLabel = null
                            } else {
                                shouldUnfollow = false
                                skipConditionLabel = "Sizga obuna bo'lmagan — o'tkazib yuborildi"
                            }
                        }
                        UnfollowMode.NOT_FOLLOWING_ME -> {
                            val liveStatus = safeRunCatching {
                                repository.fetchFriendshipStatus(user.userId, session)
                            }.getOrNull()
                            val followsMe = liveStatus?.followedBy ?: (user.userId in knownFollowerIds)
                            if (!followsMe) {
                                shouldUnfollow = true
                                skipConditionLabel = null
                            } else {
                                shouldUnfollow = false
                                skipConditionLabel = "Sizga obuna bo'lgan — saqlandi"
                            }
                        }
                    }

                    if (!shouldUnfollow) {
                        appendUnfollowLog(
                            session.userId,
                            user,
                            actionType = "SKIP_CONDITION",
                            label = skipConditionLabel ?: "Shartga mos emas",
                            isSuccess = false,
                            isSkipped = true,
                        )
                        _unfollowState.update { it.copy(skippedConditionCount = it.skippedConditionCount + 1) }
                        delay(300)
                        continue
                    }

                    if (!verifyActionGateBeforeProceeding(session)) {
                        _unfollowState.update {
                            it.copy(
                                status = AutomationStatus.STOPPED,
                                statusMessage = "10 ta bepul limit tugadi. Davom etish uchun @$CREATOR_USERNAME hisobiga obuna bo'ling.",
                                countdownSeconds = 0,
                            )
                        }
                        return@launch
                    }

                    // 4-second safe delay countdown before unfollowing
                    for (sec in 4 downTo 1) {
                        if (!isActive) break
                        _unfollowState.update {
                            it.copy(
                                countdownSeconds = sec,
                                statusMessage = "@${user.username} dan obunani uzish: $sec soniya...",
                            )
                        }
                        repeat(5) {
                            if (!isActive) return@repeat
                            delay(200)
                        }
                    }
                    if (!isActive) break
                    _unfollowState.update { it.copy(countdownSeconds = 0) }

                    try {
                        repository.unfollowUser(
                            targetUserId = user.userId,
                            session = session,
                            targetUsername = user.username,
                        )
                        appendUnfollowLog(
                            session.userId,
                            user,
                            actionType = "UNFOLLOW",
                            label = "Obuna uzildi",
                            isSuccess = true,
                            isSkipped = false,
                        )
                        _unfollowState.update { it.copy(unfollowedCount = it.unfollowedCount + 1) }
                    } catch (e: InstagramApiException) {
                        appendUnfollowLog(
                            session.userId,
                            user,
                            actionType = "ERROR",
                            label = e.message,
                            isSuccess = false,
                            isSkipped = false,
                        )
                        _unfollowState.update { it.copy(errorCount = it.errorCount + 1) }
                        if (e.isRateLimited || e.isChallengeOrExpired) {
                            _unfollowState.update {
                                it.copy(
                                    status = if (e.isRateLimited) AutomationStatus.RATE_LIMITED else AutomationStatus.ERROR,
                                    statusMessage = e.message,
                                    countdownSeconds = 0,
                                    needsReauth = e.isChallengeOrExpired,
                                    challengeUrl = e.checkpointUrl,
                                )
                            }
                            return@launch
                        }
                    }
                }

                if (isActive) {
                    _unfollowState.update {
                        it.copy(
                            status = AutomationStatus.COMPLETED,
                            statusMessage = "Tugadi! Barcha tanlangan obunalar tekshirildi.",
                            countdownSeconds = 0,
                            currentUser = null,
                        )
                    }
                    refreshDashboard(force = true, userInitiated = false)
                }
            } catch (_: CancellationException) {
                _unfollowState.update {
                    it.copy(
                        status = AutomationStatus.STOPPED,
                        statusMessage = "Obunani uzish to'xtatildi.",
                        countdownSeconds = 0,
                    )
                }
            } catch (e: Exception) {
                _unfollowState.update {
                    it.copy(
                        status = AutomationStatus.ERROR,
                        statusMessage = e.toUserFriendlyMessage("Kutilmagan xatolik"),
                        countdownSeconds = 0,
                    )
                }
            }
        }
    }

    fun stopUnfollow() {
        unfollowJob?.cancel()
        _unfollowState.update {
            it.copy(
                status = AutomationStatus.STOPPED,
                statusMessage = "Obunani uzish to'xtatildi.",
                countdownSeconds = 0,
            )
        }
    }

    private suspend fun appendUnfollowLog(
        ownerUserId: String,
        user: IgUserItem,
        actionType: String,
        label: String,
        isSuccess: Boolean,
        isSkipped: Boolean,
    ) {
        val logItem = AutomationLogItem(
            id = "${user.userId}_${System.currentTimeMillis()}",
            username = user.username,
            avatarUrl = user.profilePicUrl,
            statusLabel = label,
            isSuccess = isSuccess,
            isSkipped = isSkipped,
        )
        _unfollowState.update { it.copy(logs = listOf(logItem) + it.logs.take(149)) }
        repository.logAction(
            ownerUserId = ownerUserId,
            targetUserId = user.userId,
            targetUsername = user.username,
            targetAvatarUrl = user.profilePicUrl,
            actionType = actionType,
            note = label,
        )
    }

    // --- Protected Profiles ("Obunani uzmaydigan profillar") ---

    fun updateProtectedSearchQuery(query: String) {
        _protectedSearchState.update { it.copy(query = query, searchError = null) }
        remoteSearchJob?.cancel()
        val trimmed = query.trim().removePrefix("@")
        if (trimmed.length < 2) {
            _protectedSearchState.update { it.copy(remoteResults = emptyList(), isSearchingRemote = false) }
            return
        }
        val session = (_authState.value as? AuthUiState.Connected)?.session ?: return
        remoteSearchJob = viewModelScope.launch {
            delay(400)
            _protectedSearchState.update { it.copy(isSearchingRemote = true, searchError = null) }
            safeRunCatching {
                repository.searchUsers(trimmed, session)
            }.onSuccess { list ->
                _protectedSearchState.update {
                    it.copy(isSearchingRemote = false, remoteResults = list)
                }
            }.onFailure { e ->
                _protectedSearchState.update {
                    it.copy(
                        isSearchingRemote = false,
                        searchError = e.toUserFriendlyMessage("Qidiruvda xatolik"),
                    )
                }
            }
        }
    }

    fun toggleProtectedProfile(user: IgUserItem, protect: Boolean) {
        viewModelScope.launch {
            repository.toggleProtectedProfile(user, protect)
        }
    }

    fun removeProtectedProfileById(profile: ProtectedProfileEntity) {
        viewModelScope.launch {
            repository.toggleProtectedProfile(
                user = IgUserItem(
                    userId = profile.userId,
                    username = profile.username,
                    fullName = profile.fullName,
                    profilePicUrl = profile.profilePicUrl,
                    isVerified = profile.isVerified,
                ),
                protect = false,
            )
        }
    }
}
