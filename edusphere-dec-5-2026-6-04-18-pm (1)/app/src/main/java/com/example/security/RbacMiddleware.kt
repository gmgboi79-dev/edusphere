package com.example.security

import com.example.data.AccountStatus
import com.example.data.UserAccount
import com.example.data.UserRole
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * Cryptographic password hashing & strength enforcement for Super Admin authentication & resets.
 * Uses PBKDF2WithHmacSHA256 with a 128-bit SecureRandom salt and 120,000 iterations.
 */
object PasswordHasher {
    private const val ALGORITHM = "PBKDF2WithHmacSHA256"
    private const val ITERATIONS = 120_000
    private const val KEY_LENGTH_BITS = 256
    private const val SALT_BYTES = 16
    const val MIN_ADMIN_PASSWORD_LENGTH = 12

    fun validateAdminPasswordStrength(password: String): String? {
        if (password.length < MIN_ADMIN_PASSWORD_LENGTH) {
            return "Password must be at least $MIN_ADMIN_PASSWORD_LENGTH characters."
        }
        if (password.none { it.isUpperCase() }) {
            return "Password must include at least one uppercase letter."
        }
        if (password.none { it.isLowerCase() }) {
            return "Password must include at least one lowercase letter."
        }
        if (password.none { it.isDigit() }) {
            return "Password must include at least one number."
        }
        if (password.none { !it.isLetterOrDigit() }) {
            return "Password must include at least one special symbol."
        }
        return null
    }

    fun generateSaltHex(): String {
        val bytes = ByteArray(SALT_BYTES)
        SecureRandom().nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }

    fun hashPassword(password: String, saltHex: String): String {
        val salt = hexToBytes(saltHex)
        val spec = PBEKeySpec(password.toCharArray(), salt, ITERATIONS, KEY_LENGTH_BITS)
        val factory = SecretKeyFactory.getInstance(ALGORITHM)
        val encoded = factory.generateSecret(spec).encoded
        spec.clearPassword()
        return encoded.joinToString("") { "%02x".format(it) }
    }

    fun verifyPassword(password: String, saltHex: String, expectedHashHex: String): Boolean {
        val computed = hashPassword(password, saltHex)
        return MessageDigest.isEqual(
            computed.toByteArray(Charsets.UTF_8),
            expectedHashHex.toByteArray(Charsets.UTF_8)
        )
    }

    private fun hexToBytes(hex: String): ByteArray {
        val clean = hex.trim()
        require(clean.length % 2 == 0) { "Invalid hex salt length" }
        return ByteArray(clean.length / 2) { index ->
            clean.substring(index * 2, index * 2 + 2).toInt(16).toByte()
        }
    }
}

/**
 * Application-layer 5-tier RBAC middleware mirroring Firestore security rules.
 * Hierarchy: SUPER_ADMIN -> PRINCIPAL -> TEACHER -> PARENT -> STUDENT.
 */
object RbacMiddleware {

    val BOOTSTRAPPED_SUPER_ADMIN_EMAILS: Set<String> = setOf(
        "neuroforge3@gmail.com",
        "gmg4750@gmail.com"
    )
    const val ADMIN_SESSION_TIMEOUT_MS = 15L * 60L * 1000L // 15 minutes inactivity lock
    const val MAX_VAULT_FAILED_ATTEMPTS = 5
    const val VAULT_LOCKOUT_MS = 5L * 60L * 1000L // 5 minutes lockout after repeated failed unlocks

    fun isBootstrappedSuperAdminEmail(email: String?): Boolean {
        val clean = email?.trim()?.lowercase() ?: return false
        return clean in BOOTSTRAPPED_SUPER_ADMIN_EMAILS
    }

    fun sanitizePlainText(input: String, maxLength: Int): String {
        if (maxLength <= 0) return ""
        val filtered = buildString(input.length) {
            for (ch in input) {
                when {
                    ch == '<' || ch == '>' -> Unit
                    ch == '\n' || ch == '\r' || ch == '\t' -> append(' ')
                    ch.code < 0x20 || ch.code == 0x7F -> Unit
                    else -> append(ch)
                }
            }
        }
        return filtered.trim().replace(Regex("\\s{2,}"), " ").take(maxLength)
    }

    fun verifyAuthentication(authUserId: String?, account: UserAccount?): UserAccount {
        if (authUserId.isNullOrBlank()) {
            throw SecurityException("Authentication required: no signed-in user session.")
        }
        if (account == null || account.userId != authUserId) {
            throw SecurityException("Account record missing or mismatched for authenticated user.")
        }
        if (account.parsedStatus != AccountStatus.ACTIVE) {
            throw SecurityException("Account status is ${account.parsedStatus.label}. Active approval required.")
        }
        return account
    }

    fun verifySuperAdmin(authUserId: String?, account: UserAccount?): UserAccount {
        val active = verifyAuthentication(authUserId, account)
        if (active.parsedRole != UserRole.SUPER_ADMIN) {
            throw SecurityException("Access denied: Super Admin privileges required.")
        }
        return active
    }

