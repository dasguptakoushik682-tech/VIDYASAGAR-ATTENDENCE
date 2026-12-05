package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.model.AttendanceMode
import com.example.model.Gender
import com.example.model.SchoolClass
import com.example.model.ThemeMode
import com.example.model.UserRole
import com.example.ui.components.FeedbackBanner
import com.example.ui.components.InstituteTopBar
import com.example.ui.components.ThemeSwitcherSheet

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RoleAndRegistrationScreen(
  defaultName: String,
  userEmail: String,
  classes: List<SchoolClass>,
  currentTheme: ThemeMode,
  isFirstAdminSetup: Boolean = false,
  isBusy: Boolean,
  errorMessage: String?,
  onClearError: () -> Unit,
  onSelectTheme: (ThemeMode) -> Unit,
  onVerifyAdmin: (accessCode: String, fullName: String, email: String) -> Unit,
  onVerifyTeacher: (
    accessCode: String,
    fullName: String,
    subject: String,
    gender: Gender,
    pickedUri: Uri?,
  ) -> Unit,
  onRegisterStudent: (
    fullName: String,
    rollNumber: String,
    classLevel: Int,
    section: String,
    gender: Gender,
    pickedUri: Uri?,
    existingClass: SchoolClass?,
  ) -> Unit,
  onSignOut: () -> Unit,
) {
  var selectedRole by remember { mutableStateOf<UserRole?>(null) }
  var showThemeSheet by remember { mutableStateOf(false) }

  if (selectedRole != null) {
    BackHandler {
      onClearError()
      selectedRole = null
    }
  }

  if (showThemeSheet) {
    ThemeSwitcherSheet(
      currentTheme = currentTheme,
      onSelectTheme = onSelectTheme,
      onDismiss = { showThemeSheet = false },
    )
  }

  Scaffold(
    contentWindowInsets = WindowInsets.safeDrawing,
    topBar = {
      InstituteTopBar(
        title = "Vidyasagar Institute",
        subtitle = userEmail.ifBlank { "Account Setup" },
        onOpenThemePicker = { showThemeSheet = true },
        onSignOut = onSignOut,
      )
    },
  ) { padding ->
    Box(
      modifier = Modifier.fillMaxSize().padding(padding),
      contentAlignment = Alignment.TopCenter,
    ) {
      Column(
        modifier =
          Modifier
            .widthIn(max = 600.dp)
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        FeedbackBanner(
          feedback = errorMessage?.let { false to it },
          onDismiss = onClearError,
        )

        if (selectedRole == null) {
          if (isFirstAdminSetup) {
            CreateFirstAdminCard(
              defaultName = defaultName,
              defaultEmail = userEmail,
              isBusy = isBusy,
              onSubmit = { code, fullName, gmail ->
                onVerifyAdmin(code, fullName, gmail)
              },
            )
            Text(
              text = "Or choose another role",
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.Bold,
              modifier = Modifier.padding(top = 4.dp),
            )
          } else {
            Text(
              text = "Choose Your Role",
              style = MaterialTheme.typography.headlineSmall,
              fontWeight = FontWeight.Bold,
            )
          }
          Text(
            text = "One-time setup. Admin & Teacher portals require the institute access code.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          RoleChoiceCard(
            icon = Icons.Default.School,
            title = "Student",
            subtitle = "Complete one-time registration, view attendance calendar, classmates, and submit Senior OTP.",
            badge = "No code required",
            tag = "role_student_card",
            onClick = {
              onClearError()
              selectedRole = UserRole.STUDENT
            },
          )
          RoleChoiceCard(
            icon = Icons.Default.Badge,
            title = "Teacher",
            subtitle = "Mark Junior Classes (1–8) manually, generate Senior Class (9–12) daily OTPs & reports.",
            badge = "Access Code Required",
            tag = "role_teacher_card",
            onClick = {
              onClearError()
              selectedRole = UserRole.TEACHER
            },
          )
          RoleChoiceCard(
            icon = Icons.Default.AdminPanelSettings,
            title = "Admin",
            subtitle = "Manage students, teachers, classes, analytics, defaulters & institute reports.",
            badge = "Access Code Required",
            tag = "role_admin_card",
            onClick = {
              onClearError()
              selectedRole = UserRole.ADMIN
            },
          )
        } else {
          TextButton(
            onClick = {
              onClearError()
              selectedRole = null
            },
            modifier = Modifier.testTag("back_to_role_button"),
          ) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            Spacer(Modifier.width(6.dp))
            Text("Change Role")
          }

          when (selectedRole) {
            UserRole.ADMIN -> {
              AccessCodeVerificationCard(
                roleTitle = if (isFirstAdminSetup) "Create First Admin" else "Admin Verification",
                defaultName = defaultName,
                defaultEmail = userEmail,
                includeEmailField = true,
                includeTeacherFields = false,
                isBusy = isBusy,
                onSubmit = { code, name, gmail, _, _, _ -> onVerifyAdmin(code, name, gmail) },
              )
            }
            UserRole.TEACHER -> {
              AccessCodeVerificationCard(
                roleTitle = "Teacher Verification",
                defaultName = defaultName,
                defaultEmail = userEmail,
                includeEmailField = false,
                includeTeacherFields = true,
                isBusy = isBusy,
                onSubmit = { code, name, _, subject, gender, pickedUri ->
                  onVerifyTeacher(code, name, subject, gender, pickedUri)
                },
              )
            }
            UserRole.STUDENT -> {
              StudentRegistrationForm(
                defaultName = defaultName,
                classes = classes,
                isBusy = isBusy,
                onSubmit = onRegisterStudent,
              )
            }
            null -> Unit
          }
        }
      }
    }
  }
}

