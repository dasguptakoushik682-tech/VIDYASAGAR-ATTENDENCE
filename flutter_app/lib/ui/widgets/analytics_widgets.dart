import 'package:flutter/material.dart';
import '../../core/utils/date_and_report_utils.dart';
import '../../data/report_exporter.dart';
import '../../models/models.dart';
import 'common_widgets.dart';

class TodayStatusBadge extends StatelessWidget {
  final AttendanceStatus? todayStatus;

  const TodayStatusBadge({super.key, required this.todayStatus});

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final (Color bg, Color fg, String label) = switch (todayStatus) {
      AttendanceStatus.present => (
          scheme.tertiaryContainer,
          scheme.onTertiaryContainer,
          '✅ Present Today',
        ),
      AttendanceStatus.absent => (
          scheme.errorContainer,
          scheme.onErrorContainer,
          '❌ Absent Today',
        ),
      null => (
          scheme.surfaceContainerHighest,
          scheme.onSurfaceVariant,
          '⏳ Not Marked Today',
        ),
    };

    return Container(
      key: const Key('today_status_badge'),
      padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 5),
      decoration: BoxDecoration(
        color: bg,
        borderRadius: BorderRadius.circular(50),
      ),
      child: Text(
        label,
        style: Theme.of(context).textTheme.labelMedium?.copyWith(
              color: fg,
              fontWeight: FontWeight.bold,
            ),
      ),
    );
  }
}

class LowAttendanceWarningBadge extends StatelessWidget {
  final double? percentage;

  const LowAttendanceWarningBadge({super.key, this.percentage});

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final label = percentage != null
        ? '⚠ Low Attendance (${percentage!.toInt()}%)'
        : '⚠ Low Attendance';

    return Container(
      key: const Key('low_attendance_badge'),
      padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 4),
      decoration: BoxDecoration(
        color: scheme.errorContainer,
        borderRadius: BorderRadius.circular(50),
      ),
      child: Text(
        label,
        style: Theme.of(context).textTheme.labelSmall?.copyWith(
              color: scheme.onErrorContainer,
              fontWeight: FontWeight.bold,
            ),
      ),
    );
  }
}

class LowAttendanceWarningBanner extends StatelessWidget {
  final double percentage;
  final int presentDays;
  final int totalDays;

  const LowAttendanceWarningBanner({
    super.key,
    required this.percentage,
    required this.presentDays,
    required this.totalDays,
  });

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    return Card(
      key: const Key('low_attendance_banner'),
      color: scheme.errorContainer,
      child: Padding(
        padding: const EdgeInsets.all(14),
        child: Row(
          children: [
            Icon(Icons.warning_amber, color: scheme.error),
            const SizedBox(width: 10),
            Expanded(
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(
                    '⚠ Low Attendance',
                    style: Theme.of(context).textTheme.titleSmall?.copyWith(
                          color: scheme.onErrorContainer,
                          fontWeight: FontWeight.bold,
                        ),
                  ),
                  const SizedBox(height: 2),
                  Text(
                    'Current attendance is ${percentage.toInt()}% ($presentDays/$totalDays days) — below the ${AttendanceAnalytics.lowAttendanceThreshold.toInt()}% minimum requirement.',
                    style: Theme.of(context).textTheme.bodySmall?.copyWith(
                          color: scheme.onErrorContainer,
                        ),
                  ),
                ],
              ),
            ),
          ],
        ),
      ),
    );
  }
}

class ClassLeaderboardCard extends StatelessWidget {
  final String classTitle;
  final List<LeaderboardEntry> entries;
  final ValueChanged<StudentProfile>? onOpenStudent;

