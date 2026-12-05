import 'package:flutter/material.dart';
import '../../core/theme/app_theme.dart';
import '../../core/utils/date_and_report_utils.dart';
import '../../data/report_exporter.dart';
import '../../models/models.dart';
import '../widgets/analytics_widgets.dart';
import '../widgets/common_widgets.dart';
import 'admin_dialogs.dart';

class ClassDetailsScreen extends StatefulWidget {
  final SchoolClass schoolClass;
  final List<StudentProfile> allStudents;
  final List<AttendanceRecord> allRecords;
  final AttendanceSession? todaySession;
  final bool isAdmin;
  final bool isBusy;
  final VoidCallback onBack;
  final ValueChanged<StudentProfile> onOpenStudentProfile;
  final VoidCallback onOpenDailyOtpSession;
  final void Function(
    AttendanceSession session,
    List<StudentProfile> students,
    List<AttendanceRecord> recordsForDay,
  ) onCloseSessionAndAutoAbsent;
  final void Function(
    StudentProfile student,
    AttendanceStatus status,
    AttendanceMethod method,
    String? notes,
  ) onMarkStudent;
  final VoidCallback onAddStudent;
  final ValueChanged<StudentProfile> onEditStudent;
  final ValueChanged<StudentProfile> onDeleteStudent;
  final String generatedBy;
  final void Function(bool success, String message)? onExportFeedback;

  const ClassDetailsScreen({
    super.key,
    required this.schoolClass,
    required this.allStudents,
    required this.allRecords,
    required this.todaySession,
    required this.isAdmin,
    required this.isBusy,
    required this.onBack,
    required this.onOpenStudentProfile,
    required this.onOpenDailyOtpSession,
    required this.onCloseSessionAndAutoAbsent,
    required this.onMarkStudent,
    required this.onAddStudent,
    required this.onEditStudent,
    required this.onDeleteStudent,
    this.generatedBy = 'Faculty',
    this.onExportFeedback,
  });

  @override
  State<ClassDetailsScreen> createState() => _ClassDetailsScreenState();
}

class _ClassDetailsScreenState extends State<ClassDetailsScreen> {
  int _subTab = 0; // 0 = Students, 1 = Leaderboard, 2 = Records
  String _searchQuery = '';
  bool _recordsFilterTodayOnly = false;
  bool _isExporting = false;

  Future<void> _confirmDeleteStudent(StudentProfile target) async {
    final ok = await showDialog<bool>(
      context: context,
      builder: (ctx) => AlertDialog(
        title: const Text('Delete Student?'),
        content: Text(
          'Remove ${target.fullName} (Roll ${target.rollNumber}) from ${widget.schoolClass.displayTitle}?',
        ),
        actions: [
          TextButton(
            onPressed: () => Navigator.of(ctx).pop(false),
            child: const Text('Cancel'),
          ),
          FilledButton(
            key: const Key('confirm_class_delete_student_button'),
            style: FilledButton.styleFrom(
              backgroundColor: Theme.of(ctx).colorScheme.error,
            ),
            onPressed: () => Navigator.of(ctx).pop(true),
            child: const Text('Delete'),
          ),
        ],
      ),
    );
    if (ok == true) {
      widget.onDeleteStudent(target);
    }
  }

