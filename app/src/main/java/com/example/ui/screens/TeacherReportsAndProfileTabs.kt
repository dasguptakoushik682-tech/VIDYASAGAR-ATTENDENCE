package com.example.ui.screens

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import com.example.model.ReportPeriod
import com.example.model.SchoolClass
import com.example.model.StudentProfile
import com.example.model.TeacherUser
import com.example.model.ThemeMode
import com.example.ui.components.AttendancePercentageRing
import com.example.ui.components.AvatarView
import com.example.ui.components.ClassLeaderboardCard
import com.example.ui.components.ExportReportButtonsRow
import com.example.ui.components.FullPhotoPreviewDialog
import com.example.ui.components.LowAttendanceWarningBadge
import com.example.ui.components.ReportExportDialog
import com.example.ui.components.StatTile
import kotlinx.coroutines.launch

@Composable
fun TeacherReportsTab(
  classes: List<SchoolClass>,
  schoolClass: SchoolClass,
  students: List<StudentProfile>,
  records: List<AttendanceRecord>,
  teacherName: String,
  isBusy: Boolean,
  onSelectClass: (SchoolClass) -> Unit,
  onOpenStudent: (StudentProfile) -> Unit,
  onArchiveReport: (ReportPeriod, String, Int, Int, Float) -> Unit,
  onExportFeedback: (Boolean, String) -> Unit,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  var selectedPeriod by remember { mutableStateOf(ReportPeriod.DAILY) }
  var generatedReport by remember { mutableStateOf<GeneratedReportFile?>(null) }
  var isExporting by remember { mutableStateOf(false) }

  val todayKey = DateKeyUtils.todayKey()
  val monthKey = DateKeyUtils.currentMonthKey()
  val weekKeys = remember { DateKeyUtils.lastNDaysKeys(7) }

  val classStudents = remember(students, schoolClass.id) { students.filter { it.classId == schoolClass.id } }
  val classRecords = remember(records, schoolClass.id) { records.filter { it.classId == schoolClass.id } }

  val filteredRecords =
    when (selectedPeriod) {
      ReportPeriod.DAILY -> classRecords.filter { it.dateKey == todayKey }
      ReportPeriod.WEEKLY -> classRecords.filter { it.dateKey in weekKeys }
      else -> classRecords.filter { it.monthKey == monthKey }
    }
  val periodKey =
    when (selectedPeriod) {
      ReportPeriod.DAILY -> todayKey
      ReportPeriod.WEEKLY -> "WEEK_$todayKey"
      else -> monthKey
    }
  val summary = AttendanceAnalytics.summarize(filteredRecords)
  val grouped = remember(filteredRecords) { filteredRecords.groupBy { it.studentId } }
  val leaderboard =
    remember(classStudents, classRecords) {
      AttendanceAnalytics.buildClassLeaderboard(classStudents, classRecords, limit = 5)
    }

  ReportExportDialog(
    generated = generatedReport,
    onDismiss = { generatedReport = null },
    onStatusMessage = onExportFeedback,
  )

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    item {
      LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        items(classes, key = { it.id }) { sc ->
          FilterChip(
            selected = sc.id == schoolClass.id,
            onClick = { onSelectClass(sc) },
            label = { Text(sc.displayTitle()) },
          )
        }
      }
    }
    item {
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(ReportPeriod.DAILY, ReportPeriod.WEEKLY, ReportPeriod.MONTHLY).forEach { p ->
          FilterChip(
            selected = selectedPeriod == p,
            onClick = { selectedPeriod = p },
            label = { Text("${p.label} Report") },
            modifier = Modifier.testTag("teacher_report_${p.name.lowercase()}"),
          )
        }
      }
    }
    item {
      Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
          Text(
            text = "${schoolClass.displayTitle()} • ${selectedPeriod.label} Summary",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
          )
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            AttendancePercentageRing(summary.percentage, size = 72.dp)
            StatTile("Present", "${summary.presentDays}", MaterialTheme.colorScheme.tertiary, Modifier.weight(1f))
            StatTile("Absent", "${summary.absentDays}", MaterialTheme.colorScheme.error, Modifier.weight(1f))
          }
          OutlinedButton(
            onClick = {
              onArchiveReport(
                selectedPeriod,
                periodKey,
                summary.presentDays,
                summary.absentDays,
                summary.percentage,
              )
            },
            enabled = !isBusy,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("teacher_save_report_button"),
          ) {
            Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Save ${selectedPeriod.label} Report")
          }
          ExportReportButtonsRow(
            isBusy = isBusy || isExporting,
            onExportPdf = {
              scope.launch {
                isExporting = true
                val payload =
                  ReportExportPayload(
                    title = "${schoolClass.displayTitle()} • ${selectedPeriod.label} Report",
                    subtitle = schoolClass.tierEnum().label,
                    periodLabel = "${selectedPeriod.label} ($periodKey)",
                    generatedBy = teacherName,
                    students = classStudents,
                    records = filteredRecords,
                    fileSlug = "${schoolClass.id}_${selectedPeriod.name}",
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
                    title = "${schoolClass.displayTitle()} • ${selectedPeriod.label} Report",
                    subtitle = schoolClass.tierEnum().label,
                    periodLabel = "${selectedPeriod.label} ($periodKey)",
                    generatedBy = teacherName,
                    students = classStudents,
                    records = filteredRecords,
                    fileSlug = "${schoolClass.id}_${selectedPeriod.name}",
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

    // Class Leaderboard Card
    item {
      ClassLeaderboardCard(
        classTitle = schoolClass.displayTitle(),
        entries = leaderboard,
        onOpenStudent = onOpenStudent,
      )
    }

    item {
      Text(
        text = "Student Standing (${classStudents.size})",
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
      )
    }

    items(classStudents, key = { it.id }) { stu ->
      val s = AttendanceAnalytics.summarize(grouped[stu.id].orEmpty())
      Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth().clickable { onOpenStudent(stu) },
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(12.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          AvatarView(stu.photoUrl, stu.genderEnum(), stu.fullName, 40.dp)
          Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(stu.fullName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text(
              "Roll ${stu.rollNumber} • Present ${s.presentDays} • Absent ${s.absentDays}",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (s.isLowAttendance) {
              LowAttendanceWarningBadge(percentage = s.percentage)
            }
          }
          Text(
            text = "${s.percentage.toInt()}%",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color =
              if (!s.isLowAttendance) MaterialTheme.colorScheme.tertiary
              else MaterialTheme.colorScheme.error,
          )
        }
      }
    }
  }
}

@Composable
fun TeacherProfileTab(
  teacher: TeacherUser,
  classes: List<SchoolClass>,
  storageHealth: StorageHealthStatus,
  currentTheme: ThemeMode,
  isBusy: Boolean,
  onOpenTheme: () -> Unit,
  onUploadPhoto: (Context, Uri) -> Unit,
  onSignOut: () -> Unit,
) {
  val context = LocalContext.current
  val photoPicker =
    rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
      if (uri != null) onUploadPhoto(context, uri)
    }
  var showFullPhoto by remember { mutableStateOf(false) }

  if (showFullPhoto) {
    FullPhotoPreviewDialog(
      photoUrl = teacher.photoUrl,
      gender = teacher.genderEnum(),
      name = teacher.fullName,
      subtitle = teacher.subject?.let { "Teacher • $it" } ?: teacher.email,
      onDismiss = { showFullPhoto = false },
    )
  }

  val classMap = remember(classes) { classes.associateBy { it.id } }
  val assignedNames =
    teacher.assignedClassIds.mapNotNull { classMap[it]?.displayTitle() }.ifEmpty { listOf("All Classes (1–12)") }

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(16.dp),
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
                .testTag("teacher_self_full_photo_trigger"),
          ) {
            AvatarView(
              photoUrl = teacher.photoUrl,
              gender = teacher.genderEnum(),
              name = teacher.fullName,
              size = 96.dp,
            )
          }
          Text(
            text = teacher.fullName,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
          )
          Text(
            text = teacher.subject?.let { "$it • ${teacher.email}" } ?: teacher.email,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Text(
            text = "Assigned: ${assignedNames.joinToString(", ")}",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
          )
          OutlinedButton(
            onClick = {
              photoPicker.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
              )
            },
            enabled = !isBusy,
            modifier = Modifier.testTag("teacher_update_photo_button"),
          ) {
            Icon(Icons.Default.PhotoCamera, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(if (isBusy) "Uploading…" else "Upload Teacher Photo")
          }
        }
      }
    }

    item {
      Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(
              imageVector = Icons.Default.CloudDone,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.tertiary,
            )
            Text(
              text = "Firebase Storage & Avatars",
              style = MaterialTheme.typography.titleSmall,
              fontWeight = FontWeight.Bold,
            )
          }
          Surface(
            shape = MaterialTheme.shapes.small,
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
          ) {
            Column(
              modifier = Modifier.fillMaxWidth().padding(10.dp),
              verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
              Text(
                text = "Bucket: ${storageHealth.bucketName}",
                style = MaterialTheme.typography.labelSmall,
              )
              Text(
                text = "Teacher Path: avatars/teachers/${teacher.id}.jpg",
                style = MaterialTheme.typography.labelSmall,
              )
              Text(
                text = storageHealth.avatarFallbackMode,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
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
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("teacher_profile_sign_out_button"),
          ) {
            Text("Sign Out", color = MaterialTheme.colorScheme.error)
          }
        }
      }
    }
  }
}