@Composable
private fun RoleChoiceCard(
  icon: ImageVector,
  title: String,
  subtitle: String,
  badge: String,
  tag: String,
  onClick: () -> Unit,
) {
  Card(
    modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).testTag(tag),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
  ) {
    Row(
      modifier = Modifier.padding(16.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.primaryContainer,
        modifier = Modifier.size(52.dp),
      ) {
        Box(contentAlignment = Alignment.Center) {
          Icon(
            imageVector = icon,
            contentDescription = title,
            tint = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.size(28.dp),
          )
        }
      }
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Text(text = title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
          Surface(
            color = MaterialTheme.colorScheme.secondaryContainer,
            shape = MaterialTheme.shapes.small,
          ) {
            Text(
              text = badge,
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSecondaryContainer,
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            )
          }
        }
        Text(
          text = subtitle,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
  }
}

@Composable
private fun CreateFirstAdminCard(
  defaultName: String,
  defaultEmail: String,
  isBusy: Boolean,
  onSubmit: (code: String, fullName: String, gmail: String) -> Unit,
) {
  var fullName by remember { mutableStateOf(defaultName) }
  var gmail by remember { mutableStateOf(defaultEmail) }
  var accessCode by remember { mutableStateOf("") }
  var showCode by remember { mutableStateOf(false) }

  Card(
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)),
    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(18.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(Icons.Default.AdminPanelSettings, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Text(
          text = "Welcome — Create First Admin",
          style = MaterialTheme.typography.titleLarge,
          fontWeight = FontWeight.Bold,
          color = MaterialTheme.colorScheme.primary,
        )
      }
      Text(
        text = "No institute administrator exists yet. Set up the first Admin account to initialize Vidyasagar Attendance.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      OutlinedTextField(
        value = fullName,
        onValueChange = { fullName = it },
        label = { Text("Full Name") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth().testTag("first_admin_fullname_input"),
      )
      OutlinedTextField(
        value = gmail,
        onValueChange = { gmail = it },
        label = { Text("Gmail") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth().testTag("first_admin_gmail_input"),
      )
      OutlinedTextField(
        value = accessCode,
        onValueChange = { accessCode = it },
        label = { Text("Access Code") },
        singleLine = true,
        visualTransformation = if (showCode) VisualTransformation.None else PasswordVisualTransformation(),
        trailingIcon = {
          IconButton(onClick = { showCode = !showCode }) {
            Icon(
              imageVector = if (showCode) Icons.Default.VisibilityOff else Icons.Default.Visibility,
              contentDescription = if (showCode) "Hide access code" else "Show access code",
            )
          }
        },
        modifier = Modifier.fillMaxWidth().testTag("first_admin_access_code_input"),
      )
      Button(
        onClick = { onSubmit(accessCode, fullName, gmail) },
        enabled = !isBusy && fullName.trim().length >= 2 && gmail.contains("@") && accessCode.isNotBlank(),
        modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).testTag("create_first_admin_submit"),
      ) {
        if (isBusy) {
          CircularProgressIndicator(
            modifier = Modifier.size(20.dp),
            color = MaterialTheme.colorScheme.onPrimary,
            strokeWidth = 2.dp,
          )
          Spacer(Modifier.width(8.dp))
          Text("Creating First Admin…")
        } else {
          Text("Create First Admin")
        }
      }
    }
  }
}

