import 'dart:convert';
import 'dart:math' as math;
import 'dart:typed_data';
import 'package:flutter/material.dart';
import 'package:table_calendar/table_calendar.dart';
import '../../models/models.dart';

Uint8List? decodeDataPhotoBytes(String? photoUrl) {
  if (photoUrl == null || !photoUrl.startsWith('data:image/')) return null;
  try {
    final commaIdx = photoUrl.indexOf(',');
    if (commaIdx <= 0 || commaIdx >= photoUrl.length - 1) return null;
    final b64 = photoUrl.substring(commaIdx + 1);
    return base64Decode(b64);
  } catch (_) {
    return null;
  }
}

class AvatarView extends StatelessWidget {
  final String? photoUrl;
  final Gender gender;
  final String name;
  final double size;

  const AvatarView({
    super.key,
    required this.photoUrl,
    required this.gender,
    required this.name,
    this.size = 48,
  });

  String get _fallbackAsset => gender == Gender.female
      ? 'assets/images/img_avatar_female.jpg'
      : 'assets/images/img_avatar_male.jpg';

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final dataBytes = decodeDataPhotoBytes(photoUrl);

    Widget imageChild;
    if (dataBytes != null) {
      imageChild = Image.memory(
        dataBytes,
        fit: BoxFit.cover,
        semanticLabel: 'Profile photo of $name',
        errorBuilder: (_, __, ___) =>
            Image.asset(_fallbackAsset, fit: BoxFit.cover),
      );
    } else if (photoUrl != null &&
        photoUrl!.trim().isNotEmpty &&
        !photoUrl!.startsWith('data:')) {
      imageChild = Image.network(
        photoUrl!,
        fit: BoxFit.cover,
        semanticLabel: 'Profile photo of $name',
        errorBuilder: (_, __, ___) =>
            Image.asset(_fallbackAsset, fit: BoxFit.cover),
      );
    } else {
      imageChild = Image.asset(
        _fallbackAsset,
        fit: BoxFit.cover,
        semanticLabel: '${gender.label} avatar for $name',
      );
    }

    return Container(
      width: size,
      height: size,
      decoration: BoxDecoration(
        shape: BoxShape.circle,
        color: scheme.surfaceContainerHighest,
        border: Border.all(
          color: scheme.outline.withValues(alpha: 0.5),
          width: 1.5,
        ),
      ),
      child: ClipOval(child: imageChild),
    );
  }
}

class AttendancePercentageRing extends StatelessWidget {
  final double percentage;
  final double size;
  final double strokeWidth;

  const AttendancePercentageRing({
    super.key,
    required this.percentage,
    this.size = 84,
    this.strokeWidth = 9,
  });

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final clamped = percentage.clamp(0.0, 100.0);
    final progressColor = clamped >= 75
        ? scheme.tertiary
        : clamped >= 50
            ? scheme.secondary
            : scheme.error;

    return SizedBox(
      width: size,
      height: size,
      child: Stack(
        alignment: Alignment.center,
        children: [
          CustomPaint(
            size: Size(size, size),
            painter: _RingPainter(
              trackColor: scheme.surfaceContainerHighest,
              progressColor: progressColor,
              percentage: clamped,
              strokeWidth: strokeWidth,
            ),
          ),
          Text(
            '${clamped.toInt()}%',
            style: Theme.of(context).textTheme.titleMedium?.copyWith(
                  fontWeight: FontWeight.bold,
                ),
          ),
        ],
      ),
    );
  }
}

class _RingPainter extends CustomPainter {
  final Color trackColor;
  final Color progressColor;
  final double percentage;
  final double strokeWidth;

  _RingPainter({
    required this.trackColor,
    required this.progressColor,
    required this.percentage,
    required this.strokeWidth,
  });

  @override
  void paint(Canvas canvas, Size size) {
    final center = Offset(size.width / 2, size.height / 2);
    final radius = (size.width - strokeWidth) / 2;
    final trackPaint = Paint()
      ..color = trackColor
      ..style = PaintingStyle.stroke
      ..strokeWidth = strokeWidth
      ..strokeCap = StrokeCap.round;
    final progressPaint = Paint()
      ..color = progressColor
      ..style = PaintingStyle.stroke
      ..strokeWidth = strokeWidth
      ..strokeCap = StrokeCap.round;

    canvas.drawCircle(center, radius, trackPaint);
    canvas.drawArc(
      Rect.fromCircle(center: center, radius: radius),
      -math.pi / 2,
      (percentage / 100.0) * 2 * math.pi,
      false,
      progressPaint,
    );
  }

