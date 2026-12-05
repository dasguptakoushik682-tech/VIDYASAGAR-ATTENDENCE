package com.example.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.AccessCodeSecurity
import com.example.data.AttendanceAnalytics
import com.example.data.DateKeyUtils
import com.example.data.GeneratedReportFile
import com.example.data.ReportExportPayload
import com.example.data.ReportExporter
import com.example.data.StorageHealthStatus
import com.example.model.AdminUser
import com.example.model.AttendanceRecord
import com.example.model.DatabaseAuditReport
import com.example.model.FactoryResetValidator
import com.example.model.Gender
import com.example.model.ReportPeriod
import com.example.model.SchoolClass
import com.example.model.StudentProfile
import com.example.model.TeacherUser
import com.example.model.ThemeMode
import com.example.ui.components.AttendancePercentageRing
import com.example.ui.components.AvatarView
import com.example.ui.components.ClassLeaderboardCard
import com.example.ui.components.ExportReportButtonsRow
import com.example.ui.components.LowAttendanceWarningBadge
import com.example.ui.components.ReportExportDialog
import com.example.ui.components.StatTile
import kotlinx.coroutines.launch

@Composable
fun AdminReportsTab(
  adminName: String,
  classes: List<SchoolClass>,
  students: List<StudentProfile>,
  records: List<AttendanceRecord>,
  isBusy: Boolean,
  onOpenClass: (SchoolClass) -> Unit,
  onOpenStudent: (StudentProfile) -> Unit,
  onSaveReport: (ReportPeriod, String, Int, Int, Float) -> Unit,
  onExportFeedback: (Boolean, String) -> Unit,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()

  val todayKey = DateKeyUtils.todayKey()
  val monthKey = DateKeyUtils.currentMonthKey()
  val yearKey = DateKeyUtils.currentYearKey()
  val weekKeys = remember { DateKeyUtils.lastNDaysKeys(7) }

  var selectedPeriod by remember { mutableStateOf(ReportPeriod.DAILY) }
  var selectedClassFilterId by remember { mutableStateOf<String?>(null) }
  var generatedReport by remember { mutableStateOf<GeneratedReportFile?>(null) }
  var isExporting by remember { mutableStateOf(false) }

  val classById = remember(classes) { classes.associateBy { it.id } }
  val scopedStudents =
    remember(students, selectedClassFilterId) {
      if (selectedClassFilterId == null) students else students.filter { it.classId == selectedClassFilterId }
    }
  val scopedRecords =
    remember(records, selectedClassFilterId) {
      if (selectedClassFilterId == null) records else records.filter { it.classId == selectedClassFilterId }
    }
  val periodRecords =
    when (selectedPeriod) {
      ReportPeriod.DAILY -> scopedRecords.filter { it.dateKey == todayKey }
      ReportPeriod.WEEKLY -> scopedRecords.filter { it.dateKey in weekKeys }
      ReportPeriod.MONTHLY -> scopedRecords.filter { it.monthKey == monthKey }
      ReportPeriod.YEARLY, ReportPeriod.CLASS -> scopedRecords.filter { it.yearKey == yearKey }
    }
  val periodSummary = AttendanceAnalytics.summarize(periodRecords)
  val scopedClasses =
    remember(classes, selectedClassFilterId) {
      if (selectedClassFilterId == null) classes else classes.filter { it.id == selectedClassFilterId }
    }
  val classRows =
    remember(scopedClasses, scopedStudents, periodRecords) {
      AttendanceAnalytics.buildClassRows(scopedClasses, scopedStudents, periodRecords)
    }
  val periodKey =
    when (selectedPeriod) {
      ReportPeriod.DAILY -> todayKey
      ReportPeriod.WEEKLY -> "WEEK_$todayKey"
      ReportPeriod.MONTHLY -> monthKey
      ReportPeriod.YEARLY -> yearKey
      ReportPeriod.CLASS -> "CLASS_$monthKey"
    }
  val scopeLabel = classById[selectedClassFilterId]?.displayTitle() ?: "All Classes"

  var leaderboardClassId by remember { mutableStateOf(classes.firstOrNull()?.id.orEmpty()) }
  LaunchedEffect(classes, selectedClassFilterId) {
    if (selectedClassFilterId != null) {
      leaderboardClassId = selectedClassFilterId!!
    } else if (classes.isNotEmpty() && classes.none { it.id == leaderboardClassId }) {
      leaderboardClassId = classes.first().id
    }
  }
  val leaderboardClass = classes.firstOrNull { it.id == leaderboardClassId }
  val leaderboard =
    remember(leaderboardClass, students, records) {
      if (leaderboardClass == null) emptyList()
      else
        AttendanceAnalytics.buildClassLeaderboard(
          students = students.filter { it.classId == leaderboardClass.id },
          records = records.filter { it.classId == leaderboardClass.id },
          limit = 10,
        )
    }

  ReportExportDialog(
    generated = generatedReport,
    onDismiss = { generatedReport = null },
    onStatusMessage = onExportFeedback,
  )

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    item {
      Text(
        text = "Attendance Reports & Exports",
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold,
      )
      Text(
        text = "Generate institute-wide or class-specific PDF and Excel attendance reports.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }

    item {
      LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(ReportPeriod.entries) { p ->
          FilterChip(
            selected = selectedPeriod == p,
            onClick = { selectedPeriod = p },
            label = { Text(p.label) },
            modifier = Modifier.testTag("admin_reports_period_${p.name.lowercase()}"),
          )
        }
      }
    }

    item {
      LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        item {
          FilterChip(
            selected = selectedClassFilterId == null,
            onClick = { selectedClassFilterId = null },
            label = { Text("All Classes") },
          )
        }
        items(classes, key = { it.id }) { sc ->
          FilterChip(
            selected = selectedClassFilterId == sc.id,
            onClick = { selectedClassFilterId = sc.id },
            label = { Text(sc.displayTitle()) },
          )
        }
      }
    }

    item {
      Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
          Text(
            text = "$scopeLabel • ${selectedPeriod.label} Report",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
          )
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            AttendancePercentageRing(periodSummary.percentage, size = 76.dp)
            StatTile("Present", "${periodSummary.presentDays}", MaterialTheme.colorScheme.tertiary, Modifier.weight(1f))
            StatTile("Absent", "${periodSummary.absentDays}", MaterialTheme.colorScheme.error, Modifier.weight(1f))
          }
          OutlinedButton(
            onClick = {
              onSaveReport(
                selectedPeriod,
                periodKey,
                periodSummary.presentDays,
                periodSummary.absentDays,
                periodSummary.percentage,
              )
            },
            enabled = !isBusy,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("admin_reports_archive_button"),
          ) {
            Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Archive ${selectedPeriod.label} Report")
          }
          ExportReportButtonsRow(
            isBusy = isBusy || isExporting,
            onExportPdf = {
              scope.launch {
                isExporting = true
                val payload =
                  ReportExportPayload(
                    title = "$scopeLabel • ${selectedPeriod.label} Attendance Report",
                    subtitle = "${scopedClasses.size} class(es), ${scopedStudents.size} student(s)",
                    periodLabel = "${selectedPeriod.label} ($periodKey)",
                    generatedBy = adminName,
                    students = scopedStudents,
                    records = periodRecords,
                    classRows = classRows,
                    fileSlug = "${selectedClassFilterId ?: "all"}_${selectedPeriod.name}",
                  )
                ReportExporter.exportPdf(context, payload).fold(
                  onSuccess = { generatedReport = it },
                  onFailure = { err ->
                    onExportFeedback(false, err.localizedMessage ?: "PDF export failed")
                  },
                )
                isExporting = false
              }
            },
            onExportExcel = {
              scope.launch {
                isExporting = true
                val payload =
                  ReportExportPayload(
                    title = "$scopeLabel • ${selectedPeriod.label} Attendance Report",
                    subtitle = "${scopedClasses.size} class(es), ${scopedStudents.size} student(s)",
                    periodLabel = "${selectedPeriod.label} ($periodKey)",
                    generatedBy = adminName,
                    students = scopedStudents,
                    records = periodRecords,
                    classRows = classRows,
                    fileSlug = "${selectedClassFilterId ?: "all"}_${selectedPeriod.name}",
                  )
                ReportExporter.exportExcel(context, payload).fold(
                  onSuccess = { generatedReport = it },
                  onFailure = { err ->
                    onExportFeedback(false, err.localizedMessage ?: "Excel export failed")
                  },
                )
                isExporting = false
              }
            },
          )
        }
      }
    }

    if (leaderboardClass != null) {
      item {
        ClassLeaderboardCard(
          classTitle = leaderboardClass.displayTitle(),
          entries = leaderboard,
          onOpenStudent = onOpenStudent,
        )
      }
    }

    item {
      Text("Class Breakdown", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    }
    items(classRows, key = { it.classId }) { row ->
      val sc = classById[row.classId]
      val hasData = (row.presentCount + row.absentCount) > 0
      Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = if (sc != null) Modifier.fillMaxWidth().clickable { onOpenClass(sc) } else Modifier.fillMaxWidth(),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(12.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(row.className, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text(
              "${row.totalStudents} students • Present ${row.presentCount} • Absent ${row.absentCount}",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (hasData && row.percentage < AttendanceAnalytics.LOW_ATTENDANCE_THRESHOLD) {
              LowAttendanceWarningBadge(percentage = row.percentage)
            }
          }
          Text(
            text = "${row.percentage.toInt()}%",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color =
              if (!hasData || row.percentage >= AttendanceAnalytics.LOW_ATTENDANCE_THRESHOLD)
                MaterialTheme.colorScheme.tertiary
              else MaterialTheme.colorScheme.error,
          )
        }
      }
    }
  }
}

