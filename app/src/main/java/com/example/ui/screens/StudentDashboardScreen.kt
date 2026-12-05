package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Pin
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.AttendanceAnalytics
import com.example.data.DateKeyUtils
import com.example.model.AttendanceRecord
import com.example.model.AttendanceSession
import com.example.model.AttendanceStatus
import com.example.model.OtpSubmissionDiagnostics
import com.example.model.SessionStatus
import com.example.model.StudentProfile
import com.example.model.ThemeMode
import com.example.model.UiState
import androidx.compose.foundation.clickable
import com.example.ui.components.AttendanceCalendarCard
import com.example.ui.components.AttendancePercentageRing
import com.example.ui.components.AvatarView
import com.example.ui.components.FeedbackBanner
import com.example.ui.components.FullPhotoPreviewDialog
import com.example.ui.components.InstituteTopBar
import com.example.ui.components.LowAttendanceWarningBanner
import com.example.ui.components.StatTile
import com.example.ui.components.StatusPill
import com.example.ui.components.ThemeSwitcherSheet
import com.example.ui.components.TodayStatusBadge
import com.example.viewmodel.StudentViewModel

private enum class StudentTab(val label: String) {
  HOME("Home"),
  REPORTS("Reports"),
  CLASSMATES("Classmates"),
  PROFILE("Profile"),
}

@Composable
fun StudentDashboardScreen(
  viewModel: StudentViewModel,
  currentTheme: ThemeMode,
  onSelectTheme: (ThemeMode) -> Unit,
  onProfilePhotoUpdated: () -> Unit,
  onSignOut: () -> Unit,
) {
  val student by viewModel.studentState.collectAsStateWithLifecycle()
  val recordsState by viewModel.recordsState.collectAsStateWithLifecycle()
  val classmatesState by viewModel.classmatesState.collectAsStateWithLifecycle()
  val todaySession by viewModel.todaySessionState.collectAsStateWithLifecycle()
  val isSubmitting by viewModel.isSubmitting.collectAsStateWithLifecycle()
  val feedback by viewModel.feedback.collectAsStateWithLifecycle()
  val otpDiagnostics by viewModel.otpDiagnostics.collectAsStateWithLifecycle()

  var selectedTab by remember { mutableIntStateOf(0) }
  var showThemeSheet by remember { mutableStateOf(false) }

  if (showThemeSheet) {
    ThemeSwitcherSheet(
      currentTheme = currentTheme,
      onSelectTheme = onSelectTheme,
      onDismiss = { showThemeSheet = false },
    )
  }

  Scaffold(
    contentWindowInsets = WindowInsets.safeDrawing,
    topBar = {
      InstituteTopBar(
        title = student.fullName,
        subtitle = "${student.className} • Sec ${student.section} • Roll ${student.rollNumber}",
        onOpenThemePicker = { showThemeSheet = true },
        onSignOut = onSignOut,
      )
    },
    bottomBar = {
      NavigationBar(windowInsets = WindowInsets.navigationBars) {
        val tabs =
          listOf(
            StudentTab.HOME to Icons.Default.Home,
            StudentTab.REPORTS to Icons.Default.CalendarMonth,
            StudentTab.CLASSMATES to Icons.Default.Groups,
            StudentTab.PROFILE to Icons.Default.Person,
          )
        tabs.forEachIndexed { idx, (tab, icon) ->
          NavigationBarItem(
            selected = selectedTab == idx,
            onClick = { selectedTab = idx },
            icon = { Icon(icon, contentDescription = tab.label) },
            label = { Text(tab.label) },
            modifier = Modifier.testTag("student_tab_${tab.name.lowercase()}"),
          )
        }
      }
    },
  ) { padding ->
    Box(
      modifier = Modifier.fillMaxSize().padding(padding),
      contentAlignment = Alignment.TopCenter,
    ) {
      Column(modifier = Modifier.widthIn(max = 680.dp).fillMaxSize()) {
        FeedbackBanner(
          feedback = feedback,
          onDismiss = viewModel::clearFeedback,
          modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
        )
        when (StudentTab.entries[selectedTab]) {
          StudentTab.HOME ->
            StudentHomeTab(
              student = student,
              recordsState = recordsState,
              todaySession = todaySession,
              isSubmitting = isSubmitting,
              otpDiagnostics = otpDiagnostics,
              onSubmitOtp = viewModel::submitOtp,
            )
          StudentTab.REPORTS -> StudentReportsTab(recordsState = recordsState)
          StudentTab.CLASSMATES ->
            StudentClassmatesTab(student = student, classmatesState = classmatesState)
          StudentTab.PROFILE ->
            StudentProfileTab(
              student = student,
              recordsState = recordsState,
              currentTheme = currentTheme,
              isUploading = isSubmitting,
              onOpenTheme = { showThemeSheet = true },
              onUploadPhoto = { ctx, uri -> viewModel.uploadPhoto(ctx, uri, onProfilePhotoUpdated) },
              onSignOut = onSignOut,
            )
        }
      }
    }
  }
}

