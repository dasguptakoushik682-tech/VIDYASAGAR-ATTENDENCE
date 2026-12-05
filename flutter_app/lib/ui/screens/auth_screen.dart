import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import '../../models/models.dart';
import '../../providers/app_providers.dart';
import '../widgets/common_widgets.dart';

class AuthScreen extends ConsumerStatefulWidget {
  final ThemeModeOption currentTheme;
  final ValueChanged<ThemeModeOption> onSelectTheme;
  final VoidCallback onAuthSuccess;

  const AuthScreen({
    super.key,
    required this.currentTheme,
    required this.onSelectTheme,
    required this.onAuthSuccess,
  });

  @override
  ConsumerState<AuthScreen> createState() => _AuthScreenState();
}

class _AuthScreenState extends ConsumerState<AuthScreen> {
  bool _isLoading = false;
  String? _errorMsg;

  Future<void> _handleGoogleSignIn() async {
    setState(() {
      _isLoading = true;
      _errorMsg = null;
    });
    final res = await ref.read(authServiceProvider).signInWithGoogle();
    if (!mounted) return;
    setState(() => _isLoading = false);
    if (res.success) {
      await ref.read(themePreferencesProvider).setSuppressAutoSignIn(false);
      widget.onAuthSuccess();
    } else if (!res.cancelled) {
      setState(() => _errorMsg = res.errorMessage ?? 'Google Sign-In failed.');
    }
  }

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final textTheme = Theme.of(context).textTheme;

