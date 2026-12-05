import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import '../../core/utils/date_and_report_utils.dart';
import '../../models/models.dart';
import '../../providers/app_providers.dart';
import '../widgets/common_widgets.dart';
import 'admin_dialogs.dart';
import 'admin_overview_and_tabs.dart';
import 'admin_reports_settings_tabs.dart';
import 'class_details_screen.dart';
import 'role_management_screen.dart';
import 'student_profile_detail_screen.dart';

enum _AdminTab {
  overview('Dashboard', Icons.analytics),
  classes('Classes', Icons.class_outlined),
  students('Students', Icons.groups),
  teachers('Teachers', Icons.badge),
  reports('Reports', Icons.assessment),
  settings('Settings', Icons.settings),
  roles('Role Management', Icons.admin_panel_settings);

  final String label;
  final IconData icon;
  const _AdminTab(this.label, this.icon);
}

class AdminDashboardScreen extends ConsumerStatefulWidget {
  final AdminUser initialAdmin;
  final ThemeModeOption currentTheme;
  final ValueChanged<ThemeModeOption> onSelectTheme;
  final ValueChanged<FactoryResetDiagnostics> onFactoryResetComplete;
  final VoidCallback onSignOut;

  const AdminDashboardScreen({
    super.key,
    required this.initialAdmin,
    required this.currentTheme,
    required this.onSelectTheme,
    required this.onFactoryResetComplete,
    required this.onSignOut,
  });

  @override
  ConsumerState<AdminDashboardScreen> createState() =>
      _AdminDashboardScreenState();
}

