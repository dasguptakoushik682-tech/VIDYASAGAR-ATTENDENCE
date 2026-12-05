import 'package:firebase_auth/firebase_auth.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:image_picker/image_picker.dart';
import '../core/utils/date_and_report_utils.dart';
import '../core/utils/firestore_error_handler.dart';
import '../data/attendance_repository.dart';
import '../data/auth_service.dart';
import '../data/storage_repository.dart';
import '../data/theme_preferences.dart';
import '../models/models.dart';

// --- Core Singletons ---

final themePreferencesProvider = Provider<ThemePreferences>((ref) {
  return ThemePreferences();
});

final authServiceProvider = Provider<AuthService>((ref) {
  return AuthService();
});

final attendanceRepositoryProvider = Provider<AttendanceRepository>((ref) {
  return AttendanceRepository();
});

final storageRepositoryProvider = Provider<StorageRepository>((ref) {
  return StorageRepository();
});

// --- Theme State ---

class ThemeNotifier extends StateNotifier<ThemeModeOption> {
  final ThemePreferences _prefs;

  ThemeNotifier(this._prefs) : super(ThemeModeOption.system) {
    _load();
  }

  Future<void> _load() async {
    state = await _prefs.loadLocalTheme();
  }

  Future<void> setTheme(ThemeModeOption mode, {User? currentUser, AttendanceRepository? repo}) async {
    state = mode;
    await _prefs.saveLocalTheme(mode);
    if (currentUser != null && repo != null) {
      await repo.saveUserTheme(
        uid: currentUser.uid,
        themeMode: mode,
        displayName: currentUser.displayName,
        email: currentUser.email,
      );
    }
  }

  Future<void> applyRemoteTheme(ThemeModeOption mode) async {
    state = mode;
    await _prefs.saveLocalTheme(mode);
  }
}

final themeProvider = StateNotifierProvider<ThemeNotifier, ThemeModeOption>((ref) {
  return ThemeNotifier(ref.watch(themePreferencesProvider));
});

// --- Auth & App Root State ---

final authStateProvider = StreamProvider<User?>((ref) {
  return ref.watch(authServiceProvider).authStateChanges();
});

class AppSessionState {
  final ResolvedUserSession resolvedSession;
  final bool isFirstAdminSetupPending;
  final bool actionLoading;
  final String? actionMessage;
  final FactoryResetDiagnostics? factoryResetDiagnostics;

  const AppSessionState({
    this.resolvedSession = const SessionLoading(),
    this.isFirstAdminSetupPending = false,
    this.actionLoading = false,
    this.actionMessage,
    this.factoryResetDiagnostics,
  });

  AppSessionState copyWith({
    ResolvedUserSession? resolvedSession,
    bool? isFirstAdminSetupPending,
    bool? actionLoading,
    String? Function()? actionMessage,
    FactoryResetDiagnostics? Function()? factoryResetDiagnostics,
  }) {
    return AppSessionState(
      resolvedSession: resolvedSession ?? this.resolvedSession,
      isFirstAdminSetupPending:
          isFirstAdminSetupPending ?? this.isFirstAdminSetupPending,
      actionLoading: actionLoading ?? this.actionLoading,
      actionMessage: actionMessage != null ? actionMessage() : this.actionMessage,
      factoryResetDiagnostics: factoryResetDiagnostics != null
          ? factoryResetDiagnostics()
          : this.factoryResetDiagnostics,
    );
  }
}

class AppSessionNotifier extends StateNotifier<AppSessionState> {
  final AttendanceRepository _repo;
  final StorageRepository _storageRepo;
  final AuthService _authService;
  final Ref _ref;
  String? _loadedUid;

  AppSessionNotifier(
    this._repo,
    this._storageRepo,
    this._authService,
    this._ref,
  ) : super(const AppSessionState());

  Future<void> onAuthUserChanged(User? user) async {
    if (user == null) {
      _loadedUid = null;
      state = state.copyWith(
        resolvedSession: const SessionNeedsRoleSetup(),
        isFirstAdminSetupPending: false,
        actionLoading: false,
      );
      return;
    }
    if (_loadedUid == user.uid && state.resolvedSession is! SessionLoading) {
      return;
    }
    _loadedUid = user.uid;
    await refreshSession(user.uid, silent: false);
    _listenRemoteTheme(user.uid);
  }

  void _listenRemoteTheme(String uid) {
    _repo.observeUserTheme(uid).listen((remote) {
      if (remote != null) {
        _ref.read(themeProvider.notifier).applyRemoteTheme(remote);
      }
    }, onError: (_) {});
  }

  Future<void> refreshSession(String uid, {bool silent = false}) async {
    if (!silent) {
      state = state.copyWith(resolvedSession: const SessionLoading());
    }
    final res = await _repo.resolveCurrentRole(uid);
    if (res.isSuccess && res.data != null) {
      final resolved = res.data!;
      var pendingFirstAdmin = false;
      if (resolved is SessionNeedsRoleSetup) {
        pendingFirstAdmin = await _repo.isFirstAdminSetupPending();
      }
      state = state.copyWith(
        resolvedSession: resolved,
        isFirstAdminSetupPending: pendingFirstAdmin,
      );
    } else if (!silent) {
      state = state.copyWith(
        resolvedSession: SessionError(res.error ?? 'Unable to resolve session.'),
      );
    }
  }