@Composable
private fun StudentHomeTab(
  student: StudentProfile,
  recordsState: UiState<List<AttendanceRecord>>,
  todaySession: AttendanceSession?,
  isSubmitting: Boolean,
  otpDiagnostics: OtpSubmissionDiagnostics?,
  onSubmitOtp: (String) -> Unit,
) {
  val records = (recordsState as? UiState.Success)?.data.orEmpty()
  val summary = AttendanceAnalytics.summarize(records)
  val todayKey = DateKeyUtils.todayKey()
  val todayRecord = records.firstOrNull { it.dateKey == todayKey }

  var otpInput by remember { mutableStateOf("") }
  var showDiagnostics by remember { mutableStateOf(false) }

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    // Profile Banner Card
    item {
      Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primary),
        shape = MaterialTheme.shapes.large,
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(18.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
          AvatarView(
            photoUrl = student.photoUrl,
            gender = student.genderEnum(),
            name = student.fullName,
            size = 64.dp,
          )
          Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
              text = student.fullName,
              style = MaterialTheme.typography.titleLarge,
              color = MaterialTheme.colorScheme.onPrimary,
              fontWeight = FontWeight.Bold,
            )
            Text(
              text = "${student.className} • Section ${student.section}",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f),
            )
            Text(
              text = "Roll No: ${student.rollNumber}",
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.secondaryContainer,
            )
          }
        }
      }
    }

    // Today's Attendance / OTP Card
    item {
      Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
      ) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(18.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                  imageVector = Icons.Default.Pin,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.width(8.dp))
                Text(
                  text = "Today • ${DateKeyUtils.formatDisplayDate(todayKey)}",
                  style = MaterialTheme.typography.titleMedium,
                  fontWeight = FontWeight.Bold,
                )
              }
              TodayStatusBadge(todayStatus = todayRecord?.statusEnum())
            }

          if (todayRecord != null) {
            Surface(
              color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.7f),
              shape = MaterialTheme.shapes.medium,
            ) {
              Row(
                modifier = Modifier.fillMaxWidth().padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                Icon(
                  Icons.Default.CheckCircle,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.tertiary,
                )
                Text(
                  text =
                    "Recorded as ${todayRecord.statusEnum().label} via ${todayRecord.methodEnum().label}.",
                  style = MaterialTheme.typography.bodyMedium,
                )
              }
            }
          } else if (student.isSenior()) {
            val active = todaySession?.activeNow(todayKey, System.currentTimeMillis()) == true
            val sessionClosed = todaySession?.statusEnum() == SessionStatus.CLOSED
            Text(
              text =
                when {
                  active -> "Your teacher has opened today's OTP session. Enter the 4-digit code shown on the board."
                  sessionClosed -> "Today's attendance session is closed. Contact your teacher for manual override if needed."
                  else -> "Waiting for your teacher to generate today's 4-digit classroom OTP."
                },
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedTextField(
              value = otpInput,
              onValueChange = { if (it.length <= 4 && it.all(Char::isDigit)) otpInput = it },
              label = { Text("4-Digit Classroom OTP") },
              singleLine = true,
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
              modifier = Modifier.fillMaxWidth().testTag("student_otp_input"),
            )
            Button(
              onClick = { onSubmitOtp(otpInput) },
              enabled = !isSubmitting && otpInput.length == 4,
              modifier =
                Modifier
                  .fillMaxWidth()
                  .heightIn(min = 50.dp)
                  .testTag("student_submit_otp_button"),
            ) {
              if (isSubmitting) {
                CircularProgressIndicator(
                  modifier = Modifier.size(20.dp),
                  color = MaterialTheme.colorScheme.onPrimary,
                  strokeWidth = 2.dp,
                )
                Spacer(Modifier.width(8.dp))
                Text("Verifying OTP…")
              } else {
                Text("Submit Daily OTP")
              }
            }
          } else {
            Surface(
              color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
              shape = MaterialTheme.shapes.medium,
            ) {
              Text(
                text = "Junior Class (${student.className}): Attendance is marked directly by your class teacher.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.padding(12.dp),
              )
            }
          }

          if (student.isSenior()) {
            val diag =
              otpDiagnostics
                ?: OtpSubmissionDiagnostics(
                  studentUid = student.userId.ifBlank { student.id },
                  studentRole = "STUDENT",
                  studentClass = "${student.className} • Sec ${student.section} (${student.classId})",
                  activeOtpSession =
                    todaySession?.let { "${it.id} (status=${it.status}, mode=${it.attendanceMode})" }
                      ?: "${student.classId}_$todayKey (Waiting)",
                  firestoreWriteResult =
                    if (todayRecord != null) "RECORDED (${todayRecord.method})" else "READY",
                  securityRuleMatch = "attendance_records/{recordId} allow get, create",
                  permissionFailureReason = "None",
                )
            androidx.compose.material3.TextButton(
              onClick = { showDiagnostics = !showDiagnostics },
              modifier = Modifier.testTag("toggle_otp_diagnostics_button"),
            ) {
              Text(if (showDiagnostics) "Hide OTP Diagnostics" else "Show OTP Diagnostics")
            }
            if (showDiagnostics) {
              Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth().testTag("otp_diagnostics_panel"),
              ) {
                Column(
                  modifier = Modifier.padding(12.dp),
                  verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                  Text("Student UID: ${diag.studentUid}", style = MaterialTheme.typography.labelSmall)
                  Text("Student Role: ${diag.studentRole}", style = MaterialTheme.typography.labelSmall)
                  Text("Student Class: ${diag.studentClass}", style = MaterialTheme.typography.labelSmall)
                  Text("Active OTP Session: ${diag.activeOtpSession}", style = MaterialTheme.typography.labelSmall)
                  Text("Firestore Write Result: ${diag.firestoreWriteResult}", style = MaterialTheme.typography.labelSmall)
                  Text("Security Rule Match: ${diag.securityRuleMatch}", style = MaterialTheme.typography.labelSmall)
                  Text(
                    "Permission Failure Reason: ${diag.permissionFailureReason}",
                    style = MaterialTheme.typography.labelSmall,
                  )
                }
              }
            }
          }
        }
      }
    }

    // Low Attendance Warning (< 75%)
    if (summary.isLowAttendance) {
      item {
        LowAttendanceWarningBanner(
          percentage = summary.percentage,
          presentDays = summary.presentDays,
          totalDays = summary.totalDays,
        )
      }
    }

    // Attendance Statistics Summary Card
    item {
      Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
      ) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(18.dp),
          verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
          Text(
            text = "Attendance Overview",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
          )
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
          ) {
            AttendancePercentageRing(percentage = summary.percentage)
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatTile(
                  label = "Present",
                  value = summary.presentDays.toString(),
                  accentColor = MaterialTheme.colorScheme.tertiary,
                  modifier = Modifier.weight(1f),
                )
                StatTile(
                  label = "Absent",
                  value = summary.absentDays.toString(),
                  accentColor = MaterialTheme.colorScheme.error,
                  modifier = Modifier.weight(1f),
                )
              }
              Text(
                text = "Total recorded school days: ${summary.totalDays}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun StudentReportsTab(recordsState: UiState<List<AttendanceRecord>>) {
  var selectedMode by remember { mutableStateOf("MONTHLY") }

  when (recordsState) {
    UiState.Loading ->
      Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator()
      }
    is UiState.Error ->
      Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Text(recordsState.message, color = MaterialTheme.colorScheme.error)
      }
    is UiState.Success -> {
      val records = recordsState.data
      val todayKey = DateKeyUtils.todayKey()
      val monthKey = DateKeyUtils.currentMonthKey()
      val yearKey = DateKeyUtils.currentYearKey()

      val filteredRecords =
        when (selectedMode) {
          "DAILY" -> records.filter { it.dateKey == todayKey }
          "MONTHLY" -> records.filter { it.monthKey == monthKey }
          "YEARLY" -> records.filter { it.yearKey == yearKey }
          else -> records
        }
      val summary = AttendanceAnalytics.summarize(filteredRecords)
      val recordByDate = remember(records) { records.associateBy { it.dateKey } }

      LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        item {
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("DAILY" to "Daily", "MONTHLY" to "Monthly", "YEARLY" to "Yearly", "ALL" to "All")
              .forEach { (key, label) ->
                FilterChip(
                  selected = selectedMode == key,
                  onClick = { selectedMode = key },
                  label = { Text(label) },
                  modifier = Modifier.testTag("student_report_filter_${key.lowercase()}"),
                )
              }
          }
        }

        item {
          Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(16.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
              AttendancePercentageRing(percentage = summary.percentage, size = 72.dp)
              StatTile(
                label = "Present",
                value = summary.presentDays.toString(),
                accentColor = MaterialTheme.colorScheme.tertiary,
                modifier = Modifier.weight(1f),
              )
              StatTile(
                label = "Absent",
                value = summary.absentDays.toString(),
                accentColor = MaterialTheme.colorScheme.error,
                modifier = Modifier.weight(1f),
              )
            }
          }
        }

        if (summary.isLowAttendance) {
          item {
            LowAttendanceWarningBanner(
              percentage = summary.percentage,
              presentDays = summary.presentDays,
              totalDays = summary.totalDays,
            )
          }
        }

        // Attendance Calendar Card
        item {
          AttendanceCalendarCard(monthKey = monthKey, recordByDate = recordByDate)
        }

        item {
          Text(
            text = "Attendance History (${filteredRecords.size})",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
          )
        }

        if (filteredRecords.isEmpty()) {
          item {
            Surface(
              shape = MaterialTheme.shapes.medium,
              color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
            ) {
              Text(
                text = "No attendance records for this period yet.",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.fillMaxWidth().padding(20.dp),
                textAlign = TextAlign.Center,
              )
            }
          }
        } else {
          items(filteredRecords, key = { it.id }) { rec ->
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
              Row(
                modifier = Modifier.fillMaxWidth().padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = DateKeyUtils.formatDisplayDate(rec.dateKey),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                  )
                  Text(
                    text = "${rec.methodEnum().label} • By ${rec.markedByName}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                  if (!rec.notes.isNullOrBlank()) {
                    Text(
                      text = rec.notes,
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.secondary,
                    )
                  }
                }
                StatusPill(rec.statusEnum())
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun StudentClassmatesTab(
  student: StudentProfile,
  classmatesState: UiState<List<StudentProfile>>,
) {
  when (classmatesState) {
    UiState.Loading ->
      Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator()
      }
    is UiState.Error ->
      Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Text(classmatesState.message, color = MaterialTheme.colorScheme.error)
      }
    is UiState.Success -> {
      val list = classmatesState.data
      LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        item {
          Text(
            text = "${student.className} • Section ${student.section} Classmates (${list.size})",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
          )
          Text(
            text = "Privacy protected: Only students in your class are visible here.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        items(list, key = { it.id }) { classmate ->
          val isMe = classmate.id == student.id
          Card(
            colors =
              CardDefaults.cardColors(
                containerColor =
                  if (isMe) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                  else MaterialTheme.colorScheme.surface,
              )
          ) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(12.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              AvatarView(
                photoUrl = classmate.photoUrl,
                gender = classmate.genderEnum(),
                name = classmate.fullName,
                size = 46.dp,
              )
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = if (isMe) "${classmate.fullName} (You)" else classmate.fullName,
                  style = MaterialTheme.typography.titleSmall,
                  fontWeight = FontWeight.SemiBold,
                )
                Text(
                  text = "Roll No: ${classmate.rollNumber} • ${classmate.genderEnum().label}",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun StudentProfileTab(
  student: StudentProfile,
  recordsState: UiState<List<AttendanceRecord>>,
  currentTheme: ThemeMode,
  isUploading: Boolean,
  onOpenTheme: () -> Unit,
  onUploadPhoto: (android.content.Context, android.net.Uri) -> Unit,
  onSignOut: () -> Unit,
) {
  val context = LocalContext.current
  val photoPicker =
    rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
      if (uri != null) onUploadPhoto(context, uri)
    }
  val records = (recordsState as? UiState.Success)?.data.orEmpty()
  val todayKey = DateKeyUtils.todayKey()
  val todayRecord = records.firstOrNull { it.dateKey == todayKey }
  val summary = AttendanceAnalytics.summarize(records)
  var showFullPhoto by remember { mutableStateOf(false) }

  if (showFullPhoto) {
    FullPhotoPreviewDialog(
      photoUrl = student.photoUrl,
      gender = student.genderEnum(),
      name = student.fullName,
      subtitle = "${student.className} • Section ${student.section} • Roll ${student.rollNumber}",
      onDismiss = { showFullPhoto = false },
    )
  }

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    item {
      Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(20.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Box(
            modifier =
              Modifier
                .clickable { showFullPhoto = true }
                .testTag("student_self_full_photo_trigger")
          ) {
            AvatarView(
              photoUrl = student.photoUrl,
              gender = student.genderEnum(),
              name = student.fullName,
              size = 96.dp,
            )
          }
          Text(
            text = student.fullName,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
          )
          Text(
            text = "${student.className} • Section ${student.section} • Roll ${student.rollNumber}",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          TodayStatusBadge(todayStatus = todayRecord?.statusEnum())
          OutlinedButton(
            onClick = {
              photoPicker.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
              )
            },
            enabled = !isUploading,
            modifier = Modifier.testTag("student_update_photo_button"),
          ) {
            Icon(Icons.Default.PhotoCamera, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(if (isUploading) "Uploading…" else "Upload Profile Photo")
          }
        }
      }
    }

    if (summary.isLowAttendance) {
      item {
        LowAttendanceWarningBanner(
          percentage = summary.percentage,
          presentDays = summary.presentDays,
          totalDays = summary.totalDays,
        )
      }
    }

    item {
      Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(16.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
          AttendancePercentageRing(percentage = summary.percentage, size = 72.dp)
          StatTile(
            label = "Present Days",
            value = summary.presentDays.toString(),
            accentColor = MaterialTheme.colorScheme.tertiary,
            modifier = Modifier.weight(1f),
          )
          StatTile(
            label = "Absent Days",
            value = summary.absentDays.toString(),
            accentColor = MaterialTheme.colorScheme.error,
            modifier = Modifier.weight(1f),
          )
        }
      }
    }

    item {
      Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text("Preferences", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
          OutlinedButton(
            onClick = onOpenTheme,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
          ) {
            Icon(Icons.Default.Palette, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Theme: ${currentTheme.label}")
          }
          OutlinedButton(
            onClick = onSignOut,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("profile_sign_out_button"),
          ) {
            Text("Sign Out", color = MaterialTheme.colorScheme.error)
          }
        }
      }
    }
  }
}
