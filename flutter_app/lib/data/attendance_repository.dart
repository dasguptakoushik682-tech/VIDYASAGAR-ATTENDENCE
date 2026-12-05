import 'dart:developer' as developer;
import 'dart:math';
import 'package:cloud_firestore/cloud_firestore.dart';
import 'package:firebase_auth/firebase_auth.dart';
import '../core/security/access_code_security.dart';
import '../core/utils/date_and_report_utils.dart';
import '../core/utils/firestore_error_handler.dart';
import '../firebase_options.dart';
import '../models/models.dart';

class ActionResult<T> {
  final T? data;
  final String? error;

  const ActionResult.success(this.data) : error = null;
  const ActionResult.failure(this.error) : data = null;

  bool get isSuccess => error == null;
}

class AttendanceRepository {
  final FirebaseFirestore _db;
  final FirebaseAuth _auth;
  final Random _random = Random();

  AttendanceRepository({
    FirebaseFirestore? db,
    FirebaseAuth? auth,
  })  : _db = db ?? DefaultFirebaseOptions.firestore,
        _auth = auth ?? FirebaseAuth.instance;

  String _requireUserId() {
    final uid = _auth.currentUser?.uid;
    if (uid == null || uid.isEmpty) {
      throw StateError(
        'User must be signed in with Google before accessing Firestore.',
      );
    }
    return uid;
  }

  String _truncate(String input, int maxLen) =>
      input.length <= maxLen ? input : input.substring(0, maxLen);

  // --- Role Resolution & Access Code Verification ---

  Future<ActionResult<ResolvedUserSession>> resolveCurrentRole(
      String uid) async {
    try {
      final adminDoc = await _db.collection('admins').doc(uid).get();
      if (adminDoc.exists) {
        return ActionResult.success(AdminSession(AdminUser.fromDoc(adminDoc)));
      }

      final teacherDoc = await _db.collection('teachers').doc(uid).get();
      if (teacherDoc.exists) {
        return ActionResult.success(
            TeacherSession(TeacherUser.fromDoc(teacherDoc)));
      }

      final studentDoc = await _db.collection('students').doc(uid).get();
      if (studentDoc.exists) {
        return ActionResult.success(
            StudentSession(StudentProfile.fromDoc(studentDoc)));
      }

      return const ActionResult.success(SessionNeedsRoleSetup());
    } catch (e) {
      handleFirestoreError(e, OperationType.get, 'roles/$uid');
      return ActionResult.failure(toReadableFirestoreMessage(e));
    }
  }

  Future<void> ensureInstallStateInitialized() async {
    try {
      final ref = _db.collection('system_state').doc('install');
      final snap = await ref.get();
      if (!snap.exists ||
          (snap.data()?['firstAdminSetupComplete'] as bool?) != true) {
        await ref.set({
          'firstAdminSetupComplete': true,
          'updatedAt': FieldValue.serverTimestamp(),
        });
      }
    } catch (e) {
      developer.log('Unable to initialize install state: $e',
          name: 'AttendanceRepo');
    }
  }

  Future<bool> isFirstAdminSetupPending() async {
    try {
      if (_auth.currentUser?.uid == null) return false;
      final snap = await _db.collection('system_state').doc('install').get();
      final done =
          snap.exists && (snap.data()?['firstAdminSetupComplete'] == true);
      return !done;
    } catch (e) {
      developer.log('isFirstAdminSetupPending check failed: $e',
          name: 'AttendanceRepo');
      return false;
    }
  }

  Future<ActionResult<AdminUser>> verifyAndSaveAdmin({
    required String fullName,
    required String email,
    required String? photoUrl,
    required String accessCodeInput,
  }) async {
    final uid = _auth.currentUser?.uid;
    final path = 'admins/${uid ?? "unauthenticated"}';
    try {
      final verifiedUid = _requireUserId();
      final codeHash = AccessCodeSecurity.verifyAndHash(accessCodeInput);
      if (codeHash == null) {
        return const ActionResult.failure('Invalid Admin access code.');
      }

      final trimmedName = fullName.trim();
      final cleanName = _truncate(
        trimmedName.isEmpty ? 'Institute Admin' : trimmedName,
        100,
      );
      if (cleanName.length < 2) {
        return const ActionResult.failure(
            'Full name must be at least 2 characters.');
      }
      final cleanEmail = _truncate(email.trim(), 150);
      if (cleanEmail.length < 3 || !cleanEmail.contains('@')) {
        return const ActionResult.failure(
            'Please enter a valid Google email address.');
      }

      final payload = <String, dynamic>{
        'userId': verifiedUid,
        'fullName': cleanName,
        'email': cleanEmail,
        if (photoUrl != null && photoUrl.trim().isNotEmpty)
          'photoUrl': _truncate(photoUrl.trim(), 65536),
        'accessCodeHash': codeHash,
        'createdAt': FieldValue.serverTimestamp(),
        'updatedAt': FieldValue.serverTimestamp(),
      };

      await _db.collection('admins').doc(verifiedUid).set(payload);
      await ensureInstallStateInitialized();
      await seedDefaultClassesIfNeeded(verifiedUid);
      final snap = await _db.collection('admins').doc(verifiedUid).get();
      final created = snap.exists
          ? AdminUser.fromDoc(snap)
          : AdminUser(
              id: verifiedUid,
              userId: verifiedUid,
              fullName: cleanName,
              email: cleanEmail,
            );
      return ActionResult.success(created);
    } catch (e) {
      handleFirestoreError(e, OperationType.create, path);
      return ActionResult.failure(toReadableFirestoreMessage(e));
    }
  }

  Future<ActionResult<TeacherUser>> verifyAndSaveTeacher({
    required String fullName,
    required String email,
    required String? subject,
    required Gender gender,
    required String? photoUrl,
    required String accessCodeInput,
  }) async {
    final uid = _auth.currentUser?.uid;
    final path = 'teachers/${uid ?? "unauthenticated"}';
    try {
      final verifiedUid = _requireUserId();
      final codeHash = AccessCodeSecurity.verifyAndHash(accessCodeInput);
      if (codeHash == null) {
        return const ActionResult.failure('Invalid Teacher access code.');
      }
      final trimmedName = fullName.trim();
      final cleanName = _truncate(
        trimmedName.isEmpty ? 'Institute Teacher' : trimmedName,
        100,
      );
      if (cleanName.length < 2) {
        return const ActionResult.failure(
            'Full name must be at least 2 characters.');
      }
      final trimmedEmail = email.trim();
      final cleanEmail = _truncate(
        trimmedEmail.isEmpty ? 'teacher@vidyasagar.edu' : trimmedEmail,
        150,
      );
      final cleanSubject = subject?.trim();

      final payload = <String, dynamic>{
        'userId': verifiedUid,
        'fullName': cleanName,
        'email': cleanEmail,
        if (cleanSubject != null && cleanSubject.isNotEmpty)
          'subject': _truncate(cleanSubject, 100),
        'gender': gender.firestoreValue,
        if (photoUrl != null && photoUrl.trim().isNotEmpty)
          'photoUrl': _truncate(photoUrl.trim(), 65536),
        'assignedClassIds': <String>[],
        'accessCodeHash': codeHash,
        'createdAt': FieldValue.serverTimestamp(),
        'updatedAt': FieldValue.serverTimestamp(),
      };

      await _db.collection('teachers').doc(verifiedUid).set(payload);

      // Import pre-assigned classes if Admin pre-added this teacher's email earlier
      final allTeachersSnap = await _db.collection('teachers').get();
      final matchingInvites = allTeachersSnap.docs
          .map(TeacherUser.fromDoc)
          .where((t) =>
              t.id != verifiedUid &&
              t.email.toLowerCase() == cleanEmail.toLowerCase())
          .toList();
      if (matchingInvites.isNotEmpty) {
        final mergedClasses = matchingInvites
            .expand((t) => t.assignedClassIds)
            .toSet()
            .take(24)
            .toList();
        String? mergedSubject =
            cleanSubject != null && cleanSubject.isNotEmpty
                ? cleanSubject
                : null;
        if (mergedSubject == null) {
          for (final invite in matchingInvites) {
            if (invite.subject != null && invite.subject!.trim().isNotEmpty) {
              mergedSubject = invite.subject!.trim();
              break;
            }
          }
        }
        if (mergedClasses.isNotEmpty || mergedSubject != null) {
          final updateMap = <String, dynamic>{
            if (mergedClasses.isNotEmpty) 'assignedClassIds': mergedClasses,
            if (mergedSubject != null) 'subject': _truncate(mergedSubject, 100),
            'updatedAt': FieldValue.serverTimestamp(),
          };
          await _db.collection('teachers').doc(verifiedUid).update(updateMap);
        }
      }

      await seedDefaultClassesIfNeeded(verifiedUid);
      final snap = await _db.collection('teachers').doc(verifiedUid).get();
      final created = snap.exists
          ? TeacherUser.fromDoc(snap)
          : TeacherUser(
              id: verifiedUid,
              userId: verifiedUid,
              fullName: cleanName,
              email: cleanEmail,
            );
      return ActionResult.success(created);
    } catch (e) {
      handleFirestoreError(e, OperationType.create, path);
      return ActionResult.failure(toReadableFirestoreMessage(e));
    }
  }