  const ClassLeaderboardCard({
    super.key,
    required this.classTitle,
    required this.entries,
    this.onOpenStudent,
  });

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    return Card(
      key: const Key('class_leaderboard_card'),
      child: Padding(
        padding: const EdgeInsets.all(16),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Row(
              children: [
                Icon(Icons.emoji_events, color: scheme.secondary),
                const SizedBox(width: 8),
                Expanded(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Text(
                        'Top Attendance Students',
                        style: Theme.of(context)
                            .textTheme
                            .titleMedium
                            ?.copyWith(fontWeight: FontWeight.bold),
                      ),
                      Text(
                        classTitle,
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
            const SizedBox(height: 10),
            if (entries.isEmpty)
              Container(
                width: double.infinity,
                padding: const EdgeInsets.all(14),
                decoration: BoxDecoration(
                  color: scheme.surfaceContainerHighest.withValues(alpha: 0.5),
                  borderRadius: BorderRadius.circular(10),
                ),
                child: Text(
                  'Leaderboard appears once attendance is recorded in $classTitle.',
                  style: Theme.of(context)
                      .textTheme
                      .bodySmall
                      ?.copyWith(color: scheme.onSurfaceVariant),
                ),
              )
            else
              ...entries.map((entry) {
                final (Color rankBg, Color rankFg) = switch (entry.rank) {
                  1 => (scheme.secondaryContainer, scheme.onSecondaryContainer),
                  2 => (scheme.primaryContainer, scheme.onPrimaryContainer),
                  3 => (scheme.tertiaryContainer, scheme.onTertiaryContainer),
                  _ => (scheme.surfaceContainerHighest, scheme.onSurfaceVariant),
                };

                return Padding(
                  padding: const EdgeInsets.only(bottom: 8),
                  child: Material(
                    color: scheme.surfaceContainerHighest.withValues(alpha: 0.35),
                    borderRadius: BorderRadius.circular(14),
                    child: InkWell(
                      borderRadius: BorderRadius.circular(14),
                      onTap: onOpenStudent == null
                          ? null
                          : () => onOpenStudent!(entry.student),
                      child: Padding(
                        padding: const EdgeInsets.symmetric(
                            horizontal: 12, vertical: 10),
                        child: Row(
                          children: [
                            Container(
                              width: 30,
                              height: 30,
                              decoration: BoxDecoration(
                                color: rankBg,
                                shape: BoxShape.circle,
                              ),
                              alignment: Alignment.center,
                              child: Text(
                                '#${entry.rank}',
                                style: Theme.of(context)
                                    .textTheme
                                    .labelMedium
                                    ?.copyWith(
                                      color: rankFg,
                                      fontWeight: FontWeight.bold,
                                    ),
                              ),
                            ),
                            const SizedBox(width: 10),
                            AvatarView(
                              photoUrl: entry.student.photoUrl,
                              gender: entry.student.genderEnum,
                              name: entry.student.fullName,
                              size: 38,
                            ),
                            const SizedBox(width: 10),
                            Expanded(
                              child: Column(
                                crossAxisAlignment: CrossAxisAlignment.start,
                                children: [
                                  Text(
                                    entry.student.fullName,
                                    style: Theme.of(context)
                                        .textTheme
                                        .titleSmall
                                        ?.copyWith(
                                            fontWeight: FontWeight.w600),
                                  ),
                                  Text(
                                    'Roll ${entry.student.rollNumber} • ${entry.presentDays}/${entry.totalDays} days',
                                    style: Theme.of(context)
                                        .textTheme
                                        .bodySmall
                                        ?.copyWith(
                                            color: scheme.onSurfaceVariant),
                                  ),
                                ],
                              ),
                            ),
                            Text(
                              '${entry.percentage.toInt()}%',
                              style: Theme.of(context)
                                  .textTheme
                                  .titleMedium
                                  ?.copyWith(
                                    fontWeight: FontWeight.bold,
                                    color: entry.percentage >= 75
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
        ),
      ),
    );
  }
}

class ExportReportButtonsRow extends StatelessWidget {
  final VoidCallback onExportPdf;
  final VoidCallback onExportExcel;
  final bool isBusy;

  const ExportReportButtonsRow({
    super.key,
    required this.onExportPdf,
    required this.onExportExcel,
    required this.isBusy,
  });

  @override
  Widget build(BuildContext context) {
    return Row(
      children: [
        Expanded(
          child: OutlinedButton.icon(
            key: const Key('export_pdf_button'),
            onPressed: isBusy ? null : onExportPdf,
            style: OutlinedButton.styleFrom(
                minimumSize: const Size.fromHeight(48)),
            icon: const Icon(Icons.picture_as_pdf, size: 18),
            label: const Text('Export PDF'),
          ),
        ),
        const SizedBox(width: 8),
        Expanded(
          child: OutlinedButton.icon(
            key: const Key('export_excel_button'),
            onPressed: isBusy ? null : onExportExcel,
            style: OutlinedButton.styleFrom(
                minimumSize: const Size.fromHeight(48)),
            icon: const Icon(Icons.table_view, size: 18),
            label: const Text('Export Excel'),
          ),
        ),
      ],
    );
  }
}

Future<void> showReportExportDialog({
  required BuildContext context,
  required GeneratedReportFile generated,
  required void Function(bool success, String message) onStatusMessage,
}) {
  return showDialog<void>(
    context: context,
    builder: (ctx) {
      final scheme = Theme.of(ctx).colorScheme;
      final sizeKb = (generated.sizeBytes / 1024).floor().clamp(1, 999999);
      return AlertDialog(
        title: Text('${generated.format.label} Report Ready'),
        content: Column(
          mainAxisSize: MainAxisSize.min,
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Text(
              generated.fileName,
              style: Theme.of(ctx)
                  .textTheme
                  .titleSmall
                  ?.copyWith(fontWeight: FontWeight.w600),
            ),
            const SizedBox(height: 8),
            Text(
              'Size: $sizeKb KB. Save directly to device files or share via email/messaging.',
              style: Theme.of(ctx)
                  .textTheme
                  .bodySmall
                  ?.copyWith(color: scheme.onSurfaceVariant),
            ),
          ],
        ),
        actions: [
          TextButton(
            onPressed: () => Navigator.of(ctx).pop(),
            child: const Text('Close'),
          ),
          Builder(
            builder: (btnCtx) => OutlinedButton.icon(
              onPressed: () async {
                final box = btnCtx.findRenderObject() as RenderBox?;
                final origin = box == null
                    ? null
                    : box.localToGlobal(Offset.zero) & box.size;
                Navigator.of(ctx).pop();
                await ReportExporter.shareGeneratedFile(
                  generated,
                  sharePositionOrigin: origin,
                );
              },
              icon: const Icon(Icons.share, size: 18),
              label: const Text('Share'),
            ),
          ),
          FilledButton.icon(
            onPressed: () async {
              try {
                await ReportExporter.saveGeneratedFileToDevice(generated);
                if (ctx.mounted) Navigator.of(ctx).pop();
                onStatusMessage(
                  true,
                  '${generated.format.label} report saved: ${generated.fileName}',
                );
              } catch (e) {
                onStatusMessage(false, 'Failed to save report: $e');
              }
            },
            icon: const Icon(Icons.download, size: 18),
            label: Text(generated.filePath == null ? 'Download' : 'Save to Device'),
          ),
        ],
      );
    },
  );
}

Future<void> showFullPhotoPreviewDialog({
  required BuildContext context,
  required String? photoUrl,
  required Gender gender,
  required String name,
  required String subtitle,
}) {
  final fallbackAsset = gender == Gender.female
      ? 'assets/images/img_avatar_female.jpg'
      : 'assets/images/img_avatar_male.jpg';
  final dataBytes = decodeDataPhotoBytes(photoUrl);

  return showDialog<void>(
    context: context,
    builder: (ctx) {
      final scheme = Theme.of(ctx).colorScheme;
      final label = dataBytes != null
          ? 'Uploaded Profile Photo (Cloud Synced)'
          : (photoUrl != null &&
                  photoUrl.trim().isNotEmpty &&
                  !photoUrl.startsWith('data:'))
              ? 'Uploaded Firebase Storage Photo'
              : 'Auto-generated ${gender.label} Avatar';

      return AlertDialog(
        title: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Text(name, style: const TextStyle(fontWeight: FontWeight.bold)),
            Text(
              subtitle,
              style: Theme.of(ctx)
                  .textTheme
                  .bodySmall
                  ?.copyWith(color: scheme.onSurfaceVariant),
            ),
          ],
        ),
        content: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            Container(
              width: 220,
              height: 220,
              decoration: BoxDecoration(
                borderRadius: BorderRadius.circular(20),
                color: scheme.surfaceContainerHighest,
                border: Border.all(color: scheme.primary, width: 2),
              ),
              clipBehavior: Clip.antiAlias,
              child: dataBytes != null
                  ? Image.memory(
                      dataBytes,
                      fit: BoxFit.cover,
                      errorBuilder: (_, __, ___) =>
                          Image.asset(fallbackAsset, fit: BoxFit.cover),
                    )
                  : (photoUrl != null &&
                          photoUrl.trim().isNotEmpty &&
                          !photoUrl.startsWith('data:'))
                      ? Image.network(
                          photoUrl,
                          fit: BoxFit.cover,
                          errorBuilder: (_, __, ___) =>
                              Image.asset(fallbackAsset, fit: BoxFit.cover),
                        )
                      : Image.asset(fallbackAsset, fit: BoxFit.cover),
            ),
            const SizedBox(height: 10),
            Text(
              label,
              textAlign: TextAlign.center,
              style: Theme.of(ctx)
                  .textTheme
                  .labelMedium
                  ?.copyWith(color: scheme.onSurfaceVariant),
            ),
          ],
        ),
        actions: [
          TextButton(
            onPressed: () => Navigator.of(ctx).pop(),
            child: const Text('Close'),
          ),
        ],
      );
    },
  );
}
