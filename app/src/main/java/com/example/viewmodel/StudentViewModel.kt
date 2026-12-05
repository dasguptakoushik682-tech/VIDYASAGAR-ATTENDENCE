package com.example.viewmodel

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AttendanceRepository
import com.example.data.DateKeyUtils
import com.example.data.StorageRepository
import com.example.data.toReadableFirestoreMessage
import com.example.model.AttendanceRecord
import com.example.model.AttendanceSession
import com.example.model.OtpSubmissionDiagnostics
import com.example.model.StudentProfile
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

class StudentViewModel(
  private val repository: AttendanceRepository,
  private val storageRepository: StorageRepository,
  val student: StudentProfile,
) : ViewModel() {

  private val _studentState = MutableStateFlow(student)
  val studentState: StateFlow<StudentProfile> = _studentState.asStateFlow()

  fun syncStudent(updated: StudentProfile) {
    _studentState.value = updated
  }

  private val todayKey = DateKeyUtils.todayKey()

  val recordsState: StateFlow<UiState<List<AttendanceRecord>>> =
    repository.observeStudentAttendance(student.id)
      .map<List<AttendanceRecord>, UiState<List<AttendanceRecord>>> { UiState.Success(it) }
      .catch { error ->
        val firestoreError =
          generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val root = firestoreError ?: error
        Log.w("StudentVM", "Error observing attendance records", root)
        emit(UiState.Error(root.toReadableFirestoreMessage()))
      }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

  val classmatesState: StateFlow<UiState<List<StudentProfile>>> =
    repository.observeClassStudents(student.classId)
      .map<List<StudentProfile>, UiState<List<StudentProfile>>> { UiState.Success(it) }
      .catch { error ->
        val firestoreError =
          generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val root = firestoreError ?: error
        Log.w("StudentVM", "Error observing classmates", root)
        emit(UiState.Error(root.toReadableFirestoreMessage()))
      }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

  val todaySessionState: StateFlow<AttendanceSession?> =
    repository.observeTodayClassSession(student.classId, todayKey)
      .catch { error ->
        val firestoreError =
          generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        Log.w("StudentVM", "Error observing today session", firestoreError ?: error)
        emit(null)
      }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

  private val _isSubmitting = MutableStateFlow(false)
  val isSubmitting: StateFlow<Boolean> = _isSubmitting.asStateFlow()

  private val _feedback = MutableStateFlow<Pair<Boolean, String>?>(null)
  val feedback: StateFlow<Pair<Boolean, String>?> = _feedback.asStateFlow()

  private val _otpDiagnostics = MutableStateFlow<OtpSubmissionDiagnostics?>(null)
  val otpDiagnostics: StateFlow<OtpSubmissionDiagnostics?> = _otpDiagnostics.asStateFlow()

  fun clearFeedback() {
    _feedback.value = null
  }

  fun submitOtp(enteredOtp: String) {
    viewModelScope.launch {
      _isSubmitting.value = true
      _feedback.value = null
      val outcome = repository.submitStudentOtpAttendance(student, enteredOtp, DateKeyUtils.todayKey())
      _otpDiagnostics.value = outcome.diagnostics
      _feedback.value = outcome.success to outcome.message
      _isSubmitting.value = false
    }
  }

  fun uploadPhoto(context: Context, uri: Uri, onPhotoUpdated: () -> Unit) {
    viewModelScope.launch {
      _isSubmitting.value = true
      _feedback.value = null
      val activeStudent = _studentState.value
      storageRepository.uploadProfilePhotoWithDetails(
        context = context,
        folder = "students",
        ownerId = activeStudent.id,
        uri = uri,
      ).fold(
        onSuccess = { outcome ->
          repository.updateStudentPhoto(activeStudent.id, outcome.url).fold(
            onSuccess = {
              _studentState.value = activeStudent.copy(photoUrl = outcome.url)
              _feedback.value = true to outcome.statusMessage
              onPhotoUpdated()
            },
            onFailure = { err ->
              _feedback.value = false to err.toReadableFirestoreMessage()
            },
          )
        },
        onFailure = { err ->
          _feedback.value = false to (err.message ?: "Could not process selected photo.")
        },
      )
      _isSubmitting.value = false
    }
  }
}
