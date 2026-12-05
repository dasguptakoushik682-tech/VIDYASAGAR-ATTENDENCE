import 'package:flutter/material.dart';
import '../../core/security/access_code_security.dart';
import '../../core/utils/date_and_report_utils.dart';
import '../../data/report_exporter.dart';
import '../../data/storage_repository.dart';
import '../../models/models.dart';
import '../widgets/analytics_widgets.dart';
import '../widgets/common_widgets.dart';

class AdminReportsTab extends StatefulWidget {
  final String adminName;
  final List<SchoolClass> classes;
  final List<StudentProfile> students;
  final List<AttendanceRecord> records;
  final bool isBusy;
  final ValueChanged<SchoolClass> onOpenClass;
  final ValueChanged<StudentProfile> onOpenStudent;
  final void Function(
    ReportPeriod period,
    String periodKey,
    int present,
    int absent,
    double percentage,
  ) onSaveReport;
  final void Function(bool success, String message) onExportFeedback;

  const AdminReportsTab({
    super.key,
    required this.adminName,
    required this.classes,
    required this.students,
    required this.records,
    required this.isBusy,
    required this.onOpenClass,
    required this.onOpenStudent,
    required this.onSaveReport,
    required this.onExportFeedback,
  });

  @override
  State<AdminReportsTab> createState() => _AdminReportsTabState();
}

class _AdminReportsTabState extends State<AdminReportsTab> {
  ReportPeriod _selectedPeriod = ReportPeriod.daily;
  String? _selectedClassFilterId;
  bool _isExporting = false;

