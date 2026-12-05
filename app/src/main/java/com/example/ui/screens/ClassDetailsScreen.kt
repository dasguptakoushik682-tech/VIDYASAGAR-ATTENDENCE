package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.LockClock
import androidx.compose.material.icons.filled.Pin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import com.example.data.AttendanceAnalytics
import com.example.data.DateKeyUtils
import com.example.data.GeneratedReportFile
import com.example.data.ReportExportPayload
import com.example.data.ReportExporter
import com.example.model.AttendanceMethod
import com.example.model.AttendanceMode
import com.example.model.AttendanceRecord
import com.example.model.AttendanceSession
import com.example.model.AttendanceStatus
import com.example.model.SchoolClass
import com.example.model.SessionStatus
import com.example.model.StudentProfile
import com.example.ui.components.AvatarView
import com.example.ui.components.ClassLeaderboardCard
import com.example.ui.components.ExportReportButtonsRow
import com.example.ui.components.LowAttendanceWarningBadge
import com.example.ui.components.ReportExportDialog
import com.example.ui.components.StatTile
import com.example.ui.components.StatusPill
import com.example.ui.components.TodayStatusBadge
import com.example.ui.theme.JetBrainsMonoFontFamily
import kotlinx.coroutines.launch

@Composable
fun ClassDetailsScreen(
  schoolClass: SchoolClass,
  allStudents: List<StudentProfile>,
  allRecords: List<AttendanceRecord>,
  todaySession: AttendanceSession?,
  isAdmin: Boolean,
  isBusy: Boolean,
  onBack: () -> Unit,
  onOpenStudentProfile: (StudentProfile) -> Unit,
  onOpenDailyOtpSession: () -> Unit,
  onCloseSessionAndAutoAbsent: (AttendanceSession, List<StudentProfile>, List<AttendanceRecord>) -> Unit,
  onMarkStudent: (StudentProfile, AttendanceStatus, AttendanceMethod, String?) -> Unit,
  onAddStudent: () -> Unit,
  onEditStudent: (StudentProfile) -> Unit,
  onDeleteStudent: (StudentProfile) -> Unit,
  generatedBy: String = "Faculty",
  onExportFeedback: ((Boolean, String) -> Unit)? = null,
) {
  BackHandler(onBack = onBack)

  val context = LocalContext.current
  val scope = rememberCoroutineScope()

  // Strict class-level isolation: ONLY students & records belonging to this class
  val classStudents =
    remember(allStudents, schoolClass.id) {
      allStudents.filter { it.classId == schoolClass.id }.sortedBy { it.rollNumber }
    }
  val classRecords =
    remember(allRecords, schoolClass.id) {
      allRecords.filter { it.classId == schoolClass.id }.sortedByDescending { it.dateKey }
    }

  val todayKey = DateKeyUtils.todayKey()
  val todayRecords = remember(classRecords, todayKey) { classRecords.filter { it.dateKey == todayKey } }
  val todayRecordByStudent = remember(todayRecords) { todayRecords.associateBy { it.studentId } }
  val recordsByStudent = remember(classRecords) { classRecords.groupBy { it.studentId } }
  val studentById = remember(classStudents) { classStudents.associateBy { it.id } }
  val leaderboard =
    remember(classStudents, classRecords) {
      AttendanceAnalytics.buildClassLeaderboard(classStudents, classRecords, limit = 15)
    }
  val lowAttendanceCount =
    remember(classStudents, recordsByStudent) {
      classStudents.count { stu ->
        AttendanceAnalytics.summarize(recordsByStudent[stu.id].orEmpty()).isLowAttendance
      }
    }

  val isJunior = schoolClass.level <= 8L
  val canManageStudents = isAdmin || isJunior

  var subTab by remember { mutableIntStateOf(0) } // 0 = Students, 1 = Leaderboard, 2 = Records
  var searchQuery by remember { mutableStateOf("") }
  var overrideTarget by remember { mutableStateOf<StudentProfile?>(null) }
  var deleteTarget by remember { mutableStateOf<StudentProfile?>(null) }
  var recordsFilterTodayOnly by remember { mutableStateOf(false) }
  var generatedReport by remember { mutableStateOf<GeneratedReportFile?>(null) }
  var isExporting by remember { mutableStateOf(false) }

  ReportExportDialog(
    generated = generatedReport,
    onDismiss = { generatedReport = null },
    onStatusMessage = { ok, msg -> onExportFeedback?.invoke(ok, msg) },
  )

  val filteredStudents =
    remember(classStudents, searchQuery) {
      val q = searchQuery.trim()
      if (q.isEmpty()) classStudents
      else classStudents.filter {
        it.fullName.contains(q, ignoreCase = true) || it.rollNumber.contains(q, ignoreCase = true)
      }
    }

  val displayedRecords =
    remember(classRecords, todayRecords, recordsFilterTodayOnly) {
      if (recordsFilterTodayOnly) todayRecords else classRecords
    }

  overrideTarget?.let { target ->
    OverrideAttendanceDialog(
      student = target,
      onDismiss = { overrideTarget = null },
      onConfirm = { status, notes ->
        onMarkStudent(target, status, AttendanceMethod.OVERRIDE, notes)
        overrideTarget = null
      },
    )
  }

  deleteTarget?.let { target ->
    AlertDialog(
      onDismissRequest = { deleteTarget = null },
      title = { Text("Delete Student?") },
      text = { Text("Remove ${target.fullName} (Roll ${target.rollNumber}) from ${schoolClass.displayTitle()}?") },
      confirmButton = {
        Button(
          onClick = {
            onDeleteStudent(target)
            deleteTarget = null
          },
          colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
          modifier = Modifier.testTag("confirm_class_delete_student_button"),
        ) { Text("Delete") }
      },
      dismissButton = {
        TextButton(onClick = { deleteTarget = null }) { Text("Cancel") }
      },
    )
  }

  Column(modifier = Modifier.fillMaxSize()) {
    // Class Details Header Bar
    Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 2.dp) {
      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        IconButton(
          onClick = onBack,
          modifier = Modifier.testTag("class_details_back_button"),
        ) {
          Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to classes")
        }
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = schoolClass.displayTitle(),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
          )
          Text(
            text = "${schoolClass.tierEnum().label} • ${classStudents.size} Students",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        if (canManageStudents) {
          Button(
            onClick = onAddStudent,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            modifier = Modifier.heightIn(min = 44.dp).testTag("class_add_student_button"),
          ) {
            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(4.dp))
            Text("Add Student")
          }
        }
      }
    }

    LazyColumn(
      modifier = Modifier.fillMaxSize(),
      contentPadding = PaddingValues(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      // Attendance Mode Banner (Junior Manual vs Senior OTP)
      item {
        if (schoolClass.modeEnum() == AttendanceMode.OTP) {
          SeniorOtpCard(
            schoolClass = schoolClass,
            session = todaySession,
            todayKey = todayKey,
            isBusy = isBusy,
            presentCount = todayRecords.count { it.statusEnum() == AttendanceStatus.PRESENT },
            totalStudents = classStudents.size,
            onGenerateOtp = onOpenDailyOtpSession,
            onCloseAndAutoAbsent = {
              if (todaySession != null) {
                onCloseSessionAndAutoAbsent(todaySession, classStudents, todayRecords)
              }
            },
          )
        } else {
          JuniorRollCallCard(
            schoolClass = schoolClass,
            todayKey = todayKey,
            presentCount = todayRecords.count { it.statusEnum() == AttendanceStatus.PRESENT },
            absentCount = todayRecords.count { it.statusEnum() == AttendanceStatus.ABSENT },
            totalStudents = classStudents.size,
          )
        }
      }

      // Class Export Actions (PDF & Excel) + Low Attendance Alert Summary
      item {
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = "${schoolClass.displayTitle()} Reports",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
              )
              if (lowAttendanceCount > 0) {
                LowAttendanceWarningBadge(
                  modifier = Modifier.testTag("class_low_attendance_count_badge"),
                )
              }
            }
            if (lowAttendanceCount > 0) {
              Text(
                text = "⚠ Low Attendance: $lowAttendanceCount student(s) in ${schoolClass.displayTitle()} below 75%.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
              )
            }
            ExportReportButtonsRow(
              isBusy = isBusy || isExporting,
              onExportPdf = {
                scope.launch {
                  isExporting = true
                  val payload =
                    ReportExportPayload(
                      title = "${schoolClass.displayTitle()} Attendance Report",
                      subtitle = schoolClass.tierEnum().label,
                      periodLabel = "All Recorded Dates",
                      generatedBy = generatedBy,
                      students = classStudents,
                      records = classRecords,
                      fileSlug = schoolClass.id,
                    )
                  ReportExporter.exportPdf(context, payload).fold(
                    onSuccess = { generatedReport = it },
                    onFailure = { err ->
                      onExportFeedback?.invoke(false, err.localizedMessage ?: "PDF export failed")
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
                      title = "${schoolClass.displayTitle()} Attendance Report",
                      subtitle = schoolClass.tierEnum().label,
                      periodLabel = "All Recorded Dates",
                      generatedBy = generatedBy,
                      students = classStudents,
                      records = classRecords,
                      fileSlug = schoolClass.id,
                    )
                  ReportExporter.exportExcel(context, payload).fold(
                    onSuccess = { generatedReport = it },
                    onFailure = { err ->
                      onExportFeedback?.invoke(false, err.localizedMessage ?: "Excel export failed")
                    },
                  )
                  isExporting = false
                }
              },
            )
          }
        }
      }

      // Section Switcher: Students, Leaderboard, Records
      item {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          item {
            FilterChip(
              selected = subTab == 0,
              onClick = { subTab = 0 },
              label = { Text("Students (${classStudents.size})") },
              modifier = Modifier.testTag("class_details_students_tab"),
            )
          }
          item {
            FilterChip(
              selected = subTab == 1,
              onClick = { subTab = 1 },
              label = { Text("Leaderboard (${leaderboard.size})") },
              modifier = Modifier.testTag("class_details_leaderboard_tab"),
            )
          }
          item {
            FilterChip(
              selected = subTab == 2,
              onClick = { subTab = 2 },
              label = { Text("Records (${classRecords.size})") },
              modifier = Modifier.testTag("class_details_records_tab"),
            )
          }
        }
      }

      if (subTab == 0) {
        item {
          OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            label = { Text("Search ${schoolClass.name} students") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("class_details_search_input"),
          )
        }

        if (filteredStudents.isEmpty()) {
          item {
            Surface(
              shape = MaterialTheme.shapes.medium,
              color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
            ) {
              Text(
                text =
                  if (classStudents.isEmpty())
                    "No students enrolled in ${schoolClass.displayTitle()} yet."
                  else "No students in ${schoolClass.displayTitle()} match \"$searchQuery\".",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.fillMaxWidth().padding(20.dp),
              )
            }
          }
        } else {
          items(filteredStudents, key = { it.id }) { student ->
            val record = todayRecordByStudent[student.id]
            val status = record?.statusEnum()
            val overallSummary =
              AttendanceAnalytics.summarize(recordsByStudent[student.id].orEmpty())

            Card(
              colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
              modifier =
                Modifier
                  .fillMaxWidth()
                  .clickable { onOpenStudentProfile(student) }
                  .testTag("class_student_card_${student.id}"),
            ) {
              Column(
                modifier = Modifier.fillMaxWidth().padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                  AvatarView(
                    photoUrl = student.photoUrl,
                    gender = student.genderEnum(),
                    name = student.fullName,
                    size = 48.dp,
                  )
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                      Text(
                        text = student.fullName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                      )
                      Text(
                        text = "Roll ${student.rollNumber} • ${overallSummary.percentage.toInt()}% (${overallSummary.presentDays}/${overallSummary.totalDays})",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                      )
                      if (overallSummary.isLowAttendance) {
                        LowAttendanceWarningBadge(percentage = overallSummary.percentage)
                      }
                    }
                    TodayStatusBadge(todayStatus = status)
                    Icon(
                      imageVector = Icons.Default.ChevronRight,
                      contentDescription = "Open ${student.fullName} profile",
                      tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }

                // Action row: Manual Present/Absent for Junior, Override for Senior, Edit/Delete when permitted
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  if (isJunior) {
                    ManualPresenceButton(
                      isPresent = true,
                      selected = status == AttendanceStatus.PRESENT,
                      tag = "mark_present_${student.id}",
                      onClick = {
                        val method =
                          if (record == null) AttendanceMethod.MANUAL else AttendanceMethod.OVERRIDE
                        onMarkStudent(student, AttendanceStatus.PRESENT, method, null)
                      },
                      modifier = Modifier.weight(1f),
                    )
                    ManualPresenceButton(
                      isPresent = false,
                      selected = status == AttendanceStatus.ABSENT,
                      tag = "mark_absent_${student.id}",
                      onClick = {
                        val method =
                          if (record == null) AttendanceMethod.MANUAL else AttendanceMethod.OVERRIDE
                        onMarkStudent(student, AttendanceStatus.ABSENT, method, null)
                      },
                      modifier = Modifier.weight(1f),
                    )
                  } else {
                    OutlinedButton(
                      onClick = { overrideTarget = student },
                      modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("override_student_${student.id}"),
                    ) {
                      Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                      Spacer(Modifier.width(6.dp))
                      Text("Manual Override")
                    }
                  }

                  if (canManageStudents) {
                    IconButton(
                      onClick = { onEditStudent(student) },
                      modifier = Modifier.testTag("edit_student_${student.id}"),
                    ) {
                      Icon(Icons.Default.Edit, contentDescription = "Edit ${student.fullName}")
                    }
                    IconButton(
                      onClick = { deleteTarget = student },
                      modifier = Modifier.testTag("delete_student_${student.id}"),
                    ) {
                      Icon(
                        Icons.Default.Delete,
                        contentDescription = "Delete ${student.fullName}",
                        tint = MaterialTheme.colorScheme.error,
                      )
                    }
                  }
                }
              }
            }
          }
        }
      } else if (subTab == 1) {
        item {
          ClassLeaderboardCard(
            classTitle = schoolClass.displayTitle(),
            entries = leaderboard,
            onOpenStudent = onOpenStudentProfile,
          )
        }
      } else {
        item {
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
              selected = !recordsFilterTodayOnly,
              onClick = { recordsFilterTodayOnly = false },
              label = { Text("All Dates (${classRecords.size})") },
            )
            FilterChip(
              selected = recordsFilterTodayOnly,
              onClick = { recordsFilterTodayOnly = true },
              label = { Text("Today (${todayRecords.size})") },
            )
          }
        }

        if (displayedRecords.isEmpty()) {
          item {
            Surface(
              shape = MaterialTheme.shapes.medium,
              color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
            ) {
              Text(
                text = "No attendance records for ${schoolClass.displayTitle()} yet.",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.fillMaxWidth().padding(20.dp),
              )
            }
          }
        } else {
          items(displayedRecords, key = { it.id }) { rec ->
            val matchedStudent = studentById[rec.studentId]
            Card(
              colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
              modifier =
                if (matchedStudent != null) {
                  Modifier.fillMaxWidth().clickable { onOpenStudentProfile(matchedStudent) }
                } else {
                  Modifier.fillMaxWidth()
                },
            ) {
              Row(
                modifier = Modifier.fillMaxWidth().padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                if (matchedStudent != null) {
                  AvatarView(
                    photoUrl = matchedStudent.photoUrl,
                    gender = matchedStudent.genderEnum(),
                    name = matchedStudent.fullName,
                    size = 40.dp,
                  )
                }
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = "${rec.studentName} (Roll ${rec.rollNumber})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                  )
                  Text(
                    text = "${DateKeyUtils.formatDisplayDate(rec.dateKey)} • ${rec.methodEnum().label}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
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
private fun ManualPresenceButton(
  isPresent: Boolean,
  selected: Boolean,
  tag: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val activeBg =
    if (isPresent) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.error
  val activeFg =
    if (isPresent) MaterialTheme.colorScheme.onTertiary else MaterialTheme.colorScheme.onError
  Button(
    onClick = onClick,
    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
    modifier = modifier.heightIn(min = 48.dp).testTag(tag),
    colors =
      ButtonDefaults.buttonColors(
        containerColor = if (selected) activeBg else MaterialTheme.colorScheme.surfaceVariant,
        contentColor = if (selected) activeFg else MaterialTheme.colorScheme.onSurfaceVariant,
      ),
  ) {
    Icon(
      imageVector = if (isPresent) Icons.Default.Check else Icons.Default.Close,
      contentDescription = null,
      modifier = Modifier.size(16.dp),
    )
    Spacer(Modifier.width(4.dp))
    Text(if (isPresent) "Present" else "Absent", style = MaterialTheme.typography.labelMedium)
  }
}

@Composable
private fun SeniorOtpCard(
  schoolClass: SchoolClass,
  session: AttendanceSession?,
  todayKey: String,
  isBusy: Boolean,
  presentCount: Int,
  totalStudents: Int,
  onGenerateOtp: () -> Unit,
  onCloseAndAutoAbsent: () -> Unit,
) {
  Card(
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primary),
    shape = MaterialTheme.shapes.large,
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
            Icons.Default.Pin,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.secondaryContainer,
          )
          Spacer(Modifier.width(8.dp))
          Text(
            text = "${schoolClass.displayTitle()} • Senior OTP",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onPrimary,
            fontWeight = FontWeight.Bold,
          )
        }
        Surface(
          color = MaterialTheme.colorScheme.secondaryContainer,
          shape = MaterialTheme.shapes.small,
        ) {
          Text(
            text = session?.status ?: "NOT OPENED",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
          )
        }
      }

      if (session == null) {
        Text(
          text = "Generate today's unique 4-digit OTP (${DateKeyUtils.formatDisplayDate(todayKey)}) to write on the classroom board.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f),
        )
        Button(
          onClick = onGenerateOtp,
          enabled = !isBusy,
          colors =
            ButtonDefaults.buttonColors(
              containerColor = MaterialTheme.colorScheme.secondaryContainer,
              contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            ),
          modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("generate_otp_button"),
        ) {
          Text("Generate Daily 4-Digit OTP")
        }
      } else {
        Surface(
          color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.12f),
          shape = MaterialTheme.shapes.medium,
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
          ) {
            Text(
              text = "DAILY BOARD OTP",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.8f),
            )
            Text(
              text = session.otpCode.ifEmpty { "----" },
              fontFamily = JetBrainsMonoFontFamily,
              fontSize = 36.sp,
              fontWeight = FontWeight.Bold,
              letterSpacing = 8.sp,
              color = MaterialTheme.colorScheme.secondaryContainer,
              modifier = Modifier.testTag("generated_otp_code"),
            )
            Text(
              text = "$presentCount of $totalStudents students marked Present",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f),
            )
          }
        }
        if (session.statusEnum() == SessionStatus.OPEN) {
          OutlinedButton(
            onClick = onCloseAndAutoAbsent,
            enabled = !isBusy,
            colors =
              ButtonDefaults.outlinedButtonColors(
                contentColor = MaterialTheme.colorScheme.onPrimary,
              ),
            modifier =
              Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("close_session_auto_absent_button"),
          ) {
            Icon(Icons.Default.LockClock, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Close Session & Auto-Mark Absent")
          }
        } else {
          Text(
            text = "Session closed. Unmarked students were automatically marked Absent. Use Manual Override for corrections.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f),
          )
        }
      }
    }
  }
}

@Composable
private fun JuniorRollCallCard(
  schoolClass: SchoolClass,
  todayKey: String,
  presentCount: Int,
  absentCount: Int,
  totalStudents: Int,
) {
  Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Text(
        text = "${schoolClass.displayTitle()} • Junior Roll Call",
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
      )
      Text(
        text = "Date: ${DateKeyUtils.formatDisplayDate(todayKey)} • Tap Present or Absent to save instantly.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        StatTile("Total", "$totalStudents", MaterialTheme.colorScheme.primary, Modifier.weight(1f))
        StatTile("Present", "$presentCount", MaterialTheme.colorScheme.tertiary, Modifier.weight(1f))
        StatTile("Absent", "$absentCount", MaterialTheme.colorScheme.error, Modifier.weight(1f))
      }
    }
  }
}