class _AdminDashboardScreenState extends ConsumerState<AdminDashboardScreen> {
  int _selectedTab = 0;
  String? _openedClassId;
  String? _openedStudentId;
  bool _initialized = false;

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (!_initialized && mounted) {
        _initialized = true;
        ref
            .read(adminControllerProvider.notifier)
            .initializeAdminSetup(widget.initialAdmin.id);
      }
    });
  }

  @override
  Widget build(BuildContext context) {
    final actionState = ref.watch(adminControllerProvider);
    final controller = ref.read(adminControllerProvider.notifier);

    final admins = ref.watch(allAdminsStreamProvider).valueOrNull ?? const <AdminUser>[];
    final classes = ref.watch(classesStreamProvider).valueOrNull ?? const <SchoolClass>[];
    final students = ref.watch(allStudentsStreamProvider).valueOrNull ?? const <StudentProfile>[];
    final teachers = ref.watch(allTeachersStreamProvider).valueOrNull ?? const <TeacherUser>[];
    final records = ref.watch(allRecordsStreamProvider).valueOrNull ?? const <AttendanceRecord>[];
    final sessions = ref.watch(allSessionsStreamProvider).valueOrNull ?? const <AttendanceSession>[];

    final admin = admins.where((a) => a.id == widget.initialAdmin.id).firstOrNull ??
        widget.initialAdmin;
    final openedClass = classes.where((c) => c.id == _openedClassId).firstOrNull;
    final openedStudent =
        students.where((s) => s.id == _openedStudentId).firstOrNull;
    final isDrillDown = openedClass != null || openedStudent != null;
    final currentTab = _AdminTab.values[_selectedTab];

    void openThemePicker() => showThemeSwitcherSheet(
          context: context,
          currentTheme: widget.currentTheme,
          onSelectTheme: widget.onSelectTheme,
        );

    void openClassEditor({SchoolClass? existing}) {
      showClassEditorDialog(
        context: context,
        initialClass: existing,
        teachers: teachers,
        onSave: (name, level, section, teacherIds) {
          if (existing == null) {
            controller.createClass(name, level, section, teacherIds);
          } else {
            controller.updateClass(
                existing.id, name, level, section, teacherIds);
          }
        },
      );
    }

    void openStudentEditor({StudentProfile? existing}) {
      showStudentEditorDialog(
        context: context,
        initialStudent: existing,
        classes: classes,
        defaultClass: openedClass,
        juniorOnly: false,
        onSave: (name, roll, cls, gender) {
          if (existing == null) {
            controller.createStudent(name, roll, cls, gender);
          } else {
            controller.updateStudent(existing.id, name, roll, cls, gender);
          }
        },
      );
    }

    void openTeacherEditor({TeacherUser? existing}) {
      showTeacherEditorDialog(
        context: context,
        initialTeacher: existing,
        classes: classes,
        onSaveNew: (name, email, subject, gender, classIds) =>
            controller.createTeacher(name, email, subject, gender, classIds),
        onUpdateAssignments: (tid, classIds) =>
            controller.assignTeacherClasses(tid, classIds),
      );
    }

    Widget? fab;
    if (!isDrillDown) {
      fab = switch (currentTab) {
        _AdminTab.classes => FloatingActionButton(
            key: const Key('admin_add_class_fab'),
            tooltip: 'Create class',
            onPressed: () => openClassEditor(),
            child: const Icon(Icons.add),
          ),
        _AdminTab.students => FloatingActionButton(
            key: const Key('admin_add_student_fab'),
            tooltip: 'Add student',
            onPressed: () => openStudentEditor(),
            child: const Icon(Icons.add),
          ),
        _AdminTab.teachers => FloatingActionButton(
            key: const Key('admin_add_teacher_fab'),
            tooltip: 'Add teacher',
            onPressed: () => openTeacherEditor(),
            child: const Icon(Icons.add),
          ),
        _ => null,
      };
    }

    Widget contentArea;
    if (openedStudent != null) {
      final studentClass =
          classes.where((c) => c.id == openedStudent.classId).firstOrNull ??
              SchoolClass(
                id: openedStudent.classId,
                name: openedStudent.className,
                level: openedStudent.classLevel,
                section: openedStudent.section,
              );
      contentArea = StudentProfileDetailScreen(
        student: openedStudent,
        allRecords: records,
        canManageStudent: true,
        onBack: () => setState(() => _openedStudentId = null),
        onMarkAttendance: (status, method, notes) {
          controller.markStudentAttendance(
            student: openedStudent,
            schoolClass: studentClass,
            status: status,
            method: method,
            admin: admin,
            notes: notes,
            showSuccessFeedback: true,
          );
        },
        onEditStudent: () => openStudentEditor(existing: openedStudent),
        onDeleteStudent: () {
          controller.deleteStudent(openedStudent.id);
          setState(() => _openedStudentId = null);
        },
        onUploadStudentPhoto: (file) =>
            controller.uploadStudentPhoto(openedStudent, file),
      );
    } else if (openedClass != null) {
      final todayKey = DateKeyUtils.todayKey();
      final todaySession = sessions
          .where((s) => s.classId == openedClass.id && s.dateKey == todayKey)
          .firstOrNull;
      contentArea = ClassDetailsScreen(
        schoolClass: openedClass,
        allStudents: students,
        allRecords: records,
        todaySession: todaySession,
        isAdmin: true,
        isBusy: actionState.isBusy,
        onBack: () => setState(() => _openedClassId = null),
        onOpenStudentProfile: (stu) =>
            setState(() => _openedStudentId = stu.id),
        onOpenDailyOtpSession: () =>
            controller.openDailySession(openedClass, admin),
        onCloseSessionAndAutoAbsent: (sess, stus, recs) =>
            controller.closeSessionAndAutoAbsent(
          session: sess,
          students: stus,
          recordsForDay: recs,
          admin: admin,
        ),
        onMarkStudent: (stu, status, method, notes) =>
            controller.markStudentAttendance(
          student: stu,
          schoolClass: openedClass,
          status: status,
          method: method,
          admin: admin,
          notes: notes,
        ),
        onAddStudent: () => openStudentEditor(),
        onEditStudent: (stu) => openStudentEditor(existing: stu),
        onDeleteStudent: (stu) => controller.deleteStudent(stu.id),
        generatedBy: admin.fullName,
        onExportFeedback: controller.setFeedback,
      );
    } else {
      contentArea = switch (currentTab) {
        _AdminTab.overview => AdminOverviewTab(
            adminName: admin.fullName,
            classes: classes,
            students: students,
            teachers: teachers,
            records: records,
            storageHealth: controller.storageHealth(),
            isBusy: actionState.isBusy,
            auditReport: actionState.auditReport,
            onOpenClass: (sc) => setState(() => _openedClassId = sc.id),
            onOpenStudent: (stu) => setState(() => _openedStudentId = stu.id),
            onSaveReport: (period, periodKey, present, absent, pct) =>
                controller.saveReportSnapshot(
              period: period,
              periodKey: periodKey,
              classId: 'ALL',
              className: 'All Classes',
              totalStudents: students.length,
              presentCount: present,
              absentCount: absent,
              percentage: pct,
            ),
            onRunAudit: (purge) => controller.runDatabaseAudit(
              purgeSampleAndTestData: purge,
              admin: admin,
            ),
            onExportFeedback: controller.setFeedback,
          ),
        _AdminTab.classes => AdminClassesTab(
            classes: classes,
            students: students,
            onOpenClass: (sc) => setState(() => _openedClassId = sc.id),
            onEdit: (sc) => openClassEditor(existing: sc),
            onDelete: (sc) => controller.deleteClass(sc.id),
          ),
        _AdminTab.students => AdminStudentsTab(
            students: students,
            classes: classes,
            records: records,
            onOpenStudent: (stu) => setState(() => _openedStudentId = stu.id),
            onEdit: (stu) => openStudentEditor(existing: stu),
            onDelete: (stu) => controller.deleteStudent(stu.id),
            onOverride: (stu) => showOverrideAttendanceDialog(
              context: context,
              student: stu,
              onConfirm: (status, notes) => controller.overrideStudentAttendance(
                student: stu,
                admin: admin,
                status: status,
                notes: notes,
              ),
            ),
          ),
        _AdminTab.teachers => AdminTeachersTab(
            teachers: teachers,
            classes: classes,
            isBusy: actionState.isBusy,
            onAssign: (t) => openTeacherEditor(existing: t),
            onUploadPhoto: (t, file) => controller.uploadTeacherPhoto(t, file),
            onDelete: (t) => controller.deleteTeacher(t.id),
          ),
        _AdminTab.reports => AdminReportsTab(
            adminName: admin.fullName,
            classes: classes,
            students: students,
            records: records,
            isBusy: actionState.isBusy,
            onOpenClass: (sc) => setState(() => _openedClassId = sc.id),
            onOpenStudent: (stu) => setState(() => _openedStudentId = stu.id),
            onSaveReport: (period, periodKey, present, absent, pct) =>
                controller.saveReportSnapshot(
              period: period,
              periodKey: periodKey,
              classId: 'ALL',
              className: 'All Classes',
              totalStudents: students.length,
              presentCount: present,
              absentCount: absent,
              percentage: pct,
            ),
            onExportFeedback: controller.setFeedback,
          ),
        _AdminTab.settings => AdminSettingsTab(
            admin: admin,
            students: students,
            teachers: teachers,
            storageHealth: controller.storageHealth(),
            currentTheme: widget.currentTheme,
            isBusy: actionState.isBusy,
            auditReport: actionState.auditReport,
            onOpenThemePicker: openThemePicker,
            onRunAudit: (purge) => controller.runDatabaseAudit(
              purgeSampleAndTestData: purge,
              admin: admin,
            ),
            onPerformFactoryReset: (code) => controller.performFactoryReset(
              admin: admin,
              accessCode: code,
              onResetComplete: widget.onFactoryResetComplete,
            ),
            onSignOut: widget.onSignOut,
          ),
        _AdminTab.roles => AdminRoleManagementTab(
            currentAdminId: admin.id,
            admins: admins,
            teachers: teachers,
            students: students,
            isBusy: actionState.isBusy,
            onAddAdmin: (name, email) => controller.addAdmin(name, email),
            onRemoveAdmin: (target) => controller.removeAdmin(target, admin),
            onDemoteAdminToTeacher: (target, gender, subject) =>
                controller.demoteAdminToTeacher(
              target,
              admin,
              gender: gender,
              subject: subject,
            ),
            onPromoteTeacherToAdmin: (teacher) =>
                controller.promoteTeacherToAdmin(teacher),
            onRemoveTeacher: (teacher) => controller.deleteTeacher(teacher.id),
            onPromoteStudentToTeacher: (stu, email, subject) =>
                controller.promoteStudentToTeacher(
              stu,
              emailOverride: email,
              subject: subject,
            ),
          ),
      };
    }

    const bottomTabs = [
      _AdminTab.overview,
      _AdminTab.classes,
      _AdminTab.students,
      _AdminTab.teachers,
      _AdminTab.roles,
    ];
    final currentBottomIdx = bottomTabs.indexOf(currentTab);

    return LayoutBuilder(
      builder: (context, constraints) {
        final useRail = constraints.maxWidth >= 720 && !isDrillDown;

        final bodyColumn = AdaptiveConstrainedBody(
          maxWidth: constraints.maxWidth >= 1100 ? 1140 : 820,
          child: Column(
            children: [
              if (!isDrillDown && !useRail)
                SingleChildScrollView(
                  scrollDirection: Axis.horizontal,
                  padding:
                      const EdgeInsets.symmetric(horizontal: 16, vertical: 6),
                  child: Row(
                    children: _AdminTab.values.map((tab) {
                      final idx = _AdminTab.values.indexOf(tab);
                      return Padding(
                        padding: const EdgeInsets.only(right: 8),
                        child: FilterChip(
                          key: Key('admin_section_chip_${tab.name}'),
                          avatar: Icon(tab.icon, size: 18),
                          label: Text(tab.label),
                          selected: _selectedTab == idx,
                          onSelected: (_) =>
                              setState(() => _selectedTab = idx),
                        ),
                      );
                    }).toList(),
                  ),
                ),
              if (actionState.feedback != null)
                Padding(
                  padding:
                      const EdgeInsets.symmetric(horizontal: 16, vertical: 6),
                  child: FeedbackBanner(
                    feedback: actionState.feedback,
                    onDismiss: controller.clearFeedback,
                  ),
                ),
              Expanded(child: contentArea),
            ],
          ),
        );

        return Scaffold(
          appBar: InstituteTopBar(
            title: 'Admin Command Center',
            subtitle: '${admin.fullName} • Vidyasagar Institute',
            onOpenThemePicker: openThemePicker,
            onSignOut: widget.onSignOut,
          ),
          floatingActionButton: fab,
          bottomNavigationBar: (isDrillDown || useRail)
              ? null
              : NavigationBar(
                  selectedIndex:
                      currentBottomIdx >= 0 ? currentBottomIdx : 0,
                  onDestinationSelected: (idx) {
                    final targetTab = bottomTabs[idx];
                    setState(() =>
                        _selectedTab = _AdminTab.values.indexOf(targetTab));
                  },
                  destinations: bottomTabs.map((tab) {
                    final shortLabel =
                        tab == _AdminTab.roles ? 'Roles' : tab.label;
                    return NavigationDestination(
                      icon: Icon(tab.icon),
                      label: shortLabel,
                    );
                  }).toList(),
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
                        destinations: _AdminTab.values
                            .map((tab) => NavigationRailDestination(
                                  icon: Icon(tab.icon),
                                  label: Text(tab == _AdminTab.roles
                                      ? 'Roles'
                                      : tab.label),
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