  Future<ActionResult<StudentProfile>> registerStudent({
    required String fullName,
    required String rollNumber,
    required int classLevel,
    required String section,
    required Gender gender,
    required String? photoUrl,
    SchoolClass? existingClass,
  }) async {
    final uid = _auth.currentUser?.uid;
    final path = 'students/${uid ?? "unauthenticated"}';
    try {
      final verifiedUid = _requireUserId();
      final cleanName = _truncate(fullName.trim(), 100);
      final cleanRoll = _truncate(rollNumber.trim(), 30);
      final rawSec = section.trim().toUpperCase();
      final cleanSection = _truncate(rawSec.isEmpty ? 'A' : rawSec, 10);

      if (cleanName.length < 2) {
        return const ActionResult.failure(
            'Full name must be at least 2 characters.');
      }
      if (cleanRoll.isEmpty) {
        return const ActionResult.failure('Roll number is required.');
      }
      if (classLevel < 1 || classLevel > 12) {
        return const ActionResult.failure('Class must be between 1 and 12.');
      }

      final targetClassId =
          existingClass?.id ?? 'class_${classLevel}_$cleanSection';
      final targetClassName = existingClass?.name ?? 'Class $classLevel';

      if (existingClass == null) {
        final classRef = _db.collection('classes').doc(targetClassId);
        final classSnap = await classRef.get();
        if (!classSnap.exists) {
          await classRef.set({
            'name': targetClassName,
            'level': classLevel,
            'section': cleanSection,
            'tier': ClassTier.fromLevel(classLevel).firestoreValue,
            'attendanceMode':
                AttendanceMode.fromLevel(classLevel).firestoreValue,
            'assignedTeacherIds': <String>[],
            'createdBy': verifiedUid,
            'createdAt': FieldValue.serverTimestamp(),
            'updatedAt': FieldValue.serverTimestamp(),
          });
        }
      }

      final studentEmail = _auth.currentUser?.email?.trim();
      final payload = <String, dynamic>{
        'userId': verifiedUid,
        'fullName': cleanName,
        'rollNumber': cleanRoll,
        'classId': targetClassId,
        'className': targetClassName,
        'classLevel': classLevel,
        'section': cleanSection,
        'gender': gender.firestoreValue,
        if (studentEmail != null && studentEmail.isNotEmpty)
          'email': _truncate(studentEmail, 150),
        if (photoUrl != null && photoUrl.trim().isNotEmpty)
          'photoUrl': _truncate(photoUrl.trim(), 65536),
        'createdAt': FieldValue.serverTimestamp(),
        'updatedAt': FieldValue.serverTimestamp(),
      };

      await _db.collection('students').doc(verifiedUid).set(payload);
      final snap = await _db.collection('students').doc(verifiedUid).get();
      final created = snap.exists
          ? StudentProfile.fromDoc(snap)
          : StudentProfile(
              id: verifiedUid,
              userId: verifiedUid,
              fullName: cleanName,
              rollNumber: cleanRoll,
              classId: targetClassId,
              className: targetClassName,
              classLevel: classLevel,
              section: cleanSection,
              gender: gender.firestoreValue,
              email: studentEmail,
              photoUrl: photoUrl,
            );
      return ActionResult.success(created);
    } catch (e) {
      handleFirestoreError(e, OperationType.create, path);
      return ActionResult.failure(toReadableFirestoreMessage(e));
    }
  }

  Future<ActionResult<void>> updateStudentPhoto(
      String studentId, String photoUrl) async {
    final path = 'students/$studentId';
    try {
      _requireUserId();
      if (studentId.trim().isEmpty ||
          photoUrl.trim().isEmpty ||
          photoUrl.length > 65536) {
        return const ActionResult.failure('Invalid photo URL');
      }
      await _db.collection('students').doc(studentId).update({
        'photoUrl': photoUrl,
        'updatedAt': FieldValue.serverTimestamp(),
      });
      return const ActionResult.success(null);
    } catch (e) {
      handleFirestoreError(e, OperationType.update, path);
      return ActionResult.failure(toReadableFirestoreMessage(e));
    }
  }

  Future<ActionResult<void>> updateTeacherPhoto(
      String teacherId, String photoUrl) async {
    final path = 'teachers/$teacherId';
    try {
      _requireUserId();
      if (teacherId.trim().isEmpty ||
          photoUrl.trim().isEmpty ||
          photoUrl.length > 65536) {
        return const ActionResult.failure('Invalid photo URL');
      }
      await _db.collection('teachers').doc(teacherId).update({
        'photoUrl': photoUrl,
        'updatedAt': FieldValue.serverTimestamp(),
      });
      return const ActionResult.success(null);
    } catch (e) {
      handleFirestoreError(e, OperationType.update, path);
      return ActionResult.failure(toReadableFirestoreMessage(e));
    }
  }

  // --- Classes ---

  Future<ActionResult<void>> seedDefaultClassesIfNeeded(
      String actorUid) async {
    try {
      final existingSnap = await _db.collection('classes').get();
      final existingLevels = existingSnap.docs
          .map((d) => (d.data()['level'] as num?)?.toInt())
          .whereType<int>()
          .toSet();
      final existingIds = existingSnap.docs.map((d) => d.id).toSet();

      final ops = <void Function(WriteBatch)>[];
      for (var level = 1; level <= 12; level++) {
        final classId = 'class_${level}_A';
        if (!existingLevels.contains(level) && !existingIds.contains(classId)) {
          final docRef = _db.collection('classes').doc(classId);
          ops.add((batch) => batch.set(docRef, {
                'name': 'Class $level',
                'level': level,
                'section': 'A',
                'tier': ClassTier.fromLevel(level).firestoreValue,
                'attendanceMode':
                    AttendanceMode.fromLevel(level).firestoreValue,
                'assignedTeacherIds': <String>[],
                'createdBy': actorUid,
                'createdAt': FieldValue.serverTimestamp(),
                'updatedAt': FieldValue.serverTimestamp(),
              }));
        }
      }
      await _commitChunkedWrites(ops);
      return const ActionResult.success(null);
    } catch (e) {
      handleFirestoreError(e, OperationType.create, 'classes');
      return ActionResult.failure(toReadableFirestoreMessage(e));
    }
  }

  Stream<List<SchoolClass>> observeClasses() {
    _requireUserId();
    return _db.collection('classes').snapshots().map((snap) {
      final list = snap.docs.map(SchoolClass.fromDoc).toList();
      list.sort((a, b) {
        final cmp = a.level.compareTo(b.level);
        return cmp != 0 ? cmp : a.section.compareTo(b.section);
      });
      return list;
    });
  }

  Future<ActionResult<void>> createClass({
    required String name,
    required int level,
    required String section,
    required List<String> assignedTeacherIds,
  }) async {
    try {
      final uid = _requireUserId();
      if (level < 1 || level > 12) {
        return const ActionResult.failure(
            'Class level must be between 1 and 12');
      }
      final sanitizedSection = section
          .trim()
          .toUpperCase()
          .replaceAll(RegExp(r'[^A-Za-z0-9]'), '');
      final cleanSection = _truncate(
        sanitizedSection.isEmpty ? 'A' : sanitizedSection,
        10,
      );
      final trimmedName = name.trim();
      final cleanName = _truncate(
        trimmedName.isEmpty ? 'Class $level' : trimmedName,
        60,
      );
      final classId = 'class_${level}_$cleanSection';
      final docRef = _db.collection('classes').doc(classId);
      if ((await docRef.get()).exists) {
        return ActionResult.failure(
            '$cleanName • Sec $cleanSection already exists.');
      }
      await docRef.set({
        'name': cleanName,
        'level': level,
        'section': cleanSection,
        'tier': ClassTier.fromLevel(level).firestoreValue,
        'attendanceMode': AttendanceMode.fromLevel(level).firestoreValue,
        'assignedTeacherIds': assignedTeacherIds.take(20).toList(),
        'createdBy': uid,
        'createdAt': FieldValue.serverTimestamp(),
        'updatedAt': FieldValue.serverTimestamp(),
      });
      return const ActionResult.success(null);
    } catch (e) {
      handleFirestoreError(e, OperationType.create, 'classes');
      return ActionResult.failure(toReadableFirestoreMessage(e));
    }
  }

  Future<ActionResult<void>> updateClass({
    required String classId,
    required String name,
    required int level,
    required String section,
    required List<String> assignedTeacherIds,
  }) async {
    final path = 'classes/$classId';
    try {
      _requireUserId();
      if (classId.trim().isEmpty || level < 1 || level > 12) {
        return const ActionResult.failure('Invalid class details.');
      }
      final rawSection = section.trim().toUpperCase();
      final cleanSection = _truncate(rawSection.isEmpty ? 'A' : rawSection, 10);
      final trimmedName = name.trim();
      final cleanName =
          _truncate(trimmedName.isEmpty ? 'Class $level' : trimmedName, 60);
      await _db.collection('classes').doc(classId).update({
        'name': cleanName,
        'level': level,
        'section': cleanSection,
        'tier': ClassTier.fromLevel(level).firestoreValue,
        'attendanceMode': AttendanceMode.fromLevel(level).firestoreValue,
        'assignedTeacherIds': assignedTeacherIds.take(20).toList(),
        'updatedAt': FieldValue.serverTimestamp(),
      });
      return const ActionResult.success(null);
    } catch (e) {
      handleFirestoreError(e, OperationType.update, path);
      return ActionResult.failure(toReadableFirestoreMessage(e));
    }
  }