  Future<void> _exportReport({
    required bool asPdf,
    required List<StudentProfile> classStudents,
    required List<AttendanceRecord> classRecords,
  }) async {
    setState(() => _isExporting = true);
    try {
      final payload = ReportExportPayload(
        title: '${widget.schoolClass.displayTitle} Attendance Report',
        subtitle: widget.schoolClass.tierEnum.label,
        periodLabel: 'All Recorded Dates',
        generatedBy: widget.generatedBy,
        students: classStudents,
        records: classRecords,
        fileSlug: widget.schoolClass.id,
      );
      final generated = asPdf
          ? await ReportExporter.exportPdf(payload)
          : await ReportExporter.exportExcel(payload);
      if (mounted) {
        await showReportExportDialog(
          context: context,
          generated: generated,
          onStatusMessage: (ok, msg) =>
              widget.onExportFeedback?.call(ok, msg),
        );
      }
    } catch (e) {
      widget.onExportFeedback?.call(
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
    final classStudents = widget.allStudents
        .where((s) => s.classId == widget.schoolClass.id)
        .toList()
      ..sort((a, b) => a.rollNumber.compareTo(b.rollNumber));

    final classRecords = widget.allRecords
        .where((r) => r.classId == widget.schoolClass.id)
        .toList()
      ..sort((a, b) => b.dateKey.compareTo(a.dateKey));

    final todayKey = DateKeyUtils.todayKey();
    final todayRecords =
        classRecords.where((r) => r.dateKey == todayKey).toList();
    final todayRecordByStudent = {
      for (final rec in todayRecords) rec.studentId: rec,
    };
    final recordsByStudent = <String, List<AttendanceRecord>>{};
    for (final rec in classRecords) {
      recordsByStudent.putIfAbsent(rec.studentId, () => []).add(rec);
    }
    final studentById = {for (final stu in classStudents) stu.id: stu};
    final leaderboard = AttendanceAnalytics.buildClassLeaderboard(
      students: classStudents,
      records: classRecords,
      limit: 15,
    );
    final lowAttendanceCount = classStudents.where((stu) {
      return AttendanceAnalytics.summarize(
        recordsByStudent[stu.id] ?? const [],
      ).isLowAttendance;
    }).length;

    final isJunior = widget.schoolClass.level <= 8;
    final canManageStudents = widget.isAdmin || isJunior;
    final q = _searchQuery.trim().toLowerCase();
    final filteredStudents = q.isEmpty
        ? classStudents
        : classStudents
            .where((s) =>
                s.fullName.toLowerCase().contains(q) ||
                s.rollNumber.toLowerCase().contains(q))
            .toList();
    final displayedRecords =
        _recordsFilterTodayOnly ? todayRecords : classRecords;

    return PopScope(
      canPop: false,
      onPopInvokedWithResult: (didPop, _) {
        if (!didPop) widget.onBack();
      },
      child: Column(
        children: [
          Material(
            color: scheme.surface,
            elevation: 1,
            child: Padding(
              padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 6),
              child: Row(
                children: [
                  IconButton(
                    key: const Key('class_details_back_button'),
                    tooltip: 'Back to classes',
                    onPressed: widget.onBack,
                    icon: const Icon(Icons.arrow_back),
                  ),
                  Expanded(
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Text(
                          widget.schoolClass.displayTitle,
                          style: Theme.of(context)
                              .textTheme
                              .titleMedium
                              ?.copyWith(fontWeight: FontWeight.bold),
                        ),
                        Text(
                          '${widget.schoolClass.tierEnum.label} • ${classStudents.length} Students',
                          style: Theme.of(context)
                              .textTheme
                              .bodySmall
                              ?.copyWith(color: scheme.onSurfaceVariant),
                        ),
                      ],
                    ),
                  ),
                  if (canManageStudents)
                    FilledButton.icon(
                      key: const Key('class_add_student_button'),
                      onPressed: widget.onAddStudent,
                      style: FilledButton.styleFrom(
                        minimumSize: const Size(0, 44),
                        padding: const EdgeInsets.symmetric(
                            horizontal: 12, vertical: 8),
                      ),
                      icon: const Icon(Icons.add, size: 18),
                      label: const Text('Add Student'),
                    ),
                ],
              ),
            ),
          ),
          Expanded(
            child: ListView(
              padding: const EdgeInsets.all(16),
              children: [
                if (widget.schoolClass.modeEnum == AttendanceMode.otp)
                  _SeniorOtpCard(
                    schoolClass: widget.schoolClass,
                    session: widget.todaySession,
                    todayKey: todayKey,
                    isBusy: widget.isBusy,
                    presentCount: todayRecords
                        .where((r) => r.statusEnum == AttendanceStatus.present)
                        .length,
                    totalStudents: classStudents.length,
                    onGenerateOtp: widget.onOpenDailyOtpSession,
                    onCloseAndAutoAbsent: () {
                      final sess = widget.todaySession;
                      if (sess != null) {
                        widget.onCloseSessionAndAutoAbsent(
                          sess,
                          classStudents,
                          todayRecords,
                        );
                      }
                    },
                  )
                else
                  _JuniorRollCallCard(
                    schoolClass: widget.schoolClass,
                    todayKey: todayKey,
                    presentCount: todayRecords
                        .where((r) => r.statusEnum == AttendanceStatus.present)
                        .length,
                    absentCount: todayRecords
                        .where((r) => r.statusEnum == AttendanceStatus.absent)
                        .length,
                    totalStudents: classStudents.length,
                  ),
                const SizedBox(height: 12),
                Card(
                  child: Padding(
                    padding: const EdgeInsets.all(14),
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Row(
                          mainAxisAlignment: MainAxisAlignment.spaceBetween,
                          children: [
                            Expanded(
                              child: Text(
                                '${widget.schoolClass.displayTitle} Reports',
                                style: Theme.of(context)
                                    .textTheme
                                    .titleSmall
                                    ?.copyWith(fontWeight: FontWeight.bold),
                              ),
                            ),
                            if (lowAttendanceCount > 0)
                              const LowAttendanceWarningBadge(
                                key: Key('class_low_attendance_count_badge'),
                              ),
                          ],
                        ),
                        if (lowAttendanceCount > 0) ...[
                          const SizedBox(height: 6),
                          Text(
                            '⚠ Low Attendance: $lowAttendanceCount student(s) in ${widget.schoolClass.displayTitle} below 75%.',
                            style: Theme.of(context)
                                .textTheme
                                .bodySmall
                                ?.copyWith(color: scheme.error),
                          ),
                        ],
                        const SizedBox(height: 10),
                        ExportReportButtonsRow(
                          isBusy: widget.isBusy || _isExporting,
                          onExportPdf: () => _exportReport(
                            asPdf: true,
                            classStudents: classStudents,
                            classRecords: classRecords,
                          ),
                          onExportExcel: () => _exportReport(
                            asPdf: false,
                            classStudents: classStudents,
                            classRecords: classRecords,
                          ),
                        ),
                      ],
                    ),
                  ),
                ),
                const SizedBox(height: 12),
                SingleChildScrollView(
                  scrollDirection: Axis.horizontal,
                  child: Row(
                    children: [
                      ChoiceChip(
                        key: const Key('class_details_students_tab'),
                        label: Text('Students (${classStudents.length})'),
                        selected: _subTab == 0,
                        onSelected: (_) => setState(() => _subTab = 0),
                      ),
                      const SizedBox(width: 8),
                      ChoiceChip(
                        key: const Key('class_details_leaderboard_tab'),
                        label: Text('Leaderboard (${leaderboard.length})'),
                        selected: _subTab == 1,
                        onSelected: (_) => setState(() => _subTab = 1),
                      ),
                      const SizedBox(width: 8),
                      ChoiceChip(
                        key: const Key('class_details_records_tab'),
                        label: Text('Records (${classRecords.length})'),
                        selected: _subTab == 2,
                        onSelected: (_) => setState(() => _subTab = 2),
                      ),
                    ],
                  ),
                ),
                const SizedBox(height: 12),
                if (_subTab == 0) ...[
                  TextField(
                    key: const Key('class_details_search_input'),
                    onChanged: (v) => setState(() => _searchQuery = v),
                    decoration: InputDecoration(
                      prefixIcon: const Icon(Icons.search),
                      labelText: 'Search ${widget.schoolClass.name} students',
                      border: const OutlineInputBorder(),
                    ),
                  ),
                  const SizedBox(height: 12),
                  if (filteredStudents.isEmpty)
                    Container(
                      padding: const EdgeInsets.all(20),
                      decoration: BoxDecoration(
                        color: scheme.surfaceContainerHighest
                            .withValues(alpha: 0.5),
                        borderRadius: BorderRadius.circular(14),
                      ),
                      child: Text(
                        classStudents.isEmpty
                            ? 'No students enrolled in ${widget.schoolClass.displayTitle} yet.'
                            : 'No students in ${widget.schoolClass.displayTitle} match "$_searchQuery".',
                        style: Theme.of(context).textTheme.bodyMedium,
                      ),
                    )
                  else
                    ...filteredStudents.map((student) {
                      final record = todayRecordByStudent[student.id];
                      final status = record?.statusEnum;
                      final overallSummary = AttendanceAnalytics.summarize(
                        recordsByStudent[student.id] ?? const [],
                      );

                      return Padding(
                        padding: const EdgeInsets.only(bottom: 10),
                        child: Card(
                          key: Key('class_student_card_${student.id}'),
                          child: InkWell(
                            borderRadius: BorderRadius.circular(20),
                            onTap: () => widget.onOpenStudentProfile(student),
                            child: Padding(
                              padding: const EdgeInsets.all(12),
                              child: Column(
                                children: [
                                  Row(
                                    children: [
                                      AvatarView(
                                        photoUrl: student.photoUrl,
                                        gender: student.genderEnum,
                                        name: student.fullName,
                                        size: 48,
                                      ),
                                      const SizedBox(width: 12),
                                      Expanded(
                                        child: Column(
                                          crossAxisAlignment:
                                              CrossAxisAlignment.start,
                                          children: [
                                            Text(
                                              student.fullName,
                                              style: Theme.of(context)
                                                  .textTheme
                                                  .titleSmall
                                                  ?.copyWith(
                                                    fontWeight: FontWeight.w600,
                                                  ),
                                            ),
                                            Text(
                                              'Roll ${student.rollNumber} • ${overallSummary.percentage.toInt()}% (${overallSummary.presentDays}/${overallSummary.totalDays})',
                                              style: Theme.of(context)
                                                  .textTheme
                                                  .bodySmall
                                                  ?.copyWith(
                                                    color:
                                                        scheme.onSurfaceVariant,
                                                  ),
                                            ),
                                            if (overallSummary
                                                .isLowAttendance) ...[
                                              const SizedBox(height: 4),
                                              LowAttendanceWarningBadge(
                                                percentage:
                                                    overallSummary.percentage,
                                              ),
                                            ],
                                          ],
                                        ),
                                      ),
                                      TodayStatusBadge(todayStatus: status),
                                      const SizedBox(width: 4),
                                      Icon(
                                        Icons.chevron_right,
                                        color: scheme.onSurfaceVariant,
                                      ),
                                    ],
                                  ),
                                  const SizedBox(height: 10),
                                  Row(
                                    children: [
                                      if (isJunior) ...[
                                        Expanded(
                                          child: _ManualPresenceButton(
                                            isPresent: true,
                                            selected: status ==
                                                AttendanceStatus.present,
                                            buttonKey:
                                                Key('mark_present_${student.id}'),
                                            onTap: () {
                                              final method = record == null
                                                  ? AttendanceMethod.manual
                                                  : AttendanceMethod.override;
                                              widget.onMarkStudent(
                                                student,
                                                AttendanceStatus.present,
                                                method,
                                                null,
                                              );
                                            },
                                          ),
                                        ),
                                        const SizedBox(width: 8),
                                        Expanded(
                                          child: _ManualPresenceButton(
                                            isPresent: false,
                                            selected: status ==
                                                AttendanceStatus.absent,
                                            buttonKey:
                                                Key('mark_absent_${student.id}'),
                                            onTap: () {
                                              final method = record == null
                                                  ? AttendanceMethod.manual
                                                  : AttendanceMethod.override;
                                              widget.onMarkStudent(
                                                student,
                                                AttendanceStatus.absent,
                                                method,
                                                null,
                                              );
                                            },
                                          ),
                                        ),
                                      ] else
                                        Expanded(
                                          child: OutlinedButton.icon(
                                            key: Key(
                                                'override_student_${student.id}'),
                                            style: OutlinedButton.styleFrom(
                                              minimumSize:
                                                  const Size.fromHeight(48),
                                            ),
                                            onPressed: () =>
                                                showOverrideAttendanceDialog(
                                              context: context,
                                              student: student,
                                              onConfirm: (st, notes) =>
                                                  widget.onMarkStudent(
                                                student,
                                                st,
                                                AttendanceMethod.override,
                                                notes,
                                              ),
                                            ),
                                            icon: const Icon(Icons.edit, size: 16),
                                            label:
                                                const Text('Manual Override'),
                                          ),
                                        ),
                                      if (canManageStudents) ...[
                                        IconButton(
                                          key: Key('edit_student_${student.id}'),
                                          tooltip: 'Edit ${student.fullName}',
                                          onPressed: () =>
                                              widget.onEditStudent(student),
                                          icon: const Icon(Icons.edit),
                                        ),
                                        IconButton(
                                          key:
                                              Key('delete_student_${student.id}'),
                                          tooltip: 'Delete ${student.fullName}',
                                          onPressed: () =>
                                              _confirmDeleteStudent(student),
                                          icon: Icon(
                                            Icons.delete,
                                            color: scheme.error,
                                          ),
                                        ),
                                      ],
                                    ],
                                  ),
                                ],
                              ),
                            ),
                          ),
                        ),
                      );
                    }),
                ] else if (_subTab == 1) ...[
                  ClassLeaderboardCard(
                    classTitle: widget.schoolClass.displayTitle,
                    entries: leaderboard,
                    onOpenStudent: widget.onOpenStudentProfile,
                  ),
                ] else ...[
                  Row(
                    children: [
                      ChoiceChip(
                        label: Text('All Dates (${classRecords.length})'),
                        selected: !_recordsFilterTodayOnly,
                        onSelected: (_) =>
                            setState(() => _recordsFilterTodayOnly = false),
                      ),
                      const SizedBox(width: 8),
                      ChoiceChip(
                        label: Text('Today (${todayRecords.length})'),
                        selected: _recordsFilterTodayOnly,
                        onSelected: (_) =>
                            setState(() => _recordsFilterTodayOnly = true),
                      ),
                    ],
                  ),
                  const SizedBox(height: 12),
                  if (displayedRecords.isEmpty)
                    Container(
                      padding: const EdgeInsets.all(20),
                      decoration: BoxDecoration(
                        color: scheme.surfaceContainerHighest
                            .withValues(alpha: 0.5),
                        borderRadius: BorderRadius.circular(14),
                      ),
                      child: Text(
                        'No attendance records for ${widget.schoolClass.displayTitle} yet.',
                        style: Theme.of(context).textTheme.bodyMedium,
                      ),
                    )
                  else
                    ...displayedRecords.map((rec) {
                      final matchedStudent = studentById[rec.studentId];
                      return Padding(
                        padding: const EdgeInsets.only(bottom: 10),
                        child: Card(
                          child: InkWell(
                            borderRadius: BorderRadius.circular(20),
                            onTap: matchedStudent == null
                                ? null
                                : () => widget
                                    .onOpenStudentProfile(matchedStudent),
                            child: Padding(
                              padding: const EdgeInsets.all(12),
                              child: Row(
                                children: [
                                  if (matchedStudent != null) ...[
                                    AvatarView(
                                      photoUrl: matchedStudent.photoUrl,
                                      gender: matchedStudent.genderEnum,
                                      name: matchedStudent.fullName,
                                      size: 40,
                                    ),
                                    const SizedBox(width: 10),
                                  ],
                                  Expanded(
                                    child: Column(
                                      crossAxisAlignment:
                                          CrossAxisAlignment.start,
                                      children: [
                                        Text(
                                          '${rec.studentName} (Roll ${rec.rollNumber})',
                                          style: Theme.of(context)
                                              .textTheme
                                              .titleSmall
                                              ?.copyWith(
                                                fontWeight: FontWeight.w600,
                                              ),
                                        ),
                                        Text(
                                          '${DateKeyUtils.formatDisplayDate(rec.dateKey)} • ${rec.methodEnum.label}',
                                          style: Theme.of(context)
                                              .textTheme
                                              .bodySmall
                                              ?.copyWith(
                                                color: scheme.onSurfaceVariant,
                                              ),
                                        ),
                                      ],
                                    ),
                                  ),
                                  StatusPill(status: rec.statusEnum),
                                ],
                              ),
                            ),
                          ),
                        ),
                      );
                    }),
                ],
              ],
            ),
          ),
        ],
      ),
    );
  }
}

