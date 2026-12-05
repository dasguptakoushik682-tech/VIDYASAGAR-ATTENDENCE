import 'package:flutter/material.dart';
import 'package:image_picker/image_picker.dart';
import '../../core/utils/date_and_report_utils.dart';
import '../../data/report_exporter.dart';
import '../../data/storage_repository.dart';
import '../../models/models.dart';
import '../widgets/analytics_widgets.dart';
import '../widgets/common_widgets.dart';

class AdminOverviewTab extends StatefulWidget {
  final String adminName;
  final List<SchoolClass> classes;
  final List<StudentProfile> students;
  final List<TeacherUser> teachers;
  final List<AttendanceRecord> records;
  final StorageHealthStatus storageHealth;
  final bool isBusy;
  final DatabaseAuditReport? auditReport;
  final ValueChanged<SchoolClass> onOpenClass;
  final ValueChanged<StudentProfile> onOpenStudent;
  final void Function(
    ReportPeriod period,
    String periodKey,
    int present,
    int absent,
    double percentage,
  ) onSaveReport;
  final ValueChanged<bool> onRunAudit;
  final void Function(bool success, String message) onExportFeedback;

  const AdminOverviewTab({
    super.key,
    required this.adminName,
    required this.classes,
    required this.students,
    required this.teachers,
    required this.records,
    required this.storageHealth,
    required this.isBusy,
    required this.auditReport,
    required this.onOpenClass,
    required this.onOpenStudent,
    required this.onSaveReport,
    required this.onRunAudit,
    required this.onExportFeedback,
  });

  @override
  State<AdminOverviewTab> createState() => _AdminOverviewTabState();
}

class _AdminOverviewTabState extends State<AdminOverviewTab> {
  ReportPeriod _selectedPeriod = ReportPeriod.daily;
  String _selectedLeaderboardClassId = '';
  bool _isExporting = false;

  Future<void> _confirmProductionReset() async {
    final ok = await showDialog<bool>(
      context: context,
      builder: (ctx) => AlertDialog(
        title: const Text('Run Production Reset?'),
        content: const Text(
          'Removes sample/test records, duplicate users, broken references, and expired OTP sessions while preserving Class 1–12 and genuine production accounts.',
        ),
        actions: [
          TextButton(
            onPressed: () => Navigator.of(ctx).pop(false),
            child: const Text('Cancel'),
          ),
          FilledButton(
            key: const Key('confirm_production_reset_button'),
            style: FilledButton.styleFrom(
              backgroundColor: Theme.of(ctx).colorScheme.error,
            ),
            onPressed: () => Navigator.of(ctx).pop(true),
            child: const Text('Run Production Reset'),
          ),
        ],
      ),
    );
    if (ok == true) widget.onRunAudit(true);
  }

