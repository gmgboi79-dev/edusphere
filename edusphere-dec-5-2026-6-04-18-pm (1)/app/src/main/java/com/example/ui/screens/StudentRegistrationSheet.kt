package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Rect
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.mlkit.vision.MlKitAnalyzer
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FaceRetouchingNatural
import androidx.compose.material.icons.rounded.HowToReg
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.core.FaceEncodingUtils
import com.example.core.FaceQualityAssessment
import com.example.data.StudentProfile
import com.example.ui.theme.AmberOnWarningContainer
import com.example.ui.theme.AmberWarningContainer
import com.example.ui.theme.CrimsonAlertContainer
import com.example.ui.theme.CrimsonOnAlertContainer
import com.example.ui.theme.EmeraldOnSuccessContainer
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.EmeraldSuccessContainer
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import kotlinx.coroutines.launch

private data class CapturedFaceSlot(
    val encoding: String,
    val previewBitmap: Bitmap?,
    val qualityScore: Int
)

private val FACE_ANGLE_PROMPTS = listOf(
    "Front",
    "Left",
    "Right",
    "Tilt Up",
    "Smile"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudentRegistrationSheet(
    defaultClass: String,
    defaultSection: String,
    isBusy: Boolean,
    existingProfile: StudentProfile? = null,
    onDismiss: () -> Unit,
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
    ) -> Unit = { _, _, _, _, _, _, _, _, _, _ -> },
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
    ) -> Unit = { _, _, _, _, _, _, _, _, _, _ -> }
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val isEditMode = existingProfile != null

    var fullName by remember(existingProfile) { mutableStateOf(existingProfile?.fullName ?: "") }
    var rollNumber by remember(existingProfile) { mutableStateOf(existingProfile?.rollNumber ?: "") }
    var gradeClass by remember(existingProfile) { mutableStateOf(existingProfile?.gradeClass ?: defaultClass.ifBlank { "Grade 10" }) }
    var section by remember(existingProfile) { mutableStateOf(existingProfile?.section ?: defaultSection.ifBlank { "A" }) }
    var studentEmail by remember { mutableStateOf("") }
    var parentName by remember(existingProfile) { mutableStateOf(existingProfile?.parentName ?: "") }
    var parentEmail by remember(existingProfile) { mutableStateOf(existingProfile?.parentEmail ?: "") }
    var parentPhone by remember(existingProfile) { mutableStateOf(existingProfile?.parentPhone ?: "") }

    var replaceExistingFaces by remember(existingProfile) { mutableStateOf(existingProfile == null) }
    val faceSlots = remember(existingProfile) {
        mutableStateListOf<CapturedFaceSlot?>(null, null, null, null, null)
    }
    var activeSlotIndex by remember { mutableIntStateOf(0) }
    var showLiveCamera by remember { mutableStateOf(false) }
    var useFrontCamera by remember { mutableStateOf(true) }
    var isProcessingPhotos by remember { mutableStateOf(false) }
    var photoStatusError by remember { mutableStateOf<String?>(null) }
    var usedCameraCapture by remember { mutableStateOf(false) }

    var liveEncoding by remember { mutableStateOf<String?>(null) }
    var liveBoundingBox by remember { mutableStateOf<Rect?>(null) }
    var liveQuality by remember { mutableStateOf<FaceQualityAssessment?>(null) }
    var previewViewRef by remember { mutableStateOf<PreviewView?>(null) }

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.CAMERA
            ) == PackageManager.PERMISSION_GRANTED
        )
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
        if (granted) {
            showLiveCamera = true
            photoStatusError = null
        } else {
            photoStatusError = "Camera permission is needed for live angle capture. You can still use Photo Picker below."
        }
    }

    val multiPhotoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(5)
    ) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        scope.launch {
            isProcessingPhotos = true
            photoStatusError = null
            var lastFailureMsg: String? = null
            var rejectedCount = 0
            for (uri in uris) {
                val emptyIdx = faceSlots.indexOfFirst { it == null }
                val targetIdx = if (emptyIdx >= 0) emptyIdx else activeSlotIndex
                val extracted = FaceEncodingUtils.extractEncodingFromPhotoUri(context, uri)
                extracted.onSuccess { res ->
                    faceSlots[targetIdx] = CapturedFaceSlot(
                        encoding = res.encoding,
                        previewBitmap = res.previewBitmap,
                        qualityScore = res.qualityScore
                    )
                    val nextEmpty = faceSlots.indexOfFirst { it == null }
                    if (nextEmpty >= 0) activeSlotIndex = nextEmpty
                }.onFailure { err ->
                    rejectedCount += 1
                    lastFailureMsg = err.localizedMessage
                }
            }
            if (rejectedCount > 0) {
                photoStatusError = "$rejectedCount photo(s) rejected: ${lastFailureMsg ?: "Please choose clear well-lit portrait photos."}"
            }
            isProcessingPhotos = false
        }
    }

    val capturedCount = faceSlots.count { it != null }
    val baseDetailsValid = fullName.isNotBlank() &&
        rollNumber.isNotBlank() &&
        gradeClass.isNotBlank() &&
        section.isNotBlank() &&
        parentName.isNotBlank()

    val formValid = baseDetailsValid && if (isEditMode && !replaceExistingFaces) {
        true
    } else {
        capturedCount == 5
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isEditMode) "Edit Student Profile" else "Register Student & 5 Face Photos",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        text = if (isEditMode) {
                            "Update student / parent details or re-capture 5 biometric face angles"
                        } else {
                            "Authorized Staff Onboarding • Captures 5 quality-verified face angles"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close registration form")
                }
            }

            // Student Details
            Text("Student Details", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            OutlinedTextField(
                value = fullName,
                onValueChange = { fullName = it },
                label = { Text("Student Full Name *") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("reg_student_name_input")
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = rollNumber,
                    onValueChange = { rollNumber = it },
                    label = { Text("Roll Number *") },
                    placeholder = { Text("e.g., 10A-042") },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("reg_roll_number_input")
                )
                OutlinedTextField(
                    value = gradeClass,
                    onValueChange = { gradeClass = it },
                    label = { Text("Class *") },
                    placeholder = { Text("Grade 10") },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("reg_class_input")
                )
                OutlinedTextField(
                    value = section,
                    onValueChange = { section = it },
                    label = { Text("Section *") },
                    placeholder = { Text("A") },
                    singleLine = true,
                    modifier = Modifier
                        .weight(0.75f)
                        .testTag("reg_section_input")
                )
            }

            if (!isEditMode) {
                OutlinedTextField(
                    value = studentEmail,
                    onValueChange = { studentEmail = it },
                    label = { Text("Student Google Email (Optional invite)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            // Parent Information
            Text("Parent Information", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            OutlinedTextField(
                value = parentName,
                onValueChange = { parentName = it },
                label = { Text("Parent / Guardian Name *") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("reg_parent_name_input")
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = parentEmail,
                    onValueChange = { parentEmail = it },
                    label = { Text("Parent Email") },
                    singleLine = true,
                    modifier = Modifier.weight(1.2f)
                )
                OutlinedTextField(
                    value = parentPhone,
                    onValueChange = { parentPhone = it },
                    label = { Text("Parent Phone") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }

            if (isEditMode && !replaceExistingFaces) {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = EmeraldSuccessContainer),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${existingProfile.facePhotoCount} Face Encodings Active",
                                style = MaterialTheme.typography.titleSmall,
                                color = EmeraldOnSuccessContainer
                            )
                            Text(
                                text = existingProfile.faceMetadata.ifBlank { "5 verified face poses stored" },
                                style = MaterialTheme.typography.bodySmall,
                                color = EmeraldOnSuccessContainer
                            )
                        }
                        OutlinedButton(onClick = { replaceExistingFaces = true }) {
                            Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Re-Capture 5")
                        }
                    }
                }
            } else {
                // 5 Face Photos Biometric Registration
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Rounded.FaceRetouchingNatural,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "5 Face Photos ($capturedCount / 5)",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                if (isEditMode) {
                                    OutlinedButton(
                                        onClick = { replaceExistingFaces = false },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp)
                                    ) {
                                        Text("Keep Existing", style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                                if (capturedCount > 0) {
                                    OutlinedButton(
                                        onClick = {
                                            for (i in 0 until 5) faceSlots[i] = null
                                            activeSlotIndex = 0
                                            photoStatusError = null
                                        },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp)
                                    ) {
                                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(14.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Reset", style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                        }

                        // 5 Visual Slot Tiles
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            for (index in 0 until 5) {
                                val slot = faceSlots[index]
                                val isActive = activeSlotIndex == index
                                val borderColor = when {
                                    slot != null -> EmeraldSuccess
                                    isActive -> MaterialTheme.colorScheme.primary
                                    else -> MaterialTheme.colorScheme.outlineVariant
                                }
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(12.dp))
                                        .border(
                                            width = if (isActive || slot != null) 2.dp else 1.dp,
                                            color = borderColor,
                                            shape = RoundedCornerShape(12.dp)
                                        )
                                        .background(MaterialTheme.colorScheme.surface)
                                        .clickable { activeSlotIndex = index }
                                        .padding(4.dp)
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(54.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(
                                                if (slot != null) EmeraldSuccessContainer else MaterialTheme.colorScheme.surfaceVariant
                                            )
                                    ) {
                                        val bmp = slot?.previewBitmap
                                        if (bmp != null) {
                                            Image(
                                                bitmap = bmp.asImageBitmap(),
                                                contentDescription = "Face angle ${index + 1}",
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                            Icon(
                                                imageVector = Icons.Rounded.CheckCircle,
                                                contentDescription = null,
                                                tint = EmeraldSuccess,
                                                modifier = Modifier
                                                    .align(Alignment.TopEnd)
                                                    .padding(2.dp)
                                                    .size(16.dp)
                                            )
                                        } else if (slot != null) {
                                            Icon(
                                                imageVector = Icons.Rounded.CheckCircle,
                                                contentDescription = "Captured",
                                                tint = EmeraldSuccess,
                                                modifier = Modifier.size(24.dp)
                                            )
                                        } else {
                                            Text(
                                                text = "${index + 1}",
                                                style = MaterialTheme.typography.titleMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(3.dp))
                                    Text(
                                        text = if (slot != null) "${slot.qualityScore}%" else FACE_ANGLE_PROMPTS[index],
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        color = if (slot != null) EmeraldOnSuccessContainer else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        // Action Buttons: Live Camera Capture OR Photo Picker
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            OutlinedButton(
                                onClick = {
                                    if (!hasCameraPermission) {
                                        cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                                    } else {
                                        showLiveCamera = !showLiveCamera
                                    }
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("reg_live_camera_toggle_btn")
                            ) {
                                Icon(Icons.Rounded.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (showLiveCamera) "Hide Camera" else "Live 5-Angle",
                                    maxLines = 1
                                )
                            }

                            OutlinedButton(
                                onClick = {
                                    multiPhotoPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                enabled = !isProcessingPhotos && !isBusy,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("reg_photo_picker_btn")
                            ) {
                                if (isProcessingPhotos) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                } else {
                                    Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                                }
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Pick Photos", maxLines = 1)
                            }
                        }

                        // Live Camera Capture Preview with Real-time Quality Check
                        if (showLiveCamera && hasCameraPermission) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(220.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(Color.Black)
                            ) {
                                RegistrationCameraCapturePreview(
                                    useFrontCamera = useFrontCamera,
                                    lifecycleOwner = lifecycleOwner,
                                    onPreviewReady = { previewViewRef = it },
                                    onFaceFrame = { box, encoding, quality ->
                                        liveBoundingBox = box
                                        liveEncoding = encoding
                                        liveQuality = quality
                                    }
                                )

                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    val box = liveBoundingBox
                                    if (box != null) {
                                        val ok = liveQuality?.isAcceptable != false
                                        drawRect(
                                            color = if (ok) Color(0xFF34D399) else Color(0xFFFBBF24),
                                            topLeft = Offset(box.left.toFloat(), box.top.toFloat()),
                                            size = Size(box.width().toFloat(), box.height().toFloat()),
                                            style = Stroke(width = 3.dp.toPx())
                                        )
                                    }
                                }

                                Surface(
                                    color = Color(0xCC0F172A),
                                    shape = CircleShape,
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .padding(8.dp)
                                ) {
                                    val q = liveQuality
                                    Text(
                                        text = when {
                                            liveEncoding == null -> "Align face for ${FACE_ANGLE_PROMPTS[activeSlotIndex]} (${activeSlotIndex + 1}/5)"
                                            q != null && !q.isAcceptable -> q.rejectionReason ?: "Adjust pose/lighting"
                                            else -> "Ready (${q?.qualityScore ?: 90}% quality) • ${FACE_ANGLE_PROMPTS[activeSlotIndex]}"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (q != null && !q.isAcceptable) Color(0xFFFDE68A) else Color.White,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                    )
                                }

                                IconButton(
                                    onClick = { useFrontCamera = !useFrontCamera },
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(6.dp)
                                        .clip(CircleShape)
                                        .background(Color(0x990F172A))
                                ) {
                                    Icon(Icons.Rounded.Cameraswitch, contentDescription = "Switch lens", tint = Color.White)
                                }
                            }

                            val captureAcceptable = liveEncoding != null && (liveQuality?.isAcceptable ?: false)
                            Button(
                                onClick = {
                                    val encoding = liveEncoding
                                    val quality = liveQuality
                                    if (encoding != null && quality?.isAcceptable == true) {
                                        val snapshotBmp = runCatching { previewViewRef?.bitmap }.getOrNull()
                                        usedCameraCapture = true
                                        faceSlots[activeSlotIndex] = CapturedFaceSlot(
                                            encoding = encoding,
                                            previewBitmap = snapshotBmp,
                                            qualityScore = quality.qualityScore
                                        )
                                        photoStatusError = null
                                        val nextEmpty = faceSlots.indexOfFirst { it == null }
                                        if (nextEmpty >= 0) {
                                            activeSlotIndex = nextEmpty
                                        } else {
                                            showLiveCamera = false
                                        }
                                    } else {
                                        photoStatusError = quality?.rejectionReason ?: "No clear face detected in frame."
                                    }
                                },
                                enabled = captureAcceptable,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("reg_capture_angle_btn")
                            ) {
                                Icon(Icons.Rounded.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Capture Photo ${activeSlotIndex + 1}/5 (${FACE_ANGLE_PROMPTS[activeSlotIndex]})")
                            }
                        }

                        if (!photoStatusError.isNullOrBlank()) {
                            Surface(
                                color = CrimsonAlertContainer,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = photoStatusError.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = CrimsonOnAlertContainer,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }
                    }
                }
            }

            Button(
                onClick = {
                    val encodings = faceSlots.mapNotNull { it?.encoding }
                    val metadata = if (encodings.size == 5) {
                        FaceEncodingUtils.buildFaceMetadata(
                            captureMode = if (usedCameraCapture) "CAMERA_5_ANGLE" else "PHOTO_PICKER",
                            qualityScores = faceSlots.mapNotNull { it?.qualityScore }
                        )
                    } else null

                    if (existingProfile != null) {
                        onUpdateStudent(
                            existingProfile,
                            fullName,
                            rollNumber,
                            gradeClass,
                            section,
                            parentName,
                            parentEmail,
                            parentPhone,
                            if (replaceExistingFaces && encodings.size == 5) encodings else null,
                            if (replaceExistingFaces) metadata else null
                        )
                    } else if (encodings.size == 5) {
                        onRegisterStudent(
                            fullName,
                            rollNumber,
                            gradeClass,
                            section,
                            parentName,
                            parentEmail,
                            parentPhone,
                            studentEmail,
                            encodings,
                            metadata ?: "5_ANGLES"
                        )
                    }
                },
                enabled = !isBusy && !isProcessingPhotos && formValid,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("reg_submit_student_btn")
            ) {
                Icon(Icons.Rounded.HowToReg, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = when {
                        isEditMode && !replaceExistingFaces -> "Save Student Profile Changes"
                        capturedCount < 5 -> "Capture ${5 - capturedCount} More Face Photo(s)"
                        isEditMode -> "Update Student & 5 Face Encodings"
                        else -> "Register Student (5 Face Photos)"
                    }
                )
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun RegistrationCameraCapturePreview(
    useFrontCamera: Boolean,
    lifecycleOwner: androidx.lifecycle.LifecycleOwner,
    onPreviewReady: (PreviewView) -> Unit,
    onFaceFrame: (Rect?, String?, FaceQualityAssessment?) -> Unit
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

    DisposableEffect(lifecycleOwner, useFrontCamera) {
        val desiredSelector = if (useFrontCamera) {
            CameraSelector.DEFAULT_FRONT_CAMERA
        } else {
            CameraSelector.DEFAULT_BACK_CAMERA
        }
        cameraController.initializationFuture.addListener({
            runCatching {
                cameraController.cameraSelector = if (cameraController.hasCamera(desiredSelector)) {
                    desiredSelector
                } else if (cameraController.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA)) {
                    CameraSelector.DEFAULT_FRONT_CAMERA
                } else {
                    CameraSelector.DEFAULT_BACK_CAMERA
                }
            }
        }, ContextCompat.getMainExecutor(context))

        val executor = ContextCompat.getMainExecutor(context)
        cameraController.setImageAnalysisAnalyzer(
            executor,
            MlKitAnalyzer(
                listOf(faceDetector),
                androidx.camera.core.ImageAnalysis.COORDINATE_SYSTEM_VIEW_REFERENCED,
                executor
            ) { result ->
                val face = result?.getValue(faceDetector)?.firstOrNull()
                if (face == null) {
                    onFaceFrame(null, null, null)
                } else {
                    val quality = FaceEncodingUtils.assessFaceQuality(
                        face = face,
                        frameWidth = 480,
                        frameHeight = 480,
                        forRegistrationAngle = true
                    )
                    onFaceFrame(face.boundingBox, FaceEncodingUtils.computeFaceSignature(face), quality)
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
                onPreviewReady(this)
            }
        },
        modifier = Modifier.fillMaxSize()
    )
}
