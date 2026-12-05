import 'package:flutter/material.dart';
import 'package:image_picker/image_picker.dart';
import '../../core/utils/date_and_report_utils.dart';
import '../../models/models.dart';
import '../widgets/analytics_widgets.dart';
import '../widgets/common_widgets.dart';
import 'admin_dialogs.dart';

class StudentProfileDetailScreen extends StatelessWidget {
  final StudentProfile student;
  final List<AttendanceRecord> allRecords;
  final bool canManageStudent;
  final VoidCallback onBack;
  final void Function(
    AttendanceStatus status,
    AttendanceMethod method,
    String? notes,
  ) onMarkAttendance;
  final VoidCallback? onEditStudent;
  final VoidCallback? onDeleteStudent;
  final ValueChanged<XFile>? onUploadStudentPhoto;

  const StudentProfileDetailScreen({
    super.key,
    required this.student,
    required this.allRecords,
    required this.canManageStudent,
    required this.onBack,
    required this.onMarkAttendance,
    this.onEditStudent,
    this.onDeleteStudent,
    this.onUploadStudentPhoto,
  });

  Future<void> _pickPhoto(BuildContext context) async {
    final picker = ImagePicker();
    final picked = await picker.pickImage(source: ImageSource.gallery);
    if (picked != null) {
      onUploadStudentPhoto?.call(picked);
    }
  }

  Future<void> _confirmDelete(BuildContext context) async {
    final confirmed = await showDialog<bool>(
      context: context,
      builder: (ctx) => AlertDialog(
        title: const Text('Delete Student?'),
        content: Text(
          'Remove ${student.fullName} (Roll ${student.rollNumber}) from ${student.className} • Section ${student.section}?',
        ),
        actions: [
          TextButton(
            onPressed: () => Navigator.of(ctx).pop(false),
            child: const Text('Cancel'),
          ),
          FilledButton(
            key: const Key('confirm_delete_student_button'),
            style: FilledButton.styleFrom(
              backgroundColor: Theme.of(ctx).colorScheme.error,
            ),
            onPressed: () => Navigator.of(ctx).pop(true),
            child: const Text('Delete'),
          ),
        ],
      ),
    );
    if (confirmed == true) {
      onDeleteStudent?.call();
    }
  }

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final todayKey = DateKeyUtils.todayKey();
    final studentRecords = allRecords
        .where((r) => r.studentId == student.id)
        .toList()
      ..sort((a, b) => b.dateKey.compareTo(a.dateKey));

    final todayRecord =
        studentRecords.where((r) => r.dateKey == todayKey).firstOrNull;
    final summary = AttendanceAnalytics.summarize(studentRecords);
    final recordByDate = {for (final rec in studentRecords) rec.dateKey: rec};