  Future<void> _exportReport({
    required bool asPdf,
    required String periodKey,
    required List<AttendanceRecord> periodRecords,
    required List<ClassReportRow> classRows,
  }) async {
    setState(() => _isExporting = true);
    try {
      final payload = ReportExportPayload(
        title: 'Institution ${_selectedPeriod.label} Attendance Report',
        subtitle:
            'All Classes (${widget.classes.length} classes, ${widget.students.length} students)',
        periodLabel: '${_selectedPeriod.label} ($periodKey)',
        generatedBy: widget.adminName,
        students: widget.students,
        records: periodRecords,
        classRows: classRows,
        fileSlug: 'institution_${_selectedPeriod.name}',
      );
      final generated = asPdf
          ? await ReportExporter.exportPdf(payload)
          : await ReportExporter.exportExcel(payload);
      if (mounted) {
        await showReportExportDialog(
          context: context,
          generated: generated,
          onStatusMessage: widget.onExportFeedback,
        );
      }
    } catch (e) {
      widget.onExportFeedback(
        false,
        asPdf ? 'PDF export failed: $e' : 'Excel export failed: $e',
      );
    } finally {
      if (mounted) setState(() => _isExporting = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final todayKey = DateKeyUtils.todayKey();
    final monthKey = DateKeyUtils.currentMonthKey();
    final yearKey = DateKeyUtils.currentYearKey();
    final weekKeys = DateKeyUtils.lastNDaysKeys(7);

    final overallSummary = AttendanceAnalytics.summarize(widget.records);
    final todayRecords =
        widget.records.where((r) => r.dateKey == todayKey).toList();
    final todayPresent =
        todayRecords.where((r) => r.statusEnum == AttendanceStatus.present).length;
    final todayAbsent =
        todayRecords.where((r) => r.statusEnum == AttendanceStatus.absent).length;
    final defaulters = AttendanceAnalytics.findDefaulters(
      students: widget.students,
      records: widget.records,
    );
    final classById = {for (final c in widget.classes) c.id: c};

    final activeLeaderboardId = widget.classes
            .any((c) => c.id == _selectedLeaderboardClassId)
        ? _selectedLeaderboardClassId
        : (widget.classes.firstOrNull?.id ?? '');
    final selectedLeaderboardClass =
        widget.classes.where((c) => c.id == activeLeaderboardId).firstOrNull;
    final classLeaderboard = selectedLeaderboardClass == null
        ? const <LeaderboardEntry>[]
        : AttendanceAnalytics.buildClassLeaderboard(
            students: widget.students
                .where((s) => s.classId == selectedLeaderboardClass.id)
                .toList(),
            records: widget.records
                .where((r) => r.classId == selectedLeaderboardClass.id)
                .toList(),
            limit: 5,
          );

    final periodRecords = switch (_selectedPeriod) {
      ReportPeriod.daily => todayRecords,
      ReportPeriod.weekly =>
        widget.records.where((r) => weekKeys.contains(r.dateKey)).toList(),
      ReportPeriod.monthly =>
        widget.records.where((r) => r.monthKey == monthKey).toList(),
      ReportPeriod.yearly ||
      ReportPeriod.classWise =>
        widget.records.where((r) => r.yearKey == yearKey).toList(),
    };
    final periodSummary = AttendanceAnalytics.summarize(periodRecords);
    final classRows = AttendanceAnalytics.buildClassRows(
      classes: widget.classes,
      students: widget.students,
      records: periodRecords,
    );
    final periodKey = switch (_selectedPeriod) {
      ReportPeriod.daily => todayKey,
      ReportPeriod.weekly => 'WEEK_$todayKey',
      ReportPeriod.monthly => monthKey,
      ReportPeriod.yearly => yearKey,
      ReportPeriod.classWise => 'CLASS_$monthKey',
    };

    final studentUploadedCount = widget.students
        .where((s) => s.photoUrl != null && s.photoUrl!.trim().isNotEmpty)
        .length;
    final teacherUploadedCount = widget.teachers
        .where((t) => t.photoUrl != null && t.photoUrl!.trim().isNotEmpty)
        .length;

    return ListView(
      padding: const EdgeInsets.all(16),
      children: [
        Card(
          child: Padding(
            padding: const EdgeInsets.all(18),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(
                  'Institution Analytics',
                  style: Theme.of(context)
                      .textTheme
                      .titleLarge
                      ?.copyWith(fontWeight: FontWeight.bold),
                ),
                const SizedBox(height: 12),
                Row(
                  children: [
                    AttendancePercentageRing(
                      percentage: overallSummary.percentage,
                      size: 84,
                    ),
                    const SizedBox(width: 14),
                    Expanded(
                      child: Column(
                        children: [
                          Row(
                            children: [
                              Expanded(
                                child: StatTile(
                                  label: 'Present Today',
                                  value: '$todayPresent',
                                  accentColor: scheme.tertiary,
                                ),
                              ),
                              const SizedBox(width: 8),
                              Expanded(
                                child: StatTile(
                                  label: 'Absent Today',
                                  value: '$todayAbsent',
                                  accentColor: scheme.error,
                                ),
                              ),
                            ],
                          ),
                          const SizedBox(height: 8),
                          Row(
                            children: [
                              Expanded(
                                child: StatTile(
                                  label: 'Students',
                                  value: '${widget.students.length}',
                                  accentColor: scheme.primary,
                                ),
                              ),
                              const SizedBox(width: 8),
                              Expanded(
                                child: StatTile(
                                  label: 'Defaulters',
                                  value: '${defaulters.length}',
                                  accentColor: scheme.secondary,
                                ),
                              ),
                            ],
                          ),
                        ],
                      ),
                    ),
                  ],
                ),
              ],
            ),
          ),
        ),
        const SizedBox(height: 14),
        Text(
          'Reports & Export',
          style: Theme.of(context)
              .textTheme
              .titleMedium
              ?.copyWith(fontWeight: FontWeight.bold),
        ),
        const SizedBox(height: 6),
        SingleChildScrollView(
          scrollDirection: Axis.horizontal,
          child: Row(
            children: ReportPeriod.values.map((p) {
              return Padding(
                padding: const EdgeInsets.only(right: 8),
                child: ChoiceChip(
                  key: Key('admin_report_${p.name}'),
                  label: Text(p.label),
                  selected: _selectedPeriod == p,
                  onSelected: (_) => setState(() => _selectedPeriod = p),
                ),
              );
            }).toList(),
          ),
        ),
        const SizedBox(height: 12),
        Card(
          child: Padding(
            padding: const EdgeInsets.all(16),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Row(
                  mainAxisAlignment: MainAxisAlignment.spaceBetween,
                  children: [
                    Text(
                      '${_selectedPeriod.label} Report (${periodSummary.percentage.toInt()}%)',
                      style: Theme.of(context)
                          .textTheme
                          .titleMedium
                          ?.copyWith(fontWeight: FontWeight.bold),
                    ),
                    Text(
                      'P: ${periodSummary.presentDays} • A: ${periodSummary.absentDays}',
                      style: Theme.of(context).textTheme.labelLarge?.copyWith(
                            color: scheme.primary,
                          ),
                    ),
                  ],
                ),
                const SizedBox(height: 10),
                OutlinedButton.icon(
                  key: const Key('admin_save_report_button'),
                  style: OutlinedButton.styleFrom(
                    minimumSize: const Size.fromHeight(48),
                  ),
                  onPressed: widget.isBusy
                      ? null
                      : () => widget.onSaveReport(
                            _selectedPeriod,
                            periodKey,
                            periodSummary.presentDays,
                            periodSummary.absentDays,
                            periodSummary.percentage,
                          ),
                  icon: const Icon(Icons.save, size: 18),
                  label: Text('Archive ${_selectedPeriod.label} Report'),
                ),
                const SizedBox(height: 8),
                ExportReportButtonsRow(
                  isBusy: widget.isBusy || _isExporting,
                  onExportPdf: () => _exportReport(
                    asPdf: true,
                    periodKey: periodKey,
                    periodRecords: periodRecords,
                    classRows: classRows,
                  ),
                  onExportExcel: () => _exportReport(
                    asPdf: false,
                    periodKey: periodKey,
                    periodRecords: periodRecords,
                    classRows: classRows,
                  ),
                ),
              ],
            ),
          ),
        ),
        if (widget.classes.isNotEmpty) ...[
          const SizedBox(height: 14),
          SingleChildScrollView(
            scrollDirection: Axis.horizontal,
            child: Row(
              children: widget.classes.map((sc) {
                return Padding(
                  padding: const EdgeInsets.only(right: 6),
                  child: ChoiceChip(
                    key: Key('admin_leaderboard_chip_${sc.id}'),
                    label: Text(sc.displayTitle),
                    selected: sc.id == activeLeaderboardId,
                    onSelected: (_) =>
                        setState(() => _selectedLeaderboardClassId = sc.id),
                  ),
                );
              }).toList(),
            ),
          ),
          if (selectedLeaderboardClass != null) ...[
            const SizedBox(height: 8),
            ClassLeaderboardCard(
              classTitle: selectedLeaderboardClass.displayTitle,
              entries: classLeaderboard,
              onOpenStudent: widget.onOpenStudent,
            ),
          ],
        ],
        const SizedBox(height: 14),
        Text(
          'Class-wise Breakdown',
          style: Theme.of(context)
              .textTheme
              .titleMedium
              ?.copyWith(fontWeight: FontWeight.bold),
        ),
        const SizedBox(height: 10),
        ...classRows.map((row) {
          final schoolClass = classById[row.classId];
          final hasData = (row.presentCount + row.absentCount) > 0;
          return Padding(
            padding: const EdgeInsets.only(bottom: 10),
            child: Card(
              child: InkWell(
                borderRadius: BorderRadius.circular(20),
                onTap: schoolClass == null
                    ? null
                    : () => widget.onOpenClass(schoolClass),
                child: Padding(
                  padding: const EdgeInsets.all(12),
                  child: Row(
                    children: [
                      Expanded(
                        child: Column(
                          crossAxisAlignment: CrossAxisAlignment.start,
                          children: [
                            Text(
                              row.className,
                              style: Theme.of(context)
                                  .textTheme
                                  .titleSmall
                                  ?.copyWith(fontWeight: FontWeight.w600),
                            ),
                            Text(
                              '${row.totalStudents} students • Present ${row.presentCount} • Absent ${row.absentCount}',
                              style: Theme.of(context)
                                  .textTheme
                                  .bodySmall
                                  ?.copyWith(color: scheme.onSurfaceVariant),
                            ),
                            if (hasData &&
                                row.percentage <
                                    AttendanceAnalytics
                                        .lowAttendanceThreshold) ...[
                              const SizedBox(height: 4),
                              LowAttendanceWarningBadge(
                                percentage: row.percentage,
                              ),
                            ],
                          ],
                        ),
                      ),
                      Text(
                        '${row.percentage.toInt()}%',
                        style: Theme.of(context).textTheme.titleMedium?.copyWith(
                              fontWeight: FontWeight.bold,
                              color: (!hasData ||
                                      row.percentage >=
                                          AttendanceAnalytics
                                              .lowAttendanceThreshold)
                                  ? scheme.tertiary
                                  : scheme.error,
                            ),
                      ),
                    ],
                  ),
                ),
              ),
            ),
          );
        }),
        const SizedBox(height: 14),
        Row(
          children: [
            Icon(Icons.warning_amber, color: scheme.error),
            const SizedBox(width: 6),
            Text(
              'Defaulter Students (< 75%)',
              style: Theme.of(context)
                  .textTheme
                  .titleMedium
                  ?.copyWith(fontWeight: FontWeight.bold),
            ),
          ],
        ),
        const SizedBox(height: 10),
        if (defaulters.isEmpty)
          Container(
            padding: const EdgeInsets.all(16),
            decoration: BoxDecoration(
              color: scheme.surfaceContainerHighest.withValues(alpha: 0.5),
              borderRadius: BorderRadius.circular(14),
            ),
            child: const Text('No defaulter students below 75% attendance.'),
          )
        else
          ...defaulters.map((info) {
            return Padding(
              padding: const EdgeInsets.only(bottom: 10),
              child: Card(
                color: scheme.errorContainer.withValues(alpha: 0.45),
                child: InkWell(
                  borderRadius: BorderRadius.circular(20),
                  onTap: () => widget.onOpenStudent(info.student),
                  child: Padding(
                    padding: const EdgeInsets.all(12),
                    child: Row(
                      children: [
                        AvatarView(
                          photoUrl: info.student.photoUrl,
                          gender: info.student.genderEnum,
                          name: info.student.fullName,
                          size: 44,
                        ),
                        const SizedBox(width: 10),
                        Expanded(
                          child: Column(
                            crossAxisAlignment: CrossAxisAlignment.start,
                            children: [
                              Text(
                                info.student.fullName,
                                style: Theme.of(context)
                                    .textTheme
                                    .titleSmall
                                    ?.copyWith(fontWeight: FontWeight.w600),
                              ),
                              Text(
                                '${info.student.className} Sec ${info.student.section} • ${info.presentDays}/${info.totalDays} days',
                                style: Theme.of(context).textTheme.bodySmall,
                              ),
                              const SizedBox(height: 4),
                              LowAttendanceWarningBadge(
                                percentage: info.percentage,
                              ),
                            ],
                          ),
                        ),
                        Text(
                          '${info.percentage.toInt()}%',
                          style:
                              Theme.of(context).textTheme.titleMedium?.copyWith(
                                    fontWeight: FontWeight.bold,
                                    color: scheme.error,
                                  ),
                        ),
                      ],
                    ),
                  ),
                ),
              ),
            );
          }),
        const SizedBox(height: 14),
        Card(
          child: Padding(
            padding: const EdgeInsets.all(16),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(
                  'Database Audit & Production Maintenance',
                  style: Theme.of(context)
                      .textTheme
                      .titleMedium
                      ?.copyWith(fontWeight: FontWeight.bold),
                ),
                const SizedBox(height: 6),
                Text(
                  'Verify Classes 1–12, close expired OTP sessions with auto-absent, fix broken references, and clean duplicates.',
                  style: Theme.of(context)
                      .textTheme
                      .bodySmall
                      ?.copyWith(color: scheme.onSurfaceVariant),
                ),
                const SizedBox(height: 10),
                Container(
                  key: const Key('admin_storage_health_box'),
                  width: double.infinity,
                  padding: const EdgeInsets.all(10),
                  decoration: BoxDecoration(
                    color: scheme.surfaceContainerHighest.withValues(alpha: 0.5),
                    borderRadius: BorderRadius.circular(10),
                  ),
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Row(
                        children: [
                          Icon(
                            Icons.cloud_done,
                            size: 16,
                            color: widget.storageHealth.bucketConfigured
                                ? scheme.tertiary
                                : scheme.error,
                          ),
                          const SizedBox(width: 6),
                          Text(
                            'Firebase Storage & Avatar Check',
                            style: Theme.of(context)
                                .textTheme
                                .labelMedium
                                ?.copyWith(fontWeight: FontWeight.bold),
                          ),
                        ],
                      ),
                      const SizedBox(height: 4),
                      Text('Bucket: ${widget.storageHealth.bucketName}',
                          style: Theme.of(context).textTheme.labelSmall),
                      const SizedBox(height: 3),
                      Text(
                        'Students: $studentUploadedCount uploaded • ${widget.students.length - studentUploadedCount} auto Male/Female avatars (${widget.storageHealth.studentUploadPathTemplate})',
                        style: Theme.of(context).textTheme.labelSmall,
                      ),
                      const SizedBox(height: 3),
                      Text(
                        'Teachers: $teacherUploadedCount uploaded • ${widget.teachers.length - teacherUploadedCount} auto avatars (${widget.storageHealth.teacherUploadPathTemplate})',
                        style: Theme.of(context).textTheme.labelSmall,
                      ),
                    ],
                  ),
                ),
                const SizedBox(height: 10),
                Row(
                  children: [
                    Expanded(
                      child: OutlinedButton(
                        key: const Key('admin_audit_repair_button'),
                        style: OutlinedButton.styleFrom(
                          minimumSize: const Size.fromHeight(48),
                        ),
                        onPressed: widget.isBusy
                            ? null
                            : () => widget.onRunAudit(false),
                        child: const Text('Audit & Repair'),
                      ),
                    ),
                    const SizedBox(width: 8),
                    Expanded(
                      child: OutlinedButton(
                        key: const Key('admin_production_reset_button'),
                        style: OutlinedButton.styleFrom(
                          minimumSize: const Size.fromHeight(48),
                          foregroundColor: scheme.error,
                        ),
                        onPressed:
                            widget.isBusy ? null : _confirmProductionReset,
                        child: const Text('Production Reset'),
                      ),
                    ),
                  ],
                ),
                if (widget.auditReport != null) ...[
                  const SizedBox(height: 10),
                  Container(
                    key: const Key('admin_audit_report_box'),
                    width: double.infinity,
                    padding: const EdgeInsets.all(10),
                    decoration: BoxDecoration(
                      color:
                          scheme.surfaceContainerHighest.withValues(alpha: 0.55),
                      borderRadius: BorderRadius.circular(10),
                    ),
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: widget.auditReport!.summaryLines
                          .map((line) => Padding(
                                padding: const EdgeInsets.only(bottom: 4),
                                child: Text(line,
                                    style:
                                        Theme.of(context).textTheme.labelSmall),
                              ))
                          .toList(),
                    ),
                  ),
                ],
              ],
            ),
          ),
        ),
      ],
    );
  }
}

