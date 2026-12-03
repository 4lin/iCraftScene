package com.example.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.UserAccountRepository
import com.example.model.AccountPlanTier
import com.example.model.AccountUiState
import com.example.model.AdminPreviewOverride
import com.example.model.UserProfile
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private const val TAG = "UserAccountVM"

class UserAccountViewModel(
    private val repository: UserAccountRepository,
    private val currentUserId: String,
    initialPendingDisplayName: String? = null
) : ViewModel() {

    val accountState: StateFlow<AccountUiState> = repository.observeUserProfile(currentUserId)
        .map<UserProfile?, AccountUiState> { profile ->
            if (profile != null) {
                AccountUiState.Ready(profile)
            } else {
                AccountUiState.Loading
            }
        }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing user profile", rootError)
            emit(AccountUiState.Error(rootError.message ?: "Failed to load account profile"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = AccountUiState.Loading
        )

    private val _adminPreviewOverride = MutableStateFlow(AdminPreviewOverride.UNLIMITED_ADMIN)
    val adminPreviewOverride: StateFlow<AdminPreviewOverride> = _adminPreviewOverride.asStateFlow()

    private val _adminUsers = MutableStateFlow<List<UserProfile>>(emptyList())
    val adminUsers: StateFlow<List<UserProfile>> = _adminUsers.asStateFlow()

    private val _accountFeedback = MutableStateFlow<String?>(null)
    val accountFeedback: StateFlow<String?> = _accountFeedback.asStateFlow()

    init {
        Firebase.auth.currentUser?.let { user ->
            if (user.uid == currentUserId) {
                bootstrapProfile(user, initialPendingDisplayName)
            }
        }
    }

    fun bootstrapProfile(user: FirebaseUser, preferredDisplayName: String? = null) {
        viewModelScope.launch {
            val result = repository.ensureUserProfile(user, preferredDisplayName)
            result.onFailure { err ->
                _accountFeedback.value = err.localizedMessage ?: "Could not sync account profile."
            }
        }
    }

    fun setAdminPreviewOverride(override: AdminPreviewOverride) {
        _adminPreviewOverride.value = override
    }

    fun updateDisplayName(name: String) {
        viewModelScope.launch {
            val res = repository.updateDisplayName(currentUserId, name)
            res.onSuccess {
                _accountFeedback.value = "Display name updated."
            }.onFailure { err ->
                _accountFeedback.value = err.localizedMessage ?: "Failed to update display name."
            }
        }
    }

    fun syncPlanTier(tier: AccountPlanTier, isAdmin: Boolean) {
        viewModelScope.launch {
            repository.updatePlanTier(currentUserId, tier, isAdmin)
        }
    }

    fun recordEditCompleted() {
        viewModelScope.launch {
            repository.incrementEditsCount(currentUserId)
        }
    }

    fun loadRegisteredUsersForAdmin() {
        val profile = (accountState.value as? AccountUiState.Ready)?.profile ?: return
        if (!profile.isAdminAccount) return
        viewModelScope.launch {
            repository.observeAllUsersForAdmin()
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    _accountFeedback.value = (firestoreError ?: error).localizedMessage
                        ?: "Could not load registered accounts."
                }
                .collect { users ->
                    _adminUsers.value = users
                }
        }
    }

    fun grantAdminAccess(targetUid: String, targetEmail: String) {
        viewModelScope.launch {
            val res = repository.grantUnlimitedAdminAccess(targetUid, targetEmail)
            res.onSuccess {
                _accountFeedback.value = "Granted Unlimited Admin access."
            }.onFailure { err ->
                _accountFeedback.value = err.localizedMessage ?: "Failed to grant admin access."
            }
        }
    }

    fun clearFeedback() {
        _accountFeedback.value = null
    }
}
