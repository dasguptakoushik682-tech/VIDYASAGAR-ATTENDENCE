package com.example.viewmodel

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AttendanceRepository
import com.example.data.DateKeyUtils
import com.example.data.StorageHealthStatus
import com.example.data.StorageRepository
import com.example.data.toReadableFirestoreMessage
import com.example.model.AdminUser
import com.example.model.AttendanceMethod
import com.example.model.AttendanceRecord
import com.example.model.AttendanceSession
import com.example.model.AttendanceStatus
import com.example.model.DatabaseAuditReport
import com.example.model.FactoryResetDiagnostics
import com.example.model.Gender
import com.example.model.ReportPeriod
import com.example.model.SchoolClass
import com.example.model.StudentProfile
import com.example.model.TeacherUser
import com.example.model.UiState
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class AdminViewModel(
  private val repository: AttendanceRepository,
  val admin: AdminUser,
  private val storageRepository: StorageRepository = StorageRepository(),
) : ViewModel() {

  fun storageHealth(): StorageHealthStatus = storageRepository.inspectStorageConfiguration()

  init {
    viewModelScope.launch {
      repository.ensureInstallStateInitialized()
      repository.seedDefaultClassesIfNeeded(admin.id)
    }
  }

  private fun <T> safeFlow(
    flow: kotlinx.coroutines.flow.Flow<T>,
    tag: String,
  ): StateFlow<UiState<T>> =
    flow
      .map<T, UiState<T>> { UiState.Success(it) }
      .catch { error ->
        val firestoreError =
          generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val root = firestoreError ?: error
        Log.w("AdminVM", "Error observing $tag", root)
        emit(UiState.Error(root.toReadableFirestoreMessage()))
      }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

  val adminsState: StateFlow<UiState<List<AdminUser>>> =
    safeFlow(repository.observeAllAdmins(), "admins")

  val classesState: StateFlow<UiState<List<SchoolClass>>> =
    safeFlow(repository.observeClasses(), "classes")

  val studentsState: StateFlow<UiState<List<StudentProfile>>> =
    safeFlow(repository.observeAllStudents(), "students")

  val teachersState: StateFlow<UiState<List<TeacherUser>>> =
    safeFlow(repository.observeAllTeachers(), "teachers")

  val recordsState: StateFlow<UiState<List<AttendanceRecord>>> =
    safeFlow(repository.observeAllAttendanceRecords(), "attendance_records")

  val sessionsState: StateFlow<UiState<List<AttendanceSession>>> =
    safeFlow(repository.observeAllSessions(), "attendance_sessions")

  private val _isBusy = MutableStateFlow(false)
  val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

  private val _feedback = MutableStateFlow<Pair<Boolean, String>?>(null)
  val feedback: StateFlow<Pair<Boolean, String>?> = _feedback.asStateFlow()

  private val _auditReport = MutableStateFlow<DatabaseAuditReport?>(null)
  val auditReport: StateFlow<DatabaseAuditReport?> = _auditReport.asStateFlow()

  fun clearFeedback() {
    _feedback.value = null
  }

  fun setFeedback(success: Boolean, message: String) {
    _feedback.value = success to message
  }

  fun clearAuditReport() {
    _auditReport.value = null
  }

  fun uploadStudentPhoto(context: Context, student: StudentProfile, uri: Uri) {
    viewModelScope.launch {
      _isBusy.value = true
      storageRepository.uploadProfilePhotoWithDetails(
        context = context,
        folder = "students",
        ownerId = student.id,
        uri = uri,
      ).fold(
        onSuccess = { outcome ->
          repository.updateStudentPhoto(student.id, outcome.url).fold(
            onSuccess = { _feedback.value = true to "Photo updated for ${student.fullName}." },
            onFailure = { err -> _feedback.value = false to err.toReadableFirestoreMessage() },
          )
        },
        onFailure = { err -> _feedback.value = false to (err.message ?: "Photo upload failed") },
      )
      _isBusy.value = false
    }
  }

  fun uploadTeacherPhoto(context: Context, teacher: TeacherUser, uri: Uri) {
    viewModelScope.launch {
      _isBusy.value = true
      storageRepository.uploadProfilePhotoWithDetails(
        context = context,
        folder = "teachers",
        ownerId = teacher.id,
        uri = uri,
      ).fold(
        onSuccess = { outcome ->
          repository.updateTeacherPhoto(teacher.id, outcome.url).fold(
            onSuccess = { _feedback.value = true to "Photo updated for ${teacher.fullName}." },
            onFailure = { err -> _feedback.value = false to err.toReadableFirestoreMessage() },
          )
        },
        onFailure = { err -> _feedback.value = false to (err.message ?: "Photo upload failed") },
      )
      _isBusy.value = false
    }
  }

  fun runDatabaseAudit(purgeSampleAndTestData: Boolean) {
    viewModelScope.launch {
      _isBusy.value = true
      repository.runDatabaseAuditAndReset(
        purgeSampleAndTestData = purgeSampleAndTestData,
        adminUid = admin.id,
        adminName = admin.fullName,
      ).fold(
        onSuccess = { report ->
          _auditReport.value = report
          _feedback.value =
            true to
              if (purgeSampleAndTestData) "Production Reset & Database Audit completed cleanly."
              else "Database Audit & Auto-Repair completed."
        },
        onFailure = { err ->
          _feedback.value = false to err.toReadableFirestoreMessage()
        },
      )
      _isBusy.value = false
    }
  }

  fun performFactoryReset(
    accessCode: String,
    onResetComplete: (FactoryResetDiagnostics) -> Unit,
  ) {
    viewModelScope.launch {
      _isBusy.value = true
      repository.performFactoryReset(
        adminUid = admin.id,
        accessCodeInput = accessCode,
        storageCleanup = { storageRepository.deleteAllUploadedAvatars() },
      ).fold(
        onSuccess = { diagnostics ->
          _isBusy.value = false
          onResetComplete(diagnostics)
        },
        onFailure = { err ->
          _isBusy.value = false
          _feedback.value = false to err.toReadableFirestoreMessage()
        },
      )
    }
  }

  fun createClass(name: String, level: Int, section: String, teacherIds: List<String>) {
    viewModelScope.launch {
      _isBusy.value = true
      repository.createClass(name, level, section, teacherIds).fold(
        onSuccess = { _feedback.value = true to "Class created successfully." },
        onFailure = { err -> _feedback.value = false to err.toReadableFirestoreMessage() },
      )
      _isBusy.value = false
    }
  }

  fun updateClass(
    classId: String,
    name: String,
    level: Int,
    section: String,
    teacherIds: List<String>,
  ) {
    viewModelScope.launch {
      _isBusy.value = true
      repository.updateClass(classId, name, level, section, teacherIds).fold(
        onSuccess = { _feedback.value = true to "Class updated successfully." },
        onFailure = { err -> _feedback.value = false to err.toReadableFirestoreMessage() },
      )
      _isBusy.value = false
    }
  }

  fun deleteClass(classId: String) {
    viewModelScope.launch {
      _isBusy.value = true
      repository.deleteClass(classId).fold(
        onSuccess = { _feedback.value = true to "Class deleted." },
        onFailure = { err -> _feedback.value = false to err.toReadableFirestoreMessage() },
      )
      _isBusy.value = false
    }
  }

  fun createStudent(fullName: String, rollNumber: String, schoolClass: SchoolClass, gender: Gender) {
    viewModelScope.launch {
      _isBusy.value = true
      repository.adminCreateStudent(fullName, rollNumber, schoolClass, gender).fold(
        onSuccess = { _feedback.value = true to "Student added." },
        onFailure = { err -> _feedback.value = false to err.toReadableFirestoreMessage() },
      )
      _isBusy.value = false
    }
  }

  fun updateStudent(
    studentId: String,
    fullName: String,
    rollNumber: String,
    schoolClass: SchoolClass,
    gender: Gender,
  ) {
    viewModelScope.launch {
      _isBusy.value = true
      repository.adminUpdateStudent(studentId, fullName, rollNumber, schoolClass, gender).fold(
        onSuccess = { _feedback.value = true to "Student updated." },
        onFailure = { err -> _feedback.value = false to err.toReadableFirestoreMessage() },
      )
      _isBusy.value = false
    }
  }

  fun deleteStudent(studentId: String) {
    viewModelScope.launch {
      _isBusy.value = true
      repository.deleteStudent(studentId).fold(
        onSuccess = { _feedback.value = true to "Student removed." },
        onFailure = { err -> _feedback.value = false to err.toReadableFirestoreMessage() },
      )
      _isBusy.value = false
    }
  }

  fun createTeacher(
    fullName: String,
    email: String,
    subject: String,
    gender: Gender,
    assignedClassIds: List<String>,
  ) {
    viewModelScope.launch {
      _isBusy.value = true
      repository.adminCreateTeacher(fullName, email, subject, gender, assignedClassIds).fold(
        onSuccess = { _feedback.value = true to "Teacher added." },
        onFailure = { err -> _feedback.value = false to err.toReadableFirestoreMessage() },
      )
      _isBusy.value = false
    }
  }

  fun assignTeacherClasses(teacherId: String, assignedClassIds: List<String>) {
    viewModelScope.launch {
      _isBusy.value = true
      repository.adminAssignTeacherClasses(teacherId, assignedClassIds).fold(
        onSuccess = { _feedback.value = true to "Assigned classes updated." },
        onFailure = { err -> _feedback.value = false to err.toReadableFirestoreMessage() },
      )
      _isBusy.value = false
    }
  }

  fun deleteTeacher(teacherId: String) {
    viewModelScope.launch {
      _isBusy.value = true
      repository.deleteTeacher(teacherId).fold(
        onSuccess = { _feedback.value = true to "Teacher removed." },
        onFailure = { err -> _feedback.value = false to err.toReadableFirestoreMessage() },
      )
      _isBusy.value = false
    }
  }

  fun addAdmin(fullName: String, email: String) {
    viewModelScope.launch {
      _isBusy.value = true
      repository.adminAddAdmin(fullName, email).fold(
        onSuccess = { _feedback.value = true to "$fullName added as Admin." },
        onFailure = { err -> _feedback.value = false to err.toReadableFirestoreMessage() },
      )
      _isBusy.value = false
    }
  }

  fun removeAdmin(targetAdmin: AdminUser) {
    viewModelScope.launch {
      _isBusy.value = true
      repository.adminRemoveAdmin(targetAdmin.id, admin.id).fold(
        onSuccess = { _feedback.value = true to "${targetAdmin.fullName} removed from Admins." },
        onFailure = { err -> _feedback.value = false to err.toReadableFirestoreMessage() },
      )
      _isBusy.value = false
    }
  }

  fun demoteAdminToTeacher(targetAdmin: AdminUser, gender: Gender = Gender.MALE, subject: String? = null) {
    viewModelScope.launch {
      _isBusy.value = true
      repository.demoteAdminToTeacher(targetAdmin, admin.id, gender, subject).fold(
        onSuccess = { _feedback.value = true to "${targetAdmin.fullName} changed from Admin to Teacher." },
        onFailure = { err -> _feedback.value = false to err.toReadableFirestoreMessage() },
      )
      _isBusy.value = false
    }
  }

  fun promoteTeacherToAdmin(teacher: TeacherUser) {
    viewModelScope.launch {
      _isBusy.value = true
      repository.promoteTeacherToAdmin(teacher).fold(
        onSuccess = { _feedback.value = true to "${teacher.fullName} promoted to Admin." },
        onFailure = { err -> _feedback.value = false to err.toReadableFirestoreMessage() },
      )
      _isBusy.value = false
    }
  }

  fun promoteStudentToTeacher(student: StudentProfile, emailOverride: String? = null, subject: String? = null) {
    viewModelScope.launch {
      _isBusy.value = true
      repository.promoteStudentToTeacher(student, emailOverride, subject).fold(
        onSuccess = { _feedback.value = true to "${student.fullName} promoted to Teacher." },
        onFailure = { err -> _feedback.value = false to err.toReadableFirestoreMessage() },
      )
      _isBusy.value = false
    }
  }

  fun openDailySession(schoolClass: SchoolClass) {
    val todayKey = DateKeyUtils.todayKey()
    viewModelScope.launch {
      _isBusy.value = true
      repository.openOrGetDailySession(
        schoolClass = schoolClass,
        teacherUid = admin.id,
        teacherName = admin.fullName,
        dateKey = todayKey,
      ).fold(
        onSuccess = { session ->
          val msg =
            if (session.otpCode.isNotEmpty()) "Daily OTP generated: ${session.otpCode}"
            else "Attendance session opened for ${schoolClass.displayTitle()}"
          _feedback.value = true to msg
        },
        onFailure = { err ->
          _feedback.value = false to err.toReadableFirestoreMessage()
        },
      )
      _isBusy.value = false
    }
  }

  fun closeSessionAndAutoAbsent(
    session: AttendanceSession,
    students: List<StudentProfile>,
    recordsForDay: List<AttendanceRecord>,
  ) {
    viewModelScope.launch {
      _isBusy.value = true
      repository.closeSessionAndAutoAbsent(
        session = session,
        classStudents = students,
        existingRecordsForDay = recordsForDay,
        markerUid = admin.id,
        markerName = admin.fullName,
      ).fold(
        onSuccess = { count ->
          _feedback.value =
            true to "Session closed. $count unmarked student(s) automatically marked Absent."
        },
        onFailure = { err ->
          _feedback.value = false to err.toReadableFirestoreMessage()
        },
      )
      _isBusy.value = false
    }
  }

  fun markStudentAttendance(
    student: StudentProfile,
    schoolClass: SchoolClass,
    status: AttendanceStatus,
    method: AttendanceMethod,
    dateKey: String = DateKeyUtils.todayKey(),
    notes: String? = null,
    showSuccessFeedback: Boolean = false,
  ) {
    viewModelScope.launch {
      val sessionRes =
        repository.openOrGetDailySession(
          schoolClass = schoolClass,
          teacherUid = admin.id,
          teacherName = admin.fullName,
          dateKey = dateKey,
        )
      val sessionId = sessionRes.getOrNull()?.id ?: "${schoolClass.id}_${dateKey}"
      repository.markOrOverrideAttendance(
        student = student,
        classId = schoolClass.id,
        className = schoolClass.displayTitle(),
        dateKey = dateKey,
        sessionId = sessionId,
        status = status,
        method = method,
        markerUid = admin.id,
        markerName = admin.fullName,
        notes = notes,
      ).fold(
        onSuccess = {
          if (showSuccessFeedback) {
            _feedback.value = true to "${student.fullName} marked ${status.label}."
          }
        },
        onFailure = { err ->
          _feedback.value = false to err.toReadableFirestoreMessage()
        },
      )
    }
  }

  fun overrideStudentAttendance(
    student: StudentProfile,
    dateKey: String = DateKeyUtils.todayKey(),
    status: AttendanceStatus,
    notes: String?,
  ) {
    viewModelScope.launch {
      _isBusy.value = true
      val sessionId = "${student.classId}_${dateKey}"
      repository.markOrOverrideAttendance(
        student = student,
        classId = student.classId,
        className = "${student.className} • Sec ${student.section}",
        dateKey = dateKey,
        sessionId = sessionId,
        status = status,
        method = AttendanceMethod.OVERRIDE,
        markerUid = admin.id,
        markerName = admin.fullName,
        notes = notes,
      ).fold(
        onSuccess = { _feedback.value = true to "${student.fullName} marked ${status.label} ($dateKey)." },
        onFailure = { err -> _feedback.value = false to err.toReadableFirestoreMessage() },
      )
      _isBusy.value = false
    }
  }

  fun saveReportSnapshot(
    period: ReportPeriod,
    periodKey: String,
    classId: String,
    className: String,
    totalStudents: Int,
    presentCount: Int,
    absentCount: Int,
    percentage: Float,
  ) {
    viewModelScope.launch {
      _isBusy.value = true
      repository.saveReportSnapshot(
        reportType = period,
        periodKey = periodKey,
        classId = classId,
        className = className,
        totalStudents = totalStudents,
        presentCount = presentCount,
        absentCount = absentCount,
        percentage = percentage,
      ).fold(
        onSuccess = { _feedback.value = true to "${period.label} report archived to Firestore." },
        onFailure = { err -> _feedback.value = false to err.toReadableFirestoreMessage() },
      )
      _isBusy.value = false
    }
  }
}