class AdminClassesTab extends StatelessWidget {
  final List<SchoolClass> classes;
  final List<StudentProfile> students;
  final ValueChanged<SchoolClass> onOpenClass;
  final ValueChanged<SchoolClass> onEdit;
  final ValueChanged<SchoolClass> onDelete;

  const AdminClassesTab({
    super.key,
    required this.classes,
    required this.students,
    required this.onOpenClass,
    required this.onEdit,
    required this.onDelete,
  });

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final countByClass = <String, int>{};
    for (final s in students) {
      countByClass[s.classId] = (countByClass[s.classId] ?? 0) + 1;
    }

    return ListView(
      padding: const EdgeInsets.all(16),
      children: [
        Text(
          'All Classes (${classes.length})',
          style: Theme.of(context)
              .textTheme
              .titleMedium
              ?.copyWith(fontWeight: FontWeight.bold),
        ),
        const SizedBox(height: 4),
        Text(
          'Tap any class (Class 1–12) to view its students, photos, leaderboard, and attendance records.',
          style: Theme.of(context)
              .textTheme
              .bodySmall
              ?.copyWith(color: scheme.onSurfaceVariant),
        ),
        const SizedBox(height: 12),
        ...classes.map((sc) {
          final stuCount = countByClass[sc.id] ?? 0;
          final isOtp = sc.modeEnum == AttendanceMode.otp;
          return Padding(
            padding: const EdgeInsets.only(bottom: 10),
            child: Card(
              key: Key('admin_class_card_${sc.id}'),
              child: InkWell(
                borderRadius: BorderRadius.circular(20),
                onTap: () => onOpenClass(sc),
                child: Padding(
                  padding: const EdgeInsets.all(14),
                  child: Row(
                    children: [
                      Container(
                        padding: const EdgeInsets.symmetric(
                            horizontal: 12, vertical: 8),
                        decoration: BoxDecoration(
                          color: isOtp
                              ? scheme.primaryContainer
                              : scheme.secondaryContainer,
                          borderRadius: BorderRadius.circular(10),
                        ),
                        child: Text(
                          '${sc.level}',
                          style: Theme.of(context)
                              .textTheme
                              .titleMedium
                              ?.copyWith(
                                fontWeight: FontWeight.bold,
                                color: isOtp
                                    ? scheme.onPrimaryContainer
                                    : scheme.onSecondaryContainer,
                              ),
                        ),
                      ),
                      const SizedBox(width: 10),
                      Expanded(
                        child: Column(
                          crossAxisAlignment: CrossAxisAlignment.start,
                          children: [
                            Text(
                              sc.displayTitle,
                              style: Theme.of(context)
                                  .textTheme
                                  .titleSmall
                                  ?.copyWith(fontWeight: FontWeight.bold),
                            ),
                            Text(
                              '${sc.tierEnum.label} • ${isOtp ? 'Daily OTP' : 'Manual Roll Call'} • $stuCount students',
                              style: Theme.of(context)
                                  .textTheme
                                  .bodySmall
                                  ?.copyWith(color: scheme.onSurfaceVariant),
                            ),
                          ],
                        ),
                      ),
                      IconButton(
                        key: Key('edit_class_${sc.id}'),
                        tooltip: 'Edit ${sc.displayTitle}',
                        onPressed: () => onEdit(sc),
                        icon: const Icon(Icons.edit),
                      ),
                      IconButton(
                        key: Key('delete_class_${sc.id}'),
                        tooltip: 'Delete ${sc.displayTitle}',
                        onPressed: () => onDelete(sc),
                        icon: Icon(Icons.delete, color: scheme.error),
                      ),
                      Icon(
                        Icons.chevron_right,
                        color: scheme.onSurfaceVariant,
                      ),
                    ],
                  ),
                ),
              ),
            ),
          );
        }),
      ],
    );
  }
}