class _ManualPresenceButton extends StatelessWidget {
  final bool isPresent;
  final bool selected;
  final Key buttonKey;
  final VoidCallback onTap;

  const _ManualPresenceButton({
    required this.isPresent,
    required this.selected,
    required this.buttonKey,
    required this.onTap,
  });

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final activeBg = isPresent ? scheme.tertiary : scheme.error;
    final activeFg = isPresent ? scheme.onTertiary : scheme.onError;

    return FilledButton.icon(
      key: buttonKey,
      onPressed: onTap,
      style: FilledButton.styleFrom(
        minimumSize: const Size.fromHeight(48),
        padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 6),
        backgroundColor: selected ? activeBg : scheme.surfaceContainerHighest,
        foregroundColor: selected ? activeFg : scheme.onSurfaceVariant,
      ),
      icon: Icon(isPresent ? Icons.check : Icons.close, size: 16),
      label: Text(
        isPresent ? 'Present' : 'Absent',
        style: Theme.of(context).textTheme.labelMedium,
      ),
    );
  }
}

class _SeniorOtpCard extends StatelessWidget {
  final SchoolClass schoolClass;
  final AttendanceSession? session;
  final String todayKey;
  final bool isBusy;
  final int presentCount;
  final int totalStudents;
  final VoidCallback onGenerateOtp;
  final VoidCallback onCloseAndAutoAbsent;