  Future<void> _exportReport({
    required bool asPdf,
    required String scopeLabel,
    required String periodKey,
    required List<SchoolClass> scopedClasses,
    required List<StudentProfile> scopedStudents,
    required List<AttendanceRecord> periodRecords,
    required List<ClassReportRow> classRows,
  }) async {
    setState(() => _isExporting = true);
    try {
      final payload = ReportExportPayload(
        title: '$scopeLabel • ${_selectedPeriod.label} Attendance Report',
        subtitle:
            '${scopedClasses.length} class(es), ${scopedStudents.length} student(s)',
        periodLabel: '${_selectedPeriod.label} ($periodKey)',
        generatedBy: widget.adminName,
        students: scopedStudents,
        records: periodRecords,
        classRows: classRows,
        fileSlug: '${_selectedClassFilterId ?? 'all'}_${_selectedPeriod.name}',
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

    final classById = {for (final c in widget.classes) c.id: c};
    final scopedStudents = _selectedClassFilterId == null
        ? widget.students
        : widget.students
            .where((s) => s.classId == _selectedClassFilterId)
            .toList();
    final scopedRecords = _selectedClassFilterId == null
        ? widget.records
        : widget.records
            .where((r) => r.classId == _selectedClassFilterId)
            .toList();
    final periodRecords = switch (_selectedPeriod) {
      ReportPeriod.daily =>
        scopedRecords.where((r) => r.dateKey == todayKey).toList(),
      ReportPeriod.weekly =>
        scopedRecords.where((r) => weekKeys.contains(r.dateKey)).toList(),
      ReportPeriod.monthly =>
        scopedRecords.where((r) => r.monthKey == monthKey).toList(),
      ReportPeriod.yearly ||
      ReportPeriod.classWise =>
        scopedRecords.where((r) => r.yearKey == yearKey).toList(),
    };
    final periodSummary = AttendanceAnalytics.summarize(periodRecords);
    final scopedClasses = _selectedClassFilterId == null
        ? widget.classes
        : widget.classes.where((c) => c.id == _selectedClassFilterId).toList();
    final classRows = AttendanceAnalytics.buildClassRows(
      classes: scopedClasses,
      students: scopedStudents,
      records: periodRecords,
    );
    final periodKey = switch (_selectedPeriod) {
      ReportPeriod.daily => todayKey,
      ReportPeriod.weekly => 'WEEK_$todayKey',
      ReportPeriod.monthly => monthKey,
      ReportPeriod.yearly => yearKey,
      ReportPeriod.classWise => 'CLASS_$monthKey',
    };
    final scopeLabel =
        classById[_selectedClassFilterId]?.displayTitle ?? 'All Classes';

    final leaderboardClass = _selectedClassFilterId != null
        ? classById[_selectedClassFilterId]
        : widget.classes.firstOrNull;
    final leaderboard = leaderboardClass == null
        ? const <LeaderboardEntry>[]
        : AttendanceAnalytics.buildClassLeaderboard(
            students: widget.students
                .where((s) => s.classId == leaderboardClass.id)
                .toList(),
            records: widget.records
                .where((r) => r.classId == leaderboardClass.id)
                .toList(),
            limit: 10,
          );

    return ListView(
      padding: const EdgeInsets.all(16),
      children: [
        Text(
          'Attendance Reports & Exports',
          style: Theme.of(context)
              .textTheme
              .titleLarge
              ?.copyWith(fontWeight: FontWeight.bold),
        ),
        Text(
          'Generate institute-wide or class-specific PDF and Excel attendance reports.',
          style: Theme.of(context)
              .textTheme
              .bodySmall
              ?.copyWith(color: scheme.onSurfaceVariant),
        ),
        const SizedBox(height: 12),
        SingleChildScrollView(
          scrollDirection: Axis.horizontal,
          child: Row(
            children: ReportPeriod.values.map((p) {
              return Padding(
                padding: const EdgeInsets.only(right: 8),
                child: ChoiceChip(
                  key: Key('admin_reports_period_${p.name}'),
                  label: Text(p.label),
                  selected: _selectedPeriod == p,
                  onSelected: (_) => setState(() => _selectedPeriod = p),
                ),
              );
            }).toList(),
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
                  label: const Text('All Classes'),
                  selected: _selectedClassFilterId == null,
                  onSelected: (_) =>
                      setState(() => _selectedClassFilterId = null),
                ),
              ),
              ...widget.classes.map((sc) {
                return Padding(
                  padding: const EdgeInsets.only(right: 6),
                  child: ChoiceChip(
                    label: Text(sc.displayTitle),
                    selected: _selectedClassFilterId == sc.id,
                    onSelected: (_) =>
                        setState(() => _selectedClassFilterId = sc.id),
                  ),
                );
              }),
            ],
          ),
        ),
        const SizedBox(height: 14),
        Card(
          child: Padding(
            padding: const EdgeInsets.all(16),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(
                  '$scopeLabel • ${_selectedPeriod.label} Report',
                  style: Theme.of(context)
                      .textTheme
                      .titleMedium
                      ?.copyWith(fontWeight: FontWeight.bold),
                ),
                const SizedBox(height: 12),
                Row(
                  children: [
                    AttendancePercentageRing(
                      percentage: periodSummary.percentage,
                      size: 76,
                    ),
                    const SizedBox(width: 12),
                    Expanded(
                      child: StatTile(
                        label: 'Present',
                        value: '${periodSummary.presentDays}',
                        accentColor: scheme.tertiary,
                      ),
                    ),
                    const SizedBox(width: 10),
                    Expanded(
                      child: StatTile(
                        label: 'Absent',
                        value: '${periodSummary.absentDays}',
                        accentColor: scheme.error,
                      ),
                    ),
                  ],
                ),
                const SizedBox(height: 12),
                OutlinedButton.icon(
                  key: const Key('admin_reports_archive_button'),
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
                    scopeLabel: scopeLabel,
                    periodKey: periodKey,
                    scopedClasses: scopedClasses,
                    scopedStudents: scopedStudents,
                    periodRecords: periodRecords,
                    classRows: classRows,
                  ),
                  onExportExcel: () => _exportReport(
                    asPdf: false,
                    scopeLabel: scopeLabel,
                    periodKey: periodKey,
                    scopedClasses: scopedClasses,
                    scopedStudents: scopedStudents,
                    periodRecords: periodRecords,
                    classRows: classRows,
                  ),
                ),
              ],
            ),
          ),
        ),
        if (leaderboardClass != null) ...[
          const SizedBox(height: 14),
          ClassLeaderboardCard(
            classTitle: leaderboardClass.displayTitle,
            entries: leaderboard,
            onOpenStudent: widget.onOpenStudent,
          ),
        ],
        const SizedBox(height: 14),
        Text(
          'Class Breakdown',
          style: Theme.of(context)
              .textTheme
              .titleMedium
              ?.copyWith(fontWeight: FontWeight.bold),
        ),
        const SizedBox(height: 10),
        ...classRows.map((row) {
          final sc = classById[row.classId];
          final hasData = (row.presentCount + row.absentCount) > 0;
          return Padding(
            padding: const EdgeInsets.only(bottom: 10),
            child: Card(
              child: InkWell(
                borderRadius: BorderRadius.circular(20),
                onTap: sc == null ? null : () => widget.onOpenClass(sc),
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
                                    AttendanceAnalytics.lowAttendanceThreshold) ...[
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
      ],
    );
  }
}

class AdminSettingsTab extends StatefulWidget {
  final AdminUser admin;
  final List<StudentProfile> students;
  final List<TeacherUser> teachers;
  final StorageHealthStatus storageHealth;
  final ThemeModeOption currentTheme;
  final bool isBusy;
  final DatabaseAuditReport? auditReport;
  final VoidCallback onOpenThemePicker;
  final ValueChanged<bool> onRunAudit;
  final ValueChanged<String> onPerformFactoryReset;
  final VoidCallback onSignOut;

  const AdminSettingsTab({
    super.key,
    required this.admin,
    required this.students,
    required this.teachers,
    required this.storageHealth,
    required this.currentTheme,
    required this.isBusy,
    required this.auditReport,
    required this.onOpenThemePicker,
    required this.onRunAudit,
    required this.onPerformFactoryReset,
    required this.onSignOut,
  });

  @override
  State<AdminSettingsTab> createState() => _AdminSettingsTabState();
}

class _AdminSettingsTabState extends State<AdminSettingsTab> {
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

  Future<void> _openFactoryResetFlow() async {
    await showDialog<void>(
      context: context,
      barrierDismissible: !widget.isBusy,
      builder: (ctx) => FactoryResetFlowDialog(
        onExecuteReset: (verifiedCode) {
          Navigator.of(ctx).pop();
          widget.onPerformFactoryReset(verifiedCode);
        },
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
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
            child: Row(
              children: [
                AvatarView(
                  photoUrl: widget.admin.photoUrl,
                  gender: Gender.male,
                  name: widget.admin.fullName,
                  size: 64,
                ),
                const SizedBox(width: 14),
                Expanded(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Row(
                        children: [
                          Icon(Icons.verified_user,
                              color: scheme.primary, size: 18),
                          const SizedBox(width: 6),
                          Expanded(
                            child: Text(
                              widget.admin.fullName,
                              style: Theme.of(context)
                                  .textTheme
                                  .titleMedium
                                  ?.copyWith(fontWeight: FontWeight.bold),
                            ),
                          ),
                        ],
                      ),
                      const SizedBox(height: 3),
                      Text(
                        widget.admin.email,
                        style: Theme.of(context)
                            .textTheme
                            .bodySmall
                            ?.copyWith(color: scheme.onSurfaceVariant),
                      ),
                      const SizedBox(height: 3),
                      Text(
                        'Role: Institute Administrator',
                        style: Theme.of(context)
                            .textTheme
                            .labelMedium
                            ?.copyWith(color: scheme.primary),
                      ),
                    ],
                  ),
                ),
              ],
            ),
          ),
        ),
        const SizedBox(height: 14),
        Card(
          child: Padding(
            padding: const EdgeInsets.all(16),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(
                  'App Theme & Session',
                  style: Theme.of(context)
                      .textTheme
                      .titleMedium
                      ?.copyWith(fontWeight: FontWeight.bold),
                ),
                const SizedBox(height: 10),
                OutlinedButton.icon(
                  key: const Key('admin_settings_theme_button'),
                  style: OutlinedButton.styleFrom(
                    minimumSize: const Size.fromHeight(48),
                  ),
                  onPressed: widget.onOpenThemePicker,
                  icon: const Icon(Icons.palette),
                  label: Text('Theme: ${widget.currentTheme.label}'),
                ),
                const SizedBox(height: 10),
                OutlinedButton(
                  key: const Key('admin_settings_sign_out_button'),
                  style: OutlinedButton.styleFrom(
                    minimumSize: const Size.fromHeight(48),
                    foregroundColor: scheme.error,
                  ),
                  onPressed: widget.onSignOut,
                  child: const Text('Sign Out'),
                ),
              ],
            ),
          ),
        ),
        const SizedBox(height: 14),
        Card(
          child: Padding(
            padding: const EdgeInsets.all(16),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Row(
                  children: [
                    Icon(Icons.cloud_done, color: scheme.tertiary),
                    const SizedBox(width: 8),
                    Text(
                      'Profile Photo & Storage Sync',
                      style: Theme.of(context)
                          .textTheme
                          .titleMedium
                          ?.copyWith(fontWeight: FontWeight.bold),
                    ),
                  ],
                ),
                const SizedBox(height: 10),
                Container(
                  width: double.infinity,
                  padding: const EdgeInsets.all(12),
                  decoration: BoxDecoration(
                    color: scheme.surfaceContainerHighest.withValues(alpha: 0.5),
                    borderRadius: BorderRadius.circular(10),
                  ),
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Text('Storage Target: ${widget.storageHealth.bucketName}',
                          style: Theme.of(context).textTheme.labelSmall),
                      const SizedBox(height: 4),
                      Text('Mode: ${widget.storageHealth.avatarFallbackMode}',
                          style: Theme.of(context).textTheme.labelSmall),
                      const SizedBox(height: 4),
                      Text(
                        'Students with custom photos: $studentUploadedCount / ${widget.students.length} (rest use Male/Female avatars)',
                        style: Theme.of(context).textTheme.labelSmall,
                      ),
                      const SizedBox(height: 4),
                      Text(
                        'Teachers with custom photos: $teacherUploadedCount / ${widget.teachers.length}',
                        style: Theme.of(context).textTheme.labelSmall,
                      ),
                    ],
                  ),
                ),
              ],
            ),
          ),
        ),
        const SizedBox(height: 14),
        Card(
          child: Padding(
            padding: const EdgeInsets.all(16),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(
                  'Database Audit & Production Reset',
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
                Row(
                  children: [
                    Expanded(
                      child: OutlinedButton(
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
        const SizedBox(height: 14),
        Card(
          color: scheme.errorContainer.withValues(alpha: 0.45),
          child: Padding(
            padding: const EdgeInsets.all(16),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Row(
                  children: [
                    Icon(Icons.delete_forever, color: scheme.error),
                    const SizedBox(width: 8),
                    Text(
                      'Factory Reset',
                      style: Theme.of(context).textTheme.titleMedium?.copyWith(
                            fontWeight: FontWeight.bold,
                            color: scheme.error,
                          ),
                    ),
                  ],
                ),
                const SizedBox(height: 8),
                Text(
                  'Wipe all school data, user accounts, email associations, photos, settings, reports, and OTP sessions, and recreate Classes 1–12 fresh.',
                  style: Theme.of(context).textTheme.bodySmall?.copyWith(
                        color: scheme.onErrorContainer,
                      ),
                ),
                const SizedBox(height: 12),
                FilledButton.icon(
                  key: const Key('admin_settings_factory_reset_button'),
                  style: FilledButton.styleFrom(
                    minimumSize: const Size.fromHeight(48),
                    backgroundColor: scheme.error,
                    foregroundColor: scheme.onError,
                  ),
                  onPressed: widget.isBusy ? null : _openFactoryResetFlow,
                  icon: const Icon(Icons.warning, size: 18),
                  label: const Text('Factory Reset'),
                ),
              ],
            ),
          ),
        ),
      ],
    );
  }
}

class FactoryResetFlowDialog extends StatefulWidget {
  final ValueChanged<String> onExecuteReset;

  const FactoryResetFlowDialog({
    super.key,
    required this.onExecuteReset,
  });

  @override
  State<FactoryResetFlowDialog> createState() => _FactoryResetFlowDialogState();
}

class _FactoryResetFlowDialogState extends State<FactoryResetFlowDialog> {
  int _step = 1;
  final _confirmController = TextEditingController();
  final _accessCodeController = TextEditingController();
  bool _showCode = false;
  String? _codeError;

  @override
  void dispose() {
    _confirmController.dispose();
    _accessCodeController.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final confirmText = _confirmController.text;
    final accessCode = _accessCodeController.text;

    return AlertDialog(
      title: Row(
        children: [
          Icon(Icons.warning, color: scheme.error),
          const SizedBox(width: 8),
          Expanded(
            child: Text(
              'Factory Reset (Step $_step of 4)',
              style: TextStyle(
                color: scheme.error,
                fontWeight: FontWeight.bold,
              ),
            ),
          ),
        ],
      ),
      content: SingleChildScrollView(
        child: switch (_step) {
          1 => Container(
              padding: const EdgeInsets.all(14),
              decoration: BoxDecoration(
                color: scheme.errorContainer,
                borderRadius: BorderRadius.circular(14),
              ),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(
                    'CRITICAL WARNING',
                    style: Theme.of(context).textTheme.labelLarge?.copyWith(
                          color: scheme.error,
                          fontWeight: FontWeight.bold,
                        ),
                  ),
                  const SizedBox(height: 8),
                  Text(
                    'Factory Reset will permanently delete all attendance records, users, reports, settings, classes, photos, and OTP sessions.',
                    style: Theme.of(context).textTheme.bodyMedium?.copyWith(
                          color: scheme.onErrorContainer,
                          fontWeight: FontWeight.w600,
                        ),
                  ),
                  const SizedBox(height: 8),
                  Text(
                    'Fresh Classes 1–12 will be recreated, old Gmail associations forgotten, and the app will return to first-install state.',
                    style: Theme.of(context).textTheme.bodySmall?.copyWith(
                          color: scheme.onErrorContainer,
                        ),
                  ),
                ],
              ),
            ),
          2 => Column(
              mainAxisSize: MainAxisSize.min,
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(
                  'Type RESET exactly (all uppercase) to confirm permanent deletion:',
                  style: Theme.of(context).textTheme.bodyMedium,
                ),
                const SizedBox(height: 12),
                TextField(
                  key: const Key('factory_reset_keyword_input'),
                  controller: _confirmController,
                  onChanged: (_) => setState(() {}),
                  decoration: InputDecoration(
                    labelText: 'Type RESET',
                    border: const OutlineInputBorder(),
                    errorText: confirmText.isNotEmpty &&
                            !FactoryResetValidator.isResetKeywordValid(
                                confirmText)
                        ? 'Must match RESET exactly'
                        : null,
                  ),
                ),
              ],
            ),
          3 => Column(
              mainAxisSize: MainAxisSize.min,
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(
                  'Enter the Institute Admin Access Code to authorize Factory Reset:',
                  style: Theme.of(context).textTheme.bodyMedium,
                ),
                const SizedBox(height: 12),
                TextField(
                  key: const Key('factory_reset_access_code_input'),
                  controller: _accessCodeController,
                  obscureText: !_showCode,
                  onChanged: (_) => setState(() => _codeError = null),
                  decoration: InputDecoration(
                    labelText: 'Admin Access Code',
                    border: const OutlineInputBorder(),
                    errorText: _codeError,
                    suffixIcon: IconButton(
                      tooltip:
                          _showCode ? 'Hide access code' : 'Show access code',
                      onPressed: () => setState(() => _showCode = !_showCode),
                      icon: Icon(_showCode
                          ? Icons.visibility_off
                          : Icons.visibility),
                    ),
                  ),
                ),
              ],
            ),
          _ => Container(
              padding: const EdgeInsets.all(14),
              decoration: BoxDecoration(
                color: scheme.errorContainer,
                borderRadius: BorderRadius.circular(14),
              ),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(
                    'Are you absolutely sure?',
                    style: Theme.of(context).textTheme.titleMedium?.copyWith(
                          color: scheme.error,
                          fontWeight: FontWeight.bold,
                        ),
                  ),
                  const SizedBox(height: 8),
                  Text(
                    'Tapping FACTORY RESET below will immediately wipe all institute data from Firestore, Firebase Storage, and local preferences, sign out all sessions, and restart as a new school.',
                    style: Theme.of(context).textTheme.bodySmall?.copyWith(
                          color: scheme.onErrorContainer,
                        ),
                  ),
                ],
              ),
            ),
        },
      ),
      actions: [
        TextButton(
          onPressed: () => Navigator.of(context).pop(),
          child: const Text('Cancel'),
        ),
        switch (_step) {
          1 => FilledButton(
              key: const Key('factory_reset_step1_continue'),
              style: FilledButton.styleFrom(backgroundColor: scheme.error),
              onPressed: () => setState(() => _step = 2),
              child: const Text('Continue'),
            ),
          2 => FilledButton(
              key: const Key('factory_reset_step2_continue'),
              style: FilledButton.styleFrom(backgroundColor: scheme.error),
              onPressed: FactoryResetValidator.isResetKeywordValid(confirmText)
                  ? () => setState(() => _step = 3)
                  : null,
              child: const Text('Continue'),
            ),
          3 => FilledButton(
              key: const Key('factory_reset_step3_verify'),
              style: FilledButton.styleFrom(backgroundColor: scheme.error),
              onPressed: accessCode.trim().isNotEmpty
                  ? () {
                      if (AccessCodeSecurity.verifyAndHash(accessCode) !=
                          null) {
                        setState(() {
                          _codeError = null;
                          _step = 4;
                        });
                      } else {
                        setState(
                            () => _codeError = 'Invalid Admin Access Code.');
                      }
                    }
                  : null,
              child: const Text('Verify Access Code'),
            ),
          _ => FilledButton(
              key: const Key('factory_reset_final_button'),
              style: FilledButton.styleFrom(backgroundColor: scheme.error),
              onPressed: () => widget.onExecuteReset(accessCode),
              child: const Text('FACTORY RESET'),
            ),
        },
      ],
    );
  }
}
