package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.model.AttendanceMode
import com.example.model.Gender
import com.example.model.SchoolClass
import com.example.model.StudentProfile
import com.example.model.TeacherUser

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ClassEditorDialog(
  initialClass: SchoolClass?,
  teachers: List<TeacherUser>,
  onDismiss: () -> Unit,
  onSave: (name: String, level: Int, section: String, assignedTeacherIds: List<String>) -> Unit,
) {
  var level by remember { mutableIntStateOf(initialClass?.level?.toInt() ?: 9) }
  var section by remember { mutableStateOf(initialClass?.section ?: "A") }
  var name by remember { mutableStateOf(initialClass?.name ?: "Class 9") }
  var selectedTeachers by remember {
    mutableStateOf(initialClass?.assignedTeacherIds?.toSet() ?: emptySet())
  }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(if (initialClass == null) "Create Class" else "Edit ${initialClass.displayTitle()}") },
    text = {
      Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        OutlinedTextField(
          value = name,
          onValueChange = { name = it },
          label = { Text("Class Name") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("class_name_input"),
        )
        Text("Grade Level (1–12)", style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          (1..12).forEach { lvl ->
            FilterChip(
              selected = level == lvl,
              onClick = {
                level = lvl
                if (initialClass == null) name = "Class $lvl"
              },
              label = { Text("$lvl") },
            )
          }
        }
        Text(
          text =
            if (AttendanceMode.fromLevel(level) == AttendanceMode.OTP)
              "Senior Tier (9–12): Daily OTP Attendance"
            else "Junior Tier (1–8): Manual Attendance",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.primary,
        )
        OutlinedTextField(
          value = section,
          onValueChange = { section = it.uppercase().take(4) },
          label = { Text("Section (e.g. A, B)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("class_section_input"),
        )
        if (teachers.isNotEmpty()) {
          Text("Assign Teachers", style = MaterialTheme.typography.labelLarge)
          FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            teachers.forEach { t ->
              val isSelected = t.id in selectedTeachers
              FilterChip(
                selected = isSelected,
                onClick = {
                  selectedTeachers =
                    if (isSelected) selectedTeachers - t.id else selectedTeachers + t.id
                },
                label = { Text(t.fullName) },
              )
            }
          }
        }
      }
    },
    confirmButton = {
      Button(
        onClick = { onSave(name, level, section, selectedTeachers.toList()) },
        enabled = name.trim().length >= 2 && section.trim().isNotEmpty(),
        modifier = Modifier.testTag("save_class_button"),
      ) { Text("Save") }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
  )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StudentEditorDialog(
  initialStudent: StudentProfile?,
  classes: List<SchoolClass>,
  defaultClass: SchoolClass? = null,
  juniorOnly: Boolean = false,
  onDismiss: () -> Unit,
  onSave: (fullName: String, rollNumber: String, schoolClass: SchoolClass, gender: Gender) -> Unit,
) {
  val selectableClasses =
    remember(classes, juniorOnly) {
      if (juniorOnly) classes.filter { it.level <= 8L } else classes
    }
  var fullName by remember { mutableStateOf(initialStudent?.fullName ?: "") }
  var rollNumber by remember { mutableStateOf(initialStudent?.rollNumber ?: "") }
  var gender by remember { mutableStateOf(initialStudent?.genderEnum() ?: Gender.MALE) }
  var selectedClass by remember {
    mutableStateOf(
      selectableClasses.firstOrNull { it.id == initialStudent?.classId }
        ?: defaultClass?.takeIf { !juniorOnly || it.level <= 8L }
        ?: selectableClasses.firstOrNull()
    )
  }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(if (initialStudent == null) "Add Student" else "Edit Student") },
    text = {
      Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        OutlinedTextField(
          value = fullName,
          onValueChange = { fullName = it },
          label = { Text("Full Name") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("admin_student_name_input"),
        )
        OutlinedTextField(
          value = rollNumber,
          onValueChange = { rollNumber = it },
          label = { Text("Roll Number") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("admin_student_roll_input"),
        )
        Text("Gender", style = MaterialTheme.typography.labelLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          Gender.entries.forEach { g ->
            FilterChip(
              selected = gender == g,
              onClick = { gender = g },
              label = { Text(g.label) },
            )
          }
        }
        Text(
          text = if (juniorOnly) "Junior Class (1–8)" else "Class",
          style = MaterialTheme.typography.labelLarge,
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          selectableClasses.forEach { sc ->
            FilterChip(
              selected = selectedClass?.id == sc.id,
              onClick = { selectedClass = sc },
              label = { Text(sc.displayTitle()) },
            )
          }
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          val cls = selectedClass
          if (cls != null) onSave(fullName, rollNumber, cls, gender)
        },
        enabled = fullName.trim().length >= 2 && rollNumber.trim().isNotEmpty() && selectedClass != null,
        modifier = Modifier.testTag("admin_save_student_button"),
      ) { Text("Save") }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
  )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TeacherEditorDialog(
  initialTeacher: TeacherUser?,
  classes: List<SchoolClass>,
  onDismiss: () -> Unit,
  onSaveNew: (fullName: String, email: String, subject: String, gender: Gender, classIds: List<String>) -> Unit,
  onUpdateAssignments: (teacherId: String, classIds: List<String>) -> Unit,
) {
  var fullName by remember { mutableStateOf(initialTeacher?.fullName ?: "") }
  var email by remember { mutableStateOf(initialTeacher?.email ?: "") }
  var subject by remember { mutableStateOf(initialTeacher?.subject ?: "") }
  var gender by remember { mutableStateOf(initialTeacher?.genderEnum() ?: Gender.MALE) }
  var assignedIds by remember {
    mutableStateOf(initialTeacher?.assignedClassIds?.toSet() ?: emptySet())
  }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Text(
        if (initialTeacher == null) "Add Teacher"
        else "Assign Classes • ${initialTeacher.fullName}"
      )
    },
    text = {
      Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        if (initialTeacher == null) {
          OutlinedTextField(
            value = fullName,
            onValueChange = { fullName = it },
            label = { Text("Full Name") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("admin_teacher_name_input"),
          )
          OutlinedTextField(
            value = email,
            onValueChange = { email = it },
            label = { Text("Google Email") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("admin_teacher_email_input"),
          )
          OutlinedTextField(
            value = subject,
            onValueChange = { subject = it },
            label = { Text("Subject (Optional)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Gender.entries.forEach { g ->
              FilterChip(
                selected = gender == g,
                onClick = { gender = g },
                label = { Text(g.label) },
              )
            }
          }
        }
        Text("Assigned Classes", style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          classes.forEach { sc ->
            val selected = sc.id in assignedIds
            FilterChip(
              selected = selected,
              onClick = {
                assignedIds = if (selected) assignedIds - sc.id else assignedIds + sc.id
              },
              label = { Text(sc.displayTitle()) },
            )
          }
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          if (initialTeacher == null) {
            onSaveNew(fullName, email, subject, gender, assignedIds.toList())
          } else {
            onUpdateAssignments(initialTeacher.id, assignedIds.toList())
          }
        },
        enabled =
          if (initialTeacher == null) fullName.trim().length >= 2 && email.trim().length >= 3
          else true,
        modifier = Modifier.testTag("admin_save_teacher_button"),
      ) { Text("Save") }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
  )
}
