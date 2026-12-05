import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:image_picker/image_picker.dart';
import '../../core/utils/date_and_report_utils.dart';
import '../../data/report_exporter.dart';
import '../../data/storage_repository.dart';
import '../../models/models.dart';
import '../../providers/app_providers.dart';
import '../widgets/analytics_widgets.dart';
import '../widgets/common_widgets.dart';
import 'admin_dialogs.dart';
import 'class_details_screen.dart';
import 'student_profile_detail_screen.dart';

class TeacherDashboardScreen extends ConsumerStatefulWidget {
  final TeacherUser initialTeacher;
  final ThemeModeOption currentTheme;
  final ValueChanged<ThemeModeOption> onSelectTheme;
  final VoidCallback onProfilePhotoUpdated;
  final VoidCallback onSignOut;

  const TeacherDashboardScreen({
    super.key,
    required this.initialTeacher,
    required this.currentTheme,
    required this.onSelectTheme,
    required this.onProfilePhotoUpdated,
    required this.onSignOut,
  });

  @override
  ConsumerState<TeacherDashboardScreen> createState() =>
      _TeacherDashboardScreenState();
}

class _TeacherDashboardScreenState
    extends ConsumerState<TeacherDashboardScreen> {
  int _selectedTab = 0; // 0=Classes, 1=Students, 2=Reports, 3=Profile
  String? _selectedClassId;
  String? _openedClassId;
  String? _openedStudentId;
  bool _seeded = false;

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (!_seeded && mounted) {
        _seeded = true;
        ref
            .read(teacherControllerProvider.notifier)
            .seedClasses(widget.initialTeacher.id);
      }
    });
  }

  @override
  Widget build(BuildContext context) {
    final actionState = ref.watch(teacherControllerProvider);
    final controller = ref.read(teacherControllerProvider.notifier);

    final teacher = actionState.overrideTeacher ?? widget.initialTeacher;

    final classesAsync = ref.watch(classesStreamProvider);
    final allStudentsAsync = ref.watch(allStudentsStreamProvider);
    final allRecordsAsync = ref.watch(allRecordsStreamProvider);

    final classes = classesAsync.valueOrNull ?? const <SchoolClass>[];
    final allStudents = allStudentsAsync.valueOrNull ?? const <StudentProfile>[];
    final allRecords = allRecordsAsync.valueOrNull ?? const <AttendanceRecord>[];

    final effectiveSelectedClassId = _selectedClassId ?? classes.firstOrNull?.id;
    final classStudentsAsync = effectiveSelectedClassId != null
        ? ref.watch(classStudentsStreamProvider(effectiveSelectedClassId))
        : const AsyncValue<List<StudentProfile>>.data([]);
    final classRecordsAsync = effectiveSelectedClassId != null
        ? ref.watch(classRecordsStreamProvider(effectiveSelectedClassId))
        : const AsyncValue<List<AttendanceRecord>>.data([]);
    final todaySessionAsync = effectiveSelectedClassId != null
        ? ref.watch(todayClassSessionStreamProvider(effectiveSelectedClassId))
        : const AsyncValue<AttendanceSession?>.data(null);

    final classStudents = classStudentsAsync.valueOrNull ?? const <StudentProfile>[];
    final classRecords = classRecordsAsync.valueOrNull ?? const <AttendanceRecord>[];
    final todaySession = todaySessionAsync.valueOrNull;

    final openedClass =
        classes.where((c) => c.id == _openedClassId).firstOrNull;
    final activeReportClass =
        classes.where((c) => c.id == effectiveSelectedClassId).firstOrNull ??
            classes.firstOrNull;
    final openedStudent =
        [...classStudents, ...allStudents]
            .where((s) => s.id == _openedStudentId)
            .firstOrNull;

    void openThemePicker() => showThemeSwitcherSheet(
          context: context,
          currentTheme: widget.currentTheme,
          onSelectTheme: widget.onSelectTheme,
        );

    void openJuniorEditor({StudentProfile? existing}) {
      showStudentEditorDialog(
        context: context,
        initialStudent: existing,
        classes: classes,
        defaultClass: openedClass,
        juniorOnly: true,
        onSave: (fullName, rollNumber, targetClass, gender) {
          if (existing == null) {
            controller.createJuniorStudent(
              fullName: fullName,
              rollNumber: rollNumber,
              schoolClass: targetClass,
              gender: gender,
            );
          } else {
            controller.updateJuniorStudent(
              studentId: existing.id,
              fullName: fullName,
              rollNumber: rollNumber,
              schoolClass: targetClass,
              gender: gender,
            );
          }
        },
      );
    }

    final isDrillDown = openedClass != null || openedStudent != null;

    Widget mainArea;
    if (openedStudent != null) {
      final studentClass =
          classes.where((c) => c.id == openedStudent.classId).firstOrNull ??
              SchoolClass(
                id: openedStudent.classId,
                name: openedStudent.className,
                level: openedStudent.classLevel,
                section: openedStudent.section,
              );
      final isJuniorStudent = openedStudent.classLevel <= 8;
      mainArea = StudentProfileDetailScreen(
        student: openedStudent,
        allRecords: allRecords.isNotEmpty ? allRecords : classRecords,
        canManageStudent: isJuniorStudent,
        onBack: () => setState(() => _openedStudentId = null),
        onMarkAttendance: (status, method, notes) {
          controller.markStudentAttendance(
            student: openedStudent,
            schoolClass: studentClass,
            status: status,
            method: method,
            teacher: teacher,
            notes: notes,
            showSuccessFeedback: true,
          );
        },
        onEditStudent: isJuniorStudent
            ? () => openJuniorEditor(existing: openedStudent)
            : null,
        onDeleteStudent: isJuniorStudent
            ? () {
                controller.deleteJuniorStudent(openedStudent);
                setState(() => _openedStudentId = null);
              }
            : null,
        onUploadStudentPhoto: isJuniorStudent
            ? (file) => controller.uploadJuniorStudentPhoto(openedStudent, file)
            : null,
      );
    } else if (openedClass != null) {
      mainArea = ClassDetailsScreen(
        schoolClass: openedClass,
        allStudents: classStudents,
        allRecords: classRecords,
        todaySession: todaySession,
        isAdmin: false,
        isBusy: actionState.isBusy,
        onBack: () => setState(() => _openedClassId = null),
        onOpenStudentProfile: (stu) => setState(() => _openedStudentId = stu.id),
        onOpenDailyOtpSession: () =>
            controller.openDailySession(openedClass, teacher),
        onCloseSessionAndAutoAbsent: (sess, stus, recs) =>
            controller.closeSessionAndAutoAbsent(
          session: sess,
          students: stus,
          recordsForDay: recs,
          teacher: teacher,
        ),
        onMarkStudent: (stu, status, method, notes) =>
            controller.markStudentAttendance(
          student: stu,
          schoolClass: openedClass,
          status: status,
          method: method,
          teacher: teacher,
          notes: notes,
        ),
        onAddStudent: () => openJuniorEditor(),
        onEditStudent: (stu) => openJuniorEditor(existing: stu),
        onDeleteStudent: (stu) => controller.deleteJuniorStudent(stu),
        generatedBy: teacher.fullName,
        onExportFeedback: controller.setFeedback,
      );
    } else {
      mainArea = switch (_selectedTab) {
        0 => _TeacherClassesTab(
            classesAsync: classesAsync,
            allStudents: allStudents,
            assignedClassIds: teacher.assignedClassIds.toSet(),
            onOpenClass: (sc) => setState(() {
              _selectedClassId = sc.id;
              _openedClassId = sc.id;
            }),
          ),
        1 => _TeacherAllStudentsTab(
            classes: classes,
            studentsAsync: allStudentsAsync,
            allRecords: allRecords,
            onOpenStudent: (stu) => setState(() {
              _selectedClassId = stu.classId;
              _openedStudentId = stu.id;
            }),
          ),
        2 => activeReportClass == null
            ? Center(
                child: classesAsync.isLoading
                    ? const CircularProgressIndicator()
                    : const Text('No classes available yet.'),
              )
            : _TeacherReportsTab(
                classes: classes,
                schoolClass: activeReportClass,
                students: classStudents,
                records: classRecords,
                teacherName: teacher.fullName,
                isBusy: actionState.isBusy,
                onSelectClass: (sc) =>
                    setState(() => _selectedClassId = sc.id),
                onOpenStudent: (stu) =>
                    setState(() => _openedStudentId = stu.id),
                onArchiveReport: (period, periodKey, present, absent, pct) =>
                    controller.saveReportSnapshot(
                  period: period,
                  periodKey: periodKey,
                  schoolClass: activeReportClass,
                  totalStudents: classStudents.length,
                  present: present,
                  absent: absent,
                  percentage: pct,
                ),
                onExportFeedback: controller.setFeedback,
              ),
        _ => _TeacherProfileTab(
            teacher: teacher,
            classes: classes,
            storageHealth: controller.storageHealth(),
            currentTheme: widget.currentTheme,
            isBusy: actionState.isBusy,
            onOpenTheme: openThemePicker,
            onUploadPhoto: (file) => controller.uploadTeacherPhoto(
              teacher: teacher,
              file: file,
              onPhotoUpdated: widget.onProfilePhotoUpdated,
            ),
            onSignOut: widget.onSignOut,
          ),
      };
    }

    const destinations = [
      (label: 'Classes', icon: Icons.class_outlined),
      (label: 'Students', icon: Icons.groups),
      (label: 'Reports', icon: Icons.assessment),
      (label: 'Profile', icon: Icons.person),
    ];

    return LayoutBuilder(
      builder: (context, constraints) {
        final useRail = constraints.maxWidth >= 700 && !isDrillDown;

        final bodyColumn = AdaptiveConstrainedBody(
          maxWidth: constraints.maxWidth >= 1040 ? 1040 : 760,
          child: Column(
            children: [
              if (actionState.feedback != null)
                Padding(
                  padding:
                      const EdgeInsets.symmetric(horizontal: 16, vertical: 6),
                  child: FeedbackBanner(
                    feedback: actionState.feedback,
                    onDismiss: controller.clearFeedback,
                  ),
                ),
              Expanded(child: mainArea),
            ],
          ),
        );

        return Scaffold(
          appBar: InstituteTopBar(
            title: teacher.fullName,
            subtitle: teacher.subject != null && teacher.subject!.isNotEmpty
                ? 'Teacher • ${teacher.subject}'
                : 'Faculty Portal',
            onOpenThemePicker: openThemePicker,
            onSignOut: widget.onSignOut,
          ),
          bottomNavigationBar: (isDrillDown || useRail)
              ? null
              : NavigationBar(
                  selectedIndex: _selectedTab,
                  onDestinationSelected: (idx) =>
                      setState(() => _selectedTab = idx),
                  destinations: destinations
                      .map((d) => NavigationDestination(
                            icon: Icon(d.icon),
                            label: d.label,
                          ))
                      .toList(),
                ),
          body: SafeArea(
            top: false,
            child: useRail
                ? Row(
                    children: [
                      NavigationRail(
                        selectedIndex: _selectedTab,
                        onDestinationSelected: (idx) =>
                            setState(() => _selectedTab = idx),
                        labelType: NavigationRailLabelType.all,
                        destinations: destinations
                            .map((d) => NavigationRailDestination(
                                  icon: Icon(d.icon),
                                  label: Text(d.label),
                                ))
                            .toList(),
                      ),
                      const VerticalDivider(width: 1),
                      Expanded(child: bodyColumn),
                    ],
                  )
                : bodyColumn,
          ),
        );
      },
    );
  }
}