  void clearMessage() {
    state = state.copyWith(actionMessage: () => null);
  }

  void setFactoryResetCompleted(FactoryResetDiagnostics diagnostics) {
    state = state.copyWith(factoryResetDiagnostics: () => diagnostics);
  }

  void dismissFactoryResetDialog() {
    state = state.copyWith(factoryResetDiagnostics: () => null);
  }

  Future<void> verifyAdminAccess({
    required User user,
    required String accessCode,
    required String fullName,
    String? emailOverride,
  }) async {
    state = state.copyWith(actionLoading: true, actionMessage: () => null);
    final res = await _repo.verifyAndSaveAdmin(
      fullName: fullName.trim().isEmpty
          ? (user.displayName ?? 'Institute Admin')
          : fullName,
      email: (emailOverride?.trim().isNotEmpty == true)
          ? emailOverride!.trim()
          : (user.email ?? ''),
      photoUrl: user.photoURL,
      accessCodeInput: accessCode,
    );
    if (res.isSuccess && res.data != null) {
      state = state.copyWith(
        actionLoading: false,
        isFirstAdminSetupPending: false,
        resolvedSession: AdminSession(res.data!),
      );
    } else {
      state = state.copyWith(
        actionLoading: false,
        actionMessage: () => res.error,
      );
    }
  }

  Future<void> verifyTeacherAccess({
    required User user,
    required String accessCode,
    required String fullName,
    required String subject,
    required Gender gender,
    XFile? pickedPhoto,
  }) async {
    state = state.copyWith(actionLoading: true, actionMessage: () => null);
    var resolvedPhotoUrl = user.photoURL;
    String? warningMsg;
    if (pickedPhoto != null) {
      final uploadRes = await _storageRepo.uploadProfilePhotoWithDetails(
        folder: 'teachers',
        ownerId: user.uid,
        file: pickedPhoto,
      );
      if (uploadRes.isSuccess && uploadRes.data != null) {
        resolvedPhotoUrl = uploadRes.data!.url;
      } else {
        warningMsg =
            '${uploadRes.error ?? "Photo upload skipped."} Saving profile with default avatar.';
      }
    }
    final res = await _repo.verifyAndSaveTeacher(
      fullName: fullName.trim().isEmpty
          ? (user.displayName ?? 'Institute Teacher')
          : fullName,
      email: user.email ?? '',
      subject: subject,
      gender: gender,
      photoUrl: resolvedPhotoUrl,
      accessCodeInput: accessCode,
    );
    if (res.isSuccess && res.data != null) {
      state = state.copyWith(
        actionLoading: false,
        resolvedSession: TeacherSession(res.data!),
        actionMessage: () => warningMsg,
      );
    } else {
      state = state.copyWith(
        actionLoading: false,
        actionMessage: () => res.error ?? warningMsg,
      );
    }
  }

  Future<void> registerStudent({
    required User user,
    required String fullName,
    required String rollNumber,
    required int classLevel,
    required String section,
    required Gender gender,
    XFile? pickedPhoto,
    SchoolClass? existingClass,
  }) async {
    state = state.copyWith(actionLoading: true, actionMessage: () => null);
    String? uploadedUrl;
    String? warningMsg;
    if (pickedPhoto != null) {
      final uploadRes = await _storageRepo.uploadProfilePhotoWithDetails(
        folder: 'students',
        ownerId: user.uid,
        file: pickedPhoto,
      );
      if (uploadRes.isSuccess && uploadRes.data != null) {
        uploadedUrl = uploadRes.data!.url;
      } else {
        warningMsg =
            '${uploadRes.error ?? "Photo upload skipped."} Saving profile with default avatar.';
      }
    }
    final res = await _repo.registerStudent(
      fullName: fullName,
      rollNumber: rollNumber,
      classLevel: classLevel,
      section: section,
      gender: gender,
      photoUrl: uploadedUrl,
      existingClass: existingClass,
    );
    if (res.isSuccess && res.data != null) {
      state = state.copyWith(
        actionLoading: false,
        resolvedSession: StudentSession(res.data!),
        actionMessage: () => warningMsg,
      );
    } else {
      state = state.copyWith(
        actionLoading: false,
        actionMessage: () => res.error ?? warningMsg,
      );
    }
  }

  Future<void> signOut() async {
    await _authService.signOutWithCleanup();
    _loadedUid = null;
    state = const AppSessionState(
      resolvedSession: SessionNeedsRoleSetup(),
    );
  }
}

final appSessionProvider =
    StateNotifierProvider<AppSessionNotifier, AppSessionState>((ref) {
  return AppSessionNotifier(
    ref.watch(attendanceRepositoryProvider),
    ref.watch(storageRepositoryProvider),
    ref.watch(authServiceProvider),
    ref,
  );
});

// --- Shared Real-Time Collection Streams ---

final classesStreamProvider = StreamProvider<List<SchoolClass>>((ref) {
  final user = ref.watch(authStateProvider).valueOrNull;
  if (user == null) return const Stream.empty();
  return ref.watch(attendanceRepositoryProvider).observeClasses();
});

final studentRecordsStreamProvider =
    StreamProvider.family<List<AttendanceRecord>, String>((ref, studentId) {
  final user = ref.watch(authStateProvider).valueOrNull;
  if (user == null) return const Stream.empty();
  return ref
      .watch(attendanceRepositoryProvider)
      .observeStudentAttendance(studentId);
});

