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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.AttendanceAnalytics
import com.example.model.AttendanceMode
import com.example.model.AttendanceRecord
import com.example.model.SchoolClass
import com.example.model.StudentProfile
import com.example.model.TeacherUser
import com.example.ui.components.AvatarView
import com.example.ui.components.FullPhotoPreviewDialog
import com.example.ui.components.LowAttendanceWarningBadge

@Composable
fun AdminClassesTab(
  classes: List<SchoolClass>,
  students: List<StudentProfile>,
  onOpenClass: (SchoolClass) -> Unit,
  onEdit: (SchoolClass) -> Unit,
  onDelete: (SchoolClass) -> Unit,
) {
  val countByClass = remember(students) { students.groupingBy { it.classId }.eachCount() }

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    item {
      Text(
        "All Classes (${classes.size})",
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
      )
      Text(
        "Tap any class (Class 1–12) to view its students, photos, leaderboard, and attendance records.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    items(classes, key = { it.id }) { sc ->
      val stuCount = countByClass[sc.id] ?: 0
      Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier =
          Modifier
            .fillMaxWidth()
            .clickable { onOpenClass(sc) }
            .testTag("admin_class_card_${sc.id}"),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(14.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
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
            Text(sc.displayTitle(), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Text(
              "${sc.tierEnum().label} • ${if (sc.modeEnum() == AttendanceMode.OTP) "Daily OTP" else "Manual Roll Call"} • $stuCount students",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          IconButton(onClick = { onEdit(sc) }, modifier = Modifier.testTag("edit_class_${sc.id}")) {
            Icon(Icons.Default.Edit, contentDescription = "Edit ${sc.displayTitle()}")
          }
          IconButton(onClick = { onDelete(sc) }, modifier = Modifier.testTag("delete_class_${sc.id}")) {
            Icon(Icons.Default.Delete, contentDescription = "Delete ${sc.displayTitle()}", tint = MaterialTheme.colorScheme.error)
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

@Composable
fun AdminStudentsTab(
  students: List<StudentProfile>,
  classes: List<SchoolClass>,
  records: List<AttendanceRecord>,
  onOpenStudent: (StudentProfile) -> Unit,
  onEdit: (StudentProfile) -> Unit,
  onDelete: (StudentProfile) -> Unit,
  onOverride: (StudentProfile) -> Unit,
) {
  var searchQuery by remember { mutableStateOf("") }
  var selectedClassFilter by remember { mutableStateOf<String?>(null) }
  var previewStudent by remember { mutableStateOf<StudentProfile?>(null) }

  previewStudent?.let { stu ->
    FullPhotoPreviewDialog(
      photoUrl = stu.photoUrl,
      gender = stu.genderEnum(),
      name = stu.fullName,
      subtitle = "${stu.className} Sec ${stu.section} • Roll ${stu.rollNumber}",
      onDismiss = { previewStudent = null },
    )
  }

  val groupedRecords = remember(records) { records.groupBy { it.studentId } }
  val filtered =
    remember(students, searchQuery, selectedClassFilter) {
      students.filter { stu ->
        val matchesClass = selectedClassFilter == null || stu.classId == selectedClassFilter
        val q = searchQuery.trim()
        val matchesSearch =
          q.isEmpty() ||
            stu.fullName.contains(q, ignoreCase = true) ||
            stu.rollNumber.contains(q, ignoreCase = true)
        matchesClass && matchesSearch
      }
    }

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    item {
      Text(
        "Manage Students (${filtered.size})",
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
      )
    }
    item {
      OutlinedTextField(
        value = searchQuery,
        onValueChange = { searchQuery = it },
        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
        label = { Text("Search name or roll number") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth().testTag("admin_search_student_input"),
      )
    }
    item {
      LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        item {
          FilterChip(
            selected = selectedClassFilter == null,
            onClick = { selectedClassFilter = null },
            label = { Text("All") },
          )
        }
        items(classes, key = { it.id }) { sc ->
          FilterChip(
            selected = selectedClassFilter == sc.id,
            onClick = { selectedClassFilter = sc.id },
            label = { Text(sc.displayTitle()) },
          )
        }
      }
    }
    items(filtered, key = { it.id }) { stu ->
      val summary = AttendanceAnalytics.summarize(groupedRecords[stu.id].orEmpty())
      Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier =
          Modifier
            .fillMaxWidth()
            .clickable { onOpenStudent(stu) }
            .testTag("admin_student_card_${stu.id}"),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(12.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Box(modifier = Modifier.clickable { previewStudent = stu }) {
            AvatarView(stu.photoUrl, stu.genderEnum(), stu.fullName, 44.dp)
          }
          Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(stu.fullName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text(
              "${stu.className} Sec ${stu.section} • Roll ${stu.rollNumber}" +
                if (summary.totalDays > 0) " • ${summary.percentage.toInt()}%" else "",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (summary.isLowAttendance) {
              LowAttendanceWarningBadge(percentage = summary.percentage)
            }
          }
          IconButton(onClick = { onOverride(stu) }, modifier = Modifier.testTag("admin_override_${stu.id}")) {
            Icon(Icons.Default.FactCheck, contentDescription = "Manual override for ${stu.fullName}", tint = MaterialTheme.colorScheme.primary)
          }
          IconButton(onClick = { onEdit(stu) }) {
            Icon(Icons.Default.Edit, contentDescription = "Edit ${stu.fullName}")
          }
          IconButton(onClick = { onDelete(stu) }) {
            Icon(Icons.Default.Delete, contentDescription = "Delete ${stu.fullName}", tint = MaterialTheme.colorScheme.error)
          }
        }
      }
    }
  }
}

@Composable
fun AdminTeachersTab(
  teachers: List<TeacherUser>,
  classes: List<SchoolClass>,
  isBusy: Boolean,
  onAssign: (TeacherUser) -> Unit,
  onUploadPhoto: (TeacherUser, Context, Uri) -> Unit,
  onDelete: (TeacherUser) -> Unit,
) {
  val context = LocalContext.current
  val classMap = remember(classes) { classes.associateBy { it.id } }
  var pendingPhotoTeacherId by rememberSaveable { mutableStateOf<String?>(null) }
  var previewTeacher by remember { mutableStateOf<TeacherUser?>(null) }

  val photoPicker =
    rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
      val target = teachers.firstOrNull { it.id == pendingPhotoTeacherId }
      pendingPhotoTeacherId = null
      if (uri != null && target != null) {
        onUploadPhoto(target, context, uri)
      }
    }

  previewTeacher?.let { t ->
    FullPhotoPreviewDialog(
      photoUrl = t.photoUrl,
      gender = t.genderEnum(),
      name = t.fullName,
      subtitle = t.subject?.let { "$it • ${t.email}" } ?: t.email,
      onDismiss = { previewTeacher = null },
    )
  }

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    item {
      Text(
        "Manage Teachers (${teachers.size})",
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
      )
    }
    items(teachers, key = { it.id }) { t ->
      val assignedNames =
        t.assignedClassIds.mapNotNull { classMap[it]?.displayTitle() }.ifEmpty { listOf("All Classes (Default)") }
      Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(12.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Box(modifier = Modifier.clickable { previewTeacher = t }) {
            AvatarView(t.photoUrl, t.genderEnum(), t.fullName, 44.dp)
          }
          Column(modifier = Modifier.weight(1f)) {
            Text(t.fullName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text(
              t.subject?.let { "$it • ${t.email}" } ?: t.email,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
              "Classes: ${assignedNames.joinToString(", ")}",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.primary,
            )
          }
          IconButton(
            onClick = {
              pendingPhotoTeacherId = t.id
              photoPicker.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
              )
            },
            enabled = !isBusy,
            modifier = Modifier.testTag("admin_upload_teacher_photo_${t.id}"),
          ) {
            Icon(
              imageVector = Icons.Default.PhotoCamera,
              contentDescription = "Upload photo for ${t.fullName}",
              tint = MaterialTheme.colorScheme.primary,
            )
          }
          IconButton(onClick = { onAssign(t) }) {
            Icon(Icons.Default.Edit, contentDescription = "Assign classes to ${t.fullName}")
          }
          IconButton(onClick = { onDelete(t) }) {
            Icon(Icons.Default.Delete, contentDescription = "Remove ${t.fullName}", tint = MaterialTheme.colorScheme.error)
          }
        }
      }
    }
  }
}