  @override
  bool shouldRepaint(covariant _RingPainter oldDelegate) =>
      oldDelegate.percentage != percentage ||
      oldDelegate.progressColor != progressColor ||
      oldDelegate.trackColor != trackColor;
}

class StatTile extends StatelessWidget {
  final String label;
  final String value;
  final Color accentColor;

  const StatTile({
    super.key,
    required this.label,
    required this.value,
    required this.accentColor,
  });

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 14, vertical: 12),
      decoration: BoxDecoration(
        color: accentColor.withValues(alpha: 0.10),
        borderRadius: BorderRadius.circular(16),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text(
            value,
            style: Theme.of(context).textTheme.headlineSmall?.copyWith(
                  color: accentColor,
                  fontWeight: FontWeight.bold,
                ),
          ),
          const SizedBox(height: 4),
          Text(
            label,
            maxLines: 1,
            overflow: TextOverflow.ellipsis,
            style: Theme.of(context).textTheme.bodySmall?.copyWith(
                  color: scheme.onSurfaceVariant,
                ),
          ),
        ],
      ),
    );
  }
}

class StatusPill extends StatelessWidget {
  final AttendanceStatus status;

  const StatusPill({super.key, required this.status});

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final isPresent = status == AttendanceStatus.present;
    final bg = isPresent ? scheme.tertiaryContainer : scheme.errorContainer;
    final fg = isPresent ? scheme.onTertiaryContainer : scheme.onErrorContainer;

    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 4),
      decoration: BoxDecoration(
        color: bg,
        borderRadius: BorderRadius.circular(50),
      ),
      child: Text(
        status.label,
        style: Theme.of(context).textTheme.labelMedium?.copyWith(
              color: fg,
              fontWeight: FontWeight.w600,
            ),
      ),
    );
  }
}

class FeedbackBanner extends StatelessWidget {
  final FeedbackMessage? feedback;
  final VoidCallback onDismiss;

  const FeedbackBanner({
    super.key,
    required this.feedback,
    required this.onDismiss,
  });

