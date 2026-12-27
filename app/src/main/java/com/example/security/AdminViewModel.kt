package com.example.security

import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.AppError
import com.example.data.PreferencesRepository
import com.example.model.AppLanguage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class AdminUserFilter {
    ALL,
    PENDING,
    APPROVED,
    SUSPENDED,
    BANNED
}

@Immutable
data class AdminUiState(
    val isLoading: Boolean = false,
    val isVerifiedAdmin: Boolean = false,
    val isAdminEmailConfigured: Boolean = AdminAccessConfig.configuredAdminEmail() != null,
    val signedInUser: AuthenticatedUserInfo? = null,
    val ownAccount: UserAccountRecord? = null,
    val users: List<UserAccountRecord> = emptyList(),
    val selectedFilter: AdminUserFilter = AdminUserFilter.ALL,
    val searchQuery: String = "",
    val busyUid: String? = null,
    val bannerMessage: String? = null,
    val errorMessage: String? = null,
    val isRecordDeleted: Boolean = false
) {
    val pendingCount: Int
        get() = users.count { it.status == AccountApprovalStatus.PENDING }

    val approvedCount: Int
        get() = users.count { it.status == AccountApprovalStatus.APPROVED }

    val suspendedCount: Int
        get() = users.count { it.status == AccountApprovalStatus.SUSPENDED }

    val bannedCount: Int
        get() = users.count {
            it.status == AccountApprovalStatus.BANNED || it.status == AccountApprovalStatus.REJECTED
        }

    val filteredUsers: List<UserAccountRecord>
        get() {
            val q = searchQuery.trim().lowercase()
            return users
                .filter { record ->
                    when (selectedFilter) {
                        AdminUserFilter.ALL -> true
                        AdminUserFilter.PENDING -> record.status == AccountApprovalStatus.PENDING
                        AdminUserFilter.APPROVED -> record.status == AccountApprovalStatus.APPROVED
                        AdminUserFilter.SUSPENDED -> record.status == AccountApprovalStatus.SUSPENDED
                        AdminUserFilter.BANNED ->
                            record.status == AccountApprovalStatus.BANNED ||
                                record.status == AccountApprovalStatus.REJECTED
                    }
                }
                .filter { record ->
                    if (q.isEmpty()) {
                        true
                    } else {
                        record.emailLower.contains(q) ||
                            record.displayName.lowercase().contains(q) ||
                            record.statusNote.lowercase().contains(q)
                    }
                }
                .sortedWith(
                    compareBy<UserAccountRecord>(
                        { if (it.status == AccountApprovalStatus.PENDING) 0 else if (it.role == AccountRole.ADMIN) 2 else 1 },
                        { -it.createdAtEpochMs }
                    )
                )
        }
}

