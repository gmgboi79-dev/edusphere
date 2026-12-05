package com.example.data

import com.example.core.OperationType
import com.example.core.UiState
import com.example.core.handleFirestoreError
import com.example.security.PasswordHasher
import com.example.security.RbacMiddleware
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldPath
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Query
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.tasks.await
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

sealed class AdminVaultVerifyResult {
    data object Unlocked : AdminVaultVerifyResult()
    data object RotationRequired : AdminVaultVerifyResult()
    data class Failed(val remainingAttempts: Int, val lockedUntilMs: Long) : AdminVaultVerifyResult()
}

class EduSphereRepository(private val db: FirebaseFirestore) {

    private fun usersCollection() = db.collection("users")
    private fun invitesCollection() = db.collection("account_invites")
    private fun studentProfilesCollection() = db.collection("student_profiles")
    private fun adminSecurityCollection() = db.collection("admin_security")
    private fun attendanceCollection() = db.collection("attendance")
    private fun homeworkCollection() = db.collection("homework")
    private fun noticesCollection() = db.collection("notices")
    private fun lostFoundCollection() = db.collection("lost_found")
    private fun teacherMessagesCollection() = db.collection("teacher_messages")
    private fun schoolSettingsCollection() = db.collection("school_settings")
    private fun auditLogsCollection() = db.collection("audit_logs")

    private fun homeworkProgressCollection(userId: String) =
        usersCollection().document(userId).collection("homework_progress")

    private fun noticeAcksCollection(userId: String) =
        usersCollection().document(userId).collection("notice_acks")

