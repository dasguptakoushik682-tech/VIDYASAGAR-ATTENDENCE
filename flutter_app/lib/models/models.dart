import 'package:cloud_firestore/cloud_firestore.dart';

enum UserRole {
  admin,
  teacher,
  student;

  String get firestoreValue => name.toUpperCase();

  static UserRole fromRaw(String? raw) {
    final upper = raw?.toUpperCase();
    return UserRole.values.firstWhere(
      (e) => e.firestoreValue == upper,
      orElse: () => UserRole.student,
    );
  }
}

enum ThemeModeOption {
  light('Light'),
  dark('Dark'),
  system('System');

  final String label;
  const ThemeModeOption(this.label);

  String get firestoreValue => name.toUpperCase();

  static ThemeModeOption fromRaw(String? raw) {
    final upper = raw?.toUpperCase();
    return ThemeModeOption.values.firstWhere(
      (e) => e.firestoreValue == upper,
      orElse: () => ThemeModeOption.system,
    );
  }
}

enum Gender {
  male('Male'),
  female('Female');

  final String label;
  const Gender(this.label);

  String get firestoreValue => name.toUpperCase();

  static Gender fromRaw(String? raw) {
    final upper = raw?.toUpperCase();
    return Gender.values.firstWhere(
      (e) => e.firestoreValue == upper,
      orElse: () => Gender.male,
    );
  }
}

enum ClassTier {
  junior('Junior (1–8)'),
  senior('Senior (9–12)');

  final String label;
  const ClassTier(this.label);

  String get firestoreValue => name.toUpperCase();

  static ClassTier fromLevel(int level) =>
      level <= 8 ? ClassTier.junior : ClassTier.senior;

  static ClassTier fromRaw(String? raw) {
    final upper = raw?.toUpperCase();
    return ClassTier.values.firstWhere(
      (e) => e.firestoreValue == upper,
      orElse: () => ClassTier.junior,
    );
  }
}

enum AttendanceMode {
  manual('Manual Roll Call'),
  otp('Daily 4-Digit OTP');

  final String label;
  const AttendanceMode(this.label);

  String get firestoreValue => name.toUpperCase();

  static AttendanceMode fromLevel(int level) =>
      level <= 8 ? AttendanceMode.manual : AttendanceMode.otp;

  static AttendanceMode fromRaw(String? raw) {
    final upper = raw?.toUpperCase();
    return AttendanceMode.values.firstWhere(
      (e) => e.firestoreValue == upper,
      orElse: () => AttendanceMode.manual,
    );
  }
}

enum AttendanceStatus {
  present('Present'),
  absent('Absent');

  final String label;
  const AttendanceStatus(this.label);

  String get firestoreValue => name.toUpperCase();

  static AttendanceStatus fromRaw(String? raw) {
    final upper = raw?.toUpperCase();
    return AttendanceStatus.values.firstWhere(
      (e) => e.firestoreValue == upper,
      orElse: () => AttendanceStatus.absent,
    );
  }
}

enum AttendanceMethod {
  manual('Manual', 'MANUAL'),
  otp('OTP', 'OTP'),
  autoAbsent('Auto Absent', 'AUTO_ABSENT'),
  override('Manual Override', 'OVERRIDE');

  final String label;
  final String firestoreValue;
  const AttendanceMethod(this.label, this.firestoreValue);

  static AttendanceMethod fromRaw(String? raw) {
    final upper = raw?.toUpperCase();
    return AttendanceMethod.values.firstWhere(
      (e) => e.firestoreValue == upper,
      orElse: () => AttendanceMethod.manual,
    );
  }
}

enum SessionStatus {
  open,
  closed;

  String get firestoreValue => name.toUpperCase();

  static SessionStatus fromRaw(String? raw) {
    final upper = raw?.toUpperCase();
    return SessionStatus.values.firstWhere(
      (e) => e.firestoreValue == upper,
      orElse: () => SessionStatus.closed,
    );
  }
}

enum ReportPeriod {
  daily('Daily', 'DAILY'),
  weekly('Weekly', 'WEEKLY'),
  monthly('Monthly', 'MONTHLY'),
  yearly('Yearly', 'YEARLY'),
  classWise('Class-wise', 'CLASS');

  final String label;
  final String firestoreValue;
  const ReportPeriod(this.label, this.firestoreValue);
}

DateTime? _parseTimestamp(dynamic value) {
  if (value is Timestamp) return value.toDate();
  if (value is DateTime) return value;
  return null;
}

