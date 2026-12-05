package com.example.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.UiState
import com.example.core.unwrapFirestoreError
import com.example.data.AccountInvite
import com.example.data.AccountStatus
import com.example.data.AdminVaultCredential
import com.example.data.AdminVaultVerifyResult
import com.example.data.AttendanceRecord
import com.example.data.AttendanceStatus
import com.example.data.AuditLogEntry
import com.example.data.EduSphereRepository
import com.example.data.HomeworkItem
import com.example.data.LostFoundCategory
import com.example.data.LostFoundItem
import com.example.data.LostFoundStatus
import com.example.data.LostFoundType
import com.example.data.NoticeCategory
import com.example.data.NoticePriority
import com.example.data.SchoolNotice
import com.example.data.SchoolSettings
import com.example.data.StudentProfile
import com.example.data.TeacherMessage
import com.example.data.UserAccount
import com.example.data.UserRole
import com.example.data.VerificationMethod
import com.example.security.RbacMiddleware
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class EduSphereTab {
    HOME,
    ATTENDANCE,
    LOST_FOUND,
    SCHOOL_HUB,
    ADMIN_CONSOLE,
    AI_TUTOR
}

@OptIn(ExperimentalCoroutinesApi::class)
class EduSphereViewModel(
    private val repository: EduSphereRepository,
    private val currentUserId: String,
    private val initialDisplayName: String,
    private val currentUserEmail: String
) : ViewModel() {

    private val _selectedTab = MutableStateFlow(EduSphereTab.HOME)
    val selectedTab: StateFlow<EduSphereTab> = _selectedTab.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _prefilledAiPrompt = MutableStateFlow<String?>(null)
    val prefilledAiPrompt: StateFlow<String?> = _prefilledAiPrompt.asStateFlow()

    // Super Admin Console Vault Lock, first-login rotation & brute-force lockout + 15-min timeout
    private val _isAdminUnlocked = MutableStateFlow(false)
    val isAdminUnlocked: StateFlow<Boolean> = _isAdminUnlocked.asStateFlow()

    private val _adminRotationRequired = MutableStateFlow(false)
    val adminRotationRequired: StateFlow<Boolean> = _adminRotationRequired.asStateFlow()

    private val _adminAuthError = MutableStateFlow<String?>(null)
    val adminAuthError: StateFlow<String?> = _adminAuthError.asStateFlow()

    private val _lastAdminActivityMs = MutableStateFlow(0L)
    private val _remainingAdminLockSeconds = MutableStateFlow(0L)
    val remainingAdminLockSeconds: StateFlow<Long> = _remainingAdminLockSeconds.asStateFlow()

    private val _vaultBruteForceRemainingSeconds = MutableStateFlow(0L)
    val vaultBruteForceRemainingSeconds: StateFlow<Long> = _vaultBruteForceRemainingSeconds.asStateFlow()

    private val _accountInitialized = MutableStateFlow(false)
    private val _initError = MutableStateFlow<String?>(null)
    private var hasAppliedInitialRoute = false
    private var legacyMigrationAttempted = false

    val accountState: StateFlow<UiState<UserAccount?>> = kotlinx.coroutines.flow.combine(
        _accountInitialized,
        _initError
    ) { ready, err -> ready to err }
        .flatMapLatest { (ready, err) ->
            when {
                err != null -> flowOf(UiState.Error(err))
                !ready -> flowOf(UiState.Loading)
                else -> repository.observeMyAccount(currentUserId)
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UiState.Loading)

    private val activeAccountFlow: Flow<UserAccount?> = _accountInitialized
        .flatMapLatest { ready ->
            if (!ready) flowOf(null)
            else repository.observeMyAccount(currentUserId).flatMapLatest { state ->
                flowOf((state as? UiState.Success)?.data)
            }
        }
        .distinctUntilChanged()

    val studentProfilesState: StateFlow<UiState<List<StudentProfile>>> = activeAccountFlow
        .flatMapLatest { acc ->
            if (acc == null || !acc.isActive) flowOf(UiState.Success(emptyList()))
            else repository.observeStudentProfiles(acc)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UiState.Loading)

    val managedUsersState: StateFlow<UiState<List<UserAccount>>> = activeAccountFlow
        .flatMapLatest { acc ->
            if (acc == null || !acc.isActive ||
                acc.parsedRole !in setOf(UserRole.SUPER_ADMIN, UserRole.PRINCIPAL)
            ) {
                flowOf(UiState.Success(emptyList()))
            } else {
                repository.observeManagedUsers(acc)
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UiState.Success(emptyList()))

    val attendanceState: StateFlow<UiState<List<AttendanceRecord>>> = activeAccountFlow
        .flatMapLatest { acc ->
            if (acc == null || !acc.isActive) flowOf(UiState.Success(emptyList()))
            else repository.observeAttendance(acc)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UiState.Loading)

    val lostFoundState: StateFlow<UiState<List<LostFoundItem>>> = activeAccountFlow
        .flatMapLatest { acc ->
            if (acc == null || !acc.isActive) flowOf(UiState.Success(emptyList()))
            else repository.observeLostFound(acc)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UiState.Loading)

    val noticesState: StateFlow<UiState<List<SchoolNotice>>> = activeAccountFlow
        .flatMapLatest { acc ->
            if (acc == null || !acc.isActive) flowOf(UiState.Success(emptyList()))
            else repository.observeNotices(acc)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UiState.Loading)

    val noticeAcksState: StateFlow<UiState<Map<String, Boolean>>> = activeAccountFlow
        .flatMapLatest { acc ->
            if (acc == null || !acc.isActive) flowOf(UiState.Success(emptyMap()))
            else repository.observeNoticeAcks(currentUserId)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UiState.Success(emptyMap()))

    val homeworkState: StateFlow<UiState<List<HomeworkItem>>> = activeAccountFlow
        .flatMapLatest { acc ->
            if (acc == null || !acc.isActive) flowOf(UiState.Success(emptyList()))
            else repository.observeHomework(acc)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UiState.Loading)

    val homeworkProgressState: StateFlow<UiState<Map<String, Boolean>>> = activeAccountFlow
        .flatMapLatest { acc ->
            if (acc == null || !acc.isActive) flowOf(UiState.Success(emptyMap()))
            else repository.observeHomeworkProgress(currentUserId)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UiState.Success(emptyMap()))

    val teacherMessagesState: StateFlow<UiState<List<TeacherMessage>>> = activeAccountFlow
        .flatMapLatest { acc ->
            if (acc == null || !acc.isActive || acc.parsedRole == UserRole.STUDENT) {
                flowOf(UiState.Success(emptyList()))
            } else {
                repository.observeTeacherMessages(acc)
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UiState.Success(emptyList()))

    val invitesState: StateFlow<UiState<List<AccountInvite>>> = activeAccountFlow
        .flatMapLatest { acc ->
            if (acc == null || !acc.isActive ||
                acc.parsedRole !in setOf(UserRole.SUPER_ADMIN, UserRole.PRINCIPAL, UserRole.TEACHER)
            ) {
                flowOf(UiState.Success(emptyList()))
            } else {
                repository.observeInvites(acc)
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UiState.Success(emptyList()))

    val auditLogsState: StateFlow<UiState<List<AuditLogEntry>>> = activeAccountFlow
        .flatMapLatest { acc ->
            if (acc == null || !acc.isActive ||
                acc.parsedRole !in setOf(UserRole.SUPER_ADMIN, UserRole.PRINCIPAL)
            ) {
                flowOf(UiState.Success(emptyList()))
            } else {
                repository.observeAuditLogs(acc)
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UiState.Success(emptyList()))

    val schoolSettingsState: StateFlow<UiState<SchoolSettings?>> = activeAccountFlow
        .flatMapLatest { acc ->
            if (acc == null || !acc.isActive) flowOf(UiState.Success(null))
            else repository.observeSchoolSettings(acc)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UiState.Success(null))

    val adminVaultCredentialState: StateFlow<AdminVaultCredential?> = activeAccountFlow
        .flatMapLatest { acc ->
            if (acc == null || !acc.isActive || acc.parsedRole != UserRole.SUPER_ADMIN) {
                flowOf(null)
            } else {
                repository.observeAdminVaultCredential(acc)
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val isAdminVaultConfigured: StateFlow<Boolean> = adminVaultCredentialState
        .map { it != null }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    init {
        initializeAccount()

        // Ensure permanent Super Admin opens Super Admin Console directly and heals stale cached docs
        viewModelScope.launch {
            activeAccountFlow.collect { acc ->
                if (acc != null && acc.parsedRole == UserRole.SUPER_ADMIN && acc.isActive && !hasAppliedInitialRoute) {
                    hasAppliedInitialRoute = true
                    _selectedTab.value = EduSphereTab.ADMIN_CONSOLE
                } else if (RbacMiddleware.isBootstrappedSuperAdminEmail(currentUserEmail) &&
                    acc != null &&
                    (acc.parsedRole != UserRole.SUPER_ADMIN || acc.parsedStatus != AccountStatus.ACTIVE)
                ) {
                    runCatching {
                        repository.ensureAccountInitialized(
                            userId = currentUserId,
                            displayName = initialDisplayName,
                            email = currentUserEmail
                        )
                    }
                }
            }
        }

        // Run idempotent Lost & Found legacy status migration when active data arrives
        viewModelScope.launch {
            lostFoundState.collect { state ->
                if (!legacyMigrationAttempted && state is UiState.Success) {
                    val acc = currentAccount()
                    if (acc != null && state.data.any { it.status == LostFoundStatus.OPEN.name }) {
                        legacyMigrationAttempted = true
                        repository.migrateLegacyLostFoundStatuses(currentUserId, acc, state.data)
                    }
                }
            }
        }

        // Track Super Admin Console 15-min inactivity lock + 5-min brute-force lockout countdown
        viewModelScope.launch {
            while (true) {
                delay(1000L)
                val now = System.currentTimeMillis()
                val lockedUntil = adminVaultCredentialState.value?.lockedUntilMs ?: 0L
                _vaultBruteForceRemainingSeconds.value = if (lockedUntil > now) {
                    ((lockedUntil - now) / 1000L).coerceAtLeast(0L)
                } else {
                    0L
                }

                if (_isAdminUnlocked.value) {
                    val elapsed = now - _lastAdminActivityMs.value
                    val remaining = ((RbacMiddleware.ADMIN_SESSION_TIMEOUT_MS - elapsed) / 1000L).coerceAtLeast(0L)
                    _remainingAdminLockSeconds.value = remaining
                    if (elapsed >= RbacMiddleware.ADMIN_SESSION_TIMEOUT_MS) {
                        _isAdminUnlocked.value = false
                        _statusBanner.value = "Super Admin Console locked after 15 minutes of inactivity."
                    }
                } else {
                    _remainingAdminLockSeconds.value = 0L
                }
            }
        }
    }

    private fun initializeAccount() {
        viewModelScope.launch {
            _initError.value = null
            _accountInitialized.value = false
            runCatching {
                repository.ensureAccountInitialized(
                    userId = currentUserId,
                    displayName = initialDisplayName,
                    email = currentUserEmail
                )
            }.onSuccess { account ->
                if (account.parsedRole == UserRole.SUPER_ADMIN && account.isActive && !hasAppliedInitialRoute) {
                    hasAppliedInitialRoute = true
                    _selectedTab.value = EduSphereTab.ADMIN_CONSOLE
                }
                _accountInitialized.value = true
            }.onFailure { err ->
                val message = unwrapFirestoreError(err).localizedMessage ?: "Failed to verify account access."
                _initError.value = message
                _statusBanner.value = message
            }
        }
    }

    fun retryAccountInit() {
        initializeAccount()
    }

    private fun currentAccount(): UserAccount? =
        (accountState.value as? UiState.Success)?.data

    private fun currentAllowTeacherDelegationPolicy(): Boolean =
        (schoolSettingsState.value as? UiState.Success)?.data?.allowTeacherDelegationPolicy ?: true

    fun selectTab(tab: EduSphereTab) {
        val acc = currentAccount()
        val role = acc?.parsedRole
        if (tab == EduSphereTab.ADMIN_CONSOLE &&
            role !in setOf(UserRole.SUPER_ADMIN, UserRole.PRINCIPAL)
        ) {
            _statusBanner.value = "Access denied: Principal or Super Admin privileges required."
            return
        }
        if (tab == EduSphereTab.ATTENDANCE && role == UserRole.PARENT) {
            _selectedTab.value = EduSphereTab.HOME
            return
        }
        _selectedTab.value = tab
        if (tab == EduSphereTab.ADMIN_CONSOLE && _isAdminUnlocked.value) {
            touchAdminSession()
        }
    }

    fun clearStatusBanner() {
        _statusBanner.value = null
    }

    fun clearAdminAuthError() {
        _adminAuthError.value = null
    }

    fun touchAdminSession() {
        if (_isAdminUnlocked.value) {
            _lastAdminActivityMs.value = System.currentTimeMillis()
        }
    }

    fun lockAdminVault() {
        _isAdminUnlocked.value = false
        _adminRotationRequired.value = false
        _lastAdminActivityMs.value = 0L
        _remainingAdminLockSeconds.value = 0L
    }

    fun setupAdminVault(password: String) {
        executeGuarded("Super Admin Vault password saved & unlocked.") {
            repository.setupAdminVaultPassword(currentUserId, currentAccount(), password)
            _isAdminUnlocked.value = true
            _adminRotationRequired.value = false
            _lastAdminActivityMs.value = System.currentTimeMillis()
            _adminAuthError.value = null
        }
    }

    fun rotateAdminVaultPassword(currentPassword: String, newPassword: String) {
        executeGuarded("Super Admin Vault password rotated & console unlocked.") {
            repository.rotateAdminVaultPassword(currentUserId, currentAccount(), currentPassword, newPassword)
            _adminRotationRequired.value = false
            _isAdminUnlocked.value = true
            _lastAdminActivityMs.value = System.currentTimeMillis()
            _adminAuthError.value = null
        }
    }

    fun unlockAdminVault(password: String) {
        viewModelScope.launch {
            _isBusy.value = true
            _adminAuthError.value = null
            try {
                when (val result = repository.verifyAdminVaultPassword(currentUserId, currentAccount(), password)) {
                    is AdminVaultVerifyResult.Unlocked -> {
                        _adminRotationRequired.value = false
                        _isAdminUnlocked.value = true
                        _lastAdminActivityMs.value = System.currentTimeMillis()
                        _statusBanner.value = "Super Admin Console unlocked (15-min inactivity timer active)."
                    }
                    is AdminVaultVerifyResult.RotationRequired -> {
                        _adminRotationRequired.value = true
                        _isAdminUnlocked.value = false
                        _statusBanner.value = "Password rotation required before accessing Super Admin Console."
                    }
                    is AdminVaultVerifyResult.Failed -> {
                        _adminAuthError.value = if (result.lockedUntilMs > System.currentTimeMillis()) {
                            "Too many failed attempts. Super Admin Vault locked for 5 minutes."
                        } else {
                            "Incorrect Super Admin Vault password (${result.remainingAttempts} attempt(s) remaining before lockout)."
                        }
                    }
                }
            } catch (e: Exception) {
                _adminAuthError.value = unwrapFirestoreError(e).localizedMessage ?: "Admin authentication failed."
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun openAiTutorWithPrompt(prompt: String) {
        _prefilledAiPrompt.value = prompt
        _selectedTab.value = EduSphereTab.AI_TUTOR
    }

    fun consumePrefilledAiPrompt(): String? {
        val value = _prefilledAiPrompt.value
        _prefilledAiPrompt.value = null
        return value
    }

    fun updateOwnName(fullName: String) {
        executeGuarded("Display name updated.") {
            repository.updateOwnName(currentUserId, currentAccount(), fullName)
        }
    }

    fun registerStudentWithFiveFaces(
        fullName: String,
        rollNumber: String,
        gradeClass: String,
        section: String,
        parentName: String,
        parentEmail: String,
        parentPhone: String,
        studentLoginEmail: String,
        faceEncodings: List<String>,
        faceMetadata: String
    ) {
        touchAdminSession()
        executeGuarded("Registered $fullName with 5 biometric face encodings.") {
            repository.registerStudentWithFiveFaces(
                authUid = currentUserId,
                caller = currentAccount(),
                fullName = fullName,
                rollNumber = rollNumber,
                gradeClass = gradeClass,
                section = section,
                parentName = parentName,
                parentEmail = parentEmail,
                parentPhone = parentPhone,
                studentLoginEmail = studentLoginEmail,
                faceEncodings = faceEncodings,
                faceMetadata = faceMetadata
            )
        }
    }

    fun updateStudentProfile(
        existingProfile: StudentProfile,
        fullName: String,
        rollNumber: String,
        gradeClass: String,
        section: String,
        parentName: String,
        parentEmail: String,
        parentPhone: String,
        updatedFaceEncodings: List<String>?,
        updatedFaceMetadata: String?
    ) {
        touchAdminSession()
        executeGuarded("Updated student profile for $fullName.") {
            repository.updateStudentProfile(
                authUid = currentUserId,
                caller = currentAccount(),
                existingProfile = existingProfile,
                fullName = fullName,
                rollNumber = rollNumber,
                gradeClass = gradeClass,
                section = section,
                parentName = parentName,
                parentEmail = parentEmail,
                parentPhone = parentPhone,
                updatedFaceEncodings = updatedFaceEncodings,
                updatedFaceMetadata = updatedFaceMetadata
            )
        }
    }

    fun markAttendanceForStudentProfile(
        targetStudent: StudentProfile,
        subject: String,
        status: AttendanceStatus,
        confidence: Double,
        method: VerificationMethod
    ) {
        touchAdminSession()
        executeGuarded("Attendance recorded for ${targetStudent.fullName}.") {
            repository.markAttendanceForStudentProfile(
                authUid = currentUserId,
                caller = currentAccount(),
                studentProfile = targetStudent,
                subject = subject,
                status = status,
                confidence = confidence,
                method = method
            )
        }
    }

    fun addHomework(
        gradeClass: String,
        subject: String,
        title: String,
        description: String,
        dueDateLabel: String
    ) {
        executeGuarded("Homework published.") {
            repository.addHomework(
                authUid = currentUserId,
                caller = currentAccount(),
                gradeClass = gradeClass,
                subject = subject,
                title = title,
                description = description,
                dueDateLabel = dueDateLabel
            )
        }
    }

    fun toggleHomeworkCompleted(homeworkId: String, currentlyCompleted: Boolean) {
        executeGuarded(null) {
            repository.toggleHomeworkCompleted(currentUserId, currentAccount(), homeworkId, currentlyCompleted)
        }
    }

    fun addNotice(
        title: String,
        body: String,
        category: NoticeCategory,
        priority: NoticePriority
    ) {
        executeGuarded("Notice published.") {
            repository.addNotice(currentUserId, currentAccount(), title, body, category, priority)
        }
    }

    fun toggleNoticeAcknowledged(noticeId: String, currentlyAcknowledged: Boolean) {
        executeGuarded(null) {
            repository.toggleNoticeAcknowledged(currentUserId, currentAccount(), noticeId, currentlyAcknowledged)
        }
    }

    fun reportLostFound(
        title: String,
        description: String,
        category: LostFoundCategory,
        location: String,
        itemType: LostFoundType,
        photoBase64: String?
    ) {
        executeGuarded("Lost & Found report published.") {
            repository.reportLostFoundItem(
                authUid = currentUserId,
                caller = currentAccount(),
                title = title,
                description = description,
                category = category,
                location = location,
                itemType = itemType,
                photoBase64 = photoBase64
            )
        }
    }

    fun claimLostFoundItemWithVerification(itemId: String, claimedByName: String, verificationNote: String) {
        executeGuarded("Item verified and marked Claimed.") {
            repository.claimLostFoundItemWithVerification(
                authUid = currentUserId,
                caller = currentAccount(),
                itemId = itemId,
                claimedByName = claimedByName,
                verificationNote = verificationNote
            )
        }
    }

    fun markLostFoundReturned(item: LostFoundItem, handoffNote: String) {
        executeGuarded("Item marked Returned.") {
            repository.markLostFoundReturned(
                authUid = currentUserId,
                caller = currentAccount(),
                item = item,
                handoffNote = handoffNote
            )
        }
    }

    fun deleteLostFoundItem(item: LostFoundItem) {
        executeGuarded("Report removed.") {
            repository.deleteLostFoundItem(currentUserId, currentAccount(), item)
        }
    }

    fun sendTeacherMessage(child: StudentProfile, subject: String, message: String) {
        executeGuarded("Message sent to faculty.") {
            repository.sendTeacherMessage(
                authUid = currentUserId,
                caller = currentAccount(),
                childIdOrProfileId = child.id,
                childName = child.fullName,
                subject = subject,
                message = message
            )
        }
    }

    fun replyToTeacherMessage(messageId: String, replyText: String) {
        executeGuarded("Reply sent to parent.") {
            repository.replyToTeacherMessage(currentUserId, currentAccount(), messageId, replyText)
        }
    }

    // --- HIERARCHY GOVERNANCE (SuperAdmin requires Vault; Principal / Delegated Teacher direct) ---

    private fun requireUnlockedSuperAdmin(block: suspend () -> Unit) {
        if (!_isAdminUnlocked.value) {
            _statusBanner.value = "Unlock the Super Admin Vault before performing Super Admin changes."
            return
        }
        touchAdminSession()
        executeGuarded("Super Admin update saved.", block)
    }

    private fun runRoleGoverned(successMessage: String, block: suspend () -> Unit) {
        val acc = currentAccount()
        if (acc?.parsedRole == UserRole.SUPER_ADMIN) {
            if (!_isAdminUnlocked.value) {
                _statusBanner.value = "Unlock the Super Admin Vault first."
                return
            }
            touchAdminSession()
        }
        executeGuarded(successMessage, block)
    }

    fun createAccountInvite(
        email: String,
        fullName: String,
        role: UserRole,
        grantTeacherDelegation: Boolean,
        gradeClass: String,
        section: String,
        studentCode: String,
        linkedStudentIds: List<String>,
        assignedClasses: List<String>
    ) {
        runRoleGoverned("${role.label} invite created.") {
            repository.createAccountInvite(
                authUid = currentUserId,
                caller = currentAccount(),
                email = email,
                fullName = fullName,
                role = role,
                grantTeacherDelegation = grantTeacherDelegation,
                gradeClass = gradeClass,
                section = section,
                studentCode = studentCode,
                linkedStudentIds = linkedStudentIds,
                assignedClasses = assignedClasses,
                allowTeacherDelegationPolicy = currentAllowTeacherDelegationPolicy()
            )
        }
    }

    fun deleteInvite(inviteId: String) {
        runRoleGoverned("Invite revoked.") {
            repository.deleteInvite(currentUserId, currentAccount(), inviteId)
        }
    }

    fun updateUserAccount(
        targetUser: UserAccount,
        newRole: UserRole,
        newStatus: AccountStatus,
        canCreateTeachers: Boolean,
        gradeClass: String,
        section: String,
        linkedStudentIds: List<String>,
        assignedClasses: List<String>
    ) {
        runRoleGoverned("Account updated.") {
            repository.updateUserAccount(
                authUid = currentUserId,
                caller = currentAccount(),
                targetUser = targetUser,
                newRole = newRole,
                newStatus = newStatus,
                canCreateTeachers = canCreateTeachers,
                gradeClass = gradeClass,
                section = section,
                linkedStudentIds = linkedStudentIds,
                assignedClasses = assignedClasses
            )
        }
    }

    fun deleteUserAccountBySuperAdmin(targetUser: UserAccount) {
        requireUnlockedSuperAdmin {
            repository.deleteUserAccountBySuperAdmin(currentUserId, currentAccount(), targetUser)
        }
    }

    fun resetUserAccessBySuperAdmin(targetUser: UserAccount) {
        requireUnlockedSuperAdmin {
            repository.resetUserAccessBySuperAdmin(currentUserId, currentAccount(), targetUser)
            if (targetUser.userId == currentUserId) {
                _isAdminUnlocked.value = false
                _adminRotationRequired.value = true
            }
        }
    }

    fun updateSchoolSettings(
        schoolName: String,
        academicTerm: String,
        faceMatchThreshold: Double,
        allowSelfRegistration: Boolean,
        allowTeacherDelegationPolicy: Boolean
    ) {
        requireUnlockedSuperAdmin {
            repository.updateSchoolSettings(
                authUid = currentUserId,
                caller = currentAccount(),
                schoolName = schoolName,
                academicTerm = academicTerm,
                faceMatchThreshold = faceMatchThreshold,
                allowSelfRegistration = allowSelfRegistration,
                allowTeacherDelegationPolicy = allowTeacherDelegationPolicy
            )
        }
    }

    private fun executeGuarded(successMessage: String?, block: suspend () -> Unit) {
        viewModelScope.launch {
            _isBusy.value = true
            try {
                block()
                if (successMessage != null) {
                    _statusBanner.value = successMessage
                }
            } catch (e: Exception) {
                val root = unwrapFirestoreError(e)
                val msg = root.localizedMessage ?: "Operation rejected by security policy."
                _statusBanner.value = msg
                _adminAuthError.value = msg
            } finally {
                _isBusy.value = false
            }
        }
    }
}
