package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class UserRole(val label: String) {
    SUPER_ADMIN("Super Admin"),
    PRINCIPAL("Principal"),
    TEACHER("Teacher"),
    PARENT("Parent"),
    STUDENT("Student");

    companion object {
        fun fromRaw(raw: String): UserRole =
            entries.firstOrNull { it.name == raw } ?: STUDENT
    }
}

enum class AccountStatus(val label: String) {
    PENDING("Pending Approval"),
    ACTIVE("Active"),
    SUSPENDED("Suspended");

    companion object {
        fun fromRaw(raw: String): AccountStatus =
            entries.firstOrNull { it.name == raw } ?: PENDING
    }
}

enum class AttendanceStatus(val label: String) {
    PRESENT("Present"),
    LATE("Late"),
    ABSENT("Absent");

    companion object {
        fun fromRaw(raw: String): AttendanceStatus =
            entries.firstOrNull { it.name == raw } ?: PRESENT
    }
}

enum class VerificationMethod(val label: String) {
    FACE_RECOGNITION("Face Recognition"),
    MANUAL_CHECKIN("Manual Check-In");

    companion object {
        fun fromRaw(raw: String): VerificationMethod =
            entries.firstOrNull { it.name == raw } ?: FACE_RECOGNITION
    }
}

enum class LostFoundCategory(val label: String) {
    ELECTRONICS("Electronics"),
    BOOKS("Books"),
    UNIFORM("Uniform"),
    BOTTLE("Bottle"),
    OTHER("Other");

    companion object {
        fun fromRaw(raw: String): LostFoundCategory =
            entries.firstOrNull { it.name == raw } ?: OTHER
    }
}

enum class LostFoundType(val label: String) {
    LOST("Lost"),
    FOUND("Found");

    companion object {
        fun fromRaw(raw: String): LostFoundType =
            entries.firstOrNull { it.name == raw } ?: LOST
    }
}

enum class LostFoundStatus(val label: String) {
    LOST("Lost"),
    FOUND("Found"),
    CLAIMED("Claimed"),
    RETURNED("Returned"),
    OPEN("Open");

    companion object {
        fun fromRaw(raw: String): LostFoundStatus =
            entries.firstOrNull { it.name == raw } ?: OPEN
    }
}

enum class NoticeCategory(val label: String) {
    ACADEMICS("Academics"),
    EVENTS("Events"),
    SPORTS("Sports"),
    ADMIN("Admin");

    companion object {
        fun fromRaw(raw: String): NoticeCategory =
            entries.firstOrNull { it.name == raw } ?: ACADEMICS
    }
}

enum class NoticePriority(val label: String) {
    URGENT("Urgent"),
    GENERAL("General"),
    EVENT("Event");

    companion object {
        fun fromRaw(raw: String): NoticePriority =
            entries.firstOrNull { it.name == raw } ?: GENERAL
    }
}

enum class MessageStatus(val label: String) {
    OPEN("Awaiting Reply"),
    REPLIED("Replied");

    companion object {
        fun fromRaw(raw: String): MessageStatus =
            entries.firstOrNull { it.name == raw } ?: OPEN
    }
}

enum class AuditActionType(val label: String) {
    LOGIN_ATTEMPT("Login Attempt"),
    ROLE_CHANGE("Role Updated"),
    USER_CREATED("User Provisioned"),
    USER_APPROVED("Account Approved"),
    USER_DELETED("Account Removed"),
    PASSWORD_RESET("Security Reset"),
    ADMIN_VAULT_CREATED("Admin Vault Configured"),
    ADMIN_UNLOCK("Admin Console Unlocked"),
    ADMIN_UNLOCK_FAILED("Admin Unlock Failed"),
    STUDENT_FACE_REGISTERED("Student 5-Face Registered"),
    ATTENDANCE_MARKED("Attendance Marked");

    companion object {
        fun fromRaw(raw: String): AuditActionType =
            entries.firstOrNull { it.name == raw } ?: LOGIN_ATTEMPT
    }
}

@Keep
@IgnoreExtraProperties
data class UserAccount(
    @DocumentId val id: String = "",
    val userId: String = "",
    val fullName: String = "",
    val email: String = "",
    val role: String = UserRole.STUDENT.name,
    val status: String = AccountStatus.PENDING.name,
    val createdByUserId: String = "",
    val createdByRole: String = "",
    val canCreateTeachers: Boolean = false,
    val schoolName: String = "Oakridge Smart Academy",
    val gradeClass: String = "Grade 10",
    val section: String = "A",
    val studentCode: String = "",
    val studentProfileId: String? = null,
    val linkedStudentIds: List<String> = emptyList(),
    val assignedClasses: List<String> = emptyList(),
    val faceEnrolled: Boolean = false,
    val faceSignature: String? = null,
    val inviteId: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val parsedRole: UserRole get() = UserRole.fromRaw(role)
    val parsedStatus: AccountStatus get() = AccountStatus.fromRaw(status)
    val isActive: Boolean get() = parsedStatus == AccountStatus.ACTIVE
    val isStaff: Boolean get() = isActive && parsedRole in setOf(UserRole.SUPER_ADMIN, UserRole.PRINCIPAL, UserRole.TEACHER)
}