  Future<ActionResult<void>> deleteClass(String classId) async {
    final path = 'classes/$classId';
    try {
      _requireUserId();
      await _db.collection('classes').doc(classId).delete();
      return const ActionResult.success(null);
    } catch (e) {
      handleFirestoreError(e, OperationType.delete, path);
      return ActionResult.failure(toReadableFirestoreMessage(e));
    }
  }

  // --- Students & Teachers ---

  Stream<List<StudentProfile>> observeClassStudents(String classId) {
    _requireUserId();
    return _db
        .collection('students')
        .where('classId', isEqualTo: classId)
        .snapshots()
        .map((snap) {
      final list = snap.docs.map(StudentProfile.fromDoc).toList();
      list.sort((a, b) => a.rollNumber.compareTo(b.rollNumber));
      return list;
    });
  }

  Stream<List<StudentProfile>> observeAllStudents() {
    _requireUserId();
    return _db.collection('students').snapshots().map((snap) {
      final list = snap.docs.map(StudentProfile.fromDoc).toList();
      list.sort((a, b) {
        final cmp1 = a.classLevel.compareTo(b.classLevel);
        if (cmp1 != 0) return cmp1;
        final cmp2 = a.section.compareTo(b.section);
        return cmp2 != 0 ? cmp2 : a.rollNumber.compareTo(b.rollNumber);
      });
      return list;
    });
  }

  Future<ActionResult<void>> adminCreateStudent({
    required String fullName,
    required String rollNumber,
    required SchoolClass schoolClass,
    required Gender gender,
  }) async {
    try {
      _requireUserId();
      final cleanName = _truncate(fullName.trim(), 100);
      final cleanRoll = _truncate(rollNumber.trim(), 30);
      if (cleanName.length < 2 || cleanRoll.isEmpty) {
        return const ActionResult.failure(
            'Valid student name and roll number are required.');
      }

      final classStudentsSnap = await _db
          .collection('students')
          .where('classId', isEqualTo: schoolClass.id)
          .get();
      final duplicateExists = classStudentsSnap.docs.any((doc) {
        final existingRoll = (doc.data()['rollNumber'] as String?)?.trim() ?? '';
        return existingRoll.toLowerCase() == cleanRoll.toLowerCase();
      });
      if (duplicateExists) {
        return ActionResult.failure(
            'Roll number $cleanRoll already exists in ${schoolClass.displayTitle}.');
      }

      final docRef = _db.collection('students').doc();
      await docRef.set({
        'userId': docRef.id,
        'fullName': cleanName,
        'rollNumber': cleanRoll,
        'classId': schoolClass.id,
        'className': schoolClass.name,
        'classLevel': schoolClass.level,
        'section': schoolClass.section,
        'gender': gender.firestoreValue,
        'createdAt': FieldValue.serverTimestamp(),
        'updatedAt': FieldValue.serverTimestamp(),
      });
      return const ActionResult.success(null);
    } catch (e) {
      handleFirestoreError(e, OperationType.create, 'students');
      return ActionResult.failure(toReadableFirestoreMessage(e));
    }
  }

  Future<ActionResult<void>> adminUpdateStudent({
    required String studentId,
    required String fullName,
    required String rollNumber,
    required SchoolClass schoolClass,
    required Gender gender,
  }) async {
    final path = 'students/$studentId';
    try {
      _requireUserId();
      if (studentId.trim().isEmpty ||
          fullName.trim().length < 2 ||
          rollNumber.trim().isEmpty) {
        return const ActionResult.failure(
            'Valid name and roll number are required.');
      }
      await _db.collection('students').doc(studentId).update({
        'fullName': _truncate(fullName.trim(), 100),
        'rollNumber': _truncate(rollNumber.trim(), 30),
        'classId': schoolClass.id,
        'className': schoolClass.name,
        'classLevel': schoolClass.level,
        'section': schoolClass.section,
        'gender': gender.firestoreValue,
        'updatedAt': FieldValue.serverTimestamp(),
      });
      return const ActionResult.success(null);
    } catch (e) {
      handleFirestoreError(e, OperationType.update, path);
      return ActionResult.failure(toReadableFirestoreMessage(e));
    }
  }

  Future<ActionResult<void>> deleteStudent(String studentId) async {
    final path = 'students/$studentId';
    try {
      _requireUserId();
      await _db.collection('students').doc(studentId).delete();
      return const ActionResult.success(null);
    } catch (e) {
      handleFirestoreError(e, OperationType.delete, path);
      return ActionResult.failure(toReadableFirestoreMessage(e));
    }
  }

  Stream<List<TeacherUser>> observeAllTeachers() {
    _requireUserId();
    return _db.collection('teachers').snapshots().map((snap) {
      final list = snap.docs.map(TeacherUser.fromDoc).toList();
      list.sort((a, b) => a.fullName.compareTo(b.fullName));
      return list;
    });
  }

  Future<ActionResult<void>> adminCreateTeacher({
    required String fullName,
    required String email,
    required String? subject,
    required Gender gender,
    required List<String> assignedClassIds,
  }) async {
    try {
      _requireUserId();
      final cleanName = _truncate(fullName.trim(), 100);
      final cleanEmail = _truncate(email.trim(), 150);
      if (cleanName.length < 2 || cleanEmail.length < 3) {
        return const ActionResult.failure(
            'Teacher name and email are required.');
      }
      final existingSnap = await _db.collection('teachers').get();
      final duplicateExists = existingSnap.docs.any((doc) {
        final existingEmail = (doc.data()['email'] as String?)?.trim() ?? '';
        return existingEmail.toLowerCase() == cleanEmail.toLowerCase();
      });
      if (duplicateExists) {
        return ActionResult.failure(
            'A teacher with email $cleanEmail already exists.');
      }

      final cleanSubject = subject?.trim();
      final docRef = _db.collection('teachers').doc();
      await docRef.set({
        'userId': docRef.id,
        'fullName': cleanName,
        'email': cleanEmail,
        if (cleanSubject != null && cleanSubject.isNotEmpty)
          'subject': _truncate(cleanSubject, 100),
        'gender': gender.firestoreValue,
        'assignedClassIds': assignedClassIds.take(24).toList(),
        'createdAt': FieldValue.serverTimestamp(),
        'updatedAt': FieldValue.serverTimestamp(),
      });
      return const ActionResult.success(null);
    } catch (e) {
      handleFirestoreError(e, OperationType.create, 'teachers');
      return ActionResult.failure(toReadableFirestoreMessage(e));
    }
  }

  Future<ActionResult<void>> adminAssignTeacherClasses({
    required String teacherId,
    required List<String> assignedClassIds,
  }) async {
    final path = 'teachers/$teacherId';
    try {
      _requireUserId();
      await _db.collection('teachers').doc(teacherId).update({
        'assignedClassIds': assignedClassIds.take(24).toList(),
        'updatedAt': FieldValue.serverTimestamp(),
      });
      return const ActionResult.success(null);
    } catch (e) {
      handleFirestoreError(e, OperationType.update, path);
      return ActionResult.failure(toReadableFirestoreMessage(e));
    }
  }

  Future<ActionResult<void>> deleteTeacher(String teacherId) async {
    final path = 'teachers/$teacherId';
    try {
      _requireUserId();
      await _db.collection('teachers').doc(teacherId).delete();
      return const ActionResult.success(null);
    } catch (e) {
      handleFirestoreError(e, OperationType.delete, path);
      return ActionResult.failure(toReadableFirestoreMessage(e));
    }
  }

  // --- Role Management (Admin Only) ---

  Stream<List<AdminUser>> observeAllAdmins() {
    _requireUserId();
    return _db.collection('admins').snapshots().map((snap) {
      final list = snap.docs.map(AdminUser.fromDoc).toList();
      list.sort((a, b) => a.fullName.compareTo(b.fullName));
      return list;
    });
  }

  Future<ActionResult<void>> adminAddAdmin({
    required String fullName,
    required String email,
  }) async {
    try {
      _requireUserId();
      final cleanName = _truncate(fullName.trim(), 100);
      final cleanEmail = _truncate(email.trim(), 150);
      if (cleanName.length < 2) {
        return const ActionResult.failure(
            'Admin full name must be at least 2 characters.');
      }
      if (cleanEmail.length < 3 || !cleanEmail.contains('@')) {
        return const ActionResult.failure('Enter a valid Google email.');
      }

      final existingSnap = await _db.collection('admins').get();
      final duplicateExists = existingSnap.docs.any((doc) {
        final existingEmail = (doc.data()['email'] as String?)?.trim() ?? '';
        return existingEmail.toLowerCase() == cleanEmail.toLowerCase();
      });
      if (duplicateExists) {
        return ActionResult.failure(
            'An Admin with email $cleanEmail already exists.');
      }

      final docRef = _db.collection('admins').doc();
      await docRef.set({
        'userId': docRef.id,
        'fullName': cleanName,
        'email': cleanEmail,
        'createdAt': FieldValue.serverTimestamp(),
        'updatedAt': FieldValue.serverTimestamp(),
      });
      return const ActionResult.success(null);
    } catch (e) {
      handleFirestoreError(e, OperationType.create, 'admins');
      return ActionResult.failure(toReadableFirestoreMessage(e));
    }
  }