@Composable
fun AdminSettingsTab(
  admin: AdminUser,
  students: List<StudentProfile>,
  teachers: List<TeacherUser>,
  storageHealth: StorageHealthStatus,
  currentTheme: ThemeMode,
  isBusy: Boolean,
  auditReport: DatabaseAuditReport?,
  onOpenThemePicker: () -> Unit,
  onRunAudit: (purgeSampleAndTestData: Boolean) -> Unit,
  onPerformFactoryReset: (accessCode: String) -> Unit = {},
  onSignOut: () -> Unit,
) {
  var confirmPurge by remember { mutableStateOf(false) }
  var showFactoryResetFlow by remember { mutableStateOf(false) }

  if (confirmPurge) {
    AlertDialog(
      onDismissRequest = { confirmPurge = false },
      title = { Text("Run Production Reset?") },
      text = {
        Text(
          "Removes sample/test records, duplicate users, broken references, and expired OTP sessions while preserving Class 1–12 and genuine production accounts."
        )
      },
      confirmButton = {
        Button(
          onClick = {
            confirmPurge = false
            onRunAudit(true)
          },
          colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
        ) { Text("Run Production Reset") }
      },
      dismissButton = {
        TextButton(onClick = { confirmPurge = false }) { Text("Cancel") }
      },
    )
  }

  if (showFactoryResetFlow) {
    FactoryResetFlowDialog(
      isBusy = isBusy,
      onDismiss = { if (!isBusy) showFactoryResetFlow = false },
      onExecuteReset = { verifiedCode ->
        onPerformFactoryReset(verifiedCode)
      },
    )
  }

  val studentUploadedCount = remember(students) { students.count { !it.photoUrl.isNullOrBlank() } }
  val teacherUploadedCount = remember(teachers) { teachers.count { !it.photoUrl.isNullOrBlank() } }

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    item {
      Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(18.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
          AvatarView(
            photoUrl = admin.photoUrl,
            gender = Gender.MALE,
            name = admin.fullName,
            size = 64.dp,
          )
          Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
              Text(admin.fullName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            Text(admin.email, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("Role: Institute Administrator", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
          }
        }
      }
    }

    item {
      Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text("App Theme & Session", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
          OutlinedButton(
            onClick = onOpenThemePicker,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("admin_settings_theme_button"),
          ) {
            Icon(Icons.Default.Palette, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Theme: ${currentTheme.label}")
          }
          OutlinedButton(
            onClick = onSignOut,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("admin_settings_sign_out_button"),
          ) {
            Text("Sign Out", color = MaterialTheme.colorScheme.error)
          }
        }
      }
    }

    item {
      Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Default.CloudDone, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary)
            Text("Profile Photo & Storage Sync", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
          }
          Surface(
            shape = MaterialTheme.shapes.small,
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
          ) {
            Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
              Text("Storage Target: ${storageHealth.bucketName}", style = MaterialTheme.typography.labelSmall)
              Text("Mode: ${storageHealth.avatarFallbackMode}", style = MaterialTheme.typography.labelSmall)
              Text(
                "Students with custom photos: $studentUploadedCount / ${students.size} (rest use Male/Female avatars)",
                style = MaterialTheme.typography.labelSmall,
              )
              Text(
                "Teachers with custom photos: $teacherUploadedCount / ${teachers.size}",
                style = MaterialTheme.typography.labelSmall,
              )
            }
          }
        }
      }
    }

    item {
      Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text("Database Audit & Production Reset", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
          Text(
            "Verify Classes 1–12, close expired OTP sessions with auto-absent, fix broken references, and clean duplicates.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
              onClick = { onRunAudit(false) },
              enabled = !isBusy,
              modifier = Modifier.weight(1f).heightIn(min = 48.dp),
            ) { Text("Audit & Repair") }
            OutlinedButton(
              onClick = { confirmPurge = true },
              enabled = !isBusy,
              colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
              modifier = Modifier.weight(1f).heightIn(min = 48.dp),
            ) { Text("Production Reset") }
          }
          if (auditReport != null) {
            Surface(
              shape = MaterialTheme.shapes.small,
              color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
            ) {
              Column(modifier = Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                auditReport.summaryLines.forEach { line ->
                  Text(line, style = MaterialTheme.typography.labelSmall)
                }
              }
            }
          }
        }
      }
    }

    item {
      Card(
        colors =
          CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f),
          ),
      ) {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Default.DeleteForever, contentDescription = null, tint = MaterialTheme.colorScheme.error)
            Text(
              text = "Factory Reset",
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.error,
            )
          }
          Text(
            text = "Wipe all school data, user accounts, email associations, photos, settings, reports, and OTP sessions, and recreate Classes 1–12 fresh.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onErrorContainer,
          )
          Button(
            onClick = { showFactoryResetFlow = true },
            enabled = !isBusy,
            colors =
              ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.error,
                contentColor = MaterialTheme.colorScheme.onError,
              ),
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("admin_settings_factory_reset_button"),
          ) {
            Icon(Icons.Default.Warning, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Factory Reset")
          }
        }
      }
    }
  }
}

