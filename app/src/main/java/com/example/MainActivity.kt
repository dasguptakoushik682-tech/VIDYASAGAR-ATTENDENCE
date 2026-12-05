package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.AttendanceRepository
import com.example.data.StorageRepository
import com.example.data.ThemePreferences
import com.example.data.attemptAutoSignIn
import com.example.data.signOutWithCleanup
import com.example.model.FactoryResetDiagnostics
import com.example.model.ResolvedUserSession
import com.example.model.ThemeMode
import com.example.ui.screens.AdminDashboardScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.RoleAndRegistrationScreen
import com.example.ui.screens.StudentDashboardScreen
import com.example.ui.screens.TeacherDashboardScreen
import com.example.ui.theme.VidyasagarTheme
import com.example.viewmodel.AdminViewModel
import com.example.viewmodel.AppSessionViewModel
import com.example.viewmodel.StudentViewModel
import com.example.viewmodel.TeacherViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    setContent { AppRoot() }
  }
}

@Composable
fun AppRoot() {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val themePrefs = remember(context) { ThemePreferences(context.applicationContext) }
  val currentTheme by themePrefs.themeModeFlow.collectAsStateWithLifecycle(initialValue = ThemeMode.SYSTEM)
  val suppressAutoSignIn by themePrefs.suppressAutoSignInFlow.collectAsStateWithLifecycle(initialValue = null)
  val credentialManager = remember(context) { CredentialManager.create(context) }

  var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
  var checkedAutoSignIn by remember { mutableStateOf(false) }
  var postResetDiagnostics by remember { mutableStateOf<FactoryResetDiagnostics?>(null) }

  DisposableEffect(Unit) {
    val listener = FirebaseAuth.AuthStateListener { auth -> currentUser = auth.currentUser }
    Firebase.auth.addAuthStateListener(listener)
    onDispose { Firebase.auth.removeAuthStateListener(listener) }
  }

  LaunchedEffect(suppressAutoSignIn) {
    val shouldSuppress = suppressAutoSignIn ?: return@LaunchedEffect
    if (!checkedAutoSignIn && currentUser == null) {
      if (shouldSuppress) {
        checkedAutoSignIn = true
      } else {
        attemptAutoSignIn(
          context = context,
          credentialManager = credentialManager,
          onAuthSuccess = {
            currentUser = Firebase.auth.currentUser
            checkedAutoSignIn = true
          },
          onUnauthenticated = { checkedAutoSignIn = true },
          scope = scope,
        )
      }
    } else if (currentUser != null) {
      checkedAutoSignIn = true
    }
  }

  VidyasagarTheme(themeMode = currentTheme) {
    postResetDiagnostics?.let { diag ->
      FactoryResetVerifiedDialog(
        diagnostics = diag,
        onDismiss = { postResetDiagnostics = null },
      )
    }

    val user = currentUser
    if (user == null) {
      AuthScreen(
        currentTheme = currentTheme,
        onSelectTheme = { mode -> scope.launch { themePrefs.saveLocalTheme(mode) } },
        onAuthSuccess = {
          scope.launch { themePrefs.setSuppressAutoSignIn(false) }
          currentUser = Firebase.auth.currentUser
        },
      )
    } else {
      val uid = user.uid
      key(uid) {
        AuthenticatedAppFlow(
          uid = uid,
          displayName = user.displayName ?: "Institute Member",
          email = user.email ?: "",
          photoUrl = user.photoUrl?.toString(),
          currentTheme = currentTheme,
          themePrefs = themePrefs,
          onFactoryResetComplete = { diag ->
            postResetDiagnostics = diag
            scope.launch {
              themePrefs.resetAllForFactoryReset()
              signOutWithCleanup(credentialManager, scope) {
                currentUser = null
              }
            }
          },
          onSignOut = {
            scope.launch { themePrefs.setSuppressAutoSignIn(true) }
            signOutWithCleanup(credentialManager, scope) {
              currentUser = null
            }
          },
        )
      }
    }
  }
}

@Composable
private fun FactoryResetVerifiedDialog(
  diagnostics: FactoryResetDiagnostics,
  onDismiss: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary)
        Text("Factory Reset Complete", fontWeight = FontWeight.Bold)
      }
    },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
          text = "VIDYASAGAR ATTENDANCE has been restored to first-install state. Sign in with Google to create the first Admin.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Surface(
          shape = MaterialTheme.shapes.medium,
          color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Text(
              "Verification Diagnostics (${diagnostics.executedAtLabel})",
              style = MaterialTheme.typography.labelLarge,
              fontWeight = FontWeight.Bold,
            )
            Text("Total Admins: ${diagnostics.totalAdmins}", style = MaterialTheme.typography.bodySmall)
            Text("Total Teachers: ${diagnostics.totalTeachers}", style = MaterialTheme.typography.bodySmall)
            Text("Total Students: ${diagnostics.totalStudents}", style = MaterialTheme.typography.bodySmall)
            Text("Total Classes: ${diagnostics.totalClasses} (Fresh Class 1–12)", style = MaterialTheme.typography.bodySmall)
            Text("Total Attendance Records: ${diagnostics.totalAttendanceRecords}", style = MaterialTheme.typography.bodySmall)
            Text("Total Reports: ${diagnostics.totalReports}", style = MaterialTheme.typography.bodySmall)
            Text("Total OTP Sessions: ${diagnostics.totalOtpSessions}", style = MaterialTheme.typography.bodySmall)
            if (diagnostics.storageCleanupStatus.isNotBlank()) {
              Text(
                diagnostics.storageCleanupStatus,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
      }
    },
    confirmButton = {
      Button(
        onClick = onDismiss,
        modifier = Modifier.testTag("factory_reset_diagnostics_ok"),
      ) {
        Text("Continue to Welcome")
      }
    },
  )
}