class _TeacherClassesTab extends StatelessWidget {
  final AsyncValue<List<SchoolClass>> classesAsync;
  final List<StudentProfile> allStudents;
  final Set<String> assignedClassIds;
  final ValueChanged<SchoolClass> onOpenClass;

  const _TeacherClassesTab({
    required this.classesAsync,
    required this.allStudents,
    required this.assignedClassIds,
    required this.onOpenClass,
  });

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    return classesAsync.when(
      loading: () => const Center(child: CircularProgressIndicator()),
      error: (e, _) => Center(
        child: Padding(
          padding: const EdgeInsets.all(24),
          child: Text('$e', style: TextStyle(color: scheme.error)),
        ),
      ),
      data: (classes) {
        final countByClass = <String, int>{};
        for (final s in allStudents) {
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
              'Select any class (Class 1–12) to view students, mark attendance, or manage Junior rosters.',
              style: Theme.of(context)
                  .textTheme
                  .bodySmall
                  ?.copyWith(color: scheme.onSurfaceVariant),
            ),
            const SizedBox(height: 12),
            ...classes.map((sc) {
              final stuCount = countByClass[sc.id] ?? 0;
              final isAssigned = assignedClassIds.contains(sc.id);
              final isOtp = sc.modeEnum == AttendanceMode.otp;

              return Padding(
                padding: const EdgeInsets.only(bottom: 10),
                child: Card(
                  key: Key('teacher_class_card_${sc.id}'),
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
                          const SizedBox(width: 12),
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
                                  '${sc.tierEnum.label} • ${isOtp ? 'Daily OTP' : 'Manual Roll Call'} • $stuCount students${isAssigned ? ' • Assigned' : ''}',
                                  style: Theme.of(context)
                                      .textTheme
                                      .bodySmall
                                      ?.copyWith(color: scheme.onSurfaceVariant),
                                ),
                              ],
                            ),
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
      },
    );
  }
}