class AdminUser {
  final String id;
  final String userId;
  final String fullName;
  final String email;
  final String? photoUrl;
  final String accessCodeHash;
  final DateTime? createdAt;
  final DateTime? updatedAt;

  const AdminUser({
    this.id = '',
    this.userId = '',
    this.fullName = '',
    this.email = '',
    this.photoUrl,
    this.accessCodeHash = '',
    this.createdAt,
    this.updatedAt,
  });

  factory AdminUser.fromDoc(DocumentSnapshot<Map<String, dynamic>> doc) {
    final data = doc.data() ?? <String, dynamic>{};
    return AdminUser(
      id: doc.id,
      userId: (data['userId'] as String?) ?? doc.id,
      fullName: (data['fullName'] as String?) ?? '',
      email: (data['email'] as String?) ?? '',
      photoUrl: data['photoUrl'] as String?,
      accessCodeHash: (data['accessCodeHash'] as String?) ?? '',
      createdAt: _parseTimestamp(data['createdAt']),
      updatedAt: _parseTimestamp(data['updatedAt']),
    );
  }
}

class TeacherUser {
  final String id;
  final String userId;
  final String fullName;
  final String email;
  final String? subject;
  final String gender;
  final String? photoUrl;
  final List<String> assignedClassIds;
  final String accessCodeHash;
  final DateTime? createdAt;
  final DateTime? updatedAt;

  const TeacherUser({
    this.id = '',
    this.userId = '',
    this.fullName = '',
    this.email = '',
    this.subject,
    this.gender = 'MALE',
    this.photoUrl,
    this.assignedClassIds = const [],
    this.accessCodeHash = '',
    this.createdAt,
    this.updatedAt,
  });

  Gender get genderEnum => Gender.fromRaw(gender);

  TeacherUser copyWith({String? photoUrl, List<String>? assignedClassIds}) =>
      TeacherUser(
        id: id,
        userId: userId,
        fullName: fullName,
        email: email,
        subject: subject,
        gender: gender,
        photoUrl: photoUrl ?? this.photoUrl,
        assignedClassIds: assignedClassIds ?? this.assignedClassIds,
        accessCodeHash: accessCodeHash,
        createdAt: createdAt,
        updatedAt: updatedAt,
      );

  factory TeacherUser.fromDoc(DocumentSnapshot<Map<String, dynamic>> doc) {
    final data = doc.data() ?? <String, dynamic>{};
    final rawClasses = data['assignedClassIds'];
    return TeacherUser(
      id: doc.id,
      userId: (data['userId'] as String?) ?? doc.id,
      fullName: (data['fullName'] as String?) ?? '',
      email: (data['email'] as String?) ?? '',
      subject: data['subject'] as String?,
      gender: (data['gender'] as String?) ?? 'MALE',
      photoUrl: data['photoUrl'] as String?,
      assignedClassIds: rawClasses is List
          ? rawClasses.map((e) => e.toString()).toList()
          : const [],
      accessCodeHash: (data['accessCodeHash'] as String?) ?? '',
      createdAt: _parseTimestamp(data['createdAt']),
      updatedAt: _parseTimestamp(data['updatedAt']),
    );
  }
}

class StudentProfile {
  final String id;
  final String userId;
  final String fullName;
  final String rollNumber;
  final String classId;
  final String className;
  final int classLevel;
  final String section;
  final String gender;
  final String? email;
  final String? photoUrl;
  final DateTime? createdAt;
  final DateTime? updatedAt;

  const StudentProfile({
    this.id = '',
    this.userId = '',
    this.fullName = '',
    this.rollNumber = '',
    this.classId = '',
    this.className = '',
    this.classLevel = 1,
    this.section = 'A',
    this.gender = 'MALE',
    this.email,
    this.photoUrl,
    this.createdAt,
    this.updatedAt,
  });

  Gender get genderEnum => Gender.fromRaw(gender);
  bool get isSenior => classLevel >= 9;
  bool get isJunior => classLevel <= 8;

  StudentProfile copyWith({String? photoUrl}) => StudentProfile(
        id: id,
        userId: userId,
        fullName: fullName,
        rollNumber: rollNumber,
        classId: classId,
        className: className,
        classLevel: classLevel,
        section: section,
        gender: gender,
        email: email,
        photoUrl: photoUrl ?? this.photoUrl,
        createdAt: createdAt,
        updatedAt: updatedAt,
      );