@Composable
private fun FactoryResetFlowDialog(
  isBusy: Boolean,
  onDismiss: () -> Unit,
  onExecuteReset: (verifiedAccessCode: String) -> Unit,
) {
  var step by remember { mutableIntStateOf(1) }
  var confirmText by remember { mutableStateOf("") }
  var accessCode by remember { mutableStateOf("") }
  var showCode by remember { mutableStateOf(false) }
  var codeError by remember { mutableStateOf<String?>(null) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(Icons.Default.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.error)
        Text(
          text = "Factory Reset (Step $step of 4)",
          color = MaterialTheme.colorScheme.error,
          fontWeight = FontWeight.Bold,
        )
      }
    },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        when (step) {
          1 -> {
            Surface(
              shape = MaterialTheme.shapes.medium,
              color = MaterialTheme.colorScheme.errorContainer,
            ) {
              Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                  text = "CRITICAL WARNING",
                  style = MaterialTheme.typography.labelLarge,
                  fontWeight = FontWeight.Bold,
                  color = MaterialTheme.colorScheme.error,
                )
                Text(
                  text = "Factory Reset will permanently delete all attendance records, users, reports, settings, classes, photos, and OTP sessions.",
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onErrorContainer,
                  fontWeight = FontWeight.SemiBold,
                )
                Text(
                  text = "Fresh Classes 1–12 will be recreated, old Gmail associations forgotten, and the app will return to first-install state.",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onErrorContainer,
                )
              }
            }
          }
          2 -> {
            Text(
              text = "Type RESET exactly (all uppercase) to confirm permanent deletion:",
              style = MaterialTheme.typography.bodyMedium,
            )
            OutlinedTextField(
              value = confirmText,
              onValueChange = { confirmText = it },
              label = { Text("Type RESET") },
              singleLine = true,
              isError = confirmText.isNotEmpty() && !FactoryResetValidator.isResetKeywordValid(confirmText),
              supportingText = {
                if (confirmText.isNotEmpty() && !FactoryResetValidator.isResetKeywordValid(confirmText)) {
                  Text("Must match RESET exactly")
                }
              },
              modifier = Modifier.fillMaxWidth().testTag("factory_reset_keyword_input"),
            )
          }
          3 -> {
            Text(
              text = "Enter the Institute Admin Access Code to authorize Factory Reset:",
              style = MaterialTheme.typography.bodyMedium,
            )
            OutlinedTextField(
              value = accessCode,
              onValueChange = {
                accessCode = it
                codeError = null
              },
              label = { Text("Admin Access Code") },
              singleLine = true,
              isError = codeError != null,
              supportingText = codeError?.let { msg -> { Text(msg) } },
              visualTransformation = if (showCode) VisualTransformation.None else PasswordVisualTransformation(),
              trailingIcon = {
                IconButton(onClick = { showCode = !showCode }) {
                  Icon(
                    imageVector = if (showCode) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                    contentDescription = if (showCode) "Hide access code" else "Show access code",
                  )
                }
              },
              modifier = Modifier.fillMaxWidth().testTag("factory_reset_access_code_input"),
            )
          }
          else -> {
            Surface(
              shape = MaterialTheme.shapes.medium,
              color = MaterialTheme.colorScheme.errorContainer,
            ) {
              Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                  text = "Are you absolutely sure?",
                  style = MaterialTheme.typography.titleMedium,
                  fontWeight = FontWeight.Bold,
                  color = MaterialTheme.colorScheme.error,
                )
                Text(
                  text = "Tapping FACTORY RESET below will immediately wipe all institute data from Firestore, Firebase Storage, and local preferences, sign out all sessions, and restart as a new school.",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onErrorContainer,
                )
              }
            }
          }
        }
      }
    },
    confirmButton = {
      when (step) {
        1 -> {
          Button(
            onClick = { step = 2 },
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
            modifier = Modifier.testTag("factory_reset_step1_continue"),
          ) { Text("Continue") }
        }
        2 -> {
          Button(
            onClick = { step = 3 },
            enabled = FactoryResetValidator.isResetKeywordValid(confirmText),
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
            modifier = Modifier.testTag("factory_reset_step2_continue"),
          ) { Text("Continue") }
        }
        3 -> {
          Button(
            onClick = {
              if (AccessCodeSecurity.verifyAndHash(accessCode) != null) {
                codeError = null
                step = 4
              } else {
                codeError = "Invalid Admin Access Code."
              }
            },
            enabled = accessCode.isNotBlank(),
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
            modifier = Modifier.testTag("factory_reset_step3_verify"),
          ) { Text("Verify Access Code") }
        }
        else -> {
          Button(
            onClick = { onExecuteReset(accessCode) },
            enabled = !isBusy,
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
            modifier = Modifier.testTag("factory_reset_final_button"),
          ) {
            if (isBusy) {
              CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                color = MaterialTheme.colorScheme.onError,
                strokeWidth = 2.dp,
              )
              Spacer(Modifier.width(8.dp))
              Text("Resetting…")
            } else {
              Text("FACTORY RESET")
            }
          }
        }
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss, enabled = !isBusy) {
        Text("Cancel")
      }
    },
  )
}

