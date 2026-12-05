package com.example

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.example.core.UiState
import com.example.data.AccountStatus
import com.example.data.AttendanceRecord
import com.example.data.AttendanceStatus
import com.example.data.LostFoundCategory
import com.example.data.LostFoundItem
import com.example.data.LostFoundStatus
import com.example.data.LostFoundType
import com.example.data.UserAccount
import com.example.data.UserRole
import com.example.ui.components.LostFoundAnalyticsCard
import com.example.ui.components.MonthlyAttendanceTrendCard
import com.example.ui.components.WeeklyAttendanceChartCard
import com.example.ui.screens.AdminAuthGate
import com.example.ui.screens.LostFoundScreen
import com.example.ui.theme.EduSphereTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun readAppName_matchesEduSphere() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("EduSphere", appName)
    }

    @Test
    fun lostFoundScreen_filtersByLifecycleStatusesCorrectly() {
        val teacher = UserAccount(
            userId = "teacher_1",
            fullName = "Ms. Elena",
            email = "elena@oakridge.edu",
            role = UserRole.TEACHER.name,
            status = AccountStatus.ACTIVE.name
        )
        val items = listOf(
            LostFoundItem(
                id = "item_1",
                reporterUserId = "student_1",
                reporterName = "Maya",
                title = "TI-84 Calculator",
                description = "Silver graphing calculator",
                category = LostFoundCategory.ELECTRONICS.name,
                location = "Room 204",
                itemType = LostFoundType.LOST.name,
                status = LostFoundStatus.LOST.name
            ),
            LostFoundItem(
                id = "item_2",
                reporterUserId = "teacher_1",
                reporterName = "Ms. Elena",
                title = "Blue HydroFlask",
                description = "Found near lab",
                category = LostFoundCategory.BOTTLE.name,
                location = "Chem Lab",
                itemType = LostFoundType.FOUND.name,
                status = LostFoundStatus.CLAIMED.name,
                claimedByName = "Liam Patel"
            )
        )

        composeRule.setContent {
            EduSphereTheme(darkTheme = false) {
                LostFoundScreen(
                    accountState = UiState.Success(teacher),
                    lostFoundState = UiState.Success(items),
                    isBusy = false,
                    onReportItem = { _, _, _, _, _, _ -> },
                    onClaimWithVerification = { _, _, _ -> },
                    onMarkReturned = { _, _ -> },
                    onDeleteItem = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Campus Lost & Found").assertIsDisplayed()
        composeRule.onNodeWithText("TI-84 Calculator").assertExists()

        composeRule.onNodeWithTag("lf_filter_claimed").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Blue HydroFlask").assertExists()
        composeRule.onNodeWithText("TI-84 Calculator").assertDoesNotExist()
    }

    @Test
    fun adminAuthGate_rendersRotationAndLockoutInDarkTheme() {
        composeRule.setContent {
            EduSphereTheme(darkTheme = true) {
                AdminAuthGate(
                    isVaultConfigured = true,
                    isRotationRequired = true,
                    vaultLockoutSeconds = 180L,
                    errorMessage = null,
                    isBusy = false,
                    onClearError = {},
                    onSetupPassword = {},
                    onUnlock = {},
                    onRotatePassword = { _, _ -> }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("admin_vault_lockout_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("admin_vault_rotation_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("admin_vault_rotate_btn").assertIsNotEnabled()
    }

    @Test
    fun analyticsCharts_renderCleanlyAtPhoneAndTabletWidths() {
        val records = listOf(
            AttendanceRecord(
                id = "att_1",
                studentName = "Maya Chen",
                status = AttendanceStatus.PRESENT.name,
                dateLabel = "2026-12-04 08:30"
            ),
            AttendanceRecord(
                id = "att_2",
                studentName = "Liam Patel",
                status = AttendanceStatus.LATE.name,
                dateLabel = "2026-12-04 08:45"
            )
        )
        val lfItems = listOf(
            LostFoundItem(id = "1", title = "Keychain", itemType = LostFoundType.FOUND.name, status = LostFoundStatus.RETURNED.name),
            LostFoundItem(id = "2", title = "Notebook", itemType = LostFoundType.LOST.name, status = LostFoundStatus.LOST.name)
        )

        composeRule.setContent {
            EduSphereTheme(darkTheme = false) {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Box(modifier = Modifier.width(360.dp)) {
                        WeeklyAttendanceChartCard(attendance = records)
                    }
                    Box(modifier = Modifier.width(840.dp)) {
                        Column {
                            MonthlyAttendanceTrendCard(attendance = records)
                            LostFoundAnalyticsCard(items = lfItems)
                        }
                    }
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Weekly Attendance (7 Days)").assertIsDisplayed()
        composeRule.onNodeWithText("Monthly Attendance Trend (4 Weeks)").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Lost & Found Status Breakdown").performScrollTo().assertIsDisplayed()
    }
}
