package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Assignment
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.FaceRetouchingNatural
import androidx.compose.material.icons.rounded.FamilyRestroom
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.MailOutline
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.core.UiState
import com.example.data.AttendanceRecord
import com.example.data.AttendanceStatus
import com.example.data.HomeworkItem
import com.example.data.LostFoundItem
import com.example.data.MessageStatus
import com.example.data.SchoolNotice
import com.example.data.SchoolSettings
import com.example.data.StudentProfile
import com.example.data.TeacherMessage
import com.example.data.UserAccount
import com.example.data.UserRole
import com.example.ui.EduSphereTab
import com.example.ui.components.WeeklyAttendanceChartCard
import com.example.ui.theme.AmberOnWarningContainer
import com.example.ui.theme.AmberWarningContainer
import com.example.ui.theme.EmeraldOnSuccessContainer
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.EmeraldSuccessContainer

@Composable
fun HomeDashboardScreen(
    accountState: UiState<UserAccount?>,
    studentProfilesState: UiState<List<StudentProfile>>,
    attendanceState: UiState<List<AttendanceRecord>>,
    lostFoundState: UiState<List<LostFoundItem>>,
    noticesState: UiState<List<SchoolNotice>>,
    noticeAcksState: UiState<Map<String, Boolean>>,
    homeworkState: UiState<List<HomeworkItem>>,
    homeworkProgressState: UiState<Map<String, Boolean>>,
    teacherMessagesState: UiState<List<TeacherMessage>>,
    schoolSettingsState: UiState<SchoolSettings?>,
    isBusy: Boolean,
    onNavigateTab: (EduSphereTab) -> Unit,
    onAskAi: (String) -> Unit,
    onSendTeacherMessage: (child: StudentProfile, subject: String, message: String) -> Unit,
    onReplyTeacherMessage: (messageId: String, reply: String) -> Unit,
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
    onCreateColleagueTeacher: (
        email: String,
        fullName: String,
        gradeClass: String,
        section: String
    ) -> Unit
) {
    val account = (accountState as? UiState.Success)?.data
    val profiles = (studentProfilesState as? UiState.Success)?.data.orEmpty()
    val attendance = (attendanceState as? UiState.Success)?.data.orEmpty()
    val lostFound = (lostFoundState as? UiState.Success)?.data.orEmpty()
    val notices = (noticesState as? UiState.Success)?.data.orEmpty()
    val noticeAcks = (noticeAcksState as? UiState.Success)?.data.orEmpty()
    val homework = (homeworkState as? UiState.Success)?.data.orEmpty()
    val homeworkProgress = (homeworkProgressState as? UiState.Success)?.data.orEmpty()
    val messages = (teacherMessagesState as? UiState.Success)?.data.orEmpty()
    val settings = (schoolSettingsState as? UiState.Success)?.data
    val allowDelegationPolicy = settings?.allowTeacherDelegationPolicy ?: true

    val activeRole = account?.parsedRole ?: UserRole.STUDENT
    val displayName = account?.fullName?.ifBlank { "Member" } ?: "Member"
    val assignedClasses = account?.assignedClasses.orEmpty()
    val isStaff = account?.isStaff == true

    // Parent linked child selection
    var selectedChildId by remember(profiles) { mutableStateOf(profiles.firstOrNull()?.id) }
    val selectedChild = profiles.firstOrNull { it.id == selectedChildId } ?: profiles.firstOrNull()

    val scopedAttendance = remember(attendance, activeRole, selectedChild) {
        if (activeRole == UserRole.PARENT && selectedChild != null) {
            attendance.filter {
                it.studentProfileId == selectedChild.id ||
                    (selectedChild.studentUserId.isNotBlank() && it.studentUserId == selectedChild.studentUserId)
            }
        } else {
            attendance
        }
    }

    val totalAttendance = scopedAttendance.size
    val presentOrLate = scopedAttendance.count {
        it.parsedStatus == AttendanceStatus.PRESENT || it.parsedStatus == AttendanceStatus.LATE
    }
    val attendancePct = if (totalAttendance == 0) 0f else presentOrLate.toFloat() / totalAttendance.toFloat()

    val completedHomework = homework.count { homeworkProgress[it.id] == true }
    val pendingHomework = homework.size - completedHomework
    val unreadNotices = notices.count { noticeAcks[it.id] != true }
    val openLostFound = lostFound.count { it.isActiveOpen }

    var showContactTeacherDialog by remember { mutableStateOf(false) }
    var replyingToMessage by remember { mutableStateOf<TeacherMessage?>(null) }
    var showRegisterStudentSheet by remember { mutableStateOf(false) }
    var showInviteTeacherDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Verified Identity Header (Zero Role Switching)
        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = when (activeRole) {
                            UserRole.SUPER_ADMIN -> "Super Admin • $displayName"
                            UserRole.PRINCIPAL -> "Principal • $displayName"
                            UserRole.TEACHER -> "Faculty Portal • $displayName"
                            UserRole.PARENT -> "Parent Portal • $displayName"
                            UserRole.STUDENT -> "Welcome back, $displayName"
                        },
                        style = MaterialTheme.typography.headlineSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${settings?.schoolName ?: account?.schoolName ?: "Oakridge Smart Academy"} • ${account?.gradeClass ?: activeRole.label}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Surface(
                    color = EmeraldSuccessContainer,
                    shape = CircleShape
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.VerifiedUser,
                            contentDescription = null,
                            tint = EmeraldSuccess,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = activeRole.label,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = EmeraldOnSuccessContainer
                        )
                    }
                }
            }
        }

        // Hero Campus Banner
        item {
            Card(
                shape = RoundedCornerShape(22.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(modifier = Modifier.height(166.dp).fillMaxWidth()) {
                    AsyncImage(
                        model = R.drawable.img_school_hero_banner_1796450355882,
                        contentDescription = stringResource(R.string.cd_hero_banner),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(
                                        Color(0xE60B1E54),
                                        Color(0x990B1E54),
                                        Color(0x330B1E54)
                                    )
                                )
                            )
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(18.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = when (activeRole) {
                                    UserRole.SUPER_ADMIN -> "System Governance & Security"
                                    UserRole.PRINCIPAL -> "Campus Leadership & Faculty"
                                    UserRole.TEACHER -> "Classroom & Biometric Hub"
                                    UserRole.PARENT -> "Child Progress & Safety"
                                    UserRole.STUDENT -> "Your Smart School Day"
                                },
                                style = MaterialTheme.typography.titleLarge,
                                color = Color.White
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = when (activeRole) {
                                    UserRole.SUPER_ADMIN -> "Full user governance, vault resets, security settings & audit logs"
                                    UserRole.PRINCIPAL -> "Onboard teachers, register student faces & review campus reports"
                                    UserRole.TEACHER -> if (assignedClasses.isEmpty()) {
                                        "Register students (5 faces), mark attendance & publish homework"
                                    } else {
                                        "Classes: ${assignedClasses.joinToString()}"
                                    }
                                    UserRole.PARENT -> selectedChild?.let {
                                        "Viewing ${it.fullName} (Roll ${it.rollNumber}) • ${it.gradeClass}-${it.section}"
                                    } ?: "Awaiting link to student profile"
                                    UserRole.STUDENT -> "${account?.studentCode ?: ""} • Verified campus access"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFFDCE4FF),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            when (activeRole) {
                                UserRole.SUPER_ADMIN, UserRole.PRINCIPAL -> {
                                    Button(
                                        onClick = { onNavigateTab(EduSphereTab.ADMIN_CONSOLE) },
                                        shape = RoundedCornerShape(12.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = Color.White,
                                            contentColor = Color(0xFF0A1D52)
                                        ),
                                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                        modifier = Modifier.testTag("hero_admin_console_btn")
                                    ) {
                                        Icon(
                                            imageVector = if (activeRole == UserRole.SUPER_ADMIN) Icons.Rounded.AdminPanelSettings else Icons.Rounded.School,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = if (activeRole == UserRole.SUPER_ADMIN) "Super Admin Console" else "Principal Console",
                                            style = MaterialTheme.typography.labelLarge
                                        )
                                    }
                                }
                                UserRole.PARENT -> {
                                    Button(
                                        onClick = { showContactTeacherDialog = true },
                                        enabled = selectedChild != null,
                                        shape = RoundedCornerShape(12.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = Color.White,
                                            contentColor = Color(0xFF0A1D52)
                                        ),
                                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                        modifier = Modifier.testTag("hero_contact_teacher_btn")
                                    ) {
                                        Icon(Icons.Rounded.MailOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Contact Teacher", style = MaterialTheme.typography.labelLarge)
                                    }
                                }
                                UserRole.TEACHER, UserRole.STUDENT -> {
                                    Button(
                                        onClick = { onNavigateTab(EduSphereTab.ATTENDANCE) },
                                        shape = RoundedCornerShape(12.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = Color.White,
                                            contentColor = Color(0xFF0A1D52)
                                        ),
                                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                        modifier = Modifier.testTag("hero_face_checkin_btn")
                                    ) {
                                        Icon(Icons.Rounded.FaceRetouchingNatural, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = if (activeRole == UserRole.TEACHER) "Scan Attendance" else "My Attendance",
                                            style = MaterialTheme.typography.labelLarge
                                        )
                                    }
                                }
                            }
                        }

                        AttendanceRing(
                            percentage = attendancePct,
                            hasData = totalAttendance > 0
                        )
                    }
                }
            }
        }

        // Staff Quick Onboarding Card (5-Face Student Registration + Policy-Checked Delegated Teacher Onboarding)
        if (isStaff) {
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("Quick Onboarding & Face Enrollment", style = MaterialTheme.typography.titleSmall)
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Button(
                                onClick = { showRegisterStudentSheet = true },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("home_register_student_btn")
                            ) {
                                Icon(Icons.Rounded.FaceRetouchingNatural, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Add Student (5 Photos)", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            if (activeRole == UserRole.TEACHER && account.canCreateTeachers && allowDelegationPolicy) {
                                OutlinedButton(
                                    onClick = { showInviteTeacherDialog = true },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("teacher_create_teacher_btn")
                                ) {
                                    Icon(Icons.Rounded.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Add Teacher", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Parent Linked Children Selector & Warning if unlinked
        if (activeRole == UserRole.PARENT) {
            item {
                if (profiles.isEmpty()) {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = AmberWarningContainer),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text(
                                text = "No Linked Student Profile Yet",
                                style = MaterialTheme.typography.titleSmall,
                                color = AmberOnWarningContainer
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Ask your Principal or Super Admin to link your Parent account to your child's Student Profile to view attendance and contact teachers.",
                                style = MaterialTheme.typography.bodySmall,
                                color = AmberOnWarningContainer
                            )
                        }
                    }
                } else {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(profiles, key = { it.id }) { child ->
                            FilterChip(
                                selected = selectedChild?.id == child.id,
                                onClick = { selectedChildId = child.id },
                                label = { Text("${child.fullName} (Roll ${child.rollNumber})") }
                            )
                        }
                    }
                }
            }
        }

        // 2x2 Quick Metric Grid
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    DashboardMetricCard(
                        title = "Attendance",
                        value = if (totalAttendance == 0) "—" else "${(attendancePct * 100).toInt()}%",
                        subtitle = "$presentOrLate of $totalAttendance sessions",
                        icon = Icons.Rounded.FaceRetouchingNatural,
                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                        modifier = Modifier.weight(1f),
                        onClick = {
                            if (activeRole != UserRole.PARENT) {
                                onNavigateTab(EduSphereTab.ATTENDANCE)
                            }
                        }
                    )
                    DashboardMetricCard(
                        title = "Homework",
                        value = "$pendingHomework",
                        subtitle = "$completedHomework completed",
                        icon = Icons.AutoMirrored.Rounded.Assignment,
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.65f),
                        modifier = Modifier.weight(1f),
                        onClick = { onNavigateTab(EduSphereTab.SCHOOL_HUB) }
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    DashboardMetricCard(
                        title = "Notices",
                        value = "$unreadNotices",
                        subtitle = "${notices.size} total posted",
                        icon = Icons.Rounded.NotificationsActive,
                        containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                        modifier = Modifier.weight(1f),
                        onClick = { onNavigateTab(EduSphereTab.SCHOOL_HUB) }
                    )
                    DashboardMetricCard(
                        title = "Lost & Found",
                        value = "$openLostFound",
                        subtitle = "Active campus items",
                        icon = Icons.Rounded.Inventory2,
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.weight(1f),
                        onClick = { onNavigateTab(EduSphereTab.LOST_FOUND) }
                    )
                }
            }
        }

        // Weekly Attendance Chart Snippet
        if (scopedAttendance.isNotEmpty()) {
            item {
                WeeklyAttendanceChartCard(attendance = scopedAttendance)
            }
        }

        // Parent <-> Teacher Messages Section
        if (activeRole == UserRole.PARENT || isStaff) {
            item {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.MailOutline, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (activeRole == UserRole.PARENT) "Messages to Teachers" else "Parent Messages (${messages.size})",
                                    style = MaterialTheme.typography.titleMedium
                                )
                            }
                            if (activeRole == UserRole.PARENT && selectedChild != null) {
                                TextButton(onClick = { showContactTeacherDialog = true }) {
                                    Text("New Message")
                                }
                            }
                        }

                        if (messages.isEmpty()) {
                            Text(
                                text = if (activeRole == UserRole.PARENT) {
                                    "No messages sent yet. Use Contact Teacher to reach your child's faculty."
                                } else {
                                    "Parent inquiries will appear here for staff replies."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            Spacer(modifier = Modifier.height(8.dp))
                            messages.take(4).forEach { msg ->
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 4.dp)
                                ) {
                                    Column(modifier = Modifier.padding(12.dp)) {
                                        Row(
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text(
                                                text = "${msg.subject} • ${msg.studentName}",
                                                style = MaterialTheme.typography.labelLarge,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Text(
                                                text = msg.parsedStatus.label,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (msg.parsedStatus == MessageStatus.REPLIED) EmeraldSuccess else MaterialTheme.colorScheme.tertiary
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(msg.message, style = MaterialTheme.typography.bodySmall)
                                        val reply = msg.teacherReply
                                        if (!reply.isNullOrBlank()) {
                                            Spacer(modifier = Modifier.height(6.dp))
                                            Text(
                                                text = "Reply (${msg.repliedByName ?: "Faculty"}): $reply",
                                                style = MaterialTheme.typography.bodySmall,
                                                fontWeight = FontWeight.Medium,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        } else if (isStaff) {
                                            Spacer(modifier = Modifier.height(6.dp))
                                            OutlinedButton(
                                                onClick = { replyingToMessage = msg },
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                            ) {
                                                Text("Reply to Parent", style = MaterialTheme.typography.labelSmall)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Academic Snapshot & AI Briefing
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.FamilyRestroom, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Academic & Attendance Snapshot", style = MaterialTheme.typography.titleMedium)
                        }
                        Text(
                            text = selectedChild?.rollNumber ?: account?.studentCode ?: "",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    val hwProgress = if (homework.isEmpty()) 0f else completedHomework.toFloat() / homework.size.toFloat()
                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Homework Progress", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("${(hwProgress * 100).toInt()}%", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    LinearProgressIndicator(
                        progress = { hwProgress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(CircleShape)
                    )

                    Spacer(modifier = Modifier.height(14.dp))
                    OutlinedButton(
                        onClick = {
                            val targetLabel = selectedChild?.fullName ?: displayName
                            val summaryPrompt = buildString {
                                append("Give me a concise ${activeRole.label} briefing for $targetLabel. ")
                                append("Attendance: $presentOrLate/$totalAttendance sessions. ")
                                append("Pending homework: $pendingHomework items. ")
                                append("Unread notices: $unreadNotices. ")
                                append("Provide encouraging insights and top 3 priorities for today.")
                            }
                            onAskAi(summaryPrompt)
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ai_parent_briefing_btn")
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Generate AI School Briefing")
                    }
                }
            }
        }

        // Latest Attendance Preview
        if (scopedAttendance.isNotEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("Recent Attendance Records", style = MaterialTheme.typography.titleMedium)
                        Spacer(modifier = Modifier.height(10.dp))
                        scopedAttendance.take(4).forEach { record ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 6.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = EmeraldSuccess, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column {
                                        Text(
                                            text = "${record.studentName} • ${record.subject}",
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${record.dateLabel} • Marked by ${record.markedByName}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Surface(color = EmeraldSuccessContainer, shape = CircleShape) {
                                    Text(
                                        text = record.parsedStatus.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = EmeraldOnSuccessContainer,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showRegisterStudentSheet && isStaff) {
        StudentRegistrationSheet(
            defaultClass = assignedClasses.firstOrNull() ?: "Grade 10",
            defaultSection = account.section.ifBlank { "A" },
            isBusy = isBusy,
            onDismiss = { showRegisterStudentSheet = false },
            onRegisterStudent = { fullName, roll, grade, sec, pName, pEmail, pPhone, sEmail, encodings, metadata ->
                onRegisterStudent(fullName, roll, grade, sec, pName, pEmail, pPhone, sEmail, encodings, metadata)
                showRegisterStudentSheet = false
            }
        )
    }

    if (showInviteTeacherDialog && activeRole == UserRole.TEACHER && account?.canCreateTeachers == true && allowDelegationPolicy) {
        var tEmail by remember { mutableStateOf("") }
        var tName by remember { mutableStateOf("") }
        var tClass by remember { mutableStateOf("Grade 10") }
        var tSection by remember { mutableStateOf("A") }
        AlertDialog(
            onDismissRequest = { showInviteTeacherDialog = false },
            title = { Text("Invite Colleague Teacher") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Your account was granted onboarding delegation by a Principal/Super Admin. Invited colleague Teachers receive standard classroom & student-registration access.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = tEmail,
                        onValueChange = { tEmail = it },
                        label = { Text("Teacher Google Email") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = tName,
                        onValueChange = { tName = it },
                        label = { Text("Teacher Full Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = tClass,
                            onValueChange = { tClass = it },
                            label = { Text("Class") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = tSection,
                            onValueChange = { tSection = it },
                            label = { Text("Section") },
                            singleLine = true,
                            modifier = Modifier.weight(0.65f)
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onCreateColleagueTeacher(tEmail, tName, tClass, tSection)
                        showInviteTeacherDialog = false
                    },
                    enabled = !isBusy && tEmail.contains("@") && tName.isNotBlank()
                ) {
                    Text("Send Teacher Invite")
                }
            },
            dismissButton = {
                TextButton(onClick = { showInviteTeacherDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showContactTeacherDialog && selectedChild != null) {
        var subject by remember { mutableStateOf("") }
        var body by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showContactTeacherDialog = false },
            title = { Text("Contact Teacher • ${selectedChild.fullName}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = subject,
                        onValueChange = { subject = it },
                        label = { Text("Subject") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = body,
                        onValueChange = { body = it },
                        label = { Text("Message") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSendTeacherMessage(selectedChild, subject, body)
                        showContactTeacherDialog = false
                    },
                    enabled = !isBusy && subject.isNotBlank() && body.isNotBlank()
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Send")
                }
            },
            dismissButton = {
                TextButton(onClick = { showContactTeacherDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    val replyTarget = replyingToMessage
    if (replyTarget != null) {
        var replyText by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { replyingToMessage = null },
            title = { Text("Reply to ${replyTarget.parentName}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Re: ${replyTarget.subject} (${replyTarget.studentName})",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = replyText,
                        onValueChange = { replyText = it },
                        label = { Text("Faculty Reply") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onReplyTeacherMessage(replyTarget.id, replyText)
                        replyingToMessage = null
                    },
                    enabled = !isBusy && replyText.isNotBlank()
                ) {
                    Text("Send Reply")
                }
            },
            dismissButton = {
                TextButton(onClick = { replyingToMessage = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun AttendanceRing(percentage: Float, hasData: Boolean) {
    val trackColor = Color.White.copy(alpha = 0.22f)
    val arcColor = Color(0xFF4FD1C5)
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.size(82.dp)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokeWidth = 8.dp.toPx()
            val inset = strokeWidth / 2f
            val arcSize = Size(size.width - strokeWidth, size.height - strokeWidth)
            drawArc(
                color = trackColor,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            )
            drawArc(
                color = arcColor,
                startAngle = -90f,
                sweepAngle = if (hasData) 360f * percentage.coerceIn(0f, 1f) else 0f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = if (hasData) "${(percentage * 100).toInt()}%" else "—",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
            Text(
                text = "Attend",
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFFDCE4FF)
            )
        }
    }
}

@Composable
private fun DashboardMetricCard(
    title: String,
    value: String,
    subtitle: String,
    icon: ImageVector,
    containerColor: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        modifier = modifier.clickable(onClick = onClick)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
