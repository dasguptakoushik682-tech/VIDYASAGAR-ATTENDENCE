package com.example

import com.example.data.AccessCodeSecurity
import com.example.data.AttendanceAnalytics
import com.example.data.DateKeyUtils
import com.example.model.AttendanceMethod
import com.example.model.AttendanceMode
import com.example.model.AttendanceRecord
import com.example.model.AttendanceSession
import com.example.model.AttendanceStatus
import com.example.model.ClassTier
import com.example.model.FactoryResetDiagnostics
import com.example.model.FactoryResetValidator
import com.example.model.Gender
import com.example.model.SchoolClass
import com.example.model.SessionStatus
import com.example.model.StudentProfile
import com.example.model.ThemeMode
import com.example.model.UserRole
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {
  @Test
  fun accessCodeSecurity_verifiesExactCodeAndRejectsInvalid() {
    val validHash = AccessCodeSecurity.verifyAndHash("8918767145aA@$")
    assertNotNull(validHash)
    assertEquals(64, validHash?.length)
    assertEquals(validHash, AccessCodeSecurity.verifyAndHash("  8918767145aA@$  "))

    assertNull(AccessCodeSecurity.verifyAndHash("8918767145aA@"))
    assertNull(AccessCodeSecurity.verifyAndHash("wrong-code"))
    assertNull(AccessCodeSecurity.verifyAndHash(""))
  }

  @Test
  fun classTierAndMode_mapClasses1To12Accurately() {
    for (level in 1..8) {
      assertEquals(ClassTier.JUNIOR, ClassTier.fromLevel(level))
      assertEquals(AttendanceMode.MANUAL, AttendanceMode.fromLevel(level))
    }
    for (level in 9..12) {
      assertEquals(ClassTier.SENIOR, ClassTier.fromLevel(level))
      assertEquals(AttendanceMode.OTP, AttendanceMode.fromLevel(level))
    }
  }

  @Test
  fun attendanceSession_activeNowRespectsDateStatusAndExpiry() {
    val now = 1_700_000_000_000L
    val openSession =
      AttendanceSession(
        id = "class_9_A_2026-12-03",
        classId = "class_9_A",
        dateKey = "2026-12-03",
        attendanceMode = AttendanceMode.OTP.name,
        otpCode = "4567",
        status = SessionStatus.OPEN.name,
        expiresAtEpochMs = now + 60_000L,
      )
    assertTrue(openSession.activeNow("2026-12-03", now))
    assertFalse(openSession.activeNow("2026-12-04", now))
    assertFalse(openSession.activeNow("2026-12-03", now + 60_001L))
    assertFalse(openSession.copy(status = SessionStatus.CLOSED.name).activeNow("2026-12-03", now))
  }

  @Test
  fun dateKeyUtils_handlesMonthDaysValidationAndOffsets() {
    assertEquals(28, DateKeyUtils.daysInMonth("2026-02").size)
    assertEquals(29, DateKeyUtils.daysInMonth("2024-02").size)
    assertEquals(31, DateKeyUtils.daysInMonth("2026-12").size)
    assertEquals("2026-12-01", DateKeyUtils.daysInMonth("2026-12").first())
    assertEquals("2026-12-31", DateKeyUtils.daysInMonth("2026-12").last())
    assertTrue(DateKeyUtils.firstDayOfWeekOffset("2026-12") in 0..6)
    assertEquals(7, DateKeyUtils.lastNDaysKeys(7).size)
    assertTrue(DateKeyUtils.isValidDateKey("2026-12-03"))
    assertFalse(DateKeyUtils.isValidDateKey("2026/12/03"))
    assertTrue(DateKeyUtils.endOfTodayEpochMs() >= System.currentTimeMillis())
  }

  @Test
  fun attendanceAnalytics_computesSummaryClassRowsAndDefaulters() {
    val cls9 = SchoolClass(id = "class_9_A", name = "Class 9", level = 9, section = "A", tier = "SENIOR", attendanceMode = "OTP")
    val stu1 = StudentProfile(id = "s1", userId = "s1", fullName = "Aarav", rollNumber = "1", classId = "class_9_A", className = "Class 9", classLevel = 9)
    val stu2 = StudentProfile(id = "s2", userId = "s2", fullName = "Ananya", rollNumber = "2", classId = "class_9_A", className = "Class 9", classLevel = 9)
    val records =
      listOf(
        AttendanceRecord(id = "r1", studentId = "s1", classId = "class_9_A", status = AttendanceStatus.PRESENT.name),
        AttendanceRecord(id = "r2", studentId = "s1", classId = "class_9_A", status = AttendanceStatus.PRESENT.name),
        AttendanceRecord(id = "r3", studentId = "s2", classId = "class_9_A", status = AttendanceStatus.PRESENT.name),
        AttendanceRecord(id = "r4", studentId = "s2", classId = "class_9_A", status = AttendanceStatus.ABSENT.name),
      )

    val summary = AttendanceAnalytics.summarize(records)
    assertEquals(4, summary.totalDays)
    assertEquals(3, summary.presentDays)
    assertEquals(1, summary.absentDays)
    assertEquals(75f, summary.percentage, 0.01f)

    val rows = AttendanceAnalytics.buildClassRows(listOf(cls9), listOf(stu1, stu2), records)
    assertEquals(1, rows.size)
    assertEquals(2, rows.first().totalStudents)
    assertEquals(3, rows.first().presentCount)

    val defaulters = AttendanceAnalytics.findDefaulters(listOf(stu1, stu2), records, thresholdPercent = 75f)
    assertEquals(1, defaulters.size)
    assertEquals("s2", defaulters.first().student.id)
    assertEquals(50f, defaulters.first().percentage, 0.01f)
  }

  @Test
  fun enumFallbacks_neverThrowOnUnexpectedStrings() {
    assertEquals(UserRole.STUDENT, UserRole.fromRaw("unknown"))
    assertEquals(ThemeMode.SYSTEM, ThemeMode.fromRaw(null))
    assertEquals(Gender.MALE, Gender.fromRaw(""))
    assertEquals(AttendanceMethod.MANUAL, AttendanceMethod.fromRaw("legacy"))
    assertEquals(AttendanceStatus.ABSENT, AttendanceStatus.fromRaw("other"))
    assertEquals(SessionStatus.CLOSED, SessionStatus.fromRaw(null))
  }

  @Test
  fun lowAttendanceWarning_triggersStrictlyBelow75PercentWithRecords() {
    val zeroDays = AttendanceAnalytics.summarize(emptyList())
    assertFalse(zeroDays.isLowAttendance)

    val exactly75 =
      AttendanceAnalytics.summarize(
        listOf(
          AttendanceRecord(id = "1", studentId = "s1", status = AttendanceStatus.PRESENT.name),
          AttendanceRecord(id = "2", studentId = "s1", status = AttendanceStatus.PRESENT.name),
          AttendanceRecord(id = "3", studentId = "s1", status = AttendanceStatus.PRESENT.name),
          AttendanceRecord(id = "4", studentId = "s1", status = AttendanceStatus.ABSENT.name),
        )
      )
    assertEquals(75f, exactly75.percentage, 0.01f)
    assertFalse(exactly75.isLowAttendance)

    val below75 =
      AttendanceAnalytics.summarize(
        listOf(
          AttendanceRecord(id = "1", studentId = "s1", status = AttendanceStatus.PRESENT.name),
          AttendanceRecord(id = "2", studentId = "s1", status = AttendanceStatus.PRESENT.name),
          AttendanceRecord(id = "3", studentId = "s1", status = AttendanceStatus.ABSENT.name),
        )
      )
    assertTrue(below75.percentage < 75f)
    assertTrue(below75.isLowAttendance)
  }

  @Test
  fun classLeaderboard_ranksHighestAttendanceFirstAndBreaksTiesByPresentAndRoll() {
    val s1 = StudentProfile(id = "s1", userId = "s1", fullName = "Aarav", rollNumber = "02", classId = "class_11_A", className = "Class 11", classLevel = 11)
    val s2 = StudentProfile(id = "s2", userId = "s2", fullName = "Diya", rollNumber = "01", classId = "class_11_A", className = "Class 11", classLevel = 11)
    val s3 = StudentProfile(id = "s3", userId = "s3", fullName = "Rohan", rollNumber = "03", classId = "class_11_A", className = "Class 11", classLevel = 11)
    val records =
      listOf(
        AttendanceRecord(id = "r1", studentId = "s2", classId = "class_11_A", status = AttendanceStatus.PRESENT.name),
        AttendanceRecord(id = "r2", studentId = "s2", classId = "class_11_A", status = AttendanceStatus.PRESENT.name),
        AttendanceRecord(id = "r3", studentId = "s1", classId = "class_11_A", status = AttendanceStatus.PRESENT.name),
        AttendanceRecord(id = "r4", studentId = "s1", classId = "class_11_A", status = AttendanceStatus.PRESENT.name),
        AttendanceRecord(id = "r5", studentId = "s3", classId = "class_11_A", status = AttendanceStatus.PRESENT.name),
        AttendanceRecord(id = "r6", studentId = "s3", classId = "class_11_A", status = AttendanceStatus.ABSENT.name),
      )

    val leaderboard = AttendanceAnalytics.buildClassLeaderboard(listOf(s1, s2, s3), records)
    assertEquals(3, leaderboard.size)
    // s1 & s2 both have 100% and 2 present days, s2 has roll "01" before s1 roll "02"
    assertEquals("s2", leaderboard[0].student.id)
    assertEquals(1, leaderboard[0].rank)
    assertEquals("s1", leaderboard[1].student.id)
    assertEquals(2, leaderboard[1].rank)
    assertEquals("s3", leaderboard[2].student.id)
    assertEquals(3, leaderboard[2].rank)
  }

  @Test
  fun excelWorkbookExport_generatesValidOoxmlZipWithLowAttendanceMarker() {
    val cls11 = SchoolClass(id = "class_11_A", name = "Class 11", level = 11, section = "A", tier = "SENIOR", attendanceMode = "OTP")
    val stu1 = StudentProfile(id = "s1", userId = "s1", fullName = "Kiran & Co <Test>", rollNumber = "11A-01", classId = "class_11_A", className = "Class 11", classLevel = 11, section = "A")
    val records =
      listOf(
        AttendanceRecord(id = "r1", studentId = "s1", studentName = stu1.fullName, rollNumber = stu1.rollNumber, classId = "class_11_A", className = "Class 11", dateKey = "2026-12-03", status = AttendanceStatus.PRESENT.name, method = AttendanceMethod.OTP.name),
        AttendanceRecord(id = "r2", studentId = "s1", studentName = stu1.fullName, rollNumber = stu1.rollNumber, classId = "class_11_A", className = "Class 11", dateKey = "2026-12-02", status = AttendanceStatus.ABSENT.name, method = AttendanceMethod.AUTO_ABSENT.name),
      )
    val bytes =
      com.example.data.ReportExporter.buildExcelWorkbookBytes(
        com.example.data.ReportExportPayload(
          title = "Class 11 Report",
          subtitle = "Senior Classes",
          periodLabel = "Monthly",
          generatedBy = "Principal",
          students = listOf(stu1),
          records = records,
          classRows = AttendanceAnalytics.buildClassRows(listOf(cls11), listOf(stu1), records),
        )
      )
    assertTrue(bytes.isNotEmpty())
    val entries = mutableMapOf<String, String>()
    java.util.zip.ZipInputStream(java.io.ByteArrayInputStream(bytes)).use { zis ->
      var entry = zis.nextEntry
      while (entry != null) {
        entries[entry.name] = zis.readBytes().toString(Charsets.UTF_8)
        entry = zis.nextEntry
      }
    }
    assertTrue(entries.containsKey("[Content_Types].xml"))
    assertTrue(entries.containsKey("xl/workbook.xml"))
    assertTrue(entries.containsKey("xl/styles.xml"))
    assertTrue(entries.containsKey("xl/worksheets/sheet1.xml"))
    assertTrue(entries.containsKey("xl/worksheets/sheet2.xml"))

    val sheet1 = entries.getValue("xl/worksheets/sheet1.xml")
    assertTrue(sheet1.contains("Kiran &amp; Co &lt;Test&gt;"))
    assertTrue(sheet1.contains("Low Attendance (&lt;75%)"))
  }

  @Test
  fun storageHealthAndPhotoOutcome_exposeCloudSyncDefaults() {
    val health =
      com.example.data.StorageHealthStatus(
        bucketConfigured = true,
        bucketName = "gen-lang-client-0599956093.firebasestorage.app",
      )
    assertTrue(health.bucketConfigured)
    assertEquals("avatars/students/{studentId}.jpg", health.studentUploadPathTemplate)
    assertEquals("avatars/teachers/{teacherId}.jpg", health.teacherUploadPathTemplate)
    assertTrue(health.avatarFallbackMode.contains("Male/Female"))

    val fallbackOutcome =
      com.example.data.PhotoUploadOutcome(
        url = "data:image/jpeg;base64,/9j/4AAQ",
        storedInFirebaseStorage = false,
        statusMessage = "Profile photo saved and synced to Firestore!",
        diagnostics =
          com.example.data.PhotoUploadDiagnostics(
            selectedUri = "content://media/picker/0/com.android.providers.media.photopicker/media/12",
            mimeType = "image/heic",
            inputStreamResult = "OK via openInputStream (42000 bytes)",
            decodeResult = "ImageDecoder OK",
            compressionResult = "Firestore DataURL JPEG 14000 bytes",
          ),
      )
    assertTrue(fallbackOutcome.url.startsWith("data:image/jpeg;base64,"))
    assertFalse(fallbackOutcome.storedInFirebaseStorage)
    assertEquals("image/heic", fallbackOutcome.diagnostics?.mimeType)
  }

  @Test
  fun storageRepository_detectsAndValidatesAllSupportedImageFormats() {
    val repo = com.example.data.StorageRepository
    assertTrue(repo.isSupportedProfileImageMime("image/jpeg"))
    assertTrue(repo.isSupportedProfileImageMime("image/jpg"))
    assertTrue(repo.isSupportedProfileImageMime("image/png"))
    assertTrue(repo.isSupportedProfileImageMime("image/webp"))
    assertTrue(repo.isSupportedProfileImageMime("image/heic"))
    assertTrue(repo.isSupportedProfileImageMime("image/heif"))
    assertFalse(repo.isSupportedProfileImageMime("image/svg+xml"))
    assertFalse(repo.isSupportedProfileImageMime("video/mp4"))

    val jpegBytes = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte())
    assertEquals("image/jpeg", repo.detectImageMimeFromMagicBytes(jpegBytes))

    val pngBytes =
      byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x00)
    assertEquals("image/png", repo.detectImageMimeFromMagicBytes(pngBytes))

    val webpBytes = "RIFF\u0000\u0000\u0000\u0000WEBP".toByteArray(Charsets.US_ASCII)
    assertEquals("image/webp", repo.detectImageMimeFromMagicBytes(webpBytes))

    val heicBytes = "\u0000\u0000\u0000\u0018ftypheic".toByteArray(Charsets.US_ASCII)
    assertEquals("image/heic", repo.detectImageMimeFromMagicBytes(heicBytes))

    val heifBytes = "\u0000\u0000\u0000\u0018ftypmif1".toByteArray(Charsets.US_ASCII)
    assertEquals("image/heif", repo.detectImageMimeFromMagicBytes(heifBytes))
  }

  @Test
  fun factoryResetValidator_requiresExactUppercaseResetAndAccessCode() {
    assertTrue(FactoryResetValidator.isResetKeywordValid("RESET"))
    assertFalse(FactoryResetValidator.isResetKeywordValid("reset"))
    assertFalse(FactoryResetValidator.isResetKeywordValid("Reset"))
    assertFalse(FactoryResetValidator.isResetKeywordValid("RESET "))
    assertFalse(FactoryResetValidator.isResetKeywordValid(""))

    assertNotNull(AccessCodeSecurity.verifyAndHash("8918767145aA@$"))
    assertNull(AccessCodeSecurity.verifyAndHash("invalid"))
  }

  @Test
  fun factoryResetDiagnostics_capturesCleanFreshInstallCounts() {
    val diag =
      FactoryResetDiagnostics(
        totalAdmins = 0,
        totalTeachers = 0,
        totalStudents = 0,
        totalClasses = 12,
        totalAttendanceRecords = 0,
        totalReports = 0,
        totalOtpSessions = 0,
        storageCleanupStatus = "Deleted 0 Firebase Storage photo(s)",
        executedAtLabel = "2026-12-04",
      )
    assertEquals(0, diag.totalAdmins)
    assertEquals(0, diag.totalTeachers)
    assertEquals(0, diag.totalStudents)
    assertEquals(12, diag.totalClasses)
    assertEquals(0, diag.totalAttendanceRecords)
    assertEquals(0, diag.totalReports)
    assertEquals(0, diag.totalOtpSessions)
  }
}
