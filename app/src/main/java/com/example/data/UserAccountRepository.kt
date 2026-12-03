package com.example.data

import android.content.Context
import com.example.R
import com.example.model.ADMIN_BOOTSTRAP_EMAIL
import com.example.model.AccountPlanTier
import com.example.model.AccountRole
import com.example.model.UserProfile
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class UserAccountRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing account data.")
    }

    fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank." }
        val path = "users/$userId"
        emitAll(
            db.collection("users").document(userId)
                .snapshots()
                .map { snapshot ->
                    if (!snapshot.exists()) {
                        null
                    } else {
                        snapshot.toObject(
                            UserProfile::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    fun observeAllUsersForAdmin(): Flow<List<UserProfile>> = flow {
        val uid = requireUserId()
        val path = "users"
        emitAll(
            db.collection("users")
                .limit(50)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        UserProfile::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.isAdminAccount }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun ensureUserProfile(
        user: FirebaseUser,
        preferredDisplayName: String? = null
    ): Result<Unit> {
        val uid = user.uid
        val userPath = "users/$uid"
        val adminPath = "admins/$uid"
        return try {
            val activeUid = requireUserId()
            check(activeUid == uid) { "Signed-in account changed during setup." }

            val isBootstrappedAdminEmail = user.email.equals(ADMIN_BOOTSTRAP_EMAIL, ignoreCase = true) &&
                user.isEmailVerified

            var hasAdminDoc = false
            try {
                hasAdminDoc = db.collection("admins").document(uid).get().await().exists()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                hasAdminDoc = false
            }

            if (isBootstrappedAdminEmail && !hasAdminDoc) {
                val adminPayload = mapOf(
                    "uid" to uid,
                    "email" to (user.email ?: ADMIN_BOOTSTRAP_EMAIL).take(160),
                    "label" to "Unlimited Admin",
                    "grantedBy" to ADMIN_BOOTSTRAP_EMAIL,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                db.collection("admins").document(uid).set(adminPayload).await()
                hasAdminDoc = true
            }

            val isAdmin = isBootstrappedAdminEmail || hasAdminDoc
            val userDocRef = db.collection("users").document(uid)
            val existingSnap = userDocRef.get().await()

            val cleanedPreferred = preferredDisplayName
                ?.trim()
                ?.takeIf { it.isNotEmpty() }
                ?.take(60)
            val resolvedName = (
                cleanedPreferred
                    ?: user.displayName?.trim()?.takeIf { it.isNotEmpty() }
                    ?: user.email?.substringBefore("@")?.takeIf { it.isNotBlank() }
                    ?: "Studio Creator"
                ).take(60)
            val resolvedEmail = user.email?.trim()?.takeIf { it.isNotEmpty() }?.take(160)

            if (!existingSnap.exists()) {
                val createPayload = mutableMapOf<String, Any?>(
                    "userId" to uid,
                    "displayName" to resolvedName,
                    "email" to resolvedEmail,
                    "role" to if (isAdmin) AccountRole.ADMIN.wireValue else AccountRole.USER.wireValue,
                    "planTier" to if (isAdmin) {
                        AccountPlanTier.ADMIN_UNLIMITED.wireValue
                    } else {
                        AccountPlanTier.FREE.wireValue
                    },
                    "unlimitedAccess" to isAdmin,
                    "registrationComplete" to true,
                    "editsCount" to 0L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null } as Map<String, Any>

                userDocRef.set(createPayload).await()
            } else {
                val existingRole = existingSnap.getString("role")
                val existingUnlimited = existingSnap.getBoolean("unlimitedAccess") ?: false
                val existingPlan = existingSnap.getString("planTier")

                val updates = mutableMapOf<String, Any>(
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (cleanedPreferred != null && cleanedPreferred != existingSnap.getString("displayName")) {
                    updates["displayName"] = cleanedPreferred
                }
                if (isAdmin && (existingRole != AccountRole.ADMIN.wireValue || !existingUnlimited)) {
                    updates["role"] = AccountRole.ADMIN.wireValue
                    updates["planTier"] = AccountPlanTier.ADMIN_UNLIMITED.wireValue
                    updates["unlimitedAccess"] = true
                } else if (!isAdmin && existingPlan == null) {
                    updates["planTier"] = AccountPlanTier.FREE.wireValue
                }

                if (updates.size > 1) {
                    userDocRef.update(updates).await()
                }
            }

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val path = if (e.message?.contains("admins") == true) adminPath else userPath
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updateDisplayName(userId: String, displayName: String): Result<Unit> {
        val cleanName = displayName.trim().take(60)
        if (cleanName.isEmpty()) {
            return Result.failure(IllegalArgumentException("Display name cannot be empty."))
        }
        val path = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in account mismatch." }
            db.collection("users").document(userId).update(
                mapOf(
                    "displayName" to cleanName,
                    "registrationComplete" to true,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updatePlanTier(userId: String, tier: AccountPlanTier, isAdmin: Boolean): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in account mismatch." }
            val safeTier = if (!isAdmin && tier == AccountPlanTier.ADMIN_UNLIMITED) {
                AccountPlanTier.PRO
            } else {
                tier
            }
            db.collection("users").document(userId).update(
                mapOf(
                    "planTier" to safeTier.wireValue,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun incrementEditsCount(userId: String): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in account mismatch." }
            db.collection("users").document(userId).update(
                mapOf(
                    "editsCount" to FieldValue.increment(1L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun grantUnlimitedAdminAccess(targetUid: String, targetEmail: String): Result<Unit> {
        val cleanUid = targetUid.trim()
        val cleanEmail = targetEmail.trim().take(160)
        if (cleanUid.isBlank() || cleanEmail.length < 3) {
            return Result.failure(IllegalArgumentException("Enter a valid user UID and email."))
        }
        val adminPath = "admins/$cleanUid"
        return try {
            val grantorUid = requireUserId()
            val grantorEmail = auth.currentUser?.email ?: grantorUid
            db.collection("admins").document(cleanUid).set(
                mapOf(
                    "uid" to cleanUid,
                    "email" to cleanEmail,
                    "label" to "Unlimited Admin",
                    "grantedBy" to grantorEmail.take(128),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            val targetUserDoc = db.collection("users").document(cleanUid).get().await()
            if (targetUserDoc.exists()) {
                db.collection("users").document(cleanUid).update(
                    mapOf(
                        "role" to AccountRole.ADMIN.wireValue,
                        "planTier" to AccountPlanTier.ADMIN_UNLIMITED.wireValue,
                        "unlimitedAccess" to true,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, adminPath)
            Result.failure(e)
        }
    }
}