  factory StudentProfile.fromDoc(DocumentSnapshot<Map<String, dynamic>> doc) {
    final data = doc.data() ?? <String, dynamic>{};
    return StudentProfile(
      id: doc.id,
      userId: (data['userId'] as String?) ?? doc.id,
      fullName: (data['fullName'] as String?) ?? '',
      rollNumber: (data['rollNumber'] as String?) ?? '',
      classId: (data['classId'] as String?) ?? '',
      className: (data['className'] as String?) ?? '',
      classLevel: (data['classLevel'] as num?)?.toInt() ?? 1,
      section: (data['section'] as String?) ?? 'A',
      gender: (data['gender'] as String?) ?? 'MALE',
      email: data['email'] as String?,
      photoUrl: data['photoUrl'] as String?,
      createdAt: _parseTimestamp(data['createdAt']),
      updatedAt: _parseTimestamp(data['updatedAt']),
    );
  }
}

class SchoolClass {
  final String id;
  final String name;
  final int level;
  final String section;
  final String tier;
  final String attendanceMode;
  final List<String> assignedTeacherIds;
  final String createdBy;
  final DateTime? createdAt;
  final DateTime? updatedAt;

  const SchoolClass({
    this.id = '',
    this.name = '',
    this.level = 1,
    this.section = 'A',
    this.tier = 'JUNIOR',
    this.attendanceMode = 'MANUAL',
    this.assignedTeacherIds = const [],
    this.createdBy = '',
    this.createdAt,
    this.updatedAt,
  });

  ClassTier get tierEnum => ClassTier.fromRaw(tier);
  AttendanceMode get modeEnum => AttendanceMode.fromRaw(attendanceMode);
  String get displayTitle => '$name • Sec $section';

  SchoolClass copyWith({
    String? tier,
    String? attendanceMode,
    List<String>? assignedTeacherIds,
  }) =>
      SchoolClass(
        id: id,
        name: name,
        level: level,
        section: section,
        tier: tier ?? this.tier,
        attendanceMode: attendanceMode ?? this.attendanceMode,
        assignedTeacherIds: assignedTeacherIds ?? this.assignedTeacherIds,
        createdBy: createdBy,
        createdAt: createdAt,
        updatedAt: updatedAt,
      );

  factory SchoolClass.fromDoc(DocumentSnapshot<Map<String, dynamic>> doc) {
    final data = doc.data() ?? <String, dynamic>{};
    final rawTeachers = data['assignedTeacherIds'];
    return SchoolClass(
      id: doc.id,
      name: (data['name'] as String?) ?? '',
      level: (data['level'] as num?)?.toInt() ?? 1,
      section: (data['section'] as String?) ?? 'A',
      tier: (data['tier'] as String?) ?? 'JUNIOR',
      attendanceMode: (data['attendanceMode'] as String?) ?? 'MANUAL',
      assignedTeacherIds: rawTeachers is List
          ? rawTeachers.map((e) => e.toString()).toList()
          : const [],
      createdBy: (data['createdBy'] as String?) ?? '',
      createdAt: _parseTimestamp(data['createdAt']),
      updatedAt: _parseTimestamp(data['updatedAt']),
    );
  }
}

class AttendanceSession {
  final String id;
  final String classId;
  final String className;
  final String dateKey;
  final String attendanceMode;
  final String otpCode;
  final String status;
  final String teacherId;
  final String teacherName;
  final int expiresAtEpochMs;
  final bool autoAbsentProcessed;
  final DateTime? createdAt;
  final DateTime? updatedAt;

  const AttendanceSession({
    this.id = '',
    this.classId = '',
    this.className = '',
    this.dateKey = '',
    this.attendanceMode = 'MANUAL',
    this.otpCode = '',
    this.status = 'OPEN',
    this.teacherId = '',
    this.teacherName = '',
    this.expiresAtEpochMs = 0,
    this.autoAbsentProcessed = false,
    this.createdAt,
    this.updatedAt,
  });

  SessionStatus get statusEnum => SessionStatus.fromRaw(status);
  AttendanceMode get modeEnum => AttendanceMode.fromRaw(attendanceMode);

  bool activeNow(String todayKey, int nowMs) =>
      dateKey == todayKey &&
      statusEnum == SessionStatus.open &&
      nowMs <= expiresAtEpochMs;