@Composable
private fun AccessCodeVerificationCard(
  roleTitle: String,
  defaultName: String,
  defaultEmail: String,
  includeEmailField: Boolean,
  includeTeacherFields: Boolean,
  isBusy: Boolean,
  onSubmit: (code: String, fullName: String, email: String, subject: String, gender: Gender, pickedUri: Uri?) -> Unit,
) {
  var fullName by remember { mutableStateOf(defaultName) }
  var email by remember { mutableStateOf(defaultEmail) }
  var subject by remember { mutableStateOf("") }
  var gender by remember { mutableStateOf(Gender.MALE) }
  var pickedUriString by rememberSaveable { mutableStateOf<String?>(null) }
  val pickedUri = remember(pickedUriString) { pickedUriString?.let(Uri::parse) }
  var accessCode by remember { mutableStateOf("") }
  var showCode by remember { mutableStateOf(false) }

  val photoPicker =
    rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
      if (uri != null) pickedUriString = uri.toString()
    }

  Card(
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(18.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Default.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
        Spacer(Modifier.width(8.dp))
        Text(text = roleTitle, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
      }
      Text(
        text = "Enter the Institute Access Code once. Your verified role is saved permanently to your account.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      if (includeTeacherFields) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          val avatarRes =
            if (gender == Gender.FEMALE) R.drawable.img_avatar_female else R.drawable.img_avatar_male
          Box(
            modifier =
              Modifier
                .size(64.dp)
                .clip(CircleShape)
                .border(2.dp, MaterialTheme.colorScheme.primary, CircleShape),
          ) {
            if (pickedUri != null) {
              AsyncImage(
                model = pickedUri,
                contentDescription = "Selected teacher photo",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
              )
            } else {
              Image(
                painter = painterResource(id = avatarRes),
                contentDescription = "Auto-generated ${gender.label} avatar",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
              )
            }
          }
          OutlinedButton(
            onClick = {
              photoPicker.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
              )
            },
            modifier = Modifier.testTag("pick_teacher_photo_button"),
          ) {
            Icon(Icons.Default.PhotoCamera, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(if (pickedUri == null) "Upload Photo (Optional)" else "Change Photo")
          }
        }
      }
      OutlinedTextField(
        value = fullName,
        onValueChange = { fullName = it },
        label = { Text("Full Name") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth().testTag("verify_fullname_input"),
      )
      if (includeEmailField) {
        OutlinedTextField(
          value = email,
          onValueChange = { email = it },
          label = { Text("Gmail") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("verify_gmail_input"),
        )
      }
      if (includeTeacherFields) {
        OutlinedTextField(
          value = subject,
          onValueChange = { subject = it },
          label = { Text("Primary Subject (Optional)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("verify_subject_input"),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
          Gender.entries.forEach { g ->
            FilterChip(
              selected = gender == g,
              onClick = { gender = g },
              label = { Text(g.label) },
              modifier = Modifier.testTag("teacher_gender_${g.name.lowercase()}"),
            )
          }
        }
      }
      OutlinedTextField(
        value = accessCode,
        onValueChange = { accessCode = it },
        label = { Text("Institute Access Code") },
        singleLine = true,
        visualTransformation = if (showCode) VisualTransformation.None else PasswordVisualTransformation(),
        trailingIcon = {
          IconButton(onClick = { showCode = !showCode }) {
            Icon(
              imageVector = if (showCode) Icons.Default.VisibilityOff else Icons.Default.Visibility,
              contentDescription = if (showCode) "Hide access code" else "Show access code",
            )
          }
        },
        modifier = Modifier.fillMaxWidth().testTag("access_code_input"),
      )
      Button(
        onClick = { onSubmit(accessCode, fullName, email, subject, gender, pickedUri) },
        enabled = !isBusy && fullName.trim().length >= 2 && accessCode.isNotBlank(),
        modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).testTag("verify_access_submit"),
      ) {
        if (isBusy) {
          CircularProgressIndicator(
            modifier = Modifier.size(20.dp),
            color = MaterialTheme.colorScheme.onPrimary,
            strokeWidth = 2.dp,
          )
          Spacer(Modifier.width(8.dp))
          Text("Verifying…")
        } else {
          Text("Verify & Continue")
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StudentRegistrationForm(
  defaultName: String,
  classes: List<SchoolClass>,
  isBusy: Boolean,
  onSubmit: (
    fullName: String,
    rollNumber: String,
    classLevel: Int,
    section: String,
    gender: Gender,
    pickedUri: Uri?,
    existingClass: SchoolClass?,
  ) -> Unit,
) {
  LocalContext.current
  var fullName by remember { mutableStateOf(defaultName) }
  var rollNumber by remember { mutableStateOf("") }
  var selectedLevel by remember { mutableIntStateOf(9) }
  var selectedSection by remember { mutableStateOf("A") }
  var gender by remember { mutableStateOf(Gender.MALE) }
  var pickedUriString by rememberSaveable { mutableStateOf<String?>(null) }
  val pickedUri = remember(pickedUriString) { pickedUriString?.let(Uri::parse) }

  val photoPicker =
    rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
      if (uri != null) pickedUriString = uri.toString()
    }

  val matchingExistingClass =
    classes.firstOrNull {
      it.level.toInt() == selectedLevel && it.section.equals(selectedSection, ignoreCase = true)
    }
  val modePreview = AttendanceMode.fromLevel(selectedLevel)

  Card(
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(18.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Text(
        text = "Student One-Time Registration",
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold,
      )
      Text(
        text = "If you don't upload a photo, a gender-based Vidyasagar avatar is generated automatically.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )

      // Avatar / Photo Picker preview
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        val avatarRes =
          if (gender == Gender.FEMALE) R.drawable.img_avatar_female else R.drawable.img_avatar_male
        Box(
          modifier =
            Modifier
              .size(72.dp)
              .clip(CircleShape)
              .border(2.dp, MaterialTheme.colorScheme.primary, CircleShape),
        ) {
          if (pickedUri != null) {
            AsyncImage(
              model = pickedUri,
              contentDescription = "Selected profile photo",
              contentScale = ContentScale.Crop,
              modifier = Modifier.fillMaxSize(),
            )
          } else {
            Image(
              painter = painterResource(id = avatarRes),
              contentDescription = "Auto-generated ${gender.label} avatar",
              contentScale = ContentScale.Crop,
              modifier = Modifier.fillMaxSize(),
            )
          }
        }
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          OutlinedButton(
            onClick = {
              photoPicker.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
              )
            },
            modifier = Modifier.testTag("pick_student_photo_button"),
          ) {
            Icon(Icons.Default.PhotoCamera, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(if (pickedUri == null) "Upload Photo (Optional)" else "Change Photo")
          }
          if (pickedUri != null) {
            TextButton(onClick = { pickedUriString = null }) { Text("Use Default Avatar") }
          }
        }
      }

      OutlinedTextField(
        value = fullName,
        onValueChange = { fullName = it },
        label = { Text("Full Name *") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth().testTag("student_fullname_input"),
      )

      OutlinedTextField(
        value = rollNumber,
        onValueChange = { rollNumber = it },
        label = { Text("Roll Number * (e.g. 9A-12)") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth().testTag("student_roll_input"),
      )

      Text("Gender *", style = MaterialTheme.typography.labelLarge)
      Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Gender.entries.forEach { g ->
          FilterChip(
            selected = gender == g,
            onClick = { gender = g },
            label = { Text(g.label) },
            modifier = Modifier.testTag("student_gender_${g.name.lowercase()}"),
          )
        }
      }

      Text("Select Class (1–12) *", style = MaterialTheme.typography.labelLarge)
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        (1..12).forEach { lvl ->
          FilterChip(
            selected = selectedLevel == lvl,
            onClick = { selectedLevel = lvl },
            label = { Text("Class $lvl") },
            modifier = Modifier.testTag("class_level_chip_$lvl"),
          )
        }
      }

      Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
      ) {
        Text(
          text =
            if (modePreview == AttendanceMode.OTP)
              "Class $selectedLevel is a Senior Class: Daily 4-digit OTP attendance enabled."
            else
              "Class $selectedLevel is a Junior Class: Teacher marks manual attendance.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSecondaryContainer,
          modifier = Modifier.padding(10.dp),
        )
      }

      Text("Section *", style = MaterialTheme.typography.labelLarge)
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("A", "B", "C").forEach { sec ->
          FilterChip(
            selected = selectedSection == sec,
            onClick = { selectedSection = sec },
            label = { Text("Sec $sec") },
            modifier = Modifier.testTag("section_chip_$sec"),
          )
        }
      }

      Button(
        onClick = {
          onSubmit(
            fullName,
            rollNumber,
            selectedLevel,
            selectedSection,
            gender,
            pickedUri,
            matchingExistingClass,
          )
        },
        enabled = !isBusy && fullName.trim().length >= 2 && rollNumber.trim().isNotEmpty(),
        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("student_register_submit"),
      ) {
        if (isBusy) {
          CircularProgressIndicator(
            modifier = Modifier.size(20.dp),
            color = MaterialTheme.colorScheme.onPrimary,
            strokeWidth = 2.dp,
          )
          Spacer(Modifier.width(8.dp))
          Text("Registering…")
        } else {
          Text("Complete Registration")
        }
      }
    }
  }
}
