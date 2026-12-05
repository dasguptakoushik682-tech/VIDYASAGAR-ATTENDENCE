package com.example.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Class
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.DateKeyUtils
import com.example.model.FactoryResetDiagnostics
import com.example.model.SchoolClass
import com.example.model.StudentProfile
import com.example.model.TeacherUser
import com.example.model.ThemeMode
import com.example.model.UiState
import com.example.ui.components.FeedbackBanner
import com.example.ui.components.InstituteTopBar
import com.example.ui.components.ThemeSwitcherSheet
import com.example.viewmodel.AdminViewModel

private enum class AdminTab(val label: String) {
  OVERVIEW("Dashboard"),
  CLASSES("Classes"),
  STUDENTS("Students"),
  TEACHERS("Teachers"),
  REPORTS("Reports"),
  SETTINGS("Settings"),
  ROLES("Role Management"),
}

@Composable
fun AdminDashboardScreen(
  viewModel: AdminViewModel,
  currentTheme: ThemeMode,
  onSelectTheme: (ThemeMode) -> Unit,
  onFactoryResetComplete: (FactoryResetDiagnostics) -> Unit = {},
  onSignOut: () -> Unit,
) {
  val adminsState by viewModel.adminsState.collectAsStateWithLifecycle()
  val classesState by viewModel.classesState.collectAsStateWithLifecycle()
  val studentsState by viewModel.studentsState.collectAsStateWithLifecycle()
  val teachersState by viewModel.teachersState.collectAsStateWithLifecycle()
  val recordsState by viewModel.recordsState.collectAsStateWithLifecycle()
  val sessionsState by viewModel.sessionsState.collectAsStateWithLifecycle()
  val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
  val feedback by viewModel.feedback.collectAsStateWithLifecycle()
  val auditReport by viewModel.auditReport.collectAsStateWithLifecycle()

  val admins = (adminsState as? UiState.Success)?.data.orEmpty()
  val classes = (classesState as? UiState.Success)?.data.orEmpty()
  val students = (studentsState as? UiState.Success)?.data.orEmpty()
  val teachers = (teachersState as? UiState.Success)?.data.orEmpty()
  val records = (recordsState as? UiState.Success)?.data.orEmpty()
  val sessions = (sessionsState as? UiState.Success)?.data.orEmpty()

  var selectedTab by remember { mutableIntStateOf(0) }
  var showThemeSheet by remember { mutableStateOf(false) }

  // Drill-down navigation state: Class Details & Student Profile
  var openedClassId by remember { mutableStateOf<String?>(null) }
  var openedStudentId by remember { mutableStateOf<String?>(null) }

  var editingClass by remember { mutableStateOf<Pair<Boolean, SchoolClass?>?>(null) }
  var editingStudent by remember { mutableStateOf<Pair<Boolean, StudentProfile?>?>(null) }
  var editingTeacher by remember { mutableStateOf<Pair<Boolean, TeacherUser?>?>(null) }
  var overrideTarget by remember { mutableStateOf<StudentProfile?>(null) }

  val openedClass = classes.firstOrNull { it.id == openedClassId }
  val openedStudent = students.firstOrNull { it.id == openedStudentId }

  if (showThemeSheet) {
    ThemeSwitcherSheet(
      currentTheme = currentTheme,
      onSelectTheme = onSelectTheme,
      onDismiss = { showThemeSheet = false },
    )
  }

  editingClass?.let { (_, cls) ->
    ClassEditorDialog(
      initialClass = cls,
      teachers = teachers,
      onDismiss = { editingClass = null },
      onSave = { name, level, section, teacherIds ->
        if (cls == null) viewModel.createClass(name, level, section, teacherIds)
        else viewModel.updateClass(cls.id, name, level, section, teacherIds)
        editingClass = null
      },
    )
  }

  editingStudent?.let { (_, stu) ->
    StudentEditorDialog(
      initialStudent = stu,
      classes = classes,
      defaultClass = openedClass,
      juniorOnly = false,
      onDismiss = { editingStudent = null },
      onSave = { name, roll, cls, gender ->
        if (stu == null) viewModel.createStudent(name, roll, cls, gender)
        else viewModel.updateStudent(stu.id, name, roll, cls, gender)
        editingStudent = null
      },
    )
  }

  editingTeacher?.let { (_, t) ->
    TeacherEditorDialog(
      initialTeacher = t,
      classes = classes,
      onDismiss = { editingTeacher = null },
      onSaveNew = { name, email, subject, gender, classIds ->
        viewModel.createTeacher(name, email, subject, gender, classIds)
        editingTeacher = null
      },
      onUpdateAssignments = { tid, classIds ->
        viewModel.assignTeacherClasses(tid, classIds)
        editingTeacher = null
      },
    )
  }

  overrideTarget?.let { stu ->
    OverrideAttendanceDialog(
      student = stu,
      onDismiss = { overrideTarget = null },
      onConfirm = { status, notes ->
        viewModel.overrideStudentAttendance(student = stu, status = status, notes = notes)
        overrideTarget = null
      },
    )
  }

  Scaffold(
    contentWindowInsets = WindowInsets.safeDrawing,
    topBar = {
      InstituteTopBar(
        title = "Admin Command Center",
        subtitle = "${viewModel.admin.fullName} • Vidyasagar Institute",
        onOpenThemePicker = { showThemeSheet = true },
        onSignOut = onSignOut,
      )
    },
    floatingActionButton = {
      if (openedClass == null && openedStudent == null) {
        when (AdminTab.entries[selectedTab]) {
          AdminTab.CLASSES ->
            FloatingActionButton(
              onClick = { editingClass = true to null },
              modifier = Modifier.testTag("admin_add_class_fab"),
            ) { Icon(Icons.Default.Add, contentDescription = "Create class") }
          AdminTab.STUDENTS ->
            FloatingActionButton(
              onClick = { editingStudent = true to null },
              modifier = Modifier.testTag("admin_add_student_fab"),
            ) { Icon(Icons.Default.Add, contentDescription = "Add student") }
          AdminTab.TEACHERS ->
            FloatingActionButton(
              onClick = { editingTeacher = true to null },
              modifier = Modifier.testTag("admin_add_teacher_fab"),
            ) { Icon(Icons.Default.Add, contentDescription = "Add teacher") }
          AdminTab.OVERVIEW, AdminTab.REPORTS, AdminTab.SETTINGS, AdminTab.ROLES -> Unit
        }
      }
    },
    bottomBar = {
      if (openedClass == null && openedStudent == null) {
        NavigationBar(windowInsets = WindowInsets.navigationBars) {
          val primaryTabs =
            listOf(
              AdminTab.OVERVIEW to Icons.Default.Analytics,
              AdminTab.CLASSES to Icons.Default.Class,
              AdminTab.STUDENTS to Icons.Default.Groups,
              AdminTab.TEACHERS to Icons.Default.Badge,
              AdminTab.ROLES to Icons.Default.AdminPanelSettings,
            )
          primaryTabs.forEach { (tab, icon) ->
            val tabIdx = AdminTab.entries.indexOf(tab)
            val shortLabel = if (tab == AdminTab.ROLES) "Roles" else tab.label
            NavigationBarItem(
              selected = selectedTab == tabIdx,
              onClick = { selectedTab = tabIdx },
              icon = { Icon(icon, contentDescription = tab.label) },
              label = { Text(shortLabel) },
              modifier = Modifier.testTag("admin_tab_${tab.name.lowercase()}"),
            )
          }
        }
      }
    },
  ) { padding ->
    Box(modifier = Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
      Column(modifier = Modifier.widthIn(max = 760.dp).fillMaxSize()) {
        if (openedClass == null && openedStudent == null) {
          LazyRow(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp),
          ) {
            items(AdminTab.entries) { tab ->
              val tabIdx = AdminTab.entries.indexOf(tab)
              val chipIcon =
                when (tab) {
                  AdminTab.OVERVIEW -> Icons.Default.Analytics
                  AdminTab.CLASSES -> Icons.Default.Class
                  AdminTab.STUDENTS -> Icons.Default.Groups
                  AdminTab.TEACHERS -> Icons.Default.Badge
                  AdminTab.REPORTS -> Icons.Default.Assessment
                  AdminTab.SETTINGS -> Icons.Default.Settings
                  AdminTab.ROLES -> Icons.Default.AdminPanelSettings
                }
              FilterChip(
                selected = selectedTab == tabIdx,
                onClick = { selectedTab = tabIdx },
                leadingIcon = {
                  Icon(
                    imageVector = chipIcon,
                    contentDescription = null,
                  )
                },
                label = { Text(tab.label) },
                modifier = Modifier.testTag("admin_section_chip_${tab.name.lowercase()}"),
              )
            }
          }
        }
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
          StudentProfileDetailScreen(
            student = openedStudent,
            allRecords = records,
            canManageStudent = true,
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
            onEditStudent = { editingStudent = false to openedStudent },
            onDeleteStudent = {
              viewModel.deleteStudent(openedStudent.id)
              openedStudentId = null
            },
            onUploadStudentPhoto = { ctx, uri ->
              viewModel.uploadStudentPhoto(ctx, openedStudent, uri)
            },
          )
        } else if (openedClass != null) {
          val todayKey = DateKeyUtils.todayKey()
          val todaySession =
            sessions.firstOrNull { it.classId == openedClass.id && it.dateKey == todayKey }
          ClassDetailsScreen(
            schoolClass = openedClass,
            allStudents = students,
            allRecords = records,
            todaySession = todaySession,
            isAdmin = true,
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
            onAddStudent = { editingStudent = true to null },
            onEditStudent = { stu -> editingStudent = false to stu },
            onDeleteStudent = { stu -> viewModel.deleteStudent(stu.id) },
            generatedBy = viewModel.admin.fullName,
            onExportFeedback = viewModel::setFeedback,
          )
        } else {
          when (AdminTab.entries[selectedTab]) {
            AdminTab.OVERVIEW ->
              AdminOverviewTab(
                adminName = viewModel.admin.fullName,
                classes = classes,
                students = students,
                teachers = teachers,
                records = records,
                storageHealth = viewModel.storageHealth(),
                isBusy = isBusy,
                auditReport = auditReport,
                onOpenClass = { sc -> openedClassId = sc.id },
                onOpenStudent = { stu -> openedStudentId = stu.id },
                onSaveReport = { period, periodKey, present, absent, pct ->
                  viewModel.saveReportSnapshot(
                    period = period,
                    periodKey = periodKey,
                    classId = "ALL",
                    className = "All Classes",
                    totalStudents = students.size,
                    presentCount = present,
                    absentCount = absent,
                    percentage = pct,
                  )
                },
                onRunAudit = { purge -> viewModel.runDatabaseAudit(purge) },
                onExportFeedback = viewModel::setFeedback,
              )
            AdminTab.CLASSES ->
              AdminClassesTab(
                classes = classes,
                students = students,
                onOpenClass = { sc -> openedClassId = sc.id },
                onEdit = { editingClass = false to it },
                onDelete = { viewModel.deleteClass(it.id) },
              )
            AdminTab.STUDENTS ->
              AdminStudentsTab(
                students = students,
                classes = classes,
                records = records,
                onOpenStudent = { stu -> openedStudentId = stu.id },
                onEdit = { editingStudent = false to it },
                onDelete = { viewModel.deleteStudent(it.id) },
                onOverride = { overrideTarget = it },
              )
            AdminTab.TEACHERS ->
              AdminTeachersTab(
                teachers = teachers,
                classes = classes,
                isBusy = isBusy,
                onAssign = { editingTeacher = false to it },
                onUploadPhoto = { teacher, ctx, uri ->
                  viewModel.uploadTeacherPhoto(ctx, teacher, uri)
                },
                onDelete = { viewModel.deleteTeacher(it.id) },
              )
            AdminTab.REPORTS ->
              AdminReportsTab(
                adminName = viewModel.admin.fullName,
                classes = classes,
                students = students,
                records = records,
                isBusy = isBusy,
                onOpenClass = { sc -> openedClassId = sc.id },
                onOpenStudent = { stu -> openedStudentId = stu.id },
                onSaveReport = { period, periodKey, present, absent, pct ->
                  viewModel.saveReportSnapshot(
                    period = period,
                    periodKey = periodKey,
                    classId = "ALL",
                    className = "All Classes",
                    totalStudents = students.size,
                    presentCount = present,
                    absentCount = absent,
                    percentage = pct,
                  )
                },
                onExportFeedback = viewModel::setFeedback,
              )
            AdminTab.SETTINGS ->
              AdminSettingsTab(
                admin = viewModel.admin,
                students = students,
                teachers = teachers,
                storageHealth = viewModel.storageHealth(),
                currentTheme = currentTheme,
                isBusy = isBusy,
                auditReport = auditReport,
                onOpenThemePicker = { showThemeSheet = true },
                onRunAudit = { purge -> viewModel.runDatabaseAudit(purge) },
                onPerformFactoryReset = { accessCode ->
                  viewModel.performFactoryReset(accessCode, onFactoryResetComplete)
                },
                onSignOut = onSignOut,
              )
            AdminTab.ROLES ->
              AdminRoleManagementTab(
                currentAdminId = viewModel.admin.id,
                admins = admins,
                teachers = teachers,
                students = students,
                isBusy = isBusy,
                onAddAdmin = { name, email -> viewModel.addAdmin(name, email) },
                onRemoveAdmin = { target -> viewModel.removeAdmin(target) },
                onDemoteAdminToTeacher = { target, gender, subject ->
                  viewModel.demoteAdminToTeacher(target, gender, subject)
                },
                onPromoteTeacherToAdmin = { teacher -> viewModel.promoteTeacherToAdmin(teacher) },
                onRemoveTeacher = { teacher -> viewModel.deleteTeacher(teacher.id) },
                onPromoteStudentToTeacher = { stu, email, subject ->
                  viewModel.promoteStudentToTeacher(stu, email, subject)
                },
              )
          }
        }
      }
    }
  }
}