  Future<ActionResult<void>> adminRemoveAdmin({
    required String targetAdminId,
    required String currentAdminId,
  }) async {
    final path = 'admins/$targetAdminId';
    try {
      _requireUserId();
      if (targetAdminId == currentAdminId) {
        return const ActionResult.failure(
            'You cannot remove your own active Admin account.');
      }
      await _db.collection('admins').doc(targetAdminId).delete();
      return const ActionResult.success(null);
    } catch (e) {
      handleFirestoreError(e, OperationType.delete, path);
      return ActionResult.failure(toReadableFirestoreMessage(e));
    }
  }

  Future<ActionResult<void>> demoteAdminToTeacher({
    required AdminUser targetAdmin,
    required String currentAdminId,
    Gender gender = Gender.male,
    String? subject,
  }) async {
    final path = 'admins/${targetAdmin.id}';
    try {
      _requireUserId();
      if (targetAdmin.id == currentAdminId) {
        return const ActionResult.failure(
            'You cannot demote your own active Admin account.');
      }
      final teacherRef = _db.collection('teachers').doc(targetAdmin.id);
      final adminRef = _db.collection('admins').doc(targetAdmin.id);
      final cleanName = targetAdmin.fullName.trim().isEmpty
          ? 'Faculty Member'
          : _truncate(targetAdmin.fullName.trim(), 100);
      final cleanEmail = targetAdmin.email.trim().isEmpty
          ? 'teacher@vidyasagar.edu'
          : _truncate(targetAdmin.email.trim(), 150);
      final cleanSubject = subject?.trim();
      final photoUrl = targetAdmin.photoUrl?.trim();

      final payload = <String, dynamic>{
        'userId':
            targetAdmin.userId.isEmpty ? targetAdmin.id : targetAdmin.userId,
        'fullName': cleanName,
        'email': cleanEmail,
        if (cleanSubject != null && cleanSubject.isNotEmpty)
          'subject': _truncate(cleanSubject, 100),
        'gender': gender.firestoreValue,
        if (photoUrl != null && photoUrl.isNotEmpty)
          'photoUrl': _truncate(photoUrl, 65536),
        'assignedClassIds': <String>[],
        'createdAt': FieldValue.serverTimestamp(),
        'updatedAt': FieldValue.serverTimestamp(),
      };

      final batch = _db.batch();
      batch.set(teacherRef, payload);
      batch.delete(adminRef);
      await batch.commit();
      return const ActionResult.success(null);
    } catch (e) {
      handleFirestoreError(e, OperationType.write, path);
      return ActionResult.failure(toReadableFirestoreMessage(e));
    }
  }

  Future<ActionResult<void>> promoteTeacherToAdmin(TeacherUser teacher) async {
    final path = 'teachers/${teacher.id}';
    try {
      _requireUserId();
      final adminRef = _db.collection('admins').doc(teacher.id);
      final teacherRef = _db.collection('teachers').doc(teacher.id);
      final cleanName = teacher.fullName.trim().isEmpty
          ? 'Institute Admin'
          : _truncate(teacher.fullName.trim(), 100);
      final cleanEmail = teacher.email.trim().isEmpty
          ? 'admin@vidyasagar.edu'
          : _truncate(teacher.email.trim(), 150);
      final photoUrl = teacher.photoUrl?.trim();

      final payload = <String, dynamic>{
        'userId': teacher.userId.isEmpty ? teacher.id : teacher.userId,
        'fullName': cleanName,
        'email': cleanEmail,
        if (photoUrl != null && photoUrl.isNotEmpty)
          'photoUrl': _truncate(photoUrl, 65536),
        'createdAt': FieldValue.serverTimestamp(),
        'updatedAt': FieldValue.serverTimestamp(),
      };

      final batch = _db.batch();
      batch.set(adminRef, payload);
      batch.delete(teacherRef);
      await batch.commit();
      return const ActionResult.success(null);
    } catch (e) {
      handleFirestoreError(e, OperationType.write, path);
      return ActionResult.failure(toReadableFirestoreMessage(e));
    }
  }

  Future<ActionResult<void>> promoteStudentToTeacher({
    required StudentProfile student,
    String? emailOverride,
    String? subject,
  }) async {
    final path = 'students/${student.id}';
    try {
      _requireUserId();
      final candidateOverride = emailOverride?.trim();
      final candidateStudentEmail = student.email?.trim();
      final fallbackRoll = student.rollNumber
          .toLowerCase()
          .replaceAll(RegExp(r'[^a-z0-9]'), '');
      final resolvedEmail =
          (candidateOverride != null && candidateOverride.length >= 3)
              ? candidateOverride
              : (candidateStudentEmail != null &&
                      candidateStudentEmail.length >= 3)
                  ? candidateStudentEmail
                  : '$fallbackRoll@vidyasagar.edu';

      final teacherRef = _db.collection('teachers').doc(student.id);
      final studentRef = _db.collection('students').doc(student.id);
      final cleanName = student.fullName.trim().isEmpty
          ? 'Institute Teacher'
          : _truncate(student.fullName.trim(), 100);
      final cleanSubject = subject?.trim();
      final photoUrl = student.photoUrl?.trim();

      final payload = <String, dynamic>{
        'userId': student.userId.isEmpty ? student.id : student.userId,
        'fullName': cleanName,
        'email': _truncate(resolvedEmail, 150),
        if (cleanSubject != null && cleanSubject.isNotEmpty)
          'subject': _truncate(cleanSubject, 100),
        'gender': student.genderEnum.firestoreValue,
        if (photoUrl != null && photoUrl.isNotEmpty)
          'photoUrl': _truncate(photoUrl, 65536),
        'assignedClassIds': <String>[],
        'createdAt': FieldValue.serverTimestamp(),
        'updatedAt': FieldValue.serverTimestamp(),
      };

      final batch = _db.batch();
      batch.set(teacherRef, payload);
      batch.delete(studentRef);
      await batch.commit();
      return const ActionResult.success(null);
    } catch (e) {
      handleFirestoreError(e, OperationType.write, path);
      return ActionResult.failure(toReadableFirestoreMessage(e));
    }
  }

  // --- Attendance Sessions (Daily OTP & Manual) ---

  Stream<AttendanceSession?> observeTodayClassSession(
      String classId, String dateKey) {
    _requireUserId();
    final sessionId = '${classId}_$dateKey';
    return _db
        .collection('attendance_sessions')
        .where('classId', isEqualTo: classId)
        .where('dateKey', isEqualTo: dateKey)
        .snapshots()
        .map((snap) {
      final list = snap.docs.map(AttendanceSession.fromDoc).toList();
      for (final s in list) {
        if (s.id == sessionId || s.classId == classId) return s;
      }
      return null;
    });
  }

  Stream<List<AttendanceSession>> observeAllSessions() {
    _requireUserId();
    return _db.collection('attendance_sessions').snapshots().map((snap) {
      final list = snap.docs.map(AttendanceSession.fromDoc).toList();
      list.sort((a, b) => b.dateKey.compareTo(a.dateKey));
      return list;
    });
  }

  Future<ActionResult<AttendanceSession>> openOrGetDailySession({
    required SchoolClass schoolClass,
    required String teacherUid,
    required String teacherName,
    String? dateKey,
  }) async {
    final activeDateKey = dateKey ?? DateKeyUtils.todayKey();
    final sessionId = '${schoolClass.id}_$activeDateKey';
    final path = 'attendance_sessions/$sessionId';
    try {
      _requireUserId();
      final ref = _db.collection('attendance_sessions').doc(sessionId);
      final existing = await ref.get();
      if (existing.exists) {
        return ActionResult.success(AttendanceSession.fromDoc(existing));
      }

      final mode = schoolClass.modeEnum;
      final otp = mode == AttendanceMode.otp
          ? (1000 + _random.nextInt(9000)).toString()
          : '';
      final expiresAt = DateKeyUtils.endOfTodayEpochMs();
      final trimmedTeacher = teacherName.trim();
      final cleanTeacher = _truncate(
        trimmedTeacher.isEmpty ? 'Faculty' : trimmedTeacher,
        100,
      );

      await ref.set({
        'classId': schoolClass.id,
        'className': schoolClass.displayTitle,
        'dateKey': activeDateKey,
        'attendanceMode': mode.firestoreValue,
        'otpCode': otp,
        'status': SessionStatus.open.firestoreValue,
        'teacherId': teacherUid,
        'teacherName': cleanTeacher,
        'expiresAtEpochMs': expiresAt,
        'autoAbsentProcessed': false,
        'createdAt': FieldValue.serverTimestamp(),
        'updatedAt': FieldValue.serverTimestamp(),
      });

      final snap = await ref.get();
      return ActionResult.success(
        snap.exists
            ? AttendanceSession.fromDoc(snap)
            : AttendanceSession(
                id: sessionId,
                classId: schoolClass.id,
                className: schoolClass.displayTitle,
                dateKey: activeDateKey,
                attendanceMode: mode.firestoreValue,
                otpCode: otp,
                status: SessionStatus.open.firestoreValue,
                teacherId: teacherUid,
                teacherName: cleanTeacher,
                expiresAtEpochMs: expiresAt,
              ),
      );
    } catch (e) {
      handleFirestoreError(e, OperationType.create, path);
      return ActionResult.failure(toReadableFirestoreMessage(e));
    }
  }

