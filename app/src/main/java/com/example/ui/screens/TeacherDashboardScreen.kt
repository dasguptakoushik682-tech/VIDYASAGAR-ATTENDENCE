package com.example.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Class
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.AttendanceAnalytics
import com.example.model.AttendanceMode
import com.example.model.AttendanceRecord
import com.example.model.AttendanceStatus
import com.example.model.SchoolClass
import com.example.model.StudentProfile
import com.example.model.ThemeMode
import com.example.model.UiState
import com.example.ui.components.AvatarView
import com.example.ui.components.FeedbackBanner
import com.example.ui.components.InstituteTopBar
import com.example.ui.components.LowAttendanceWarningBadge
import com.example.ui.components.ThemeSwitcherSheet
import com.example.viewmodel.TeacherViewModel

private enum class TeacherTab(val label: String) {
  CLASSES("Classes"),
  STUDENTS("Students"),
  REPORTS("Reports"),
  PROFILE("Profile"),
}

@Composable
fun TeacherDashboardScreen(
  viewModel: TeacherViewModel,
  currentTheme: ThemeMode,
  onSelectTheme: (ThemeMode) -> Unit,
  onProfilePhotoUpdated: () -> Unit = {},
  onSignOut: () -> Unit,
) {
  val teacher by viewModel.teacherState.collectAsStateWithLifecycle()
  val classesState by viewModel.allClassesState.collectAsStateWithLifecycle()
  val allStudentsState by viewModel.allStudentsState.collectAsStateWithLifecycle()
  val allRecordsState by viewModel.allRecordsState.collectAsStateWithLifecycle()
  val selectedClassId by viewModel.selectedClassId.collectAsStateWithLifecycle()
  val classStudentsState by viewModel.selectedClassStudents.collectAsStateWithLifecycle()
  val classRecordsState by viewModel.selectedClassRecords.collectAsStateWithLifecycle()
  val session by viewModel.selectedClassSession.collectAsStateWithLifecycle()
  val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
  val feedback by viewModel.feedback.collectAsStateWithLifecycle()

  var selectedTab by remember { mutableIntStateOf(0) }
  var showThemeSheet by remember { mutableStateOf(false) }

  // Drill-down navigation state: Classes -> ClassDetails -> StudentProfile
  var openedClassId by remember { mutableStateOf<String?>(null) }
  var openedStudentId by remember { mutableStateOf<String?>(null) }
  var editingJuniorStudent by remember { mutableStateOf<Pair<Boolean, StudentProfile?>?>(null) }

  val classes = (classesState as? UiState.Success)?.data.orEmpty()
  val allStudents = (allStudentsState as? UiState.Success)?.data.orEmpty()
  val allRecords = (allRecordsState as? UiState.Success)?.data.orEmpty()
  val classStudents = (classStudentsState as? UiState.Success)?.data.orEmpty()
  val classRecords = (classRecordsState as? UiState.Success)?.data.orEmpty()

  LaunchedEffect(classes) {
    if (selectedClassId == null && classes.isNotEmpty()) {
      viewModel.selectClass(classes.first().id)
    }
  }

  val openedClass = classes.firstOrNull { it.id == openedClassId }
  val activeReportClass = classes.firstOrNull { it.id == selectedClassId } ?: classes.firstOrNull()
  val openedStudent =
    (classStudents + allStudents).firstOrNull { it.id == openedStudentId }

  if (showThemeSheet) {
    ThemeSwitcherSheet(
      currentTheme = currentTheme,
      onSelectTheme = onSelectTheme,
      onDismiss = { showThemeSheet = false },
    )
  }

  editingJuniorStudent?.let { (_, stu) ->
    StudentEditorDialog(
      initialStudent = stu,
      classes = classes,
      defaultClass = openedClass,
      juniorOnly = true,
      onDismiss = { editingJuniorStudent = null },
      onSave = { fullName, rollNumber, targetClass, gender ->
        if (stu == null) {
          viewModel.createJuniorStudent(fullName, rollNumber, targetClass, gender)
        } else {
          viewModel.updateJuniorStudent(stu.id, fullName, rollNumber, targetClass, gender)
        }
        editingJuniorStudent = null
      },
    )
  }

  Scaffold(
    contentWindowInsets = WindowInsets.safeDrawing,
    topBar = {
      InstituteTopBar(
        title = teacher.fullName,
        subtitle = teacher.subject?.let { "Teacher • $it" } ?: "Faculty Portal",
        onOpenThemePicker = { showThemeSheet = true },
        onSignOut = onSignOut,
      )
    },
    bottomBar = {
      if (openedClass == null && openedStudent == null) {
        NavigationBar(windowInsets = WindowInsets.navigationBars) {
          val tabs =
            listOf(
              TeacherTab.CLASSES to Icons.Default.Class,
              TeacherTab.STUDENTS to Icons.Default.Groups,
              TeacherTab.REPORTS to Icons.Default.Assessment,
              TeacherTab.PROFILE to Icons.Default.Person,
            )
          tabs.forEachIndexed { idx, (tab, icon) ->
            NavigationBarItem(
              selected = selectedTab == idx,
              onClick = { selectedTab = idx },
              icon = { Icon(icon, contentDescription = tab.label) },
              label = { Text(tab.label) },
              modifier = Modifier.testTag("teacher_tab_${tab.name.lowercase()}"),
            )
          }
        }
      }
    },
  ) { padding ->
    Box(modifier = Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
      Column(modifier = Modifier.widthIn(max = 720.dp).fillMaxSize()) {
        FeedbackBanner(
          feedback = feedback,
          onDismiss = viewModel::clearFeedback,
          modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
        )

        if (openedStudent != null) {
          val studentClass =
            classes.firstOrNull { it.id == openedStudent.classId }
              ?: SchoolClass(
                id = openedStudent.classId,
                name = openedStudent.className,
                level = openedStudent.classLevel,
                section = openedStudent.section,
              )
          LaunchedEffect(openedStudent.classId) {
            if (selectedClassId != openedStudent.classId) {
              viewModel.selectClass(openedStudent.classId)
            }
          }
          val isJuniorStudent = openedStudent.classLevel <= 8L
          StudentProfileDetailScreen(
            student = openedStudent,
            allRecords = if (allRecords.isNotEmpty()) allRecords else classRecords,
            canManageStudent = isJuniorStudent,
            onBack = { openedStudentId = null },
            onMarkAttendance = { status, method, notes ->
              viewModel.markStudentAttendance(
                student = openedStudent,
                schoolClass = studentClass,
                status = status,
                method = method,
                notes = notes,
                showSuccessFeedback = true,
              )
            },
            onEditStudent =
              if (isJuniorStudent) {
                { editingJuniorStudent = false to openedStudent }
              } else null,
            onDeleteStudent =
              if (isJuniorStudent) {
                {
                  viewModel.deleteJuniorStudent(openedStudent)
                  openedStudentId = null
                }
              } else null,
            onUploadStudentPhoto =
              if (isJuniorStudent) {
                { ctx, uri -> viewModel.uploadJuniorStudentPhoto(ctx, openedStudent, uri) }
              } else null,
          )
        } else if (openedClass != null) {
          LaunchedEffect(openedClass.id) {
            if (selectedClassId != openedClass.id) {
              viewModel.selectClass(openedClass.id)
            }
          }
          ClassDetailsScreen(
            schoolClass = openedClass,
            allStudents = classStudents,
            allRecords = classRecords,
            todaySession = session,
            isAdmin = false,
            isBusy = isBusy,
            onBack = { openedClassId = null },
            onOpenStudentProfile = { stu -> openedStudentId = stu.id },
            onOpenDailyOtpSession = { viewModel.openDailySession(openedClass) },
            onCloseSessionAndAutoAbsent = { sess, stus, recs ->
              viewModel.closeSessionAndAutoAbsent(sess, stus, recs)
            },
            onMarkStudent = { stu, status, method, notes ->
              viewModel.markStudentAttendance(
                student = stu,
                schoolClass = openedClass,
                status = status,
                method = method,
                notes = notes,
              )
            },
            onAddStudent = { editingJuniorStudent = true to null },
            onEditStudent = { stu -> editingJuniorStudent = false to stu },
            onDeleteStudent = { stu -> viewModel.deleteJuniorStudent(stu) },
            generatedBy = teacher.fullName,
            onExportFeedback = viewModel::setFeedback,
          )
        } else {
          when (TeacherTab.entries[selectedTab]) {
            TeacherTab.CLASSES ->
              TeacherClassesTab(
                classesState = classesState,
                allStudents = allStudents,
                assignedClassIds = teacher.assignedClassIds.toSet(),
                onOpenClass = { sc ->
                  viewModel.selectClass(sc.id)
                  openedClassId = sc.id
                },
              )
            TeacherTab.STUDENTS ->
              TeacherAllStudentsTab(
                classes = classes,
                studentsState = allStudentsState,
                allRecords = allRecords,
                onOpenStudent = { stu ->
                  viewModel.selectClass(stu.classId)
                  openedStudentId = stu.id
                },
              )
            TeacherTab.REPORTS ->
              if (activeReportClass == null) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                  if (classesState is UiState.Loading) CircularProgressIndicator()
                  else Text("No classes available yet.")
                }
              } else {
                TeacherReportsTab(
                  classes = classes,
                  schoolClass = activeReportClass,
                  students = classStudents,
                  records = classRecords,
                  teacherName = teacher.fullName,
                  isBusy = isBusy,
                  onSelectClass = { sc -> viewModel.selectClass(sc.id) },
                  onOpenStudent = { stu -> openedStudentId = stu.id },
                  onArchiveReport = { period, periodKey, present, absent, pct ->
                    viewModel.saveReportSnapshot(
                      period = period,
                      periodKey = periodKey,
                      schoolClass = activeReportClass,
                      totalStudents = classStudents.size,
                      present = present,
                      absent = absent,
                      percentage = pct,
                    )
                  },
                  onExportFeedback = viewModel::setFeedback,
                )
              }
            TeacherTab.PROFILE ->
              TeacherProfileTab(
                teacher = teacher,
                classes = classes,
                storageHealth = viewModel.storageHealth(),
                currentTheme = currentTheme,
                isBusy = isBusy,
                onOpenTheme = { showThemeSheet = true },
                onUploadPhoto = { ctx, uri ->
                  viewModel.uploadTeacherPhoto(ctx, uri, onProfilePhotoUpdated)
                },
                onSignOut = onSignOut,
              )
          }
        }
      }
    }
  }
}