class _TeacherAllStudentsTab extends StatefulWidget {
  final List<SchoolClass> classes;
  final AsyncValue<List<StudentProfile>> studentsAsync;
  final List<AttendanceRecord> allRecords;
  final ValueChanged<StudentProfile> onOpenStudent;

  const _TeacherAllStudentsTab({
    required this.classes,
    required this.studentsAsync,
    required this.allRecords,
    required this.onOpenStudent,
  });

  @override
  State<_TeacherAllStudentsTab> createState() => _TeacherAllStudentsTabState();
}

class _TeacherAllStudentsTabState extends State<_TeacherAllStudentsTab> {
  String _searchQuery = '';
  String? _classFilterId;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    return widget.studentsAsync.when(
      loading: () => const Center(child: CircularProgressIndicator()),
      error: (e, _) => Center(
        child: Padding(
          padding: const EdgeInsets.all(24),
          child: Text('$e', style: TextStyle(color: scheme.error)),
        ),
      ),
      data: (students) {
        final recordsByStudent = <String, List<AttendanceRecord>>{};
        for (final rec in widget.allRecords) {
          recordsByStudent.putIfAbsent(rec.studentId, () => []).add(rec);
        }
        final q = _searchQuery.trim().toLowerCase();
        final filtered = students.where((stu) {
          final matchClass =
              _classFilterId == null || stu.classId == _classFilterId;
          final matchSearch = q.isEmpty ||
              stu.fullName.toLowerCase().contains(q) ||
              stu.rollNumber.toLowerCase().contains(q);
          return matchClass && matchSearch;
        }).toList();

        return ListView(
          padding: const EdgeInsets.all(16),
          children: [
            Text(
              'Students Directory (${filtered.length})',
              style: Theme.of(context)
                  .textTheme
                  .titleMedium
                  ?.copyWith(fontWeight: FontWeight.bold),
            ),
            const SizedBox(height: 10),
            TextField(
              key: const Key('teacher_search_student_input'),
              onChanged: (v) => setState(() => _searchQuery = v),
              decoration: const InputDecoration(
                prefixIcon: Icon(Icons.search),
                labelText: 'Search student by name or roll number',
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
                      label: const Text('All Classes'),
                      selected: _classFilterId == null,
                      onSelected: (_) => setState(() => _classFilterId = null),
                    ),
                  ),
                  ...widget.classes.map((sc) {
                    return Padding(
                      padding: const EdgeInsets.only(right: 6),
                      child: ChoiceChip(
                        label: Text(sc.displayTitle),
                        selected: _classFilterId == sc.id,
                        onSelected: (_) =>
                            setState(() => _classFilterId = sc.id),
                      ),
                    );
                  }),
                ],
              ),
            ),
            const SizedBox(height: 12),
            ...filtered.map((stu) {
              final summary = AttendanceAnalytics.summarize(
                recordsByStudent[stu.id] ?? const [],
              );
              return Padding(
                padding: const EdgeInsets.only(bottom: 10),
                child: Card(
                  key: Key('teacher_student_card_${stu.id}'),
                  child: InkWell(
                    borderRadius: BorderRadius.circular(20),
                    onTap: () => widget.onOpenStudent(stu),
                    child: Padding(
                      padding: const EdgeInsets.all(12),
                      child: Row(
                        children: [
                          AvatarView(
                            photoUrl: stu.photoUrl,
                            gender: stu.genderEnum,
                            name: stu.fullName,
                            size: 46,
                          ),
                          const SizedBox(width: 12),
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
                                  '${stu.className} • Sec ${stu.section} • Roll ${stu.rollNumber}',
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
                          if (summary.totalDays > 0)
                            Padding(
                              padding: const EdgeInsets.only(right: 6),
                              child: Text(
                                '${summary.percentage.toInt()}%',
                                style: Theme.of(context)
                                    .textTheme
                                    .titleSmall
                                    ?.copyWith(
                                      fontWeight: FontWeight.bold,
                                      color: !summary.isLowAttendance
                                          ? scheme.tertiary
                                          : scheme.error,
                                    ),
                              ),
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
      },
    );
  }
}

class _TeacherReportsTab extends StatefulWidget {
  final List<SchoolClass> classes;
  final SchoolClass schoolClass;
  final List<StudentProfile> students;
  final List<AttendanceRecord> records;
  final String teacherName;
  final bool isBusy;
  final ValueChanged<SchoolClass> onSelectClass;
  final ValueChanged<StudentProfile> onOpenStudent;
  final void Function(
    ReportPeriod period,
    String periodKey,
    int present,
    int absent,
    double percentage,
  ) onArchiveReport;
  final void Function(bool success, String message) onExportFeedback;

  const _TeacherReportsTab({
    required this.classes,
    required this.schoolClass,
    required this.students,
    required this.records,
    required this.teacherName,
    required this.isBusy,
    required this.onSelectClass,
    required this.onOpenStudent,
    required this.onArchiveReport,
    required this.onExportFeedback,
  });

  @override
  State<_TeacherReportsTab> createState() => _TeacherReportsTabState();
}

class _TeacherReportsTabState extends State<_TeacherReportsTab> {
  ReportPeriod _selectedPeriod = ReportPeriod.daily;
  bool _isExporting = false;

  Future<void> _exportReport({
    required bool asPdf,
    required String periodKey,
    required List<StudentProfile> classStudents,
    required List<AttendanceRecord> filteredRecords,
  }) async {
    setState(() => _isExporting = true);
    try {
      final payload = ReportExportPayload(
        title:
            '${widget.schoolClass.displayTitle} • ${_selectedPeriod.label} Report',
        subtitle: widget.schoolClass.tierEnum.label,
        periodLabel: '${_selectedPeriod.label} ($periodKey)',
        generatedBy: widget.teacherName,
        students: classStudents,
        records: filteredRecords,
        fileSlug: '${widget.schoolClass.id}_${_selectedPeriod.name}',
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
    final weekKeys = DateKeyUtils.lastNDaysKeys(7);

    final classStudents = widget.students
        .where((s) => s.classId == widget.schoolClass.id)
        .toList();
    final classRecords = widget.records
        .where((r) => r.classId == widget.schoolClass.id)
        .toList();

    final filteredRecords = switch (_selectedPeriod) {
      ReportPeriod.daily =>
        classRecords.where((r) => r.dateKey == todayKey).toList(),
      ReportPeriod.weekly =>
        classRecords.where((r) => weekKeys.contains(r.dateKey)).toList(),
      _ => classRecords.where((r) => r.monthKey == monthKey).toList(),
    };
    final periodKey = switch (_selectedPeriod) {
      ReportPeriod.daily => todayKey,
      ReportPeriod.weekly => 'WEEK_$todayKey',
      _ => monthKey,
    };

    final summary = AttendanceAnalytics.summarize(filteredRecords);
    final grouped = <String, List<AttendanceRecord>>{};
    for (final r in filteredRecords) {
      grouped.putIfAbsent(r.studentId, () => []).add(r);
    }
    final leaderboard = AttendanceAnalytics.buildClassLeaderboard(
      students: classStudents,
      records: classRecords,
      limit: 5,
    );

    return ListView(
      padding: const EdgeInsets.all(16),
      children: [
        SingleChildScrollView(
          scrollDirection: Axis.horizontal,
          child: Row(
            children: widget.classes.map((sc) {
              return Padding(
                padding: const EdgeInsets.only(right: 6),
                child: ChoiceChip(
                  label: Text(sc.displayTitle),
                  selected: sc.id == widget.schoolClass.id,
                  onSelected: (_) => widget.onSelectClass(sc),
                ),
              );
            }).toList(),
          ),
        ),
        const SizedBox(height: 10),
        SingleChildScrollView(
          scrollDirection: Axis.horizontal,
          child: Row(
            children: const [
              ReportPeriod.daily,
              ReportPeriod.weekly,
              ReportPeriod.monthly,
            ].map((p) {
              return Padding(
                padding: const EdgeInsets.only(right: 8),
                child: ChoiceChip(
                  key: Key('teacher_report_${p.name}'),
                  label: Text('${p.label} Report'),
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
                Text(
                  '${widget.schoolClass.displayTitle} • ${_selectedPeriod.label} Summary',
                  style: Theme.of(context)
                      .textTheme
                      .titleMedium
                      ?.copyWith(fontWeight: FontWeight.bold),
                ),
                const SizedBox(height: 12),
                Row(
                  children: [
                    AttendancePercentageRing(
                      percentage: summary.percentage,
                      size: 72,
                    ),
                    const SizedBox(width: 12),
                    Expanded(
                      child: StatTile(
                        label: 'Present',
                        value: '${summary.presentDays}',
                        accentColor: scheme.tertiary,
                      ),
                    ),
                    const SizedBox(width: 10),
                    Expanded(
                      child: StatTile(
                        label: 'Absent',
                        value: '${summary.absentDays}',
                        accentColor: scheme.error,
                      ),
                    ),
                  ],
                ),
                const SizedBox(height: 12),
                OutlinedButton.icon(
                  key: const Key('teacher_save_report_button'),
                  style: OutlinedButton.styleFrom(
                    minimumSize: const Size.fromHeight(48),
                  ),
                  onPressed: widget.isBusy
                      ? null
                      : () => widget.onArchiveReport(
                            _selectedPeriod,
                            periodKey,
                            summary.presentDays,
                            summary.absentDays,
                            summary.percentage,
                          ),
                  icon: const Icon(Icons.save, size: 18),
                  label: Text('Save ${_selectedPeriod.label} Report'),
                ),
                const SizedBox(height: 8),
                ExportReportButtonsRow(
                  isBusy: widget.isBusy || _isExporting,
                  onExportPdf: () => _exportReport(
                    asPdf: true,
                    periodKey: periodKey,
                    classStudents: classStudents,
                    filteredRecords: filteredRecords,
                  ),
                  onExportExcel: () => _exportReport(
                    asPdf: false,
                    periodKey: periodKey,
                    classStudents: classStudents,
                    filteredRecords: filteredRecords,
                  ),
                ),
              ],
            ),
          ),
        ),
        const SizedBox(height: 12),
        ClassLeaderboardCard(
          classTitle: widget.schoolClass.displayTitle,
          entries: leaderboard,
          onOpenStudent: widget.onOpenStudent,
        ),
        const SizedBox(height: 12),
        Text(
          'Student Standing (${classStudents.length})',
          style: Theme.of(context)
              .textTheme
              .titleMedium
              ?.copyWith(fontWeight: FontWeight.bold),
        ),
        const SizedBox(height: 10),
        ...classStudents.map((stu) {
          final s = AttendanceAnalytics.summarize(grouped[stu.id] ?? const []);
          return Padding(
            padding: const EdgeInsets.only(bottom: 10),
            child: Card(
              child: InkWell(
                borderRadius: BorderRadius.circular(20),
                onTap: () => widget.onOpenStudent(stu),
                child: Padding(
                  padding: const EdgeInsets.all(12),
                  child: Row(
                    children: [
                      AvatarView(
                        photoUrl: stu.photoUrl,
                        gender: stu.genderEnum,
                        name: stu.fullName,
                        size: 40,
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
                              'Roll ${stu.rollNumber} • Present ${s.presentDays} • Absent ${s.absentDays}',
                              style: Theme.of(context)
                                  .textTheme
                                  .bodySmall
                                  ?.copyWith(color: scheme.onSurfaceVariant),
                            ),
                            if (s.isLowAttendance) ...[
                              const SizedBox(height: 4),
                              LowAttendanceWarningBadge(
                                  percentage: s.percentage),
                            ],
                          ],
                        ),
                      ),
                      Text(
                        '${s.percentage.toInt()}%',
                        style: Theme.of(context)
                            .textTheme
                            .titleMedium
                            ?.copyWith(
                              fontWeight: FontWeight.bold,
                              color: !s.isLowAttendance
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

class _TeacherProfileTab extends StatelessWidget {
  final TeacherUser teacher;
  final List<SchoolClass> classes;
  final StorageHealthStatus storageHealth;
  final ThemeModeOption currentTheme;
  final bool isBusy;
  final VoidCallback onOpenTheme;
  final ValueChanged<XFile> onUploadPhoto;
  final VoidCallback onSignOut;

  const _TeacherProfileTab({
    required this.teacher,
    required this.classes,
    required this.storageHealth,
    required this.currentTheme,
    required this.isBusy,
    required this.onOpenTheme,
    required this.onUploadPhoto,
    required this.onSignOut,
  });

  Future<void> _pickPhoto() async {
    final picker = ImagePicker();
    final picked = await picker.pickImage(source: ImageSource.gallery);
    if (picked != null) {
      onUploadPhoto(picked);
    }
  }

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final classMap = {for (final c in classes) c.id: c};
    final assignedNames = teacher.assignedClassIds
        .map((id) => classMap[id]?.displayTitle)
        .whereType<String>()
        .toList();
    final assignedDisplay = assignedNames.isEmpty
        ? 'All Classes (1–12)'
        : assignedNames.join(', ');

    return ListView(
      padding: const EdgeInsets.all(16),
      children: [
        Card(
          child: Padding(
            padding: const EdgeInsets.all(20),
            child: Column(
              children: [
                InkWell(
                  key: const Key('teacher_self_full_photo_trigger'),
                  borderRadius: BorderRadius.circular(48),
                  onTap: () => showFullPhotoPreviewDialog(
                    context: context,
                    photoUrl: teacher.photoUrl,
                    gender: teacher.genderEnum,
                    name: teacher.fullName,
                    subtitle: teacher.subject != null &&
                            teacher.subject!.isNotEmpty
                        ? 'Teacher • ${teacher.subject}'
                        : teacher.email,
                  ),
                  child: AvatarView(
                    photoUrl: teacher.photoUrl,
                    gender: teacher.genderEnum,
                    name: teacher.fullName,
                    size: 96,
                  ),
                ),
                const SizedBox(height: 10),
                Text(
                  teacher.fullName,
                  style: Theme.of(context)
                      .textTheme
                      .titleLarge
                      ?.copyWith(fontWeight: FontWeight.bold),
                ),
                const SizedBox(height: 4),
                Text(
                  teacher.subject != null && teacher.subject!.isNotEmpty
                      ? '${teacher.subject} • ${teacher.email}'
                      : teacher.email,
                  style: Theme.of(context)
                      .textTheme
                      .bodyMedium
                      ?.copyWith(color: scheme.onSurfaceVariant),
                  textAlign: TextAlign.center,
                ),
                const SizedBox(height: 4),
                Text(
                  'Assigned: $assignedDisplay',
                  style: Theme.of(context)
                      .textTheme
                      .labelMedium
                      ?.copyWith(color: scheme.primary),
                  textAlign: TextAlign.center,
                ),
                const SizedBox(height: 10),
                OutlinedButton.icon(
                  key: const Key('teacher_update_photo_button'),
                  onPressed: isBusy ? null : _pickPhoto,
                  icon: const Icon(Icons.photo_camera, size: 18),
                  label: Text(isBusy ? 'Uploading…' : 'Upload Teacher Photo'),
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
                      'Firebase Storage & Avatars',
                      style: Theme.of(context)
                          .textTheme
                          .titleSmall
                          ?.copyWith(fontWeight: FontWeight.bold),
                    ),
                  ],
                ),
                const SizedBox(height: 10),
                Container(
                  width: double.infinity,
                  padding: const EdgeInsets.all(10),
                  decoration: BoxDecoration(
                    color: scheme.surfaceContainerHighest.withValues(alpha: 0.5),
                    borderRadius: BorderRadius.circular(10),
                  ),
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Text('Bucket: ${storageHealth.bucketName}',
                          style: Theme.of(context).textTheme.labelSmall),
                      const SizedBox(height: 3),
                      Text('Teacher Path: avatars/teachers/${teacher.id}.jpg',
                          style: Theme.of(context).textTheme.labelSmall),
                      const SizedBox(height: 3),
                      Text(
                        storageHealth.avatarFallbackMode,
                        style: Theme.of(context)
                            .textTheme
                            .labelSmall
                            ?.copyWith(color: scheme.onSurfaceVariant),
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
                  'Preferences',
                  style: Theme.of(context)
                      .textTheme
                      .titleMedium
                      ?.copyWith(fontWeight: FontWeight.bold),
                ),
                const SizedBox(height: 10),
                OutlinedButton.icon(
                  style: OutlinedButton.styleFrom(
                    minimumSize: const Size.fromHeight(48),
                  ),
                  onPressed: onOpenTheme,
                  icon: const Icon(Icons.palette_outlined),
                  label: Text('Theme: ${currentTheme.label}'),
                ),
                const SizedBox(height: 10),
                OutlinedButton(
                  key: const Key('teacher_profile_sign_out_button'),
                  style: OutlinedButton.styleFrom(
                    minimumSize: const Size.fromHeight(48),
                    foregroundColor: scheme.error,
                  ),
                  onPressed: onSignOut,
                  child: const Text('Sign Out'),
                ),
              ],
            ),
          ),
        ),
      ],
    );
  }
}
