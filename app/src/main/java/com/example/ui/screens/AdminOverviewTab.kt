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
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import com.example.data.AttendanceAnalytics
import com.example.data.DateKeyUtils
import com.example.data.GeneratedReportFile
import com.example.data.ReportExportPayload
import com.example.data.ReportExporter
import com.example.data.StorageHealthStatus
import com.example.model.AttendanceRecord
import com.example.model.AttendanceStatus
import com.example.model.DatabaseAuditReport
import com.example.model.ReportPeriod
import com.example.model.SchoolClass
import com.example.model.StudentProfile
import com.example.model.TeacherUser
import com.example.ui.components.AttendancePercentageRing
import com.example.ui.components.AvatarView
import com.example.ui.components.ClassLeaderboardCard
import com.example.ui.components.ExportReportButtonsRow
import com.example.ui.components.LowAttendanceWarningBadge
import com.example.ui.components.ReportExportDialog
import com.example.ui.components.StatTile
import kotlinx.coroutines.launch

@Composable
fun AdminOverviewTab(
  adminName: String,
  classes: List<SchoolClass>,
  students: List<StudentProfile>,
  teachers: List<TeacherUser>,
  records: List<AttendanceRecord>,
  storageHealth: StorageHealthStatus,
  isBusy: Boolean,
  auditReport: DatabaseAuditReport?,
  onOpenClass: (SchoolClass) -> Unit,
  onOpenStudent: (StudentProfile) -> Unit,
  onSaveReport: (ReportPeriod, String, Int, Int, Float) -> Unit,
  onRunAudit: (purgeSampleAndTestData: Boolean) -> Unit,
  onExportFeedback: (Boolean, String) -> Unit,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()

  val todayKey = DateKeyUtils.todayKey()
  val monthKey = DateKeyUtils.currentMonthKey()
  val yearKey = DateKeyUtils.currentYearKey()
  val weekKeys = remember { DateKeyUtils.lastNDaysKeys(7) }

  val overallSummary = remember(records) { AttendanceAnalytics.summarize(records) }
  val todayRecords = remember(records, todayKey) { records.filter { it.dateKey == todayKey } }
  val todayPresent = todayRecords.count { it.statusEnum() == AttendanceStatus.PRESENT }
  val todayAbsent = todayRecords.count { it.statusEnum() == AttendanceStatus.ABSENT }
  val defaulters = remember(students, records) { AttendanceAnalytics.findDefaulters(students, records) }
  val classById = remember(classes) { classes.associateBy { it.id } }

  var selectedPeriod by remember { mutableStateOf(ReportPeriod.DAILY) }
  var selectedLeaderboardClassId by remember { mutableStateOf(classes.firstOrNull()?.id.orEmpty()) }
  var generatedReport by remember { mutableStateOf<GeneratedReportFile?>(null) }
  var isExporting by remember { mutableStateOf(false) }

  LaunchedEffect(classes) {
    if (classes.isNotEmpty() && classes.none { it.id == selectedLeaderboardClassId }) {
      selectedLeaderboardClassId = classes.first().id
    }
  }

  val periodRecords =
    when (selectedPeriod) {
      ReportPeriod.DAILY -> todayRecords
      ReportPeriod.WEEKLY -> records.filter { it.dateKey in weekKeys }
      ReportPeriod.MONTHLY -> records.filter { it.monthKey == monthKey }
      ReportPeriod.YEARLY, ReportPeriod.CLASS -> records.filter { it.yearKey == yearKey }
    }
  val periodSummary = AttendanceAnalytics.summarize(periodRecords)
  val classRows =
    remember(classes, students, periodRecords) {
      AttendanceAnalytics.buildClassRows(classes, students, periodRecords)
    }
  val periodKey =
    when (selectedPeriod) {
      ReportPeriod.DAILY -> todayKey
      ReportPeriod.WEEKLY -> "WEEK_$todayKey"
      ReportPeriod.MONTHLY -> monthKey
      ReportPeriod.YEARLY -> yearKey
      ReportPeriod.CLASS -> "CLASS_$monthKey"
    }

  val selectedLeaderboardClass = classes.firstOrNull { it.id == selectedLeaderboardClassId }
  val classLeaderboard =
    remember(selectedLeaderboardClass, students, records) {
      if (selectedLeaderboardClass == null) emptyList()
      else
        AttendanceAnalytics.buildClassLeaderboard(
          students = students.filter { it.classId == selectedLeaderboardClass.id },
          records = records.filter { it.classId == selectedLeaderboardClass.id },
          limit = 5,
        )
    }

  val studentUploadedCount = remember(students) { students.count { !it.photoUrl.isNullOrBlank() } }
  val teacherUploadedCount = remember(teachers) { teachers.count { !it.photoUrl.isNullOrBlank() } }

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
      Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(modifier = Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
          Text("Institution Analytics", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
          ) {
            AttendancePercentageRing(overallSummary.percentage, size = 84.dp)
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatTile("Present Today", "$todayPresent", MaterialTheme.colorScheme.tertiary, Modifier.weight(1f))
                StatTile("Absent Today", "$todayAbsent", MaterialTheme.colorScheme.error, Modifier.weight(1f))
              }
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatTile("Students", "${students.size}", MaterialTheme.colorScheme.primary, Modifier.weight(1f))
                StatTile("Defaulters", "${defaulters.size}", MaterialTheme.colorScheme.secondary, Modifier.weight(1f))
              }
            }
          }
        }
      }
    }

    item {
      Text("Reports & Export", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
      Spacer(Modifier.size(6.dp))
      LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(ReportPeriod.entries) { p ->
          FilterChip(
            selected = selectedPeriod == p,
            onClick = { selectedPeriod = p },
            label = { Text(p.label) },
            modifier = Modifier.testTag("admin_report_${p.name.lowercase()}"),
          )
        }
      }
    }

    item {
      Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              "${selectedPeriod.label} Report (${periodSummary.percentage.toInt()}%)",
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.Bold,
            )
            Text(
              "P: ${periodSummary.presentDays} • A: ${periodSummary.absentDays}",
              style = MaterialTheme.typography.labelLarge,
              color = MaterialTheme.colorScheme.primary,
            )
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
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("admin_save_report_button"),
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
                    title = "Institution ${selectedPeriod.label} Attendance Report",
                    subtitle = "All Classes (${classes.size} classes, ${students.size} students)",
                    periodLabel = "${selectedPeriod.label} ($periodKey)",
                    generatedBy = adminName,
                    students = students,
                    records = periodRecords,
                    classRows = classRows,
                    fileSlug = "institution_${selectedPeriod.name}",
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
                    title = "Institution ${selectedPeriod.label} Attendance Report",
                    subtitle = "All Classes (${classes.size} classes, ${students.size} students)",
                    periodLabel = "${selectedPeriod.label} ($periodKey)",
                    generatedBy = adminName,
                    students = students,
                    records = periodRecords,
                    classRows = classRows,
                    fileSlug = "institution_${selectedPeriod.name}",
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

    if (classes.isNotEmpty()) {
      item {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(classes, key = { it.id }) { sc ->
              FilterChip(
                selected = sc.id == selectedLeaderboardClassId,
                onClick = { selectedLeaderboardClassId = sc.id },
                label = { Text(sc.displayTitle()) },
                modifier = Modifier.testTag("admin_leaderboard_chip_${sc.id}"),
              )
            }
          }
          selectedLeaderboardClass?.let { cls ->
            ClassLeaderboardCard(
              classTitle = cls.displayTitle(),
              entries = classLeaderboard,
              onOpenStudent = onOpenStudent,
            )
          }
        }
      }
    }

    item {
      Text("Class-wise Breakdown", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    }
    items(classRows, key = { it.classId }) { row ->
      val schoolClass = classById[row.classId]
      val hasData = (row.presentCount + row.absentCount) > 0
      Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier =
          if (schoolClass != null) Modifier.fillMaxWidth().clickable { onOpenClass(schoolClass) }
          else Modifier.fillMaxWidth(),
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
            "${row.percentage.toInt()}%",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color =
              if (!hasData || row.percentage >= AttendanceAnalytics.LOW_ATTENDANCE_THRESHOLD) {
                MaterialTheme.colorScheme.tertiary
              } else {
                MaterialTheme.colorScheme.error
              },
          )
        }
      }
    }

    item {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Icon(Icons.Default.WarningAmber, contentDescription = null, tint = MaterialTheme.colorScheme.error)
        Text("Defaulter Students (< 75%)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
      }
    }
    if (defaulters.isEmpty()) {
      item {
        Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)) {
          Text(
            "No defaulter students below 75% attendance.",
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.fillMaxWidth().padding(16.dp),
          )
        }
      }
    } else {
      items(defaulters, key = { it.student.id }) { info ->
        Card(
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f)),
          modifier = Modifier.fillMaxWidth().clickable { onOpenStudent(info.student) },
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            AvatarView(info.student.photoUrl, info.student.genderEnum(), info.student.fullName, 44.dp)
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
              Text(info.student.fullName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
              Text(
                "${info.student.className} Sec ${info.student.section} • ${info.presentDays}/${info.totalDays} days",
                style = MaterialTheme.typography.bodySmall,
              )
              LowAttendanceWarningBadge(percentage = info.percentage)
            }
            Text(
              "${info.percentage.toInt()}%",
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.error,
            )
          }
        }
      }
    }

    item {
      var confirmPurge by remember { mutableStateOf(false) }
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
              modifier = Modifier.testTag("confirm_production_reset_button"),
            ) { Text("Run Production Reset") }
          },
          dismissButton = {
            TextButton(onClick = { confirmPurge = false }) { Text("Cancel") }
          },
        )
      }

      Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text(
            "Database Audit & Production Maintenance",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
          )
          Text(
            "Verify Classes 1–12, close expired OTP sessions with auto-absent, fix broken references, and clean duplicates.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Surface(
            shape = MaterialTheme.shapes.small,
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
            modifier = Modifier.fillMaxWidth().testTag("admin_storage_health_box"),
          ) {
            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                Icon(
                  imageVector = Icons.Default.CloudDone,
                  contentDescription = null,
                  tint =
                    if (storageHealth.bucketConfigured) MaterialTheme.colorScheme.tertiary
                    else MaterialTheme.colorScheme.error,
                  modifier = Modifier.size(16.dp),
                )
                Text(
                  text = "Firebase Storage & Avatar Check",
                  style = MaterialTheme.typography.labelMedium,
                  fontWeight = FontWeight.Bold,
                )
              }
              Text(
                text = "Bucket: ${storageHealth.bucketName}",
                style = MaterialTheme.typography.labelSmall,
              )
              Text(
                text = "Students: $studentUploadedCount uploaded • ${students.size - studentUploadedCount} auto Male/Female avatars (${storageHealth.studentUploadPathTemplate})",
                style = MaterialTheme.typography.labelSmall,
              )
              Text(
                text = "Teachers: $teacherUploadedCount uploaded • ${teachers.size - teacherUploadedCount} auto avatars (${storageHealth.teacherUploadPathTemplate})",
                style = MaterialTheme.typography.labelSmall,
              )
            }
          }
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
              onClick = { onRunAudit(false) },
              enabled = !isBusy,
              modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("admin_audit_repair_button"),
            ) { Text("Audit & Repair") }
            OutlinedButton(
              onClick = { confirmPurge = true },
              enabled = !isBusy,
              colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
              modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("admin_production_reset_button"),
            ) { Text("Production Reset") }
          }
          if (auditReport != null) {
            Surface(
              shape = MaterialTheme.shapes.small,
              color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
              modifier = Modifier.fillMaxWidth().testTag("admin_audit_report_box"),
            ) {
              Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                auditReport.summaryLines.forEach { line ->
                  Text(line, style = MaterialTheme.typography.labelSmall)
                }
              }
            }
          }
        }
      }
    }
  }
}
