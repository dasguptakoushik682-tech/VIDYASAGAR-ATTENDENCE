import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:image_picker/image_picker.dart';
import '../../core/utils/date_and_report_utils.dart';
import '../../models/models.dart';
import '../../providers/app_providers.dart';
import '../widgets/analytics_widgets.dart';
import '../widgets/common_widgets.dart';

class StudentDashboardScreen extends ConsumerStatefulWidget {
  final StudentProfile initialStudent;
  final ThemeModeOption currentTheme;
  final ValueChanged<ThemeModeOption> onSelectTheme;
  final VoidCallback onProfilePhotoUpdated;
  final VoidCallback onSignOut;

  const StudentDashboardScreen({
    super.key,
    required this.initialStudent,
    required this.currentTheme,
    required this.onSelectTheme,
    required this.onProfilePhotoUpdated,
    required this.onSignOut,
  });

  @override
  ConsumerState<StudentDashboardScreen> createState() =>
      _StudentDashboardScreenState();
}

class _StudentDashboardScreenState
    extends ConsumerState<StudentDashboardScreen> {
  int _selectedTab = 0;

  @override
  Widget build(BuildContext context) {
    final actionState = ref.watch(studentControllerProvider);
    final controller = ref.read(studentControllerProvider.notifier);

    final classmatesAsync =
        ref.watch(classStudentsStreamProvider(widget.initialStudent.classId));
    final recordsAsync =
        ref.watch(studentRecordsStreamProvider(widget.initialStudent.id));
    final sessionAsync =
        ref.watch(todayClassSessionStreamProvider(widget.initialStudent.classId));

    final classmatesList = classmatesAsync.valueOrNull ?? const <StudentProfile>[];
    final studentFromStream = classmatesList
        .where((s) => s.id == widget.initialStudent.id)
        .firstOrNull;
    final student =
        actionState.overrideProfile ?? studentFromStream ?? widget.initialStudent;

    void openThemePicker() => showThemeSwitcherSheet(
          context: context,
          currentTheme: widget.currentTheme,
          onSelectTheme: widget.onSelectTheme,
        );

    final destinations = const [
      (label: 'Home', icon: Icons.home),
      (label: 'Reports', icon: Icons.calendar_month),
      (label: 'Classmates', icon: Icons.groups),
      (label: 'Profile', icon: Icons.person),
    ];

    return LayoutBuilder(
      builder: (context, constraints) {
        final useRail = constraints.maxWidth >= 700;

        final bodyContent = AdaptiveConstrainedBody(
          maxWidth: constraints.maxWidth >= 1040 ? 920 : 680,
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
              Expanded(
                child: switch (_selectedTab) {
                  0 => _StudentHomeTab(
                      student: student,
                      records: recordsAsync.valueOrNull ?? const [],
                      todaySession: sessionAsync.valueOrNull,
                      isSubmitting: actionState.isSubmitting,
                      otpDiagnostics: actionState.otpDiagnostics,
                      onSubmitOtp: (otp) => controller.submitOtp(student, otp),
                    ),
                  1 => _StudentReportsTab(
                      recordsAsync: recordsAsync,
                    ),
                  2 => _StudentClassmatesTab(
                      student: student,
                      classmatesAsync: classmatesAsync,
                    ),
                  _ => _StudentProfileTab(
                      student: student,
                      records: recordsAsync.valueOrNull ?? const [],
                      currentTheme: widget.currentTheme,
                      isUploading: actionState.isSubmitting,
                      onOpenTheme: openThemePicker,
                      onUploadPhoto: (file) => controller.uploadPhoto(
                        student: student,
                        file: file,
                        onPhotoUpdated: widget.onProfilePhotoUpdated,
                      ),
                      onSignOut: widget.onSignOut,
                    ),
                },
              ),
            ],
          ),
        );

        return Scaffold(
          appBar: InstituteTopBar(
            title: student.fullName,
            subtitle:
                '${student.className} • Sec ${student.section} • Roll ${student.rollNumber}',
            onOpenThemePicker: openThemePicker,
            onSignOut: widget.onSignOut,
          ),
          bottomNavigationBar: useRail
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
                      Expanded(child: bodyContent),
                    ],
                  )
                : bodyContent,
          ),
        );
      },
    );
  }
}

