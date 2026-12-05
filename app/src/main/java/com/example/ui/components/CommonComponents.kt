package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.BrightnessAuto
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.model.AttendanceStatus
import com.example.model.Gender
import com.example.model.ThemeMode

@androidx.compose.runtime.Composable
fun rememberDecodedDataPhoto(photoUrl: String?): androidx.compose.ui.graphics.ImageBitmap? {
  return androidx.compose.runtime.remember(photoUrl) {
    if (photoUrl.isNullOrBlank() || !photoUrl.startsWith("data:image/")) {
      null
    } else {
      runCatching {
        val commaIndex = photoUrl.indexOf(',')
        if (commaIndex <= 0 || commaIndex >= photoUrl.length - 1) null
        else {
          val base64Part = photoUrl.substring(commaIndex + 1)
          val bytes = android.util.Base64.decode(base64Part, android.util.Base64.DEFAULT)
          android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
        }
      }.getOrNull()
    }
  }
}

@Composable
fun AvatarView(
  photoUrl: String?,
  gender: Gender,
  name: String,
  size: Dp = 48.dp,
  modifier: Modifier = Modifier,
) {
  val fallbackRes =
    if (gender == Gender.FEMALE) R.drawable.img_avatar_female else R.drawable.img_avatar_male
  val decodedDataBitmap = rememberDecodedDataPhoto(photoUrl)
  Box(
    modifier =
      modifier
        .size(size)
        .clip(CircleShape)
        .background(MaterialTheme.colorScheme.surfaceVariant)
        .border(1.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), CircleShape),
    contentAlignment = Alignment.Center,
  ) {
    if (decodedDataBitmap != null) {
      Image(
        bitmap = decodedDataBitmap,
        contentDescription = "Profile photo of $name",
        contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxSize(),
      )
    } else if (!photoUrl.isNullOrBlank() && !photoUrl.startsWith("data:")) {
      AsyncImage(
        model = photoUrl,
        contentDescription = "Profile photo of $name",
        placeholder = painterResource(id = fallbackRes),
        error = painterResource(id = fallbackRes),
        contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxSize(),
      )
    } else {
      Image(
        painter = painterResource(id = fallbackRes),
        contentDescription = "${gender.label} avatar for $name",
        contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxSize(),
      )
    }
  }
}

@Composable
fun AttendancePercentageRing(
  percentage: Float,
  modifier: Modifier = Modifier,
  size: Dp = 84.dp,
  strokeWidth: Dp = 9.dp,
) {
  val clamped = percentage.coerceIn(0f, 100f)
  val trackColor = MaterialTheme.colorScheme.surfaceVariant
  val progressColor =
    when {
      clamped >= 75f -> MaterialTheme.colorScheme.tertiary
      clamped >= 50f -> MaterialTheme.colorScheme.secondary
      else -> MaterialTheme.colorScheme.error
    }

  Box(modifier = modifier.size(size), contentAlignment = Alignment.Center) {
    Canvas(modifier = Modifier.fillMaxSize()) {
      val stroke = strokeWidth.toPx()
      drawArc(
        color = trackColor,
        startAngle = 0f,
        sweepAngle = 360f,
        useCenter = false,
        style = Stroke(width = stroke, cap = StrokeCap.Round),
      )
      drawArc(
        color = progressColor,
        startAngle = -90f,
        sweepAngle = (clamped / 100f) * 360f,
        useCenter = false,
        style = Stroke(width = stroke, cap = StrokeCap.Round),
      )
    }
    Text(
      text = "${clamped.toInt()}%",
      style = MaterialTheme.typography.titleMedium,
      fontWeight = FontWeight.Bold,
      color = MaterialTheme.colorScheme.onSurface,
    )
  }
}

