package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class UserRole {
  ADMIN,
  TEACHER,
  STUDENT;

  companion object {
    fun fromRaw(raw: String?): UserRole =
      entries.firstOrNull { it.name == raw?.uppercase() } ?: STUDENT
  }
}

enum class ThemeMode(val label: String) {
  LIGHT("Light"),
  DARK("Dark"),
  SYSTEM("System");

  companion object {
    fun fromRaw(raw: String?): ThemeMode =
      entries.firstOrNull { it.name == raw?.uppercase() } ?: SYSTEM
  }
}

enum class Gender(val label: String) {
  MALE("Male"),
  FEMALE("Female");

  companion object {
    fun fromRaw(raw: String?): Gender =
      entries.firstOrNull { it.name == raw?.uppercase() } ?: MALE
  }
}

enum class ClassTier(val label: String) {
  JUNIOR("Junior (1–8)"),
  SENIOR("Senior (9–12)");

  companion object {
    fun fromLevel(level: Int): ClassTier = if (level <= 8) JUNIOR else SENIOR
    fun fromRaw(raw: String?): ClassTier =
      entries.firstOrNull { it.name == raw?.uppercase() } ?: JUNIOR
  }
}

enum class AttendanceMode(val label: String) {
  MANUAL("Manual Roll Call"),
  OTP("Daily 4-Digit OTP");

  companion object {
    fun fromLevel(level: Int): AttendanceMode = if (level <= 8) MANUAL else OTP
    fun fromRaw(raw: String?): AttendanceMode =
      entries.firstOrNull { it.name == raw?.uppercase() } ?: MANUAL
  }
}

enum class AttendanceStatus(val label: String) {
  PRESENT("Present"),
  ABSENT("Absent");

  companion object {
    fun fromRaw(raw: String?): AttendanceStatus =
      entries.firstOrNull { it.name == raw?.uppercase() } ?: ABSENT
  }
}

enum class AttendanceMethod(val label: String) {
  MANUAL("Manual"),
  OTP("OTP"),
  AUTO_ABSENT("Auto Absent"),
  OVERRIDE("Manual Override");

  companion object {
    fun fromRaw(raw: String?): AttendanceMethod =
      entries.firstOrNull { it.name == raw?.uppercase() } ?: MANUAL
  }
}

enum class SessionStatus {
  OPEN,
  CLOSED;

  companion object {
    fun fromRaw(raw: String?): SessionStatus =
      entries.firstOrNull { it.name == raw?.uppercase() } ?: CLOSED
  }
}

enum class ReportPeriod(val label: String) {
  DAILY("Daily"),
  WEEKLY("Weekly"),
  MONTHLY("Monthly"),
  YEARLY("Yearly"),
  CLASS("Class-wise");
}