final classStudentsStreamProvider =
    StreamProvider.family<List<StudentProfile>, String>((ref, classId) {
  final user = ref.watch(authStateProvider).valueOrNull;
  if (user == null || classId.isEmpty) return const Stream.empty();
  return ref.watch(attendanceRepositoryProvider).observeClassStudents(classId);
});

final classRecordsStreamProvider =
    StreamProvider.family<List<AttendanceRecord>, String>((ref, classId) {
  final user = ref.watch(authStateProvider).valueOrNull;
  if (user == null || classId.isEmpty) return const Stream.empty();
  return ref
      .watch(attendanceRepositoryProvider)
      .observeClassAttendance(classId);
});

final todayClassSessionStreamProvider =
    StreamProvider.family<AttendanceSession?, String>((ref, classId) {
  final user = ref.watch(authStateProvider).valueOrNull;
  if (user == null || classId.isEmpty) return Stream.value(null);
  return ref
      .watch(attendanceRepositoryProvider)
      .observeTodayClassSession(classId, DateKeyUtils.todayKey());
});

final allStudentsStreamProvider = StreamProvider<List<StudentProfile>>((ref) {
  final user = ref.watch(authStateProvider).valueOrNull;
  if (user == null) return const Stream.empty();
  return ref.watch(attendanceRepositoryProvider).observeAllStudents();
});

final allRecordsStreamProvider = StreamProvider<List<AttendanceRecord>>((ref) {
  final user = ref.watch(authStateProvider).valueOrNull;
  if (user == null) return const Stream.empty();
  return ref.watch(attendanceRepositoryProvider).observeAllAttendanceRecords();
});

final allTeachersStreamProvider = StreamProvider<List<TeacherUser>>((ref) {
  final user = ref.watch(authStateProvider).valueOrNull;
  if (user == null) return const Stream.empty();
  return ref.watch(attendanceRepositoryProvider).observeAllTeachers();
});

final allAdminsStreamProvider = StreamProvider<List<AdminUser>>((ref) {
  final user = ref.watch(authStateProvider).valueOrNull;
  if (user == null) return const Stream.empty();
  return ref.watch(attendanceRepositoryProvider).observeAllAdmins();
});

final allSessionsStreamProvider =
    StreamProvider<List<AttendanceSession>>((ref) {
  final user = ref.watch(authStateProvider).valueOrNull;
  if (user == null) return const Stream.empty();
  return ref.watch(attendanceRepositoryProvider).observeAllSessions();
});

// --- Student Actions Controller ---

class StudentActionState {
  final bool isSubmitting;
  final FeedbackMessage? feedback;
  final OtpSubmissionDiagnostics? otpDiagnostics;
  final StudentProfile? overrideProfile;

  const StudentActionState({
    this.isSubmitting = false,
    this.feedback,
    this.otpDiagnostics,
    this.overrideProfile,
  });

  StudentActionState copyWith({
    bool? isSubmitting,
    FeedbackMessage? Function()? feedback,
    OtpSubmissionDiagnostics? Function()? otpDiagnostics,
    StudentProfile? Function()? overrideProfile,
  }) {
    return StudentActionState(
      isSubmitting: isSubmitting ?? this.isSubmitting,
      feedback: feedback != null ? feedback() : this.feedback,
      otpDiagnostics:
          otpDiagnostics != null ? otpDiagnostics() : this.otpDiagnostics,
      overrideProfile:
          overrideProfile != null ? overrideProfile() : this.overrideProfile,
    );
  }
}

class StudentController extends StateNotifier<StudentActionState> {
  final AttendanceRepository _repo;
  final StorageRepository _storageRepo;

  StudentController(this._repo, this._storageRepo)
      : super(const StudentActionState());

  void clearFeedback() => state = state.copyWith(feedback: () => null);

  Future<void> submitOtp(StudentProfile student, String enteredOtp) async {
    state = state.copyWith(isSubmitting: true, feedback: () => null);
    final outcome = await _repo.submitStudentOtpAttendance(
      student: student,
      enteredOtp: enteredOtp,
      dateKey: DateKeyUtils.todayKey(),
    );
    state = state.copyWith(
      isSubmitting: false,
      otpDiagnostics: () => outcome.diagnostics,
      feedback: () => FeedbackMessage(outcome.success, outcome.message),
    );
  }

  Future<void> uploadPhoto({
    required StudentProfile student,
    required XFile file,
    required VoidCallback onPhotoUpdated,
  }) async {
    state = state.copyWith(isSubmitting: true, feedback: () => null);
    final uploadRes = await _storageRepo.uploadProfilePhotoWithDetails(
      folder: 'students',
      ownerId: student.id,
      file: file,
    );
    if (!uploadRes.isSuccess || uploadRes.data == null) {
      state = state.copyWith(
        isSubmitting: false,
        feedback: () => FeedbackMessage(
          false,
          uploadRes.error ?? 'Could not process selected photo.',
        ),
      );
      return;
    }
    final outcome = uploadRes.data!;
    final updateRes = await _repo.updateStudentPhoto(student.id, outcome.url);
    if (updateRes.isSuccess) {
      state = state.copyWith(
        isSubmitting: false,
        overrideProfile: () => student.copyWith(photoUrl: outcome.url),
        feedback: () => FeedbackMessage(true, outcome.statusMessage),
      );
      onPhotoUpdated();
    } else {
      state = state.copyWith(
        isSubmitting: false,
        feedback: () => FeedbackMessage(
          false,
          updateRes.error ?? 'Failed to save photo URL.',
        ),
      );
    }
  }
}

