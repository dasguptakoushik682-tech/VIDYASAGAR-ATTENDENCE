package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import com.example.data.ThemePreferences
import com.example.model.AttendanceMethod
import com.example.model.AttendanceMode
import com.example.model.AttendanceRecord
import com.example.model.AttendanceStatus
import com.example.model.ClassTier
import com.example.model.Gender
import com.example.model.SchoolClass
import com.example.model.StudentProfile
import com.example.model.ThemeMode
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.ClassDetailsScreen
import com.example.ui.theme.VidyasagarTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @get:Rule val composeTestRule = createComposeRule()

  @Test
  fun readAppNameAndDatabaseConfigFromContext() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    val dbId = context.getString(R.string.firestore_database_id)
    assertEquals("Vidyasagar Attendance", appName)
    assertTrue(dbId.isNotBlank())
  }

  @Test
  fun themePreferences_persistsLightDarkAndSystemModes() = runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val prefs = ThemePreferences(context)
    prefs.saveLocalTheme(ThemeMode.DARK)
    assertEquals(ThemeMode.DARK, prefs.themeModeFlow.first())
    prefs.saveLocalTheme(ThemeMode.LIGHT)
    assertEquals(ThemeMode.LIGHT, prefs.themeModeFlow.first())
    prefs.saveLocalTheme(ThemeMode.SYSTEM)
    assertEquals(ThemeMode.SYSTEM, prefs.themeModeFlow.first())
  }

  @Test
  fun authScreen_rendersSignInAndThemeControls() {
    composeTestRule.setContent {
      VidyasagarTheme(themeMode = ThemeMode.LIGHT) {
        AuthScreen(
          currentTheme = ThemeMode.LIGHT,
          onSelectTheme = {},
          onAuthSuccess = {},
        )
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("google_sign_in_button").assertIsDisplayed()
    composeTestRule.onNodeWithTag("auth_theme_button").assertIsDisplayed()
    composeTestRule.onNodeWithText("Sign in with Google").assertIsDisplayed()
  }

  @Test
  fun classDetailsScreen_strictlyIsolatesStudentsByOpenedClass() {
    val class1 =
      SchoolClass(
        id = "class_1_A",
        name = "Class 1",
        level = 1,
        section = "A",
        tier = ClassTier.JUNIOR.name,
        attendanceMode = AttendanceMode.MANUAL.name,
      )
    val class1Student =
      StudentProfile(
        id = "stu_c1",
        userId = "stu_c1",
        fullName = "Riya Bose",
        rollNumber = "1A-01",
        classId = "class_1_A",
        className = "Class 1",
        classLevel = 1,
        section = "A",
        gender = Gender.FEMALE.name,
      )
    val class2Student =
      StudentProfile(
        id = "stu_c2",
        userId = "stu_c2",
        fullName = "Kabir Mehta",
        rollNumber = "2A-01",
        classId = "class_2_A",
        className = "Class 2",
        classLevel = 2,
        section = "A",
        gender = Gender.MALE.name,
      )
    val records =
      listOf(
        AttendanceRecord(
          id = "rec1",
          studentId = "stu_c1",
          studentName = "Riya Bose",
          rollNumber = "1A-01",
          classId = "class_1_A",
          className = "Class 1",
          dateKey = "2026-12-03",
          status = AttendanceStatus.PRESENT.name,
          method = AttendanceMethod.MANUAL.name,
        )
      )

    composeTestRule.setContent {
      VidyasagarTheme(themeMode = ThemeMode.SYSTEM) {
        ClassDetailsScreen(
          schoolClass = class1,
          allStudents = listOf(class1Student, class2Student),
          allRecords = records,
          todaySession = null,
          isAdmin = false,
          isBusy = false,
          onBack = {},
          onOpenStudentProfile = {},
          onOpenDailyOtpSession = {},
          onCloseSessionAndAutoAbsent = { _, _, _ -> },
          onMarkStudent = { _, _, _, _ -> },
          onAddStudent = {},
          onEditStudent = {},
          onDeleteStudent = {},
        )
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Riya Bose").assertIsDisplayed()
    composeTestRule.onNodeWithText("Kabir Mehta").assertDoesNotExist()
  }

  @Test
  fun studentProfileDetailScreen_showsTodayStatusLowAttendanceAndHistory() {
    val todayKey = com.example.data.DateKeyUtils.todayKey()
    val stu =
      StudentProfile(
        id = "stu_profile_1",
        userId = "stu_profile_1",
        fullName = "Ishaan Das",
        rollNumber = "11A-07",
        classId = "class_11_A",
        className = "Class 11",
        classLevel = 11,
        section = "A",
        gender = Gender.MALE.name,
      )
    val records =
      listOf(
        AttendanceRecord(
          id = "r_today",
          studentId = "stu_profile_1",
          studentName = "Ishaan Das",
          rollNumber = "11A-07",
          classId = "class_11_A",
          className = "Class 11",
          dateKey = todayKey,
          status = AttendanceStatus.PRESENT.name,
          method = AttendanceMethod.OTP.name,
        ),
        AttendanceRecord(
          id = "r_prev_1",
          studentId = "stu_profile_1",
          studentName = "Ishaan Das",
          rollNumber = "11A-07",
          classId = "class_11_A",
          className = "Class 11",
          dateKey = "2026-11-28",
          status = AttendanceStatus.ABSENT.name,
          method = AttendanceMethod.AUTO_ABSENT.name,
        ),
        AttendanceRecord(
          id = "r_prev_2",
          studentId = "stu_profile_1",
          studentName = "Ishaan Das",
          rollNumber = "11A-07",
          classId = "class_11_A",
          className = "Class 11",
          dateKey = "2026-11-27",
          status = AttendanceStatus.ABSENT.name,
          method = AttendanceMethod.AUTO_ABSENT.name,
        ),
      )

    composeTestRule.setContent {
      VidyasagarTheme(themeMode = ThemeMode.LIGHT) {
        com.example.ui.screens.StudentProfileDetailScreen(
          student = stu,
          allRecords = records,
          canManageStudent = true,
          onBack = {},
          onMarkAttendance = { _, _, _ -> },
        )
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Ishaan Das").assertIsDisplayed()
    composeTestRule.onNodeWithText("Roll No: 11A-07 • Gender: Male").assertIsDisplayed()
    composeTestRule.onNodeWithText("✅ Present Today").assertIsDisplayed()
    composeTestRule.onNodeWithTag("low_attendance_banner").assertIsDisplayed()
    composeTestRule.onNodeWithText("⚠ Low Attendance").assertIsDisplayed()
  }
}