class AdminStudentsTab extends StatefulWidget {
  final List<StudentProfile> students;
  final List<SchoolClass> classes;
  final List<AttendanceRecord> records;
  final ValueChanged<StudentProfile> onOpenStudent;
  final ValueChanged<StudentProfile> onEdit;
  final ValueChanged<StudentProfile> onDelete;
  final ValueChanged<StudentProfile> onOverride;

  const AdminStudentsTab({
    super.key,
    required this.students,
    required this.classes,
    required this.records,
    required this.onOpenStudent,
    required this.onEdit,
    required this.onDelete,
    required this.onOverride,
  });

  @override
  State<AdminStudentsTab> createState() => _AdminStudentsTabState();
}

class _AdminStudentsTabState extends State<AdminStudentsTab> {
  String _searchQuery = '';
  String? _selectedClassFilter;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final groupedRecords = <String, List<AttendanceRecord>>{};
    for (final rec in widget.records) {
      groupedRecords.putIfAbsent(rec.studentId, () => []).add(rec);
    }

    final q = _searchQuery.trim().toLowerCase();
    final filtered = widget.students.where((stu) {
      final matchesClass =
          _selectedClassFilter == null || stu.classId == _selectedClassFilter;
      final matchesSearch = q.isEmpty ||
          stu.fullName.toLowerCase().contains(q) ||
          stu.rollNumber.toLowerCase().contains(q);
      return matchesClass && matchesSearch;
    }).toList();

