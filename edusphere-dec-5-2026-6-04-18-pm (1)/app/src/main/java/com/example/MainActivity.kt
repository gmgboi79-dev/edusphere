package com.example

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.FaceRetouchingNatural
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.FaceRetouchingNatural
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.School
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.auth.signOut
import com.example.core.UiState
import com.example.core.configureAppCheck
import com.example.data.AccountStatus
import com.example.data.EduSphereRepository
import com.example.data.UserRole
import com.example.ui.AiTutorViewModel
import com.example.ui.EduSphereTab
import com.example.ui.EduSphereViewModel
import com.example.ui.auth.AuthScreen
import com.example.ui.screens.AdminConsoleScreen
import com.example.ui.screens.AiTutorScreen
import com.example.ui.screens.AttendanceScreen
import com.example.ui.screens.HomeDashboardScreen
import com.example.ui.screens.LostFoundScreen
import com.example.ui.screens.ProfileSheet
import com.example.ui.screens.SchoolHubScreen
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.EduSphereTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.PersistentCacheSettings

private const val PREFS_NAME = "edusphere_prefs"
private const val KEY_THEME_MODE = "theme_mode"

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Configure App Check with launch intent before any UI or Firebase operations
        configureAppCheck(this, intent)

        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val initialMode = runCatching {
            AppThemeMode.valueOf(prefs.getString(KEY_THEME_MODE, AppThemeMode.SYSTEM.name) ?: AppThemeMode.SYSTEM.name)
        }.getOrDefault(AppThemeMode.SYSTEM)

        enableEdgeToEdge()
        setContent {
            var themeMode by remember { mutableStateOf(initialMode) }
            val useDarkTheme = when (themeMode) {
                AppThemeMode.SYSTEM -> isSystemInDarkTheme()
                AppThemeMode.LIGHT -> false
                AppThemeMode.DARK -> true
            }
            EduSphereTheme(darkTheme = useDarkTheme) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    AppNavigation(
                        themeMode = themeMode,
                        onChangeThemeMode = { selected ->
                            themeMode = selected
                            prefs.edit().putString(KEY_THEME_MODE, selected.name).apply()
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun AppNavigation(
    themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    onChangeThemeMode: (AppThemeMode) -> Unit = {}
) {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
    } else {
        val uid = user.uid
        val displayName = user.displayName ?: "EduSphere Member"
        val email = user.email?.takeIf { it.isNotBlank() }
            ?: user.providerData.firstNotNullOfOrNull { it.email?.takeIf { e -> e.isNotBlank() } }
            ?: ""

        LaunchedEffect(uid, email) {
            if (email.isBlank()) {
                runCatching { user.reload() }
                currentUser = Firebase.auth.currentUser
            }
        }

        key(uid, email) {
            EduSphereMainShell(
                currentUserId = uid,
                initialDisplayName = displayName,
                currentUserEmail = email,
                themeMode = themeMode,
                onChangeThemeMode = onChangeThemeMode
            )
        }
    }
}

private data class NavDestination(
    val tab: EduSphereTab,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EduSphereMainShell(
    currentUserId: String,
    initialDisplayName: String,
    currentUserEmail: String,
    themeMode: AppThemeMode,
    onChangeThemeMode: (AppThemeMode) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: EduSphereViewModel = viewModel(
        key = "${currentUserId}_${currentUserEmail.lowercase()}",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                runCatching {
                    val currentSettings = db.firestoreSettings
                    if (currentSettings.cacheSettings !is PersistentCacheSettings) {
                        db.firestoreSettings = FirebaseFirestoreSettings.Builder(currentSettings)
                            .setLocalCacheSettings(PersistentCacheSettings.newBuilder().build())
                            .build()
                    }
                }
                EduSphereViewModel(
                    repository = EduSphereRepository(db),
                    currentUserId = currentUserId,
                    initialDisplayName = initialDisplayName,
                    currentUserEmail = currentUserEmail
                )
            }
        }
    )

    val aiViewModel: AiTutorViewModel = viewModel(
        key = "ai_$currentUserId",
        factory = viewModelFactory {
            initializer { AiTutorViewModel() }
        }
    )

    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val statusBanner by viewModel.statusBanner.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val prefilledPrompt by viewModel.prefilledAiPrompt.collectAsStateWithLifecycle()

    val accountState by viewModel.accountState.collectAsStateWithLifecycle()
    val studentProfilesState by viewModel.studentProfilesState.collectAsStateWithLifecycle()
    val managedUsersState by viewModel.managedUsersState.collectAsStateWithLifecycle()
    val attendanceState by viewModel.attendanceState.collectAsStateWithLifecycle()
    val lostFoundState by viewModel.lostFoundState.collectAsStateWithLifecycle()
    val noticesState by viewModel.noticesState.collectAsStateWithLifecycle()
    val noticeAcksState by viewModel.noticeAcksState.collectAsStateWithLifecycle()
    val homeworkState by viewModel.homeworkState.collectAsStateWithLifecycle()
    val homeworkProgressState by viewModel.homeworkProgressState.collectAsStateWithLifecycle()
    val teacherMessagesState by viewModel.teacherMessagesState.collectAsStateWithLifecycle()
    val invitesState by viewModel.invitesState.collectAsStateWithLifecycle()
    val auditLogsState by viewModel.auditLogsState.collectAsStateWithLifecycle()
    val schoolSettingsState by viewModel.schoolSettingsState.collectAsStateWithLifecycle()

    val isAdminVaultConfigured by viewModel.isAdminVaultConfigured.collectAsStateWithLifecycle()
    val isAdminUnlocked by viewModel.isAdminUnlocked.collectAsStateWithLifecycle()
    val isAdminRotationRequired by viewModel.adminRotationRequired.collectAsStateWithLifecycle()
    val remainingAdminLockSeconds by viewModel.remainingAdminLockSeconds.collectAsStateWithLifecycle()
    val vaultBruteForceRemainingSeconds by viewModel.vaultBruteForceRemainingSeconds.collectAsStateWithLifecycle()
    val adminAuthError by viewModel.adminAuthError.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    var showProfileSheet by remember { mutableStateOf(false) }

    BackHandler(enabled = selectedTab != EduSphereTab.HOME) {
        viewModel.selectTab(EduSphereTab.HOME)
    }

    LaunchedEffect(statusBanner) {
        val message = statusBanner
        if (!message.isNullOrBlank()) {
            snackbarHostState.showSnackbar(message)
            viewModel.clearStatusBanner()
        }
    }

    val account = (accountState as? UiState.Success)?.data
    val role = account?.parsedRole ?: UserRole.STUDENT
    val canAccessConsole = role in setOf(UserRole.SUPER_ADMIN, UserRole.PRINCIPAL)

    val handleSignOut: () -> Unit = {
        showProfileSheet = false
        viewModel.lockAdminVault()
        signOut(credentialManager = credentialManager, scope = scope)
    }

    val isBootstrapSuperAdmin = com.example.security.RbacMiddleware.isBootstrappedSuperAdminEmail(currentUserEmail) ||
        com.example.security.RbacMiddleware.isBootstrappedSuperAdminEmail(account?.email)

    // Strict RBAC Gate: Block Loading / Pending / Suspended accounts from accessing any school routes
    when (val accState = accountState) {
        is UiState.Loading -> {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator()
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = if (isBootstrapSuperAdmin) {
                            "Activating Super Admin Console..."
                        } else {
                            "Verifying authenticated role..."
                        },
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
            return
        }
        is UiState.Error -> {
            AccountGateCard(
                icon = Icons.Rounded.Lock,
                title = "Authentication Verification Failed",
                subtitle = accState.message,
                email = currentUserEmail,
                onRetry = viewModel::retryAccountInit,
                onSignOut = handleSignOut
            )
            return
        }
        is UiState.Success -> {
            if (isBootstrapSuperAdmin && (account == null || account.parsedRole != UserRole.SUPER_ADMIN || account.parsedStatus != AccountStatus.ACTIVE)) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator()
                        Spacer(modifier = Modifier.height(12.dp))
                        Text("Activating permanent Super Admin access...", style = MaterialTheme.typography.bodyMedium)
                    }
                }
                return
            }
            if (account == null || account.parsedStatus == AccountStatus.PENDING) {
                AccountGateCard(
                    icon = Icons.Rounded.HourglassTop,
                    title = "Account Pending Approval",
                    subtitle = "Your account (${account?.email ?: currentUserEmail}) is registered as Student (Pending). A Principal or Super Admin must approve your access before school data becomes available.",
                    email = account?.email ?: currentUserEmail,
                    onSignOut = handleSignOut
                )
                return
            }
            if (account.parsedStatus == AccountStatus.SUSPENDED) {
                AccountGateCard(
                    icon = Icons.Rounded.Lock,
                    title = "Account Suspended",
                    subtitle = "This account has been suspended by a Super Admin.",
                    email = account.email,
                    onSignOut = handleSignOut
                )
                return
            }
        }
    }

    val verifiedAccount = account

    val destinations = remember(role) {
        buildList {
            add(
                NavDestination(
                    tab = EduSphereTab.HOME,
                    labelRes = R.string.nav_home,
                    selectedIcon = Icons.Rounded.Home,
                    unselectedIcon = Icons.Outlined.Home,
                    testTag = "nav_home"
                )
            )
            if (role != UserRole.PARENT) {
                add(
                    NavDestination(
                        tab = EduSphereTab.ATTENDANCE,
                        labelRes = R.string.nav_attendance,
                        selectedIcon = Icons.Rounded.FaceRetouchingNatural,
                        unselectedIcon = Icons.Outlined.FaceRetouchingNatural,
                        testTag = "nav_attendance"
                    )
                )
            }
            add(
                NavDestination(
                    tab = EduSphereTab.LOST_FOUND,
                    labelRes = R.string.nav_lost_found,
                    selectedIcon = Icons.Rounded.Inventory2,
                    unselectedIcon = Icons.Outlined.Inventory2,
                    testTag = "nav_lost_found"
                )
            )
            add(
                NavDestination(
                    tab = EduSphereTab.SCHOOL_HUB,
                    labelRes = R.string.nav_hub,
                    selectedIcon = Icons.Rounded.School,
                    unselectedIcon = Icons.Outlined.School,
                    testTag = "nav_school_hub"
                )
            )
            add(
                NavDestination(
                    tab = EduSphereTab.AI_TUTOR,
                    labelRes = R.string.nav_ai,
                    selectedIcon = Icons.Rounded.AutoAwesome,
                    unselectedIcon = Icons.Outlined.AutoAwesome,
                    testTag = "nav_ai_tutor"
                )
            )
        }
    }

    val attendanceCount = (attendanceState as? UiState.Success)?.data?.size ?: 0
    val hwList = (homeworkState as? UiState.Success)?.data.orEmpty()
    val hwProg = (homeworkProgressState as? UiState.Success)?.data.orEmpty()
    val pendingHwCount = hwList.count { hwProg[it.id] != true }
    val noticeList = (noticesState as? UiState.Success)?.data.orEmpty()
    val noticeAcks = (noticeAcksState as? UiState.Success)?.data.orEmpty()
    val openNoticeCount = noticeList.count { noticeAcks[it.id] != true }

    val schoolContextSummary = "User: ${verifiedAccount.fullName}, " +
        "Role: ${verifiedAccount.parsedRole.label}, " +
        "Class: ${verifiedAccount.gradeClass}, " +
        "Attendance logs: $attendanceCount, Pending homework: $pendingHwCount, Unread notices: $openNoticeCount."

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavigationRail = maxWidth >= 600.dp
        val railDestinations = remember(destinations, canAccessConsole) {
            if (canAccessConsole) {
                destinations + NavDestination(
                    tab = EduSphereTab.ADMIN_CONSOLE,
                    labelRes = R.string.nav_admin,
                    selectedIcon = Icons.Rounded.AdminPanelSettings,
                    unselectedIcon = Icons.Outlined.AdminPanelSettings,
                    testTag = "nav_admin_console"
                )
            } else {
                destinations
            }
        }

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background
                    ),
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(30.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.School,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.size(17.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = stringResource(R.string.app_name),
                                style = MaterialTheme.typography.titleLarge
                            )
                        }
                    },
                    actions = {
                        if (canAccessConsole) {
                            IconButton(
                                onClick = { viewModel.selectTab(EduSphereTab.ADMIN_CONSOLE) },
                                modifier = Modifier.testTag("topbar_admin_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AdminPanelSettings,
                                    contentDescription = stringResource(R.string.nav_admin),
                                    tint = if (selectedTab == EduSphereTab.ADMIN_CONSOLE) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            }
                        }
                        IconButton(
                            onClick = { showProfileSheet = true },
                            modifier = Modifier.testTag("profile_menu_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AccountCircle,
                                contentDescription = stringResource(R.string.cd_user_avatar),
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    }
                )
            },
            bottomBar = {
                if (!useNavigationRail) {
                    NavigationBar(windowInsets = WindowInsets.navigationBars) {
                        destinations.forEach { dest ->
                            val isSelected = selectedTab == dest.tab
                            NavigationBarItem(
                                selected = isSelected,
                                onClick = { viewModel.selectTab(dest.tab) },
                                icon = {
                                    Icon(
                                        imageVector = if (isSelected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = stringResource(dest.labelRes)
                                    )
                                },
                                label = {
                                    Text(
                                        text = stringResource(dest.labelRes),
                                        maxLines = 1
                                    )
                                },
                                modifier = Modifier.testTag(dest.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavigationRail) {
                    NavigationRail(modifier = Modifier.fillMaxHeight()) {
                        railDestinations.forEach { dest ->
                            val isSelected = selectedTab == dest.tab
                            NavigationRailItem(
                                selected = isSelected,
                                onClick = { viewModel.selectTab(dest.tab) },
                                icon = {
                                    Icon(
                                        imageVector = if (isSelected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = stringResource(dest.labelRes)
                                    )
                                },
                                label = { Text(stringResource(dest.labelRes)) },
                                modifier = Modifier.testTag(dest.testTag)
                            )
                        }
                    }
                }

                Box(
                    contentAlignment = Alignment.TopCenter,
                    modifier = Modifier.fillMaxSize()
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .widthIn(max = 880.dp)
                    ) {
                        when (selectedTab) {
                            EduSphereTab.HOME -> HomeDashboardScreen(
                                accountState = accountState,
                                studentProfilesState = studentProfilesState,
                                attendanceState = attendanceState,
                                lostFoundState = lostFoundState,
                                noticesState = noticesState,
                                noticeAcksState = noticeAcksState,
                                homeworkState = homeworkState,
                                homeworkProgressState = homeworkProgressState,
                                teacherMessagesState = teacherMessagesState,
                                schoolSettingsState = schoolSettingsState,
                                isBusy = isBusy,
                                onNavigateTab = viewModel::selectTab,
                                onAskAi = viewModel::openAiTutorWithPrompt,
                                onSendTeacherMessage = viewModel::sendTeacherMessage,
                                onReplyTeacherMessage = viewModel::replyToTeacherMessage,
                                onRegisterStudent = viewModel::registerStudentWithFiveFaces,
                                onCreateColleagueTeacher = { email, fullName, gradeClass, section ->
                                    viewModel.createAccountInvite(
                                        email = email,
                                        fullName = fullName,
                                        role = UserRole.TEACHER,
                                        grantTeacherDelegation = false,
                                        gradeClass = gradeClass,
                                        section = section,
                                        studentCode = "",
                                        linkedStudentIds = emptyList(),
                                        assignedClasses = listOf("$gradeClass • $section")
                                    )
                                }
                            )
                            EduSphereTab.ATTENDANCE -> AttendanceScreen(
                                accountState = accountState,
                                studentProfilesState = studentProfilesState,
                                attendanceState = attendanceState,
                                schoolSettingsState = schoolSettingsState,
                                isBusy = isBusy,
                                onMarkAttendance = viewModel::markAttendanceForStudentProfile,
                                onRegisterStudent = viewModel::registerStudentWithFiveFaces,
                                onUpdateStudent = viewModel::updateStudentProfile
                            )
                            EduSphereTab.LOST_FOUND -> LostFoundScreen(
                                accountState = accountState,
                                lostFoundState = lostFoundState,
                                isBusy = isBusy,
                                onReportItem = viewModel::reportLostFound,
                                onClaimWithVerification = viewModel::claimLostFoundItemWithVerification,
                                onMarkReturned = viewModel::markLostFoundReturned,
                                onDeleteItem = viewModel::deleteLostFoundItem
                            )
                            EduSphereTab.SCHOOL_HUB -> SchoolHubScreen(
                                accountState = accountState,
                                noticesState = noticesState,
                                noticeAcksState = noticeAcksState,
                                homeworkState = homeworkState,
                                homeworkProgressState = homeworkProgressState,
                                isBusy = isBusy,
                                onAddNotice = viewModel::addNotice,
                                onToggleNoticeAck = viewModel::toggleNoticeAcknowledged,
                                onAddHomework = viewModel::addHomework,
                                onToggleHomeworkDone = viewModel::toggleHomeworkCompleted,
                                onAskAiTutor = viewModel::openAiTutorWithPrompt
                            )
                            EduSphereTab.ADMIN_CONSOLE -> AdminConsoleScreen(
                                accountState = accountState,
                                managedUsersState = managedUsersState,
                                studentProfilesState = studentProfilesState,
                                invitesState = invitesState,
                                attendanceState = attendanceState,
                                lostFoundState = lostFoundState,
                                auditLogsState = auditLogsState,
                                schoolSettingsState = schoolSettingsState,
                                isAdminVaultConfigured = isAdminVaultConfigured,
                                isAdminUnlocked = isAdminUnlocked,
                                isRotationRequired = isAdminRotationRequired,
                                remainingLockSeconds = remainingAdminLockSeconds,
                                vaultLockoutSeconds = vaultBruteForceRemainingSeconds,
                                adminAuthError = adminAuthError,
                                isBusy = isBusy,
                                onClearAdminError = viewModel::clearAdminAuthError,
                                onSetupAdminVault = viewModel::setupAdminVault,
                                onUnlockAdminVault = viewModel::unlockAdminVault,
                                onRotateVaultPassword = viewModel::rotateAdminVaultPassword,
                                onLockAdminVault = viewModel::lockAdminVault,
                                onTouchAdminSession = viewModel::touchAdminSession,
                                onCreateInvite = viewModel::createAccountInvite,
                                onDeleteInvite = viewModel::deleteInvite,
                                onUpdateUser = viewModel::updateUserAccount,
                                onDeleteUser = viewModel::deleteUserAccountBySuperAdmin,
                                onResetUserAccess = viewModel::resetUserAccessBySuperAdmin,
                                onRegisterStudent = viewModel::registerStudentWithFiveFaces,
                                onUpdateStudent = viewModel::updateStudentProfile,
                                onSaveSettings = viewModel::updateSchoolSettings
                            )
                            EduSphereTab.AI_TUTOR -> AiTutorScreen(
                                aiViewModel = aiViewModel,
                                prefilledPrompt = prefilledPrompt,
                                onConsumePrefilledPrompt = viewModel::consumePrefilledAiPrompt,
                                schoolContextSummary = schoolContextSummary
                            )
                        }
                    }
                }
            }
        }
    }

    if (showProfileSheet) {
        ProfileSheet(
            account = verifiedAccount,
            themeMode = themeMode,
            isBusy = isBusy,
            onDismiss = { showProfileSheet = false },
            onChangeThemeMode = onChangeThemeMode,
            onSaveName = viewModel::updateOwnName,
            onOpenAdminConsole = if (canAccessConsole) {
                { viewModel.selectTab(EduSphereTab.ADMIN_CONSOLE) }
            } else null,
            onSignOut = handleSignOut
        )
    }
}

@Composable
private fun AccountGateCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    email: String,
    onRetry: (() -> Unit)? = null,
    onSignOut: () -> Unit
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp)
    ) {
        Card(
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            modifier = Modifier.widthIn(max = 460.dp)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(24.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(64.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(32.dp))
                    }
                }
                Text(title, style = MaterialTheme.typography.titleLarge)
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (email.isNotBlank()) {
                    Text(
                        text = "Signed in as: $email",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                if (onRetry != null) {
                    androidx.compose.material3.Button(
                        onClick = onRetry,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("retry_auth_btn")
                    ) {
                        Text("Retry Verification")
                    }
                }
                OutlinedButton(
                    onClick = onSignOut,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("pending_sign_out_btn")
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.sign_out))
                }
            }
        }
    }
}
