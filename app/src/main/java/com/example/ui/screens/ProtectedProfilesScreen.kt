package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.ProtectedProfileEntity
import com.example.data.model.IgUserItem
import com.example.ui.components.UserListRow
import com.example.ui.theme.MintContainer
import com.example.ui.theme.MintSuccess
import com.example.ui.viewmodel.ProtectedSearchUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProtectedProfilesScreen(
    searchState: ProtectedSearchUiState,
    followingList: List<IgUserItem>,
    protectedProfiles: List<ProtectedProfileEntity>,
    protectedIds: Set<String>,
    onSearchQueryChange: (String) -> Unit,
    onToggleProtect: (IgUserItem, Boolean) -> Unit,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)

    var showOnlySelected by rememberSaveable { mutableStateOf(false) }

    val displayUsers = remember(
        searchState.query,
        searchState.remoteResults,
        followingList,
        protectedProfiles,
        showOnlySelected,
    ) {
        if (showOnlySelected) {
            val q = searchState.query.trim().lowercase()
            protectedProfiles
                .filter { q.isBlank() || it.username.lowercase().contains(q) || it.fullName.lowercase().contains(q) }
                .map {
                    IgUserItem(
                        userId = it.userId,
                        username = it.username,
                        fullName = it.fullName,
                        profilePicUrl = it.profilePicUrl,
                        isVerified = it.isVerified,
                    )
                }
        } else {
            val q = searchState.query.trim().removePrefix("@").lowercase()
            val localMatches = if (q.isBlank()) {
                followingList
            } else {
                followingList.filter {
                    it.username.lowercase().contains(q) || it.fullName.lowercase().contains(q)
                }
            }
            val protectedAsUsers = protectedProfiles.map {
                IgUserItem(
                    userId = it.userId,
                    username = it.username,
                    fullName = it.fullName,
                    profilePicUrl = it.profilePicUrl,
                    isVerified = it.isVerified,
                )
            }
            val combined = if (q.isBlank()) {
                (protectedAsUsers + localMatches).distinctBy { it.userId }
            } else {
                (localMatches + searchState.remoteResults).distinctBy { it.userId }
            }
            combined
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Obunani uzmaydigan profillar",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = "${protectedProfiles.size} ta profil himoyalangan",
                            style = MaterialTheme.typography.labelSmall,
                            color = MintSuccess,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("protected_back_button")) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Orqaga",
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                ),
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(innerPadding),
        ) {
            OutlinedTextField(
                value = searchState.query,
                onValueChange = onSearchQueryChange,
                label = { Text("Profil username yozing") },
                placeholder = { Text("Qidiruv: username kiriting...") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchState.isSearchingRemote) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                        )
                    } else if (searchState.query.isNotEmpty()) {
                        IconButton(onClick = { onSearchQueryChange("") }) {
                            Icon(Icons.Filled.Close, contentDescription = "Tozalash")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp)
                    .testTag("protected_search_input"),
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(
                    selected = !showOnlySelected,
                    onClick = { showOnlySelected = false },
                    label = { Text("Barcha / Qidiruv") },
                )
                FilterChip(
                    selected = showOnlySelected,
                    onClick = { showOnlySelected = true },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.Shield,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                    },
                    label = { Text("Tanlanganlar (${protectedProfiles.size})") },
                )
            }

            if (displayUsers.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = if (showOnlySelected) {
                            "Hali hech qanday profilga pitichka qo'yilmagan."
                        } else {
                            "Username yozib qidiring va obunasini uzmaydigan profillarga pitichka qo'ying."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(displayUsers, key = { "prot_${it.userId}" }) { user ->
                        val isChecked = user.userId in protectedIds
                        UserListRow(
                            user = user,
                            badgeText = if (isChecked) "Obunani uzmaydi (himoyalangan)" else null,
                            badgeColor = MintContainer,
                            badgeTextColor = MintSuccess,
                            onClick = { onToggleProtect(user, !isChecked) },
                            trailingContent = {
                                Checkbox(
                                    checked = isChecked,
                                    onCheckedChange = { checked -> onToggleProtect(user, checked) },
                                    colors = CheckboxDefaults.colors(
                                        checkedColor = MintSuccess,
                                    ),
                                    modifier = Modifier.testTag("protect_checkbox_${user.username}"),
                                )
                            },
                        )
                    }
                }
            }
        }
    }
}