    return ListView(
      padding: const EdgeInsets.all(16),
      children: [
        Text(
          'Manage Students (${filtered.length})',
          style: Theme.of(context)
              .textTheme
              .titleMedium
              ?.copyWith(fontWeight: FontWeight.bold),
        ),
        const SizedBox(height: 10),
        TextField(
          key: const Key('admin_search_student_input'),
          onChanged: (v) => setState(() => _searchQuery = v),
          decoration: const InputDecoration(
            prefixIcon: Icon(Icons.search),
            labelText: 'Search name or roll number',
            border: OutlineInputBorder(),
          ),
        ),
        const SizedBox(height: 10),
        SingleChildScrollView(
          scrollDirection: Axis.horizontal,
          child: Row(
            children: [
              Padding(
                padding: const EdgeInsets.only(right: 6),
                child: ChoiceChip(
                  label: const Text('All'),
                  selected: _selectedClassFilter == null,
                  onSelected: (_) =>
                      setState(() => _selectedClassFilter = null),
                ),
              ),
              ...widget.classes.map((sc) {
                return Padding(
                  padding: const EdgeInsets.only(right: 6),
                  child: ChoiceChip(
                    label: Text(sc.displayTitle),
                    selected: _selectedClassFilter == sc.id,
                    onSelected: (_) =>
                        setState(() => _selectedClassFilter = sc.id),
                  ),
                );
              }),
            ],
          ),
        ),
        const SizedBox(height: 12),
        ...filtered.map((stu) {
          final summary = AttendanceAnalytics.summarize(
            groupedRecords[stu.id] ?? const [],
          );
          return Padding(
            padding: const EdgeInsets.only(bottom: 10),
            child: Card(
              key: Key('admin_student_card_${stu.id}'),
              child: InkWell(
                borderRadius: BorderRadius.circular(20),
                onTap: () => widget.onOpenStudent(stu),
                child: Padding(
                  padding: const EdgeInsets.all(12),
                  child: Row(
                    children: [
                      GestureDetector(
                        onTap: () => showFullPhotoPreviewDialog(
                          context: context,
                          photoUrl: stu.photoUrl,
                          gender: stu.genderEnum,
                          name: stu.fullName,
                          subtitle:
                              '${stu.className} Sec ${stu.section} • Roll ${stu.rollNumber}',
                        ),
                        child: AvatarView(
                          photoUrl: stu.photoUrl,
                          gender: stu.genderEnum,
                          name: stu.fullName,
                          size: 44,
                        ),
                      ),
                      const SizedBox(width: 10),
                      Expanded(
                        child: Column(
                          crossAxisAlignment: CrossAxisAlignment.start,
                          children: [
                            Text(
                              stu.fullName,
                              style: Theme.of(context)
                                  .textTheme
                                  .titleSmall
                                  ?.copyWith(fontWeight: FontWeight.w600),
                            ),
                            Text(
                              '${stu.className} Sec ${stu.section} • Roll ${stu.rollNumber}${summary.totalDays > 0 ? ' • ${summary.percentage.toInt()}%' : ''}',
                              style: Theme.of(context)
                                  .textTheme
                                  .bodySmall
                                  ?.copyWith(color: scheme.onSurfaceVariant),
                            ),
                            if (summary.isLowAttendance) ...[
                              const SizedBox(height: 4),
                              LowAttendanceWarningBadge(
                                percentage: summary.percentage,
                              ),
                            ],
                          ],
                        ),
                      ),
                      IconButton(
                        key: Key('admin_override_${stu.id}'),
                        tooltip: 'Manual override for ${stu.fullName}',
                        onPressed: () => widget.onOverride(stu),
                        icon: Icon(Icons.fact_check, color: scheme.primary),
                      ),
                      IconButton(
                        tooltip: 'Edit ${stu.fullName}',
                        onPressed: () => widget.onEdit(stu),
                        icon: const Icon(Icons.edit),
                      ),
                      IconButton(
                        tooltip: 'Delete ${stu.fullName}',
                        onPressed: () => widget.onDelete(stu),
                        icon: Icon(Icons.delete, color: scheme.error),
                      ),
                    ],
                  ),
                ),
              ),
            ),
          );
        }),
      ],
    );
  }
}

