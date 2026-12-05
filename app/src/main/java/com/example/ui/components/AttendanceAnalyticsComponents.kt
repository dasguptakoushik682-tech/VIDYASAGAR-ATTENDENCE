package com.example.ui.components

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.TableView
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.ExportFormat
import com.example.data.GeneratedReportFile
import com.example.data.ReportExporter
import com.example.model.AttendanceStatus
import com.example.model.Gender
import com.example.model.LeaderboardEntry
import com.example.model.StudentProfile
import kotlinx.coroutines.launch

@Composable
fun TodayStatusBadge(
  todayStatus: AttendanceStatus?,
  modifier: Modifier = Modifier,
) {
  val (bg, fg, label) =
    when (todayStatus) {
      AttendanceStatus.PRESENT ->
        Triple(
          MaterialTheme.colorScheme.tertiaryContainer,
          MaterialTheme.colorScheme.onTertiaryContainer,
          "✅ Present Today",
        )
      AttendanceStatus.ABSENT ->
        Triple(
          MaterialTheme.colorScheme.errorContainer,
          MaterialTheme.colorScheme.onErrorContainer,
          "❌ Absent Today",
        )
      null ->
        Triple(
          MaterialTheme.colorScheme.surfaceVariant,
          MaterialTheme.colorScheme.onSurfaceVariant,
          "⏳ Not Marked Today",
        )
    }
  Surface(
    modifier = modifier.testTag("today_status_badge"),
    shape = RoundedCornerShape(50),
    color = bg,
  ) {
    Text(
      text = label,
      color = fg,
      style = MaterialTheme.typography.labelMedium,
      fontWeight = FontWeight.Bold,
      modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
    )
  }
}

@Composable
fun LowAttendanceWarningBadge(
  modifier: Modifier = Modifier,
  percentage: Float? = null,
) {
  val label =
    if (percentage != null) "⚠ Low Attendance (${percentage.toInt()}%)"
    else "⚠ Low Attendance"
  Surface(
    modifier = modifier.testTag("low_attendance_badge"),
    shape = RoundedCornerShape(50),
    color = MaterialTheme.colorScheme.errorContainer,
  ) {
    Text(
      text = label,
      color = MaterialTheme.colorScheme.onErrorContainer,
      style = MaterialTheme.typography.labelSmall,
      fontWeight = FontWeight.Bold,
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
    )
  }
}

@Composable
fun LowAttendanceWarningBanner(
  percentage: Float,
  presentDays: Int,
  totalDays: Int,
  modifier: Modifier = Modifier,
) {
  Card(
    modifier = modifier.fillMaxWidth().testTag("low_attendance_banner"),
    colors =
      CardDefaults.cardColors(
        containerColor = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
      ),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(14.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Icon(
        imageVector = Icons.Default.WarningAmber,
        contentDescription = "Low attendance warning",
        tint = MaterialTheme.colorScheme.error,
      )
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = "⚠ Low Attendance",
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.Bold,
        )
        Text(
          text = "Current attendance is ${percentage.toInt()}% ($presentDays/$totalDays days) — below the 75% minimum requirement.",
          style = MaterialTheme.typography.bodySmall,
        )
      }
    }
  }
}

@Composable
fun ClassLeaderboardCard(
  classTitle: String,
  entries: List<LeaderboardEntry>,
  onOpenStudent: ((StudentProfile) -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  Card(
    modifier = modifier.fillMaxWidth().testTag("class_leaderboard_card"),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(
          imageVector = Icons.Default.EmojiEvents,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.secondary,
        )
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "Top Attendance Students",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
          )
          Text(
            text = classTitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      if (entries.isEmpty()) {
        Surface(
          shape = MaterialTheme.shapes.small,
          color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        ) {
          Text(
            text = "Leaderboard appears once attendance is recorded in $classTitle.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.fillMaxWidth().padding(14.dp),
          )
        }
      } else {
        entries.forEach { entry ->
          val rankBg =
            when (entry.rank) {
              1 -> MaterialTheme.colorScheme.secondaryContainer
              2 -> MaterialTheme.colorScheme.primaryContainer
              3 -> MaterialTheme.colorScheme.tertiaryContainer
              else -> MaterialTheme.colorScheme.surfaceVariant
            }
          val rankFg =
            when (entry.rank) {
              1 -> MaterialTheme.colorScheme.onSecondaryContainer
              2 -> MaterialTheme.colorScheme.onPrimaryContainer
              3 -> MaterialTheme.colorScheme.onTertiaryContainer
              else -> MaterialTheme.colorScheme.onSurfaceVariant
            }
          Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
            modifier =
              if (onOpenStudent != null) {
                Modifier
                  .fillMaxWidth()
                  .clip(MaterialTheme.shapes.medium)
                  .clickable { onOpenStudent(entry.student) }
                  .testTag("leaderboard_entry_${entry.student.id}")
              } else {
                Modifier.fillMaxWidth().testTag("leaderboard_entry_${entry.student.id}")
              },
          ) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Surface(shape = CircleShape, color = rankBg, modifier = Modifier.size(30.dp)) {
                Box(contentAlignment = Alignment.Center) {
                  Text(
                    text = "#${entry.rank}",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = rankFg,
                  )
                }
              }
              AvatarView(
                photoUrl = entry.student.photoUrl,
                gender = entry.student.genderEnum(),
                name = entry.student.fullName,
                size = 38.dp,
              )
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = entry.student.fullName,
                  style = MaterialTheme.typography.titleSmall,
                  fontWeight = FontWeight.SemiBold,
                )
                Text(
                  text = "Roll ${entry.student.rollNumber} • ${entry.presentDays}/${entry.totalDays} days",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              Text(
                text = "${entry.percentage.toInt()}%",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color =
                  if (entry.percentage >= 75f) MaterialTheme.colorScheme.tertiary
                  else MaterialTheme.colorScheme.error,
              )
            }
          }
        }
      }
    }
  }
}