  Future<ActionResult<int>> closeSessionAndAutoAbsent({
    required AttendanceSession session,
    required List<StudentProfile> classStudents,
    required List<AttendanceRecord> existingRecordsForDay,
    required String markerUid,
    required String markerName,
  }) async {
    final path = 'attendance_sessions/${session.id}';
    try {
      _requireUserId();
      final freshSnap = await _db
          .collection('attendance_records')
          .where('classId', isEqualTo: session.classId)
          .where('dateKey', isEqualTo: session.dateKey)
          .get();
      final freshMarkedIds = freshSnap.docs
          .map((d) => d.data()['studentId'] as String?)
          .whereType<String>()
          .toSet();
      final markedStudentIds = {
        ...existingRecordsForDay.map((r) => r.studentId),
        ...freshMarkedIds,
      };
      final missingStudents =
          classStudents.where((s) => !markedStudentIds.contains(s.id)).toList();

      final writeOps = <void Function(WriteBatch)>[];
      final sessionRef = _db.collection('attendance_sessions').doc(session.id);
      writeOps.add((batch) => batch.update(sessionRef, {
            'status': SessionStatus.closed.firestoreValue,
            'autoAbsentProcessed': true,
            'updatedAt': FieldValue.serverTimestamp(),
          }));

      final monthKey = session.dateKey.substring(0, 7);
      final yearKey = session.dateKey.substring(0, 4);
      final cleanMarker = _truncate(
        markerName.trim().isEmpty ? 'System Auto-Absent' : markerName.trim(),
        100,
      );

      for (final student in missingStudents) {
        final recordId = '${session.classId}_${session.dateKey}_${student.id}';
        final recordRef = _db.collection('attendance_records').doc(recordId);
        writeOps.add((batch) => batch.set(recordRef, {
              'studentId': student.id,
              'studentName': _truncate(student.fullName, 100),
              'rollNumber': _truncate(student.rollNumber, 30),
              'classId': session.classId,
              'className': session.className,
              'dateKey': session.dateKey,
              'monthKey': monthKey,
              'yearKey': yearKey,
              'status': AttendanceStatus.absent.firestoreValue,
              'method': AttendanceMethod.autoAbsent.firestoreValue,
              'sessionId': session.id,
              'markedByUid': markerUid,
              'markedByName': cleanMarker,
              'notes': 'Auto-marked absent when session closed',
              'createdAt': FieldValue.serverTimestamp(),
              'updatedAt': FieldValue.serverTimestamp(),
            }));
      }
      await _commitChunkedWrites(writeOps);
      return ActionResult.success(missingStudents.length);
    } catch (e) {
      handleFirestoreError(e, OperationType.update, path);
      return ActionResult.failure(toReadableFirestoreMessage(e));
    }
  }

  // --- Attendance Records (Manual, OTP, Override) ---

  Stream<List<AttendanceRecord>> observeStudentAttendance(String studentId) {
    _requireUserId();
    return _db
        .collection('attendance_records')
        .where('studentId', isEqualTo: studentId)
        .snapshots()
        .map((snap) {
      final list = snap.docs.map(AttendanceRecord.fromDoc).toList();
      list.sort((a, b) => b.dateKey.compareTo(a.dateKey));
      return list;
    });
  }

  Stream<List<AttendanceRecord>> observeClassAttendance(String classId) {
    _requireUserId();
    return _db
        .collection('attendance_records')
        .where('classId', isEqualTo: classId)
        .snapshots()
        .map((snap) {
      final list = snap.docs.map(AttendanceRecord.fromDoc).toList();
      list.sort((a, b) => b.dateKey.compareTo(a.dateKey));
      return list;
    });
  }

  Stream<List<AttendanceRecord>> observeAllAttendanceRecords() {
    _requireUserId();
    return _db.collection('attendance_records').snapshots().map((snap) {
      final list = snap.docs.map(AttendanceRecord.fromDoc).toList();
      list.sort((a, b) => b.dateKey.compareTo(a.dateKey));
      return list;
    });
  }

  Future<ActionResult<void>> markOrOverrideAttendance({
    required StudentProfile student,
    required String classId,
    required String className,
    required String dateKey,
    required String sessionId,
    required AttendanceStatus status,
    required AttendanceMethod method,
    required String markerUid,
    required String markerName,
    String? notes,
  }) async {
    final recordId = '${classId}_${dateKey}_${student.id}';
    final path = 'attendance_records/$recordId';
    try {
      _requireUserId();
      final docRef = _db.collection('attendance_records').doc(recordId);
      final existing = await docRef.get();
      final trimmedMarker = markerName.trim();
      final cleanMarker =
          _truncate(trimmedMarker.isEmpty ? 'Faculty' : trimmedMarker, 100);
      final cleanNotes = notes?.trim();

      if (existing.exists) {
        await docRef.update({
          'status': status.firestoreValue,
          'method': method.firestoreValue,
          'markedByUid': markerUid,
          'markedByName': cleanMarker,
          if (cleanNotes != null && cleanNotes.isNotEmpty)
            'notes': _truncate(cleanNotes, 300),
          'updatedAt': FieldValue.serverTimestamp(),
        });
      } else {
        await docRef.set({
          'studentId': student.id,
          'studentName': _truncate(student.fullName, 100),
          'rollNumber': _truncate(student.rollNumber, 30),
          'classId': classId,
          'className': _truncate(className, 60),
          'dateKey': dateKey,
          'monthKey': dateKey.substring(0, 7),
          'yearKey': dateKey.substring(0, 4),
          'status': status.firestoreValue,
          'method': method.firestoreValue,
          'sessionId': sessionId,
          'markedByUid': markerUid,
          'markedByName': cleanMarker,
          if (cleanNotes != null && cleanNotes.isNotEmpty)
            'notes': _truncate(cleanNotes, 300),
          'createdAt': FieldValue.serverTimestamp(),
          'updatedAt': FieldValue.serverTimestamp(),
        });
      }
      return const ActionResult.success(null);
    } catch (e) {
      handleFirestoreError(e, OperationType.write, path);
      return ActionResult.failure(toReadableFirestoreMessage(e));
    }
  }