class _StudentHomeTab extends StatefulWidget {
  final StudentProfile student;
  final List<AttendanceRecord> records;
  final AttendanceSession? todaySession;
  final bool isSubmitting;
  final OtpSubmissionDiagnostics? otpDiagnostics;
  final ValueChanged<String> onSubmitOtp;

  const _StudentHomeTab({
    required this.student,
    required this.records,
    required this.todaySession,
    required this.isSubmitting,
    required this.otpDiagnostics,
    required this.onSubmitOtp,
  });

  @override
  State<_StudentHomeTab> createState() => _StudentHomeTabState();
}

class _StudentHomeTabState extends State<_StudentHomeTab> {
  final _otpController = TextEditingController();
  bool _showDiagnostics = false;

  @override
  void dispose() {
    _otpController.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final summary = AttendanceAnalytics.summarize(widget.records);
    final todayKey = DateKeyUtils.todayKey();
    final todayRecord =
        widget.records.where((r) => r.dateKey == todayKey).firstOrNull;
    final nowMs = DateTime.now().millisecondsSinceEpoch;
    final active = widget.todaySession?.activeNow(todayKey, nowMs) == true;
    final sessionClosed =
        widget.todaySession?.statusEnum == SessionStatus.closed;

    final diag = widget.otpDiagnostics ??
        OtpSubmissionDiagnostics(
          studentUid: widget.student.userId.isEmpty
              ? widget.student.id
              : widget.student.userId,
          studentRole: 'STUDENT',
          studentClass:
              '${widget.student.className} • Sec ${widget.student.section} (${widget.student.classId})',
          activeOtpSession: widget.todaySession != null
              ? '${widget.todaySession!.id} (status=${widget.todaySession!.status}, mode=${widget.todaySession!.attendanceMode})'
              : '${widget.student.classId}_$todayKey (Waiting)',
          firestoreWriteResult: todayRecord != null
              ? 'RECORDED (${todayRecord.method})'
              : 'READY',
          securityRuleMatch: 'attendance_records/{recordId} allow get, create',
          permissionFailureReason: 'None',
        );

    return ListView(
      padding: const EdgeInsets.all(16),
      children: [
        Card(
          color: scheme.primary,
          shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(20)),
          child: Padding(
            padding: const EdgeInsets.all(18),
            child: Row(
              children: [
                AvatarView(
                  photoUrl: widget.student.photoUrl,
                  gender: widget.student.genderEnum,
                  name: widget.student.fullName,
                  size: 64,
                ),
                const SizedBox(width: 14),
                Expanded(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Text(
                        widget.student.fullName,
                        style: Theme.of(context).textTheme.titleLarge?.copyWith(
                              color: scheme.onPrimary,
                              fontWeight: FontWeight.bold,
                            ),
                      ),
                      const SizedBox(height: 3),
                      Text(
                        '${widget.student.className} • Section ${widget.student.section}',
                        style: Theme.of(context).textTheme.bodyMedium?.copyWith(
                              color: scheme.onPrimary.withValues(alpha: 0.85),
                            ),
                      ),
                      const SizedBox(height: 3),
                      Text(
                        'Roll No: ${widget.student.rollNumber}',
                        style:
                            Theme.of(context).textTheme.labelMedium?.copyWith(
                                  color: scheme.secondaryContainer,
                                ),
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
          elevation: 2,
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
                          Icon(Icons.pin, color: scheme.primary),
                          const SizedBox(width: 8),
                          Expanded(
                            child: Text(
                              'Today • ${DateKeyUtils.formatDisplayDate(todayKey)}',
                              style: Theme.of(context)
                                  .textTheme
                                  .titleMedium
                                  ?.copyWith(fontWeight: FontWeight.bold),
                            ),
                          ),
                        ],
                      ),
                    ),
                    TodayStatusBadge(todayStatus: todayRecord?.statusEnum),
                  ],
                ),
                const SizedBox(height: 12),
                if (todayRecord != null)
                  Container(
                    padding: const EdgeInsets.all(12),
                    decoration: BoxDecoration(
                      color: scheme.tertiaryContainer.withValues(alpha: 0.7),
                      borderRadius: BorderRadius.circular(14),
                    ),
                    child: Row(
                      children: [
                        Icon(Icons.check_circle, color: scheme.tertiary),
                        const SizedBox(width: 10),
                        Expanded(
                          child: Text(
                            'Recorded as ${todayRecord.statusEnum.label} via ${todayRecord.methodEnum.label}.',
                            style: Theme.of(context).textTheme.bodyMedium,
                          ),
                        ),
                      ],
                    ),
                  )
                else if (widget.student.isSenior) ...[
                  Text(
                    active
                        ? "Your teacher has opened today's OTP session. Enter the 4-digit code shown on the board."
                        : sessionClosed
                            ? "Today's attendance session is closed. Contact your teacher for manual override if needed."
                            : "Waiting for your teacher to generate today's 4-digit classroom OTP.",
                    style: Theme.of(context)
                        .textTheme
                        .bodySmall
                        ?.copyWith(color: scheme.onSurfaceVariant),
                  ),
                  const SizedBox(height: 12),
                  TextField(
                    key: const Key('student_otp_input'),
                    controller: _otpController,
                    onChanged: (_) => setState(() {}),
                    keyboardType: TextInputType.number,
                    inputFormatters: [
                      FilteringTextInputFormatter.digitsOnly,
                      LengthLimitingTextInputFormatter(4),
                    ],
                    decoration: const InputDecoration(
                      labelText: '4-Digit Classroom OTP',
                      border: OutlineInputBorder(),
                    ),
                  ),
                  const SizedBox(height: 12),
                  FilledButton(
                    key: const Key('student_submit_otp_button'),
                    style: FilledButton.styleFrom(
                      minimumSize: const Size.fromHeight(50),
                    ),
                    onPressed:
                        !widget.isSubmitting && _otpController.text.length == 4
                            ? () => widget.onSubmitOtp(_otpController.text)
                            : null,
                    child: widget.isSubmitting
                        ? Row(
                            mainAxisSize: MainAxisSize.min,
                            children: [
                              SizedBox(
                                width: 20,
                                height: 20,
                                child: CircularProgressIndicator(
                                  strokeWidth: 2,
                                  color: scheme.onPrimary,
                                ),
                              ),
                              const SizedBox(width: 8),
                              const Text('Verifying OTP…'),
                            ],
                          )
                        : const Text('Submit Daily OTP'),
                  ),
                ] else
                  Container(
                    width: double.infinity,
                    padding: const EdgeInsets.all(12),
                    decoration: BoxDecoration(
                      color: scheme.secondaryContainer.withValues(alpha: 0.65),
                      borderRadius: BorderRadius.circular(14),
                    ),
                    child: Text(
                      'Junior Class (${widget.student.className}): Attendance is marked directly by your class teacher.',
                      style: Theme.of(context).textTheme.bodyMedium?.copyWith(
                            color: scheme.onSecondaryContainer,
                          ),
                    ),
                  ),
                if (widget.student.isSenior) ...[
                  const SizedBox(height: 8),
                  TextButton(
                    key: const Key('toggle_otp_diagnostics_button'),
                    onPressed: () =>
                        setState(() => _showDiagnostics = !_showDiagnostics),
                    child: Text(
                      _showDiagnostics
                          ? 'Hide OTP Diagnostics'
                          : 'Show OTP Diagnostics',
                    ),
                  ),
                  if (_showDiagnostics)
                    Container(
                      key: const Key('otp_diagnostics_panel'),
                      width: double.infinity,
                      padding: const EdgeInsets.all(12),
                      decoration: BoxDecoration(
                        color:
                            scheme.surfaceContainerHighest.withValues(alpha: 0.6),
                        borderRadius: BorderRadius.circular(14),
                      ),
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          Text('Student UID: ${diag.studentUid}',
                              style: Theme.of(context).textTheme.labelSmall),
                          const SizedBox(height: 4),
                          Text('Student Role: ${diag.studentRole}',
                              style: Theme.of(context).textTheme.labelSmall),
                          const SizedBox(height: 4),
                          Text('Student Class: ${diag.studentClass}',
                              style: Theme.of(context).textTheme.labelSmall),
                          const SizedBox(height: 4),
                          Text('Active OTP Session: ${diag.activeOtpSession}',
                              style: Theme.of(context).textTheme.labelSmall),
                          const SizedBox(height: 4),
                          Text(
                              'Firestore Write Result: ${diag.firestoreWriteResult}',
                              style: Theme.of(context).textTheme.labelSmall),
                          const SizedBox(height: 4),
                          Text('Security Rule Match: ${diag.securityRuleMatch}',
                              style: Theme.of(context).textTheme.labelSmall),
                          const SizedBox(height: 4),
                          Text(
                            'Permission Failure Reason: ${diag.permissionFailureReason}',
                            style: Theme.of(context).textTheme.labelSmall,
                          ),
                        ],
                      ),
                    ),
                ],
              ],
            ),
          ),
        ),
        if (summary.isLowAttendance) ...[
          const SizedBox(height: 14),
          LowAttendanceWarningBanner(
            percentage: summary.percentage,
            presentDays: summary.presentDays,
            totalDays: summary.totalDays,
          ),
        ],
        const SizedBox(height: 14),
        Card(
          elevation: 2,
          child: Padding(
            padding: const EdgeInsets.all(18),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(
                  'Attendance Overview',
                  style: Theme.of(context)
                      .textTheme
                      .titleMedium
                      ?.copyWith(fontWeight: FontWeight.bold),
                ),
                const SizedBox(height: 14),
                Row(
                  children: [
                    AttendancePercentageRing(percentage: summary.percentage),
                    const SizedBox(width: 16),
                    Expanded(
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          Row(
                            children: [
                              Expanded(
                                child: StatTile(
                                  label: 'Present',
                                  value: '${summary.presentDays}',
                                  accentColor: scheme.tertiary,
                                ),
                              ),
                              const SizedBox(width: 8),
                              Expanded(
                                child: StatTile(
                                  label: 'Absent',
                                  value: '${summary.absentDays}',
                                  accentColor: scheme.error,
                                ),
                              ),
                            ],
                          ),
                          const SizedBox(height: 8),
                          Text(
                            'Total recorded school days: ${summary.totalDays}',
                            style: Theme.of(context)
                                .textTheme
                                .bodySmall
                                ?.copyWith(color: scheme.onSurfaceVariant),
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
      ],
    );
  }
}

class _StudentReportsTab extends StatefulWidget {
  final AsyncValue<List<AttendanceRecord>> recordsAsync;

  const _StudentReportsTab({required this.recordsAsync});

  @override
  State<_StudentReportsTab> createState() => _StudentReportsTabState();
}

class _StudentReportsTabState extends State<_StudentReportsTab> {
  String _selectedMode = 'MONTHLY';

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    return widget.recordsAsync.when(
      loading: () => const Center(child: CircularProgressIndicator()),
      error: (e, _) => Center(
        child: Padding(
          padding: const EdgeInsets.all(24),
          child: Text('$e', style: TextStyle(color: scheme.error)),
        ),
      ),
      data: (records) {
        final todayKey = DateKeyUtils.todayKey();
        final monthKey = DateKeyUtils.currentMonthKey();
        final yearKey = DateKeyUtils.currentYearKey();

        final filteredRecords = switch (_selectedMode) {
          'DAILY' => records.where((r) => r.dateKey == todayKey).toList(),
          'MONTHLY' => records.where((r) => r.monthKey == monthKey).toList(),
          'YEARLY' => records.where((r) => r.yearKey == yearKey).toList(),
          _ => records,
        };
        final summary = AttendanceAnalytics.summarize(filteredRecords);
        final recordByDate = {for (final rec in records) rec.dateKey: rec};

        return ListView(
          padding: const EdgeInsets.all(16),
          children: [
            SingleChildScrollView(
              scrollDirection: Axis.horizontal,
              child: Row(
                children: const [
                  ('DAILY', 'Daily'),
                  ('MONTHLY', 'Monthly'),
                  ('YEARLY', 'Yearly'),
                  ('ALL', 'All'),
                ].map((pair) {
                  final (key, label) = pair;
                  return Padding(
                    padding: const EdgeInsets.only(right: 8),
                    child: ChoiceChip(
                      key: Key('student_report_filter_${key.toLowerCase()}'),
                      label: Text(label),
                      selected: _selectedMode == key,
                      onSelected: (_) => setState(() => _selectedMode = key),
                    ),
                  );
                }).toList(),
              ),
            ),
            const SizedBox(height: 12),
            Card(
              child: Padding(
                padding: const EdgeInsets.all(16),
                child: Row(
                  children: [
                    AttendancePercentageRing(
                      percentage: summary.percentage,
                      size: 72,
                    ),
                    const SizedBox(width: 14),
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
              ),
            ),
            if (summary.isLowAttendance) ...[
              const SizedBox(height: 12),
              LowAttendanceWarningBanner(
                percentage: summary.percentage,
                presentDays: summary.presentDays,
                totalDays: summary.totalDays,
              ),
            ],
            const SizedBox(height: 12),
            AttendanceCalendarCard(recordByDate: recordByDate),
            const SizedBox(height: 12),
            Text(
              'Attendance History (${filteredRecords.length})',
              style: Theme.of(context)
                  .textTheme
                  .titleMedium
                  ?.copyWith(fontWeight: FontWeight.bold),
            ),
            const SizedBox(height: 10),
            if (filteredRecords.isEmpty)
              Container(
                padding: const EdgeInsets.all(20),
                decoration: BoxDecoration(
                  color: scheme.surfaceContainerHighest.withValues(alpha: 0.5),
                  borderRadius: BorderRadius.circular(14),
                ),
                child: const Text(
                  'No attendance records for this period yet.',
                  textAlign: TextAlign.center,
                ),
              )
            else
              ...filteredRecords.map((rec) {
                return Padding(
                  padding: const EdgeInsets.only(bottom: 10),
                  child: Card(
                    child: Padding(
                      padding: const EdgeInsets.all(14),
                      child: Row(
                        children: [
                          Expanded(
                            child: Column(
                              crossAxisAlignment: CrossAxisAlignment.start,
                              children: [
                                Text(
                                  DateKeyUtils.formatDisplayDate(rec.dateKey),
                                  style: Theme.of(context)
                                      .textTheme
                                      .titleSmall
                                      ?.copyWith(fontWeight: FontWeight.w600),
                                ),
                                Text(
                                  '${rec.methodEnum.label} • By ${rec.markedByName}',
                                  style: Theme.of(context)
                                      .textTheme
                                      .bodySmall
                                      ?.copyWith(
                                          color: scheme.onSurfaceVariant),
                                ),
                                if (rec.notes != null &&
                                    rec.notes!.trim().isNotEmpty)
                                  Text(
                                    rec.notes!,
                                    style: Theme.of(context)
                                        .textTheme
                                        .bodySmall
                                        ?.copyWith(color: scheme.secondary),
                                  ),
                              ],
                            ),
                          ),
                          StatusPill(status: rec.statusEnum),
                        ],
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

class _StudentClassmatesTab extends StatelessWidget {
  final StudentProfile student;
  final AsyncValue<List<StudentProfile>> classmatesAsync;

  const _StudentClassmatesTab({
    required this.student,
    required this.classmatesAsync,
  });

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    return classmatesAsync.when(
      loading: () => const Center(child: CircularProgressIndicator()),
      error: (e, _) => Center(
        child: Padding(
          padding: const EdgeInsets.all(24),
          child: Text('$e', style: TextStyle(color: scheme.error)),
        ),
      ),
      data: (list) {
        return ListView(
          padding: const EdgeInsets.all(16),
          children: [
            Text(
              '${student.className} • Section ${student.section} Classmates (${list.length})',
              style: Theme.of(context)
                  .textTheme
                  .titleMedium
                  ?.copyWith(fontWeight: FontWeight.bold),
            ),
            const SizedBox(height: 4),
            Text(
              'Privacy protected: Only students in your class are visible here.',
              style: Theme.of(context)
                  .textTheme
                  .bodySmall
                  ?.copyWith(color: scheme.onSurfaceVariant),
            ),
            const SizedBox(height: 12),
            ...list.map((classmate) {
              final isMe = classmate.id == student.id;
              return Padding(
                padding: const EdgeInsets.only(bottom: 10),
                child: Card(
                  color: isMe
                      ? scheme.primaryContainer.withValues(alpha: 0.55)
                      : scheme.surface,
                  child: Padding(
                    padding: const EdgeInsets.all(12),
                    child: Row(
                      children: [
                        AvatarView(
                          photoUrl: classmate.photoUrl,
                          gender: classmate.genderEnum,
                          name: classmate.fullName,
                          size: 46,
                        ),
                        const SizedBox(width: 12),
                        Expanded(
                          child: Column(
                            crossAxisAlignment: CrossAxisAlignment.start,
                            children: [
                              Text(
                                isMe
                                    ? '${classmate.fullName} (You)'
                                    : classmate.fullName,
                                style: Theme.of(context)
                                    .textTheme
                                    .titleSmall
                                    ?.copyWith(fontWeight: FontWeight.w600),
                              ),
                              Text(
                                'Roll No: ${classmate.rollNumber} • ${classmate.genderEnum.label}',
                                style: Theme.of(context)
                                    .textTheme
                                    .bodySmall
                                    ?.copyWith(color: scheme.onSurfaceVariant),
                              ),
                            ],
                          ),
                        ),
                      ],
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

class _StudentProfileTab extends StatelessWidget {
  final StudentProfile student;
  final List<AttendanceRecord> records;
  final ThemeModeOption currentTheme;
  final bool isUploading;
  final VoidCallback onOpenTheme;
  final ValueChanged<XFile> onUploadPhoto;
  final VoidCallback onSignOut;

  const _StudentProfileTab({
    required this.student,
    required this.records,
    required this.currentTheme,
    required this.isUploading,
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
    final todayKey = DateKeyUtils.todayKey();
    final todayRecord = records.where((r) => r.dateKey == todayKey).firstOrNull;
    final summary = AttendanceAnalytics.summarize(records);

    return ListView(
      padding: const EdgeInsets.all(16),
      children: [
        Card(
          child: Padding(
            padding: const EdgeInsets.all(20),
            child: Column(
              children: [
                InkWell(
                  key: const Key('student_self_full_photo_trigger'),
                  borderRadius: BorderRadius.circular(48),
                  onTap: () => showFullPhotoPreviewDialog(
                    context: context,
                    photoUrl: student.photoUrl,
                    gender: student.genderEnum,
                    name: student.fullName,
                    subtitle:
                        '${student.className} • Section ${student.section} • Roll ${student.rollNumber}',
                  ),
                  child: AvatarView(
                    photoUrl: student.photoUrl,
                    gender: student.genderEnum,
                    name: student.fullName,
                    size: 96,
                  ),
                ),
                const SizedBox(height: 10),
                Text(
                  student.fullName,
                  style: Theme.of(context)
                      .textTheme
                      .titleLarge
                      ?.copyWith(fontWeight: FontWeight.bold),
                ),
                const SizedBox(height: 4),
                Text(
                  '${student.className} • Section ${student.section} • Roll ${student.rollNumber}',
                  style: Theme.of(context)
                      .textTheme
                      .bodyMedium
                      ?.copyWith(color: scheme.onSurfaceVariant),
                  textAlign: TextAlign.center,
                ),
                const SizedBox(height: 8),
                TodayStatusBadge(todayStatus: todayRecord?.statusEnum),
                const SizedBox(height: 10),
                OutlinedButton.icon(
                  key: const Key('student_update_photo_button'),
                  onPressed: isUploading ? null : _pickPhoto,
                  icon: const Icon(Icons.photo_camera, size: 18),
                  label: Text(
                    isUploading ? 'Uploading…' : 'Upload Profile Photo',
                  ),
                ),
              ],
            ),
          ),
        ),
        if (summary.isLowAttendance) ...[
          const SizedBox(height: 14),
          LowAttendanceWarningBanner(
            percentage: summary.percentage,
            presentDays: summary.presentDays,
            totalDays: summary.totalDays,
          ),
        ],
        const SizedBox(height: 14),
        Card(
          child: Padding(
            padding: const EdgeInsets.all(16),
            child: Row(
              children: [
                AttendancePercentageRing(
                  percentage: summary.percentage,
                  size: 72,
                ),
                const SizedBox(width: 14),
                Expanded(
                  child: StatTile(
                    label: 'Present Days',
                    value: '${summary.presentDays}',
                    accentColor: scheme.tertiary,
                  ),
                ),
                const SizedBox(width: 10),
                Expanded(
                  child: StatTile(
                    label: 'Absent Days',
                    value: '${summary.absentDays}',
                    accentColor: scheme.error,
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
                  key: const Key('profile_sign_out_button'),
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