final studentControllerProvider =
    StateNotifierProvider<StudentController, StudentActionState>((ref) {
  return StudentController(
    ref.watch(attendanceRepositoryProvider),
    ref.watch(storageRepositoryProvider),
  );
});

// --- Teacher & Admin Shared Action State ---

class DashboardActionState {
  final bool isBusy;
  final FeedbackMessage? feedback;
  final DatabaseAuditReport? auditReport;
  final TeacherUser? overrideTeacher;

  const DashboardActionState({
    this.isBusy = false,
    this.feedback,
    this.auditReport,
    this.overrideTeacher,
  });

  DashboardActionState copyWith({
    bool? isBusy,
    FeedbackMessage? Function()? feedback,
    DatabaseAuditReport? Function()? auditReport,
    TeacherUser? Function()? overrideTeacher,
  }) {
    return DashboardActionState(
      isBusy: isBusy ?? this.isBusy,
      feedback: feedback != null ? feedback() : this.feedback,
      auditReport: auditReport != null ? auditReport() : this.auditReport,
      overrideTeacher:
          overrideTeacher != null ? overrideTeacher() : this.overrideTeacher,
    );
  }
}

class TeacherController extends StateNotifier<DashboardActionState> {
  final AttendanceRepository _repo;
  final StorageRepository _storageRepo;

  TeacherController(this._repo, this._storageRepo)
      : super(const DashboardActionState());

  StorageHealthStatus storageHealth() =>
      _storageRepo.inspectStorageConfiguration();

  void clearFeedback() => state = state.copyWith(feedback: () => null);
  void setFeedback(bool success, String message) =>
      state = state.copyWith(feedback: () => FeedbackMessage(success, message));

  Future<void> seedClasses(String actorUid) =>
      _repo.seedDefaultClassesIfNeeded(actorUid);

  Future<void> uploadTeacherPhoto({
    required TeacherUser teacher,
    required XFile file,
    required VoidCallback onPhotoUpdated,
  }) async {
    state = state.copyWith(isBusy: true);
    final uploadRes = await _storageRepo.uploadProfilePhotoWithDetails(
      folder: 'teachers',
      ownerId: teacher.id,
      file: file,
    );
    if (!uploadRes.isSuccess || uploadRes.data == null) {
      state = state.copyWith(
        isBusy: false,
        feedback: () => FeedbackMessage(
          false,
          uploadRes.error ?? 'Teacher photo upload failed',
        ),
      );
      return;
    }
    final outcome = uploadRes.data!;
    final updateRes = await _repo.updateTeacherPhoto(teacher.id, outcome.url);
    if (updateRes.isSuccess) {
      state = state.copyWith(
        isBusy: false,
        overrideTeacher: () => teacher.copyWith(photoUrl: outcome.url),
        feedback: () => FeedbackMessage(true, outcome.statusMessage),
      );
      onPhotoUpdated();
    } else {
      state = state.copyWith(
        isBusy: false,
        feedback: () => FeedbackMessage(
          false,
          updateRes.error ?? 'Failed to update teacher photo',
        ),
      );
    }
  }

  Future<void> uploadJuniorStudentPhoto(
      StudentProfile student, XFile file) async {
    if (student.classLevel > 8) {
      setFeedback(false,
          'Teachers can update photos only for Junior classes (1–8).');
      return;
    }
    state = state.copyWith(isBusy: true);
    final uploadRes = await _storageRepo.uploadProfilePhotoWithDetails(
      folder: 'students',
      ownerId: student.id,
      file: file,
    );
    if (!uploadRes.isSuccess || uploadRes.data == null) {
      state = state.copyWith(
        isBusy: false,
        feedback: () => FeedbackMessage(
          false,
          uploadRes.error ?? 'Student photo upload failed',
        ),
      );
      return;
    }
    final updateRes =
        await _repo.updateStudentPhoto(student.id, uploadRes.data!.url);
    state = state.copyWith(
      isBusy: false,
      feedback: () => updateRes.isSuccess
          ? FeedbackMessage(true, 'Photo updated for ${student.fullName}!')
          : FeedbackMessage(false, updateRes.error ?? 'Failed to save photo'),
    );
  }

  Future<void> openDailySession(
      SchoolClass schoolClass, TeacherUser teacher) async {
    state = state.copyWith(isBusy: true);
    final res = await _repo.openOrGetDailySession(
      schoolClass: schoolClass,
      teacherUid: teacher.id,
      teacherName: teacher.fullName,
      dateKey: DateKeyUtils.todayKey(),
    );
    state = state.copyWith(
      isBusy: false,
      feedback: () {
        if (res.isSuccess && res.data != null) {
          final session = res.data!;
          final msg = session.otpCode.isNotEmpty
              ? 'Daily OTP generated: ${session.otpCode}'
              : 'Attendance session opened for ${schoolClass.displayTitle}';
          return FeedbackMessage(true, msg);
        }
        return FeedbackMessage(false, res.error ?? 'Failed to open session.');
      },
    );
  }