  Future<OtpSubmissionOutcome> submitStudentOtpAttendance({
    required StudentProfile student,
    required String enteredOtp,
    String? dateKey,
  }) async {
    final activeDateKey = dateKey ?? DateKeyUtils.todayKey();
    final uid = _auth.currentUser?.uid ?? '';
    final sessionId = '${student.classId}_$activeDateKey';
    final recordId =
        '${student.classId}_${activeDateKey}_${uid.isEmpty ? student.id : uid}';
    final path = 'attendance_records/$recordId';
    final studentClassLabel =
        '${student.className} • Sec ${student.section} (${student.classId})';

    var sessionSummary = '$sessionId (Not checked)';
    var ruleStage = 'Initial validation';

    OtpSubmissionOutcome buildOutcome({
      required bool success,
      required String message,
      required String writeResult,
      required String failureReason,
    }) {
      final diag = OtpSubmissionDiagnostics(
        studentUid: uid.isEmpty ? 'UNAUTHENTICATED' : uid,
        studentRole: 'STUDENT',
        studentClass: studentClassLabel,
        activeOtpSession: sessionSummary,
        firestoreWriteResult: writeResult,
        securityRuleMatch: ruleStage,
        permissionFailureReason: failureReason,
      );
      developer.log(
        'uid=${diag.studentUid} role=${diag.studentRole} class=${diag.studentClass} '
        'session=${diag.activeOtpSession} result=${diag.firestoreWriteResult} '
        'rule=${diag.securityRuleMatch} reason=${diag.permissionFailureReason}',
        name: 'OtpDiagnostics',
      );
      return OtpSubmissionOutcome(
        success: success,
        message: message,
        diagnostics: diag,
      );
    }

    try {
      if (uid.isEmpty) {
        return buildOutcome(
          success: false,
          message: 'You must be signed in with Google to submit OTP.',
          writeResult: 'BLOCKED_UNAUTHENTICATED',
          failureReason: 'FirebaseAuth currentUser is null',
        );
      }

      final cleanOtp = enteredOtp.trim();
      if (!RegExp(r'^\d{4}$').hasMatch(cleanOtp)) {
        return buildOutcome(
          success: false,
          message: 'Please enter a valid 4-digit OTP.',
          writeResult: 'VALIDATION_ERROR',
          failureReason: 'OTP format invalid',
        );
      }

      ruleStage = 'attendance_records/{recordId} allow get (non-existent check)';
      final existingRecord =
          await _db.collection('attendance_records').doc(recordId).get();
      if (existingRecord.exists) {
        return buildOutcome(
          success: false,
          message: 'Attendance already submitted for today.',
          writeResult: 'ALREADY_EXISTS',
          failureReason: 'Duplicate daily OTP submission blocked',
        );
      }

      ruleStage = 'attendance_sessions/{sessionId} allow get';
      final sessionSnap =
          await _db.collection('attendance_sessions').doc(sessionId).get();
      if (!sessionSnap.exists) {
        sessionSummary = '$sessionId (Missing)';
        return buildOutcome(
          success: false,
          message: 'No attendance session has been opened for today yet.',
          writeResult: 'SESSION_NOT_FOUND',
          failureReason: 'No active OTP session document for $activeDateKey',
        );
      }

      final session = AttendanceSession.fromDoc(sessionSnap);
      sessionSummary =
          '${session.id} (mode=${session.attendanceMode}, status=${session.status}, date=${session.dateKey})';

      final now = DateTime.now().millisecondsSinceEpoch;
      if (session.statusEnum != SessionStatus.open ||
          now > session.expiresAtEpochMs) {
        return buildOutcome(
          success: false,
          message: "Today's OTP session has expired or closed.",
          writeResult: 'SESSION_CLOSED_OR_EXPIRED',
          failureReason:
              'status=${session.status}, expired=${now > session.expiresAtEpochMs}',
        );
      }
      if (session.otpCode != cleanOtp) {
        return buildOutcome(
          success: false,
          message: 'Incorrect OTP. Please check the classroom board.',
          writeResult: 'OTP_MISMATCH',
          failureReason: 'Entered OTP does not match active class OTP',
        );
      }

      ruleStage =
          'attendance_records/{recordId} allow create (isValidOtpSubmission + isSameClassStudent)';
      final cleanStudentName = _truncate(
        student.fullName.trim().isEmpty ? 'Student' : student.fullName.trim(),
        100,
      );
      final cleanRoll = _truncate(
        student.rollNumber.trim().isEmpty ? '00' : student.rollNumber.trim(),
        30,
      );
      final cleanClassName = _truncate(
        student.className.trim().isEmpty
            ? 'Class ${student.classLevel}'
            : student.className.trim(),
        60,
      );

      await _db.collection('attendance_records').doc(recordId).set({
        'studentId': uid,
        'studentName': cleanStudentName,
        'rollNumber': cleanRoll,
        'classId': student.classId,
        'className': cleanClassName,
        'dateKey': activeDateKey,
        'monthKey': activeDateKey.substring(0, 7),
        'yearKey': activeDateKey.substring(0, 4),
        'status': AttendanceStatus.present.firestoreValue,
        'method': AttendanceMethod.otp.firestoreValue,
        'sessionId': session.id,
        'markedByUid': uid,
        'markedByName': cleanStudentName,
        'createdAt': FieldValue.serverTimestamp(),
        'updatedAt': FieldValue.serverTimestamp(),
      });

      return buildOutcome(
        success: true,
        message: 'Attendance marked Present for today!',
        writeResult: 'SUCCESS ($path)',
        failureReason: 'None',
      );
    } catch (e) {
      final logJson = handleFirestoreError(e, OperationType.write, path);
      final codeLabel = e is FirebaseException ? e.code : e.runtimeType.toString();
      final reason = e is FirebaseException ? (e.message ?? logJson) : logJson;
      return buildOutcome(
        success: false,
        message: toReadableFirestoreMessage(e),
        writeResult: 'FAILED ($codeLabel)',
        failureReason: reason,
      );
    }
  }

  // --- Attendance Reports & User Settings ---

  Future<ActionResult<void>> saveReportSnapshot({
    required ReportPeriod reportType,
    required String periodKey,
    required String classId,
    required String className,
    required int totalStudents,
    required int presentCount,
    required int absentCount,
    required double percentage,
  }) async {
    final reportId = '${reportType.firestoreValue}_${classId}_$periodKey'
        .replaceAll(RegExp(r'[^a-zA-Z0-9_\-]'), '_');
    final path = 'attendance_reports/$reportId';
    try {
      final uid = _requireUserId();
      final ref = _db.collection('attendance_reports').doc(reportId);
      final existing = await ref.get();
      if (existing.exists) {
        await ref.update({
          'totalStudents': totalStudents,
          'presentCount': presentCount,
          'absentCount': absentCount,
          'attendancePercentage': percentage,
          'generatedByUid': uid,
          'updatedAt': FieldValue.serverTimestamp(),
        });
      } else {
        await ref.set({
          'reportType': reportType.firestoreValue,
          'periodKey': periodKey,
          'classId': classId,
          'className': _truncate(className, 60),
          'totalStudents': totalStudents,
          'presentCount': presentCount,
          'absentCount': absentCount,
          'attendancePercentage': percentage,
          'generatedByUid': uid,
          'createdAt': FieldValue.serverTimestamp(),
          'updatedAt': FieldValue.serverTimestamp(),
        });
      }
      return const ActionResult.success(null);
    } catch (e) {
      handleFirestoreError(e, OperationType.write, path);
      return ActionResult.failure(toReadableFirestoreMessage(e));
    }
  }

  Stream<ThemeModeOption?> observeUserTheme(String uid) {
    return _db.collection('settings').doc(uid).snapshots().map((snap) {
      if (!snap.exists) return null;
      final raw = snap.data()?['themeMode'] as String?;
      return raw == null ? null : ThemeModeOption.fromRaw(raw);
    });
  }

  Future<ActionResult<void>> saveUserTheme({
    required String uid,
    required ThemeModeOption themeMode,
    String? displayName,
    String? email,
  }) async {
    final path = 'settings/$uid';
    try {
      final authedUid = _requireUserId();
      if (authedUid != uid) {
        return const ActionResult.failure(
            "Cannot update another user's settings.");
      }
      final ref = _db.collection('settings').doc(uid);
      final existing = await ref.get();
      final cleanName = displayName?.trim();
      final cleanEmail = email?.trim();

      if (existing.exists) {
        await ref.update({
          'themeMode': themeMode.firestoreValue,
          if (cleanName != null && cleanName.isNotEmpty)
            'displayName': _truncate(cleanName, 100),
          if (cleanEmail != null && cleanEmail.isNotEmpty)
            'email': _truncate(cleanEmail, 150),
          'updatedAt': FieldValue.serverTimestamp(),
        });
      } else {
        await ref.set({
          'userId': uid,
          'themeMode': themeMode.firestoreValue,
          if (cleanName != null && cleanName.isNotEmpty)
            'displayName': _truncate(cleanName, 100),
          if (cleanEmail != null && cleanEmail.isNotEmpty)
            'email': _truncate(cleanEmail, 150),
          'createdAt': FieldValue.serverTimestamp(),
          'updatedAt': FieldValue.serverTimestamp(),
        });
      }
      return const ActionResult.success(null);
    } catch (e) {
      handleFirestoreError(e, OperationType.write, path);
      return ActionResult.failure(toReadableFirestoreMessage(e));
    }
  }

  // --- Production Database Audit & Reset ---

  Future<void> _commitChunkedWrites(List<void Function(WriteBatch)> ops) async {
    if (ops.isEmpty) return;
    const chunkSize = 420;
    for (var i = 0; i < ops.length; i += chunkSize) {
      final end = min(i + chunkSize, ops.length);
      final batch = _db.batch();
      for (var j = i; j < end; j++) {
        ops[j](batch);
      }
      await batch.commit();
    }
  }

  bool _isLikelySampleOrTestMarker(List<String?> fields) {
    const testMarkers = [
      'example.com',
      'test@',
      'sample',
      'dummy',
      'attacker',
      'fake@',
      'temp_',
    ];
    for (final value in fields) {
      if (value == null) continue;
      final lower = value.trim().toLowerCase();
      if (testMarkers.any((marker) => lower.contains(marker))) {
        return true;
      }
    }
    return false;
  }