  @override
  Widget build(BuildContext context) {
    if (feedback == null) return const SizedBox.shrink();
    final scheme = Theme.of(context).colorScheme;
    final isSuccess = feedback!.isSuccess;
    final bg = isSuccess ? scheme.tertiaryContainer : scheme.errorContainer;
    final fg = isSuccess ? scheme.onTertiaryContainer : scheme.onErrorContainer;

    return Card(
      color: bg,
      elevation: 0,
      margin: EdgeInsets.zero,
      child: InkWell(
        borderRadius: BorderRadius.circular(16),
        onTap: onDismiss,
        child: Padding(
          padding: const EdgeInsets.all(12),
          child: Row(
            children: [
              Icon(
                isSuccess ? Icons.check_circle : Icons.error_outline,
                color: fg,
              ),
              const SizedBox(width: 10),
              Expanded(
                child: Text(
                  feedback!.text,
                  style: Theme.of(context)
                      .textTheme
                      .bodyMedium
                      ?.copyWith(color: fg),
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }
}

class InstituteTopBar extends StatelessWidget implements PreferredSizeWidget {
  final String title;
  final String subtitle;
  final VoidCallback onOpenThemePicker;
  final VoidCallback? onSignOut;
  final Widget? leading;

  const InstituteTopBar({
    super.key,
    required this.title,
    required this.subtitle,
    required this.onOpenThemePicker,
    this.onSignOut,
    this.leading,
  });

  @override
  Size get preferredSize => const Size.fromHeight(kToolbarHeight);

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    return AppBar(
      backgroundColor: scheme.surface,
      foregroundColor: scheme.onSurface,
      surfaceTintColor: Colors.transparent,
      leading: leading,
      titleSpacing: leading == null ? 16 : 0,
      title: Row(
        children: [
          ClipRRect(
            borderRadius: BorderRadius.circular(8),
            child: Image.asset(
              'assets/images/img_launcher_emblem.jpg',
              width: 34,
              height: 34,
              fit: BoxFit.cover,
              semanticLabel: 'Vidyasagar Institute Emblem',
            ),
          ),
          const SizedBox(width: 10),
          Expanded(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              mainAxisSize: MainAxisSize.min,
              children: [
                Text(
                  title,
                  maxLines: 1,
                  overflow: TextOverflow.ellipsis,
                  style: Theme.of(context).textTheme.titleMedium?.copyWith(
                        fontWeight: FontWeight.bold,
                      ),
                ),
                Text(
                  subtitle,
                  maxLines: 1,
                  overflow: TextOverflow.ellipsis,
                  style: Theme.of(context).textTheme.bodySmall?.copyWith(
                        color: scheme.onSurfaceVariant,
                      ),
                ),
              ],
            ),
          ),
        ],
      ),
      actions: [
        IconButton(
          key: const Key('theme_picker_button'),
          tooltip: 'Switch app theme',
          onPressed: onOpenThemePicker,
          icon: const Icon(Icons.palette_outlined),
        ),
        if (onSignOut != null)
          IconButton(
            key: const Key('sign_out_button'),
            tooltip: 'Sign out',
            onPressed: onSignOut,
            icon: const Icon(Icons.logout),
          ),
      ],
    );
  }
}

void showThemeSwitcherSheet({
  required BuildContext context,
  required ThemeModeOption currentTheme,
  required ValueChanged<ThemeModeOption> onSelectTheme,
}) {
  showModalBottomSheet<void>(
    context: context,
    showDragHandle: true,
    builder: (ctx) {
      final scheme = Theme.of(ctx).colorScheme;
      final options = [
        (ThemeModeOption.light, 'Crisp Academic Light', Icons.light_mode),
        (ThemeModeOption.dark, 'Midnight Indigo Dark', Icons.dark_mode),
        (ThemeModeOption.system, 'Match Device System', Icons.brightness_auto),
      ];
      return SafeArea(
        child: Padding(
          padding: const EdgeInsets.fromLTRB(20, 4, 20, 20),
          child: Column(
            mainAxisSize: MainAxisSize.min,
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text(
                'App Appearance',
                style: Theme.of(ctx)
                    .textTheme
                    .titleLarge
                    ?.copyWith(fontWeight: FontWeight.bold),
              ),
              const SizedBox(height: 4),
              Text(
                'Saved locally and synced with your Vidyasagar account.',
                style: Theme.of(ctx)
                    .textTheme
                    .bodySmall
                    ?.copyWith(color: scheme.onSurfaceVariant),
              ),
              const SizedBox(height: 12),
              ...options.map((entry) {
                final (mode, desc, icon) = entry;
                final selected = mode == currentTheme;
                return Padding(
                  padding: const EdgeInsets.only(bottom: 8),
                  child: Material(
                    color: selected
                        ? scheme.primaryContainer
                        : scheme.surfaceContainerHighest.withValues(alpha: 0.5),
                    borderRadius: BorderRadius.circular(16),
                    child: InkWell(
                      borderRadius: BorderRadius.circular(16),
                      onTap: () {
                        onSelectTheme(mode);
                        Navigator.of(ctx).pop();
                      },
                      child: Padding(
                        padding: const EdgeInsets.all(14),
                        child: Row(
                          children: [
                            Icon(icon),
                            const SizedBox(width: 12),
                            Expanded(
                              child: Column(
                                crossAxisAlignment: CrossAxisAlignment.start,
                                children: [
                                  Text(
                                    '${mode.label} Theme',
                                    style:
                                        Theme.of(ctx).textTheme.titleSmall,
                                  ),
                                  Text(
                                    desc,
                                    style: Theme.of(ctx)
                                        .textTheme
                                        .bodySmall
                                        ?.copyWith(
                                            color: scheme.onSurfaceVariant),
                                  ),
                                ],
                              ),
                            ),
                            Radio<ThemeModeOption>(
                              value: mode,
                              groupValue: currentTheme,
                              onChanged: (val) {
                                if (val != null) {
                                  onSelectTheme(val);
                                  Navigator.of(ctx).pop();
                                }
                              },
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
    },
  );
}

class AttendanceCalendarCard extends StatefulWidget {
  final Map<String, AttendanceRecord> recordByDate;

  const AttendanceCalendarCard({
    super.key,
    required this.recordByDate,
  });

  @override
  State<AttendanceCalendarCard> createState() => _AttendanceCalendarCardState();
}

class _AttendanceCalendarCardState extends State<AttendanceCalendarCard> {
  DateTime _focusedDay = DateTime.now();

  String _toDateKey(DateTime dt) {
    final y = dt.year.toString().padLeft(4, '0');
    final m = dt.month.toString().padLeft(2, '0');
    final d = dt.day.toString().padLeft(2, '0');
    return '$y-$m-$d';
  }

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    return Card(
      child: Padding(
        padding: const EdgeInsets.all(14),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Text(
              'Attendance Calendar',
              style: Theme.of(context)
                  .textTheme
                  .titleMedium
                  ?.copyWith(fontWeight: FontWeight.bold),
            ),
            const SizedBox(height: 8),
            TableCalendar<AttendanceRecord>(
              firstDay: DateTime(2020, 1, 1),
              lastDay: DateTime(2035, 12, 31),
              focusedDay: _focusedDay,
              availableGestures: AvailableGestures.horizontalSwipe,
              headerStyle: HeaderStyle(
                formatButtonVisible: false,
                titleCentered: true,
                titleTextStyle: Theme.of(context)
                        .textTheme
                        .titleSmall
                        ?.copyWith(
                            color: scheme.primary,
                            fontWeight: FontWeight.bold) ??
                    const TextStyle(fontWeight: FontWeight.bold),
              ),
              onPageChanged: (focused) => setState(() => _focusedDay = focused),
              calendarBuilders: CalendarBuilders(
                defaultBuilder: (ctx, day, _) =>
                    _buildDayCell(ctx, day, isOutside: false),
                todayBuilder: (ctx, day, _) =>
                    _buildDayCell(ctx, day, isOutside: false, isToday: true),
                outsideBuilder: (ctx, day, _) =>
                    _buildDayCell(ctx, day, isOutside: true),
              ),
            ),
            const SizedBox(height: 10),
            Row(
              children: [
                _LegendDot(color: scheme.tertiaryContainer, label: 'Present'),
                const SizedBox(width: 16),
                _LegendDot(color: scheme.errorContainer, label: 'Absent'),
                const SizedBox(width: 16),
                _LegendDot(
                  color: scheme.surfaceContainerHighest,
                  label: 'No Record',
                ),
              ],
            ),
          ],
        ),
      ),
    );
  }

  Widget _buildDayCell(
    BuildContext context,
    DateTime day, {
    required bool isOutside,
    bool isToday = false,
  }) {
    final scheme = Theme.of(context).colorScheme;
    final rec = widget.recordByDate[_toDateKey(day)];

    Color bg;
    Color fg;
    if (rec?.statusEnum == AttendanceStatus.present) {
      bg = scheme.tertiaryContainer;
      fg = scheme.onTertiaryContainer;
    } else if (rec?.statusEnum == AttendanceStatus.absent) {
      bg = scheme.errorContainer;
      fg = scheme.onErrorContainer;
    } else {
      bg = scheme.surfaceContainerHighest.withValues(alpha: isOutside ? 0.2 : 0.45);
      fg = isOutside
          ? scheme.onSurfaceVariant.withValues(alpha: 0.45)
          : scheme.onSurfaceVariant;
    }

    return Container(
      margin: const EdgeInsets.all(3),
      decoration: BoxDecoration(
        color: bg,
        borderRadius: BorderRadius.circular(8),
        border: isToday
            ? Border.all(color: scheme.primary, width: 1.5)
            : null,
      ),
      alignment: Alignment.center,
      child: Text(
        '${day.day}',
        style: Theme.of(context).textTheme.labelSmall?.copyWith(
              color: fg,
              fontWeight: rec != null ? FontWeight.bold : FontWeight.normal,
            ),
      ),
    );
  }
}

class _LegendDot extends StatelessWidget {
  final Color color;
  final String label;

  const _LegendDot({required this.color, required this.label});

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    return Row(
      mainAxisSize: MainAxisSize.min,
      children: [
        Container(
          width: 10,
          height: 10,
          decoration: BoxDecoration(color: color, shape: BoxShape.circle),
        ),
        const SizedBox(width: 6),
        Text(
          label,
          style: Theme.of(context)
              .textTheme
              .labelSmall
              ?.copyWith(color: scheme.onSurfaceVariant),
        ),
      ],
    );
  }
}

/// Keeps forms and dashboards comfortably centered on iPhone, tablets, and iPad.
class AdaptiveConstrainedBody extends StatelessWidget {
  final double maxWidth;
  final Widget child;

  const AdaptiveConstrainedBody({
    super.key,
    this.maxWidth = 760,
    required this.child,
  });

  @override
  Widget build(BuildContext context) {
    return Align(
      alignment: Alignment.topCenter,
      child: ConstrainedBox(
        constraints: BoxConstraints(maxWidth: maxWidth),
        child: child,
      ),
    );
  }
}
