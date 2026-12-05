package com.example.ui.screens

import android.content.Context
import android.net.Uri
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Today
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.AttendanceAnalytics
import com.example.data.DateKeyUtils
import com.example.model.AttendanceMethod
import com.example.model.AttendanceRecord
import com.example.model.AttendanceStatus
import com.example.model.StudentProfile
import com.example.ui.components.AttendanceCalendarCard
import com.example.ui.components.AttendancePercentageRing
import com.example.ui.components.AvatarView
import com.example.ui.components.FullPhotoPreviewDialog
import com.example.ui.components.LowAttendanceWarningBanner
import com.example.ui.components.StatTile
import com.example.ui.components.StatusPill
import com.example.ui.components.TodayStatusBadge

@Composable
fun StudentProfileDetailScreen(
  student: StudentProfile,
  allRecords: List<AttendanceRecord>,
  canManageStudent: Boolean,
  onBack: () -> Unit,
  onMarkAttendance: (AttendanceStatus, AttendanceMethod, String?) -> Unit,
  onEditStudent: (() -> Unit)? = null,
  onDeleteStudent: (() -> Unit)? = null,
  onUploadStudentPhoto: ((Context, Uri) -> Unit)? = null,
) {
  BackHandler(onBack = onBack)

  val context = LocalContext.current
  val todayKey = DateKeyUtils.todayKey()
  val monthKey = DateKeyUtils.currentMonthKey()
  val studentRecords =
    remember(allRecords, student.id) {
      allRecords.filter { it.studentId == student.id }.sortedByDescending { it.dateKey }
    }
  val todayRecord = remember(studentRecords, todayKey) {
    studentRecords.firstOrNull { it.dateKey == todayKey }
  }
  val summary = remember(studentRecords) { AttendanceAnalytics.summarize(studentRecords) }
  val recordByDate = remember(studentRecords) { studentRecords.associateBy { it.dateKey } }

  var showOverrideDialog by remember { mutableStateOf(false) }
  var showDeleteConfirm by remember { mutableStateOf(false) }
  var showFullPhoto by remember { mutableStateOf(false) }

  val photoPicker =
    rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
      if (uri != null) onUploadStudentPhoto?.invoke(context, uri)
    }

  if (showFullPhoto) {
    FullPhotoPreviewDialog(
      photoUrl = student.photoUrl,
      gender = student.genderEnum(),
      name = student.fullName,
      subtitle = "${student.className} • Section ${student.section} • Roll ${student.rollNumber}",
      onDismiss = { showFullPhoto = false },
    )
  }

  if (showOverrideDialog) {
    OverrideAttendanceDialog(
      student = student,
      onDismiss = { showOverrideDialog = false },
      onConfirm = { status, notes ->
        onMarkAttendance(status, AttendanceMethod.OVERRIDE, notes)
        showOverrideDialog = false
      },
    )
  }

  if (showDeleteConfirm) {
    AlertDialog(
      onDismissRequest = { showDeleteConfirm = false },
      title = { Text("Delete Student?") },
      text = {
        Text(
          "Remove ${student.fullName} (Roll ${student.rollNumber}) from ${student.className} • Section ${student.section}?"
        )
      },
      confirmButton = {
        Button(
          onClick = {
            showDeleteConfirm = false
            onDeleteStudent?.invoke()
          },
          colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
          modifier = Modifier.testTag("confirm_delete_student_button"),
        ) {
          Text("Delete")
        }
      },
      dismissButton = {
        TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") }
      },
    )
  }

  Column(modifier = Modifier.fillMaxSize()) {
    // Sub-screen navigation header
    Surface(
      color = MaterialTheme.colorScheme.surface,
      tonalElevation = 2.dp,
    ) {
      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        IconButton(
          onClick = onBack,
          modifier = Modifier.testTag("student_profile_back_button"),
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
            contentDescription = "Back",
          )
        }
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "Student Profile",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
          )
          Text(
            text = "${student.className} • Section ${student.section}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        if (canManageStudent && onUploadStudentPhoto != null) {
          IconButton(
            onClick = {
              photoPicker.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
              )
            },
            modifier = Modifier.testTag("profile_upload_photo_button"),
          ) {
            Icon(Icons.Default.PhotoCamera, contentDescription = "Upload photo for ${student.fullName}")
          }
        }
        if (canManageStudent && onEditStudent != null) {
          IconButton(
            onClick = onEditStudent,
            modifier = Modifier.testTag("profile_edit_student_button"),
          ) {
            Icon(Icons.Default.Edit, contentDescription = "Edit ${student.fullName}")
          }
        }
        if (canManageStudent && onDeleteStudent != null) {
          IconButton(
            onClick = { showDeleteConfirm = true },
            modifier = Modifier.testTag("profile_delete_student_button"),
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

    LazyColumn(
      modifier = Modifier.fillMaxSize(),
      contentPadding = PaddingValues(16.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      // Identity Banner with Full Photo tap-to-zoom & Today Status
      item {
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
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
              Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.clickable { showFullPhoto = true }.testTag("profile_full_photo_trigger"),
              ) {
                AvatarView(
                  photoUrl = student.photoUrl,
                  gender = student.genderEnum(),
                  name = student.fullName,
                  size = 84.dp,
                )
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                  Icon(
                    imageVector = Icons.Default.ZoomIn,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.size(14.dp),
                  )
                  Text(
                    text = "Full Photo",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondaryContainer,
                  )
                }
              }
              Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                  text = student.fullName,
                  style = MaterialTheme.typography.titleLarge,
                  color = MaterialTheme.colorScheme.onPrimary,
                  fontWeight = FontWeight.Bold,
                )
                Text(
                  text = "${student.className} • Section ${student.section}",
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.88f),
                )
                Text(
                  text = "Roll No: ${student.rollNumber} • Gender: ${student.genderEnum().label}",
                  style = MaterialTheme.typography.labelMedium,
                  color = MaterialTheme.colorScheme.secondaryContainer,
                )
                Spacer(Modifier.size(2.dp))
                TodayStatusBadge(todayStatus = todayRecord?.statusEnum())
              }
            }
          }
        }
      }

      // Low Attendance Warning Banner (< 75%)
      if (summary.isLowAttendance) {
        item {
          LowAttendanceWarningBanner(
            percentage = summary.percentage,
            presentDays = summary.presentDays,
            totalDays = summary.totalDays,
          )
        }
      }

      // Today's Attendance Status + Quick Actions
      item {
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Icon(
                  imageVector = Icons.Default.Today,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.primary,
                )
                Column {
                  Text(
                    text = "Today's Attendance Status",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                  )
                  Text(
                    text = DateKeyUtils.formatDisplayDate(todayKey),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }
              TodayStatusBadge(todayStatus = todayRecord?.statusEnum())
            }

            if (todayRecord != null) {
              Text(
                text =
                  "Recorded via ${todayRecord.methodEnum().label} by ${todayRecord.markedByName}" +
                    (todayRecord.notes?.takeIf { it.isNotBlank() }?.let { " • Note: $it" } ?: ""),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              val isPresentToday = todayRecord?.statusEnum() == AttendanceStatus.PRESENT
              val isAbsentToday = todayRecord?.statusEnum() == AttendanceStatus.ABSENT
              Button(
                onClick = {
                  val method =
                    if (student.isSenior() || todayRecord != null) AttendanceMethod.OVERRIDE
                    else AttendanceMethod.MANUAL
                  onMarkAttendance(AttendanceStatus.PRESENT, method, null)
                },
                colors =
                  ButtonDefaults.buttonColors(
                    containerColor =
                      if (isPresentToday) MaterialTheme.colorScheme.tertiary
                      else MaterialTheme.colorScheme.tertiaryContainer,
                    contentColor =
                      if (isPresentToday) MaterialTheme.colorScheme.onTertiary
                      else MaterialTheme.colorScheme.onTertiaryContainer,
                  ),
                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("profile_mark_present_button"),
              ) {
                Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Present")
              }
              Button(
                onClick = {
                  val method =
                    if (student.isSenior() || todayRecord != null) AttendanceMethod.OVERRIDE
                    else AttendanceMethod.MANUAL
                  onMarkAttendance(AttendanceStatus.ABSENT, method, null)
                },
                colors =
                  ButtonDefaults.buttonColors(
                    containerColor =
                      if (isAbsentToday) MaterialTheme.colorScheme.error
                      else MaterialTheme.colorScheme.errorContainer,
                    contentColor =
                      if (isAbsentToday) MaterialTheme.colorScheme.onError
                      else MaterialTheme.colorScheme.onErrorContainer,
                  ),
                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("profile_mark_absent_button"),
              ) {
                Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Absent")
              }
            }
            OutlinedButton(
              onClick = { showOverrideDialog = true },
              modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("profile_override_note_button"),
            ) {
              Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(Modifier.width(8.dp))
              Text("Override with Note / Reason")
            }
          }
        }
      }

      // Attendance Statistics
      item {
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Text(
              text = "Attendance Statistics",
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.Bold,
            )
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
              AttendancePercentageRing(percentage = summary.percentage, size = 84.dp)
              Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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

      // Monthly Attendance Calendar
      item {
        AttendanceCalendarCard(monthKey = monthKey, recordByDate = recordByDate)
      }

      // Complete Attendance History
      item {
        Text(
          text = "Attendance History (${studentRecords.size})",
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.Bold,
        )
      }

      if (studentRecords.isEmpty()) {
        item {
          Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
          ) {
            Box(
              modifier = Modifier.fillMaxWidth().padding(20.dp),
              contentAlignment = Alignment.Center,
            ) {
              Text(
                text = "No attendance records recorded for ${student.fullName} yet.",
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
              )
            }
          }
        }
      } else {
        items(studentRecords, key = { it.id }) { rec ->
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