  Future<ActionResult<DatabaseAuditReport>> runDatabaseAuditAndReset({
    required bool purgeSampleAndTestData,
    required String adminUid,
    required String adminName,
  }) async {
    try {
      _requireUserId();
      final todayKey = DateKeyUtils.todayKey();
      final nowMs = DateTime.now().millisecondsSinceEpoch;
      final writeOps = <void Function(WriteBatch)>[];

      // 1. Audit Classes & Teachers
      final classesSnap = await _db.collection('classes').get();
      final allClasses = classesSnap.docs.map(SchoolClass.fromDoc).toList();
      final existingLevels = allClasses.map((c) => c.level).toSet();
      final existingClassIds = allClasses.map((c) => c.id).toSet();

      var seededClasses = 0;
      var repairedClasses = 0;
      final validClassesById = <String, SchoolClass>{};

      final teachersSnap = await _db.collection('teachers').get();
      final rawTeachers = teachersSnap.docs.map(TeacherUser.fromDoc).toList()
        ..sort((a, b) {
          final aScore =
              (a.id == a.userId && a.accessCodeHash.isNotEmpty) ? 1 : 0;
          final bScore =
              (b.id == b.userId && b.accessCodeHash.isNotEmpty) ? 1 : 0;
          return bScore.compareTo(aScore);
        });

      final validTeachers = <TeacherUser>[];
      final seenTeacherEmails = <String>{};
      var duplicateUsersRemoved = 0;
      var purgedTestCount = 0;

      for (final t in rawTeachers) {
        final isTest = purgeSampleAndTestData &&
            _isLikelySampleOrTestMarker([t.email, t.fullName, t.id]);
        final emailKey = t.email.trim().toLowerCase();
        final isDup =
            emailKey.isNotEmpty && !seenTeacherEmails.add(emailKey);
        if (isTest) {
          purgedTestCount++;
          writeOps.add((b) => b.delete(_db.collection('teachers').doc(t.id)));
        } else if (isDup) {
          duplicateUsersRemoved++;
          writeOps.add((b) => b.delete(_db.collection('teachers').doc(t.id)));
        } else {
          validTeachers.add(t);
        }
      }
      final validTeacherIds = validTeachers.map((t) => t.id).toSet();

      // Seed missing Class 1..12
      for (var level = 1; level <= 12; level++) {
        final defaultId = 'class_${level}_A';
        if (!existingLevels.contains(level) &&
            !existingClassIds.contains(defaultId)) {
          final tier = ClassTier.fromLevel(level);
          final mode = AttendanceMode.fromLevel(level);
          validClassesById[defaultId] = SchoolClass(
            id: defaultId,
            name: 'Class $level',
            level: level,
            section: 'A',
            tier: tier.firestoreValue,
            attendanceMode: mode.firestoreValue,
            assignedTeacherIds: const [],
            createdBy: adminUid,
          );
          seededClasses++;
          writeOps.add((b) => b.set(_db.collection('classes').doc(defaultId), {
                'name': 'Class $level',
                'level': level,
                'section': 'A',
                'tier': tier.firestoreValue,
                'attendanceMode': mode.firestoreValue,
                'assignedTeacherIds': <String>[],
                'createdBy': adminUid,
                'createdAt': FieldValue.serverTimestamp(),
                'updatedAt': FieldValue.serverTimestamp(),
              }));
        }
      }

      for (final cls in allClasses) {
        final isInvalid = cls.level < 1 ||
            cls.level > 12 ||
            cls.name.trim().isEmpty ||
            (purgeSampleAndTestData &&
                _isLikelySampleOrTestMarker([cls.name, cls.id]));
        if (isInvalid) {
          purgedTestCount++;
          writeOps.add((b) => b.delete(_db.collection('classes').doc(cls.id)));
          continue;
        }
        final expectedTier = ClassTier.fromLevel(cls.level).firestoreValue;
        final expectedMode =
            AttendanceMode.fromLevel(cls.level).firestoreValue;
        final filteredTeachers = cls.assignedTeacherIds
            .where((id) => validTeacherIds.contains(id))
            .toList();
        final needsRepair = cls.tier != expectedTier ||
            cls.attendanceMode != expectedMode ||
            filteredTeachers.length != cls.assignedTeacherIds.length;
        if (needsRepair) {
          repairedClasses++;
          writeOps
              .add((b) => b.update(_db.collection('classes').doc(cls.id), {
                    'tier': expectedTier,
                    'attendanceMode': expectedMode,
                    'assignedTeacherIds': filteredTeachers,
                    'updatedAt': FieldValue.serverTimestamp(),
                  }));
        }
        validClassesById[cls.id] = cls.copyWith(
          tier: expectedTier,
          attendanceMode: expectedMode,
          assignedTeacherIds: filteredTeachers,
        );
      }

      for (final t in validTeachers) {
        final cleanAssigned = t.assignedClassIds
            .where((cid) => validClassesById.containsKey(cid))
            .toList();
        if (cleanAssigned.length != t.assignedClassIds.length) {
          writeOps.add((b) => b.update(_db.collection('teachers').doc(t.id), {
                'assignedClassIds': cleanAssigned,
                'updatedAt': FieldValue.serverTimestamp(),
              }));
        }
      }

      // 2. Audit Admins
      final adminsSnap = await _db.collection('admins').get();
      final rawAdmins = adminsSnap.docs.map(AdminUser.fromDoc).toList()
        ..sort((a, b) {
          if (a.id == adminUid && b.id != adminUid) return -1;
          if (b.id == adminUid && a.id != adminUid) return 1;
          final aHash = a.accessCodeHash.isNotEmpty ? 1 : 0;
          final bHash = b.accessCodeHash.isNotEmpty ? 1 : 0;
          return bHash.compareTo(aHash);
        });
      final seenAdminEmails = <String>{};
      for (final a in rawAdmins) {
        if (a.id == adminUid) {
          final k = a.email.trim().toLowerCase();
          if (k.isNotEmpty) seenAdminEmails.add(k);
          continue;
        }
        final isTest = purgeSampleAndTestData &&
            _isLikelySampleOrTestMarker([a.email, a.fullName, a.id]);
        final emailKey = a.email.trim().toLowerCase();
        final isDup = emailKey.isNotEmpty && !seenAdminEmails.add(emailKey);
        if (isTest) {
          purgedTestCount++;
          writeOps.add((b) => b.delete(_db.collection('admins').doc(a.id)));
        } else if (isDup) {
          duplicateUsersRemoved++;
          writeOps.add((b) => b.delete(_db.collection('admins').doc(a.id)));
        }
      }

      // 3. Audit Students
      final studentsSnap = await _db.collection('students').get();
      final rawStudents = studentsSnap.docs.map(StudentProfile.fromDoc).toList()
        ..sort((a, b) {
          final aHas = (a.email?.trim().isNotEmpty ?? false) ? 1 : 0;
          final bHas = (b.email?.trim().isNotEmpty ?? false) ? 1 : 0;
          return bHas.compareTo(aHas);
        });
      final validStudentsById = <String, StudentProfile>{};
      final seenRollPerClass = <String>{};
      final seenStudentEmails = <String>{};

      for (final s in rawStudents) {
        final targetClass = validClassesById[s.classId];
        final isTest = purgeSampleAndTestData &&
            _isLikelySampleOrTestMarker(
                [s.fullName, s.email, s.rollNumber, s.id]);
        final brokenRef = targetClass == null ||
            s.classLevel < 1 ||
            s.classLevel > 12 ||
            s.fullName.trim().length < 2;
        final rollKey = '${s.classId}::${s.rollNumber.trim().toLowerCase()}';
        final emailKey = s.email?.trim().toLowerCase() ?? '';
        final isDupRoll = !seenRollPerClass.add(rollKey);
        final isDupEmail =
            emailKey.isNotEmpty && !seenStudentEmails.add(emailKey);

        if (isTest || brokenRef) {
          purgedTestCount++;
          writeOps.add((b) => b.delete(_db.collection('students').doc(s.id)));
        } else if (isDupRoll || isDupEmail) {
          duplicateUsersRemoved++;
          writeOps.add((b) => b.delete(_db.collection('students').doc(s.id)));
        } else {
          if (s.className != targetClass.name ||
              s.classLevel != targetClass.level ||
              s.section != targetClass.section) {
            writeOps
                .add((b) => b.update(_db.collection('students').doc(s.id), {
                      'className': targetClass.name,
                      'classLevel': targetClass.level,
                      'section': targetClass.section,
                      'updatedAt': FieldValue.serverTimestamp(),
                    }));
          }
          validStudentsById[s.id] = s;
        }
      }

      // 4. Audit Attendance Records & Sessions
      final recordsSnap = await _db.collection('attendance_records').get();
      final rawRecords = recordsSnap.docs.map(AttendanceRecord.fromDoc).toList();
      final sessionsSnap = await _db.collection('attendance_sessions').get();
      final rawSessions =
          sessionsSnap.docs.map(AttendanceSession.fromDoc).toList();

      var invalidRecordsCleaned = 0;
      var expiredSessionsClosed = 0;
      var autoAbsentCount = 0;
      final survivingStudentDayKeys = <String>{};

      final validStatuses =
          AttendanceStatus.values.map((e) => e.firestoreValue).toSet();
      final validMethods =
          AttendanceMethod.values.map((e) => e.firestoreValue).toSet();

      for (final rec in rawRecords) {
        final studentOk = validStudentsById.containsKey(rec.studentId);
        final classOk = validClassesById.containsKey(rec.classId);
        final dateOk = DateKeyUtils.isValidDateKey(rec.dateKey);
        final statusOk = validStatuses.contains(rec.status);
        final methodOk = validMethods.contains(rec.method);
        final isTestRec = purgeSampleAndTestData &&
            _isLikelySampleOrTestMarker(
                [rec.studentName, rec.notes, rec.markedByName]);

        if (!studentOk ||
            !classOk ||
            !dateOk ||
            !statusOk ||
            !methodOk ||
            isTestRec) {
          if (isTestRec) {
            purgedTestCount++;
          } else {
            invalidRecordsCleaned++;
          }
          writeOps.add(
              (b) => b.delete(_db.collection('attendance_records').doc(rec.id)));
        } else {
          survivingStudentDayKeys
              .add('${rec.classId}_${rec.dateKey}_${rec.studentId}');
        }
      }

      for (final sess in rawSessions) {
        final classOk = validClassesById.containsKey(sess.classId);
        final dateOk = DateKeyUtils.isValidDateKey(sess.dateKey);
        final isTestSess = purgeSampleAndTestData &&
            (_isLikelySampleOrTestMarker(
                    [sess.className, sess.teacherName, sess.id]) ||
                (sess.dateKey.compareTo(todayKey) < 0 &&
                    sess.statusEnum == SessionStatus.open));

        final hasStudentsInClass =
            validStudentsById.values.any((s) => s.classId == sess.classId);
        if (!classOk ||
            !dateOk ||
            (purgeSampleAndTestData && isTestSess && !hasStudentsInClass)) {
          purgedTestCount++;
          writeOps.add((b) =>
              b.delete(_db.collection('attendance_sessions').doc(sess.id)));
          continue;
        }

        final isExpiredOpen = sess.statusEnum == SessionStatus.open &&
            (sess.dateKey.compareTo(todayKey) < 0 ||
                nowMs > sess.expiresAtEpochMs);
        if (isExpiredOpen) {
          expiredSessionsClosed++;
          if (purgeSampleAndTestData &&
              sess.dateKey.compareTo(todayKey) < 0) {
            writeOps.add((b) =>
                b.delete(_db.collection('attendance_sessions').doc(sess.id)));
          } else {
            writeOps.add((b) =>
                b.update(_db.collection('attendance_sessions').doc(sess.id), {
                  'status': SessionStatus.closed.firestoreValue,
                  'autoAbsentProcessed': true,
                  'updatedAt': FieldValue.serverTimestamp(),
                }));
            if (!sess.autoAbsentProcessed &&
                sess.modeEnum == AttendanceMode.otp) {
              final classStudents = validStudentsById.values
                  .where((s) => s.classId == sess.classId);
              final cleanAdmin = _truncate(
                adminName.trim().isEmpty
                    ? 'System Auto-Absent'
                    : adminName.trim(),
                100,
              );
              for (final stu in classStudents) {
                final recKey = '${sess.classId}_${sess.dateKey}_${stu.id}';
                if (!survivingStudentDayKeys.contains(recKey)) {
                  autoAbsentCount++;
                  survivingStudentDayKeys.add(recKey);
                  writeOps.add((b) => b.set(
                        _db.collection('attendance_records').doc(recKey),
                        {
                          'studentId': stu.id,
                          'studentName': _truncate(stu.fullName, 100),
                          'rollNumber': _truncate(stu.rollNumber, 30),
                          'classId': sess.classId,
                          'className': _truncate(sess.className, 60),
                          'dateKey': sess.dateKey,
                          'monthKey': sess.dateKey.substring(0, 7),
                          'yearKey': sess.dateKey.substring(0, 4),
                          'status': AttendanceStatus.absent.firestoreValue,
                          'method': AttendanceMethod.autoAbsent.firestoreValue,
                          'sessionId': sess.id,
                          'markedByUid': adminUid,
                          'markedByName': cleanAdmin,
                          'notes': 'Auto-marked absent for expired OTP session',
                          'createdAt': FieldValue.serverTimestamp(),
                          'updatedAt': FieldValue.serverTimestamp(),
                        },
                      ));
                }
              }
            }
          }
        }
      }

      // 5. Audit Attendance Reports
      final reportsSnap = await _db.collection('attendance_reports').get();
      final rawReports =
          reportsSnap.docs.map(AttendanceReportModel.fromDoc).toList();
      var invalidReportsCleaned = 0;
      for (final rep in rawReports) {
        final classRefOk =
            rep.classId == 'ALL' || validClassesById.containsKey(rep.classId);
        final validStats = rep.totalStudents >= 0 &&
            rep.presentCount >= 0 &&
            rep.absentCount >= 0;
        final isTestRep = purgeSampleAndTestData &&
            _isLikelySampleOrTestMarker(
                [rep.className, rep.periodKey, rep.id]);
        if (!classRefOk || !validStats || isTestRep) {
          invalidReportsCleaned++;
          writeOps.add(
              (b) => b.delete(_db.collection('attendance_reports').doc(rep.id)));
        }
      }

      await _commitChunkedWrites(writeOps);

      final summary = [
        'Classes verified: ${validClassesById.length} (seeded $seededClasses, repaired $repairedClasses)',
        'Duplicates removed: $duplicateUsersRemoved user record(s)',
        'Expired OTP sessions closed: $expiredSessionsClosed (auto-absent: $autoAbsentCount)',
        'Orphaned/invalid records removed: $invalidRecordsCleaned • Reports cleaned: $invalidReportsCleaned',
        'Test/sample entries purged: $purgedTestCount',
      ];

      return ActionResult.success(
        DatabaseAuditReport(
          seededClassesCount: seededClasses,
          repairedClassesCount: repairedClasses,
          duplicateUsersRemoved: duplicateUsersRemoved,
          expiredSessionsClosed: expiredSessionsClosed,
          autoAbsentMarkedCount: autoAbsentCount,
          invalidRecordsCleaned: invalidRecordsCleaned,
          invalidReportsCleaned: invalidReportsCleaned,
          purgedTestEntriesCount: purgedTestCount,
          summaryLines: summary,
        ),
      );
    } catch (e) {
      handleFirestoreError(e, OperationType.write, 'database_audit');
      return ActionResult.failure(toReadableFirestoreMessage(e));
    }
  }

