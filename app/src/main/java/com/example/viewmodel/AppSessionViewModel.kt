package com.example.viewmodel

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AttendanceRepository
import com.example.data.StorageRepository
import com.example.data.ThemePreferences
import com.example.data.toReadableFirestoreMessage
import com.example.model.Gender
import com.example.model.ResolvedUserSession
import com.example.model.SchoolClass
import com.example.model.ThemeMode
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class AppSessionViewModel(
  private val repository: AttendanceRepository,
  private val storageRepository: StorageRepository,
  private val themePreferences: ThemePreferences,
  private val currentUserId: String,
  private val userDisplayName: String,
  private val userEmail: String,
  private val userPhotoUrl: String?,
) : ViewModel() {

  private val _sessionState = MutableStateFlow<ResolvedUserSession>(ResolvedUserSession.Loading)
  val sessionState: StateFlow<ResolvedUserSession> = _sessionState.asStateFlow()

  private val _isFirstAdminSetupPending = MutableStateFlow(false)
  val isFirstAdminSetupPending: StateFlow<Boolean> = _isFirstAdminSetupPending.asStateFlow()

  private val _actionLoading = MutableStateFlow(false)
  val actionLoading: StateFlow<Boolean> = _actionLoading.asStateFlow()

  private val _actionMessage = MutableStateFlow<String?>(null)
  val actionMessage: StateFlow<String?> = _actionMessage.asStateFlow()

  val classesState: StateFlow<List<SchoolClass>> =
    repository.observeClasses()
      .catch { error ->
        val firestoreError =
          generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        Log.w("AppSessionVM", "Error observing classes", firestoreError ?: error)
        emit(emptyList())
      }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

  init {
    refreshSession()
    syncRemoteTheme()
  }

  fun refreshSession(silent: Boolean = false) {
    viewModelScope.launch {
      if (!silent) {
        _sessionState.value = ResolvedUserSession.Loading
      }
      repository.resolveCurrentRole(currentUserId).fold(
        onSuccess = { resolved ->
          _isFirstAdminSetupPending.value =
            if (resolved is ResolvedUserSession.NeedsRoleSetup) {
              repository.isFirstAdminSetupPending()
            } else {
              false
            }
          _sessionState.value = resolved
        },
        onFailure = { err ->
          if (!silent) {
            _sessionState.value = ResolvedUserSession.Error(err.toReadableFirestoreMessage())
          }
        },
      )
    }
  }

  private fun syncRemoteTheme() {
    viewModelScope.launch {
      repository.observeUserTheme(currentUserId)
        .catch { error ->
          val firestoreError =
            generateSequence(error) { it.cause }
              .filterIsInstance<FirebaseFirestoreException>()
              .firstOrNull()
          if (firestoreError == null && error is CancellationException) throw error
          Log.w("AppSessionVM", "Theme sync error", firestoreError ?: error)
        }
        .collect { remoteTheme ->
          if (remoteTheme != null) {
            themePreferences.saveLocalTheme(remoteTheme)
          }
        }
    }
  }

  fun setThemeMode(mode: ThemeMode) {
    viewModelScope.launch {
      themePreferences.saveLocalTheme(mode)
      repository.saveUserTheme(
        uid = currentUserId,
        themeMode = mode,
        displayName = userDisplayName,
        email = userEmail,
      )
    }
  }

  fun clearMessage() {
    _actionMessage.value = null
  }

  fun verifyAdminAccess(accessCode: String, fullName: String, emailOverride: String = userEmail) {
    viewModelScope.launch {
      _actionLoading.value = true
      _actionMessage.value = null
      repository.verifyAndSaveAdmin(
        fullName = fullName.ifBlank { userDisplayName },
        email = emailOverride.trim().ifBlank { userEmail },
        photoUrl = userPhotoUrl,
        accessCodeInput = accessCode,
      ).fold(
        onSuccess = { admin ->
          _isFirstAdminSetupPending.value = false
          _sessionState.value = ResolvedUserSession.AdminSession(admin)
        },
        onFailure = { err ->
          _actionMessage.value = err.toReadableFirestoreMessage()
        },
      )
      _actionLoading.value = false
    }
  }

  fun verifyTeacherAccess(
    context: Context,
    accessCode: String,
    fullName: String,
    subject: String,
    gender: Gender,
    pickedPhotoUri: Uri? = null,
  ) {
    viewModelScope.launch {
      _actionLoading.value = true
      _actionMessage.value = null
      var resolvedPhotoUrl = userPhotoUrl
      if (pickedPhotoUri != null) {
        val uploadResult =
          storageRepository.uploadProfilePhotoWithDetails(
            context = context,
            folder = "teachers",
            ownerId = currentUserId,
            uri = pickedPhotoUri,
          )
        uploadResult.onSuccess { resolvedPhotoUrl = it.url }
        uploadResult.onFailure { err ->
          _actionMessage.value =
            "${err.message ?: "Photo upload skipped."} Saving profile with default avatar."
        }
      }
      repository.verifyAndSaveTeacher(
        fullName = fullName.ifBlank { userDisplayName },
        email = userEmail,
        subject = subject,
        gender = gender,
        photoUrl = resolvedPhotoUrl,
        accessCodeInput = accessCode,
      ).fold(
        onSuccess = { teacher ->
          _sessionState.value = ResolvedUserSession.TeacherSession(teacher)
        },
        onFailure = { err ->
          _actionMessage.value = err.toReadableFirestoreMessage()
        },
      )
      _actionLoading.value = false
    }
  }

  fun registerStudent(
    context: Context,
    fullName: String,
    rollNumber: String,
    classLevel: Int,
    section: String,
    gender: Gender,
    pickedPhotoUri: Uri?,
    existingClass: SchoolClass?,
  ) {
    viewModelScope.launch {
      _actionLoading.value = true
      _actionMessage.value = null
      var uploadedUrl: String? = null
      if (pickedPhotoUri != null) {
        val uploadResult =
          storageRepository.uploadProfilePhotoWithDetails(
            context = context,
            folder = "students",
            ownerId = currentUserId,
            uri = pickedPhotoUri,
          )
        uploadResult.onSuccess { uploadedUrl = it.url }
        uploadResult.onFailure { err ->
          _actionMessage.value =
            "${err.message ?: "Photo upload skipped."} Saving profile with default avatar."
        }
      }

      repository.registerStudent(
        fullName = fullName,
        rollNumber = rollNumber,
        classLevel = classLevel,
        section = section,
        gender = gender,
        photoUrl = uploadedUrl,
        existingClass = existingClass,
      ).fold(
        onSuccess = { student ->
          _sessionState.value = ResolvedUserSession.StudentSession(student)
        },
        onFailure = { err ->
          _actionMessage.value = err.toReadableFirestoreMessage()
        },
      )
      _actionLoading.value = false
    }
  }
}
