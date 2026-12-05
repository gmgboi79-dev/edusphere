package com.example

import com.example.core.FaceEncodingUtils
import com.example.data.AccountStatus
import com.example.data.LostFoundItem
import com.example.data.LostFoundStatus
import com.example.data.LostFoundType
import com.example.data.UserAccount
import com.example.data.UserRole
import com.example.security.PasswordHasher
import com.example.security.RbacMiddleware
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class RbacMiddlewareTest {

    private fun account(
        uid: String = "uid_1",
        email: String = "user@oakridge.edu",
        role: UserRole = UserRole.STUDENT,
        status: AccountStatus = AccountStatus.ACTIVE,
        canCreateTeachers: Boolean = false,
        linkedStudents: List<String> = emptyList()
    ) = UserAccount(
        userId = uid,
        fullName = "Test User",
        email = email,
        role = role.name,
        status = status.name,
        canCreateTeachers = canCreateTeachers,
        linkedStudentIds = linkedStudents
    )

    @Test
    fun passwordStrengthValidation_enforcesAllRules() {
        assertNotNull(PasswordHasher.validateAdminPasswordStrength("short"))
        assertNotNull(PasswordHasher.validateAdminPasswordStrength("alllowercase12!"))
        assertNotNull(PasswordHasher.validateAdminPasswordStrength("ALLUPPERCASE12!"))
        assertNotNull(PasswordHasher.validateAdminPasswordStrength("NoNumbersHere!!"))
        assertNotNull(PasswordHasher.validateAdminPasswordStrength("NoSpecialChar123"))
        assertNull(PasswordHasher.validateAdminPasswordStrength("EduSphere#2026!"))
    }

    @Test
    fun pbkdf2Hashing_verifiesCorrectlyWithSalt() {
        val salt = PasswordHasher.generateSaltHex()
        val hash = PasswordHasher.hashPassword("EduSphere#2026!", salt)
        assertTrue(PasswordHasher.verifyPassword("EduSphere#2026!", salt, hash))
        assertFalse(PasswordHasher.verifyPassword("WrongPassword#2026!", salt, hash))
    }

    @Test
    fun dualSuperAdminBootstrapEmailCheck_matchesBothPermanentEmails() {
        assertTrue(RbacMiddleware.isBootstrappedSuperAdminEmail("Neuroforge3@gmail.com"))
        assertTrue(RbacMiddleware.isBootstrappedSuperAdminEmail("neuroforge3@gmail.com"))
        assertTrue(RbacMiddleware.isBootstrappedSuperAdminEmail("gmg4750@gmail.com"))
        assertTrue(RbacMiddleware.isBootstrappedSuperAdminEmail("GMG4750@GMAIL.COM"))
        assertFalse(RbacMiddleware.isBootstrappedSuperAdminEmail("random.teacher@gmail.com"))
    }

    @Test
    fun middleware_blocksPendingAndMismatchedAccounts() {
        val pendingStudent = account(status = AccountStatus.PENDING)
        assertThrows(SecurityException::class.java) {
            RbacMiddleware.verifyAuthentication("uid_1", pendingStudent)
        }
        assertThrows(SecurityException::class.java) {
            RbacMiddleware.verifyAuthentication("other_uid", account())
        }
        assertThrows(SecurityException::class.java) {
            RbacMiddleware.verifyAuthentication(null, account())
        }
    }

    @Test
    fun middleware_enforcesFiveTierHierarchyAndAttendanceIsolation() {
        val student = account(role = UserRole.STUDENT)
        val parent = account(role = UserRole.PARENT, linkedStudents = listOf("profile_1"))
        val teacher = account(role = UserRole.TEACHER)
        val principal = account(role = UserRole.PRINCIPAL)
        val superAdmin = account(role = UserRole.SUPER_ADMIN, email = "neuroforge3@gmail.com")

        assertThrows(SecurityException::class.java) { RbacMiddleware.verifySuperAdmin("uid_1", principal) }
        assertThrows(SecurityException::class.java) { RbacMiddleware.verifySuperAdmin("uid_1", teacher) }
        assertThrows(SecurityException::class.java) { RbacMiddleware.verifyPrincipalOrAbove("uid_1", teacher) }
        assertThrows(SecurityException::class.java) { RbacMiddleware.verifyTeacher("uid_1", parent) }
        assertThrows(SecurityException::class.java) { RbacMiddleware.verifyAttendanceWriteAccess("uid_1", student) }
        assertThrows(SecurityException::class.java) { RbacMiddleware.verifyAttendanceWriteAccess("uid_1", parent) }

        RbacMiddleware.verifyAttendanceWriteAccess("uid_1", teacher)
        RbacMiddleware.verifyAttendanceWriteAccess("uid_1", principal)
        RbacMiddleware.verifyAttendanceWriteAccess("uid_1", superAdmin)

        RbacMiddleware.verifyParentChildAccess(parent, "profile_1")
        assertThrows(SecurityException::class.java) {
            RbacMiddleware.verifyParentChildAccess(parent, "unlinked_child")
        }
    }

    @Test
    fun middleware_enforcesAccountCreationAndTeacherDelegationPolicyRules() {
        val superAdmin = account(role = UserRole.SUPER_ADMIN, email = "neuroforge3@gmail.com")
        val principal = account(role = UserRole.PRINCIPAL)
        val delegatedTeacher = account(role = UserRole.TEACHER, canCreateTeachers = true)
        val nonDelegatedTeacher = account(role = UserRole.TEACHER, canCreateTeachers = false)
        val parent = account(role = UserRole.PARENT)
        val student = account(role = UserRole.STUDENT)

        // SuperAdmin can create Principal & Teacher with delegation
        RbacMiddleware.verifyCanCreateRole("uid_1", superAdmin, UserRole.PRINCIPAL, false)
        RbacMiddleware.verifyCanCreateRole("uid_1", superAdmin, UserRole.TEACHER, true)

        // Principal can create Teachers, Parents, Students - NOT Principal or SuperAdmin
        RbacMiddleware.verifyCanCreateRole("uid_1", principal, UserRole.TEACHER, true)
        assertThrows(SecurityException::class.java) {
            RbacMiddleware.verifyCanCreateRole("uid_1", principal, UserRole.PRINCIPAL, false)
        }

        // Delegated Teacher can create Teachers ONLY when system delegation policy is enabled
        RbacMiddleware.verifyCanCreateRole(
            authUserId = "uid_1",
            account = delegatedTeacher,
            targetRole = UserRole.TEACHER,
            grantTeacherDelegation = false,
            allowTeacherDelegationPolicy = true
        )
        assertThrows(SecurityException::class.java) {
            RbacMiddleware.verifyCanCreateRole(
                authUserId = "uid_1",
                account = delegatedTeacher,
                targetRole = UserRole.TEACHER,
                grantTeacherDelegation = false,
                allowTeacherDelegationPolicy = false
            )
        }
        RbacMiddleware.verifyCanCreateRole("uid_1", delegatedTeacher, UserRole.STUDENT, false)
        assertThrows(SecurityException::class.java) {
            RbacMiddleware.verifyCanCreateRole("uid_1", delegatedTeacher, UserRole.TEACHER, true)
        }

        // Non-delegated Teacher CANNOT create other Teachers, only Students
        assertThrows(SecurityException::class.java) {
            RbacMiddleware.verifyCanCreateRole("uid_1", nonDelegatedTeacher, UserRole.TEACHER, false)
        }
        RbacMiddleware.verifyCanCreateRole("uid_1", nonDelegatedTeacher, UserRole.STUDENT, false)

        // Parent & Student cannot create any account
        assertThrows(SecurityException::class.java) {
            RbacMiddleware.verifyCanCreateRole("uid_1", parent, UserRole.STUDENT, false)
        }
        assertThrows(SecurityException::class.java) {
            RbacMiddleware.verifyCanCreateRole("uid_1", student, UserRole.STUDENT, false)
        }
    }

    @Test
    fun middleware_protectsPermanentSuperAdminFromDemotion() {
        val superAdmin1 = account(uid = "sa_1", email = "neuroforge3@gmail.com", role = UserRole.SUPER_ADMIN)
        val superAdmin2 = account(uid = "sa_2", email = "gmg4750@gmail.com", role = UserRole.SUPER_ADMIN)

        assertThrows(SecurityException::class.java) {
            RbacMiddleware.verifyCanEditUser("sa_1", superAdmin1, superAdmin2, UserRole.PRINCIPAL, AccountStatus.ACTIVE)
        }
        assertThrows(SecurityException::class.java) {
            RbacMiddleware.verifyCanEditUser("sa_1", superAdmin1, superAdmin2, UserRole.SUPER_ADMIN, AccountStatus.SUSPENDED)
        }
    }

    @Test
    fun faceEncodingUtils_bestMatchThresholdAndMetadataWorkCorrectly() {
        val encodings = listOf(
            "0.7500,0.7400,0.6800,1.4000,0.8200",
            "0.8100,0.7000,0.6900,1.3800,0.8400",
            "0.7000,0.8200,0.6800,1.4100,0.8300",
            "0.7600,0.7500,0.7000,1.4200,0.8500",
            "0.7550,0.7450,0.7400,1.4050,0.8250"
        )
        val closeLive = "0.7510,0.7410,0.6810,1.4010,0.8210"
        val distantLive = "0.1000,1.9000,2.5000,0.2000,2.8000"

        val closeScore = FaceEncodingUtils.bestMatchScore(encodings, closeLive)
        val distantScore = FaceEncodingUtils.bestMatchScore(encodings, distantLive)

        assertTrue(closeScore >= 0.95)
        assertTrue(FaceEncodingUtils.isMatchAboveThreshold(closeScore, 0.85))
        assertFalse(FaceEncodingUtils.isMatchAboveThreshold(distantScore, 0.85))

        val metadata = FaceEncodingUtils.buildFaceMetadata("CAMERA_5_ANGLES", listOf(88, 92, 90, 86, 94))
        assertTrue(metadata.contains("CAMERA_5_ANGLES|5_ANGLES|avgQuality=90%"))
    }

    @Test
    fun lostFoundModel_mapsLegacyOpenStatusToLostOrFound() {
        val legacyLost = LostFoundItem(
            id = "lf_1",
            itemType = LostFoundType.LOST.name,
            status = LostFoundStatus.OPEN.name
        )
        val legacyFound = LostFoundItem(
            id = "lf_2",
            itemType = LostFoundType.FOUND.name,
            status = LostFoundStatus.OPEN.name
        )
        val claimed = LostFoundItem(
            id = "lf_3",
            itemType = LostFoundType.FOUND.name,
            status = LostFoundStatus.CLAIMED.name
        )

        assertEquals(LostFoundStatus.LOST, legacyLost.parsedStatus)
        assertEquals(LostFoundStatus.FOUND, legacyFound.parsedStatus)
        assertEquals(LostFoundStatus.CLAIMED, claimed.parsedStatus)
        assertTrue(legacyLost.isActiveOpen)
        assertTrue(legacyFound.isActiveOpen)
        assertFalse(claimed.isActiveOpen)
    }

    @Test
    fun sanitizePlainText_stripsHtmlAndControlCharsAndEnforcesMaxLength() {
        val dirty = "  <script>alert('xss')</script>Hello\u0000   World\n\tEduSphere  "
        val clean = RbacMiddleware.sanitizePlainText(dirty, 80)
        assertFalse(clean.contains('<'))
        assertFalse(clean.contains('>'))
        assertFalse(clean.contains('\u0000'))
        assertEquals("scriptalert('xss')/scriptHello World EduSphere", clean)

        val truncated = RbacMiddleware.sanitizePlainText("ABCDEFGHIJ", 5)
        assertEquals("ABCDE", truncated)
    }
}