  Future<void> closeSessionAndAutoAbsent({
    required AttendanceSession session,
    required List<StudentProfile> students,
    required List<AttendanceRecord> recordsForDay,
    required TeacherUser teacher,
  }) async {
    state = state.copyWith(isBusy: true);
    final res = await _repo.closeSessionAndAutoAbsent(
      session: session,
      classStudents: students,
      existingRecordsForDay: recordsForDay,
      markerUid: teacher.id,
      markerName: teacher.fullName,
    );
    state = state.copyWith(
      isBusy: false,
      feedback: () => res.isSuccess
          ? FeedbackMessage(true,
              'Session closed. ${res.data ?? 0} unmarked student(s) automatically marked Absent.')
          : FeedbackMessage(false, res.error ?? 'Unable to close session'),
    );
  }

  Future<void> markStudentAttendance({
    required StudentProfile student,
    required SchoolClass schoolClass,
    required AttendanceStatus status,
    required AttendanceMethod method,
    required TeacherUser teacher,
    String? dateKey,
    String? notes,
    bool showSuccessFeedback = false,
  }) async {
    final activeDate = dateKey ?? DateKeyUtils.todayKey();
    final sessionRes = await _repo.openOrGetDailySession(
      schoolClass: schoolClass,
      teacherUid: teacher.id,
      teacherName: teacher.fullName,
      dateKey: activeDate,
    );
    final sessionId = sessionRes.data?.id ?? '${schoolClass.id}_$activeDate';
    final res = await _repo.markOrOverrideAttendance(
      student: student,
      classId: schoolClass.id,
      className: schoolClass.displayTitle,
      dateKey: activeDate,
      sessionId: sessionId,
      status: status,
      method: method,
      markerUid: teacher.id,
      markerName: teacher.fullName,
      notes: notes,
    );
    if (!res.isSuccess) {
      setFeedback(false, res.error ?? 'Failed to mark attendance');
    } else if (showSuccessFeedback) {
      setFeedback(true, '${student.fullName} marked ${status.label}.');
    }
  }

  Future<void> createJuniorStudent({
    required String fullName,
    required String rollNumber,
    required SchoolClass schoolClass,
    required Gender gender,
  }) async {
    if (schoolClass.level > 8) {
      setFeedback(
          false, 'Teachers can add students only in Junior classes (1–8).');
      return;
    }
    state = state.copyWith(isBusy: true);
    final res = await _repo.adminCreateStudent(
      fullName: fullName,
      rollNumber: rollNumber,
      schoolClass: schoolClass,
      gender: gender,
    );
    state = state.copyWith(
      isBusy: false,
      feedback: () => res.isSuccess
          ? FeedbackMessage(
              true, 'Student added to ${schoolClass.displayTitle}.')
          : FeedbackMessage(false, res.error ?? 'Unable to add student.'),
    );
  }

  Future<void> updateJuniorStudent({
    required String studentId,
    required String fullName,
    required String rollNumber,
    required SchoolClass schoolClass,
    required Gender gender,
  }) async {
    if (schoolClass.level > 8) {
      setFeedback(
          false, 'Teachers can edit students only in Junior classes (1–8).');
      return;
    }
    state = state.copyWith(isBusy: true);
    final res = await _repo.adminUpdateStudent(
      studentId: studentId,
      fullName: fullName,
      rollNumber: rollNumber,
      schoolClass: schoolClass,
      gender: gender,
    );
    state = state.copyWith(
      isBusy: false,
      feedback: () => res.isSuccess
          ? const FeedbackMessage(true, 'Student updated.')
          : FeedbackMessage(false, res.error ?? 'Unable to update student.'),
    );
  }

  Future<void> deleteJuniorStudent(StudentProfile student) async {
    if (student.classLevel > 8) {
      setFeedback(
          false, 'Teachers can delete students only in Junior classes (1–8).');
      return;
    }
    state = state.copyWith(isBusy: true);
    final res = await _repo.deleteStudent(student.id);
    state = state.copyWith(
      isBusy: false,
      feedback: () => res.isSuccess
          ? FeedbackMessage(true, '${student.fullName} removed.')
          : FeedbackMessage(false, res.error ?? 'Unable to delete student.'),
    );
  }

  Future<void> saveReportSnapshot({
    required ReportPeriod period,
    required String periodKey,
    required SchoolClass schoolClass,
    required int totalStudents,
    required int present,
    required int absent,
    required double percentage,
  }) async {
    state = state.copyWith(isBusy: true);
    final res = await _repo.saveReportSnapshot(
      reportType: period,
      periodKey: periodKey,
      classId: schoolClass.id,
      className: schoolClass.displayTitle,
      totalStudents: totalStudents,
      presentCount: present,
      absentCount: absent,
      percentage: percentage,
    );
    state = state.copyWith(
      isBusy: false,
      feedback: () => res.isSuccess
          ? FeedbackMessage(true, '${period.label} report saved to Firestore.')
          : FeedbackMessage(false, res.error ?? 'Unable to save report.'),
    );
  }
}

final teacherControllerProvider =
    StateNotifierProvider<TeacherController, DashboardActionState>((ref) {
  return TeacherController(
    ref.watch(attendanceRepositoryProvider),
    ref.watch(storageRepositoryProvider),
  );
});

class AdminController extends StateNotifier<DashboardActionState> {
  final AttendanceRepository _repo;
  final StorageRepository _storageRepo;

