package com.example.ui.viewmodel

import com.example.data.model.AdminStats
import com.example.data.model.CommentOrderMode
import com.example.data.model.FirebaseUserRecord
import com.example.data.model.IgMediaTarget
import com.example.data.model.IgProfile
import com.example.data.model.IgUserItem
import com.example.data.model.OrderExecutionStatus
import com.example.data.model.PooledIgAccount
import com.example.data.model.ServicePackage
import com.example.data.model.ServiceType

data class ServiceOrderUiState(
    val selectedServiceType: ServiceType? = null,
    val selectedPackage: ServicePackage? = null,
    val balanceError: String? = null,
    val targetInput: String = "",
    val isSearchingTarget: Boolean = false,
    val targetSearchMessage: String? = null,
    val foundMedia: IgMediaTarget? = null,
    val autoSearchProfiles: List<IgUserItem> = emptyList(),
    val selectedFollowTarget: IgProfile? = null,
    val commentMode: CommentOrderMode = CommentOrderMode.AUTO_EMOJI,
    val manualComments: List<String> = emptyList(),
    val executionStatus: OrderExecutionStatus = OrderExecutionStatus.IDLE,
    val statusMessage: String = "",
    val completedCount: Int = 0,
    val targetCount: Int = 0,
    val countdownSeconds: Int = 0,
    val isCancelling: Boolean = false,
    val canCancel: Boolean = false,
)

data class AdminUiState(
    val isLoading: Boolean = false,
    val stats: AdminStats = AdminStats(),
    val services: List<ServicePackage> = emptyList(),
    val users: List<FirebaseUserRecord> = emptyList(),
    val userSearchQuery: String = "",
    val pooledAccounts: List<PooledIgAccount> = emptyList(),
    val statusMessage: String? = null,
    val errorMessage: String? = null,
    val isSubmittingAction: Boolean = false,
)