    fun verifyPrincipalOrAbove(authUserId: String?, account: UserAccount?): UserAccount {
        val active = verifyAuthentication(authUserId, account)
        if (active.parsedRole != UserRole.SUPER_ADMIN && active.parsedRole != UserRole.PRINCIPAL) {
            throw SecurityException("Access denied: Principal or Super Admin privileges required.")
        }
        return active
    }

    fun verifyStaff(authUserId: String?, account: UserAccount?): UserAccount {
        val active = verifyAuthentication(authUserId, account)
        if (active.parsedRole !in setOf(UserRole.SUPER_ADMIN, UserRole.PRINCIPAL, UserRole.TEACHER)) {
            throw SecurityException("Access denied: Staff (Teacher, Principal, or Super Admin) role required.")
        }
        return active
    }

    fun verifyTeacher(authUserId: String?, account: UserAccount?): UserAccount {
        val active = verifyAuthentication(authUserId, account)
        if (active.parsedRole != UserRole.TEACHER) {
            throw SecurityException("Access denied: Teacher role required.")
        }
        return active
    }

    fun verifyParent(authUserId: String?, account: UserAccount?): UserAccount {
        val active = verifyAuthentication(authUserId, account)
        if (active.parsedRole != UserRole.PARENT) {
            throw SecurityException("Access denied: Parent role required.")
        }
        return active
    }

    fun verifyStudent(authUserId: String?, account: UserAccount?): UserAccount {
        val active = verifyAuthentication(authUserId, account)
        if (active.parsedRole != UserRole.STUDENT) {
            throw SecurityException("Access denied: Student role required.")
        }
        return active
    }

    fun verifyCanCreateRole(
        authUserId: String?,
        account: UserAccount?,
        targetRole: UserRole,
        grantTeacherDelegation: Boolean,
        allowTeacherDelegationPolicy: Boolean = true
    ): UserAccount {
        val actor = verifyAuthentication(authUserId, account)
        when (actor.parsedRole) {
            UserRole.SUPER_ADMIN -> Unit
            UserRole.PRINCIPAL -> {
                if (targetRole !in setOf(UserRole.TEACHER, UserRole.PARENT, UserRole.STUDENT)) {
                    throw SecurityException("Principals can create Teachers, Parents, and Students only.")
                }
            }
            UserRole.TEACHER -> {
                if (targetRole == UserRole.STUDENT) {
                    if (grantTeacherDelegation) {
                        throw SecurityException("Students cannot receive Teacher creation permissions.")
                    }
                } else if (targetRole == UserRole.TEACHER) {
                    if (!allowTeacherDelegationPolicy) {
                        throw SecurityException("System policy has temporarily disabled colleague Teacher onboarding.")
                    }
                    if (!actor.canCreateTeachers) {
                        throw SecurityException("Only Teachers created by a Principal or Super Admin can create other Teachers.")
                    }
                    if (grantTeacherDelegation) {
                        throw SecurityException("Only Principals or Super Admins can grant Teacher-creation delegation.")
                    }
                } else {
                    throw SecurityException("Teachers can only add Students or delegated Teachers.")
                }
            }
            UserRole.PARENT, UserRole.STUDENT -> {
                throw SecurityException("${actor.parsedRole.label} accounts cannot create any user accounts.")
            }
        }
        return actor
    }

    fun verifyCanEditUser(
        authUserId: String?,
        account: UserAccount?,
        targetUser: UserAccount,
        newRole: UserRole,
        newStatus: AccountStatus
    ): UserAccount {
        val actor = verifyPrincipalOrAbove(authUserId, account)
        if (actor.parsedRole == UserRole.SUPER_ADMIN) {
            if (isBootstrappedSuperAdminEmail(targetUser.email) &&
                (newRole != UserRole.SUPER_ADMIN || newStatus != AccountStatus.ACTIVE)
            ) {
                throw SecurityException("Permanent Super Admin account cannot be demoted or suspended.")
            }
            return actor
        }
        // Principal permissions: Edit Teachers & Students only
        if (targetUser.parsedRole !in setOf(UserRole.TEACHER, UserRole.STUDENT) ||
            newRole !in setOf(UserRole.TEACHER, UserRole.STUDENT)
        ) {
            throw SecurityException("Principals can only edit Teacher and Student accounts.")
        }
        return actor
    }

    fun verifyAttendanceWriteAccess(authUserId: String?, account: UserAccount?): UserAccount {
        return verifyStaff(authUserId, account)
    }

    fun verifyParentChildAccess(parent: UserAccount, studentIdOrProfileId: String) {
        if (parent.parsedRole != UserRole.PARENT) {
            throw SecurityException("Access denied: Parent account required.")
        }
        if (studentIdOrProfileId !in parent.linkedStudentIds) {
            throw SecurityException("Access denied: Child record is not linked to this Parent.")
        }
    }
}