@Composable
fun ExportReportButtonsRow(
  onExportPdf: () -> Unit,
  onExportExcel: () -> Unit,
  isBusy: Boolean,
  modifier: Modifier = Modifier,
) {
  Row(
    modifier = modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    OutlinedButton(
      onClick = onExportPdf,
      enabled = !isBusy,
      modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("export_pdf_button"),
    ) {
      Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
      Spacer(Modifier.width(6.dp))
      Text("Export PDF")
    }
    OutlinedButton(
      onClick = onExportExcel,
      enabled = !isBusy,
      modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("export_excel_button"),
    ) {
      Icon(Icons.Default.TableView, contentDescription = null, modifier = Modifier.size(18.dp))
      Spacer(Modifier.width(6.dp))
      Text("Export Excel")
    }
  }
}

@Composable
fun ReportExportDialog(
  generated: GeneratedReportFile?,
  onDismiss: () -> Unit,
  onStatusMessage: (Boolean, String) -> Unit,
) {
  if (generated == null) return
  val context = LocalContext.current
  val scope = rememberCoroutineScope()

  val saveLauncher =
    rememberLauncherForActivityResult(
      ActivityResultContracts.CreateDocument(generated.format.mimeType)
    ) { uri ->
      if (uri != null) {
        scope.launch {
          ReportExporter.copyGeneratedFileToUri(context, generated, uri).fold(
            onSuccess = {
              onStatusMessage(true, "${generated.format.label} report saved: ${generated.fileName}")
              onDismiss()
            },
            onFailure = { err ->
              onStatusMessage(false, err.localizedMessage ?: "Failed to save report")
            },
          )
        }
      }
    }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("${generated.format.label} Report Ready") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
          text = generated.fileName,
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.SemiBold,
        )
        Text(
          text = "Size: ${(generated.sizeBytes / 1024L).coerceAtLeast(1L)} KB. Save directly to Downloads or share via email/messaging.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    },
    confirmButton = {
      Button(
        onClick = { saveLauncher.launch(generated.fileName) },
        modifier = Modifier.testTag("export_save_to_device_button"),
      ) {
        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text("Save to Device")
      }
    },
    dismissButton = {
      Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        OutlinedButton(
          onClick = {
            ReportExporter.shareGeneratedFile(context, generated)
            onDismiss()
          },
          modifier = Modifier.testTag("export_share_button"),
        ) {
          Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(4.dp))
          Text("Share")
        }
        TextButton(onClick = onDismiss) { Text("Close") }
      }
    },
  )
}

@Composable
fun FullPhotoPreviewDialog(
  photoUrl: String?,
  gender: Gender,
  name: String,
  subtitle: String,
  onDismiss: () -> Unit,
) {
  val fallbackRes =
    if (gender == Gender.FEMALE) R.drawable.img_avatar_female else R.drawable.img_avatar_male
  val decodedDataBitmap = rememberDecodedDataPhoto(photoUrl)
  AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Column {
        Text(name, fontWeight = FontWeight.Bold)
        Text(
          text = subtitle,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    },
    text = {
      Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Box(
          modifier =
            Modifier
              .size(220.dp)
              .clip(RoundedCornerShape(20.dp))
              .background(MaterialTheme.colorScheme.surfaceVariant)
              .border(2.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(20.dp)),
          contentAlignment = Alignment.Center,
        ) {
          if (decodedDataBitmap != null) {
            Image(
              bitmap = decodedDataBitmap,
              contentDescription = "Full photo of $name",
              contentScale = ContentScale.Crop,
              modifier = Modifier.fillMaxSize(),
            )
          } else if (!photoUrl.isNullOrBlank() && !photoUrl.startsWith("data:")) {
            AsyncImage(
              model = photoUrl,
              contentDescription = "Full photo of $name",
              placeholder = painterResource(id = fallbackRes),
              error = painterResource(id = fallbackRes),
              contentScale = ContentScale.Crop,
              modifier = Modifier.fillMaxSize(),
            )
          } else {
            Image(
              painter = painterResource(id = fallbackRes),
              contentDescription = "Full ${gender.label} avatar for $name",
              contentScale = ContentScale.Crop,
              modifier = Modifier.fillMaxSize(),
            )
          }
        }
        Text(
          text =
            when {
              decodedDataBitmap != null -> "Uploaded Profile Photo (Cloud Synced)"
              !photoUrl.isNullOrBlank() && !photoUrl.startsWith("data:") -> "Uploaded Firebase Storage Photo"
              else -> "Auto-generated ${gender.label} Avatar"
            },
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          textAlign = TextAlign.Center,
        )
      }
    },
    confirmButton = {
      TextButton(onClick = onDismiss, modifier = Modifier.testTag("close_full_photo_button")) {
        Text("Close")
      }
    },
  )
}