  factory AttendanceSession.fromDoc(
      DocumentSnapshot<Map<String, dynamic>> doc) {
    final data = doc.data() ?? <String, dynamic>{};
    return AttendanceSession(
      id: doc.id,
      classId: (data['classId'] as String?) ?? '',
      className: (data['className'] as String?) ?? '',
      dateKey: (data['dateKey'] as String?) ?? '',
      attendanceMode: (data['attendanceMode'] as String?) ?? 'MANUAL',
      otpCode: (data['otpCode'] as String?) ?? '',
      status: (data['status'] as String?) ?? 'CLOSED',
      teacherId: (data['teacherId'] as String?) ?? '',
      teacherName: (data['teacherName'] as String?) ?? '',
      expiresAtEpochMs: (data['expiresAtEpochMs'] as num?)?.toInt() ?? 0,
      autoAbsentProcessed: (data['autoAbsentProcessed'] as bool?) ?? false,
      createdAt: _parseTimestamp(data['createdAt']),
      updatedAt: _parseTimestamp(data['updatedAt']),
    );
  }
}

class AttendanceRecord {
  final String id;
  final String studentId;
  final String studentName;
  final String rollNumber;
  final String classId;
  final String className;
  final String dateKey;
  final String monthKey;
  final String yearKey;
  final String status;
  final String method;
  final String sessionId;
  final String markedByUid;
  final String markedByName;
  final String? notes;
  final DateTime? createdAt;
  final DateTime? updatedAt;

  const AttendanceRecord({
    this.id = '',
    this.studentId = '',
    this.studentName = '',
    this.rollNumber = '',
    this.classId = '',
    this.className = '',
    this.dateKey = '',
    this.monthKey = '',
    this.yearKey = '',
    this.status = 'PRESENT',
    this.method = 'MANUAL',
    this.sessionId = '',
    this.markedByUid = '',
    this.markedByName = '',
    this.notes,
    this.createdAt,
    this.updatedAt,
  });

  AttendanceStatus get statusEnum => AttendanceStatus.fromRaw(status);
  AttendanceMethod get methodEnum => AttendanceMethod.fromRaw(method);

  factory AttendanceRecord.fromDoc(DocumentSnapshot<Map<String, dynamic>> doc) {
    final data = doc.data() ?? <String, dynamic>{};
    return AttendanceRecord(
      id: doc.id,
      studentId: (data['studentId'] as String?) ?? '',
      studentName: (data['studentName'] as String?) ?? '',
      rollNumber: (data['rollNumber'] as String?) ?? '',
      classId: (data['classId'] as String?) ?? '',
      className: (data['className'] as String?) ?? '',
      dateKey: (data['dateKey'] as String?) ?? '',
      monthKey: (data['monthKey'] as String?) ?? '',
      yearKey: (data['yearKey'] as String?) ?? '',
      status: (data['status'] as String?) ?? 'ABSENT',
      method: (data['method'] as String?) ?? 'MANUAL',
      sessionId: (data['sessionId'] as String?) ?? '',
      markedByUid: (data['markedByUid'] as String?) ?? '',
      markedByName: (data['markedByName'] as String?) ?? '',
      notes: data['notes'] as String?,
      createdAt: _parseTimestamp(data['createdAt']),
      updatedAt: _parseTimestamp(data['updatedAt']),
    );
  }
}

class AttendanceReportModel {
  final String id;
  final String reportType;
  final String periodKey;
  final String classId;
  final String className;
  final int totalStudents;
  final int presentCount;
  final int absentCount;
  final double attendancePercentage;
  final String generatedByUid;

  const AttendanceReportModel({
    this.id = '',
    this.reportType = 'DAILY',
    this.periodKey = '',
    this.classId = 'ALL',
    this.className = 'All Classes',
    this.totalStudents = 0,
    this.presentCount = 0,
    this.absentCount = 0,
    this.attendancePercentage = 0.0,
    this.generatedByUid = '',
  });

  factory AttendanceReportModel.fromDoc(
      DocumentSnapshot<Map<String, dynamic>> doc) {
    final data = doc.data() ?? <String, dynamic>{};
    return AttendanceReportModel(
      id: doc.id,
      reportType: (data['reportType'] as String?) ?? 'DAILY',
      periodKey: (data['periodKey'] as String?) ?? '',
      classId: (data['classId'] as String?) ?? 'ALL',
      className: (data['className'] as String?) ?? 'All Classes',
      totalStudents: (data['totalStudents'] as num?)?.toInt() ?? 0,
      presentCount: (data['presentCount'] as num?)?.toInt() ?? 0,
      absentCount: (data['absentCount'] as num?)?.toInt() ?? 0,
      attendancePercentage:
          (data['attendancePercentage'] as num?)?.toDouble() ?? 0.0,
      generatedByUid: (data['generatedByUid'] as String?) ?? '',
    );
  }
}

