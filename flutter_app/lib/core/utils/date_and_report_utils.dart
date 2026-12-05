import 'package:intl/intl.dart';
import '../../models/models.dart';

class DateKeyUtils {
  static final DateFormat _dateFormat = DateFormat('yyyy-MM-dd', 'en_US');
  static final DateFormat _monthFormat = DateFormat('yyyy-MM', 'en_US');
  static final DateFormat _yearFormat = DateFormat('yyyy', 'en_US');
  static final DateFormat _displayDateFormat = DateFormat('dd MMM yyyy', 'en_US');
  static final DateFormat _monthNameFormat = DateFormat('MMMM yyyy', 'en_US');

  static String todayKey([DateTime? now]) =>
      _dateFormat.format(now ?? DateTime.now());

  static String currentMonthKey([DateTime? now]) =>
      _monthFormat.format(now ?? DateTime.now());

  static String currentYearKey([DateTime? now]) =>
      _yearFormat.format(now ?? DateTime.now());

  static String formatDisplayDate(String dateKey) {
    try {
      final parsed = _dateFormat.parseStrict(dateKey);
      return _displayDateFormat.format(parsed);
    } catch (_) {
      return dateKey;
    }
  }

  static String formatMonthTitle(String monthKey) {
    try {
      final parts = monthKey.split('-');
      final dt = DateTime(int.parse(parts[0]), int.parse(parts[1]), 1);
      return _monthNameFormat.format(dt);
    } catch (_) {
      return monthKey;
    }
  }

  static int endOfTodayEpochMs([DateTime? now]) {
    final base = now ?? DateTime.now();
    return DateTime(base.year, base.month, base.day, 23, 59, 59, 999)
        .millisecondsSinceEpoch;
  }

  static Set<String> lastNDaysKeys(int days, [DateTime? now]) {
    var cursor = now ?? DateTime.now();
    final keys = <String>{};
    for (var i = 0; i < days; i++) {
      keys.add(_dateFormat.format(cursor));
      cursor = cursor.subtract(const Duration(days: 1));
    }
    return keys;
  }

  static bool isValidDateKey(String dateKey) =>
      RegExp(r'^\d{4}-\d{2}-\d{2}$').hasMatch(dateKey);
}

class AttendanceAnalytics {
  static const double lowAttendanceThreshold = 75.0;

  static AttendanceSummary summarize(List<AttendanceRecord> records) {
    if (records.isEmpty) return const AttendanceSummary();
    final present = records
        .where((r) => r.statusEnum == AttendanceStatus.present)
        .length;
    final absent = records
        .where((r) => r.statusEnum == AttendanceStatus.absent)
        .length;
    final total = present + absent;
    final pct = total > 0 ? (present * 100.0 / total) : 0.0;
    return AttendanceSummary(
      totalDays: total,
      presentDays: present,
      absentDays: absent,
      percentage: pct,
    );
  }

  static List<ClassReportRow> buildClassRows({
    required List<SchoolClass> classes,
    required List<StudentProfile> students,
    required List<AttendanceRecord> records,
  }) {
    return classes.map((sc) {
      final classStudents = students.where((s) => s.classId == sc.id).length;
      final classRecords = records.where((r) => r.classId == sc.id).toList();
      final summary = summarize(classRecords);
      return ClassReportRow(
        classId: sc.id,
        className: sc.displayTitle,
        totalStudents: classStudents,
        presentCount: summary.presentDays,
        absentCount: summary.absentDays,
        percentage: summary.percentage,
      );
    }).toList();
  }

  static List<DefaulterInfo> findDefaulters({
    required List<StudentProfile> students,
    required List<AttendanceRecord> records,
    double thresholdPercent = lowAttendanceThreshold,
  }) {
    final grouped = <String, List<AttendanceRecord>>{};
    for (final rec in records) {
      grouped.putIfAbsent(rec.studentId, () => []).add(rec);
    }
    final result = <DefaulterInfo>[];
    for (final student in students) {
      final list = grouped[student.id] ?? const [];
      if (list.isEmpty) continue;
      final summary = summarize(list);
      if (summary.percentage < thresholdPercent) {
        result.add(
          DefaulterInfo(
            student: student,
            presentDays: summary.presentDays,
            totalDays: summary.totalDays,
            percentage: summary.percentage,
          ),
        );
      }
    }
    result.sort((a, b) => a.percentage.compareTo(b.percentage));
    return result;
  }

  static List<LeaderboardEntry> buildClassLeaderboard({
    required List<StudentProfile> students,
    required List<AttendanceRecord> records,
    int limit = 10,
  }) {
    final grouped = <String, List<AttendanceRecord>>{};
    for (final rec in records) {
      grouped.putIfAbsent(rec.studentId, () => []).add(rec);
    }
    final candidates = <_RankedCandidate>[];
    for (final student in students) {
      final summary = summarize(grouped[student.id] ?? const []);
      if (summary.totalDays == 0) continue;
      candidates.add(_RankedCandidate(student, summary));
    }
    candidates.sort((a, b) {
      final pctCmp = b.summary.percentage.compareTo(a.summary.percentage);
      if (pctCmp != 0) return pctCmp;
      final presCmp = b.summary.presentDays.compareTo(a.summary.presentDays);
      if (presCmp != 0) return presCmp;
      return a.student.rollNumber.compareTo(b.student.rollNumber);
    });

    final clampedLimit = limit < 1 ? 1 : limit;
    final top = candidates.take(clampedLimit).toList();
    return List.generate(top.length, (idx) {
      final item = top[idx];
      return LeaderboardEntry(
        rank: idx + 1,
        student: item.student,
        presentDays: item.summary.presentDays,
        totalDays: item.summary.totalDays,
        percentage: item.summary.percentage,
      );
    });
  }
}

class _RankedCandidate {
  final StudentProfile student;
  final AttendanceSummary summary;
  _RankedCandidate(this.student, this.summary);
}