@Composable
fun StatTile(
  label: String,
  value: String,
  accentColor: Color,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier,
    shape = MaterialTheme.shapes.medium,
    color = accentColor.copy(alpha = 0.10f),
    tonalElevation = 1.dp,
  ) {
    Column(
      modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Text(
        text = value,
        style = MaterialTheme.typography.headlineSmall,
        color = accentColor,
        fontWeight = FontWeight.Bold,
      )
      Text(
        text = label,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
fun StatusPill(status: AttendanceStatus, modifier: Modifier = Modifier) {
  val (bg, fg) =
    if (status == AttendanceStatus.PRESENT) {
      MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer
    } else {
      MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer
    }
  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(50),
    color = bg,
  ) {
    Text(
      text = status.label,
      color = fg,
      style = MaterialTheme.typography.labelMedium,
      fontWeight = FontWeight.SemiBold,
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
    )
  }
}

@Composable
fun FeedbackBanner(
  feedback: Pair<Boolean, String>?,
  onDismiss: () -> Unit,
  modifier: Modifier = Modifier,
) {
  AnimatedVisibility(visible = feedback != null, modifier = modifier) {
    if (feedback != null) {
      val isSuccess = feedback.first
      val container =
        if (isSuccess) MaterialTheme.colorScheme.tertiaryContainer
        else MaterialTheme.colorScheme.errorContainer
      val content =
        if (isSuccess) MaterialTheme.colorScheme.onTertiaryContainer
        else MaterialTheme.colorScheme.onErrorContainer
      Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onDismiss),
        colors = CardDefaults.cardColors(containerColor = container, contentColor = content),
      ) {
        Row(
          modifier = Modifier.padding(12.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Icon(
            imageVector =
              if (isSuccess) Icons.Default.CheckCircle else Icons.Default.ErrorOutline,
            contentDescription = if (isSuccess) "Success" else "Error",
          )
          Text(
            text = feedback.second,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f),
          )
        }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InstituteTopBar(
  title: String,
  subtitle: String,
  onOpenThemePicker: () -> Unit,
  onSignOut: (() -> Unit)? = null,
) {
  TopAppBar(
    colors =
      TopAppBarDefaults.topAppBarColors(
        containerColor = MaterialTheme.colorScheme.surface,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
      ),
    title = {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Image(
          painter = painterResource(id = R.drawable.img_launcher_emblem),
          contentDescription = "Vidyasagar Institute Emblem",
          modifier = Modifier.size(34.dp).clip(RoundedCornerShape(8.dp)),
          contentScale = ContentScale.Crop,
        )
        Spacer(Modifier.width(10.dp))
        Column {
          Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
    },
    actions = {
      IconButton(
        onClick = onOpenThemePicker,
        modifier = Modifier.testTag("theme_picker_button"),
      ) {
        Icon(
          imageVector = Icons.Default.Palette,
          contentDescription = "Switch app theme",
        )
      }
      if (onSignOut != null) {
        IconButton(
          onClick = onSignOut,
          modifier = Modifier.testTag("sign_out_button"),
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Filled.Logout,
            contentDescription = "Sign out",
          )
        }
      }
    },
  )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ThemeSwitcherSheet(
  currentTheme: ThemeMode,
  onSelectTheme: (ThemeMode) -> Unit,
  onDismiss: () -> Unit,
) {
  ModalBottomSheet(onDismissRequest = onDismiss) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Text(
        text = "App Appearance",
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold,
      )
      Text(
        text = "Saved locally and synced with your Vidyasagar account.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Spacer(Modifier.height(4.dp))
      val options: List<Triple<ThemeMode, String, ImageVector>> =
        listOf(
          Triple(ThemeMode.LIGHT, "Crisp Academic Light", Icons.Default.LightMode),
          Triple(ThemeMode.DARK, "Midnight Indigo Dark", Icons.Default.DarkMode),
          Triple(ThemeMode.SYSTEM, "Match Device System", Icons.Default.BrightnessAuto),
        )
      options.forEach { (mode, desc, icon) ->
        val selected = mode == currentTheme
        Surface(
          modifier =
            Modifier
              .fillMaxWidth()
              .clip(MaterialTheme.shapes.medium)
              .clickable {
                onSelectTheme(mode)
                onDismiss()
              }
              .testTag("theme_option_${mode.name.lowercase()}"),
          color =
            if (selected) MaterialTheme.colorScheme.primaryContainer
            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        ) {
          Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(imageVector = icon, contentDescription = null)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text(text = "${mode.label} Theme", style = MaterialTheme.typography.titleSmall)
              Text(
                text = desc,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            RadioButton(selected = selected, onClick = {
              onSelectTheme(mode)
              onDismiss()
            })
          }
        }
      }
      Spacer(Modifier.height(20.dp))
    }
  }
}

@Composable
fun AttendanceCalendarCard(
  monthKey: String,
  recordByDate: Map<String, com.example.model.AttendanceRecord>,
  modifier: Modifier = Modifier,
) {
  var displayMonthKey by androidx.compose.runtime.remember(monthKey) {
    androidx.compose.runtime.mutableStateOf(monthKey)
  }
  val days = androidx.compose.runtime.remember(displayMonthKey) {
    com.example.data.DateKeyUtils.daysInMonth(displayMonthKey)
  }
  val startOffset = androidx.compose.runtime.remember(displayMonthKey) {
    com.example.data.DateKeyUtils.firstDayOfWeekOffset(displayMonthKey)
  }
  val weekHeaders = listOf("S", "M", "T", "W", "T", "F", "S")

  Card(
    modifier = modifier,
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "Attendance Calendar",
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.Bold,
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
          TextButton(
            onClick = {
              displayMonthKey = com.example.data.DateKeyUtils.shiftMonthKey(displayMonthKey, -1)
            },
            modifier = Modifier.testTag("calendar_prev_month"),
          ) { Text("<") }
          Text(
            text = com.example.data.DateKeyUtils.formatMonthTitle(displayMonthKey),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
          )
          TextButton(
            onClick = {
              displayMonthKey = com.example.data.DateKeyUtils.shiftMonthKey(displayMonthKey, 1)
            },
            modifier = Modifier.testTag("calendar_next_month"),
          ) { Text(">") }
        }
      }

      Row(modifier = Modifier.fillMaxWidth()) {
        weekHeaders.forEach { d ->
          Text(
            text = d,
            modifier = Modifier.weight(1f),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      val cells = List(startOffset) { null } + days
      val rows = cells.chunked(7)
      rows.forEach { week ->
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
          for (i in 0 until 7) {
            val dateKey = week.getOrNull(i)
            if (dateKey == null) {
              Spacer(modifier = Modifier.weight(1f).height(34.dp))
            } else {
              val rec = recordByDate[dateKey]
              val (bg, fg) =
                when (rec?.statusEnum()) {
                  AttendanceStatus.PRESENT ->
                    MaterialTheme.colorScheme.tertiaryContainer to
                      MaterialTheme.colorScheme.onTertiaryContainer
                  AttendanceStatus.ABSENT ->
                    MaterialTheme.colorScheme.errorContainer to
                      MaterialTheme.colorScheme.onErrorContainer
                  null ->
                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f) to
                      MaterialTheme.colorScheme.onSurfaceVariant
                }
              Box(
                modifier =
                  Modifier
                    .weight(1f)
                    .height(34.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(bg),
                contentAlignment = Alignment.Center,
              ) {
                Text(
                  text = dateKey.takeLast(2).trimStart('0').ifEmpty { "0" },
                  style = MaterialTheme.typography.labelSmall,
                  color = fg,
                  fontWeight = if (rec != null) FontWeight.Bold else FontWeight.Normal,
                )
              }
            }
          }
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        CalendarLegendDot(
          color = MaterialTheme.colorScheme.tertiaryContainer,
          label = "Present",
        )
        CalendarLegendDot(
          color = MaterialTheme.colorScheme.errorContainer,
          label = "Absent",
        )
        CalendarLegendDot(
          color = MaterialTheme.colorScheme.surfaceVariant,
          label = "No Record",
        )
      }
    }
  }
}

@Composable
private fun CalendarLegendDot(color: Color, label: String) {
  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    Box(
      modifier =
        Modifier
          .size(10.dp)
          .clip(CircleShape)
          .background(color)
    )
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}
