package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Rect
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.mlkit.vision.MlKitAnalyzer
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FaceRetouchingNatural
import androidx.compose.material.icons.rounded.HowToReg
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.core.FaceEncodingUtils
import com.example.core.UiState
import com.example.data.AttendanceRecord
import com.example.data.AttendanceStatus
import com.example.data.SchoolSettings
import com.example.data.StudentProfile
import com.example.data.UserAccount
import com.example.data.VerificationMethod
import com.example.ui.theme.AmberOnWarningContainer
import com.example.ui.theme.AmberWarningContainer
import com.example.ui.theme.CrimsonAlertContainer
import com.example.ui.theme.CrimsonOnAlertContainer
import com.example.ui.theme.EmeraldOnSuccessContainer
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.EmeraldSuccessContainer
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class DetectedFaceSnapshot(
    val boundingBox: Rect,
    val signature: String,
    val livenessOk: Boolean,
    val qualityWarning: String?,
    val confidence: Double
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AttendanceScreen(
    accountState: UiState<UserAccount?>,
    studentProfilesState: UiState<List<StudentProfile>>,
    attendanceState: UiState<List<AttendanceRecord>>,
    schoolSettingsState: UiState<SchoolSettings?>,
    isBusy: Boolean,
    onMarkAttendance: (
        targetStudent: StudentProfile,
        subject: String,
        status: AttendanceStatus,
        confidence: Double,
        method: VerificationMethod
    ) -> Unit,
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
    ) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val account = (accountState as? UiState.Success)?.data
    val profiles = (studentProfilesState as? UiState.Success)?.data.orEmpty()
    val records = (attendanceState as? UiState.Success)?.data.orEmpty()
    val settings = (schoolSettingsState as? UiState.Success)?.data
    val matchThreshold = settings?.faceMatchThreshold ?: 0.85

    val canMarkAttendance = account?.isStaff == true

    var showRegistrationSheet by remember { mutableStateOf(false) }
    var editingProfile by remember { mutableStateOf<StudentProfile?>(null) }

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.CAMERA
            ) == PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
    }

    val subjects = remember(account) {
        val base = listOf(
            "Morning Homeroom",
            "Mathematics • Calculus",
            "Physics Lab",
            "Computer Science",
            "English Literature"
        )
        if (!account?.assignedClasses.isNullOrEmpty()) {
            (account.assignedClasses + base).distinct()
        } else {
            base
        }
    }
    var selectedSubject by remember(subjects) { mutableStateOf(subjects.first()) }
    var studentMenuExpanded by remember { mutableStateOf(false) }
    var subjectMenuExpanded by remember { mutableStateOf(false) }

    var selectedStudent by remember(profiles) { mutableStateOf(profiles.firstOrNull()) }
    var selectedStatus by remember { mutableStateOf(AttendanceStatus.PRESENT) }

    var useFrontCamera by remember { mutableStateOf(false) }
    var detectedFace by remember { mutableStateOf<DetectedFaceSnapshot?>(null) }
    var cameraError by remember { mutableStateOf<String?>(null) }
    var liveMatchScore by remember { mutableDoubleStateOf(0.0) }

    val todayPrefix = remember { SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date()) }
    val isDuplicateToday = remember(records, selectedStudent, selectedSubject) {
        val target = selectedStudent ?: return@remember false
        records.any { rec ->
            rec.studentProfileId == target.id &&
                rec.subject == selectedSubject &&
                rec.dateLabel.startsWith(todayPrefix)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (canMarkAttendance) "Face Recognition Attendance" else "My Attendance Record",
                        style = MaterialTheme.typography.headlineSmall
                    )
                    Text(
                        text = if (canMarkAttendance) {
                            "Threshold ${(matchThreshold * 100).toInt()}% • Matches 5 enrolled face angles"
                        } else {
                            "Read-only attendance log • Verified by Teachers, Principals & Super Admin"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        if (!canMarkAttendance) {
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(14.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "Only authorized Teachers, Principals, and Super Admins can mark attendance or register faces.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            // Staff Quick Register / Edit 5-Photo Student Buttons
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = { showRegistrationSheet = true },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("attendance_register_student_btn")
                    ) {
                        Icon(Icons.Rounded.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Register (5 Photos)")
                    }
                    if (selectedStudent != null) {
                        OutlinedButton(
                            onClick = { editingProfile = selectedStudent },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("attendance_edit_student_btn")
                        ) {
                            Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Edit Profile")
                        }
                    }
                }
            }

            // Staff Student & Subject Selector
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
                        ExposedDropdownMenuBox(
                            expanded = studentMenuExpanded,
                            onExpandedChange = { studentMenuExpanded = !studentMenuExpanded }
                        ) {
                            OutlinedTextField(
                                value = selectedStudent?.let { "${it.fullName} (Roll ${it.rollNumber} • ${it.gradeClass}-${it.section})" }
                                    ?: "Register a student above to begin",
                                onValueChange = {},
                                readOnly = true,
                                label = { Text("Select Registered Student") },
                                trailingIcon = {
                                    ExposedDropdownMenuDefaults.TrailingIcon(expanded = studentMenuExpanded)
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                            )
                            ExposedDropdownMenu(
                                expanded = studentMenuExpanded,
                                onDismissRequest = { studentMenuExpanded = false }
                            ) {
                                profiles.forEach { student ->
                                    DropdownMenuItem(
                                        text = { Text("${student.fullName} • Roll ${student.rollNumber} (${student.facePhotoCount} faces)") },
                                        onClick = {
                                            selectedStudent = student
                                            studentMenuExpanded = false
                                        }
                                    )
                                }
                            }
                        }

                        selectedStudent?.let { st ->
                            Surface(
                                color = EmeraldSuccessContainer,
                                shape = CircleShape
                            ) {
                                Text(
                                    text = "${st.facePhotoCount} Face Angles Enrolled • Parent: ${st.parentName}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = EmeraldOnSuccessContainer,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }

                        ExposedDropdownMenuBox(
                            expanded = subjectMenuExpanded,
                            onExpandedChange = { subjectMenuExpanded = !subjectMenuExpanded }
                        ) {
                            OutlinedTextField(
                                value = selectedSubject,
                                onValueChange = {},
                                readOnly = true,
                                label = { Text("Class / Period") },
                                trailingIcon = {
                                    ExposedDropdownMenuDefaults.TrailingIcon(expanded = subjectMenuExpanded)
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                            )
                            ExposedDropdownMenu(
                                expanded = subjectMenuExpanded,
                                onDismissRequest = { subjectMenuExpanded = false }
                            ) {
                                subjects.forEach { subject ->
                                    DropdownMenuItem(
                                        text = { Text(subject) },
                                        onClick = {
                                            selectedSubject = subject
                                            subjectMenuExpanded = false
                                        }
                                    )
                                }
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            AttendanceStatus.entries.forEach { st ->
                                FilterChip(
                                    selected = selectedStatus == st,
                                    onClick = { selectedStatus = st },
                                    label = { Text(st.label) }
                                )
                            }
                        }

                        if (isDuplicateToday && selectedStudent != null) {
                            Surface(
                                color = AmberWarningContainer,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.WarningAmber,
                                        contentDescription = null,
                                        tint = AmberOnWarningContainer,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "Duplicate Guard: Attendance already recorded today for ${selectedStudent?.fullName} in $selectedSubject.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = AmberOnWarningContainer
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // CameraX + ML Kit Face Scanner Card
            item {
                val faceSnapshot = detectedFace
                val matchPassed = faceSnapshot != null &&
                    faceSnapshot.livenessOk &&
                    FaceEncodingUtils.isMatchAboveThreshold(liveMatchScore, matchThreshold)

                Card(
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF0B1120)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        if (!hasCameraPermission) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 28.dp, horizontal = 12.dp)
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    modifier = Modifier.size(64.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Rounded.CameraAlt,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(30.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                    text = "Camera Access Needed for Face Attendance",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = Color.White
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "EduSphere matches live ML Kit facial geometry against all 5 registered student face encodings.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFF94A3B8)
                                )
                                Spacer(modifier = Modifier.height(16.dp))
                                Button(
                                    onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                                    modifier = Modifier.testTag("grant_camera_permission_btn")
                                ) {
                                    Text("Enable Camera Scanner")
                                }
                            }
                        } else {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(270.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(Color.Black)
                            ) {
                                FaceCameraPreview(
                                    useFrontCamera = useFrontCamera,
                                    enrolledEncodings = selectedStudent?.faceEncodings.orEmpty(),
                                    onFaceDetected = { snapshot, score ->
                                        detectedFace = snapshot
                                        liveMatchScore = score
                                    },
                                    onCameraError = { cameraError = it },
                                    lifecycleOwner = lifecycleOwner
                                )

                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    if (faceSnapshot != null) {
                                        val box = faceSnapshot.boundingBox
                                        val strokeColor = when {
                                            matchPassed -> Color(0xFF34D399)
                                            faceSnapshot.livenessOk -> Color(0xFFEF4444)
                                            else -> Color(0xFFFBBF24)
                                        }
                                        drawRect(
                                            color = strokeColor,
                                            topLeft = Offset(box.left.toFloat(), box.top.toFloat()),
                                            size = Size(box.width().toFloat(), box.height().toFloat()),
                                            style = Stroke(width = 3.dp.toPx())
                                        )
                                    } else {
                                        val rectW = size.width * 0.48f
                                        val rectH = size.height * 0.62f
                                        val left = (size.width - rectW) / 2f
                                        val top = (size.height - rectH) / 2f
                                        drawRect(
                                            color = Color.White.copy(alpha = 0.35f),
                                            topLeft = Offset(left, top),
                                            size = Size(rectW, rectH),
                                            style = Stroke(width = 2.dp.toPx())
                                        )
                                    }
                                }

                                Surface(
                                    color = Color(0xCC0F172A),
                                    shape = CircleShape,
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .padding(10.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(8.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    when {
                                                        matchPassed -> Color(0xFF34D399)
                                                        faceSnapshot != null -> Color(0xFFEF4444)
                                                        else -> Color(0xFFFBBF24)
                                                    }
                                                )
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = when {
                                                cameraError != null -> "Camera unavailable"
                                                faceSnapshot == null -> "Align student face in frame..."
                                                !faceSnapshot.livenessOk -> faceSnapshot.qualityWarning ?: "Adjust pose/lighting"
                                                !FaceEncodingUtils.isMatchAboveThreshold(liveMatchScore, matchThreshold) ->
                                                    "Unknown Face • ${(liveMatchScore * 100).toInt()}% (need ${(matchThreshold * 100).toInt()}%)"
                                                else -> "Face Verified • ${(liveMatchScore * 100).toInt()}% match"
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.White
                                        )
                                    }
                                }

                                IconButton(
                                    onClick = { useFrontCamera = !useFrontCamera },
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(8.dp)
                                        .clip(CircleShape)
                                        .background(Color(0x990F172A))
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Cameraswitch,
                                        contentDescription = "Switch camera lens",
                                        tint = Color.White
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        Button(
                            onClick = {
                                val target = selectedStudent ?: return@Button
                                if (matchPassed) {
                                    onMarkAttendance(
                                        target,
                                        selectedSubject,
                                        selectedStatus,
                                        liveMatchScore.coerceIn(matchThreshold, 0.99),
                                        VerificationMethod.FACE_RECOGNITION
                                    )
                                } else {
                                    onMarkAttendance(
                                        target,
                                        selectedSubject,
                                        selectedStatus,
                                        1.0,
                                        VerificationMethod.MANUAL_CHECKIN
                                    )
                                }
                            },
                            enabled = !isBusy &&
                                selectedStudent != null &&
                                !isDuplicateToday &&
                                (faceSnapshot == null || matchPassed),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("mark_attendance_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.HowToReg,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = when {
                                    isDuplicateToday -> "Already Marked Today"
                                    matchPassed -> "Face Check-In (${selectedStatus.label})"
                                    faceSnapshot != null -> "Unknown / Poor Quality Face"
                                    else -> "Manual Mark (${selectedStatus.label})"
                                }
                            )
                        }

                        if (faceSnapshot != null && !matchPassed && selectedStudent != null && !isDuplicateToday) {
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedButton(
                                onClick = {
                                    val target = selectedStudent ?: return@OutlinedButton
                                    onMarkAttendance(
                                        target,
                                        selectedSubject,
                                        selectedStatus,
                                        1.0,
                                        VerificationMethod.MANUAL_CHECKIN
                                    )
                                },
                                enabled = !isBusy,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(44.dp)
                            ) {
                                Text("Override: Manual Check-In", color = Color.White)
                            }
                        }
                    }
                }
            }
        }

        // Attendance History Header
        item {
            Text(
                text = "Attendance Log (${records.size})",
                style = MaterialTheme.typography.titleMedium
            )
        }

        if (records.isEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.FaceRetouchingNatural,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(36.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "No attendance records yet",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = if (canMarkAttendance) {
                                "Register or select a student above and scan or manually mark attendance."
                            } else {
                                "Records marked by your teachers will appear here automatically."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(records, key = { it.id }) { record ->
                AttendanceHistoryRow(record)
            }
        }
    }

    if (showRegistrationSheet && canMarkAttendance) {
        StudentRegistrationSheet(
            defaultClass = account.assignedClasses.firstOrNull() ?: "Grade 10",
            defaultSection = account.section.ifBlank { "A" },
            isBusy = isBusy,
            onDismiss = { showRegistrationSheet = false },
            onRegisterStudent = { fullName, roll, grade, sec, pName, pEmail, pPhone, sEmail, encodings, metadata ->
                onRegisterStudent(fullName, roll, grade, sec, pName, pEmail, pPhone, sEmail, encodings, metadata)
                showRegistrationSheet = false
            }
        )
    }

    val editTarget = editingProfile
    if (editTarget != null && canMarkAttendance) {
        StudentRegistrationSheet(
            defaultClass = editTarget.gradeClass,
            defaultSection = editTarget.section,
            isBusy = isBusy,
            existingProfile = editTarget,
            onDismiss = { editingProfile = null },
            onUpdateStudent = { existing, fullName, roll, grade, sec, pName, pEmail, pPhone, newEncs, newMeta ->
                onUpdateStudent(existing, fullName, roll, grade, sec, pName, pEmail, pPhone, newEncs, newMeta)
                editingProfile = null
            }
        )
    }
}

@Composable
private fun FaceCameraPreview(
    useFrontCamera: Boolean,
    enrolledEncodings: List<String>,
    onFaceDetected: (DetectedFaceSnapshot?, Double) -> Unit,
    onCameraError: (String?) -> Unit,
    lifecycleOwner: androidx.lifecycle.LifecycleOwner
) {
    val context = LocalContext.current
    val cameraController = remember { LifecycleCameraController(context) }
    val faceDetector = remember {
        val options = FaceDetectorOptions.Builder()
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
            .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_ALL)
            .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_ALL)
            .build()
        FaceDetection.getClient(options)
    }

    DisposableEffect(lifecycleOwner, useFrontCamera, enrolledEncodings) {
        val desiredSelector = if (useFrontCamera) {
            CameraSelector.DEFAULT_FRONT_CAMERA
        } else {
            CameraSelector.DEFAULT_BACK_CAMERA
        }
        cameraController.initializationFuture.addListener({
            try {
                cameraController.cameraSelector = if (cameraController.hasCamera(desiredSelector)) {
                    desiredSelector
                } else if (cameraController.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA)) {
                    CameraSelector.DEFAULT_BACK_CAMERA
                } else {
                    CameraSelector.DEFAULT_FRONT_CAMERA
                }
                onCameraError(null)
            } catch (e: Exception) {
                onCameraError("Camera preview not available (${e.localizedMessage ?: "no lens"})")
            }
        }, ContextCompat.getMainExecutor(context))

        val executor = ContextCompat.getMainExecutor(context)
        cameraController.setImageAnalysisAnalyzer(
            executor,
            MlKitAnalyzer(
                listOf(faceDetector),
                androidx.camera.core.ImageAnalysis.COORDINATE_SYSTEM_VIEW_REFERENCED,
                executor
            ) { result: MlKitAnalyzer.Result? ->
                val faces = result?.getValue(faceDetector)
                val primaryFace = faces?.firstOrNull()
                if (primaryFace == null) {
                    onFaceDetected(null, 0.0)
                } else {
                    val quality = FaceEncodingUtils.assessFaceQuality(
                        face = primaryFace,
                        frameWidth = 480,
                        frameHeight = 480,
                        forRegistrationAngle = false
                    )
                    val signature = FaceEncodingUtils.computeFaceSignature(primaryFace)
                    val score = FaceEncodingUtils.bestMatchScore(enrolledEncodings, signature)
                    onFaceDetected(
                        DetectedFaceSnapshot(
                            boundingBox = primaryFace.boundingBox,
                            signature = signature,
                            livenessOk = quality.isAcceptable,
                            qualityWarning = quality.rejectionReason,
                            confidence = score
                        ),
                        score
                    )
                }
            }
        )
        cameraController.bindToLifecycle(lifecycleOwner)

        onDispose {
            cameraController.clearImageAnalysisAnalyzer()
            cameraController.unbind()
        }
    }

    DisposableEffect(Unit) {
        onDispose { faceDetector.close() }
    }

    AndroidView(
        factory = { ctx ->
            PreviewView(ctx).apply {
                implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                controller = cameraController
                scaleType = PreviewView.ScaleType.FILL_CENTER
                contentDescription = ctx.getString(R.string.cd_camera_preview)
            }
        },
        modifier = Modifier.fillMaxSize()
    )
}

@Composable
private fun AttendanceHistoryRow(record: AttendanceRecord) {
    val badgeBg = when (record.parsedStatus) {
        AttendanceStatus.PRESENT -> EmeraldSuccessContainer
        AttendanceStatus.LATE -> AmberWarningContainer
        AttendanceStatus.ABSENT -> CrimsonAlertContainer
    }
    val badgeFg = when (record.parsedStatus) {
        AttendanceStatus.PRESENT -> EmeraldOnSuccessContainer
        AttendanceStatus.LATE -> AmberOnWarningContainer
        AttendanceStatus.ABSENT -> CrimsonOnAlertContainer
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Surface(
                    shape = CircleShape,
                    color = badgeBg,
                    modifier = Modifier.size(40.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = EmeraldSuccess,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = "${record.studentName} • ${record.subject}",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        text = "${record.parsedMethod.label} • ${record.dateLabel} • By ${record.markedByName}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                Surface(
                    color = badgeBg,
                    shape = CircleShape
                ) {
                    Text(
                        text = record.parsedStatus.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = badgeFg,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "${(record.confidence * 100).toInt()}% match",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