class AdminTeachersTab extends StatelessWidget {
  final List<TeacherUser> teachers;
  final List<SchoolClass> classes;
  final bool isBusy;
  final ValueChanged<TeacherUser> onAssign;
  final void Function(TeacherUser teacher, XFile file) onUploadPhoto;
  final ValueChanged<TeacherUser> onDelete;

  const AdminTeachersTab({
    super.key,
    required this.teachers,
    required this.classes,
    required this.isBusy,
    required this.onAssign,
    required this.onUploadPhoto,
    required this.onDelete,
  });

  Future<void> _pickTeacherPhoto(TeacherUser teacher) async {
    final picker = ImagePicker();
    final picked = await picker.pickImage(source: ImageSource.gallery);
    if (picked != null) {
      onUploadPhoto(teacher, picked);
    }
  }

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final classMap = {for (final c in classes) c.id: c};

    return ListView(
      padding: const EdgeInsets.all(16),
      children: [
        Text(
          'Manage Teachers (${teachers.length})',
          style: Theme.of(context)
              .textTheme
              .titleMedium
              ?.copyWith(fontWeight: FontWeight.bold),
        ),
        const SizedBox(height: 12),
        ...teachers.map((t) {
          final assignedNames = t.assignedClassIds
              .map((id) => classMap[id]?.displayTitle)
              .whereType<String>()
              .toList();
          final assignedDisplay = assignedNames.isEmpty
              ? 'All Classes (Default)'
              : assignedNames.join(', ');

          return Padding(
            padding: const EdgeInsets.only(bottom: 10),
            child: Card(
              child: Padding(
                padding: const EdgeInsets.all(12),
                child: Row(
                  children: [
                    GestureDetector(
                      onTap: () => showFullPhotoPreviewDialog(
                        context: context,
                        photoUrl: t.photoUrl,
                        gender: t.genderEnum,
                        name: t.fullName,
                        subtitle:
                            t.subject != null && t.subject!.trim().isNotEmpty
                                ? '${t.subject} • ${t.email}'
                                : t.email,
                      ),
                      child: AvatarView(
                        photoUrl: t.photoUrl,
                        gender: t.genderEnum,
                        name: t.fullName,
                        size: 44,
                      ),
                    ),
                    const SizedBox(width: 10),
                    Expanded(
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          Text(
                            t.fullName,
                            style: Theme.of(context)
                                .textTheme
                                .titleSmall
                                ?.copyWith(fontWeight: FontWeight.w600),
                          ),
                          Text(
                            t.subject != null && t.subject!.trim().isNotEmpty
                                ? '${t.subject} • ${t.email}'
                                : t.email,
                            style: Theme.of(context)
                                .textTheme
                                .bodySmall
                                ?.copyWith(color: scheme.onSurfaceVariant),
                          ),
                          Text(
                            'Classes: $assignedDisplay',
                            style: Theme.of(context)
                                .textTheme
                                .labelSmall
                                ?.copyWith(color: scheme.primary),
                          ),
                        ],
                      ),
                    ),
                    IconButton(
                      key: Key('admin_upload_teacher_photo_${t.id}'),
                      tooltip: 'Upload photo for ${t.fullName}',
                      onPressed:
                          isBusy ? null : () => _pickTeacherPhoto(t),
                      icon: Icon(Icons.photo_camera, color: scheme.primary),
                    ),
                    IconButton(
                      tooltip: 'Assign classes to ${t.fullName}',
                      onPressed: () => onAssign(t),
                      icon: const Icon(Icons.edit),
                    ),
                    IconButton(
                      tooltip: 'Remove ${t.fullName}',
                      onPressed: () => onDelete(t),
                      icon: Icon(Icons.delete, color: scheme.error),
                    ),
                  ],
                ),
              ),
            ),
          );
        }),
      ],
    );
  }
}
