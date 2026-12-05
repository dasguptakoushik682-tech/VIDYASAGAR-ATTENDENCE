package com.example.data

import android.content.Context
import com.example.R
import android.util.Log
import com.example.model.OtpSubmissionDiagnostics
import com.example.model.OtpSubmissionOutcome
import com.example.model.AdminUser
import com.example.model.AttendanceMethod
import com.example.model.AttendanceMode
import com.example.model.AttendanceRecord
import com.example.model.AttendanceReport
import com.example.model.AttendanceSession
import com.example.model.AttendanceStatus
import com.example.model.ClassTier
import com.example.model.DatabaseAuditReport
import com.example.model.FactoryResetDiagnostics
import com.example.model.Gender
import com.example.model.ReportPeriod
import com.example.model.ResolvedUserSession
import com.example.model.SchoolClass
import com.example.model.SessionStatus
import com.example.model.StudentProfile
import com.example.model.TeacherUser
import com.example.model.ThemeMode
import com.example.model.UserSettings
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlin.random.Random
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class AttendanceRepository(private val db: FirebaseFirestore) {
  constructor(context: Context) : this(
    FirebaseFirestore.getInstance(
      context.applicationContext.getString(R.string.firestore_database_id)
    )
  )

  private val auth = Firebase.auth

  private fun requireUserId(): String {
    return auth.currentUser?.uid
      ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
  }

  private fun <T> Flow<T>.logFirestoreErrors(
    uid: String,
    op: OperationType,
    path: String,
  ): Flow<T> = catch { error ->
    val firestoreError =
      generateSequence(error) { it.cause }
        .filterIsInstance<FirebaseFirestoreException>()
        .firstOrNull()
    if (firestoreError == null && error is CancellationException) throw error
    val toLog = firestoreError ?: (error as? Exception)
    if (toLog != null && auth.currentUser?.uid == uid) {
      handleFirestoreError(toLog, op, path)
    }
    throw error
  }

  // --- Role Resolution & Access Code Verification ---

  suspend fun resolveCurrentRole(uid: String): Result<ResolvedUserSession> {
    return try {
      val adminDoc = db.collection("admins").document(uid).get().await()
      if (adminDoc.exists()) {
        val admin =
          adminDoc.toObject(AdminUser::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        if (admin != null) return Result.success(ResolvedUserSession.AdminSession(admin))
      }

      val teacherDoc = db.collection("teachers").document(uid).get().await()
      if (teacherDoc.exists()) {
        val teacher =
          teacherDoc.toObject(TeacherUser::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        if (teacher != null) return Result.success(ResolvedUserSession.TeacherSession(teacher))
      }

      val studentDoc = db.collection("students").document(uid).get().await()
      if (studentDoc.exists()) {
        val student =
          studentDoc.toObject(StudentProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        if (student != null) return Result.success(ResolvedUserSession.StudentSession(student))
      }

      Result.success(ResolvedUserSession.NeedsRoleSetup)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.GET, "roles/$uid")
      Result.failure(e)
    }
  }

  suspend fun verifyAndSaveAdmin(
    fullName: String,
    email: String,
    photoUrl: String?,
    accessCodeInput: String,
  ): Result<AdminUser> {
    val uid = auth.currentUser?.uid
    val path = "admins/${uid ?: "unauthenticated"}"
    return try {
      val verifiedUid = requireUserId()
      val codeHash =
        AccessCodeSecurity.verifyAndHash(accessCodeInput)
          ?: return Result.failure(IllegalArgumentException("Invalid Admin access code."))
      val cleanName = fullName.trim().ifEmpty { "Institute Admin" }.take(100)
      require(cleanName.length >= 2) { "Full name must be at least 2 characters." }
      val cleanEmail = email.trim().take(150)
      require(cleanEmail.length >= 3 && cleanEmail.contains("@")) {
        "Please enter a valid Google email address."
      }

      val payload =
        mapOf(
          "userId" to verifiedUid,
          "fullName" to cleanName,
          "email" to cleanEmail,
          "photoUrl" to photoUrl?.takeIf { it.isNotBlank() }?.take(65536),
          "accessCodeHash" to codeHash,
          "createdAt" to FieldValue.serverTimestamp(),
          "updatedAt" to FieldValue.serverTimestamp(),
        ).filterValues { it != null } as Map<String, Any>

      db.collection("admins").document(verifiedUid).set(payload).await()
      ensureInstallStateInitialized()
      seedDefaultClassesIfNeeded(verifiedUid)
      val snap = db.collection("admins").document(verifiedUid).get().await()
      val created =
        snap.toObject(AdminUser::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
          ?: AdminUser(id = verifiedUid, userId = verifiedUid, fullName = cleanName, email = cleanEmail)
      Result.success(created)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, path)
      Result.failure(e)
    }
  }

  suspend fun ensureInstallStateInitialized() {
    runCatching {
      val ref = db.collection("system_state").document("install")
      val snap = ref.get().await()
      if (!snap.exists() || snap.getBoolean("firstAdminSetupComplete") != true) {
        ref.set(
          mapOf(
            "firstAdminSetupComplete" to true,
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        ).await()
      }
    }.onFailure { err ->
      if (err is CancellationException) throw err
      Log.w("AttendanceRepo", "Unable to initialize install state", err)
    }
  }

  suspend fun isFirstAdminSetupPending(): Boolean {
    return try {
      auth.currentUser?.uid ?: return false
      val snap = db.collection("system_state").document("install").get().await()
      !(snap.exists() && snap.getBoolean("firstAdminSetupComplete") == true)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.w("AttendanceRepo", "isFirstAdminSetupPending check failed: ${e.message}")
      false
    }
  }

  suspend fun verifyAndSaveTeacher(
    fullName: String,
    email: String,
    subject: String?,
    gender: Gender,
    photoUrl: String?,
    accessCodeInput: String,
  ): Result<TeacherUser> {
    val uid = auth.currentUser?.uid
    val path = "teachers/${uid ?: "unauthenticated"}"
    return try {
      val verifiedUid = requireUserId()
      val codeHash =
        AccessCodeSecurity.verifyAndHash(accessCodeInput)
          ?: return Result.failure(IllegalArgumentException("Invalid Teacher access code."))
      val cleanName = fullName.trim().ifEmpty { "Institute Teacher" }.take(100)
      require(cleanName.length >= 2) { "Full name must be at least 2 characters." }
      val cleanEmail = email.trim().ifEmpty { "teacher@vidyasagar.edu" }.take(150)

      val payload =
        mapOf(
          "userId" to verifiedUid,
          "fullName" to cleanName,
          "email" to cleanEmail,
          "subject" to subject?.trim()?.takeIf { it.isNotBlank() }?.take(100),
          "gender" to gender.name,
          "photoUrl" to photoUrl?.takeIf { it.isNotBlank() }?.take(65536),
          "assignedClassIds" to emptyList<String>(),
          "accessCodeHash" to codeHash,
          "createdAt" to FieldValue.serverTimestamp(),
          "updatedAt" to FieldValue.serverTimestamp(),
        ).filterValues { it != null } as Map<String, Any>

      db.collection("teachers").document(verifiedUid).set(payload).await()
      // Import any pre-assigned classes if Admin pre-added this teacher's email earlier
      val matchingInvites =
        db.collection("teachers")
          .get()
          .await()
          .toObjects(TeacherUser::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
          .filter { it.id != verifiedUid && it.email.equals(cleanEmail, ignoreCase = true) }
      if (matchingInvites.isNotEmpty()) {
        val mergedClasses = matchingInvites.flatMap { it.assignedClassIds }.distinct().take(24)
        val mergedSubject =
          subject?.trim()?.takeIf { it.isNotBlank() }
            ?: matchingInvites.firstNotNullOfOrNull { it.subject?.takeIf(String::isNotBlank) }
        if (mergedClasses.isNotEmpty() || mergedSubject != null) {
          val updateMap =
            mapOf(
              "assignedClassIds" to mergedClasses.ifEmpty { null },
              "subject" to mergedSubject?.take(100),
              "updatedAt" to FieldValue.serverTimestamp(),
            ).filterValues { it != null } as Map<String, Any>
          db.collection("teachers").document(verifiedUid).update(updateMap).await()
        }
      }
      seedDefaultClassesIfNeeded(verifiedUid)
      val snap = db.collection("teachers").document(verifiedUid).get().await()
      val created =
        snap.toObject(TeacherUser::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
          ?: TeacherUser(id = verifiedUid, userId = verifiedUid, fullName = cleanName, email = cleanEmail)
      Result.success(created)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, path)
      Result.failure(e)
    }
  }

  suspend fun registerStudent(
    fullName: String,
    rollNumber: String,
    classLevel: Int,
    section: String,
    gender: Gender,
    photoUrl: String?,
    existingClass: SchoolClass? = null,
  ): Result<StudentProfile> {
    val uid = auth.currentUser?.uid
    val path = "students/${uid ?: "unauthenticated"}"
    return try {
      val verifiedUid = requireUserId()
      val cleanName = fullName.trim().take(100)
      val cleanRoll = rollNumber.trim().take(30)
      val cleanSection = section.trim().uppercase().ifEmpty { "A" }.take(10)
      require(cleanName.length >= 2) { "Full name must be at least 2 characters." }
      require(cleanRoll.isNotEmpty()) { "Roll number is required." }
      require(classLevel in 1..12) { "Class must be between 1 and 12." }

      val targetClassId = existingClass?.id ?: "class_${classLevel}_${cleanSection}"
      val targetClassName = existingClass?.name ?: "Class $classLevel"
      if (existingClass == null) {
        val classRef = db.collection("classes").document(targetClassId)
        val classSnap = classRef.get().await()
        if (!classSnap.exists()) {
          val tier = ClassTier.fromLevel(classLevel).name
          val mode = AttendanceMode.fromLevel(classLevel).name
          val classPayload =
            mapOf(
              "name" to targetClassName,
              "level" to classLevel.toLong(),
              "section" to cleanSection,
              "tier" to tier,
              "attendanceMode" to mode,
              "assignedTeacherIds" to emptyList<String>(),
              "createdBy" to verifiedUid,
              "createdAt" to FieldValue.serverTimestamp(),
              "updatedAt" to FieldValue.serverTimestamp(),
            )
          classRef.set(classPayload).await()
        }
      }

      val studentEmail = auth.currentUser?.email?.trim()?.takeIf { it.isNotEmpty() }?.take(150)
      val payload =
        mapOf(
          "userId" to verifiedUid,
          "fullName" to cleanName,
          "rollNumber" to cleanRoll,
          "classId" to targetClassId,
          "className" to targetClassName,
          "classLevel" to classLevel.toLong(),
          "section" to cleanSection,
          "gender" to gender.name,
          "email" to studentEmail,
          "photoUrl" to photoUrl?.takeIf { it.isNotBlank() }?.take(65536),
          "createdAt" to FieldValue.serverTimestamp(),
          "updatedAt" to FieldValue.serverTimestamp(),
        ).filterValues { it != null } as Map<String, Any>

      db.collection("students").document(verifiedUid).set(payload).await()
      val snap = db.collection("students").document(verifiedUid).get().await()
      val created =
        snap.toObject(StudentProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
          ?: StudentProfile(
            id = verifiedUid,
            userId = verifiedUid,
            fullName = cleanName,
            rollNumber = cleanRoll,
            classId = targetClassId,
            className = targetClassName,
            classLevel = classLevel.toLong(),
            section = cleanSection,
            gender = gender.name,
            email = studentEmail,
            photoUrl = photoUrl,
          )
      Result.success(created)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, path)
      Result.failure(e)
    }
  }

  suspend fun updateStudentPhoto(studentId: String, photoUrl: String): Result<Unit> {
    val path = "students/$studentId"
    return try {
      requireUserId()
      require(studentId.isNotBlank()) { "Student ID cannot be blank" }
      require(photoUrl.isNotBlank() && photoUrl.length <= 65536) { "Invalid photo URL" }
      db.collection("students").document(studentId)
        .update(mapOf("photoUrl" to photoUrl, "updatedAt" to FieldValue.serverTimestamp()))
        .await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, path)
      Result.failure(e)
    }
  }

  suspend fun updateTeacherPhoto(teacherId: String, photoUrl: String): Result<Unit> {
    val path = "teachers/$teacherId"
    return try {
      requireUserId()
      require(teacherId.isNotBlank() && photoUrl.isNotBlank() && photoUrl.length <= 65536)
      db.collection("teachers").document(teacherId)
        .update(mapOf("photoUrl" to photoUrl, "updatedAt" to FieldValue.serverTimestamp()))
        .await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, path)
      Result.failure(e)
    }
  }

  // --- Classes ---

  suspend fun seedDefaultClassesIfNeeded(actorUid: String): Result<Unit> {
    return try {
      val existingSnap = db.collection("classes").get().await()
      val existingLevels =
        existingSnap.documents.mapNotNull { it.getLong("level")?.toInt() }.toSet()
      val existingIds = existingSnap.documents.map { it.id }.toSet()
      val batch = db.batch()
      var hasWrites = false
      for (level in 1..12) {
        val classId = "class_${level}_A"
        if (level !in existingLevels && classId !in existingIds) {
          val docRef = db.collection("classes").document(classId)
          val payload =
            mapOf(
              "name" to "Class $level",
              "level" to level.toLong(),
              "section" to "A",
              "tier" to ClassTier.fromLevel(level).name,
              "attendanceMode" to AttendanceMode.fromLevel(level).name,
              "assignedTeacherIds" to emptyList<String>(),
              "createdBy" to actorUid,
              "createdAt" to FieldValue.serverTimestamp(),
              "updatedAt" to FieldValue.serverTimestamp(),
            )
          batch.set(docRef, payload)
          hasWrites = true
        }
      }
      if (hasWrites) {
        batch.commit().await()
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, "classes")
      Result.failure(e)
    }
  }

  fun observeClasses(): Flow<List<SchoolClass>> = flow {
    val uid = requireUserId()
    emitAll(
      db.collection("classes")
        .snapshots()
        .map { snap ->
          snap.toObjects(SchoolClass::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            .sortedWith(compareBy({ it.level }, { it.section }))
        }
        .logFirestoreErrors(uid, OperationType.LIST, "classes")
    )
  }

  suspend fun createClass(
    name: String,
    level: Int,
    section: String,
    assignedTeacherIds: List<String>,
  ): Result<Unit> {
    return try {
      val uid = requireUserId()
      val cleanSection = section.trim().uppercase().replace(Regex("[^A-Za-z0-9]"), "").ifEmpty { "A" }.take(10)
      val cleanName = name.trim().ifEmpty { "Class $level" }.take(60)
      require(level in 1..12) { "Class level must be between 1 and 12" }
      val classId = "class_${level}_$cleanSection"
      val docRef = db.collection("classes").document(classId)
      if (docRef.get().await().exists()) {
        return Result.failure(IllegalArgumentException("$cleanName • Sec $cleanSection already exists."))
      }
      val payload =
        mapOf(
          "name" to cleanName,
          "level" to level.toLong(),
          "section" to cleanSection,
          "tier" to ClassTier.fromLevel(level).name,
          "attendanceMode" to AttendanceMode.fromLevel(level).name,
          "assignedTeacherIds" to assignedTeacherIds.take(20),
          "createdBy" to uid,
          "createdAt" to FieldValue.serverTimestamp(),
          "updatedAt" to FieldValue.serverTimestamp(),
        )
      docRef.set(payload).await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, "classes")
      Result.failure(e)
    }
  }

  suspend fun updateClass(
    classId: String,
    name: String,
    level: Int,
    section: String,
    assignedTeacherIds: List<String>,
  ): Result<Unit> {
    val path = "classes/$classId"
    return try {
      requireUserId()
      require(classId.isNotBlank() && level in 1..12)
      val cleanSection = section.trim().uppercase().ifEmpty { "A" }.take(10)
      val cleanName = name.trim().ifEmpty { "Class $level" }.take(60)
      db.collection("classes").document(classId)
        .update(
          mapOf(
            "name" to cleanName,
            "level" to level.toLong(),
            "section" to cleanSection,
            "tier" to ClassTier.fromLevel(level).name,
            "attendanceMode" to AttendanceMode.fromLevel(level).name,
            "assignedTeacherIds" to assignedTeacherIds.take(20),
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        )
        .await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, path)
      Result.failure(e)
    }
  }

  suspend fun deleteClass(classId: String): Result<Unit> {
    val path = "classes/$classId"
    return try {
      requireUserId()
      require(classId.isNotBlank())
      db.collection("classes").document(classId).delete().await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.DELETE, path)
      Result.failure(e)
    }
  }

  // --- Students & Teachers ---

  fun observeClassStudents(classId: String): Flow<List<StudentProfile>> = flow {
    val uid = requireUserId()
    emitAll(
      db.collection("students")
        .whereEqualTo("classId", classId)
        .snapshots()
        .map { snap ->
          snap.toObjects(StudentProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            .sortedBy { it.rollNumber }
        }
        .logFirestoreErrors(uid, OperationType.LIST, "students?classId=$classId")
    )
  }

  fun observeAllStudents(): Flow<List<StudentProfile>> = flow {
    val uid = requireUserId()
    emitAll(
      db.collection("students")
        .snapshots()
        .map { snap ->
          snap.toObjects(StudentProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            .sortedWith(compareBy({ it.classLevel }, { it.section }, { it.rollNumber }))
        }
        .logFirestoreErrors(uid, OperationType.LIST, "students")
    )
  }

  suspend fun adminCreateStudent(
    fullName: String,
    rollNumber: String,
    schoolClass: SchoolClass,
    gender: Gender,
  ): Result<Unit> {
    return try {
      requireUserId()
      val cleanName = fullName.trim().take(100)
      val cleanRoll = rollNumber.trim().take(30)
      require(cleanName.length >= 2 && cleanRoll.isNotEmpty())
      val duplicateExists =
        db.collection("students")
          .whereEqualTo("classId", schoolClass.id)
          .get()
          .await()
          .documents
          .any { it.getString("rollNumber")?.trim().equals(cleanRoll, ignoreCase = true) }
      if (duplicateExists) {
        return Result.failure(
          IllegalArgumentException("Roll number $cleanRoll already exists in ${schoolClass.displayTitle()}.")
        )
      }
      val docRef = db.collection("students").document()
      val payload =
        mapOf(
          "userId" to docRef.id,
          "fullName" to cleanName,
          "rollNumber" to cleanRoll,
          "classId" to schoolClass.id,
          "className" to schoolClass.name,
          "classLevel" to schoolClass.level,
          "section" to schoolClass.section,
          "gender" to gender.name,
          "createdAt" to FieldValue.serverTimestamp(),
          "updatedAt" to FieldValue.serverTimestamp(),
        )
      docRef.set(payload).await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, "students")
      Result.failure(e)
    }
  }

  suspend fun adminUpdateStudent(
    studentId: String,
    fullName: String,
    rollNumber: String,
    schoolClass: SchoolClass,
    gender: Gender,
  ): Result<Unit> {
    val path = "students/$studentId"
    return try {
      requireUserId()
      require(studentId.isNotBlank() && fullName.trim().length >= 2 && rollNumber.trim().isNotEmpty())
      db.collection("students").document(studentId)
        .update(
          mapOf(
            "fullName" to fullName.trim().take(100),
            "rollNumber" to rollNumber.trim().take(30),
            "classId" to schoolClass.id,
            "className" to schoolClass.name,
            "classLevel" to schoolClass.level,
            "section" to schoolClass.section,
            "gender" to gender.name,
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        )
        .await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, path)
      Result.failure(e)
    }
  }

  suspend fun deleteStudent(studentId: String): Result<Unit> {
    val path = "students/$studentId"
    return try {
      requireUserId()
      db.collection("students").document(studentId).delete().await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.DELETE, path)
      Result.failure(e)
    }
  }

  fun observeAllTeachers(): Flow<List<TeacherUser>> = flow {
    val uid = requireUserId()
    emitAll(
      db.collection("teachers")
        .snapshots()
        .map { snap ->
          snap.toObjects(TeacherUser::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            .sortedBy { it.fullName }
        }
        .logFirestoreErrors(uid, OperationType.LIST, "teachers")
    )
  }

  suspend fun adminCreateTeacher(
    fullName: String,
    email: String,
    subject: String?,
    gender: Gender,
    assignedClassIds: List<String>,
  ): Result<Unit> {
    return try {
      requireUserId()
      val cleanName = fullName.trim().take(100)
      val cleanEmail = email.trim().take(150)
      require(cleanName.length >= 2 && cleanEmail.length >= 3)
      val duplicateExists =
        db.collection("teachers")
          .get()
          .await()
          .documents
          .any { it.getString("email")?.trim().equals(cleanEmail, ignoreCase = true) }
      if (duplicateExists) {
        return Result.failure(
          IllegalArgumentException("A teacher with email $cleanEmail already exists.")
        )
      }
      val docRef = db.collection("teachers").document()
      val payload =
        mapOf(
          "userId" to docRef.id,
          "fullName" to cleanName,
          "email" to cleanEmail,
          "subject" to subject?.trim()?.takeIf { it.isNotBlank() }?.take(100),
          "gender" to gender.name,
          "assignedClassIds" to assignedClassIds.take(24),
          "createdAt" to FieldValue.serverTimestamp(),
          "updatedAt" to FieldValue.serverTimestamp(),
        ).filterValues { it != null } as Map<String, Any>
      docRef.set(payload).await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, "teachers")
      Result.failure(e)
    }
  }

  suspend fun adminAssignTeacherClasses(
    teacherId: String,
    assignedClassIds: List<String>,
  ): Result<Unit> {
    val path = "teachers/$teacherId"
    return try {
      requireUserId()
      db.collection("teachers").document(teacherId)
        .update(
          mapOf(
            "assignedClassIds" to assignedClassIds.take(24),
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        )
        .await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, path)
      Result.failure(e)
    }
  }

  suspend fun deleteTeacher(teacherId: String): Result<Unit> {
    val path = "teachers/$teacherId"
    return try {
      requireUserId()
      db.collection("teachers").document(teacherId).delete().await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.DELETE, path)
      Result.failure(e)
    }
  }

  // --- Role Management (Admin Only) ---

  fun observeAllAdmins(): Flow<List<AdminUser>> = flow {
    val uid = requireUserId()
    emitAll(
      db.collection("admins")
        .snapshots()
        .map { snap ->
          snap.toObjects(AdminUser::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            .sortedBy { it.fullName }
        }
        .logFirestoreErrors(uid, OperationType.LIST, "admins")
    )
  }

  suspend fun adminAddAdmin(fullName: String, email: String): Result<Unit> {
    return try {
      requireUserId()
      val cleanName = fullName.trim().take(100)
      val cleanEmail = email.trim().take(150)
      require(cleanName.length >= 2) { "Admin full name must be at least 2 characters." }
      require(cleanEmail.length >= 3 && cleanEmail.contains("@")) { "Enter a valid Google email." }
      val duplicateExists =
        db.collection("admins")
          .get()
          .await()
          .documents
          .any { it.getString("email")?.trim().equals(cleanEmail, ignoreCase = true) }
      if (duplicateExists) {
        return Result.failure(
          IllegalArgumentException("An Admin with email $cleanEmail already exists.")
        )
      }
      val docRef = db.collection("admins").document()
      val payload =
        mapOf(
          "userId" to docRef.id,
          "fullName" to cleanName,
          "email" to cleanEmail,
          "createdAt" to FieldValue.serverTimestamp(),
          "updatedAt" to FieldValue.serverTimestamp(),
        )
      docRef.set(payload).await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, "admins")
      Result.failure(e)
    }
  }

  suspend fun adminRemoveAdmin(targetAdminId: String, currentAdminId: String): Result<Unit> {
    val path = "admins/$targetAdminId"
    return try {
      requireUserId()
      if (targetAdminId == currentAdminId) {
        return Result.failure(IllegalArgumentException("You cannot remove your own active Admin account."))
      }
      db.collection("admins").document(targetAdminId).delete().await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.DELETE, path)
      Result.failure(e)
    }
  }

  suspend fun demoteAdminToTeacher(
    targetAdmin: AdminUser,
    currentAdminId: String,
    gender: Gender = Gender.MALE,
    subject: String? = null,
  ): Result<Unit> {
    val path = "admins/${targetAdmin.id}"
    return try {
      requireUserId()
      if (targetAdmin.id == currentAdminId) {
        return Result.failure(IllegalArgumentException("You cannot demote your own active Admin account."))
      }
      val teacherRef = db.collection("teachers").document(targetAdmin.id)
      val adminRef = db.collection("admins").document(targetAdmin.id)
      val payload =
        mapOf(
          "userId" to targetAdmin.userId.ifBlank { targetAdmin.id },
          "fullName" to targetAdmin.fullName.trim().ifEmpty { "Faculty Member" }.take(100),
          "email" to targetAdmin.email.trim().ifEmpty { "teacher@vidyasagar.edu" }.take(150),
          "subject" to subject?.trim()?.takeIf { it.isNotEmpty() }?.take(100),
          "gender" to gender.name,
          "photoUrl" to targetAdmin.photoUrl?.takeIf { it.isNotBlank() }?.take(65536),
          "assignedClassIds" to emptyList<String>(),
          "createdAt" to FieldValue.serverTimestamp(),
          "updatedAt" to FieldValue.serverTimestamp(),
        ).filterValues { it != null } as Map<String, Any>

      val batch = db.batch()
      batch.set(teacherRef, payload)
      batch.delete(adminRef)
      batch.commit().await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, path)
      Result.failure(e)
    }
  }

  suspend fun promoteTeacherToAdmin(teacher: TeacherUser): Result<Unit> {
    val path = "teachers/${teacher.id}"
    return try {
      requireUserId()
      val adminRef = db.collection("admins").document(teacher.id)
      val teacherRef = db.collection("teachers").document(teacher.id)
      val payload =
        mapOf(
          "userId" to teacher.userId.ifBlank { teacher.id },
          "fullName" to teacher.fullName.trim().ifEmpty { "Institute Admin" }.take(100),
          "email" to teacher.email.trim().ifEmpty { "admin@vidyasagar.edu" }.take(150),
          "photoUrl" to teacher.photoUrl?.takeIf { it.isNotBlank() }?.take(65536),
          "createdAt" to FieldValue.serverTimestamp(),
          "updatedAt" to FieldValue.serverTimestamp(),
        ).filterValues { it != null } as Map<String, Any>

      val batch = db.batch()
      batch.set(adminRef, payload)
      batch.delete(teacherRef)
      batch.commit().await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, path)
      Result.failure(e)
    }
  }

  suspend fun promoteStudentToTeacher(
    student: StudentProfile,
    emailOverride: String? = null,
    subject: String? = null,
  ): Result<Unit> {
    val path = "students/${student.id}"
    return try {
      requireUserId()
      val resolvedEmail =
        emailOverride?.trim()?.takeIf { it.length >= 3 }
          ?: student.email?.trim()?.takeIf { it.length >= 3 }
          ?: "${student.rollNumber.lowercase().replace(Regex("[^a-z0-9]"), "")}@vidyasagar.edu"
      val teacherRef = db.collection("teachers").document(student.id)
      val studentRef = db.collection("students").document(student.id)
      val payload =
        mapOf(
          "userId" to student.userId.ifBlank { student.id },
          "fullName" to student.fullName.trim().ifEmpty { "Institute Teacher" }.take(100),
          "email" to resolvedEmail.take(150),
          "subject" to subject?.trim()?.takeIf { it.isNotEmpty() }?.take(100),
          "gender" to student.genderEnum().name,
          "photoUrl" to student.photoUrl?.takeIf { it.isNotBlank() }?.take(65536),
          "assignedClassIds" to emptyList<String>(),
          "createdAt" to FieldValue.serverTimestamp(),
          "updatedAt" to FieldValue.serverTimestamp(),
        ).filterValues { it != null } as Map<String, Any>

      val batch = db.batch()
      batch.set(teacherRef, payload)
      batch.delete(studentRef)
      batch.commit().await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, path)
      Result.failure(e)
    }
  }

  // --- Attendance Sessions (Daily OTP & Manual) ---

  fun observeTodayClassSession(classId: String, dateKey: String): Flow<AttendanceSession?> = flow {
    val uid = requireUserId()
    val sessionId = "${classId}_${dateKey}"
    emitAll(
      db.collection("attendance_sessions")
        .whereEqualTo("classId", classId)
        .whereEqualTo("dateKey", dateKey)
        .snapshots()
        .map { snap ->
          snap.toObjects(AttendanceSession::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            .firstOrNull { it.id == sessionId || it.classId == classId }
        }
        .logFirestoreErrors(uid, OperationType.LIST, "attendance_sessions")
    )
  }

  fun observeAllSessions(): Flow<List<AttendanceSession>> = flow {
    val uid = requireUserId()
    emitAll(
      db.collection("attendance_sessions")
        .snapshots()
        .map { snap ->
          snap.toObjects(AttendanceSession::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            .sortedByDescending { it.dateKey }
        }
        .logFirestoreErrors(uid, OperationType.LIST, "attendance_sessions")
    )
  }

  suspend fun openOrGetDailySession(
    schoolClass: SchoolClass,
    teacherUid: String,
    teacherName: String,
    dateKey: String = DateKeyUtils.todayKey(),
  ): Result<AttendanceSession> {
    val sessionId = "${schoolClass.id}_${dateKey}"
    val path = "attendance_sessions/$sessionId"
    return try {
      requireUserId()
      val ref = db.collection("attendance_sessions").document(sessionId)
      val existing = ref.get().await()
      if (existing.exists()) {
        val session =
          existing.toObject(
            AttendanceSession::class.java,
            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
          )
        if (session != null) return Result.success(session)
      }
      val mode = schoolClass.modeEnum()
      val otp = if (mode == AttendanceMode.OTP) Random.nextInt(1000, 10000).toString() else ""
      val expiresAt = DateKeyUtils.endOfTodayEpochMs()
      val payload =
        mapOf(
          "classId" to schoolClass.id,
          "className" to schoolClass.displayTitle(),
          "dateKey" to dateKey,
          "attendanceMode" to mode.name,
          "otpCode" to otp,
          "status" to SessionStatus.OPEN.name,
          "teacherId" to teacherUid,
          "teacherName" to teacherName.trim().ifEmpty { "Faculty" }.take(100),
          "expiresAtEpochMs" to expiresAt,
          "autoAbsentProcessed" to false,
          "createdAt" to FieldValue.serverTimestamp(),
          "updatedAt" to FieldValue.serverTimestamp(),
        )
      ref.set(payload).await()
      val created =
        ref.get().await().toObject(
          AttendanceSession::class.java,
          DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
        )
          ?: AttendanceSession(
            id = sessionId,
            classId = schoolClass.id,
            className = schoolClass.displayTitle(),
            dateKey = dateKey,
            attendanceMode = mode.name,
            otpCode = otp,
            status = SessionStatus.OPEN.name,
            teacherId = teacherUid,
            teacherName = teacherName,
            expiresAtEpochMs = expiresAt,
          )
      Result.success(created)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, path)
      Result.failure(e)
    }
  }

  suspend fun closeSessionAndAutoAbsent(
    session: AttendanceSession,
    classStudents: List<StudentProfile>,
    existingRecordsForDay: List<AttendanceRecord>,
    markerUid: String,
    markerName: String,
  ): Result<Int> {
    val path = "attendance_sessions/${session.id}"
    return try {
      requireUserId()
      // Fetch authoritative server-fresh daily records to avoid overwriting a just-submitted OTP
      val freshMarkedIds =
        db.collection("attendance_records")
          .whereEqualTo("classId", session.classId)
          .whereEqualTo("dateKey", session.dateKey)
          .get()
          .await()
          .documents
          .mapNotNull { it.getString("studentId") }
          .toSet()
      val markedStudentIds = existingRecordsForDay.map { it.studentId }.toSet() + freshMarkedIds
      val missingStudents = classStudents.filter { it.id !in markedStudentIds }

      val writeOps = mutableListOf<(com.google.firebase.firestore.WriteBatch) -> Unit>()
      val sessionRef = db.collection("attendance_sessions").document(session.id)
      writeOps.add { batch ->
        batch.update(
          sessionRef,
          mapOf(
            "status" to SessionStatus.CLOSED.name,
            "autoAbsentProcessed" to true,
            "updatedAt" to FieldValue.serverTimestamp(),
          ),
        )
      }

      val monthKey = session.dateKey.take(7)
      val yearKey = session.dateKey.take(4)
      for (student in missingStudents) {
        val recordId = "${session.classId}_${session.dateKey}_${student.id}"
        val recordRef = db.collection("attendance_records").document(recordId)
        val recordPayload =
          mapOf(
            "studentId" to student.id,
            "studentName" to student.fullName.take(100),
            "rollNumber" to student.rollNumber.take(30),
            "classId" to session.classId,
            "className" to session.className,
            "dateKey" to session.dateKey,
            "monthKey" to monthKey,
            "yearKey" to yearKey,
            "status" to AttendanceStatus.ABSENT.name,
            "method" to AttendanceMethod.AUTO_ABSENT.name,
            "sessionId" to session.id,
            "markedByUid" to markerUid,
            "markedByName" to markerName.ifEmpty { "System Auto-Absent" }.take(100),
            "notes" to "Auto-marked absent when session closed",
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        writeOps.add { batch -> batch.set(recordRef, recordPayload) }
      }
      commitChunkedWrites(writeOps)
      Result.success(missingStudents.size)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, path)
      Result.failure(e)
    }
  }

  // --- Attendance Records (Manual, OTP, Override) ---

  fun observeStudentAttendance(studentId: String): Flow<List<AttendanceRecord>> = flow {
    val uid = requireUserId()
    emitAll(
      db.collection("attendance_records")
        .whereEqualTo("studentId", studentId)
        .snapshots()
        .map { snap ->
          snap.toObjects(AttendanceRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            .sortedByDescending { it.dateKey }
        }
        .logFirestoreErrors(uid, OperationType.LIST, "attendance_records?studentId=$studentId")
    )
  }

  fun observeClassAttendance(classId: String): Flow<List<AttendanceRecord>> = flow {
    val uid = requireUserId()
    emitAll(
      db.collection("attendance_records")
        .whereEqualTo("classId", classId)
        .snapshots()
        .map { snap ->
          snap.toObjects(AttendanceRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            .sortedByDescending { it.dateKey }
        }
        .logFirestoreErrors(uid, OperationType.LIST, "attendance_records?classId=$classId")
    )
  }

  fun observeAllAttendanceRecords(): Flow<List<AttendanceRecord>> = flow {
    val uid = requireUserId()
    emitAll(
      db.collection("attendance_records")
        .snapshots()
        .map { snap ->
          snap.toObjects(AttendanceRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            .sortedByDescending { it.dateKey }
        }
        .logFirestoreErrors(uid, OperationType.LIST, "attendance_records")
    )
  }

  suspend fun markOrOverrideAttendance(
    student: StudentProfile,
    classId: String,
    className: String,
    dateKey: String,
    sessionId: String,
    status: AttendanceStatus,
    method: AttendanceMethod,
    markerUid: String,
    markerName: String,
    notes: String? = null,
  ): Result<Unit> {
    val recordId = "${classId}_${dateKey}_${student.id}"
    val path = "attendance_records/$recordId"
    return try {
      requireUserId()
      val docRef = db.collection("attendance_records").document(recordId)
      val existing = docRef.get().await()
      if (existing.exists()) {
        val updateMap =
          mapOf(
            "status" to status.name,
            "method" to method.name,
            "markedByUid" to markerUid,
            "markedByName" to markerName.trim().ifEmpty { "Faculty" }.take(100),
            "notes" to notes?.trim()?.takeIf { it.isNotEmpty() }?.take(300),
            "updatedAt" to FieldValue.serverTimestamp(),
          ).filterValues { it != null } as Map<String, Any>
        docRef.update(updateMap).await()
      } else {
        val createMap =
          mapOf(
            "studentId" to student.id,
            "studentName" to student.fullName.take(100),
            "rollNumber" to student.rollNumber.take(30),
            "classId" to classId,
            "className" to className.take(60),
            "dateKey" to dateKey,
            "monthKey" to dateKey.take(7),
            "yearKey" to dateKey.take(4),
            "status" to status.name,
            "method" to method.name,
            "sessionId" to sessionId,
            "markedByUid" to markerUid,
            "markedByName" to markerName.trim().ifEmpty { "Faculty" }.take(100),
            "notes" to notes?.trim()?.takeIf { it.isNotEmpty() }?.take(300),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
          ).filterValues { it != null } as Map<String, Any>
        docRef.set(createMap).await()
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, path)
      Result.failure(e)
    }
  }

  suspend fun submitStudentOtpAttendance(
    student: StudentProfile,
    enteredOtp: String,
    dateKey: String = DateKeyUtils.todayKey(),
  ): OtpSubmissionOutcome {
    val uid = auth.currentUser?.uid.orEmpty()
    val sessionId = "${student.classId}_${dateKey}"
    val recordId = "${student.classId}_${dateKey}_${uid.ifEmpty { student.id }}"
    val path = "attendance_records/$recordId"
    val studentClassLabel = "${student.className} • Sec ${student.section} (${student.classId})"

    var sessionSummary = "$sessionId (Not checked)"
    var ruleStage = "Initial validation"

    fun outcome(
      success: Boolean,
      message: String,
      writeResult: String,
      failureReason: String,
    ): OtpSubmissionOutcome {
      val diag =
        OtpSubmissionDiagnostics(
          studentUid = uid.ifEmpty { "UNAUTHENTICATED" },
          studentRole = "STUDENT",
          studentClass = studentClassLabel,
          activeOtpSession = sessionSummary,
          firestoreWriteResult = writeResult,
          securityRuleMatch = ruleStage,
          permissionFailureReason = failureReason,
        )
      Log.i(
        "OtpDiagnostics",
        "uid=${diag.studentUid} role=${diag.studentRole} class=${diag.studentClass} " +
          "session=${diag.activeOtpSession} result=${diag.firestoreWriteResult} " +
          "rule=${diag.securityRuleMatch} reason=${diag.permissionFailureReason}",
      )
      return OtpSubmissionOutcome(success = success, message = message, diagnostics = diag)
    }

    return try {
      if (uid.isEmpty()) {
        return outcome(
          success = false,
          message = "You must be signed in with Google to submit OTP.",
          writeResult = "BLOCKED_UNAUTHENTICATED",
          failureReason = "FirebaseAuth currentUser is null",
        )
      }

      val cleanOtp = enteredOtp.trim()
      if (!cleanOtp.matches(Regex("^\\d{4}$"))) {
        return outcome(
          success = false,
          message = "Please enter a valid 4-digit OTP.",
          writeResult = "VALIDATION_ERROR",
          failureReason = "OTP format invalid",
        )
      }

      ruleStage = "attendance_records/{recordId} allow get (non-existent check)"
      val existingRecord = db.collection("attendance_records").document(recordId).get().await()
      if (existingRecord.exists()) {
        return outcome(
          success = false,
          message = "Attendance already submitted for today.",
          writeResult = "ALREADY_EXISTS",
          failureReason = "Duplicate daily OTP submission blocked",
        )
      }

      ruleStage = "attendance_sessions/{sessionId} allow get"
      val sessionSnap = db.collection("attendance_sessions").document(sessionId).get().await()
      if (!sessionSnap.exists()) {
        sessionSummary = "$sessionId (Missing)"
        return outcome(
          success = false,
          message = "No attendance session has been opened for today yet.",
          writeResult = "SESSION_NOT_FOUND",
          failureReason = "No active OTP session document for $dateKey",
        )
      }
      val session =
        sessionSnap.toObject(
          AttendanceSession::class.java,
          DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
        )
          ?: return outcome(
            success = false,
            message = "Unable to read today's session.",
            writeResult = "SESSION_PARSE_ERROR",
            failureReason = "Session deserialization returned null",
          )

      sessionSummary =
        "${session.id} (mode=${session.attendanceMode}, status=${session.status}, date=${session.dateKey})"

      val now = System.currentTimeMillis()
      if (session.statusEnum() != SessionStatus.OPEN || now > session.expiresAtEpochMs) {
        return outcome(
          success = false,
          message = "Today's OTP session has expired or closed.",
          writeResult = "SESSION_CLOSED_OR_EXPIRED",
          failureReason = "status=${session.status}, expired=${now > session.expiresAtEpochMs}",
        )
      }
      if (session.otpCode != cleanOtp) {
        return outcome(
          success = false,
          message = "Incorrect OTP. Please check the classroom board.",
          writeResult = "OTP_MISMATCH",
          failureReason = "Entered OTP does not match active class OTP",
        )
      }

      ruleStage =
        "attendance_records/{recordId} allow create (isValidOtpSubmission + isSameClassStudent)"
      val payload =
        mapOf(
          "studentId" to uid,
          "studentName" to student.fullName.trim().ifEmpty { "Student" }.take(100),
          "rollNumber" to student.rollNumber.trim().ifEmpty { "00" }.take(30),
          "classId" to student.classId,
          "className" to student.className.trim().ifEmpty { "Class ${student.classLevel}" }.take(60),
          "dateKey" to dateKey,
          "monthKey" to dateKey.take(7),
          "yearKey" to dateKey.take(4),
          "status" to AttendanceStatus.PRESENT.name,
          "method" to AttendanceMethod.OTP.name,
          "sessionId" to session.id,
          "markedByUid" to uid,
          "markedByName" to student.fullName.trim().ifEmpty { "Student" }.take(100),
          "createdAt" to FieldValue.serverTimestamp(),
          "updatedAt" to FieldValue.serverTimestamp(),
        )
      db.collection("attendance_records").document(recordId).set(payload).await()
      outcome(
        success = true,
        message = "Attendance marked Present for today!",
        writeResult = "SUCCESS ($path)",
        failureReason = "None",
      )
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      val logJson = handleFirestoreError(e, OperationType.WRITE, path)
      val firestoreErr =
        generateSequence<Throwable>(e) { it.cause }
          .filterIsInstance<FirebaseFirestoreException>()
          .firstOrNull()
      val codeLabel = firestoreErr?.code?.name ?: e::class.java.simpleName
      val reason = firestoreErr?.message ?: e.localizedMessage ?: logJson
      outcome(
        success = false,
        message = e.toReadableFirestoreMessage(),
        writeResult = "FAILED ($codeLabel)",
        failureReason = reason,
      )
    }
  }

  // --- Attendance Reports & User Settings ---

  suspend fun saveReportSnapshot(
    reportType: ReportPeriod,
    periodKey: String,
    classId: String,
    className: String,
    totalStudents: Int,
    presentCount: Int,
    absentCount: Int,
    percentage: Float,
  ): Result<Unit> {
    val reportId = "${reportType.name}_${classId}_${periodKey}".replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
    val path = "attendance_reports/$reportId"
    return try {
      val uid = requireUserId()
      val ref = db.collection("attendance_reports").document(reportId)
      val existing = ref.get().await()
      if (existing.exists()) {
        ref.update(
          mapOf(
            "totalStudents" to totalStudents.toLong(),
            "presentCount" to presentCount.toLong(),
            "absentCount" to absentCount.toLong(),
            "attendancePercentage" to percentage.toDouble(),
            "generatedByUid" to uid,
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        ).await()
      } else {
        ref.set(
          mapOf(
            "reportType" to reportType.name,
            "periodKey" to periodKey,
            "classId" to classId,
            "className" to className.take(60),
            "totalStudents" to totalStudents.toLong(),
            "presentCount" to presentCount.toLong(),
            "absentCount" to absentCount.toLong(),
            "attendancePercentage" to percentage.toDouble(),
            "generatedByUid" to uid,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        ).await()
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, path)
      Result.failure(e)
    }
  }

  fun observeUserTheme(uid: String): Flow<ThemeMode?> =
    db.collection("settings").document(uid)
      .snapshots()
      .map { snap ->
        if (!snap.exists()) null
        else {
          val settings =
            snap.toObject(UserSettings::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
          settings?.let { ThemeMode.fromRaw(it.themeMode) }
        }
      }
      .logFirestoreErrors(uid, OperationType.GET, "settings/$uid")

  suspend fun saveUserTheme(
    uid: String,
    themeMode: ThemeMode,
    displayName: String?,
    email: String?,
  ): Result<Unit> {
    val path = "settings/$uid"
    return try {
      val authedUid = requireUserId()
      check(authedUid == uid) { "Cannot update another user's settings." }
      val ref = db.collection("settings").document(uid)
      val existing = ref.get().await()
      if (existing.exists()) {
        val map =
          mapOf(
            "themeMode" to themeMode.name,
            "displayName" to displayName?.trim()?.takeIf { it.isNotEmpty() }?.take(100),
            "email" to email?.trim()?.takeIf { it.isNotEmpty() }?.take(150),
            "updatedAt" to FieldValue.serverTimestamp(),
          ).filterValues { it != null } as Map<String, Any>
        ref.update(map).await()
      } else {
        val map =
          mapOf(
            "userId" to uid,
            "themeMode" to themeMode.name,
            "displayName" to displayName?.trim()?.takeIf { it.isNotEmpty() }?.take(100),
            "email" to email?.trim()?.takeIf { it.isNotEmpty() }?.take(150),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
          ).filterValues { it != null } as Map<String, Any>
        ref.set(map).await()
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, path)
      Result.failure(e)
    }
  }

  // --- Production Database Audit & Reset ---

  private suspend fun commitChunkedWrites(
    ops: List<(com.google.firebase.firestore.WriteBatch) -> Unit>,
  ) {
    if (ops.isEmpty()) return
    ops.chunked(420).forEach { chunk ->
      val batch = db.batch()
      chunk.forEach { it(batch) }
      batch.commit().await()
    }
  }

  private fun isLikelySampleOrTestMarker(vararg fields: String?): Boolean {
    val testMarkers = listOf("example.com", "test@", "sample", "dummy", "attacker", "fake@", "temp_")
    return fields.filterNotNull().any { value ->
      val lower = value.trim().lowercase()
      testMarkers.any { marker -> lower.contains(marker) }
    }
  }

  suspend fun runDatabaseAuditAndReset(
    purgeSampleAndTestData: Boolean,
    adminUid: String,
    adminName: String,
  ): Result<DatabaseAuditReport> {
    return try {
      requireUserId()
      val todayKey = DateKeyUtils.todayKey()
      val nowMs = System.currentTimeMillis()
      val writeOps = mutableListOf<(com.google.firebase.firestore.WriteBatch) -> Unit>()

      // 1. Audit Classes (ensure Class 1..12 exist & fields match tier/mode rules)
      val classesSnap = db.collection("classes").get().await()
      val allClasses =
        classesSnap.toObjects(SchoolClass::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
      val existingLevels = allClasses.map { it.level.toInt() }.toSet()
      val existingClassIds = allClasses.map { it.id }.toSet()
      var seededClasses = 0
      var repairedClasses = 0
      val validClassesById = mutableMapOf<String, SchoolClass>()

      // Fetch Teachers early so we can validate assignedTeacherIds references
      val teachersSnap = db.collection("teachers").get().await()
      val rawTeachers =
        teachersSnap.toObjects(TeacherUser::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)

      // Deduplicate Teachers by email & remove sample/test teachers if requested
      val validTeachers = mutableListOf<TeacherUser>()
      val seenTeacherEmails = mutableSetOf<String>()
      var duplicateUsersRemoved = 0
      var purgedTestCount = 0

      val sortedTeachers =
        rawTeachers.sortedByDescending { it.id == it.userId && !it.accessCodeHash.isBlank() }
      for (t in sortedTeachers) {
        val isTest = purgeSampleAndTestData && isLikelySampleOrTestMarker(t.email, t.fullName, t.id)
        val emailKey = t.email.trim().lowercase()
        val isDup = emailKey.isNotEmpty() && !seenTeacherEmails.add(emailKey)
        if (isTest) {
          purgedTestCount++
          writeOps.add { it.delete(db.collection("teachers").document(t.id)) }
        } else if (isDup) {
          duplicateUsersRemoved++
          writeOps.add { it.delete(db.collection("teachers").document(t.id)) }
        } else {
          validTeachers.add(t)
        }
      }
      val validTeacherIds = validTeachers.map { it.id }.toSet()

      // Seed missing Class 1..12
      for (level in 1..12) {
        val defaultId = "class_${level}_A"
        if (level !in existingLevels && defaultId !in existingClassIds) {
          val tier = ClassTier.fromLevel(level)
          val mode = AttendanceMode.fromLevel(level)
          val newCls =
            SchoolClass(
              id = defaultId,
              name = "Class $level",
              level = level.toLong(),
              section = "A",
              tier = tier.name,
              attendanceMode = mode.name,
              assignedTeacherIds = emptyList(),
              createdBy = adminUid,
            )
          validClassesById[defaultId] = newCls
          seededClasses++
          writeOps.add {
            it.set(
              db.collection("classes").document(defaultId),
              mapOf(
                "name" to "Class $level",
                "level" to level.toLong(),
                "section" to "A",
                "tier" to tier.name,
                "attendanceMode" to mode.name,
                "assignedTeacherIds" to emptyList<String>(),
                "createdBy" to adminUid,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
              ),
            )
          }
        }
      }

      for (cls in allClasses) {
        val lvl = cls.level.toInt()
        val isInvalid = lvl !in 1..12 || cls.name.isBlank() ||
          (purgeSampleAndTestData && isLikelySampleOrTestMarker(cls.name, cls.id))
        if (isInvalid) {
          purgedTestCount++
          writeOps.add { it.delete(db.collection("classes").document(cls.id)) }
          continue
        }
        val expectedTier = ClassTier.fromLevel(lvl).name
        val expectedMode = AttendanceMode.fromLevel(lvl).name
        val filteredTeachers = cls.assignedTeacherIds.filter { it in validTeacherIds }
        val needsRepair =
          cls.tier != expectedTier ||
            cls.attendanceMode != expectedMode ||
            filteredTeachers.size != cls.assignedTeacherIds.size
        if (needsRepair) {
          repairedClasses++
          writeOps.add {
            it.update(
              db.collection("classes").document(cls.id),
              mapOf(
                "tier" to expectedTier,
                "attendanceMode" to expectedMode,
                "assignedTeacherIds" to filteredTeachers,
                "updatedAt" to FieldValue.serverTimestamp(),
              ),
            )
          }
        }
        validClassesById[cls.id] =
          cls.copy(tier = expectedTier, attendanceMode = expectedMode, assignedTeacherIds = filteredTeachers)
      }

      // Prune broken assignedClassIds on remaining valid teachers
      for (t in validTeachers) {
        val cleanAssigned = t.assignedClassIds.filter { it in validClassesById }
        if (cleanAssigned.size != t.assignedClassIds.size) {
          writeOps.add {
            it.update(
              db.collection("teachers").document(t.id),
              mapOf(
                "assignedClassIds" to cleanAssigned,
                "updatedAt" to FieldValue.serverTimestamp(),
              ),
            )
          }
        }
      }

      // 2. Audit Admins (deduplicate emails, keep current adminUid intact)
      val adminsSnap = db.collection("admins").get().await()
      val rawAdmins =
        adminsSnap.toObjects(AdminUser::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
          .sortedWith(compareByDescending<AdminUser> { it.id == adminUid }.thenByDescending { it.accessCodeHash.isNotBlank() })
      val seenAdminEmails = mutableSetOf<String>()
      for (a in rawAdmins) {
        if (a.id == adminUid) {
          val k = a.email.trim().lowercase()
          if (k.isNotEmpty()) seenAdminEmails.add(k)
          continue
        }
        val isTest = purgeSampleAndTestData && isLikelySampleOrTestMarker(a.email, a.fullName, a.id)
        val emailKey = a.email.trim().lowercase()
        val isDup = emailKey.isNotEmpty() && !seenAdminEmails.add(emailKey)
        if (isTest) {
          purgedTestCount++
          writeOps.add { it.delete(db.collection("admins").document(a.id)) }
        } else if (isDup) {
          duplicateUsersRemoved++
          writeOps.add { it.delete(db.collection("admins").document(a.id)) }
        }
      }

      // 3. Audit Students (deduplicate by email or class+roll, repair class metadata, purge invalid/test)
      val studentsSnap = db.collection("students").get().await()
      val rawStudents =
        studentsSnap.toObjects(StudentProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
          .sortedByDescending { !it.email.isNullOrBlank() }
      val validStudentsById = mutableMapOf<String, StudentProfile>()
      val seenRollPerClass = mutableSetOf<String>()
      val seenStudentEmails = mutableSetOf<String>()

      for (s in rawStudents) {
        val targetClass = validClassesById[s.classId]
        val isTest =
          purgeSampleAndTestData &&
            isLikelySampleOrTestMarker(s.fullName, s.email, s.rollNumber, s.id)
        val brokenRef = targetClass == null || s.classLevel !in 1L..12L || s.fullName.trim().length < 2
        val rollKey = "${s.classId}::${s.rollNumber.trim().lowercase()}"
        val emailKey = s.email?.trim()?.lowercase().orEmpty()
        val isDupRoll = !seenRollPerClass.add(rollKey)
        val isDupEmail = emailKey.isNotEmpty() && !seenStudentEmails.add(emailKey)

        if (isTest) {
          purgedTestCount++
          writeOps.add { it.delete(db.collection("students").document(s.id)) }
        } else if (brokenRef) {
          purgedTestCount++
          writeOps.add { it.delete(db.collection("students").document(s.id)) }
        } else if (isDupRoll || isDupEmail) {
          duplicateUsersRemoved++
          writeOps.add { it.delete(db.collection("students").document(s.id)) }
        } else {
          if (targetClass != null &&
            (s.className != targetClass.name ||
              s.classLevel != targetClass.level ||
              s.section != targetClass.section)
          ) {
            writeOps.add {
              it.update(
                db.collection("students").document(s.id),
                mapOf(
                  "className" to targetClass.name,
                  "classLevel" to targetClass.level,
                  "section" to targetClass.section,
                  "updatedAt" to FieldValue.serverTimestamp(),
                ),
              )
            }
          }
          validStudentsById[s.id] = s
        }
      }

      // 4. Audit Attendance Records & Sessions
      val recordsSnap = db.collection("attendance_records").get().await()
      val rawRecords =
        recordsSnap.toObjects(AttendanceRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
      val sessionsSnap = db.collection("attendance_sessions").get().await()
      val rawSessions =
        sessionsSnap.toObjects(AttendanceSession::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)

      var invalidRecordsCleaned = 0
      var expiredSessionsClosed = 0
      var autoAbsentCount = 0
      val survivingRecordIds = mutableSetOf<String>()
      val survivingStudentDayKeys = mutableSetOf<String>()

      for (rec in rawRecords) {
        val studentOk = rec.studentId in validStudentsById
        val classOk = rec.classId in validClassesById
        val dateOk = DateKeyUtils.isValidDateKey(rec.dateKey)
        val statusOk = rec.status in listOf(AttendanceStatus.PRESENT.name, AttendanceStatus.ABSENT.name)
        val methodOk =
          rec.method in AttendanceMethod.entries.map { it.name }
        val isTestRec =
          purgeSampleAndTestData &&
            isLikelySampleOrTestMarker(rec.studentName, rec.notes, rec.markedByName)

        if (!studentOk || !classOk || !dateOk || !statusOk || !methodOk || isTestRec) {
          if (isTestRec) purgedTestCount++ else invalidRecordsCleaned++
          writeOps.add { it.delete(db.collection("attendance_records").document(rec.id)) }
        } else {
          survivingRecordIds.add(rec.id)
          survivingStudentDayKeys.add("${rec.classId}_${rec.dateKey}_${rec.studentId}")
        }
      }

      for (sess in rawSessions) {
        val classOk = sess.classId in validClassesById
        val dateOk = DateKeyUtils.isValidDateKey(sess.dateKey)
        val isTestSess =
          purgeSampleAndTestData &&
            (isLikelySampleOrTestMarker(sess.className, sess.teacherName, sess.id) ||
              sess.dateKey < todayKey && sess.statusEnum() == SessionStatus.OPEN)

        if (!classOk || !dateOk || (purgeSampleAndTestData && isTestSess && !validStudentsById.values.any { it.classId == sess.classId })) {
          purgedTestCount++
          writeOps.add { it.delete(db.collection("attendance_sessions").document(sess.id)) }
          continue
        }

        val isExpiredOpen =
          sess.statusEnum() == SessionStatus.OPEN &&
            (sess.dateKey < todayKey || nowMs > sess.expiresAtEpochMs)
        if (isExpiredOpen) {
          expiredSessionsClosed++
          if (purgeSampleAndTestData && sess.dateKey < todayKey) {
            writeOps.add { it.delete(db.collection("attendance_sessions").document(sess.id)) }
          } else {
            writeOps.add {
              it.update(
                db.collection("attendance_sessions").document(sess.id),
                mapOf(
                  "status" to SessionStatus.CLOSED.name,
                  "autoAbsentProcessed" to true,
                  "updatedAt" to FieldValue.serverTimestamp(),
                ),
              )
            }
            if (!sess.autoAbsentProcessed && sess.modeEnum() == AttendanceMode.OTP) {
              val classStudents = validStudentsById.values.filter { it.classId == sess.classId }
              for (stu in classStudents) {
                val recKey = "${sess.classId}_${sess.dateKey}_${stu.id}"
                if (recKey !in survivingStudentDayKeys) {
                  autoAbsentCount++
                  survivingStudentDayKeys.add(recKey)
                  writeOps.add {
                    it.set(
                      db.collection("attendance_records").document(recKey),
                      mapOf(
                        "studentId" to stu.id,
                        "studentName" to stu.fullName.take(100),
                        "rollNumber" to stu.rollNumber.take(30),
                        "classId" to sess.classId,
                        "className" to sess.className.take(60),
                        "dateKey" to sess.dateKey,
                        "monthKey" to sess.dateKey.take(7),
                        "yearKey" to sess.dateKey.take(4),
                        "status" to AttendanceStatus.ABSENT.name,
                        "method" to AttendanceMethod.AUTO_ABSENT.name,
                        "sessionId" to sess.id,
                        "markedByUid" to adminUid,
                        "markedByName" to adminName.ifBlank { "System Auto-Absent" }.take(100),
                        "notes" to "Auto-marked absent for expired OTP session",
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                      ),
                    )
                  }
                }
              }
            }
          }
        }
      }

      // 5. Audit Attendance Reports
      val reportsSnap = db.collection("attendance_reports").get().await()
      val rawReports =
        reportsSnap.toObjects(AttendanceReport::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
      var invalidReportsCleaned = 0
      for (rep in rawReports) {
        val classRefOk = rep.classId == "ALL" || rep.classId in validClassesById
        val validStats = rep.totalStudents >= 0 && rep.presentCount >= 0 && rep.absentCount >= 0
        val isTestRep =
          purgeSampleAndTestData && isLikelySampleOrTestMarker(rep.className, rep.periodKey, rep.id)
        if (!classRefOk || !validStats || isTestRep) {
          invalidReportsCleaned++
          writeOps.add { it.delete(db.collection("attendance_reports").document(rep.id)) }
        }
      }

      commitChunkedWrites(writeOps)

      val summary =
        listOf(
          "Classes verified: ${validClassesById.size} (seeded $seededClasses, repaired $repairedClasses)",
          "Duplicates removed: $duplicateUsersRemoved user record(s)",
          "Expired OTP sessions closed: $expiredSessionsClosed (auto-absent: $autoAbsentCount)",
          "Orphaned/invalid records removed: $invalidRecordsCleaned • Reports cleaned: $invalidReportsCleaned",
          "Test/sample entries purged: $purgedTestCount",
        )

      Result.success(
        DatabaseAuditReport(
          seededClassesCount = seededClasses,
          repairedClassesCount = repairedClasses,
          duplicateUsersRemoved = duplicateUsersRemoved,
          expiredSessionsClosed = expiredSessionsClosed,
          autoAbsentMarkedCount = autoAbsentCount,
          invalidRecordsCleaned = invalidRecordsCleaned,
          invalidReportsCleaned = invalidReportsCleaned,
          purgedTestEntriesCount = purgedTestCount,
          summaryLines = summary,
        )
      )
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, "database_audit")
      Result.failure(e)
    }
  }

  suspend fun performFactoryReset(
    adminUid: String,
    accessCodeInput: String,
    storageCleanup: suspend () -> String,
  ): Result<FactoryResetDiagnostics> {
    return try {
      val verifiedUid = requireUserId()
      require(verifiedUid == adminUid) { "Only the signed-in Administrator can execute Factory Reset." }
      AccessCodeSecurity.verifyAndHash(accessCodeInput)
        ?: return Result.failure(IllegalArgumentException("Invalid Admin Access Code."))

      // 1. Delete uploaded photos/avatars from Firebase Storage (non-fatal if Storage not provisioned)
      val storageStatus = storageCleanup()

      // 2. Delete all data collections (excluding self admin doc until the very end so isAdmin() remains true)
      val deleteOps = mutableListOf<(com.google.firebase.firestore.WriteBatch) -> Unit>()
      val collectionsToWipe =
        listOf(
          "attendance_records",
          "attendance_reports",
          "attendance_sessions",
          "students",
          "teachers",
          "settings",
          "classes",
        )
      for (col in collectionsToWipe) {
        val snap = db.collection(col).get().await()
        snap.documents.forEach { doc ->
          val ref = doc.reference
          deleteOps.add { batch -> batch.delete(ref) }
        }
      }
      commitChunkedWrites(deleteOps)

      // 3. Recreate fresh Class 1 through Class 12 with Section A and empty teacher assignments
      val classCreateOps = mutableListOf<(com.google.firebase.firestore.WriteBatch) -> Unit>()
      for (level in 1..12) {
        val classId = "class_${level}_A"
        val docRef = db.collection("classes").document(classId)
        val payload =
          mapOf(
            "name" to "Class $level",
            "level" to level.toLong(),
            "section" to "A",
            "tier" to ClassTier.fromLevel(level).name,
            "attendanceMode" to AttendanceMode.fromLevel(level).name,
            "assignedTeacherIds" to emptyList<String>(),
            "createdBy" to verifiedUid,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        classCreateOps.add { batch -> batch.set(docRef, payload) }
      }
      commitChunkedWrites(classCreateOps)

      // 4. Delete system_state/install so next launch triggers "Create First Admin"
      val installRef = db.collection("system_state").document("install")
      if (installRef.get().await().exists()) {
        installRef.delete().await()
      }

      // 5. Verify post-wipe counts while isAdmin() is still active
      val teachersCount = db.collection("teachers").get().await().size()
      val studentsCount = db.collection("students").get().await().size()
      val classesCount = db.collection("classes").get().await().size()
      val recordsCount = db.collection("attendance_records").get().await().size()
      val reportsCount = db.collection("attendance_reports").get().await().size()
      val sessionsCount = db.collection("attendance_sessions").get().await().size()

      // 6. Delete all other admins first, then delete the executing admin's doc LAST
      val adminsSnap = db.collection("admins").get().await()
      val otherAdminDeletes: List<(com.google.firebase.firestore.WriteBatch) -> Unit> =
        adminsSnap.documents
          .filter { it.id != verifiedUid }
          .map { doc -> { batch -> batch.delete(doc.reference) } }
      commitChunkedWrites(otherAdminDeletes)

      val selfAdminRef = db.collection("admins").document(verifiedUid)
      if (selfAdminRef.get().await().exists()) {
        selfAdminRef.delete().await()
      }

      val selfStillExists =
        runCatching { selfAdminRef.get().await().exists() }.getOrDefault(false)
      val adminsCount = if (selfStillExists) 1 else 0

      val diagnostics =
        FactoryResetDiagnostics(
          totalAdmins = adminsCount,
          totalTeachers = teachersCount,
          totalStudents = studentsCount,
          totalClasses = classesCount,
          totalAttendanceRecords = recordsCount,
          totalReports = reportsCount,
          totalOtpSessions = sessionsCount,
          storageCleanupStatus = storageStatus,
          executedAtLabel = DateKeyUtils.todayKey(),
        )
      Log.i(
        "FactoryResetDiag",
        "[FactoryResetDiagnostics] Total Admins=$adminsCount | Total Teachers=$teachersCount | " +
          "Total Students=$studentsCount | Total Classes=$classesCount | " +
          "Total Attendance Records=$recordsCount | Total Reports=$reportsCount | " +
          "Total OTP Sessions=$sessionsCount | Storage=$storageStatus",
      )
      Result.success(diagnostics)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, "factory_reset")
      Result.failure(e)
    }
  }
}