    return PopScope(
      canPop: false,
      onPopInvokedWithResult: (didPop, _) {
        if (!didPop) onBack();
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
                    key: const Key('student_profile_back_button'),
                    tooltip: 'Back',
                    onPressed: onBack,
                    icon: const Icon(Icons.arrow_back),
                  ),
                  Expanded(
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Text(
                          'Student Profile',
                          style: Theme.of(context)
                              .textTheme
                              .titleMedium
                              ?.copyWith(fontWeight: FontWeight.bold),
                        ),
                        Text(
                          '${student.className} • Section ${student.section}',
                          style: Theme.of(context)
                              .textTheme
                              .bodySmall
                              ?.copyWith(color: scheme.onSurfaceVariant),
                        ),
                      ],
                    ),
                  ),
                  if (canManageStudent && onUploadStudentPhoto != null)
                    IconButton(
                      key: const Key('profile_upload_photo_button'),
                      tooltip: 'Upload photo for ${student.fullName}',
                      onPressed: () => _pickPhoto(context),
                      icon: const Icon(Icons.photo_camera),
                    ),
                  if (canManageStudent && onEditStudent != null)
                    IconButton(
                      key: const Key('profile_edit_student_button'),
                      tooltip: 'Edit ${student.fullName}',
                      onPressed: onEditStudent,
                      icon: const Icon(Icons.edit),
                    ),
                  if (canManageStudent && onDeleteStudent != null)
                    IconButton(
                      key: const Key('profile_delete_student_button'),
                      tooltip: 'Delete ${student.fullName}',
                      onPressed: () => _confirmDelete(context),
                      icon: Icon(Icons.delete, color: scheme.error),
                    ),
                ],
              ),
            ),
          ),
          Expanded(
            child: ListView(
              padding: const EdgeInsets.all(16),
              children: [
                Card(
                  color: scheme.primary,
                  shape: RoundedRectangleBorder(
                    borderRadius: BorderRadius.circular(20),
                  ),
                  child: Padding(
                    padding: const EdgeInsets.all(18),
                    child: Row(
                      children: [
                        InkWell(
                          key: const Key('profile_full_photo_trigger'),
                          borderRadius: BorderRadius.circular(16),
                          onTap: () => showFullPhotoPreviewDialog(
                            context: context,
                            photoUrl: student.photoUrl,
                            gender: student.genderEnum,
                            name: student.fullName,
                            subtitle:
                                '${student.className} • Section ${student.section} • Roll ${student.rollNumber}',
                          ),
                          child: Column(
                            children: [
                              AvatarView(
                                photoUrl: student.photoUrl,
                                gender: student.genderEnum,
                                name: student.fullName,
                                size: 84,
                              ),
                              const SizedBox(height: 4),
                              Row(
                                mainAxisSize: MainAxisSize.min,
                                children: [
                                  Icon(
                                    Icons.zoom_in,
                                    size: 14,
                                    color: scheme.secondaryContainer,
                                  ),
                                  const SizedBox(width: 3),
                                  Text(
                                    'Full Photo',
                                    style: Theme.of(context)
                                        .textTheme
                                        .labelSmall
                                        ?.copyWith(
                                          color: scheme.secondaryContainer,
                                        ),
                                  ),
                                ],
                              ),
                            ],
                          ),
                        ),
                        const SizedBox(width: 16),
                        Expanded(
                          child: Column(
                            crossAxisAlignment: CrossAxisAlignment.start,
                            children: [
                              Text(
                                student.fullName,
                                style: Theme.of(context)
                                    .textTheme
                                    .titleLarge
                                    ?.copyWith(
                                      color: scheme.onPrimary,
                                      fontWeight: FontWeight.bold,
                                    ),
                              ),
                              const SizedBox(height: 4),
                              Text(
                                '${student.className} • Section ${student.section}',
                                style: Theme.of(context)
                                    .textTheme
                                    .bodyMedium
                                    ?.copyWith(
                                      color: scheme.onPrimary
                                          .withValues(alpha: 0.88),
                                    ),
                              ),
                              const SizedBox(height: 2),
                              Text(
                                'Roll No: ${student.rollNumber} • Gender: ${student.genderEnum.label}',
                                style: Theme.of(context)
                                    .textTheme
                                    .labelMedium
                                    ?.copyWith(
                                      color: scheme.secondaryContainer,
                                    ),
                              ),
                              const SizedBox(height: 6),
                              TodayStatusBadge(
                                todayStatus: todayRecord?.statusEnum,
                              ),
                            ],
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
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Row(
                          mainAxisAlignment: MainAxisAlignment.spaceBetween,
                          children: [
                            Expanded(
                              child: Row(
                                children: [
                                  Icon(Icons.today, color: scheme.primary),
                                  const SizedBox(width: 8),
                                  Expanded(
                                    child: Column(
                                      crossAxisAlignment:
                                          CrossAxisAlignment.start,
                                      children: [
                                        Text(
                                          "Today's Attendance Status",
                                          style: Theme.of(context)
                                              .textTheme
                                              .titleMedium
                                              ?.copyWith(
                                                fontWeight: FontWeight.bold,
                                              ),
                                        ),
                                        Text(
                                          DateKeyUtils.formatDisplayDate(
                                              todayKey),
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
                                ],
                              ),
                            ),
                            TodayStatusBadge(
                              todayStatus: todayRecord?.statusEnum,
                            ),
                          ],
                        ),
                        if (todayRecord != null) ...[
                          const SizedBox(height: 10),
                          Text(
                            'Recorded via ${todayRecord.methodEnum.label} by ${todayRecord.markedByName}${todayRecord.notes != null && todayRecord.notes!.trim().isNotEmpty ? ' • Note: ${todayRecord.notes}' : ''}',
                            style: Theme.of(context)
                                .textTheme
                                .bodySmall
                                ?.copyWith(color: scheme.onSurfaceVariant),
                          ),
                        ],
                        const SizedBox(height: 12),
                        Row(
                          children: [
                            Expanded(
                              child: FilledButton.icon(
                                key: const Key('profile_mark_present_button'),
                                style: FilledButton.styleFrom(
                                  minimumSize: const Size.fromHeight(48),
                                  backgroundColor: todayRecord?.statusEnum ==
                                          AttendanceStatus.present
                                      ? scheme.tertiary
                                      : scheme.tertiaryContainer,
                                  foregroundColor: todayRecord?.statusEnum ==
                                          AttendanceStatus.present
                                      ? scheme.onTertiary
                                      : scheme.onTertiaryContainer,
                                ),
                                onPressed: () {
                                  final method =
                                      (student.isSenior || todayRecord != null)
                                          ? AttendanceMethod.override
                                          : AttendanceMethod.manual;
                                  onMarkAttendance(
                                      AttendanceStatus.present, method, null);
                                },
                                icon: const Icon(Icons.check, size: 18),
                                label: const Text('Present'),
                              ),
                            ),
                            const SizedBox(width: 8),
                            Expanded(
                              child: FilledButton.icon(
                                key: const Key('profile_mark_absent_button'),
                                style: FilledButton.styleFrom(
                                  minimumSize: const Size.fromHeight(48),
                                  backgroundColor: todayRecord?.statusEnum ==
                                          AttendanceStatus.absent
                                      ? scheme.error
                                      : scheme.errorContainer,
                                  foregroundColor: todayRecord?.statusEnum ==
                                          AttendanceStatus.absent
                                      ? scheme.onError
                                      : scheme.onErrorContainer,
                                ),
                                onPressed: () {
                                  final method =
                                      (student.isSenior || todayRecord != null)
                                          ? AttendanceMethod.override
                                          : AttendanceMethod.manual;
                                  onMarkAttendance(
                                      AttendanceStatus.absent, method, null);
                                },
                                icon: const Icon(Icons.close, size: 18),
                                label: const Text('Absent'),
                              ),
                            ),
                          ],
                        ),
                        const SizedBox(height: 8),
                        OutlinedButton.icon(
                          key: const Key('profile_override_note_button'),
                          style: OutlinedButton.styleFrom(
                            minimumSize: const Size.fromHeight(48),
                          ),
                          onPressed: () => showOverrideAttendanceDialog(
                            context: context,
                            student: student,
                            onConfirm: (status, notes) => onMarkAttendance(
                              status,
                              AttendanceMethod.override,
                              notes,
                            ),
                          ),
                          icon: const Icon(Icons.edit, size: 18),
                          label: const Text('Override with Note / Reason'),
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
                          'Attendance Statistics',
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
                              size: 84,
                            ),
                            const SizedBox(width: 14),
                            Expanded(
                              child: Column(
                                crossAxisAlignment: CrossAxisAlignment.start,
                                children: [
                                  Row(
                                    children: [
                                      Expanded(
                                        child: StatTile(
                                          label: 'Present Days',
                                          value: '${summary.presentDays}',
                                          accentColor: scheme.tertiary,
                                        ),
                                      ),
                                      const SizedBox(width: 8),
                                      Expanded(
                                        child: StatTile(
                                          label: 'Absent Days',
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
                                        ?.copyWith(
                                          color: scheme.onSurfaceVariant,
                                        ),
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
                AttendanceCalendarCard(recordByDate: recordByDate),
                const SizedBox(height: 14),
                Text(
                  'Attendance History (${studentRecords.length})',
                  style: Theme.of(context)
                      .textTheme
                      .titleMedium
                      ?.copyWith(fontWeight: FontWeight.bold),
                ),
                const SizedBox(height: 10),
                if (studentRecords.isEmpty)
                  Container(
                    padding: const EdgeInsets.all(20),
                    decoration: BoxDecoration(
                      color:
                          scheme.surfaceContainerHighest.withValues(alpha: 0.5),
                      borderRadius: BorderRadius.circular(14),
                    ),
                    child: Text(
                      'No attendance records recorded for ${student.fullName} yet.',
                      textAlign: TextAlign.center,
                      style: Theme.of(context).textTheme.bodyMedium,
                    ),
                  )
                else
                  ...studentRecords.map((rec) {
                    return Padding(
                      padding: const EdgeInsets.only(bottom: 8),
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
                                      DateKeyUtils.formatDisplayDate(
                                          rec.dateKey),
                                      style: Theme.of(context)
                                          .textTheme
                                          .titleSmall
                                          ?.copyWith(
                                            fontWeight: FontWeight.w600,
                                          ),
                                    ),
                                    Text(
                                      '${rec.methodEnum.label} • By ${rec.markedByName}',
                                      style: Theme.of(context)
                                          .textTheme
                                          .bodySmall
                                          ?.copyWith(
                                            color: scheme.onSurfaceVariant,
                                          ),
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
            ),
          ),
        ],
      ),
    );
  }
}