  AdminController(this._repo, this._storageRepo)
      : super(const DashboardActionState());

  StorageHealthStatus storageHealth() =>
      _storageRepo.inspectStorageConfiguration();

  void clearFeedback() => state = state.copyWith(feedback: () => null);
  void setFeedback(bool success, String message) =>
      state = state.copyWith(feedback: () => FeedbackMessage(success, message));
  void clearAuditReport() => state = state.copyWith(auditReport: () => null);

  Future<void> initializeAdminSetup(String adminUid) async {
    await _repo.ensureInstallStateInitialized();
    await _repo.seedDefaultClassesIfNeeded(adminUid);
  }

  Future<void> uploadStudentPhoto(StudentProfile student, XFile file) async {
    state = state.copyWith(isBusy: true);
    final uploadRes = await _storageRepo.uploadProfilePhotoWithDetails(
      folder: 'students',
      ownerId: student.id,
      file: file,
    );
    if (!uploadRes.isSuccess || uploadRes.data == null) {
      state = state.copyWith(
        isBusy: false,
        feedback: () =>
            FeedbackMessage(false, uploadRes.error ?? 'Photo upload failed'),
      );
      return;
    }
    final res = await _repo.updateStudentPhoto(student.id, uploadRes.data!.url);
    state = state.copyWith(
      isBusy: false,
      feedback: () => res.isSuccess
          ? FeedbackMessage(true, 'Photo updated for ${student.fullName}.')
          : FeedbackMessage(false, res.error ?? 'Failed to save photo'),
    );
  }

  Future<void> uploadTeacherPhoto(TeacherUser teacher, XFile file) async {
    state = state.copyWith(isBusy: true);
    final uploadRes = await _storageRepo.uploadProfilePhotoWithDetails(
      folder: 'teachers',
      ownerId: teacher.id,
      file: file,
    );
    if (!uploadRes.isSuccess || uploadRes.data == null) {
      state = state.copyWith(
        isBusy: false,
        feedback: () =>
            FeedbackMessage(false, uploadRes.error ?? 'Photo upload failed'),
      );
      return;
    }
    final res = await _repo.updateTeacherPhoto(teacher.id, uploadRes.data!.url);
    state = state.copyWith(
      isBusy: false,
      feedback: () => res.isSuccess
          ? FeedbackMessage(true, 'Photo updated for ${teacher.fullName}.')
          : FeedbackMessage(false, res.error ?? 'Failed to save photo'),
    );
  }

  Future<void> runDatabaseAudit({
    required bool purgeSampleAndTestData,
    required AdminUser admin,
  }) async {
    state = state.copyWith(isBusy: true);
    final res = await _repo.runDatabaseAuditAndReset(
      purgeSampleAndTestData: purgeSampleAndTestData,
      adminUid: admin.id,
      adminName: admin.fullName,
    );
    state = state.copyWith(
      isBusy: false,
      auditReport: () => res.data,
      feedback: () => res.isSuccess
          ? FeedbackMessage(
              true,
              purgeSampleAndTestData
                  ? 'Production Reset & Database Audit completed cleanly.'
                  : 'Database Audit & Auto-Repair completed.',
            )
          : FeedbackMessage(false, res.error ?? 'Audit failed.'),
    );
  }

  Future<void> performFactoryReset({
    required AdminUser admin,
    required String accessCode,
    required ValueChanged<FactoryResetDiagnostics> onResetComplete,
  }) async {
    state = state.copyWith(isBusy: true);
    final res = await _repo.performFactoryReset(
      adminUid: admin.id,
      accessCodeInput: accessCode,
      storageCleanup: () => _storageRepo.deleteAllUploadedAvatars(),
    );
    if (res.isSuccess && res.data != null) {
      state = state.copyWith(isBusy: false);
      onResetComplete(res.data!);
    } else {
      state = state.copyWith(
        isBusy: false,
        feedback: () =>
            FeedbackMessage(false, res.error ?? 'Factory Reset failed.'),
      );
    }
  }

  Future<void> createClass(String name, int level, String section,
      List<String> teacherIds) async {
    state = state.copyWith(isBusy: true);
    final res = await _repo.createClass(
      name: name,
      level: level,
      section: section,
      assignedTeacherIds: teacherIds,
    );
    state = state.copyWith(
      isBusy: false,
      feedback: () => res.isSuccess
          ? const FeedbackMessage(true, 'Class created successfully.')
          : FeedbackMessage(false, res.error ?? 'Failed to create class.'),
    );
  }

  Future<void> updateClass(String classId, String name, int level,
      String section, List<String> teacherIds) async {
    state = state.copyWith(isBusy: true);
    final res = await _repo.updateClass(
      classId: classId,
      name: name,
      level: level,
      section: section,
      assignedTeacherIds: teacherIds,
    );
    state = state.copyWith(
      isBusy: false,
      feedback: () => res.isSuccess
          ? const FeedbackMessage(true, 'Class updated successfully.')
          : FeedbackMessage(false, res.error ?? 'Failed to update class.'),
    );
  }

  Future<void> deleteClass(String classId) async {
    state = state.copyWith(isBusy: true);
    final res = await _repo.deleteClass(classId);
    state = state.copyWith(
      isBusy: false,
      feedback: () => res.isSuccess
          ? const FeedbackMessage(true, 'Class deleted.')
          : FeedbackMessage(false, res.error ?? 'Failed to delete class.'),
    );
  }