class AdminViewModel(
    private val repository: AdminRepository,
    private val isArabicUi: suspend () -> Boolean = { false }
) : ViewModel() {

    private val _uiState = MutableStateFlow(AdminUiState())
    val uiState: StateFlow<AdminUiState> = _uiState.asStateFlow()

    private var ownAccountJob: Job? = null
    private var directoryJob: Job? = null
    private var syncJob: Job? = null
    private var activeUid: String? = null
    private var hasSyncedOnceForUid: Boolean = false

    fun onAuthUserChanged(user: AuthenticatedUserInfo?) {
        if (user == null || user.uid.isBlank() || !user.emailVerified) {
            detachCloudListeners()
            activeUid = null
            hasSyncedOnceForUid = false
            _uiState.value = AdminUiState(
                isLoading = false,
                isVerifiedAdmin = false,
                isAdminEmailConfigured = AdminAccessConfig.configuredAdminEmail() != null,
                signedInUser = user
            )
            return
        }

        if (activeUid == user.uid && ownAccountJob?.isActive == true) {
            _uiState.update { it.copy(signedInUser = user) }
            return
        }

        detachCloudListeners()
        activeUid = user.uid
        hasSyncedOnceForUid = false
        _uiState.value = AdminUiState(
            isLoading = true,
            isVerifiedAdmin = false,
            isAdminEmailConfigured = AdminAccessConfig.configuredAdminEmail() != null,
            signedInUser = user
        )

        syncJob = viewModelScope.launch {
            val isServerAdmin = repository.isServerVerifiedAdmin(user.uid)
            val syncResult = repository.syncSignedInUser(user)
            hasSyncedOnceForUid = true
            syncResult
                .onSuccess { record ->
                    _uiState.update { state ->
                        state.copy(
                            isLoading = false,
                            isVerifiedAdmin = isServerAdmin,
                            ownAccount = record,
                            isRecordDeleted = false,
                            errorMessage = if (!isServerAdmin && record.role == AccountRole.ADMIN) {
                                if (isArabicUi()) "الحساب يحمل ADMIN لكن تعذر على التطبيق التحقق من مستند admins. افتح إعدادات Firebase Debug لتسجيل رمز App Check، ثم تحقق من قواعد Firestore والمشروع."
                                else "The account record says ADMIN, but the app could not verify /admins/{uid}. Register the Debug App Check token, then verify Firestore rules and Firebase project."
                            } else null
                        )
                    }
                }
                .onFailure { err ->
                    val message = errorText(err, isArabicUi(), "تعذر التحقق من اعتماد الحساب.", "Failed to verify account approval.")
                    _uiState.update { state ->
                        state.copy(
                            isLoading = false,
                            isVerifiedAdmin = isServerAdmin,
                            errorMessage = message
                        )
                    }
                }
            startOwnAccountObserver(user.uid)
            if (isServerAdmin) {
                startDirectoryObserver()
            }
        }
    }

    fun refreshStatus() {
        val current = _uiState.value.signedInUser ?: return
        activeUid = null
        onAuthUserChanged(current)
    }

    fun selectFilter(filter: AdminUserFilter) {
        _uiState.update { it.copy(selectedFilter = filter) }
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query.take(100)) }
    }

    fun clearBanner() {
        _uiState.update { it.copy(bannerMessage = null, errorMessage = null) }
    }

    fun moderateUser(
        record: UserAccountRecord,
        newStatus: AccountApprovalStatus,
        note: String,
        isArabic: Boolean
    ) {
        val state = _uiState.value
        val admin = state.signedInUser
        if (!state.isVerifiedAdmin || admin == null) return
        if (record.uid == admin.uid || record.role == AccountRole.ADMIN) return

        viewModelScope.launch {
            _uiState.update { it.copy(busyUid = record.uid, errorMessage = null, bannerMessage = null) }
            val result = repository.updateUserStatus(
                targetUid = record.uid,
                newStatus = newStatus,
                note = note,
                adminEmail = admin.email
            )
            result
                .onSuccess {
                    val label = statusLabel(newStatus, isArabic)
                    val msg = if (isArabic) {
                        "تم تحديث حالة ${record.email} إلى: $label"
                    } else {
                        "Updated ${record.email} to $label"
                    }
                    _uiState.update { it.copy(busyUid = null, bannerMessage = msg) }
                }
                .onFailure { err ->
                    val fallback = if (isArabic) "تعذر تحديث حالة الحساب." else "Could not update user status."
                    _uiState.update {
                        it.copy(
                            busyUid = null,
                            errorMessage = AppError.from(err).takeIf { e -> e != AppError.UNKNOWN }?.message(isArabic) ?: fallback
                        )
                    }
                }
        }
    }

    fun updateImagePlan(record: UserAccountRecord, plan: ImageSubscriptionPlan, isArabic: Boolean) {
        val state = _uiState.value
        val admin = state.signedInUser
        if (!state.isVerifiedAdmin || admin == null || record.uid == admin.uid || record.role == AccountRole.ADMIN) return
        viewModelScope.launch {
            _uiState.update { it.copy(busyUid = record.uid, errorMessage = null, bannerMessage = null) }
            repository.updateImagePlan(record.uid, plan)
                .onSuccess {
                    _uiState.update { it.copy(busyUid = null, bannerMessage = if (isArabic)
                        "تم تحديث خطة الصور إلى ${plan.name} (${plan.dailyLimit} يومياً) للمستخدم ${record.email}."
                        else "Image plan set to ${plan.name} (${plan.dailyLimit}/day) for ${record.email}.") }
                }
                .onFailure { err -> _uiState.update { it.copy(busyUid = null, errorMessage = errorText(err, isArabic, "تعذر تحديث خطة الصور.", "Could not update image plan.")) } }
        }
    }

    fun setImageGenerationEnabled(record: UserAccountRecord, enabled: Boolean, isArabic: Boolean) {
        val state = _uiState.value
        val admin = state.signedInUser
        if (!state.isVerifiedAdmin || admin == null || record.uid == admin.uid || record.role == AccountRole.ADMIN) return
        viewModelScope.launch {
            _uiState.update { it.copy(busyUid = record.uid, errorMessage = null, bannerMessage = null) }
            repository.setImageGenerationEnabled(record.uid, enabled)
                .onSuccess { _uiState.update { it.copy(busyUid = null, bannerMessage = if (isArabic) "تم ${if (enabled) "تفعيل" else "إيقاف"} توليد الصور لهذا المستخدم." else "Image generation ${if (enabled) "enabled" else "disabled"} for this user.") } }
                .onFailure { err -> _uiState.update { it.copy(busyUid = null, errorMessage = errorText(err, isArabic, "تعذر تغيير صلاحية الصور.", "Could not change image access.")) } }
        }
    }

    fun deleteUser(record: UserAccountRecord, isArabic: Boolean) {
        val state = _uiState.value
        val admin = state.signedInUser
        if (!state.isVerifiedAdmin || admin == null) return
        if (record.uid == admin.uid || record.role == AccountRole.ADMIN) return

        viewModelScope.launch {
            _uiState.update { it.copy(busyUid = record.uid, errorMessage = null, bannerMessage = null) }
            val result = repository.deleteUserAccount(record.uid)
            result
                .onSuccess {
                    val msg = if (isArabic) {
                        "تم مسح سجل ${record.email} وإلغاء وصوله للتطبيق."
                    } else {
                        "Removed ${record.email} and revoked app access."
                    }
                    _uiState.update { it.copy(busyUid = null, bannerMessage = msg) }
                }
                .onFailure { err ->
                    val fallback = if (isArabic) "تعذر مسح سجل المستخدم." else "Could not remove user record."
                    _uiState.update {
                        it.copy(
                            busyUid = null,
                            errorMessage = AppError.from(err).takeIf { e -> e != AppError.UNKNOWN }?.message(isArabic) ?: fallback
                        )
                    }
                }
        }
    }

    private fun startOwnAccountObserver(uid: String) {
        ownAccountJob?.cancel()
        ownAccountJob = viewModelScope.launch {
            try {
                repository.observeOwnAccount(uid).collect { record ->
                    _uiState.update { state ->
                        if (record == null && hasSyncedOnceForUid && !state.isVerifiedAdmin) {
                            state.copy(
                                isLoading = false,
                                ownAccount = null,
                                isRecordDeleted = true
                            )
                        } else {
                            state.copy(
                                isLoading = false,
                                ownAccount = record ?: state.ownAccount,
                                isRecordDeleted = false
                            )
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val message = errorText(e, isArabicUi(), "انقطع الاتصال أثناء التحقق من حالة الحساب.", "Connection interrupted while checking account status.")
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = message
                    )
                }
            }
        }
    }

    private fun startDirectoryObserver() {
        directoryJob?.cancel()
        directoryJob = viewModelScope.launch {
            try {
                repository.observeAllAccounts().collect { list ->
                    _uiState.update { state ->
                        state.copy(
                            users = list,
                            errorMessage = null
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val message = errorText(e, isArabicUi(), "يتطلب دليل المشرف صلاحية مطابقة في قواعد Firestore.", "Admin directory requires matching Firestore rules authorization.")
                _uiState.update {
                    it.copy(
                        errorMessage = message
                    )
                }
            }
        }
    }

    private fun errorText(error: Throwable, isArabic: Boolean, fallbackAr: String, fallbackEn: String): String =
        AppError.from(error).takeIf { it != AppError.UNKNOWN }?.message(isArabic)
            ?: if (isArabic) fallbackAr else fallbackEn

    fun detachCloudListeners() {
        syncJob?.cancel()
        syncJob = null
        ownAccountJob?.cancel()
        ownAccountJob = null
        directoryJob?.cancel()
        directoryJob = null
    }

    override fun onCleared() {
        detachCloudListeners()
        super.onCleared()
    }

    private fun statusLabel(status: AccountApprovalStatus, isArabic: Boolean): String = when (status) {
        AccountApprovalStatus.PENDING -> if (isArabic) "قيد الانتظار" else "Pending"
        AccountApprovalStatus.APPROVED -> if (isArabic) "مقبول" else "Approved"
        AccountApprovalStatus.REJECTED -> if (isArabic) "مرفوض" else "Rejected"
        AccountApprovalStatus.SUSPENDED -> if (isArabic) "موقوف مؤقتاً" else "Suspended"
        AccountApprovalStatus.BANNED -> if (isArabic) "محظور" else "Banned"
    }

    companion object {
        fun factory(context: Context): ViewModelProvider.Factory {
            val appContext = context.applicationContext
            return object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    val preferences = PreferencesRepository(appContext)
                    return AdminViewModel(FirestoreAdminRepository(appContext)) {
                        runCatching { preferences.preferencesFlow.first().language == AppLanguage.ARABIC }
                            .getOrDefault(
                                PreferencesRepository.resolveDeviceDefaultLanguage(appContext) == AppLanguage.ARABIC
                            )
                    } as T
                }
            }
        }
    }
}