@Keep
@IgnoreExtraProperties
data class AccountInvite(
    @DocumentId val id: String = "",
    val email: String = "",
    val fullName: String = "",
    val role: String = UserRole.STUDENT.name,
    val canCreateTeachers: Boolean = false,
    val schoolName: String = "Oakridge Smart Academy",
    val gradeClass: String = "Grade 10",
    val section: String = "A",
    val studentCode: String = "",
    val studentProfileId: String? = null,
    val linkedStudentIds: List<String> = emptyList(),
    val assignedClasses: List<String> = emptyList(),
    val createdByUserId: String = "",
    val createdByRole: String = "",
    val consumed: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val parsedRole: UserRole get() = UserRole.fromRaw(role)
}

@Keep
@IgnoreExtraProperties
data class StudentProfile(
    @DocumentId val id: String = "",
    val studentUserId: String = "",
    val fullName: String = "",
    val rollNumber: String = "",
    val gradeClass: String = "",
    val section: String = "",
    val parentName: String = "",
    val parentEmail: String = "",
    val parentPhone: String = "",
    val faceEncodings: List<String> = emptyList(),
    val facePhotoCount: Int = 0,
    val faceMetadata: String = "",
    val faceRegisteredAt: Timestamp? = null,
    val registeredByUserId: String = "",
    val registeredByRole: String = UserRole.TEACHER.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AdminVaultCredential(
    @DocumentId val id: String = "",
    val userId: String = "",
    val passwordHash: String = "",
    val salt: String = "",
    val mustChangePassword: Boolean = false,
    val failedAttempts: Int = 0,
    val lockedUntilMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AttendanceRecord(
    @DocumentId val id: String = "",
    val studentProfileId: String = "",
    val studentUserId: String = "",
    val studentName: String = "",
    val studentCode: String = "",
    val gradeClass: String = "",
    val subject: String = "",
    val status: String = AttendanceStatus.PRESENT.name,
    val confidence: Double = 0.0,
    val verificationMethod: String = VerificationMethod.FACE_RECOGNITION.name,
    val markedByUserId: String = "",
    val markedByName: String = "",
    val dateLabel: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val parsedStatus: AttendanceStatus get() = AttendanceStatus.fromRaw(status)
    val parsedMethod: VerificationMethod get() = VerificationMethod.fromRaw(verificationMethod)
}

@Keep
@IgnoreExtraProperties
data class HomeworkItem(
    @DocumentId val id: String = "",
    val teacherUserId: String = "",
    val teacherName: String = "",
    val gradeClass: String = "",
    val subject: String = "",
    val title: String = "",
    val description: String = "",
    val dueDateLabel: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class HomeworkProgress(
    @DocumentId val id: String = "",
    val userId: String = "",
    val homeworkId: String = "",
    val completed: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SchoolNotice(
    @DocumentId val id: String = "",
    val authorUserId: String = "",
    val authorName: String = "",
    val title: String = "",
    val body: String = "",
    val category: String = NoticeCategory.ACADEMICS.name,
    val priority: String = NoticePriority.GENERAL.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val parsedCategory: NoticeCategory get() = NoticeCategory.fromRaw(category)
    val parsedPriority: NoticePriority get() = NoticePriority.fromRaw(priority)
}

@Keep
@IgnoreExtraProperties
data class NoticeAcknowledgement(
    @DocumentId val id: String = "",
    val userId: String = "",
    val noticeId: String = "",
    val acknowledged: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class LostFoundItem(
    @DocumentId val id: String = "",
    val reporterUserId: String = "",
    val reporterName: String = "",
    val title: String = "",
    val description: String = "",
    val category: String = LostFoundCategory.OTHER.name,
    val location: String = "",
    val itemType: String = LostFoundType.LOST.name,
    val status: String = LostFoundStatus.LOST.name,
    val photoBase64: String? = null,
    val claimedByName: String? = null,
    val claimVerificationNote: String? = null,
    val verifiedByUserId: String? = null,
    val verifiedByName: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val parsedCategory: LostFoundCategory get() = LostFoundCategory.fromRaw(category)
    val parsedType: LostFoundType get() = LostFoundType.fromRaw(itemType)
    val parsedStatus: LostFoundStatus get() {
        val raw = LostFoundStatus.fromRaw(status)
        return if (raw == LostFoundStatus.OPEN) {
            if (parsedType == LostFoundType.FOUND) LostFoundStatus.FOUND else LostFoundStatus.LOST
        } else {
            raw
        }
    }
    val isActiveOpen: Boolean get() = parsedStatus == LostFoundStatus.LOST || parsedStatus == LostFoundStatus.FOUND
}

@Keep
@IgnoreExtraProperties
data class TeacherMessage(
    @DocumentId val id: String = "",
    val parentUserId: String = "",
    val parentName: String = "",
    val studentUserId: String = "",
    val studentName: String = "",
    val subject: String = "",
    val message: String = "",
    val teacherReply: String? = null,
    val repliedByName: String? = null,
    val status: String = MessageStatus.OPEN.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val parsedStatus: MessageStatus get() = MessageStatus.fromRaw(status)
}

@Keep
@IgnoreExtraProperties
data class SchoolSettings(
    @DocumentId val id: String = "",
    val schoolName: String = "Oakridge Smart Academy",
    val academicTerm: String = "2026–2027 Fall Term",
    val faceMatchThreshold: Double = 0.85,
    val allowSelfRegistration: Boolean = true,
    val allowTeacherDelegationPolicy: Boolean = true,
    val updatedByUserId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AuditLogEntry(
    @DocumentId val id: String = "",
    val actorUserId: String = "",
    val actorEmail: String = "",
    val actorRole: String = "",
    val actionType: String = AuditActionType.LOGIN_ATTEMPT.name,
    val targetUserId: String = "",
    val details: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    val parsedAction: AuditActionType get() = AuditActionType.fromRaw(actionType)
}