@Keep
@IgnoreExtraProperties
data class AdminUser(
  @DocumentId val id: String = "",
  val userId: String = "",
  val fullName: String = "",
  val email: String = "",
  val photoUrl: String? = null,
  val accessCodeHash: String = "",
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class TeacherUser(
  @DocumentId val id: String = "",
  val userId: String = "",
  val fullName: String = "",
  val email: String = "",
  val subject: String? = null,
  val gender: String = Gender.MALE.name,
  val photoUrl: String? = null,
  val assignedClassIds: List<String> = emptyList(),
  val accessCodeHash: String = "",
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
) {
  fun genderEnum(): Gender = Gender.fromRaw(gender)
}

@Keep
@IgnoreExtraProperties
data class StudentProfile(
  @DocumentId val id: String = "",
  val userId: String = "",
  val fullName: String = "",
  val rollNumber: String = "",
  val classId: String = "",
  val className: String = "",
  val classLevel: Long = 1L,
  val section: String = "A",
  val gender: String = Gender.MALE.name,
  val email: String? = null,
  val photoUrl: String? = null,
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
) {
  fun genderEnum(): Gender = Gender.fromRaw(gender)
  fun isSenior(): Boolean = classLevel >= 9L
}

@Keep
@IgnoreExtraProperties
data class SchoolClass(
  @DocumentId val id: String = "",
  val name: String = "",
  val level: Long = 1L,
  val section: String = "A",
  val tier: String = ClassTier.JUNIOR.name,
  val attendanceMode: String = AttendanceMode.MANUAL.name,
  val assignedTeacherIds: List<String> = emptyList(),
  val createdBy: String = "",
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
) {
  fun tierEnum(): ClassTier = ClassTier.fromRaw(tier)
  fun modeEnum(): AttendanceMode = AttendanceMode.fromRaw(attendanceMode)
  fun displayTitle(): String = "$name • Sec $section"
}

@Keep
@IgnoreExtraProperties
data class AttendanceSession(
  @DocumentId val id: String = "",
  val classId: String = "",
  val className: String = "",
  val dateKey: String = "",
  val attendanceMode: String = AttendanceMode.MANUAL.name,
  val otpCode: String = "",
  val status: String = SessionStatus.OPEN.name,
  val teacherId: String = "",
  val teacherName: String = "",
  val expiresAtEpochMs: Long = 0L,
  val autoAbsentProcessed: Boolean = false,
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
) {
  fun statusEnum(): SessionStatus = SessionStatus.fromRaw(status)
  fun modeEnum(): AttendanceMode = AttendanceMode.fromRaw(attendanceMode)
  fun activeNow(todayKey: String, nowMs: Long): Boolean =
    dateKey == todayKey && statusEnum() == SessionStatus.OPEN && nowMs <= expiresAtEpochMs
}

@Keep
@IgnoreExtraProperties
data class AttendanceRecord(
  @DocumentId val id: String = "",
  val studentId: String = "",
  val studentName: String = "",
  val rollNumber: String = "",
  val classId: String = "",
  val className: String = "",
  val dateKey: String = "",
  val monthKey: String = "",
  val yearKey: String = "",
  val status: String = AttendanceStatus.PRESENT.name,
  val method: String = AttendanceMethod.MANUAL.name,
  val sessionId: String = "",
  val markedByUid: String = "",
  val markedByName: String = "",
  val notes: String? = null,
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
) {
  fun statusEnum(): AttendanceStatus = AttendanceStatus.fromRaw(status)
  fun methodEnum(): AttendanceMethod = AttendanceMethod.fromRaw(method)
}

@Keep
@IgnoreExtraProperties
data class AttendanceReport(
  @DocumentId val id: String = "",
  val reportType: String = ReportPeriod.DAILY.name,
  val periodKey: String = "",
  val classId: String = "ALL",
  val className: String = "All Classes",
  val totalStudents: Long = 0L,
  val presentCount: Long = 0L,
  val absentCount: Long = 0L,
  val attendancePercentage: Double = 0.0,
  val generatedByUid: String = "",
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class UserSettings(
  @DocumentId val id: String = "",
  val userId: String = "",
  val themeMode: String = ThemeMode.SYSTEM.name,
  val displayName: String? = null,
  val email: String? = null,
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
)

sealed interface UiState<out T> {
  data object Loading : UiState<Nothing>
  data class Success<T>(val data: T) : UiState<T>
  data class Error(val message: String) : UiState<Nothing>
}

sealed interface ResolvedUserSession {
  data object Loading : ResolvedUserSession
  data object NeedsRoleSetup : ResolvedUserSession
  data class AdminSession(val admin: AdminUser) : ResolvedUserSession
  data class TeacherSession(val teacher: TeacherUser) : ResolvedUserSession
  data class StudentSession(val student: StudentProfile) : ResolvedUserSession
  data class Error(val message: String) : ResolvedUserSession
}

data class AttendanceSummary(
  val totalDays: Int = 0,
  val presentDays: Int = 0,
  val absentDays: Int = 0,
  val percentage: Float = 0f,
) {
  val isLowAttendance: Boolean
    get() = totalDays > 0 && percentage < 75f
}

data class ClassReportRow(
  val classId: String,
  val className: String,
  val totalStudents: Int,
  val presentCount: Int,
  val absentCount: Int,
  val percentage: Float,
)

data class DefaulterInfo(
  val student: StudentProfile,
  val presentDays: Int,
  val totalDays: Int,
  val percentage: Float,
)

data class LeaderboardEntry(
  val rank: Int,
  val student: StudentProfile,
  val presentDays: Int,
  val totalDays: Int,
  val percentage: Float,
)

data class OtpSubmissionDiagnostics(
  val studentUid: String,
  val studentRole: String,
  val studentClass: String,
  val activeOtpSession: String,
  val firestoreWriteResult: String,
  val securityRuleMatch: String,
  val permissionFailureReason: String,
)

data class OtpSubmissionOutcome(
  val success: Boolean,
  val message: String,
  val diagnostics: OtpSubmissionDiagnostics,
)

data class DatabaseAuditReport(
  val seededClassesCount: Int = 0,
  val repairedClassesCount: Int = 0,
  val duplicateUsersRemoved: Int = 0,
  val expiredSessionsClosed: Int = 0,
  val autoAbsentMarkedCount: Int = 0,
  val invalidRecordsCleaned: Int = 0,
  val invalidReportsCleaned: Int = 0,
  val purgedTestEntriesCount: Int = 0,
  val summaryLines: List<String> = emptyList(),
)

data class FactoryResetDiagnostics(
  val totalAdmins: Int = 0,
  val totalTeachers: Int = 0,
  val totalStudents: Int = 0,
  val totalClasses: Int = 12,
  val totalAttendanceRecords: Int = 0,
  val totalReports: Int = 0,
  val totalOtpSessions: Int = 0,
  val storageCleanupStatus: String = "",
  val executedAtLabel: String = "",
)

object FactoryResetValidator {
  const val REQUIRED_CONFIRM_KEYWORD = "RESET"

  fun isResetKeywordValid(input: String): Boolean = input == REQUIRED_CONFIRM_KEYWORD
}