@Composable
private fun AuthenticatedAppFlow(
  uid: String,
  displayName: String,
  email: String,
  photoUrl: String?,
  currentTheme: ThemeMode,
  themePrefs: ThemePreferences,
  onFactoryResetComplete: (FactoryResetDiagnostics) -> Unit,
  onSignOut: () -> Unit,
) {
  val context = LocalContext.current
  val sessionViewModel: AppSessionViewModel =
    viewModel(
      key = uid,
      factory =
        viewModelFactory {
          initializer {
            val app = checkNotNull(this[APPLICATION_KEY])
            val dbId = app.getString(R.string.firestore_database_id)
            val db = FirebaseFirestore.getInstance(dbId)
            AppSessionViewModel(
              repository = AttendanceRepository(db),
              storageRepository = StorageRepository(),
              themePreferences = themePrefs,
              currentUserId = uid,
              userDisplayName = displayName,
              userEmail = email,
              userPhotoUrl = photoUrl,
            )
          }
        },
    )

  val sessionState by sessionViewModel.sessionState.collectAsStateWithLifecycle()
  val isFirstAdminSetupPending by sessionViewModel.isFirstAdminSetupPending.collectAsStateWithLifecycle()
  val classes by sessionViewModel.classesState.collectAsStateWithLifecycle()
  val isBusy by sessionViewModel.actionLoading.collectAsStateWithLifecycle()
  val actionMessage by sessionViewModel.actionMessage.collectAsStateWithLifecycle()

  when (val state = sessionState) {
    ResolvedUserSession.Loading -> {
      Scaffold { padding ->
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
          Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            CircularProgressIndicator()
            Text("Loading your Vidyasagar workspace…", style = MaterialTheme.typography.bodyMedium)
          }
        }
      }
    }
    is ResolvedUserSession.Error -> {
      Scaffold { padding ->
        Box(Modifier.fillMaxSize().padding(padding).padding(24.dp), contentAlignment = Alignment.Center) {
          Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Text(state.message, color = MaterialTheme.colorScheme.error)
            Button(onClick = sessionViewModel::refreshSession) { Text("Retry") }
            Button(onClick = onSignOut) { Text("Sign Out") }
          }
        }
      }
    }
    ResolvedUserSession.NeedsRoleSetup -> {
      RoleAndRegistrationScreen(
        defaultName = displayName,
        userEmail = email,
        classes = classes,
        currentTheme = currentTheme,
        isFirstAdminSetup = isFirstAdminSetupPending,
        isBusy = isBusy,
        errorMessage = actionMessage,
        onClearError = sessionViewModel::clearMessage,
        onSelectTheme = sessionViewModel::setThemeMode,
        onVerifyAdmin = { code, name, gmail ->
          sessionViewModel.verifyAdminAccess(code, name, gmail)
        },
        onVerifyTeacher = { code, name, subject, gender, pickedUri ->
          sessionViewModel.verifyTeacherAccess(
            context = context,
            accessCode = code,
            fullName = name,
            subject = subject,
            gender = gender,
            pickedPhotoUri = pickedUri,
          )
        },
        onRegisterStudent = { fullName, roll, level, section, gender, uri, existingCls ->
          sessionViewModel.registerStudent(
            context = context,
            fullName = fullName,
            rollNumber = roll,
            classLevel = level,
            section = section,
            gender = gender,
            pickedPhotoUri = uri,
            existingClass = existingCls,
          )
        },
        onSignOut = onSignOut,
      )
    }
    is ResolvedUserSession.StudentSession -> {
      val studentVm: StudentViewModel =
        viewModel(
          key = "${uid}_student_${state.student.id}",
          factory =
            viewModelFactory {
              initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                StudentViewModel(
                  repository = AttendanceRepository(db),
                  storageRepository = StorageRepository(),
                  student = state.student,
                )
              }
            },
        )
      LaunchedEffect(state.student) { studentVm.syncStudent(state.student) }
      StudentDashboardScreen(
        viewModel = studentVm,
        currentTheme = currentTheme,
        onSelectTheme = sessionViewModel::setThemeMode,
        onProfilePhotoUpdated = { sessionViewModel.refreshSession(silent = true) },
        onSignOut = onSignOut,
      )
    }
    is ResolvedUserSession.TeacherSession -> {
      val teacherVm: TeacherViewModel =
        viewModel(
          key = "${uid}_teacher_${state.teacher.id}",
          factory =
            viewModelFactory {
              initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                TeacherViewModel(
                  repository = AttendanceRepository(db),
                  teacher = state.teacher,
                  storageRepository = StorageRepository(),
                )
              }
            },
        )
      LaunchedEffect(state.teacher) { teacherVm.syncTeacher(state.teacher) }
      TeacherDashboardScreen(
        viewModel = teacherVm,
        currentTheme = currentTheme,
        onSelectTheme = sessionViewModel::setThemeMode,
        onProfilePhotoUpdated = { sessionViewModel.refreshSession(silent = true) },
        onSignOut = onSignOut,
      )
    }
    is ResolvedUserSession.AdminSession -> {
      val adminVm: AdminViewModel =
        viewModel(
          key = "${uid}_admin_${state.admin.id}",
          factory =
            viewModelFactory {
              initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                AdminViewModel(
                  repository = AttendanceRepository(db),
                  admin = state.admin,
                  storageRepository = StorageRepository(),
                )
              }
            },
        )
      AdminDashboardScreen(
        viewModel = adminVm,
        currentTheme = currentTheme,
        onSelectTheme = sessionViewModel::setThemeMode,
        onFactoryResetComplete = onFactoryResetComplete,
        onSignOut = onSignOut,
      )
    }
  }
}
