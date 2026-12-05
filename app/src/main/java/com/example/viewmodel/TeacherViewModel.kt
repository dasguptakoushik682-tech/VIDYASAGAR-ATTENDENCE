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
import com.example.model.AttendanceMethod
import com.example.model.AttendanceRecord
import com.example.model.AttendanceSession
import com.example.model.AttendanceStatus
import com.example.model.Gender
import com.example.model.ReportPeriod
import com.example.model.SchoolClass
import com.example.model.StudentProfile
import com.example.model.TeacherUser
import com.example.model.UiState
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class TeacherViewModel(
  private val repository: AttendanceRepository,
  val teacher: TeacherUser,
  private val storageRepository: StorageRepository = StorageRepository(),
) : ViewModel() {

  private val _teacherState = MutableStateFlow(teacher)
  val teacherState: StateFlow<TeacherUser> = _teacherState.asStateFlow()

  fun syncTeacher(updated: TeacherUser) {
    _teacherState.value = updated
  }

  private val todayKey = DateKeyUtils.todayKey()

  fun storageHealth(): StorageHealthStatus = storageRepository.inspectStorageConfiguration()

  init {
    viewModelScope.launch {
      repository.seedDefaultClassesIfNeeded(teacher.id)
    }
  }

  val allClassesState: StateFlow<UiState<List<SchoolClass>>> =
    repository.observeClasses()
      .map<List<SchoolClass>, UiState<List<SchoolClass>>> { classes ->
        UiState.Success(classes)
      }
      .catch { error ->
        val firestoreError =
          generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val root = firestoreError ?: error
        Log.w("TeacherVM", "Error observing classes", root)
        emit(UiState.Error(root.toReadableFirestoreMessage()))
      }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

  val allStudentsState: StateFlow<UiState<List<StudentProfile>>> =
    repository.observeAllStudents()
      .map<List<StudentProfile>, UiState<List<StudentProfile>>> { UiState.Success(it) }
      .catch { error ->
        val firestoreError =
          generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        emit(UiState.Error((firestoreError ?: error).toReadableFirestoreMessage()))
      }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

  val allRecordsState: StateFlow<UiState<List<AttendanceRecord>>> =
    repository.observeAllAttendanceRecords()
      .map<List<AttendanceRecord>, UiState<List<AttendanceRecord>>> { UiState.Success(it) }
      .catch { error ->
        val firestoreError =
          generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        emit(UiState.Error((firestoreError ?: error).toReadableFirestoreMessage()))
      }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

  private val _selectedClassId = MutableStateFlow<String?>(null)
  val selectedClassId: StateFlow<String?> = _selectedClassId.asStateFlow()

  val selectedClassStudents: StateFlow<UiState<List<StudentProfile>>> =
    _selectedClassId
      .flatMapLatest { classId ->
        if (classId.isNullOrBlank()) flowOf(UiState.Success(emptyList()))
        else
          repository.observeClassStudents(classId)
            .map<List<StudentProfile>, UiState<List<StudentProfile>>> { UiState.Success(it) }
            .catch { error ->
              val firestoreError =
                generateSequence(error) { it.cause }
                  .filterIsInstance<FirebaseFirestoreException>()
                  .firstOrNull()
              if (firestoreError == null && error is CancellationException) throw error
              emit(UiState.Error((firestoreError ?: error).toReadableFirestoreMessage()))
            }
      }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

  val selectedClassRecords: StateFlow<UiState<List<AttendanceRecord>>> =
    _selectedClassId
      .flatMapLatest { classId ->
        if (classId.isNullOrBlank()) flowOf(UiState.Success(emptyList()))
        else
          repository.observeClassAttendance(classId)
            .map<List<AttendanceRecord>, UiState<List<AttendanceRecord>>> { UiState.Success(it) }
            .catch { error ->
              val firestoreError =
                generateSequence(error) { it.cause }
                  .filterIsInstance<FirebaseFirestoreException>()
                  .firstOrNull()
              if (firestoreError == null && error is CancellationException) throw error
              emit(UiState.Error((firestoreError ?: error).toReadableFirestoreMessage()))
            }
      }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

  val selectedClassSession: StateFlow<AttendanceSession?> =
    _selectedClassId
      .flatMapLatest { classId ->
        if (classId.isNullOrBlank()) flowOf(null)
        else
          repository.observeTodayClassSession(classId, todayKey).catch { error ->
            val firestoreError =
              generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            emit(null)
          }
      }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

  private val _isBusy = MutableStateFlow(false)
  val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

  private val _feedback = MutableStateFlow<Pair<Boolean, String>?>(null)
  val feedback: StateFlow<Pair<Boolean, String>?> = _feedback.asStateFlow()

  fun selectClass(classId: String) {
    _selectedClassId.value = classId
  }

  fun clearFeedback() {
    _feedback.value = null
  }

  fun setFeedback(success: Boolean, message: String) {
    _feedback.value = success to message
  }

  fun uploadTeacherPhoto(context: Context, uri: Uri, onPhotoUpdated: () -> Unit) {
    viewModelScope.launch {
      _isBusy.value = true
      val activeTeacher = _teacherState.value
      storageRepository.uploadProfilePhotoWithDetails(
        context = context,
        folder = "teachers",
        ownerId = activeTeacher.id,
        uri = uri,
      ).fold(
        onSuccess = { outcome ->
          repository.updateTeacherPhoto(activeTeacher.id, outcome.url).fold(
            onSuccess = {
              _teacherState.value = activeTeacher.copy(photoUrl = outcome.url)
              _feedback.value = true to outcome.statusMessage
              onPhotoUpdated()
            },
            onFailure = { err ->
              _feedback.value = false to err.toReadableFirestoreMessage()
            },
          )
        },
        onFailure = { err ->
          _feedback.value = false to (err.message ?: "Teacher photo upload failed")
        },
      )
      _isBusy.value = false
    }
  }

  fun uploadJuniorStudentPhoto(context: Context, student: StudentProfile, uri: Uri) {
    if (student.classLevel > 8L) {
      _feedback.value = false to "Teachers can update photos only for Junior classes (1–8)."
      return
    }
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
            onSuccess = {
              _feedback.value = true to "Photo updated for ${student.fullName}!"
            },
            onFailure = { err ->
              _feedback.value = false to err.toReadableFirestoreMessage()
            },
          )
        },
        onFailure = { err ->
          _feedback.value = false to (err.message ?: "Student photo upload failed")
        },
      )
      _isBusy.value = false
    }
  }

  fun openDailySession(schoolClass: SchoolClass) {
    val activeTodayKey = DateKeyUtils.todayKey()
    viewModelScope.launch {
      _isBusy.value = true
      repository.openOrGetDailySession(
        schoolClass = schoolClass,
        teacherUid = teacher.id,
        teacherName = teacher.fullName,
        dateKey = activeTodayKey,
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
        markerUid = teacher.id,
        markerName = teacher.fullName,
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
    dateKey: String = todayKey,
    notes: String? = null,
    showSuccessFeedback: Boolean = false,
  ) {
    viewModelScope.launch {
      val sessionRes =
        repository.openOrGetDailySession(
          schoolClass = schoolClass,
          teacherUid = teacher.id,
          teacherName = teacher.fullName,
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
        markerUid = teacher.id,
        markerName = teacher.fullName,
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

  fun createJuniorStudent(
    fullName: String,
    rollNumber: String,
    schoolClass: SchoolClass,
    gender: Gender,
  ) {
    if (schoolClass.level > 8L) {
      _feedback.value = false to "Teachers can add students only in Junior classes (1–8)."
      return
    }
    viewModelScope.launch {
      _isBusy.value = true
      repository.adminCreateStudent(fullName, rollNumber, schoolClass, gender).fold(
        onSuccess = { _feedback.value = true to "Student added to ${schoolClass.displayTitle()}." },
        onFailure = { err -> _feedback.value = false to err.toReadableFirestoreMessage() },
      )
      _isBusy.value = false
    }
  }

  fun updateJuniorStudent(
    studentId: String,
    fullName: String,
    rollNumber: String,
    schoolClass: SchoolClass,
    gender: Gender,
  ) {
    if (schoolClass.level > 8L) {
      _feedback.value = false to "Teachers can edit students only in Junior classes (1–8)."
      return
    }
    viewModelScope.launch {
      _isBusy.value = true
      repository.adminUpdateStudent(studentId, fullName, rollNumber, schoolClass, gender).fold(
        onSuccess = { _feedback.value = true to "Student updated." },
        onFailure = { err -> _feedback.value = false to err.toReadableFirestoreMessage() },
      )
      _isBusy.value = false
    }
  }

  fun deleteJuniorStudent(student: StudentProfile) {
    if (student.classLevel > 8L) {
      _feedback.value = false to "Teachers can delete students only in Junior classes (1–8)."
      return
    }
    viewModelScope.launch {
      _isBusy.value = true
      repository.deleteStudent(student.id).fold(
        onSuccess = { _feedback.value = true to "${student.fullName} removed." },
        onFailure = { err -> _feedback.value = false to err.toReadableFirestoreMessage() },
      )
      _isBusy.value = false
    }
  }

  fun saveReportSnapshot(
    period: ReportPeriod,
    periodKey: String,
    schoolClass: SchoolClass,
    totalStudents: Int,
    present: Int,
    absent: Int,
    percentage: Float,
  ) {
    viewModelScope.launch {
      _isBusy.value = true
      repository.saveReportSnapshot(
        reportType = period,
        periodKey = periodKey,
        classId = schoolClass.id,
        className = schoolClass.displayTitle(),
        totalStudents = totalStudents,
        presentCount = present,
        absentCount = absent,
        percentage = percentage,
      ).fold(
        onSuccess = { _feedback.value = true to "${period.label} report saved to Firestore." },
        onFailure = { err -> _feedback.value = false to err.toReadableFirestoreMessage() },
      )
      _isBusy.value = false
    }
  }
}