  const _SeniorOtpCard({
    required this.schoolClass,
    required this.session,
    required this.todayKey,
    required this.isBusy,
    required this.presentCount,
    required this.totalStudents,
    required this.onGenerateOtp,
    required this.onCloseAndAutoAbsent,
  });

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    return Card(
      color: scheme.primary,
      shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(20)),
      child: Padding(
        padding: const EdgeInsets.all(18),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Row(
              mainAxisAlignment: MainAxisAlignment.spaceBetween,
              children: [
                Expanded(
                  child: Row(
                    children: [
                      Icon(Icons.pin, color: scheme.secondaryContainer),
                      const SizedBox(width: 8),
                      Expanded(
                        child: Text(
                          '${schoolClass.displayTitle} • Senior OTP',
                          style:
                              Theme.of(context).textTheme.titleMedium?.copyWith(
                                    color: scheme.onPrimary,
                                    fontWeight: FontWeight.bold,
                                  ),
                        ),
                      ),
                    ],
                  ),
                ),
                Container(
                  padding:
                      const EdgeInsets.symmetric(horizontal: 8, vertical: 4),
                  decoration: BoxDecoration(
                    color: scheme.secondaryContainer,
                    borderRadius: BorderRadius.circular(8),
                  ),
                  child: Text(
                    session?.status ?? 'NOT OPENED',
                    style: Theme.of(context).textTheme.labelSmall?.copyWith(
                          color: scheme.onSecondaryContainer,
                        ),
                  ),
                ),
              ],
            ),
            const SizedBox(height: 12),
            if (session == null) ...[
              Text(
                "Generate today's unique 4-digit OTP (${DateKeyUtils.formatDisplayDate(todayKey)}) to write on the classroom board.",
                style: Theme.of(context).textTheme.bodySmall?.copyWith(
                      color: scheme.onPrimary.withValues(alpha: 0.85),
                    ),
              ),
              const SizedBox(height: 12),
              FilledButton(
                key: const Key('generate_otp_button'),
                style: FilledButton.styleFrom(
                  minimumSize: const Size.fromHeight(48),
                  backgroundColor: scheme.secondaryContainer,
                  foregroundColor: scheme.onSecondaryContainer,
                ),
                onPressed: isBusy ? null : onGenerateOtp,
                child: const Text('Generate Daily 4-Digit OTP'),
              ),
            ] else ...[
              Container(
                width: double.infinity,
                padding: const EdgeInsets.all(14),
                decoration: BoxDecoration(
                  color: scheme.onPrimary.withValues(alpha: 0.12),
                  borderRadius: BorderRadius.circular(14),
                ),
                child: Column(
                  children: [
                    Text(
                      'DAILY BOARD OTP',
                      style: Theme.of(context).textTheme.labelSmall?.copyWith(
                            color: scheme.onPrimary.withValues(alpha: 0.8),
                          ),
                    ),
                    const SizedBox(height: 4),
                    Text(
                      session!.otpCode.isEmpty ? '----' : session!.otpCode,
                      key: const Key('generated_otp_code'),
                      style: TextStyle(
                        fontFamily: AppTheme.monoFontFamily,
                        fontSize: 36,
                        fontWeight: FontWeight.bold,
                        letterSpacing: 8,
                        color: scheme.secondaryContainer,
                      ),
                    ),
                    const SizedBox(height: 4),
                    Text(
                      '$presentCount of $totalStudents students marked Present',
                      style: Theme.of(context).textTheme.bodySmall?.copyWith(
                            color: scheme.onPrimary.withValues(alpha: 0.85),
                          ),
                    ),
                  ],
                ),
              ),
              const SizedBox(height: 12),
              if (session!.statusEnum == SessionStatus.open)
                OutlinedButton.icon(
                  key: const Key('close_session_auto_absent_button'),
                  style: OutlinedButton.styleFrom(
                    minimumSize: const Size.fromHeight(48),
                    foregroundColor: scheme.onPrimary,
                    side: BorderSide(
                      color: scheme.onPrimary.withValues(alpha: 0.6),
                    ),
                  ),
                  onPressed: isBusy ? null : onCloseAndAutoAbsent,
                  icon: const Icon(Icons.lock_clock, size: 18),
                  label: const Text('Close Session & Auto-Mark Absent'),
                )
              else
                Text(
                  'Session closed. Unmarked students were automatically marked Absent. Use Manual Override for corrections.',
                  style: Theme.of(context).textTheme.bodySmall?.copyWith(
                        color: scheme.onPrimary.withValues(alpha: 0.85),
                      ),
                ),
            ],
          ],
        ),
      ),
    );
  }
}