  Future<ActionResult<FactoryResetDiagnostics>> performFactoryReset({
    required String adminUid,
    required String accessCodeInput,
    required Future<String> Function() storageCleanup,
  }) async {
    try {
      final verifiedUid = _requireUserId();
      if (verifiedUid != adminUid) {
        return const ActionResult.failure(
            'Only the signed-in Administrator can execute Factory Reset.');
      }
      if (AccessCodeSecurity.verifyAndHash(accessCodeInput) == null) {
        return const ActionResult.failure('Invalid Admin Access Code.');
      }

      // 1. Delete uploaded photos/avatars from Firebase Storage
      final storageStatus = await storageCleanup();

      // 2. Delete all data collections (keep self admin until LAST so isAdmin() stays true)
      final deleteOps = <void Function(WriteBatch)>[];
      const collectionsToWipe = [
        'attendance_records',
        'attendance_reports',
        'attendance_sessions',
        'students',
        'teachers',
        'settings',
        'classes',
      ];
      for (final col in collectionsToWipe) {
        final snap = await _db.collection(col).get();
        for (final doc in snap.docs) {
          final ref = doc.reference;
          deleteOps.add((b) => b.delete(ref));
        }
      }
      await _commitChunkedWrites(deleteOps);

      // 3. Recreate fresh Class 1..12 with Section A and empty teacher assignments
      final classCreateOps = <void Function(WriteBatch)>[];
      for (var level = 1; level <= 12; level++) {
        final classId = 'class_${level}_A';
        final docRef = _db.collection('classes').doc(classId);
        classCreateOps.add((b) => b.set(docRef, {
              'name': 'Class $level',
              'level': level,
              'section': 'A',
              'tier': ClassTier.fromLevel(level).firestoreValue,
              'attendanceMode':
                  AttendanceMode.fromLevel(level).firestoreValue,
              'assignedTeacherIds': <String>[],
              'createdBy': verifiedUid,
              'createdAt': FieldValue.serverTimestamp(),
              'updatedAt': FieldValue.serverTimestamp(),
            }));
      }
      await _commitChunkedWrites(classCreateOps);

      // 4. Delete system_state/install so next launch triggers "Create First Admin"
      final installRef = _db.collection('system_state').doc('install');
      if ((await installRef.get()).exists) {
        await installRef.delete();
      }

      // 5. Verify post-wipe counts while isAdmin() is still active
      final teachersCount = (await _db.collection('teachers').get()).size;
      final studentsCount = (await _db.collection('students').get()).size;
      final classesCount = (await _db.collection('classes').get()).size;
      final recordsCount =
          (await _db.collection('attendance_records').get()).size;
      final reportsCount =
          (await _db.collection('attendance_reports').get()).size;
      final sessionsCount =
          (await _db.collection('attendance_sessions').get()).size;

      // 6. Delete other admins first, then self admin LAST
      final adminsSnap = await _db.collection('admins').get();
      final otherAdminDeletes = adminsSnap.docs
          .where((doc) => doc.id != verifiedUid)
          .map<void Function(WriteBatch)>((doc) {
        final ref = doc.reference;
        return (b) => b.delete(ref);
      }).toList();
      await _commitChunkedWrites(otherAdminDeletes);

      final selfAdminRef = _db.collection('admins').doc(verifiedUid);
      if ((await selfAdminRef.get()).exists) {
        await selfAdminRef.delete();
      }

      var selfStillExists = false;
      try {
        selfStillExists = (await selfAdminRef.get()).exists;
      } catch (_) {
        selfStillExists = false;
      }
      final adminsCount = selfStillExists ? 1 : 0;

      final diagnostics = FactoryResetDiagnostics(
        totalAdmins: adminsCount,
        totalTeachers: teachersCount,
        totalStudents: studentsCount,
        totalClasses: classesCount,
        totalAttendanceRecords: recordsCount,
        totalReports: reportsCount,
        totalOtpSessions: sessionsCount,
        storageCleanupStatus: storageStatus,
        executedAtLabel: DateKeyUtils.todayKey(),
      );
      developer.log(
        '[FactoryResetDiagnostics] Total Admins=$adminsCount | Total Teachers=$teachersCount | '
        'Total Students=$studentsCount | Total Classes=$classesCount | '
        'Total Attendance Records=$recordsCount | Total Reports=$reportsCount | '
        'Total OTP Sessions=$sessionsCount | Storage=$storageStatus',
        name: 'FactoryResetDiag',
      );
      return ActionResult.success(diagnostics);
    } catch (e) {
      handleFirestoreError(e, OperationType.write, 'factory_reset');
      return ActionResult.failure(toReadableFirestoreMessage(e));
    }
  }
}
