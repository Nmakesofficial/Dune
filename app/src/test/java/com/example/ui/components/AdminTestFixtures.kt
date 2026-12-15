package com.example.ui.components

import com.example.security.AccountApprovalStatus
import com.example.security.AccountRole
import com.example.security.AdminRepository
import com.example.security.AdminViewModel
import com.example.security.AuthenticatedUserInfo
import com.example.security.ImageSubscriptionPlan
import com.example.security.UserAccountRecord
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

internal val adminTestUser = AuthenticatedUserInfo(
    uid = "admin-uid",
    email = "admin@example.org",
    emailVerified = true,
    displayName = "Admin"
)

internal fun testRecord(
    uid: String,
    status: AccountApprovalStatus,
    role: AccountRole = AccountRole.USER
) = UserAccountRecord(
    uid = uid,
    email = "$uid@example.org",
    emailLower = "$uid@example.org",
    displayName = uid,
    status = status,
    role = role
)

internal class FakeAdminRepository(
    private val isAdmin: Boolean,
    private val own: UserAccountRecord,
    private val accounts: List<UserAccountRecord>
) : AdminRepository {
    override suspend fun isServerVerifiedAdmin(uid: String) = isAdmin
    override suspend fun syncSignedInUser(user: AuthenticatedUserInfo) = Result.success(own)
    override fun observeOwnAccount(uid: String): Flow<UserAccountRecord?> = flowOf(own)
    override fun observeAllAccounts(): Flow<List<UserAccountRecord>> = flowOf(accounts)
    override suspend fun updateUserStatus(
        targetUid: String,
        newStatus: AccountApprovalStatus,
        note: String,
        adminEmail: String
    ) = Result.success(Unit)
    override suspend fun updateImagePlan(targetUid: String, plan: ImageSubscriptionPlan) = Result.success(Unit)
    override suspend fun setImageGenerationEnabled(targetUid: String, enabled: Boolean) = Result.success(Unit)
    override suspend fun deleteUserAccount(targetUid: String) = Result.success(Unit)
}

/** AdminViewModel already signed in as admin (or as a plain user) with a pending and an approved account. */
internal fun fakeAdminViewModel(isAdmin: Boolean, pendingUid: String = "user-1"): AdminViewModel {
    val own = testRecord(adminTestUser.uid, AccountApprovalStatus.APPROVED, if (isAdmin) AccountRole.ADMIN else AccountRole.USER)
    val repository = FakeAdminRepository(
        isAdmin = isAdmin,
        own = own,
        accounts = listOf(own, testRecord(pendingUid, AccountApprovalStatus.PENDING))
    )
    return AdminViewModel(repository).also { it.onAuthUserChanged(adminTestUser) }
}