    return Scaffold(
      body: SafeArea(
        child: LayoutBuilder(
          builder: (context, constraints) {
            final isWideDesktop = constraints.maxWidth >= 900;

            final headerRow = Row(
              mainAxisAlignment: MainAxisAlignment.spaceBetween,
              children: [
                Expanded(
                  child: Row(
                    children: [
                      ClipRRect(
                        borderRadius: BorderRadius.circular(10),
                        child: Image.asset(
                          'assets/images/img_launcher_emblem.jpg',
                          width: 40,
                          height: 40,
                          fit: BoxFit.cover,
                          semanticLabel: 'Vidyasagar Logo',
                        ),
                      ),
                      const SizedBox(width: 10),
                      Expanded(
                        child: Column(
                          crossAxisAlignment: CrossAxisAlignment.start,
                          children: [
                            Text(
                              'VIDYASAGAR INSTITUTE',
                              style: textTheme.labelLarge?.copyWith(
                                color: scheme.primary,
                                fontWeight: FontWeight.bold,
                              ),
                            ),
                            Text(
                              'Smart Attendance Platform',
                              style: textTheme.bodySmall?.copyWith(
                                color: scheme.onSurfaceVariant,
                              ),
                            ),
                          ],
                        ),
                      ),
                    ],
                  ),
                ),
                IconButton(
                  key: const Key('auth_theme_button'),
                  tooltip: 'Switch theme',
                  onPressed: () => showThemeSwitcherSheet(
                    context: context,
                    currentTheme: widget.currentTheme,
                    onSelectTheme: widget.onSelectTheme,
                  ),
                  icon: const Icon(Icons.palette_outlined),
                ),
              ],
            );

            final heroCard = ClipRRect(
              borderRadius: BorderRadius.circular(24),
              child: SizedBox(
                height: isWideDesktop ? 240 : 210,
                child: Stack(
                  fit: StackFit.expand,
                  children: [
                    Image.asset(
                      'assets/images/img_institute_hero.jpg',
                      fit: BoxFit.cover,
                      semanticLabel: 'Vidyasagar Institute Campus',
                    ),
                    Container(
                      decoration: const BoxDecoration(
                        gradient: LinearGradient(
                          begin: Alignment.topCenter,
                          end: Alignment.bottomCenter,
                          colors: [Colors.transparent, Color(0xCC0A1929)],
                        ),
                      ),
                    ),
                    Padding(
                      padding: const EdgeInsets.all(18),
                      child: Column(
                        mainAxisAlignment: MainAxisAlignment.end,
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          Container(
                            padding: const EdgeInsets.symmetric(
                              horizontal: 10,
                              vertical: 4,
                            ),
                            decoration: BoxDecoration(
                              color: const Color(0xFFF59E0B),
                              borderRadius: BorderRadius.circular(50),
                            ),
                            child: Text(
                              'CLASSES 1 – 12',
                              style: textTheme.labelSmall?.copyWith(
                                color: const Color(0xFF102A43),
                                fontWeight: FontWeight.bold,
                              ),
                            ),
                          ),
                          const SizedBox(height: 8),
                          Text(
                            'VIDYASAGAR INSTITUTE ATTENDANCE',
                            style: textTheme.titleLarge?.copyWith(
                              color: Colors.white,
                              fontWeight: FontWeight.bold,
                            ),
                          ),
                          Text(
                            'Unified daily roll call, live classroom OTP & analytics',
                            style: textTheme.bodySmall?.copyWith(
                              color: Colors.white.withValues(alpha: 0.85),
                            ),
                          ),
                        ],
                      ),
                    ),
                  ],
                ),
              ),
            );

            final featuresColumn = const Column(
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                _FeatureRow(
                  icon: Icons.fact_check,
                  title: 'Junior Manual Roll Call (Classes 1–8)',
                  desc:
                      'Instant Present / Absent marking with editable teacher roll call.',
                ),
                SizedBox(height: 10),
                _FeatureRow(
                  icon: Icons.pin,
                  title: 'Senior Daily OTP (Classes 9–12)',
                  desc:
                      'Unique daily 4-digit classroom code with automatic end-of-session absent marking.',
                ),
                SizedBox(height: 10),
                _FeatureRow(
                  icon: Icons.admin_panel_settings,
                  title: 'Role-Protected Dashboards',
                  desc:
                      'Dedicated Admin, Teacher & Student views with live reports & calendar history.',
                ),
              ],
            );

            final signInCard = Card(
              elevation: 2,
              child: Padding(
                padding: const EdgeInsets.all(20),
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.stretch,
                  mainAxisSize: MainAxisSize.min,
                  children: [
                    Row(
                      children: [
                        Icon(Icons.school, color: scheme.primary),
                        const SizedBox(width: 8),
                        Expanded(
                          child: Text(
                            'Continue with Institute Account',
                            style: textTheme.titleMedium?.copyWith(
                              fontWeight: FontWeight.bold,
                            ),
                          ),
                        ),
                      ],
                    ),
                    const SizedBox(height: 8),
                    Text(
                      'Sign in securely with Google to access your Student, Teacher, or Admin workspace.',
                      style: textTheme.bodySmall?.copyWith(
                        color: scheme.onSurfaceVariant,
                      ),
                    ),
                    const SizedBox(height: 16),
                    FilledButton(
                      key: const Key('google_sign_in_button'),
                      onPressed: _isLoading ? null : _handleGoogleSignIn,
                      style: FilledButton.styleFrom(
                        minimumSize: const Size.fromHeight(52),
                      ),
                      child: _isLoading
                          ? Row(
                              mainAxisAlignment: MainAxisAlignment.center,
                              children: [
                                SizedBox(
                                  width: 20,
                                  height: 20,
                                  child: CircularProgressIndicator(
                                    strokeWidth: 2,
                                    color: scheme.onPrimary,
                                  ),
                                ),
                                const SizedBox(width: 10),
                                const Text('Signing in…'),
                              ],
                            )
                          : const Text('Sign in with Google'),
                    ),
                  ],
                ),
              ),
            );

            return AdaptiveConstrainedBody(
              maxWidth: isWideDesktop ? 980 : 600,
              child: SingleChildScrollView(
                padding:
                    const EdgeInsets.symmetric(horizontal: 20, vertical: 16),
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.stretch,
                  children: [
                    headerRow,
                    const SizedBox(height: 18),
                    if (isWideDesktop)
                      Row(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          Expanded(
                            flex: 6,
                            child: Column(
                              crossAxisAlignment: CrossAxisAlignment.stretch,
                              children: [
                                heroCard,
                                const SizedBox(height: 16),
                                featuresColumn,
                              ],
                            ),
                          ),
                          const SizedBox(width: 24),
                          Expanded(
                            flex: 5,
                            child: Column(
                              crossAxisAlignment: CrossAxisAlignment.stretch,
                              children: [
                                if (_errorMsg != null) ...[
                                  FeedbackBanner(
                                    feedback: FeedbackMessage(false, _errorMsg!),
                                    onDismiss: () =>
                                        setState(() => _errorMsg = null),
                                  ),
                                  const SizedBox(height: 14),
                                ],
                                signInCard,
                              ],
                            ),
                          ),
                        ],
                      )
                    else ...[
                      heroCard,
                      const SizedBox(height: 18),
                      featuresColumn,
                      const SizedBox(height: 16),
                      if (_errorMsg != null) ...[
                        FeedbackBanner(
                          feedback: FeedbackMessage(false, _errorMsg!),
                          onDismiss: () => setState(() => _errorMsg = null),
                        ),
                        const SizedBox(height: 14),
                      ],
                      signInCard,
                    ],
                  ],
                ),
              ),
            );
          },
        ),
      ),
    );
  }
}

class _FeatureRow extends StatelessWidget {
  final IconData icon;
  final String title;
  final String desc;

  const _FeatureRow({
    required this.icon,
    required this.title,
    required this.desc,
  });

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    return Container(
      padding: const EdgeInsets.all(12),
      decoration: BoxDecoration(
        color: scheme.surfaceContainerHighest.withValues(alpha: 0.45),
        borderRadius: BorderRadius.circular(16),
      ),
      child: Row(
        children: [
          Container(
            width: 40,
            height: 40,
            decoration: BoxDecoration(
              color: scheme.primaryContainer,
              borderRadius: BorderRadius.circular(10),
            ),
            child: Icon(icon, color: scheme.onPrimaryContainer),
          ),
          const SizedBox(width: 12),
          Expanded(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(
                  title,
                  style: Theme.of(context)
                      .textTheme
                      .titleSmall
                      ?.copyWith(fontWeight: FontWeight.w600),
                ),
                Text(
                  desc,
                  style: Theme.of(context).textTheme.bodySmall?.copyWith(
                        color: scheme.onSurfaceVariant,
                      ),
                ),
              ],
            ),
          ),
        ],
      ),
    );
  }
}