sealed class ResolvedUserSession {
  const ResolvedUserSession();
}

class SessionLoading extends ResolvedUserSession {
  const SessionLoading();
}

class SessionNeedsRoleSetup extends ResolvedUserSession {
  const SessionNeedsRoleSetup();
}

class AdminSession extends ResolvedUserSession {
  final AdminUser admin;
  const AdminSession(this.admin);
}

class TeacherSession extends ResolvedUserSession {
  final TeacherUser teacher;
  const TeacherSession(this.teacher);
}

class StudentSession extends ResolvedUserSession {
  final StudentProfile student;
  const StudentSession(this.student);
}

class SessionError extends ResolvedUserSession {
  final String message;
  const SessionError(this.message);
}

class AttendanceSummary {
  final int totalDays;
  final int presentDays;
  final int absentDays;
  final double percentage;

  const AttendanceSummary({
    this.totalDays = 0,
    this.presentDays = 0,
    this.absentDays = 0,
    this.percentage = 0.0,
  });

  bool get isLowAttendance => totalDays > 0 && percentage < 75.0;
}

class ClassReportRow {
  final String classId;
  final String className;
  final int totalStudents;
  final int presentCount;
  final int absentCount;
  final double percentage;

  const ClassReportRow({
    required this.classId,
    required this.className,
    required this.totalStudents,
    required this.presentCount,
    required this.absentCount,
    required this.percentage,
  });
}

class DefaulterInfo {
  final StudentProfile student;
  final int presentDays;
  final int totalDays;
  final double percentage;

  const DefaulterInfo({
    required this.student,
    required this.presentDays,
    required this.totalDays,
    required this.percentage,
  });
}

class LeaderboardEntry {
  final int rank;
  final StudentProfile student;
  final int presentDays;
  final int totalDays;
  final double percentage;

  const LeaderboardEntry({
    required this.rank,
    required this.student,
    required this.presentDays,
    required this.totalDays,
    required this.percentage,
  });
}

class OtpSubmissionDiagnostics {
  final String studentUid;
  final String studentRole;
  final String studentClass;
  final String activeOtpSession;
  final String firestoreWriteResult;
  final String securityRuleMatch;
  final String permissionFailureReason;

  const OtpSubmissionDiagnostics({
    required this.studentUid,
    required this.studentRole,
    required this.studentClass,
    required this.activeOtpSession,
    required this.firestoreWriteResult,
    required this.securityRuleMatch,
    required this.permissionFailureReason,
  });
}

class OtpSubmissionOutcome {
  final bool success;
  final String message;
  final OtpSubmissionDiagnostics diagnostics;

  const OtpSubmissionOutcome({
    required this.success,
    required this.message,
    required this.diagnostics,
  });
}

class DatabaseAuditReport {
  final int seededClassesCount;
  final int repairedClassesCount;
  final int duplicateUsersRemoved;
  final int expiredSessionsClosed;
  final int autoAbsentMarkedCount;
  final int invalidRecordsCleaned;
  final int invalidReportsCleaned;
  final int purgedTestEntriesCount;
  final List<String> summaryLines;

  const DatabaseAuditReport({
    this.seededClassesCount = 0,
    this.repairedClassesCount = 0,
    this.duplicateUsersRemoved = 0,
    this.expiredSessionsClosed = 0,
    this.autoAbsentMarkedCount = 0,
    this.invalidRecordsCleaned = 0,
    this.invalidReportsCleaned = 0,
    this.purgedTestEntriesCount = 0,
    this.summaryLines = const [],
  });
}

class FactoryResetDiagnostics {
  final int totalAdmins;
  final int totalTeachers;
  final int totalStudents;
  final int totalClasses;
  final int totalAttendanceRecords;
  final int totalReports;
  final int totalOtpSessions;
  final String storageCleanupStatus;
  final String executedAtLabel;

  const FactoryResetDiagnostics({
    this.totalAdmins = 0,
    this.totalTeachers = 0,
    this.totalStudents = 0,
    this.totalClasses = 12,
    this.totalAttendanceRecords = 0,
    this.totalReports = 0,
    this.totalOtpSessions = 0,
    this.storageCleanupStatus = '',
    this.executedAtLabel = '',
  });
}

class FactoryResetValidator {
  static const String requiredConfirmKeyword = 'RESET';

  static bool isResetKeywordValid(String input) =>
      input == requiredConfirmKeyword;
}

class FeedbackMessage {
  final bool isSuccess;
  final String text;

  const FeedbackMessage(this.isSuccess, this.text);
}