@Composable
private fun TeacherClassesTab(
  classesState: UiState<List<SchoolClass>>,
  allStudents: List<StudentProfile>,
  assignedClassIds: Set<String>,
  onOpenClass: (SchoolClass) -> Unit,
) {
  when (classesState) {
    UiState.Loading ->
      Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator()
      }
    is UiState.Error ->
      Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Text(classesState.message, color = MaterialTheme.colorScheme.error)
      }
    is UiState.Success -> {
      val classes = classesState.data
      val countByClass = remember(allStudents) { allStudents.groupingBy { it.classId }.eachCount() }

      LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        item {
          Text(
            text = "All Classes (${classes.size})",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
          )
          Text(
            text = "Select any class (Class 1–12) to view students, mark attendance, or manage Junior rosters.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        items(classes, key = { it.id }) { sc ->
          val stuCount = countByClass[sc.id] ?: 0
          val isAssigned = sc.id in assignedClassIds
          Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier =
              Modifier
                .fillMaxWidth()
                .clickable { onOpenClass(sc) }
                .testTag("teacher_class_card_${sc.id}"),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(14.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              Surface(
                shape = MaterialTheme.shapes.small,
                color =
                  if (sc.modeEnum() == AttendanceMode.OTP) MaterialTheme.colorScheme.primaryContainer
                  else MaterialTheme.colorScheme.secondaryContainer,
              ) {
                Text(
                  text = "${sc.level}",
                  style = MaterialTheme.typography.titleMedium,
                  fontWeight = FontWeight.Bold,
                  color =
                    if (sc.modeEnum() == AttendanceMode.OTP) MaterialTheme.colorScheme.onPrimaryContainer
                    else MaterialTheme.colorScheme.onSecondaryContainer,
                  modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                )
              }
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = sc.displayTitle(),
                  style = MaterialTheme.typography.titleSmall,
                  fontWeight = FontWeight.Bold,
                )
                Text(
                  text =
                    "${sc.tierEnum().label} • ${if (sc.modeEnum() == AttendanceMode.OTP) "Daily OTP" else "Manual Roll Call"} • $stuCount students" +
                      if (isAssigned) " • Assigned" else "",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              Icon(
                imageVector = Icons.Default.ChevronRight,
                contentDescription = "Open ${sc.displayTitle()}",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun TeacherAllStudentsTab(
  classes: List<SchoolClass>,
  studentsState: UiState<List<StudentProfile>>,
  allRecords: List<AttendanceRecord>,
  onOpenStudent: (StudentProfile) -> Unit,
) {
  when (studentsState) {
    UiState.Loading ->
      Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator()
      }
    is UiState.Error ->
      Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Text(studentsState.message, color = MaterialTheme.colorScheme.error)
      }
    is UiState.Success -> {
      val students = studentsState.data
      val recordsByStudent = remember(allRecords) { allRecords.groupBy { it.studentId } }
      var searchQuery by remember { mutableStateOf("") }
      var classFilterId by remember { mutableStateOf<String?>(null) }

      val filtered =
        remember(students, searchQuery, classFilterId) {
          val q = searchQuery.trim()
          students.filter { stu ->
            val matchClass = classFilterId == null || stu.classId == classFilterId
            val matchSearch =
              q.isEmpty() ||
                stu.fullName.contains(q, ignoreCase = true) ||
                stu.rollNumber.contains(q, ignoreCase = true)
            matchClass && matchSearch
          }
        }

      LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        item {
          Text(
            text = "Students Directory (${filtered.size})",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
          )
        }
        item {
          OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            label = { Text("Search student by name or roll number") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("teacher_search_student_input"),
          )
        }
        item {
          LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            item {
              FilterChip(
                selected = classFilterId == null,
                onClick = { classFilterId = null },
                label = { Text("All Classes") },
              )
            }
            items(classes, key = { it.id }) { sc ->
              FilterChip(
                selected = classFilterId == sc.id,
                onClick = { classFilterId = sc.id },
                label = { Text(sc.displayTitle()) },
              )
            }
          }
        }
        items(filtered, key = { it.id }) { stu ->
          val summary =
            AttendanceAnalytics.summarize(recordsByStudent[stu.id].orEmpty())
          Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier =
              Modifier
                .fillMaxWidth()
                .clickable { onOpenStudent(stu) }
                .testTag("teacher_student_card_${stu.id}"),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(12.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              AvatarView(stu.photoUrl, stu.genderEnum(), stu.fullName, 46.dp)
              Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(stu.fullName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(
                  "${stu.className} • Sec ${stu.section} • Roll ${stu.rollNumber}",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (summary.isLowAttendance) {
                  LowAttendanceWarningBadge(percentage = summary.percentage)
                }
              }
              if (summary.totalDays > 0) {
                Text(
                  text = "${summary.percentage.toInt()}%",
                  style = MaterialTheme.typography.titleSmall,
                  fontWeight = FontWeight.Bold,
                  color =
                    if (!summary.isLowAttendance) MaterialTheme.colorScheme.tertiary
                    else MaterialTheme.colorScheme.error,
                )
              }
              Icon(
                imageVector = Icons.Default.ChevronRight,
                contentDescription = "Open ${stu.fullName} profile",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
      }
    }
  }
}

@Composable
fun OverrideAttendanceDialog(
  student: StudentProfile,
  onDismiss: () -> Unit,
  onConfirm: (AttendanceStatus, String?) -> Unit,
) {
  var status by remember { mutableStateOf(AttendanceStatus.PRESENT) }
  var notes by remember { mutableStateOf("") }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Manual Override • ${student.fullName}") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
          text = "Correct today's attendance or mark Present if the student forgot their phone.",
          style = MaterialTheme.typography.bodySmall,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          AttendanceStatus.entries.forEach { st ->
            FilterChip(
              selected = status == st,
              onClick = { status = st },
              label = { Text(st.label) },
              modifier = Modifier.testTag("override_status_${st.name.lowercase()}"),
            )
          }
        }
        OutlinedTextField(
          value = notes,
          onValueChange = { notes = it },
          label = { Text("Reason / Note (Optional)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("override_notes_input"),
        )
      }
    },
    confirmButton = {
      Button(
        onClick = { onConfirm(status, notes.takeIf { it.isNotBlank() }) },
        modifier = Modifier.testTag("override_confirm_button"),
      ) { Text("Save Override") }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Cancel") }
    },
  )
}