    suspend fun ensureAccountInitialized(
        userId: String,
        displayName: String,
        email: String
    ): UserAccount {
        val cleanName = RbacMiddleware.sanitizePlainText(displayName, 80).ifBlank { "EduSphere Member" }
        val cleanEmail = email.trim().take(120)
        if (cleanEmail.isBlank()) {
            throw IllegalStateException("Google account email is not available yet. Tap Retry Verification.")
        }
        val docRef = usersCollection().document(userId)
        val snapshot = docRef.get().await()
        val isBootstrappedSuperAdmin = RbacMiddleware.isBootstrappedSuperAdminEmail(cleanEmail)

        if (snapshot.exists()) {
            val existing = snapshot.toObject(UserAccount::class.java)
            val needsSuperAdminMigration = existing == null ||
                existing.userId != userId ||
                existing.parsedRole != UserRole.SUPER_ADMIN ||
                existing.parsedStatus != AccountStatus.ACTIVE ||
                !existing.canCreateTeachers ||
                existing.createdByRole.isBlank() ||
                !existing.email.equals(cleanEmail, ignoreCase = true)

            if (isBootstrappedSuperAdmin && needsSuperAdminMigration) {
                // Heal / upgrade permanent Super Admin record from any Student/Pending/legacy state
                val upgradeMap = buildMap<String, Any> {
                    put("userId", userId)
                    put("fullName", existing?.fullName?.ifBlank { cleanName } ?: cleanName)
                    put("email", cleanEmail)
                    put("role", UserRole.SUPER_ADMIN.name)
                    put("status", AccountStatus.ACTIVE.name)
                    put("createdByUserId", existing?.createdByUserId?.ifBlank { userId } ?: userId)
                    put("createdByRole", "SYSTEM")
                    put("canCreateTeachers", true)
                    put("schoolName", existing?.schoolName?.ifBlank { "Oakridge Smart Academy" } ?: "Oakridge Smart Academy")
                    put("gradeClass", "System")
                    put("section", "All")
                    put("studentCode", "SA-001")
                    put("linkedStudentIds", existing?.linkedStudentIds ?: emptyList<String>())
                    put("assignedClasses", existing?.assignedClasses ?: emptyList<String>())
                    put("faceEnrolled", existing?.faceEnrolled ?: false)
                    put("createdAt", existing?.createdAt ?: FieldValue.serverTimestamp())
                    put("updatedAt", FieldValue.serverTimestamp())
                }
                docRef.set(upgradeMap).await()
                recordAuditLog(
                    actorUserId = userId,
                    actorEmail = cleanEmail,
                    actorRole = UserRole.SUPER_ADMIN.name,
                    actionType = AuditActionType.LOGIN_ATTEMPT,
                    targetUserId = userId,
                    details = "Permanent Super Admin account verified and migrated to ACTIVE SUPER_ADMIN"
                )
                return docRef.get().await().toObject(UserAccount::class.java) ?: UserAccount(
                    userId = userId,
                    fullName = cleanName,
                    email = cleanEmail,
                    role = UserRole.SUPER_ADMIN.name,
                    status = AccountStatus.ACTIVE.name,
                    canCreateTeachers = true
                )
            }

            if (existing != null) {
                recordAuditLog(
                    actorUserId = userId,
                    actorEmail = cleanEmail,
                    actorRole = existing.role,
                    actionType = AuditActionType.LOGIN_ATTEMPT,
                    targetUserId = userId,
                    details = "Authenticated session started (${existing.parsedStatus.label})"
                )
                return existing
            }
        }

        if (isBootstrappedSuperAdmin) {
            val payload = mapOf(
                "userId" to userId,
                "fullName" to cleanName,
                "email" to cleanEmail,
                "role" to UserRole.SUPER_ADMIN.name,
                "status" to AccountStatus.ACTIVE.name,
                "createdByUserId" to userId,
                "createdByRole" to "SYSTEM",
                "canCreateTeachers" to true,
                "schoolName" to "Oakridge Smart Academy",
                "gradeClass" to "System",
                "section" to "All",
                "studentCode" to "SA-001",
                "linkedStudentIds" to emptyList<String>(),
                "assignedClasses" to emptyList<String>(),
                "faceEnrolled" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            recordAuditLog(
                actorUserId = userId,
                actorEmail = cleanEmail,
                actorRole = UserRole.SUPER_ADMIN.name,
                actionType = AuditActionType.USER_CREATED,
                targetUserId = userId,
                details = "Permanent Super Admin account provisioned on first startup"
            )
            return docRef.get().await().toObject(UserAccount::class.java) ?: UserAccount(
                userId = userId,
                fullName = cleanName,
                email = cleanEmail,
                role = UserRole.SUPER_ADMIN.name,
                status = AccountStatus.ACTIVE.name,
                canCreateTeachers = true
            )
        }

        // Check for a role invite matching verified Google email (lowercase or exact)
        val matchingInvites = if (cleanEmail.isNotBlank()) {
            val lowerMatches = invitesCollection()
                .whereEqualTo("email", cleanEmail.lowercase())
                .whereEqualTo("consumed", false)
                .get()
                .await()
                .documents
                .mapNotNull { it.toObject(AccountInvite::class.java) }
            if (lowerMatches.isNotEmpty()) lowerMatches else {
                invitesCollection()
                    .whereEqualTo("email", cleanEmail)
                    .whereEqualTo("consumed", false)
                    .get()
                    .await()
                    .documents
                    .mapNotNull { it.toObject(AccountInvite::class.java) }
            }
        } else {
            emptyList()
        }

        val invite = matchingInvites.firstOrNull()
        if (invite != null) {
            val payload = buildMap<String, Any> {
                put("userId", userId)
                put("fullName", invite.fullName.ifBlank { cleanName })
                put("email", cleanEmail)
                put("role", invite.role)
                put("status", AccountStatus.ACTIVE.name)
                put("createdByUserId", invite.createdByUserId)
                put("createdByRole", invite.createdByRole)
                put("canCreateTeachers", invite.canCreateTeachers)
                put("schoolName", invite.schoolName.ifBlank { "Oakridge Smart Academy" })
                put("gradeClass", invite.gradeClass)
                put("section", invite.section)
                put("studentCode", invite.studentCode)
                if (!invite.studentProfileId.isNullOrBlank()) {
                    put("studentProfileId", invite.studentProfileId)
                }
                put("linkedStudentIds", invite.linkedStudentIds)
                put("assignedClasses", invite.assignedClasses)
                put("faceEnrolled", false)
                put("inviteId", invite.id)
                put("createdAt", FieldValue.serverTimestamp())
                put("updatedAt", FieldValue.serverTimestamp())
            }
            docRef.set(payload).await()
            invitesCollection().document(invite.id).update(
                mapOf(
                    "consumed" to true,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            if (!invite.studentProfileId.isNullOrBlank() && invite.parsedRole == UserRole.STUDENT) {
                runCatching {
                    studentProfilesCollection().document(invite.studentProfileId).update(
                        mapOf(
                            "studentUserId" to userId,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }
            recordAuditLog(
                actorUserId = userId,
                actorEmail = cleanEmail,
                actorRole = invite.role,
                actionType = AuditActionType.USER_CREATED,
                targetUserId = userId,
                details = "Claimed ${invite.createdByRole} invite as ${invite.parsedRole.label}"
            )
            return docRef.get().await().toObject(UserAccount::class.java) ?: UserAccount(
                userId = userId,
                fullName = invite.fullName.ifBlank { cleanName },
                email = cleanEmail,
                role = invite.role,
                status = AccountStatus.ACTIVE.name,
                canCreateTeachers = invite.canCreateTeachers
            )
        }

        // Uninvited self-registration: strictly PENDING STUDENT
        val pendingPayload = mapOf(
            "userId" to userId,
            "fullName" to cleanName,
            "email" to cleanEmail,
            "role" to UserRole.STUDENT.name,
            "status" to AccountStatus.PENDING.name,
            "createdByUserId" to userId,
            "createdByRole" to "SELF",
            "canCreateTeachers" to false,
            "schoolName" to "Oakridge Smart Academy",
            "gradeClass" to "Grade 10",
            "section" to "A",
            "studentCode" to "EDU-${(1000..9999).random()}",
            "linkedStudentIds" to emptyList<String>(),
            "assignedClasses" to emptyList<String>(),
            "faceEnrolled" to false,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        docRef.set(pendingPayload).await()
        recordAuditLog(
            actorUserId = userId,
            actorEmail = cleanEmail,
            actorRole = UserRole.STUDENT.name,
            actionType = AuditActionType.USER_CREATED,
            targetUserId = userId,
            details = "Self-registered pending Student approval"
        )
        return docRef.get().await().toObject(UserAccount::class.java) ?: UserAccount(
            userId = userId,
            fullName = cleanName,
            email = cleanEmail,
            role = UserRole.STUDENT.name,
            status = AccountStatus.PENDING.name
        )
    }

    fun observeMyAccount(userId: String): Flow<UiState<UserAccount?>> = callbackFlow {
        val listener = usersCollection().document(userId)
            .addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
                if (error != null) {
                    trySend(UiState.Error(handleFirestoreError(error, OperationType.GET, "users/$userId")))
                    return@addSnapshotListener
                }
                trySend(UiState.Success(snapshot?.toObject(UserAccount::class.java)))
            }
        awaitClose { listener.remove() }
    }

    fun observeManagedUsers(caller: UserAccount): Flow<UiState<List<UserAccount>>> {
        if (!caller.isActive) return flowOf(UiState.Success(emptyList()))
        return when (caller.parsedRole) {
            UserRole.SUPER_ADMIN -> observeQuery(usersCollection(), "users") { it.toObject(UserAccount::class.java) }
            UserRole.PRINCIPAL -> observeQuery(
                usersCollection().whereIn("role", listOf(UserRole.TEACHER.name, UserRole.PARENT.name, UserRole.STUDENT.name)),
                "users?principalScope"
            ) { it.toObject(UserAccount::class.java) }
            UserRole.TEACHER -> observeQuery(
                usersCollection().whereEqualTo("role", UserRole.STUDENT.name),
                "users?role=STUDENT"
            ) { it.toObject(UserAccount::class.java) }
            UserRole.PARENT -> {
                val ids = caller.linkedStudentIds.take(10)
                if (ids.isEmpty()) flowOf(UiState.Success(emptyList()))
                else observeQuery(
                    usersCollection().whereIn("userId", ids),
                    "users?linkedStudents"
                ) { it.toObject(UserAccount::class.java) }
            }
            UserRole.STUDENT -> flowOf(UiState.Success(listOf(caller)))
        }
    }

    fun observeStudentProfiles(caller: UserAccount): Flow<UiState<List<StudentProfile>>> {
        if (!caller.isActive) return flowOf(UiState.Success(emptyList()))
        return when (caller.parsedRole) {
            UserRole.SUPER_ADMIN, UserRole.PRINCIPAL, UserRole.TEACHER -> observeQuerySorted(
                query = studentProfilesCollection(),
                path = "student_profiles",
                timeSelector = { it.createdAt?.toDate()?.time ?: 0L }
            ) { it.toObject(StudentProfile::class.java) }
            UserRole.STUDENT -> {
                val profileId = caller.studentProfileId
                val q = if (!profileId.isNullOrBlank()) {
                    studentProfilesCollection().whereEqualTo(FieldPath.documentId(), profileId)
                } else {
                    studentProfilesCollection().whereEqualTo("studentUserId", caller.userId)
                }
                observeQuerySorted(
                    query = q,
                    path = "student_profiles?student=${caller.userId}",
                    timeSelector = { it.createdAt?.toDate()?.time ?: 0L }
                ) { it.toObject(StudentProfile::class.java) }
            }
            UserRole.PARENT -> {
                val ids = caller.linkedStudentIds.take(10)
                if (ids.isEmpty()) flowOf(UiState.Success(emptyList()))
                else observeQuerySorted(
                    query = studentProfilesCollection().whereIn(FieldPath.documentId(), ids),
                    path = "student_profiles?parentLinked",
                    timeSelector = { it.createdAt?.toDate()?.time ?: 0L }
                ) { it.toObject(StudentProfile::class.java) }
            }
        }
    }

    fun observeAttendance(caller: UserAccount): Flow<UiState<List<AttendanceRecord>>> {
        if (!caller.isActive) return flowOf(UiState.Success(emptyList()))
        return when (caller.parsedRole) {
            UserRole.SUPER_ADMIN, UserRole.PRINCIPAL, UserRole.TEACHER -> observeQuerySorted(
                query = attendanceCollection(),
                path = "attendance",
                timeSelector = { it.createdAt?.toDate()?.time ?: 0L }
            ) { it.toObject(AttendanceRecord::class.java) }
            UserRole.STUDENT -> {
                val profileId = caller.studentProfileId
                val q = if (!profileId.isNullOrBlank()) {
                    attendanceCollection().whereEqualTo("studentProfileId", profileId)
                } else {
                    attendanceCollection().whereEqualTo("studentUserId", caller.userId)
                }
                observeQuerySorted(
                    query = q,
                    path = "attendance?student=${caller.userId}",
                    timeSelector = { it.createdAt?.toDate()?.time ?: 0L }
                ) { it.toObject(AttendanceRecord::class.java) }
            }
            UserRole.PARENT -> {
                val ids = caller.linkedStudentIds.take(10)
                if (ids.isEmpty()) {
                    flowOf(UiState.Success(emptyList()))
                } else {
                    observeQuerySorted(
                        query = attendanceCollection().whereIn("studentProfileId", ids),
                        path = "attendance?parentLinked",
                        timeSelector = { it.createdAt?.toDate()?.time ?: 0L }
                    ) { it.toObject(AttendanceRecord::class.java) }
                }
            }
        }
    }

    fun observeHomework(caller: UserAccount): Flow<UiState<List<HomeworkItem>>> {
        if (!caller.isActive) return flowOf(UiState.Success(emptyList()))
        return observeQuerySorted(homeworkCollection(), "homework", { it.createdAt?.toDate()?.time ?: 0L }) {
            it.toObject(HomeworkItem::class.java)
        }
    }

    fun observeHomeworkProgress(userId: String): Flow<UiState<Map<String, Boolean>>> = callbackFlow {
        val listener = homeworkProgressCollection(userId)
            .addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
                if (error != null) {
                    trySend(UiState.Error(handleFirestoreError(error, OperationType.LIST, "users/$userId/homework_progress")))
                    return@addSnapshotListener
                }
                val map = snapshot?.documents.orEmpty()
                    .mapNotNull { it.toObject(HomeworkProgress::class.java) }
                    .associate { it.homeworkId to it.completed }
                trySend(UiState.Success(map))
            }
        awaitClose { listener.remove() }
    }

    fun observeNotices(caller: UserAccount): Flow<UiState<List<SchoolNotice>>> {
        if (!caller.isActive) return flowOf(UiState.Success(emptyList()))
        return observeQuerySorted(noticesCollection(), "notices", { it.createdAt?.toDate()?.time ?: 0L }) {
            it.toObject(SchoolNotice::class.java)
        }
    }

    fun observeNoticeAcks(userId: String): Flow<UiState<Map<String, Boolean>>> = callbackFlow {
        val listener = noticeAcksCollection(userId)
            .addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
                if (error != null) {
                    trySend(UiState.Error(handleFirestoreError(error, OperationType.LIST, "users/$userId/notice_acks")))
                    return@addSnapshotListener
                }
                val map = snapshot?.documents.orEmpty()
                    .mapNotNull { it.toObject(NoticeAcknowledgement::class.java) }
                    .associate { it.noticeId to it.acknowledged }
                trySend(UiState.Success(map))
            }
        awaitClose { listener.remove() }
    }

    fun observeLostFound(caller: UserAccount): Flow<UiState<List<LostFoundItem>>> {
        if (!caller.isActive) return flowOf(UiState.Success(emptyList()))
        return observeQuerySorted(lostFoundCollection(), "lost_found", { it.createdAt?.toDate()?.time ?: 0L }) {
            it.toObject(LostFoundItem::class.java)
        }
    }

    fun observeTeacherMessages(caller: UserAccount): Flow<UiState<List<TeacherMessage>>> {
        if (!caller.isActive) return flowOf(UiState.Success(emptyList()))
        return when (caller.parsedRole) {
            UserRole.SUPER_ADMIN, UserRole.PRINCIPAL, UserRole.TEACHER -> observeQuerySorted(
                teacherMessagesCollection(),
                "teacher_messages",
                { it.createdAt?.toDate()?.time ?: 0L }
            ) { it.toObject(TeacherMessage::class.java) }
            UserRole.PARENT -> observeQuerySorted(
                teacherMessagesCollection().whereEqualTo("parentUserId", caller.userId),
                "teacher_messages?parent=${caller.userId}",
                { it.createdAt?.toDate()?.time ?: 0L }
            ) { it.toObject(TeacherMessage::class.java) }
            UserRole.STUDENT -> flowOf(UiState.Success(emptyList()))
        }
    }

    fun observeInvites(caller: UserAccount): Flow<UiState<List<AccountInvite>>> {
        if (!caller.isActive) return flowOf(UiState.Success(emptyList()))
        return when (caller.parsedRole) {
            UserRole.SUPER_ADMIN, UserRole.PRINCIPAL -> observeQuerySorted(
                invitesCollection(),
                "account_invites",
                { it.createdAt?.toDate()?.time ?: 0L }
            ) { it.toObject(AccountInvite::class.java) }
            UserRole.TEACHER -> observeQuerySorted(
                invitesCollection().whereEqualTo("createdByUserId", caller.userId),
                "account_invites?createdBy=${caller.userId}",
                { it.createdAt?.toDate()?.time ?: 0L }
            ) { it.toObject(AccountInvite::class.java) }
            else -> flowOf(UiState.Success(emptyList()))
        }
    }

    fun observeAuditLogs(caller: UserAccount): Flow<UiState<List<AuditLogEntry>>> {
        if (!caller.isActive || caller.parsedRole !in setOf(UserRole.SUPER_ADMIN, UserRole.PRINCIPAL)) {
            return flowOf(UiState.Success(emptyList()))
        }
        return observeQuerySorted(
            auditLogsCollection().limit(100),
            "audit_logs",
            { it.createdAt?.toDate()?.time ?: 0L }
        ) { it.toObject(AuditLogEntry::class.java) }
    }

    fun observeSchoolSettings(caller: UserAccount): Flow<UiState<SchoolSettings?>> {
        if (!caller.isActive) return flowOf(UiState.Success(null))
        return callbackFlow {
            val listener = schoolSettingsCollection().document("default")
                .addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
                    if (error != null) {
                        trySend(UiState.Error(handleFirestoreError(error, OperationType.GET, "school_settings/default")))
                        return@addSnapshotListener
                    }
                    trySend(UiState.Success(snapshot?.toObject(SchoolSettings::class.java)))
                }
            awaitClose { listener.remove() }
        }
    }

    fun observeAdminVaultCredential(caller: UserAccount): Flow<AdminVaultCredential?> {
        if (!caller.isActive || caller.parsedRole != UserRole.SUPER_ADMIN) {
            return flowOf(null)
        }
        return callbackFlow {
            val listener = adminSecurityCollection().document(caller.userId)
                .addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, _ ->
                    trySend(
                        if (snapshot != null && snapshot.exists()) {
                            snapshot.toObject(AdminVaultCredential::class.java)
                        } else {
                            null
                        }
                    )
                }
            awaitClose { listener.remove() }
        }
    }

    // --- STUDENT 5-PHOTO FACE REGISTRATION & PROFILE EDITING (Staff: Teacher / Principal / SuperAdmin) ---

    suspend fun registerStudentWithFiveFaces(
        authUid: String?,
        caller: UserAccount?,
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
    ): String {
        val actor = RbacMiddleware.verifyStaff(authUid, caller)
        val cleanName = RbacMiddleware.sanitizePlainText(fullName, 80)
        val cleanRoll = RbacMiddleware.sanitizePlainText(rollNumber, 40)
        val cleanGrade = RbacMiddleware.sanitizePlainText(gradeClass, 60)
        val cleanSection = RbacMiddleware.sanitizePlainText(section, 30)
        val cleanParentName = RbacMiddleware.sanitizePlainText(parentName, 80)
        require(cleanName.isNotBlank() && cleanRoll.isNotBlank() && cleanGrade.isNotBlank() && cleanSection.isNotBlank()) {
            "Name, Roll Number, Class, and Section are required."
        }
        require(cleanParentName.isNotBlank()) { "Parent Name is required." }
        require(faceEncodings.size == 5) { "Exactly 5 validated face photos are required for biometric registration." }

        val profileDoc = studentProfilesCollection().document()
        val profilePayload = mapOf(
            "studentUserId" to "",
            "fullName" to cleanName,
            "rollNumber" to cleanRoll,
            "gradeClass" to cleanGrade,
            "section" to cleanSection,
            "parentName" to cleanParentName,
            "parentEmail" to parentEmail.trim().lowercase().take(120),
            "parentPhone" to RbacMiddleware.sanitizePlainText(parentPhone, 30),
            "faceEncodings" to faceEncodings,
            "facePhotoCount" to 5,
            "faceMetadata" to RbacMiddleware.sanitizePlainText(faceMetadata, 200).ifBlank { "5_ANGLES" },
            "faceRegisteredAt" to FieldValue.serverTimestamp(),
            "registeredByUserId" to actor.userId,
            "registeredByRole" to actor.role,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        profileDoc.set(profilePayload).await()

        // Issue linked Student invite if email provided
        val cleanStudentEmail = studentLoginEmail.trim().lowercase()
        if (cleanStudentEmail.contains("@") && !RbacMiddleware.isBootstrappedSuperAdminEmail(cleanStudentEmail)) {
            invitesCollection().add(
                mapOf(
                    "email" to cleanStudentEmail,
                    "fullName" to cleanName,
                    "role" to UserRole.STUDENT.name,
                    "canCreateTeachers" to false,
                    "schoolName" to actor.schoolName.ifBlank { "Oakridge Smart Academy" },
                    "gradeClass" to cleanGrade,
                    "section" to cleanSection,
                    "studentCode" to cleanRoll,
                    "studentProfileId" to profileDoc.id,
                    "linkedStudentIds" to emptyList<String>(),
                    "assignedClasses" to emptyList<String>(),
                    "createdByUserId" to actor.userId,
                    "createdByRole" to actor.role,
                    "consumed" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }

        // Principal or SuperAdmin can also auto-issue linked Parent invite if parent email provided
        val cleanParentEmail = parentEmail.trim().lowercase()
        if (cleanParentEmail.contains("@") &&
            !RbacMiddleware.isBootstrappedSuperAdminEmail(cleanParentEmail) &&
            actor.parsedRole in setOf(UserRole.SUPER_ADMIN, UserRole.PRINCIPAL)
        ) {
            invitesCollection().add(
                mapOf(
                    "email" to cleanParentEmail,
                    "fullName" to cleanParentName,
                    "role" to UserRole.PARENT.name,
                    "canCreateTeachers" to false,
                    "schoolName" to actor.schoolName.ifBlank { "Oakridge Smart Academy" },
                    "gradeClass" to "Parent Portal",
                    "section" to cleanSection,
                    "studentCode" to cleanRoll,
                    "studentProfileId" to profileDoc.id,
                    "linkedStudentIds" to listOf(profileDoc.id),
                    "assignedClasses" to emptyList<String>(),
                    "createdByUserId" to actor.userId,
                    "createdByRole" to actor.role,
                    "consumed" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }

        recordAuditLog(
            actorUserId = actor.userId,
            actorEmail = actor.email,
            actorRole = actor.role,
            actionType = AuditActionType.STUDENT_FACE_REGISTERED,
            targetUserId = profileDoc.id,
            details = "Registered student $cleanName (Roll $cleanRoll, $cleanGrade-$cleanSection) with 5 face encodings"
        )
        return profileDoc.id
    }

    suspend fun updateStudentProfile(
        authUid: String?,
        caller: UserAccount?,
        existingProfile: StudentProfile,
        fullName: String,
        rollNumber: String,
        gradeClass: String,
        section: String,
        parentName: String,
        parentEmail: String,
        parentPhone: String,
        updatedFaceEncodings: List<String>? = null,
        updatedFaceMetadata: String? = null
    ) {
        val actor = RbacMiddleware.verifyStaff(authUid, caller)
        val cleanName = RbacMiddleware.sanitizePlainText(fullName, 80)
        val cleanRoll = RbacMiddleware.sanitizePlainText(rollNumber, 40)
        val cleanGrade = RbacMiddleware.sanitizePlainText(gradeClass, 60)
        val cleanSection = RbacMiddleware.sanitizePlainText(section, 30)
        val cleanParentName = RbacMiddleware.sanitizePlainText(parentName, 80)
        require(cleanName.isNotBlank() && cleanRoll.isNotBlank() && cleanGrade.isNotBlank() && cleanSection.isNotBlank()) {
            "Name, Roll Number, Class, and Section are required."
        }
        require(cleanParentName.isNotBlank()) { "Parent Name is required." }
        if (updatedFaceEncodings != null) {
            require(updatedFaceEncodings.size == 5) { "Replacing face data requires all 5 validated face photos." }
        }

        val updates = buildMap<String, Any> {
            put("fullName", cleanName)
            put("rollNumber", cleanRoll)
            put("gradeClass", cleanGrade)
            put("section", cleanSection)
            put("parentName", cleanParentName)
            put("parentEmail", parentEmail.trim().lowercase().take(120))
            put("parentPhone", RbacMiddleware.sanitizePlainText(parentPhone, 30))
            if (updatedFaceEncodings != null) {
                put("faceEncodings", updatedFaceEncodings)
                put("facePhotoCount", 5)
                put(
                    "faceMetadata",
                    RbacMiddleware.sanitizePlainText(updatedFaceMetadata.orEmpty(), 200).ifBlank { "5_ANGLES_UPDATED" }
                )
                put("faceRegisteredAt", FieldValue.serverTimestamp())
            }
            put("updatedAt", FieldValue.serverTimestamp())
        }
        studentProfilesCollection().document(existingProfile.id).update(updates).await()

        recordAuditLog(
            actorUserId = actor.userId,
            actorEmail = actor.email,
            actorRole = actor.role,
            actionType = AuditActionType.STUDENT_FACE_REGISTERED,
            targetUserId = existingProfile.id,
            details = "${actor.parsedRole.label} updated student profile $cleanName (Roll $cleanRoll${if (updatedFaceEncodings != null) ", re-enrolled 5 faces" else ""})"
        )
    }

    // --- AUTHENTICATED USER ACTIONS ---

    suspend fun updateOwnName(authUid: String?, caller: UserAccount?, fullName: String) {
        val active = RbacMiddleware.verifyAuthentication(authUid, caller)
        val sanitized = RbacMiddleware.sanitizePlainText(fullName, 80).ifBlank { active.fullName }
        usersCollection().document(active.userId).update(
            mapOf(
                "fullName" to sanitized,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
    }

    // --- STAFF ACTIONS (Attendance, Homework, Notices) ---

    suspend fun markAttendanceForStudentProfile(
        authUid: String?,
        caller: UserAccount?,
        studentProfile: StudentProfile,
        subject: String,
        status: AttendanceStatus,
        confidence: Double,
        method: VerificationMethod
    ) {
        val actor = RbacMiddleware.verifyAttendanceWriteAccess(authUid, caller)
        val cleanSubject = subject.trim().take(60)
        val todayDatePrefix = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())

        // Prevent duplicate attendance entries for the same student + subject on the same calendar day
        val existingToday = attendanceCollection()
            .whereEqualTo("studentProfileId", studentProfile.id)
            .whereEqualTo("subject", cleanSubject)
            .get()
            .await()
            .documents
            .any { doc ->
                val dateLabel = doc.getString("dateLabel").orEmpty()
                dateLabel.startsWith(todayDatePrefix)
            }
        if (existingToday) {
            throw IllegalStateException("Attendance already recorded today for ${studentProfile.fullName} in $cleanSubject.")
        }

        val today = SimpleDateFormat("yyyy-MM-dd • HH:mm", Locale.getDefault()).format(Date())
        val payload = mapOf(
            "studentProfileId" to studentProfile.id,
            "studentUserId" to studentProfile.studentUserId,
            "studentName" to studentProfile.fullName.take(80),
            "studentCode" to studentProfile.rollNumber.take(40),
            "gradeClass" to "${studentProfile.gradeClass} • ${studentProfile.section}".take(60),
            "subject" to cleanSubject,
            "status" to status.name,
            "confidence" to confidence.coerceIn(0.0, 1.0),
            "verificationMethod" to method.name,
            "markedByUserId" to actor.userId,
            "markedByName" to actor.fullName.ifBlank { actor.email }.take(80),
            "dateLabel" to today,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        attendanceCollection().add(payload).await()
        recordAuditLog(
            actorUserId = actor.userId,
            actorEmail = actor.email,
            actorRole = actor.role,
            actionType = AuditActionType.ATTENDANCE_MARKED,
            targetUserId = studentProfile.id,
            details = "${status.label} marked for ${studentProfile.fullName} (${studentProfile.rollNumber}) in $cleanSubject"
        )
    }

    suspend fun addHomework(
        authUid: String?,
        caller: UserAccount?,
        gradeClass: String,
        subject: String,
        title: String,
        description: String,
        dueDateLabel: String
    ) {
        val actor = RbacMiddleware.verifyStaff(authUid, caller)
        val cleanTitle = RbacMiddleware.sanitizePlainText(title, 100)
        val cleanSubject = RbacMiddleware.sanitizePlainText(subject, 60)
        require(cleanTitle.isNotBlank() && cleanSubject.isNotBlank()) { "Subject and title are required." }
        homeworkCollection().add(
            mapOf(
                "teacherUserId" to actor.userId,
                "teacherName" to actor.fullName.ifBlank { "Faculty" }.take(80),
                "gradeClass" to RbacMiddleware.sanitizePlainText(gradeClass, 60).ifBlank { "Grade 10 • A" },
                "subject" to cleanSubject,
                "title" to cleanTitle,
                "description" to RbacMiddleware.sanitizePlainText(description, 600),
                "dueDateLabel" to RbacMiddleware.sanitizePlainText(dueDateLabel, 40).ifBlank { "Upcoming" },
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
    }

    suspend fun toggleHomeworkCompleted(
        authUid: String?,
        caller: UserAccount?,
        homeworkId: String,
        currentlyCompleted: Boolean
    ) {
        val active = RbacMiddleware.verifyAuthentication(authUid, caller)
        val docRef = homeworkProgressCollection(active.userId).document(homeworkId)
        val existing = docRef.get().await()
        if (existing.exists()) {
            docRef.update(mapOf("completed" to !currentlyCompleted, "updatedAt" to FieldValue.serverTimestamp())).await()
        } else {
            docRef.set(
                mapOf(
                    "userId" to active.userId,
                    "homeworkId" to homeworkId,
                    "completed" to !currentlyCompleted,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
    }

    suspend fun addNotice(
        authUid: String?,
        caller: UserAccount?,
        title: String,
        body: String,
        category: NoticeCategory,
        priority: NoticePriority
    ) {
        val actor = RbacMiddleware.verifyStaff(authUid, caller)
        val cleanTitle = RbacMiddleware.sanitizePlainText(title, 100)
        val cleanBody = RbacMiddleware.sanitizePlainText(body, 1000)
        require(cleanTitle.isNotBlank() && cleanBody.isNotBlank()) { "Notice title and details are required." }
        noticesCollection().add(
            mapOf(
                "authorUserId" to actor.userId,
                "authorName" to actor.fullName.ifBlank { actor.parsedRole.label }.take(80),
                "title" to cleanTitle,
                "body" to cleanBody,
                "category" to category.name,
                "priority" to priority.name,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
    }

    suspend fun toggleNoticeAcknowledged(
        authUid: String?,
        caller: UserAccount?,
        noticeId: String,
        currentlyAcknowledged: Boolean
    ) {
        val active = RbacMiddleware.verifyAuthentication(authUid, caller)
        val docRef = noticeAcksCollection(active.userId).document(noticeId)
        val existing = docRef.get().await()
        if (existing.exists()) {
            docRef.update(mapOf("acknowledged" to !currentlyAcknowledged, "updatedAt" to FieldValue.serverTimestamp())).await()
        } else {
            docRef.set(
                mapOf(
                    "userId" to active.userId,
                    "noticeId" to noticeId,
                    "acknowledged" to !currentlyAcknowledged,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
    }

    // --- LOST & FOUND (LOST / FOUND -> CLAIMED -> RETURNED with verification) ---

    suspend fun reportLostFoundItem(
        authUid: String?,
        caller: UserAccount?,
        title: String,
        description: String,
        category: LostFoundCategory,
        location: String,
        itemType: LostFoundType,
        photoBase64: String?
    ) {
        val actor = RbacMiddleware.verifyAuthentication(authUid, caller)
        val cleanTitle = RbacMiddleware.sanitizePlainText(title, 80)
        val cleanLocation = RbacMiddleware.sanitizePlainText(location, 80)
        require(cleanTitle.isNotBlank() && cleanLocation.isNotBlank()) { "Title and campus location are required." }
        val initialStatus = if (itemType == LostFoundType.FOUND) LostFoundStatus.FOUND.name else LostFoundStatus.LOST.name
        val payload = buildMap<String, Any> {
            put("reporterUserId", actor.userId)
            put("reporterName", actor.fullName.ifBlank { actor.email }.take(80))
            put("title", cleanTitle)
            put("description", RbacMiddleware.sanitizePlainText(description, 400))
            put("category", category.name)
            put("location", cleanLocation)
            put("itemType", itemType.name)
            put("status", initialStatus)
            if (!photoBase64.isNullOrBlank()) put("photoBase64", photoBase64.take(120_000))
            put("createdAt", FieldValue.serverTimestamp())
            put("updatedAt", FieldValue.serverTimestamp())
        }
        lostFoundCollection().add(payload).await()
    }

    suspend fun claimLostFoundItemWithVerification(
        authUid: String?,
        caller: UserAccount?,
        itemId: String,
        claimedByName: String,
        verificationNote: String
    ) {
        val actor = RbacMiddleware.verifyAuthentication(authUid, caller)
        val cleanClaimant = RbacMiddleware.sanitizePlainText(claimedByName, 80)
        val cleanNote = RbacMiddleware.sanitizePlainText(verificationNote, 300)
        require(cleanClaimant.isNotBlank()) { "Claimant full name is required." }
        require(cleanNote.isNotBlank()) { "Verification details are required to claim this item." }
        lostFoundCollection().document(itemId).update(
            mapOf(
                "status" to LostFoundStatus.CLAIMED.name,
                "claimedByName" to cleanClaimant,
                "claimVerificationNote" to cleanNote,
                "verifiedByUserId" to actor.userId,
                "verifiedByName" to actor.fullName.ifBlank { actor.email }.take(80),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
    }

    suspend fun markLostFoundReturned(
        authUid: String?,
        caller: UserAccount?,
        item: LostFoundItem,
        handoffNote: String
    ) {
        val actor = RbacMiddleware.verifyAuthentication(authUid, caller)
        if (!actor.isStaff && item.reporterUserId != actor.userId) {
            throw SecurityException("Only Staff or the original reporter can confirm item return.")
        }
        val cleanHandoff = RbacMiddleware.sanitizePlainText(handoffNote, 300)
            .ifBlank { item.claimVerificationNote ?: "Returned to owner" }
        lostFoundCollection().document(item.id).update(
            mapOf(
                "status" to LostFoundStatus.RETURNED.name,
                "claimVerificationNote" to cleanHandoff,
                "verifiedByUserId" to actor.userId,
                "verifiedByName" to actor.fullName.ifBlank { actor.email }.take(80),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
    }

    suspend fun migrateLegacyLostFoundStatuses(
        authUid: String?,
        caller: UserAccount?,
        items: List<LostFoundItem>
    ) {
        val actor = caller ?: return
        if (!actor.isActive || authUid != actor.userId) return
        val legacyItems = items.filter {
            it.status == LostFoundStatus.OPEN.name &&
                (it.reporterUserId == actor.userId || actor.parsedRole in setOf(UserRole.SUPER_ADMIN, UserRole.PRINCIPAL))
        }
        legacyItems.forEach { legacy ->
            val targetStatus = if (legacy.parsedType == LostFoundType.FOUND) {
                LostFoundStatus.FOUND.name
            } else {
                LostFoundStatus.LOST.name
            }
            runCatching {
                lostFoundCollection().document(legacy.id).update(
                    mapOf("status" to targetStatus, "updatedAt" to FieldValue.serverTimestamp())
                ).await()
            }
        }
    }

    suspend fun deleteLostFoundItem(authUid: String?, caller: UserAccount?, item: LostFoundItem) {
        val actor = RbacMiddleware.verifyAuthentication(authUid, caller)
        if (actor.parsedRole !in setOf(UserRole.SUPER_ADMIN, UserRole.PRINCIPAL) &&
            item.reporterUserId != actor.userId
        ) {
            throw SecurityException("Only the reporter, Principal, or Super Admin can delete this report.")
        }
        lostFoundCollection().document(item.id).delete().await()
    }

    // --- PARENT <-> TEACHER COMMUNICATION ---

    suspend fun sendTeacherMessage(
        authUid: String?,
        caller: UserAccount?,
        childIdOrProfileId: String,
        childName: String,
        subject: String,
        message: String
    ) {
        val parent = RbacMiddleware.verifyParent(authUid, caller)
        RbacMiddleware.verifyParentChildAccess(parent, childIdOrProfileId)
        val cleanSubject = RbacMiddleware.sanitizePlainText(subject, 80)
        val cleanMessage = RbacMiddleware.sanitizePlainText(message, 800)
        require(cleanSubject.isNotBlank() && cleanMessage.isNotBlank()) { "Subject and message cannot be empty." }
        teacherMessagesCollection().add(
            mapOf(
                "parentUserId" to parent.userId,
                "parentName" to parent.fullName.ifBlank { parent.email }.take(80),
                "studentUserId" to childIdOrProfileId,
                "studentName" to RbacMiddleware.sanitizePlainText(childName, 80),
                "subject" to cleanSubject,
                "message" to cleanMessage,
                "status" to MessageStatus.OPEN.name,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
    }

    suspend fun replyToTeacherMessage(
        authUid: String?,
        caller: UserAccount?,
        messageId: String,
        replyText: String
    ) {
        val actor = RbacMiddleware.verifyStaff(authUid, caller)
        val cleanReply = RbacMiddleware.sanitizePlainText(replyText, 800)
        require(cleanReply.isNotBlank()) { "Reply message cannot be empty." }
        teacherMessagesCollection().document(messageId).update(
            mapOf(
                "teacherReply" to cleanReply,
                "repliedByName" to actor.fullName.ifBlank { actor.parsedRole.label }.take(80),
                "status" to MessageStatus.REPLIED.name,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
    }

    // --- HIERARCHY INVITES & USER GOVERNANCE ---

    suspend fun createAccountInvite(
        authUid: String?,
        caller: UserAccount?,
        email: String,
        fullName: String,
        role: UserRole,
        grantTeacherDelegation: Boolean,
        gradeClass: String,
        section: String,
        studentCode: String,
        linkedStudentIds: List<String>,
        assignedClasses: List<String>,
        allowTeacherDelegationPolicy: Boolean = true
    ) {
        val actor = RbacMiddleware.verifyCanCreateRole(
            authUserId = authUid,
            account = caller,
            targetRole = role,
            grantTeacherDelegation = grantTeacherDelegation,
            allowTeacherDelegationPolicy = allowTeacherDelegationPolicy
        )
        val cleanEmail = email.trim().lowercase().take(120)
        require(cleanEmail.contains("@")) { "Enter a valid Google email address." }
        require(!RbacMiddleware.isBootstrappedSuperAdminEmail(cleanEmail)) {
            "Permanent bootstrap Super Admin emails cannot be re-invited with another role."
        }

        val effectiveDelegation = when (actor.parsedRole) {
            UserRole.SUPER_ADMIN, UserRole.PRINCIPAL -> role == UserRole.TEACHER && grantTeacherDelegation
            else -> false
        }

        val payload = mapOf(
            "email" to cleanEmail,
            "fullName" to RbacMiddleware.sanitizePlainText(fullName, 80).ifBlank { cleanEmail.substringBefore("@") },
            "role" to role.name,
            "canCreateTeachers" to effectiveDelegation,
            "schoolName" to actor.schoolName.ifBlank { "Oakridge Smart Academy" },
            "gradeClass" to RbacMiddleware.sanitizePlainText(gradeClass, 60).ifBlank { role.label },
            "section" to RbacMiddleware.sanitizePlainText(section, 30).ifBlank { "A" },
            "studentCode" to RbacMiddleware.sanitizePlainText(studentCode, 40).ifBlank {
                "${role.name.take(3)}-${(100..999).random()}"
            },
            "linkedStudentIds" to linkedStudentIds.distinct().take(20),
            "assignedClasses" to assignedClasses.map { RbacMiddleware.sanitizePlainText(it, 60) }.filter { it.isNotBlank() }.distinct().take(30),
            "createdByUserId" to actor.userId,
            "createdByRole" to actor.role,
            "consumed" to false,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        val created = invitesCollection().add(payload).await()
        recordAuditLog(
            actorUserId = actor.userId,
            actorEmail = actor.email,
            actorRole = actor.role,
            actionType = AuditActionType.USER_CREATED,
            targetUserId = created.id,
            details = "${actor.parsedRole.label} invited $cleanEmail as ${role.label} (delegateTeachers=$effectiveDelegation)"
        )
    }

    suspend fun deleteInvite(authUid: String?, caller: UserAccount?, inviteId: String) {
        RbacMiddleware.verifyPrincipalOrAbove(authUid, caller)
        invitesCollection().document(inviteId).delete().await()
    }

    suspend fun updateUserAccount(
        authUid: String?,
        caller: UserAccount?,
        targetUser: UserAccount,
        newRole: UserRole,
        newStatus: AccountStatus,
        canCreateTeachers: Boolean,
        gradeClass: String,
        section: String,
        linkedStudentIds: List<String>,
        assignedClasses: List<String>
    ) {
        val actor = RbacMiddleware.verifyCanEditUser(authUid, caller, targetUser, newRole, newStatus)
        val cleanGrade = RbacMiddleware.sanitizePlainText(gradeClass, 60)
        val cleanSection = RbacMiddleware.sanitizePlainText(section, 30)
        val cleanAssigned = assignedClasses
            .map { RbacMiddleware.sanitizePlainText(it, 60) }
            .filter { it.isNotBlank() }
            .distinct()
            .take(30)
        val updates = if (actor.parsedRole == UserRole.SUPER_ADMIN) {
            mapOf(
                "role" to newRole.name,
                "status" to newStatus.name,
                "canCreateTeachers" to (newRole == UserRole.SUPER_ADMIN || newRole == UserRole.PRINCIPAL || (newRole == UserRole.TEACHER && canCreateTeachers)),
                "gradeClass" to cleanGrade,
                "section" to cleanSection,
                "linkedStudentIds" to linkedStudentIds.distinct().take(20),
                "assignedClasses" to cleanAssigned,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        } else {
            // Principal can edit Teachers & Students only
            mapOf(
                "status" to newStatus.name,
                "canCreateTeachers" to (newRole == UserRole.TEACHER && canCreateTeachers),
                "gradeClass" to cleanGrade,
                "section" to cleanSection,
                "assignedClasses" to cleanAssigned,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        }

        usersCollection().document(targetUser.userId).update(updates).await()

        val action = if (targetUser.parsedStatus == AccountStatus.PENDING && newStatus == AccountStatus.ACTIVE) {
            AuditActionType.USER_APPROVED
        } else {
            AuditActionType.ROLE_CHANGE
        }
        recordAuditLog(
            actorUserId = actor.userId,
            actorEmail = actor.email,
            actorRole = actor.role,
            actionType = action,
            targetUserId = targetUser.userId,
            details = "${actor.parsedRole.label} updated ${targetUser.email}: role=${newRole.name}, status=${newStatus.name}"
        )
    }

    suspend fun deleteUserAccountBySuperAdmin(
        authUid: String?,
        caller: UserAccount?,
        targetUser: UserAccount
    ) {
        val superAdmin = RbacMiddleware.verifySuperAdmin(authUid, caller)
        if (targetUser.userId == superAdmin.userId ||
            RbacMiddleware.isBootstrappedSuperAdminEmail(targetUser.email)
        ) {
            throw SecurityException("Permanent Super Admin accounts cannot be deleted.")
        }
        usersCollection().document(targetUser.userId).delete().await()
        recordAuditLog(
            actorUserId = superAdmin.userId,
            actorEmail = superAdmin.email,
            actorRole = superAdmin.role,
            actionType = AuditActionType.USER_DELETED,
            targetUserId = targetUser.userId,
            details = "Super Admin deleted account ${targetUser.email} (${targetUser.role})"
        )
    }

    suspend fun resetUserAccessBySuperAdmin(
        authUid: String?,
        caller: UserAccount?,
        targetUser: UserAccount
    ) {
        val superAdmin = RbacMiddleware.verifySuperAdmin(authUid, caller)
        if (targetUser.parsedRole == UserRole.SUPER_ADMIN && targetUser.userId == superAdmin.userId) {
            val vaultRef = adminSecurityCollection().document(superAdmin.userId)
            if (vaultRef.get().await().exists()) {
                vaultRef.update(
                    mapOf(
                        "mustChangePassword" to true,
                        "failedAttempts" to 0,
                        "lockedUntilMs" to 0L,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
        } else {
            usersCollection().document(targetUser.userId).update(
                mapOf(
                    "status" to AccountStatus.ACTIVE.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
        recordAuditLog(
            actorUserId = superAdmin.userId,
            actorEmail = superAdmin.email,
            actorRole = superAdmin.role,
            actionType = AuditActionType.PASSWORD_RESET,
            targetUserId = targetUser.userId,
            details = "Super Admin reset security credentials/access for ${targetUser.email}"
        )
    }

    suspend fun updateSchoolSettings(
        authUid: String?,
        caller: UserAccount?,
        schoolName: String,
        academicTerm: String,
        faceMatchThreshold: Double,
        allowSelfRegistration: Boolean,
        allowTeacherDelegationPolicy: Boolean
    ) {
        val superAdmin = RbacMiddleware.verifySuperAdmin(authUid, caller)
        val docRef = schoolSettingsCollection().document("default")
        val exists = docRef.get().await().exists()
        val payload = buildMap<String, Any> {
            put("schoolName", RbacMiddleware.sanitizePlainText(schoolName, 100).ifBlank { "Oakridge Smart Academy" })
            put("academicTerm", RbacMiddleware.sanitizePlainText(academicTerm, 60).ifBlank { "2026–2027 Fall Term" })
            put("faceMatchThreshold", faceMatchThreshold.coerceIn(0.5, 0.99))
            put("allowSelfRegistration", allowSelfRegistration)
            put("allowTeacherDelegationPolicy", allowTeacherDelegationPolicy)
            put("updatedByUserId", superAdmin.userId)
            if (!exists) put("createdAt", FieldValue.serverTimestamp())
            put("updatedAt", FieldValue.serverTimestamp())
        }
        if (exists) docRef.update(payload).await() else docRef.set(payload).await()
    }

    suspend fun setupAdminVaultPassword(
        authUid: String?,
        caller: UserAccount?,
        rawPassword: String
    ) {
        val superAdmin = RbacMiddleware.verifySuperAdmin(authUid, caller)
        val strengthError = PasswordHasher.validateAdminPasswordStrength(rawPassword)
        if (strengthError != null) throw IllegalArgumentException(strengthError)

        val salt = PasswordHasher.generateSaltHex()
        val hash = PasswordHasher.hashPassword(rawPassword, salt)
        val docRef = adminSecurityCollection().document(superAdmin.userId)
        val exists = docRef.get().await().exists()
        if (exists) {
            docRef.update(
                mapOf(
                    "passwordHash" to hash,
                    "salt" to salt,
                    "mustChangePassword" to false,
                    "failedAttempts" to 0,
                    "lockedUntilMs" to 0L,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } else {
            docRef.set(
                mapOf(
                    "userId" to superAdmin.userId,
                    "passwordHash" to hash,
                    "salt" to salt,
                    "mustChangePassword" to false,
                    "failedAttempts" to 0,
                    "lockedUntilMs" to 0L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
        recordAuditLog(
            actorUserId = superAdmin.userId,
            actorEmail = superAdmin.email,
            actorRole = superAdmin.role,
            actionType = AuditActionType.ADMIN_VAULT_CREATED,
            targetUserId = superAdmin.userId,
            details = "Configured Super Admin Vault PBKDF2 password"
        )
    }

    suspend fun rotateAdminVaultPassword(
        authUid: String?,
        caller: UserAccount?,
        currentPassword: String,
        newPassword: String
    ) {
        val superAdmin = RbacMiddleware.verifySuperAdmin(authUid, caller)
        val strengthError = PasswordHasher.validateAdminPasswordStrength(newPassword)
        if (strengthError != null) throw IllegalArgumentException(strengthError)
        require(currentPassword != newPassword) { "New password must differ from current vault password." }

        val docRef = adminSecurityCollection().document(superAdmin.userId)
        val cred = docRef.get().await().toObject(AdminVaultCredential::class.java)
            ?: throw IllegalStateException("Vault credential record missing.")
        if (!PasswordHasher.verifyPassword(currentPassword, cred.salt, cred.passwordHash)) {
            throw SecurityException("Current Vault password does not match.")
        }

        val salt = PasswordHasher.generateSaltHex()
        val hash = PasswordHasher.hashPassword(newPassword, salt)
        docRef.update(
            mapOf(
                "passwordHash" to hash,
                "salt" to salt,
                "mustChangePassword" to false,
                "failedAttempts" to 0,
                "lockedUntilMs" to 0L,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        recordAuditLog(
            actorUserId = superAdmin.userId,
            actorEmail = superAdmin.email,
            actorRole = superAdmin.role,
            actionType = AuditActionType.PASSWORD_RESET,
            targetUserId = superAdmin.userId,
            details = "Rotated Super Admin Vault password"
        )
    }

    suspend fun verifyAdminVaultPassword(
        authUid: String?,
        caller: UserAccount?,
        rawPassword: String
    ): AdminVaultVerifyResult {
        val superAdmin = RbacMiddleware.verifySuperAdmin(authUid, caller)
        val docRef = adminSecurityCollection().document(superAdmin.userId)
        val cred = docRef.get().await().toObject(AdminVaultCredential::class.java)
            ?: throw IllegalStateException("Super Admin Vault password is not configured yet.")

        val nowMs = System.currentTimeMillis()
        if (cred.lockedUntilMs > nowMs) {
            return AdminVaultVerifyResult.Failed(0, cred.lockedUntilMs)
        }

        val valid = PasswordHasher.verifyPassword(rawPassword, cred.salt, cred.passwordHash)
        if (valid) {
            if (cred.failedAttempts > 0 || cred.lockedUntilMs > 0L) {
                docRef.update(
                    mapOf(
                        "failedAttempts" to 0,
                        "lockedUntilMs" to 0L,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            recordAuditLog(
                actorUserId = superAdmin.userId,
                actorEmail = superAdmin.email,
                actorRole = superAdmin.role,
                actionType = AuditActionType.ADMIN_UNLOCK,
                targetUserId = superAdmin.userId,
                details = if (cred.mustChangePassword) {
                    "Super Admin vault verified — first-login password rotation required"
                } else {
                    "Super Admin Console unlocked"
                }
            )
            return if (cred.mustChangePassword) {
                AdminVaultVerifyResult.RotationRequired
            } else {
                AdminVaultVerifyResult.Unlocked
            }
        }

        val nextAttempts = cred.failedAttempts + 1
        val lockUntil = if (nextAttempts >= RbacMiddleware.MAX_VAULT_FAILED_ATTEMPTS) {
            nowMs + RbacMiddleware.VAULT_LOCKOUT_MS
        } else {
            0L
        }
        val persistedAttempts = if (lockUntil > 0L) 0 else nextAttempts
        docRef.update(
            mapOf(
                "failedAttempts" to persistedAttempts,
                "lockedUntilMs" to lockUntil,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        recordAuditLog(
            actorUserId = superAdmin.userId,
            actorEmail = superAdmin.email,
            actorRole = superAdmin.role,
            actionType = AuditActionType.ADMIN_UNLOCK_FAILED,
            targetUserId = superAdmin.userId,
            details = if (lockUntil > 0L) {
                "Vault locked for 5 minutes after ${RbacMiddleware.MAX_VAULT_FAILED_ATTEMPTS} failed unlock attempts"
            } else {
                "Failed Super Admin Console unlock attempt ($nextAttempts/${RbacMiddleware.MAX_VAULT_FAILED_ATTEMPTS})"
            }
        )
        val remaining = (RbacMiddleware.MAX_VAULT_FAILED_ATTEMPTS - nextAttempts).coerceAtLeast(0)
        return AdminVaultVerifyResult.Failed(remainingAttempts = remaining, lockedUntilMs = lockUntil)
    }

    suspend fun recordAuditLog(
        actorUserId: String,
        actorEmail: String,
        actorRole: String,
        actionType: AuditActionType,
        targetUserId: String,
        details: String
    ) {
        runCatching {
            auditLogsCollection().add(
                mapOf(
                    "actorUserId" to actorUserId.take(128),
                    "actorEmail" to actorEmail.take(120),
                    "actorRole" to actorRole.take(30),
                    "actionType" to actionType.name,
                    "targetUserId" to targetUserId.take(128),
                    "details" to details.take(300),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
    }

    private fun <T> observeQuery(
        query: Query,
        path: String,
        mapper: (DocumentSnapshot) -> T?
    ): Flow<UiState<List<T>>> = callbackFlow {
        val listener = query.addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
            if (error != null) {
                trySend(UiState.Error(handleFirestoreError(error, OperationType.LIST, path)))
                return@addSnapshotListener
            }
            trySend(UiState.Success(snapshot?.documents?.mapNotNull(mapper).orEmpty()))
        }
        awaitClose { listener.remove() }
    }

    private fun <T> observeQuerySorted(
        query: Query,
        path: String,
        timeSelector: (T) -> Long,
        mapper: (DocumentSnapshot) -> T?
    ): Flow<UiState<List<T>>> = callbackFlow {
        val listener = query.addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
            if (error != null) {
                trySend(UiState.Error(handleFirestoreError(error, OperationType.LIST, path)))
                return@addSnapshotListener
            }
            val list = snapshot?.documents
                ?.mapNotNull(mapper)
                ?.sortedByDescending(timeSelector)
                .orEmpty()
            trySend(UiState.Success(list))
        }
        awaitClose { listener.remove() }
    }
}