class _JuniorRollCallCard extends StatelessWidget {
  final SchoolClass schoolClass;
  final String todayKey;
  final int presentCount;
  final int absentCount;
  final int totalStudents;

  const _JuniorRollCallCard({
    required this.schoolClass,
    required this.todayKey,
    required this.presentCount,
    required this.absentCount,
    required this.totalStudents,
  });

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    return Card(
      child: Padding(
        padding: const EdgeInsets.all(16),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Text(
              '${schoolClass.displayTitle} • Junior Roll Call',
              style: Theme.of(context)
                  .textTheme
                  .titleMedium
                  ?.copyWith(fontWeight: FontWeight.bold),
            ),
            const SizedBox(height: 4),
            Text(
              'Date: ${DateKeyUtils.formatDisplayDate(todayKey)} • Tap Present or Absent to save instantly.',
              style: Theme.of(context)
                  .textTheme
                  .bodySmall
                  ?.copyWith(color: scheme.onSurfaceVariant),
            ),
            const SizedBox(height: 12),
            Row(
              children: [
                Expanded(
                  child: StatTile(
                    label: 'Total',
                    value: '$totalStudents',
                    accentColor: scheme.primary,
                  ),
                ),
                const SizedBox(width: 8),
                Expanded(
                  child: StatTile(
                    label: 'Present',
                    value: '$presentCount',
                    accentColor: scheme.tertiary,
                  ),
                ),
                const SizedBox(width: 8),
                Expanded(
                  child: StatTile(
                    label: 'Absent',
                    value: '$absentCount',
                    accentColor: scheme.error,
                  ),
                ),
              ],
            ),
          ],
        ),
      ),
    );
  }
}
