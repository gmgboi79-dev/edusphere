package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FaceRetouchingNatural
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockReset
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.core.UiState
import com.example.data.AccountInvite
import com.example.data.AccountStatus
import com.example.data.AttendanceRecord
import com.example.data.AttendanceStatus
import com.example.data.AuditLogEntry
import com.example.data.LostFoundItem
import com.example.data.SchoolSettings
import com.example.data.StudentProfile
import com.example.data.UserAccount
import com.example.data.UserRole
import com.example.security.PasswordHasher
import com.example.security.RbacMiddleware
import com.example.ui.components.LostFoundAnalyticsCard
import com.example.ui.components.MonthlyAttendanceTrendCard
import com.example.ui.components.WeeklyAttendanceChartCard
import com.example.ui.theme.AmberOnWarningContainer
import com.example.ui.theme.AmberWarningContainer
import com.example.ui.theme.CrimsonAlertContainer
import com.example.ui.theme.CrimsonOnAlertContainer
import com.example.ui.theme.EmeraldOnSuccessContainer
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.EmeraldSuccessContainer
import java.text.SimpleDateFormat
import java.util.Locale

@Composable
fun AdminConsoleScreen(
    accountState: UiState<UserAccount?>,
    managedUsersState: UiState<List<UserAccount>>,
    studentProfilesState: UiState<List<StudentProfile>>,
    invitesState: UiState<List<AccountInvite>>,
    attendanceState: UiState<List<AttendanceRecord>>,
    lostFoundState: UiState<List<LostFoundItem>>,
    auditLogsState: UiState<List<AuditLogEntry>>,
    schoolSettingsState: UiState<SchoolSettings?>,
    isAdminVaultConfigured: Boolean,
    isAdminUnlocked: Boolean,
    isRotationRequired: Boolean,
    remainingLockSeconds: Long,
    vaultLockoutSeconds: Long,
    adminAuthError: String?,
    isBusy: Boolean,
    onClearAdminError: () -> Unit,
    onSetupAdminVault: (String) -> Unit,
    onUnlockAdminVault: (String) -> Unit,
    onRotateVaultPassword: (String, String) -> Unit,
    onLockAdminVault: () -> Unit,
    onTouchAdminSession: () -> Unit,
    onCreateInvite: (
        email: String,
        fullName: String,
        role: UserRole,
        grantTeacherDelegation: Boolean,
        gradeClass: String,
        section: String,
        studentCode: String,
        linkedStudentIds: List<String>,
        assignedClasses: List<String>
    ) -> Unit,
    onDeleteInvite: (String) -> Unit,
    onUpdateUser: (
        targetUser: UserAccount,
        newRole: UserRole,
        newStatus: AccountStatus,
        canCreateTeachers: Boolean,
        gradeClass: String,
        section: String,
        linkedStudentIds: List<String>,
        assignedClasses: List<String>
    ) -> Unit,
    onDeleteUser: (UserAccount) -> Unit,
    onResetUserAccess: (UserAccount) -> Unit,
    onRegisterStudent: (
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
    ) -> Unit,
    onUpdateStudent: (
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
    ) -> Unit,
    onSaveSettings: (
        schoolName: String,
        academicTerm: String,
        faceMatchThreshold: Double,
        allowSelfRegistration: Boolean,
        allowTeacherDelegationPolicy: Boolean
    ) -> Unit
) {
    val account = (accountState as? UiState.Success)?.data
    val role = account?.parsedRole
    val isSuperAdmin = role == UserRole.SUPER_ADMIN && account.isActive
    val isPrincipal = role == UserRole.PRINCIPAL && account.isActive

    if (!isSuperAdmin && !isPrincipal) {
        BoxDeniedScreen()
        return
    }

    if (isSuperAdmin && !isAdminUnlocked) {
        AdminAuthGate(
            isVaultConfigured = isAdminVaultConfigured,
            isRotationRequired = isRotationRequired,
            vaultLockoutSeconds = vaultLockoutSeconds,
            errorMessage = adminAuthError,
            isBusy = isBusy,
            onClearError = onClearAdminError,
            onSetupPassword = onSetupAdminVault,
            onUnlock = onUnlockAdminVault,
            onRotatePassword = onRotateVaultPassword
        )
        return
    }

    val allUsers = (managedUsersState as? UiState.Success)?.data.orEmpty()
    val studentProfiles = (studentProfilesState as? UiState.Success)?.data.orEmpty()
    val invites = (invitesState as? UiState.Success)?.data.orEmpty()
    val attendance = (attendanceState as? UiState.Success)?.data.orEmpty()
    val lostFound = (lostFoundState as? UiState.Success)?.data.orEmpty()
    val auditLogs = (auditLogsState as? UiState.Success)?.data.orEmpty()
    val settings = (schoolSettingsState as? UiState.Success)?.data
    val allowDelegationPolicy = settings?.allowTeacherDelegationPolicy ?: true

    var selectedSubTab by remember(isSuperAdmin) { mutableIntStateOf(0) }
    var editingUser by remember { mutableStateOf<UserAccount?>(null) }
    var showRegisterStudentSheet by remember { mutableStateOf(false) }
    var editingStudent by remember { mutableStateOf<StudentProfile?>(null) }

    val subTabs = if (isSuperAdmin) {
        listOf("Users & Resets", "Create Account", "Students (5 Faces)", "Settings & Analytics", "Audit Logs")
    } else {
        listOf("Teachers & Students", "Create Teacher / Invite", "Students (5 Faces)", "Reports & Audit")
    }

    Column(modifier = Modifier.fillMaxSize()) {
        if (isSuperAdmin) {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Timer,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        val mins = remainingLockSeconds / 60
                        val secs = remainingLockSeconds % 60
                        Text(
                            text = "Super Admin Vault • Lock in %02d:%02d".format(mins, secs),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                    OutlinedButton(
                        onClick = onLockAdminVault,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.testTag("lock_admin_vault_btn")
                    ) {
                        Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Lock", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        } else {
            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.School,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Principal Console • Create/Edit Teachers, Add Students & View Reports",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
            }
        }

        ScrollableTabRow(selectedTabIndex = selectedSubTab, edgePadding = 12.dp) {
            subTabs.forEachIndexed { index, title ->
                Tab(
                    selected = selectedSubTab == index,
                    onClick = {
                        if (isSuperAdmin) onTouchAdminSession()
                        selectedSubTab = index
                    },
                    text = { Text(title) }
                )
            }
        }

        when (selectedSubTab) {
            0 -> UsersDirectoryPane(
                users = allUsers,
                currentUserId = account.userId,
                isSuperAdmin = isSuperAdmin,
                isBusy = isBusy,
                onApprove = { user ->
                    if (isSuperAdmin) onTouchAdminSession()
                    onUpdateUser(
                        user,
                        user.parsedRole,
                        AccountStatus.ACTIVE,
                        user.canCreateTeachers,
                        user.gradeClass,
                        user.section,
                        user.linkedStudentIds,
                        user.assignedClasses
                    )
                },
                onEdit = {
                    if (isSuperAdmin) onTouchAdminSession()
                    editingUser = it
                },
                onResetAccess = {
                    if (isSuperAdmin) onTouchAdminSession()
                    onResetUserAccess(it)
                },
                onDelete = {
                    if (isSuperAdmin) onTouchAdminSession()
                    onDeleteUser(it)
                }
            )
            1 -> CreateAccountInvitePane(
                isSuperAdmin = isSuperAdmin,
                allowDelegationPolicy = allowDelegationPolicy,
                studentProfiles = studentProfiles,
                invites = invites,
                isBusy = isBusy,
                onCreateInvite = { email, name, r, delegate, gradeClass, section, code, linkedIds, classes ->
                    if (isSuperAdmin) onTouchAdminSession()
                    onCreateInvite(email, name, r, delegate, gradeClass, section, code, linkedIds, classes)
                },
                onDeleteInvite = {
                    if (isSuperAdmin) onTouchAdminSession()
                    onDeleteInvite(it)
                }
            )
            2 -> StudentRosterFiveFacesPane(
                profiles = studentProfiles,
                onOpenRegister = {
                    if (isSuperAdmin) onTouchAdminSession()
                    showRegisterStudentSheet = true
                },
                onEditStudent = { profile ->
                    if (isSuperAdmin) onTouchAdminSession()
                    editingStudent = profile
                }
            )
            3 -> if (isSuperAdmin) {
                AnalyticsAndSettingsPane(
                    users = allUsers,
                    studentProfiles = studentProfiles,
                    attendance = attendance,
                    lostFound = lostFound,
                    settings = settings,
                    isSuperAdmin = true,
                    isBusy = isBusy,
                    onSaveSettings = { school, term, threshold, allowReg, allowDelegation ->
                        onTouchAdminSession()
                        onSaveSettings(school, term, threshold, allowReg, allowDelegation)
                    }
                )
            } else {
                PrincipalReportsAndAuditPane(
                    users = allUsers,
                    studentProfiles = studentProfiles,
                    attendance = attendance,
                    lostFound = lostFound,
                    logs = auditLogs
                )
            }
            4 -> AuditLogsPane(logs = auditLogs)
        }
    }

    val targetEdit = editingUser
    if (targetEdit != null) {
        EditUserAccountDialog(
            user = targetEdit,
            isSuperAdmin = isSuperAdmin,
            studentProfiles = studentProfiles,
            isBusy = isBusy,
            onDismiss = { editingUser = null },
            onSave = { newRole, newStatus, canDelegate, gradeClass, section, linkedIds, assignedClasses ->
                if (isSuperAdmin) onTouchAdminSession()
                onUpdateUser(
                    targetEdit,
                    newRole,
                    newStatus,
                    canDelegate,
                    gradeClass,
                    section,
                    linkedIds,
                    assignedClasses
                )
                editingUser = null
            }
        )
    }

    if (showRegisterStudentSheet) {
        StudentRegistrationSheet(
            defaultClass = "Grade 10",
            defaultSection = "A",
            isBusy = isBusy,
            onDismiss = { showRegisterStudentSheet = false },
            onRegisterStudent = { fullName, roll, grade, sec, pName, pEmail, pPhone, sEmail, encodings, metadata ->
                if (isSuperAdmin) onTouchAdminSession()
                onRegisterStudent(fullName, roll, grade, sec, pName, pEmail, pPhone, sEmail, encodings, metadata)
                showRegisterStudentSheet = false
            }
        )
    }

    val editStudentTarget = editingStudent
    if (editStudentTarget != null) {
        StudentRegistrationSheet(
            defaultClass = editStudentTarget.gradeClass,
            defaultSection = editStudentTarget.section,
            isBusy = isBusy,
            existingProfile = editStudentTarget,
            onDismiss = { editingStudent = null },
            onUpdateStudent = { existing, fullName, roll, grade, sec, pName, pEmail, pPhone, updatedEncodings, updatedMetadata ->
                if (isSuperAdmin) onTouchAdminSession()
                onUpdateStudent(existing, fullName, roll, grade, sec, pName, pEmail, pPhone, updatedEncodings, updatedMetadata)
                editingStudent = null
            }
        )
    }
}

@Composable
private fun BoxDeniedScreen() {
    Column(
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp)
    ) {
        Icon(Icons.Rounded.Security, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(48.dp))
        Spacer(modifier = Modifier.height(12.dp))
        Text("Access Denied", style = MaterialTheme.typography.headlineSmall)
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Super Admin or Principal privileges verified by the backend database are required to access this console.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
fun AdminAuthGate(
    isVaultConfigured: Boolean,
    isRotationRequired: Boolean,
    vaultLockoutSeconds: Long,
    errorMessage: String?,
    isBusy: Boolean,
    onClearError: () -> Unit,
    onSetupPassword: (String) -> Unit,
    onUnlock: (String) -> Unit,
    onRotatePassword: (String, String) -> Unit
) {
    var password by remember { mutableStateOf("") }
    var newPassword by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }

    val activeStrengthInput = if (isRotationRequired) newPassword else password
    val strengthIssue = remember(activeStrengthInput) { PasswordHasher.validateAdminPasswordStrength(activeStrengthInput) }
    val hasMinLen = activeStrengthInput.length >= PasswordHasher.MIN_ADMIN_PASSWORD_LENGTH
    val hasUpper = activeStrengthInput.any { it.isUpperCase() }
    val hasLower = activeStrengthInput.any { it.isLowerCase() }
    val hasDigit = activeStrengthInput.any { it.isDigit() }
    val hasSymbol = activeStrengthInput.any { !it.isLetterOrDigit() }
    val isLockedOut = vaultLockoutSeconds > 0L

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Card(
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(44.dp)
                    ) {
                        Column(
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AdminPanelSettings,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = when {
                                !isVaultConfigured -> "Create Super Admin Vault Password"
                                isRotationRequired -> "Rotate Super Admin Vault Password"
                                else -> "Super Admin Vault Login"
                            },
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            text = "Hashed PBKDF2 authentication • Auto-locks after 15 min inactivity",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (isLockedOut) {
                    Surface(
                        color = AmberWarningContainer,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_vault_lockout_banner")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(12.dp)
                        ) {
                            Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = AmberOnWarningContainer)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Brute-force protection active. Retry in %02d:%02d.".format(
                                    vaultLockoutSeconds / 60,
                                    vaultLockoutSeconds % 60
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = AmberOnWarningContainer
                            )
                        }
                    }
                }

                if (isRotationRequired) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_vault_rotation_banner")
                    ) {
                        Text(
                            text = "First-login / post-reset rotation is required before accessing the Super Admin Console. Choose a new strong password.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                OutlinedTextField(
                    value = password,
                    onValueChange = {
                        password = it
                        onClearError()
                    },
                    label = {
                        Text(
                            if (isRotationRequired) "Current Vault Password" else "Super Admin Vault Password"
                        )
                    },
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showPassword = !showPassword }) {
                            Icon(
                                imageVector = if (showPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = "Toggle password visibility"
                            )
                        }
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_vault_password_input")
                )

                if (isRotationRequired) {
                    OutlinedTextField(
                        value = newPassword,
                        onValueChange = {
                            newPassword = it
                            onClearError()
                        },
                        label = { Text("New Strong Vault Password") },
                        visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_vault_new_password_input")
                    )
                }

                if (!isVaultConfigured || isRotationRequired) {
                    OutlinedTextField(
                        value = confirmPassword,
                        onValueChange = {
                            confirmPassword = it
                            onClearError()
                        },
                        label = { Text(if (isRotationRequired) "Confirm New Password" else "Confirm Vault Password") },
                        visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text("Strong Password Requirements:", style = MaterialTheme.typography.labelLarge)
                            PasswordRuleRow("At least 12 characters", hasMinLen)
                            PasswordRuleRow("Uppercase letter (A–Z)", hasUpper)
                            PasswordRuleRow("Lowercase letter (a–z)", hasLower)
                            PasswordRuleRow("Number (0–9)", hasDigit)
                            PasswordRuleRow("Special symbol (!@#\$%...)", hasSymbol)
                        }
                    }
                }

                if (!errorMessage.isNullOrBlank()) {
                    Surface(
                        color = CrimsonAlertContainer,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = errorMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = CrimsonOnAlertContainer,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                Button(
                    onClick = {
                        when {
                            !isVaultConfigured -> onSetupPassword(password)
                            isRotationRequired -> onRotatePassword(password, newPassword)
                            else -> onUnlock(password)
                        }
                    },
                    enabled = !isBusy && !isLockedOut && when {
                        !isVaultConfigured -> strengthIssue == null && password == confirmPassword
                        isRotationRequired -> password.isNotBlank() && strengthIssue == null && newPassword == confirmPassword
                        else -> password.isNotBlank()
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag(if (isRotationRequired) "admin_vault_rotate_btn" else "admin_vault_submit_btn")
                ) {
                    Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        when {
                            !isVaultConfigured -> "Save & Unlock Vault"
                            isRotationRequired -> "Update Password & Unlock"
                            else -> "Unlock Super Admin Console"
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun PasswordRuleRow(label: String, satisfied: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = Icons.Rounded.CheckCircle,
            contentDescription = null,
            tint = if (satisfied) EmeraldSuccess else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
            modifier = Modifier.size(14.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (satisfied) EmeraldSuccess else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun UsersDirectoryPane(
    users: List<UserAccount>,
    currentUserId: String,
    isSuperAdmin: Boolean,
    isBusy: Boolean,
    onApprove: (UserAccount) -> Unit,
    onEdit: (UserAccount) -> Unit,
    onResetAccess: (UserAccount) -> Unit,
    onDelete: (UserAccount) -> Unit
) {
    val visibleUsers = remember(users, isSuperAdmin) {
        val scoped = if (isSuperAdmin) users else users.filter {
            it.parsedRole in setOf(UserRole.TEACHER, UserRole.PARENT, UserRole.STUDENT)
        }
        scoped.sortedWith(compareBy({ it.parsedStatus != AccountStatus.PENDING }, { it.parsedRole.ordinal }, { it.fullName }))
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            val pendingCount = visibleUsers.count { it.parsedStatus == AccountStatus.PENDING }
            Text(
                text = "Directory (${visibleUsers.size} accounts • $pendingCount pending approval)",
                style = MaterialTheme.typography.titleMedium
            )
        }

        items(visibleUsers, key = { it.userId }) { user ->
            val canEditThisUser = isSuperAdmin || user.parsedRole in setOf(UserRole.TEACHER, UserRole.STUDENT)
            val isProtectedBootstrap = RbacMiddleware.isBootstrappedSuperAdminEmail(user.email)

            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(user.fullName, style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = user.email,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = CircleShape) {
                                Text(
                                    text = user.parsedRole.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                            val statusBg = when (user.parsedStatus) {
                                AccountStatus.ACTIVE -> EmeraldSuccessContainer
                                AccountStatus.PENDING -> AmberWarningContainer
                                AccountStatus.SUSPENDED -> CrimsonAlertContainer
                            }
                            val statusFg = when (user.parsedStatus) {
                                AccountStatus.ACTIVE -> EmeraldOnSuccessContainer
                                AccountStatus.PENDING -> AmberOnWarningContainer
                                AccountStatus.SUSPENDED -> CrimsonOnAlertContainer
                            }
                            Surface(color = statusBg, shape = CircleShape) {
                                Text(
                                    text = user.parsedStatus.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = statusFg,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }

                    if (user.parsedRole == UserRole.TEACHER) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = buildString {
                                if (user.canCreateTeachers) append("Can Create Teachers • ")
                                if (user.assignedClasses.isNotEmpty()) append("Classes: ${user.assignedClasses.joinToString()}")
                                else append("${user.gradeClass} • Sec ${user.section}")
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    } else if (user.parsedRole == UserRole.PARENT && user.linkedStudentIds.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Linked Students: ${user.linkedStudentIds.size}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (user.parsedStatus == AccountStatus.PENDING && canEditThisUser) {
                            Button(
                                onClick = { onApprove(user) },
                                enabled = !isBusy,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                            ) {
                                Text("Approve", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                        if (canEditThisUser) {
                            OutlinedButton(
                                onClick = { onEdit(user) },
                                enabled = !isBusy,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                            ) {
                                Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Edit", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                        if (isSuperAdmin) {
                            IconButton(
                                onClick = { onResetAccess(user) },
                                enabled = !isBusy
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.LockReset,
                                    contentDescription = if (user.userId == currentUserId) "Reset Vault Password" else "Reset Account Access"
                                )
                            }
                            if (user.userId != currentUserId && !isProtectedBootstrap) {
                                IconButton(
                                    onClick = { onDelete(user) },
                                    enabled = !isBusy
                                ) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete user")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CreateAccountInvitePane(
    isSuperAdmin: Boolean,
    allowDelegationPolicy: Boolean,
    studentProfiles: List<StudentProfile>,
    invites: List<AccountInvite>,
    isBusy: Boolean,
    onCreateInvite: (
        email: String,
        fullName: String,
        role: UserRole,
        grantTeacherDelegation: Boolean,
        gradeClass: String,
        section: String,
        studentCode: String,
        linkedStudentIds: List<String>,
        assignedClasses: List<String>
    ) -> Unit,
    onDeleteInvite: (String) -> Unit
) {
    val allowedRoles = remember(isSuperAdmin) {
        if (isSuperAdmin) {
            listOf(UserRole.PRINCIPAL, UserRole.TEACHER, UserRole.PARENT, UserRole.STUDENT, UserRole.SUPER_ADMIN)
        } else {
            listOf(UserRole.TEACHER, UserRole.PARENT, UserRole.STUDENT)
        }
    }
    var email by remember { mutableStateOf("") }
    var fullName by remember { mutableStateOf("") }
    var role by remember { mutableStateOf(UserRole.TEACHER) }
    var grantDelegation by remember(allowDelegationPolicy) { mutableStateOf(allowDelegationPolicy) }
    var gradeClass by remember { mutableStateOf("Grade 10") }
    var section by remember { mutableStateOf("A") }
    var studentCode by remember { mutableStateOf("") }
    var classesCsv by remember { mutableStateOf("Grade 10 • A, Mathematics • Calculus") }
    var selectedLinkedIds by remember { mutableStateOf<Set<String>>(emptySet()) }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = if (isSuperAdmin) "Provision Account Invite" else "Create Teacher / Parent / Student Invite",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = "Invite activates with verified server role on first Google Sign-In. Roles cannot be changed by end users.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        allowedRoles.forEach { r ->
                            FilterChip(
                                selected = role == r,
                                onClick = { role = r },
                                label = { Text(r.label) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = email,
                        onValueChange = { email = it },
                        label = { Text("Google Account Email") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = fullName,
                        onValueChange = { fullName = it },
                        label = { Text("Full Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            value = gradeClass,
                            onValueChange = { gradeClass = it },
                            label = { Text("Class / Dept") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = section,
                            onValueChange = { section = it },
                            label = { Text("Section") },
                            singleLine = true,
                            modifier = Modifier.weight(0.65f)
                        )
                    }
                    OutlinedTextField(
                        value = studentCode,
                        onValueChange = { studentCode = it },
                        label = { Text("ID / Roll Code (Optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (role == UserRole.TEACHER) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Delegate Teacher Onboarding", style = MaterialTheme.typography.labelLarge)
                                Text(
                                    text = if (allowDelegationPolicy) {
                                        "Allows this Teacher to create colleague Teacher invites"
                                    } else {
                                        "Disabled globally by Super Admin security policy"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = allowDelegationPolicy && grantDelegation,
                                onCheckedChange = { grantDelegation = it },
                                enabled = allowDelegationPolicy
                            )
                        }
                        OutlinedTextField(
                            value = classesCsv,
                            onValueChange = { classesCsv = it },
                            label = { Text("Assigned Classes (comma-separated)") },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    if (role == UserRole.PARENT && studentProfiles.isNotEmpty()) {
                        Text("Link Child Student Profiles:", style = MaterialTheme.typography.labelLarge)
                        studentProfiles.forEach { st ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(
                                    checked = st.id in selectedLinkedIds,
                                    onCheckedChange = { checked ->
                                        selectedLinkedIds = if (checked) {
                                            selectedLinkedIds + st.id
                                        } else {
                                            selectedLinkedIds - st.id
                                        }
                                    }
                                )
                                Text("${st.fullName} (Roll ${st.rollNumber} • ${st.gradeClass}-${st.section})", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }

                    Button(
                        onClick = {
                            val assigned = if (role == UserRole.TEACHER) {
                                classesCsv.split(",").map { it.trim() }.filter { it.isNotBlank() }
                            } else emptyList()
                            val linked = if (role == UserRole.PARENT) selectedLinkedIds.toList() else emptyList()
                            onCreateInvite(
                                email,
                                fullName,
                                role,
                                role == UserRole.TEACHER && allowDelegationPolicy && grantDelegation,
                                gradeClass,
                                section,
                                studentCode,
                                linked,
                                assigned
                            )
                            email = ""
                            fullName = ""
                            studentCode = ""
                            selectedLinkedIds = emptySet()
                        },
                        enabled = !isBusy && email.contains("@") && fullName.isNotBlank(),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("create_invite_btn")
                    ) {
                        Icon(Icons.Rounded.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Create ${role.label} Invite")
                    }
                }
            }
        }

        item {
            Text("Issued Invites (${invites.size})", style = MaterialTheme.typography.titleMedium)
        }

        items(invites, key = { it.id }) { invite ->
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("${invite.fullName} • ${invite.parsedRole.label}", style = MaterialTheme.typography.titleSmall)
                        Text(invite.email, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            text = buildString {
                                append(if (invite.consumed) "Claimed" else "Pending first sign-in")
                                if (invite.canCreateTeachers) append(" • Teacher Delegation Enabled")
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (invite.consumed) EmeraldSuccess else MaterialTheme.colorScheme.tertiary
                        )
                    }
                    IconButton(onClick = { onDeleteInvite(invite.id) }, enabled = !isBusy) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Revoke invite")
                    }
                }
            }
        }
    }
}

@Composable
private fun StudentRosterFiveFacesPane(
    profiles: List<StudentProfile>,
    onOpenRegister: () -> Unit,
    onEditStudent: (StudentProfile) -> Unit
) {
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            Button(
                onClick = onOpenRegister,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("console_register_student_btn")
            ) {
                Icon(Icons.Rounded.FaceRetouchingNatural, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Register Student & Capture 5 Face Photos")
            }
        }

        item {
            Text(
                text = "Registered Students (${profiles.size})",
                style = MaterialTheme.typography.titleMedium
            )
        }

        if (profiles.isEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp)
                    ) {
                        Text("No student profiles enrolled yet", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = "Tap the button above to capture Name, Roll Number, Class, Section, Parent info, and 5 Face Photos.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(profiles, key = { it.id }) { profile ->
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(profile.fullName, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = "Roll ${profile.rollNumber} • ${profile.gradeClass} • Sec ${profile.section}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Surface(color = EmeraldSuccessContainer, shape = CircleShape) {
                                Text(
                                    text = "${profile.facePhotoCount} Faces",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = EmeraldOnSuccessContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Parent: ${profile.parentName} ${if (profile.parentPhone.isNotBlank()) "• ${profile.parentPhone}" else ""}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        if (profile.faceMetadata.isNotBlank()) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = profile.faceMetadata,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = { onEditStudent(profile) },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                        ) {
                            Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Edit Profile / Faces", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AnalyticsAndSettingsPane(
    users: List<UserAccount>,
    studentProfiles: List<StudentProfile>,
    attendance: List<AttendanceRecord>,
    lostFound: List<LostFoundItem>,
    settings: SchoolSettings?,
    isSuperAdmin: Boolean,
    isBusy: Boolean,
    onSaveSettings: (String, String, Double, Boolean, Boolean) -> Unit
) {
    var schoolName by remember(settings) { mutableStateOf(settings?.schoolName ?: "Oakridge Smart Academy") }
    var academicTerm by remember(settings) { mutableStateOf(settings?.academicTerm ?: "2026–2027 Fall Term") }
    var threshold by remember(settings) { mutableFloatStateOf((settings?.faceMatchThreshold ?: 0.85).toFloat()) }
    var allowSelfReg by remember(settings) { mutableStateOf(settings?.allowSelfRegistration ?: true) }
    var allowDelegationPolicy by remember(settings) { mutableStateOf(settings?.allowTeacherDelegationPolicy ?: true) }

    val principalCount = users.count { it.parsedRole == UserRole.PRINCIPAL }
    val teacherCount = users.count { it.parsedRole == UserRole.TEACHER }
    val parentCount = users.count { it.parsedRole == UserRole.PARENT }
    val presentPct = if (attendance.isEmpty()) 0 else {
        (attendance.count { it.parsedStatus != AttendanceStatus.ABSENT } * 100) / attendance.size
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("Campus Analytics", style = MaterialTheme.typography.titleMedium)
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Principals: $principalCount • Teachers: $teacherCount • Parents: $parentCount", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                Text("Enrolled 5-Face Student Profiles: ${studentProfiles.size}", style = MaterialTheme.typography.bodySmall)
                Text("Attendance Rate: $presentPct% across ${attendance.size} recorded sessions", style = MaterialTheme.typography.bodySmall)
                Text("Lost & Found Items: ${lostFound.size} total reports", style = MaterialTheme.typography.bodySmall)
            }
        }

        WeeklyAttendanceChartCard(attendance = attendance)
        MonthlyAttendanceTrendCard(attendance = attendance)
        LostFoundAnalyticsCard(items = lostFound)

        if (isSuperAdmin) {
            Text("School System Security Settings", style = MaterialTheme.typography.titleMedium)
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = schoolName,
                        onValueChange = { schoolName = it },
                        label = { Text("School Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = academicTerm,
                        onValueChange = { academicTerm = it },
                        label = { Text("Academic Term") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text("Face Recognition Threshold: ${(threshold * 100).toInt()}%", style = MaterialTheme.typography.labelLarge)
                    Slider(
                        value = threshold,
                        onValueChange = { threshold = it },
                        valueRange = 0.65f..0.98f
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Allow pending student self-registration", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                        Switch(checked = allowSelfReg, onCheckedChange = { allowSelfReg = it })
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Allow Principal-delegated Teachers to onboard Teachers",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(
                            checked = allowDelegationPolicy,
                            onCheckedChange = { allowDelegationPolicy = it },
                            modifier = Modifier.testTag("delegation_policy_switch")
                        )
                    }
                    Button(
                        onClick = { onSaveSettings(schoolName, academicTerm, threshold.toDouble(), allowSelfReg, allowDelegationPolicy) },
                        enabled = !isBusy && schoolName.isNotBlank() && academicTerm.isNotBlank(),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Save School Settings")
                    }
                }
            }
        }
    }
}

@Composable
private fun PrincipalReportsAndAuditPane(
    users: List<UserAccount>,
    studentProfiles: List<StudentProfile>,
    attendance: List<AttendanceRecord>,
    lostFound: List<LostFoundItem>,
    logs: List<AuditLogEntry>
) {
    val formatter = remember { SimpleDateFormat("MMM dd, HH:mm", Locale.getDefault()) }
    val teacherCount = users.count { it.parsedRole == UserRole.TEACHER }
    val presentPct = if (attendance.isEmpty()) 0 else {
        (attendance.count { it.parsedStatus != AttendanceStatus.ABSENT } * 100) / attendance.size
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            Text("Principal Campus Reports", style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(8.dp))
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Active Teachers: $teacherCount • Enrolled Students: ${studentProfiles.size}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                    Text("Overall Attendance Rate: $presentPct% (${attendance.size} logs)", style = MaterialTheme.typography.bodySmall)
                    Text("Lost & Found Reports: ${lostFound.size}", style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        item {
            WeeklyAttendanceChartCard(attendance = attendance)
        }
        item {
            MonthlyAttendanceTrendCard(attendance = attendance)
        }
        item {
            LostFoundAnalyticsCard(items = lostFound)
        }

        item {
            Spacer(modifier = Modifier.height(6.dp))
            Text("Recent Campus Activity Log (${logs.size})", style = MaterialTheme.typography.titleMedium)
        }

        items(logs, key = { it.id }) { entry ->
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(entry.parsedAction.label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        Text(
                            text = entry.createdAt?.toDate()?.let { formatter.format(it) } ?: "Syncing...",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(entry.details, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@Composable
private fun AuditLogsPane(logs: List<AuditLogEntry>) {
    val formatter = remember { SimpleDateFormat("MMM dd, HH:mm:ss", Locale.getDefault()) }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            Text("Immutable Security Audit Log (${logs.size})", style = MaterialTheme.typography.titleMedium)
        }
        items(logs, key = { it.id }) { entry ->
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = entry.parsedAction.label,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = entry.createdAt?.toDate()?.let { formatter.format(it) } ?: "Syncing...",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(entry.details, style = MaterialTheme.typography.bodySmall)
                    Text(
                        text = "Actor: ${entry.actorEmail.ifBlank { entry.actorUserId }} (${entry.actorRole})",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EditUserAccountDialog(
    user: UserAccount,
    isSuperAdmin: Boolean,
    studentProfiles: List<StudentProfile>,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSave: (
        newRole: UserRole,
        newStatus: AccountStatus,
        canCreateTeachers: Boolean,
        gradeClass: String,
        section: String,
        linkedStudentIds: List<String>,
        assignedClasses: List<String>
    ) -> Unit
) {
    val isProtectedBootstrap = RbacMiddleware.isBootstrappedSuperAdminEmail(user.email)
    val allowedRoles = remember(isSuperAdmin) {
        if (isSuperAdmin) UserRole.entries.toList() else listOf(UserRole.TEACHER, UserRole.STUDENT)
    }
    var role by remember { mutableStateOf(if (isProtectedBootstrap) UserRole.SUPER_ADMIN else user.parsedRole) }
    var status by remember { mutableStateOf(if (isProtectedBootstrap) AccountStatus.ACTIVE else user.parsedStatus) }
    var canDelegateTeachers by remember { mutableStateOf(if (isProtectedBootstrap) true else user.canCreateTeachers) }
    var gradeClass by remember { mutableStateOf(user.gradeClass) }
    var section by remember { mutableStateOf(user.section) }
    var classesCsv by remember { mutableStateOf(user.assignedClasses.joinToString(", ")) }
    var linkedIds by remember { mutableStateOf(user.linkedStudentIds.toSet()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit ${user.fullName}") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (isProtectedBootstrap) {
                    Surface(
                        color = EmeraldSuccessContainer,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Permanent Bootstrap Super Admin: role and active status are locked.",
                            style = MaterialTheme.typography.labelSmall,
                            color = EmeraldOnSuccessContainer,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
                Text("Role:", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    allowedRoles.forEach { r ->
                        FilterChip(
                            selected = role == r,
                            enabled = !isProtectedBootstrap,
                            onClick = { role = r },
                            label = { Text(r.label) }
                        )
                    }
                }
                Text("Account Status:", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AccountStatus.entries.forEach { st ->
                        FilterChip(
                            selected = status == st,
                            enabled = !isProtectedBootstrap,
                            onClick = { status = st },
                            label = { Text(st.name) }
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = gradeClass,
                        onValueChange = { gradeClass = it },
                        label = { Text("Class") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = section,
                        onValueChange = { section = it },
                        label = { Text("Section") },
                        singleLine = true,
                        modifier = Modifier.weight(0.65f)
                    )
                }
                if (role == UserRole.TEACHER) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Can Create Colleague Teachers", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                        Switch(checked = canDelegateTeachers, onCheckedChange = { canDelegateTeachers = it })
                    }
                    OutlinedTextField(
                        value = classesCsv,
                        onValueChange = { classesCsv = it },
                        label = { Text("Assigned Classes (comma-separated)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (isSuperAdmin && role == UserRole.PARENT && studentProfiles.isNotEmpty()) {
                    Text("Linked Children:", style = MaterialTheme.typography.labelLarge)
                    studentProfiles.forEach { st ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = st.id in linkedIds,
                                onCheckedChange = { checked ->
                                    linkedIds = if (checked) linkedIds + st.id else linkedIds - st.id
                                }
                            )
                            Text("${st.fullName} (Roll ${st.rollNumber})", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val assigned = classesCsv.split(",").map { it.trim() }.filter { it.isNotBlank() }
                    onSave(
                        role,
                        status,
                        role == UserRole.TEACHER && canDelegateTeachers,
                        gradeClass,
                        section,
                        linkedIds.toList(),
                        assigned
                    )
                },
                enabled = !isBusy
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
