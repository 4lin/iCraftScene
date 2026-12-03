package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

const val ADMIN_BOOTSTRAP_EMAIL = "x4linx@gmail.com"

enum class AccountRole(val wireValue: String) {
    USER("user"),
    ADMIN("admin");

    companion object {
        fun fromWire(raw: String?): AccountRole =
            entries.firstOrNull { it.wireValue == raw } ?: USER
    }
}

enum class AccountPlanTier(val wireValue: String, val label: String) {
    FREE("free", "Free Studio"),
    PRO("pro", "Pro Paid Plan"),
    ADMIN_UNLIMITED("admin_unlimited", "Admin Unlimited");

    companion object {
        fun fromWire(raw: String?): AccountPlanTier =
            entries.firstOrNull { it.wireValue == raw } ?: FREE
    }
}

enum class AdminPreviewOverride(val label: String) {
    UNLIMITED_ADMIN("Unlimited Admin"),
    PRO_MODE("Pro Mode Test"),
    FREE_LOCKED_PREVIEW("Free (Locked) Test")
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "Studio Creator",
    val email: String? = null,
    val role: String = AccountRole.USER.wireValue,
    val planTier: String = AccountPlanTier.FREE.wireValue,
    val unlimitedAccess: Boolean = false,
    val registrationComplete: Boolean = true,
    val editsCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val parsedRole: AccountRole
        get() = AccountRole.fromWire(role)

    val parsedPlanTier: AccountPlanTier
        get() = AccountPlanTier.fromWire(planTier)

    val isAdminAccount: Boolean
        get() = unlimitedAccess || parsedRole == AccountRole.ADMIN
}

@Keep
@IgnoreExtraProperties
data class AdminRecord(
    @DocumentId val id: String = "",
    val uid: String = "",
    val email: String = "",
    val label: String = "Unlimited Admin",
    val grantedBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

sealed interface AccountUiState {
    data object Loading : AccountUiState
    data class Ready(val profile: UserProfile) : AccountUiState
    data class Error(val message: String) : AccountUiState
}