  Future<void> createStudent(String fullName, String rollNumber,
      SchoolClass schoolClass, Gender gender) async {
    state = state.copyWith(isBusy: true);
    final res = await _repo.adminCreateStudent(
      fullName: fullName,
      rollNumber: rollNumber,
      schoolClass: schoolClass,
      gender: gender,
    );
    state = state.copyWith(
      isBusy: false,
      feedback: () => res.isSuccess
          ? const FeedbackMessage(true, 'Student added.')
          : FeedbackMessage(false, res.error ?? 'Failed to add student.'),
    );
  }

  Future<void> updateStudent(String studentId, String fullName,
      String rollNumber, SchoolClass schoolClass, Gender gender) async {
    state = state.copyWith(isBusy: true);
    final res = await _repo.adminUpdateStudent(
      studentId: studentId,
      fullName: fullName,
      rollNumber: rollNumber,
      schoolClass: schoolClass,
      gender: gender,
    );
    state = state.copyWith(
      isBusy: false,
      feedback: () => res.isSuccess
          ? const FeedbackMessage(true, 'Student updated.')
          : FeedbackMessage(false, res.error ?? 'Failed to update student.'),
    );
  }

  Future<void> deleteStudent(String studentId) async {
    state = state.copyWith(isBusy: true);
    final res = await _repo.deleteStudent(studentId);
    state = state.copyWith(
      isBusy: false,
      feedback: () => res.isSuccess
          ? const FeedbackMessage(true, 'Student removed.')
          : FeedbackMessage(false, res.error ?? 'Failed to remove student.'),
    );
  }

  Future<void> createTeacher(String fullName, String email, String subject,
      Gender gender, List<String> assignedClassIds) async {
    state = state.copyWith(isBusy: true);
    final res = await _repo.adminCreateTeacher(
      fullName: fullName,
      email: email,
      subject: subject,
      gender: gender,
      assignedClassIds: assignedClassIds,
    );
    state = state.copyWith(
      isBusy: false,
      feedback: () => res.isSuccess
          ? const FeedbackMessage(true, 'Teacher added.')
          : FeedbackMessage(false, res.error ?? 'Failed to add teacher.'),
    );
  }

  Future<void> assignTeacherClasses(
      String teacherId, List<String> assignedClassIds) async {
    state = state.copyWith(isBusy: true);
    final res = await _repo.adminAssignTeacherClasses(
      teacherId: teacherId,
      assignedClassIds: assignedClassIds,
    );
    state = state.copyWith(
      isBusy: false,
      feedback: () => res.isSuccess
          ? const FeedbackMessage(true, 'Assigned classes updated.')
          : FeedbackMessage(false, res.error ?? 'Failed to update classes.'),
    );
  }

  Future<void> deleteTeacher(String teacherId) async {
    state = state.copyWith(isBusy: true);
    final res = await _repo.deleteTeacher(teacherId);
    state = state.copyWith(
      isBusy: false,
      feedback: () => res.isSuccess
          ? const FeedbackMessage(true, 'Teacher removed.')
          : FeedbackMessage(false, res.error ?? 'Failed to remove teacher.'),
    );
  }

  Future<void> addAdmin(String fullName, String email) async {
    state = state.copyWith(isBusy: true);
    final res = await _repo.adminAddAdmin(fullName: fullName, email: email);
    state = state.copyWith(
      isBusy: false,
      feedback: () => res.isSuccess
          ? FeedbackMessage(true, '$fullName added as Admin.')
          : FeedbackMessage(false, res.error ?? 'Failed to add Admin.'),
    );
  }

  Future<void> removeAdmin(AdminUser targetAdmin, AdminUser currentAdmin) async {
    state = state.copyWith(isBusy: true);
    final res = await _repo.adminRemoveAdmin(
      targetAdminId: targetAdmin.id,
      currentAdminId: currentAdmin.id,
    );
    state = state.copyWith(
      isBusy: false,
      feedback: () => res.isSuccess
          ? FeedbackMessage(true, '${targetAdmin.fullName} removed from Admins.')
          : FeedbackMessage(false, res.error ?? 'Failed to remove Admin.'),
    );
  }

  Future<void> demoteAdminToTeacher(
      AdminUser targetAdmin, AdminUser currentAdmin,
      {Gender gender = Gender.male, String? subject}) async {
    state = state.copyWith(isBusy: true);
    final res = await _repo.demoteAdminToTeacher(
      targetAdmin: targetAdmin,
      currentAdminId: currentAdmin.id,
      gender: gender,
      subject: subject,
    );
    state = state.copyWith(
      isBusy: false,
      feedback: () => res.isSuccess
          ? FeedbackMessage(
              true, '${targetAdmin.fullName} changed from Admin to Teacher.')
          : FeedbackMessage(false, res.error ?? 'Role change failed.'),
    );
  }

  Future<void> promoteTeacherToAdmin(TeacherUser teacher) async {
    state = state.copyWith(isBusy: true);
    final res = await _repo.promoteTeacherToAdmin(teacher);
    state = state.copyWith(
      isBusy: false,
      feedback: () => res.isSuccess
          ? FeedbackMessage(true, '${teacher.fullName} promoted to Admin.')
          : FeedbackMessage(false, res.error ?? 'Promotion failed.'),
    );
  }

