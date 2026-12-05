package com.example.ui.screens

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
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PersonAdd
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
import com.example.model.AdminUser
import com.example.model.Gender
import com.example.model.StudentProfile
import com.example.model.TeacherUser
import com.example.ui.components.AvatarView

@Composable
fun AdminRoleManagementTab(
  currentAdminId: String,
  admins: List<AdminUser>,
  teachers: List<TeacherUser>,
  students: List<StudentProfile>,
  isBusy: Boolean,
  onAddAdmin: (fullName: String, email: String) -> Unit,
  onRemoveAdmin: (AdminUser) -> Unit,
  onDemoteAdminToTeacher: (AdminUser, Gender, String?) -> Unit,
  onPromoteTeacherToAdmin: (TeacherUser) -> Unit,
  onRemoveTeacher: (TeacherUser) -> Unit,
  onPromoteStudentToTeacher: (StudentProfile, String?, String?) -> Unit,
) {
  var selectedSection by remember { mutableIntStateOf(0) } // 0 = Admins, 1 = Teachers, 2 = Students
  var searchQuery by remember { mutableStateOf("") }

  var showAddAdminDialog by remember { mutableStateOf(false) }
  var confirmRemoveAdmin by remember { mutableStateOf<AdminUser?>(null) }
  var confirmDemoteAdmin by remember { mutableStateOf<AdminUser?>(null) }
  var confirmPromoteTeacher by remember { mutableStateOf<TeacherUser?>(null) }
  var confirmRemoveTeacher by remember { mutableStateOf<TeacherUser?>(null) }
  var confirmPromoteStudent by remember { mutableStateOf<StudentProfile?>(null) }

  if (showAddAdminDialog) {
    AddAdminDialog(
      onDismiss = { showAddAdminDialog = false },
      onConfirm = { name, email ->
        onAddAdmin(name, email)
        showAddAdminDialog = false
      },
    )
  }

  confirmRemoveAdmin?.let { target ->
    AlertDialog(
      onDismissRequest = { confirmRemoveAdmin = null },
      title = { Text("Remove Admin?") },
      text = { Text("Revoke Admin privileges for ${target.fullName} (${target.email})?") },
      confirmButton = {
        Button(
          onClick = {
            onRemoveAdmin(target)
            confirmRemoveAdmin = null
          },
          colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
          modifier = Modifier.testTag("confirm_remove_admin_button"),
        ) { Text("Remove Admin") }
      },
      dismissButton = { TextButton(onClick = { confirmRemoveAdmin = null }) { Text("Cancel") } },
    )
  }

  confirmDemoteAdmin?.let { target ->
    DemoteAdminDialog(
      admin = target,
      onDismiss = { confirmDemoteAdmin = null },
      onConfirm = { gender, subject ->
        onDemoteAdminToTeacher(target, gender, subject)
        confirmDemoteAdmin = null
      },
    )
  }

  confirmPromoteTeacher?.let { teacher ->
    AlertDialog(
      onDismissRequest = { confirmPromoteTeacher = null },
      title = { Text("Promote Teacher to Admin?") },
      text = { Text("${teacher.fullName} (${teacher.email}) will gain full Admin access.") },
      confirmButton = {
        Button(
          onClick = {
            onPromoteTeacherToAdmin(teacher)
            confirmPromoteTeacher = null
          },
          modifier = Modifier.testTag("confirm_promote_teacher_button"),
        ) { Text("Promote to Admin") }
      },
      dismissButton = { TextButton(onClick = { confirmPromoteTeacher = null }) { Text("Cancel") } },
    )
  }

  confirmRemoveTeacher?.let { teacher ->
    AlertDialog(
      onDismissRequest = { confirmRemoveTeacher = null },
      title = { Text("Remove Teacher?") },
      text = { Text("Remove ${teacher.fullName} (${teacher.email}) from faculty?") },
      confirmButton = {
        Button(
          onClick = {
            onRemoveTeacher(teacher)
            confirmRemoveTeacher = null
          },
          colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
          modifier = Modifier.testTag("confirm_remove_teacher_button"),
        ) { Text("Remove Teacher") }
      },
      dismissButton = { TextButton(onClick = { confirmRemoveTeacher = null }) { Text("Cancel") } },
    )
  }

  confirmPromoteStudent?.let { stu ->
    PromoteStudentDialog(
      student = stu,
      onDismiss = { confirmPromoteStudent = null },
      onConfirm = { email, subject ->
        onPromoteStudentToTeacher(stu, email, subject)
        confirmPromoteStudent = null
      },
    )
  }

  val q = searchQuery.trim()
  val filteredAdmins =
    remember(admins, q) {
      if (q.isEmpty()) admins
      else admins.filter { it.fullName.contains(q, true) || it.email.contains(q, true) }
    }
  val filteredTeachers =
    remember(teachers, q) {
      if (q.isEmpty()) teachers
      else teachers.filter { it.fullName.contains(q, true) || it.email.contains(q, true) }
    }
  val filteredStudents =
    remember(students, q) {
      if (q.isEmpty()) students
      else students.filter {
        it.fullName.contains(q, true) ||
          (it.email?.contains(q, true) == true) ||
          it.className.contains(q, true) ||
          it.rollNumber.contains(q, true)
      }
    }

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    item {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "Role Management",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
          )
          Text(
            text = "Only Admins can manage roles, promotions, and access.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        Button(
          onClick = { showAddAdminDialog = true },
          enabled = !isBusy,
          modifier = Modifier.heightIn(min = 48.dp).testTag("add_admin_button"),
        ) {
          Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(6.dp))
          Text("Add Admin")
        }
      }
    }

    item {
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(
          selected = selectedSection == 0,
          onClick = { selectedSection = 0 },
          label = { Text("Admins (${admins.size})") },
          modifier = Modifier.testTag("roles_filter_admins"),
        )
        FilterChip(
          selected = selectedSection == 1,
          onClick = { selectedSection = 1 },
          label = { Text("Teachers (${teachers.size})") },
          modifier = Modifier.testTag("roles_filter_teachers"),
        )
        FilterChip(
          selected = selectedSection == 2,
          onClick = { selectedSection = 2 },
          label = { Text("Students (${students.size})") },
          modifier = Modifier.testTag("roles_filter_students"),
        )
      }
    }

    item {
      OutlinedTextField(
        value = searchQuery,
        onValueChange = { searchQuery = it },
        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
        label = { Text("Search by name, email, or class") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth().testTag("roles_search_input"),
      )
    }

    when (selectedSection) {
      0 -> {
        if (filteredAdmins.isEmpty()) {
          item { EmptyRoleMessage("No matching admins found.") }
        } else {
          items(filteredAdmins, key = { it.id }) { item ->
            val isSelf = item.id == currentAdminId
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
              Column(
                modifier = Modifier.fillMaxWidth().padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                  AvatarView(item.photoUrl, Gender.MALE, item.fullName, 46.dp)
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      text = if (isSelf) "${item.fullName} (You)" else item.fullName,
                      style = MaterialTheme.typography.titleSmall,
                      fontWeight = FontWeight.Bold,
                    )
                    Text(
                      text = item.email,
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                  Icon(
                    Icons.Default.AdminPanelSettings,
                    contentDescription = "Admin",
                    tint = MaterialTheme.colorScheme.primary,
                  )
                }
                if (!isSelf) {
                  Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                      onClick = { confirmDemoteAdmin = item },
                      enabled = !isBusy,
                      modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("demote_admin_${item.id}"),
                    ) {
                      Icon(Icons.Default.ArrowDownward, contentDescription = null, modifier = Modifier.size(16.dp))
                      Spacer(Modifier.width(4.dp))
                      Text("Change Role")
                    }
                    OutlinedButton(
                      onClick = { confirmRemoveAdmin = item },
                      enabled = !isBusy,
                      colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                      modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("remove_admin_${item.id}"),
                    ) {
                      Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                      Spacer(Modifier.width(4.dp))
                      Text("Remove Admin")
                    }
                  }
                }
              }
            }
          }
        }
      }
      1 -> {
        if (filteredTeachers.isEmpty()) {
          item { EmptyRoleMessage("No matching teachers found.") }
        } else {
          items(filteredTeachers, key = { it.id }) { t ->
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
              Column(
                modifier = Modifier.fillMaxWidth().padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                  AvatarView(t.photoUrl, t.genderEnum(), t.fullName, 46.dp)
                  Column(modifier = Modifier.weight(1f)) {
                    Text(t.fullName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(
                      text = t.email,
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (!t.subject.isNullOrBlank()) {
                      Text(
                        text = "Subject: ${t.subject}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                      )
                    }
                  }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                  Button(
                    onClick = { confirmPromoteTeacher = t },
                    enabled = !isBusy,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("promote_teacher_${t.id}"),
                  ) {
                    Icon(Icons.Default.ArrowUpward, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Promote To Admin")
                  }
                  IconButton(
                    onClick = { confirmRemoveTeacher = t },
                    enabled = !isBusy,
                    modifier = Modifier.testTag("remove_teacher_${t.id}"),
                  ) {
                    Icon(
                      Icons.Default.Delete,
                      contentDescription = "Remove ${t.fullName}",
                      tint = MaterialTheme.colorScheme.error,
                    )
                  }
                }
              }
            }
          }
        }
      }
      else -> {
        if (filteredStudents.isEmpty()) {
          item { EmptyRoleMessage("No matching students found.") }
        } else {
          items(filteredStudents, key = { it.id }) { stu ->
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
              Column(
                modifier = Modifier.fillMaxWidth().padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                  AvatarView(stu.photoUrl, stu.genderEnum(), stu.fullName, 46.dp)
                  Column(modifier = Modifier.weight(1f)) {
                    Text(stu.fullName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(
                      text = stu.email?.takeIf { it.isNotBlank() } ?: "Roll ${stu.rollNumber}",
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                      text = "${stu.className} • Section ${stu.section}",
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.primary,
                    )
                  }
                }
                OutlinedButton(
                  onClick = { confirmPromoteStudent = stu },
                  enabled = !isBusy,
                  modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("promote_student_${stu.id}"),
                ) {
                  Icon(Icons.Default.ArrowUpward, contentDescription = null, modifier = Modifier.size(16.dp))
                  Spacer(Modifier.width(6.dp))
                  Text("Promote To Teacher")
                }
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun EmptyRoleMessage(message: String) {
  Surface(
    shape = MaterialTheme.shapes.medium,
    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
  ) {
    Text(
      text = message,
      style = MaterialTheme.typography.bodyMedium,
      modifier = Modifier.fillMaxWidth().padding(20.dp),
    )
  }
}

@Composable
private fun AddAdminDialog(
  onDismiss: () -> Unit,
  onConfirm: (fullName: String, email: String) -> Unit,
) {
  var fullName by remember { mutableStateOf("") }
  var email by remember { mutableStateOf("") }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Add New Admin") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
          value = fullName,
          onValueChange = { fullName = it },
          label = { Text("Full Name") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("add_admin_name_input"),
        )
        OutlinedTextField(
          value = email,
          onValueChange = { email = it },
          label = { Text("Google Email") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("add_admin_email_input"),
        )
      }
    },
    confirmButton = {
      Button(
        onClick = { onConfirm(fullName, email) },
        enabled = fullName.trim().length >= 2 && email.trim().contains("@"),
        modifier = Modifier.testTag("confirm_add_admin_button"),
      ) { Text("Add Admin") }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
  )
}

@Composable
private fun DemoteAdminDialog(
  admin: AdminUser,
  onDismiss: () -> Unit,
  onConfirm: (Gender, String?) -> Unit,
) {
  var gender by remember { mutableStateOf(Gender.MALE) }
  var subject by remember { mutableStateOf("") }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Change Role to Teacher") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
          text = "Demote ${admin.fullName} (${admin.email}) from Admin to Teacher?",
          style = MaterialTheme.typography.bodySmall,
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
        OutlinedTextField(
          value = subject,
          onValueChange = { subject = it },
          label = { Text("Subject (Optional)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
      }
    },
    confirmButton = {
      Button(
        onClick = { onConfirm(gender, subject.takeIf { it.isNotBlank() }) },
        modifier = Modifier.testTag("confirm_demote_admin_button"),
      ) { Text("Demote to Teacher") }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
  )
}

@Composable
private fun PromoteStudentDialog(
  student: StudentProfile,
  onDismiss: () -> Unit,
  onConfirm: (email: String?, subject: String?) -> Unit,
) {
  var email by remember { mutableStateOf(student.email.orEmpty()) }
  var subject by remember { mutableStateOf("") }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Promote Student to Teacher") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
          text = "Promote ${student.fullName} (${student.className} Sec ${student.section}) to Teacher?",
          style = MaterialTheme.typography.bodySmall,
        )
        OutlinedTextField(
          value = email,
          onValueChange = { email = it },
          label = { Text("Teacher Email") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
          value = subject,
          onValueChange = { subject = it },
          label = { Text("Subject (Optional)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
      }
    },
    confirmButton = {
      Button(
        onClick = {
          onConfirm(email.takeIf { it.isNotBlank() }, subject.takeIf { it.isNotBlank() })
        },
        modifier = Modifier.testTag("confirm_promote_student_button"),
      ) { Text("Promote to Teacher") }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
  )
}