  Future<void> promoteStudentToTeacher(StudentProfile student,
      {String? emailOverride, String? subject}) async {
    state = state.copyWith(isBusy: true);
    final res = await _repo.promoteStudentToTeacher(
      student: student,
      emailOverride: emailOverride,
      subject: subject,
    );
    state = state.copyWith(
      isBusy: false,
      feedback: () => res.isSuccess
          ? FeedbackMessage(true, '${student.fullName} promoted to Teacher.')
          : FeedbackMessage(false, res.error ?? 'Promotion failed.'),
    );
  }

  Future<void> openDailySession(
      SchoolClass schoolClass, AdminUser admin) async {
    state = state.copyWith(isBusy: true);
    final res = await _repo.openOrGetDailySession(
      schoolClass: schoolClass,
      teacherUid: admin.id,
      teacherName: admin.fullName,
      dateKey: DateKeyUtils.todayKey(),
    );
    state = state.copyWith(
      isBusy: false,
      feedback: () {
        if (res.isSuccess && res.data != null) {
          final msg = res.data!.otpCode.isNotEmpty
              ? 'Daily OTP generated: ${res.data!.otpCode}'
              : 'Attendance session opened for ${schoolClass.displayTitle}';
          return FeedbackMessage(true, msg);
        }
        return FeedbackMessage(false, res.error ?? 'Failed to open session.');
      },
    );
  }

  Future<void> closeSessionAndAutoAbsent({
    required AttendanceSession session,
    required List<StudentProfile> students,
    required List<AttendanceRecord> recordsForDay,
    required AdminUser admin,
  }) async {
    state = state.copyWith(isBusy: true);
    final res = await _repo.closeSessionAndAutoAbsent(
      session: session,
      classStudents: students,
      existingRecordsForDay: recordsForDay,
      markerUid: admin.id,
      markerName: admin.fullName,
    );
    state = state.copyWith(
      isBusy: false,
      feedback: () => res.isSuccess
          ? FeedbackMessage(true,
              'Session closed. ${res.data ?? 0} unmarked student(s) automatically marked Absent.')
          : FeedbackMessage(false, res.error ?? 'Unable to close session.'),
    );
  }

  Future<void> markStudentAttendance({
    required StudentProfile student,
    required SchoolClass schoolClass,
    required AttendanceStatus status,
    required AttendanceMethod method,
    required AdminUser admin,
    String? dateKey,
    String? notes,
    bool showSuccessFeedback = false,
  }) async {
    final activeDate = dateKey ?? DateKeyUtils.todayKey();
    final sessionRes = await _repo.openOrGetDailySession(
      schoolClass: schoolClass,
      teacherUid: admin.id,
      teacherName: admin.fullName,
      dateKey: activeDate,
    );
    final sessionId = sessionRes.data?.id ?? '${schoolClass.id}_$activeDate';
    final res = await _repo.markOrOverrideAttendance(
      student: student,
      classId: schoolClass.id,
      className: schoolClass.displayTitle,
      dateKey: activeDate,
      sessionId: sessionId,
      status: status,
      method: method,
      markerUid: admin.id,
      markerName: admin.fullName,
      notes: notes,
    );
    if (!res.isSuccess) {
      setFeedback(false, res.error ?? 'Failed to update attendance.');
    } else if (showSuccessFeedback) {
      setFeedback(true, '${student.fullName} marked ${status.label}.');
    }
  }

  Future<void> overrideStudentAttendance({
    required StudentProfile student,
    required AdminUser admin,
    required AttendanceStatus status,
    String? dateKey,
    String? notes,
  }) async {
    final activeDate = dateKey ?? DateKeyUtils.todayKey();
    state = state.copyWith(isBusy: true);
    final res = await _repo.markOrOverrideAttendance(
      student: student,
      classId: student.classId,
      className: '${student.className} • Sec ${student.section}',
      dateKey: activeDate,
      sessionId: '${student.classId}_$activeDate',
      status: status,
      method: AttendanceMethod.override,
      markerUid: admin.id,
      markerName: admin.fullName,
      notes: notes,
    );
    state = state.copyWith(
      isBusy: false,
      feedback: () => res.isSuccess
          ? FeedbackMessage(
              true, '${student.fullName} marked ${status.label} ($activeDate).')
          : FeedbackMessage(false, res.error ?? 'Override failed.'),
    );
  }

  Future<void> saveReportSnapshot({
    required ReportPeriod period,
    required String periodKey,
    required String classId,
    required String className,
    required int totalStudents,
    required int presentCount,
    required int absentCount,
    required double percentage,
  }) async {
    state = state.copyWith(isBusy: true);
    final res = await _repo.saveReportSnapshot(
      reportType: period,
      periodKey: periodKey,
      classId: classId,
      className: className,
      totalStudents: totalStudents,
      presentCount: presentCount,
      absentCount: absentCount,
      percentage: percentage,
    );
    state = state.copyWith(
      isBusy: false,
      feedback: () => res.isSuccess
          ? FeedbackMessage(true, '${period.label} report archived to Firestore.')
          : FeedbackMessage(false, res.error ?? 'Failed to archive report.'),
    );
  }
}

final adminControllerProvider =
    StateNotifierProvider<AdminController, DashboardActionState>((ref) {
  return AdminController(
    ref.watch(attendanceRepositoryProvider),
    ref.watch(storageRepositoryProvider),
  );
});
