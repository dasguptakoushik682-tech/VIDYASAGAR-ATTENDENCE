import 'package:firebase_auth/firebase_auth.dart';
import 'package:firebase_core/firebase_core.dart';
import 'package:flutter/foundation.dart'
    show TargetPlatform, defaultTargetPlatform, kIsWeb;
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import 'core/theme/app_theme.dart';
import 'data/auth_service.dart';
import 'data/theme_preferences.dart';
import 'firebase_options.dart';
import 'models/models.dart';
import 'providers/app_providers.dart';
import 'ui/screens/admin_dashboard_screen.dart';
import 'ui/screens/auth_screen.dart';
import 'ui/screens/role_and_registration_screen.dart';
import 'ui/screens/student_dashboard_screen.dart';
import 'ui/screens/teacher_dashboard_screen.dart';

Future<void> main() async {
  WidgetsFlutterBinding.ensureInitialized();

  // Edge-to-edge system chrome on Android and iPhone/iPad.
  if (!kIsWeb) {
    await SystemChrome.setEnabledSystemUIMode(SystemUiMode.edgeToEdge);
  }

  try {
    final useNativeIosPlist = !kIsWeb &&
        defaultTargetPlatform == TargetPlatform.iOS &&
        DefaultFirebaseOptions.ios.appId.contains('REPLACE_WITH_IOS_APP_ID');
    if (useNativeIosPlist) {
      await Firebase.initializeApp();
    } else {
      await Firebase.initializeApp(
        options: DefaultFirebaseOptions.currentPlatform,
      );
    }
  } catch (e) {
    debugPrint('Firebase initialization warning: $e');
  }

  try {
    final suppressAutoSignIn = await ThemePreferences().getSuppressAutoSignIn();
    if (!suppressAutoSignIn) {
      await AuthService().attemptSilentSignIn();
    }
  } catch (e) {
    debugPrint('Silent sign-in skipped: $e');
  }

  runApp(const ProviderScope(child: VidyasagarAttendanceApp()));
}

class VidyasagarAttendanceApp extends ConsumerStatefulWidget {
  const VidyasagarAttendanceApp({super.key});

  @override
  ConsumerState<VidyasagarAttendanceApp> createState() =>
      _VidyasagarAttendanceAppState();
}

class _VidyasagarAttendanceAppState
    extends ConsumerState<VidyasagarAttendanceApp> {
  String? _lastHandledUid;
  bool _handledInitial = false;

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (!mounted || _handledInitial) return;
      _handledInitial = true;
      final currentUser = ref.read(authStateProvider).valueOrNull ??
          ref.read(authServiceProvider).currentUser;
      _syncAuthUser(currentUser);
    });
  }

  void _syncAuthUser(User? user) {
    final nextUid = user?.uid;
    if (_handledInitial && _lastHandledUid == nextUid && nextUid != null) {
      return;
    }
    _lastHandledUid = nextUid;
    ref.read(appSessionProvider.notifier).onAuthUserChanged(user);
  }

  ThemeMode _toFlutterThemeMode(ThemeModeOption option) {
    switch (option) {
      case ThemeModeOption.light:
        return ThemeMode.light;
      case ThemeModeOption.dark:
        return ThemeMode.dark;
      case ThemeModeOption.system:
        return ThemeMode.system;
    }
  }

  @override
  Widget build(BuildContext context) {
    final themeOption = ref.watch(themeProvider);
    final authAsync = ref.watch(authStateProvider);
    final sessionState = ref.watch(appSessionProvider);

    ref.listen<AsyncValue<User?>>(authStateProvider, (_, next) {
      next.whenData((user) => _syncAuthUser(user));
    });

    final currentUser =
        authAsync.valueOrNull ?? ref.read(authServiceProvider).currentUser;

    return MaterialApp(
      title: 'VIDYASAGAR ATTENDANCE APP',
      debugShowCheckedModeBanner: false,
      theme: AppTheme.light(),
      darkTheme: AppTheme.dark(),
      themeMode: _toFlutterThemeMode(themeOption),
      home: Builder(
        builder: (appContext) => Stack(
          children: [
            _buildHomeContent(
              appContext: appContext,
              currentUser: currentUser,
              themeOption: themeOption,
              sessionState: sessionState,
            ),
            if (sessionState.factoryResetDiagnostics != null)
              _FactoryResetVerifiedOverlay(
                diagnostics: sessionState.factoryResetDiagnostics!,
                onDismiss: () => ref
                    .read(appSessionProvider.notifier)
                    .dismissFactoryResetDialog(),
              ),
          ],
        ),
      ),
    );
  }

  Widget _buildHomeContent({
    required BuildContext appContext,
    required User? currentUser,
    required ThemeModeOption themeOption,
    required AppSessionState sessionState,
  }) {
    Future<void> handleSelectTheme(ThemeModeOption mode) async {
      await ref.read(themeProvider.notifier).setTheme(
            mode,
            currentUser: currentUser,
            repo: currentUser != null
                ? ref.read(attendanceRepositoryProvider)
                : null,
          );
    }

    Future<void> handleSignOut() async {
      _lastHandledUid = null;
      await ref.read(themePreferencesProvider).setSuppressAutoSignIn(true);
      await ref.read(appSessionProvider.notifier).signOut();
    }

    if (currentUser == null) {
      return AuthScreen(
        currentTheme: themeOption,
        onSelectTheme: handleSelectTheme,
        onAuthSuccess: () {
          final signedInUser = ref.read(authServiceProvider).currentUser;
          _lastHandledUid = null;
          _syncAuthUser(signedInUser);
        },
      );
    }

    final resolved = sessionState.resolvedSession;
    if (resolved is SessionLoading) {
      return const Scaffold(
        body: Center(
          child: Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              CircularProgressIndicator(),
              SizedBox(height: 14),
              Text('Loading your Vidyasagar workspace…'),
            ],
          ),
        ),
      );
    }

    if (resolved is SessionError) {
      return Scaffold(
        body: Center(
          child: Padding(
            padding: const EdgeInsets.all(24),
            child: Column(
              mainAxisSize: MainAxisSize.min,
              children: [
                Icon(
                  Icons.error_outline,
                  size: 48,
                  color: Theme.of(appContext).colorScheme.error,
                ),
                const SizedBox(height: 12),
                Text(
                  resolved.message,
                  textAlign: TextAlign.center,
                  style: TextStyle(
                      color: Theme.of(appContext).colorScheme.error),
                ),
                const SizedBox(height: 16),
                FilledButton(
                  onPressed: () => ref
                      .read(appSessionProvider.notifier)
                      .refreshSession(currentUser.uid),
                  child: const Text('Retry'),
                ),
                const SizedBox(height: 8),
                OutlinedButton(
                  onPressed: handleSignOut,
                  child: const Text('Sign Out'),
                ),
              ],
            ),
          ),
        ),
      );
    }

    if (resolved is SessionNeedsRoleSetup) {
      final classes =
          ref.watch(classesStreamProvider).valueOrNull ?? const <SchoolClass>[];
      return RoleAndRegistrationScreen(
        defaultName: currentUser.displayName ?? 'Institute Member',
        userEmail: currentUser.email ?? '',
        classes: classes,
        currentTheme: themeOption,
        isFirstAdminSetup: sessionState.isFirstAdminSetupPending,
        isBusy: sessionState.actionLoading,
        errorMessage: sessionState.actionMessage,
        onClearError: () =>
            ref.read(appSessionProvider.notifier).clearMessage(),
        onSelectTheme: handleSelectTheme,
        onVerifyAdmin: (code, name, email) {
          ref.read(appSessionProvider.notifier).verifyAdminAccess(
                user: currentUser,
                accessCode: code,
                fullName: name,
                emailOverride: email,
              );
        },
        onVerifyTeacher: (code, name, subject, gender, pickedPhoto) {
          ref.read(appSessionProvider.notifier).verifyTeacherAccess(
                user: currentUser,
                accessCode: code,
                fullName: name,
                subject: subject,
                gender: gender,
                pickedPhoto: pickedPhoto,
              );
        },
        onRegisterStudent: (fullName, rollNumber, classLevel, section, gender,
            pickedPhoto, existingClass) {
          ref.read(appSessionProvider.notifier).registerStudent(
                user: currentUser,
                fullName: fullName,
                rollNumber: rollNumber,
                classLevel: classLevel,
                section: section,
                gender: gender,
                pickedPhoto: pickedPhoto,
                existingClass: existingClass,
              );
        },
        onSignOut: handleSignOut,
      );
    }

    if (resolved is StudentSession) {
      return StudentDashboardScreen(
        key: ValueKey('student_${currentUser.uid}_${resolved.student.id}'),
        initialStudent: resolved.student,
        currentTheme: themeOption,
        onSelectTheme: handleSelectTheme,
        onProfilePhotoUpdated: () => ref
            .read(appSessionProvider.notifier)
            .refreshSession(currentUser.uid, silent: true),
        onSignOut: handleSignOut,
      );
    }

    if (resolved is TeacherSession) {
      return TeacherDashboardScreen(
        key: ValueKey('teacher_${currentUser.uid}_${resolved.teacher.id}'),
        initialTeacher: resolved.teacher,
        currentTheme: themeOption,
        onSelectTheme: handleSelectTheme,
        onProfilePhotoUpdated: () => ref
            .read(appSessionProvider.notifier)
            .refreshSession(currentUser.uid, silent: true),
        onSignOut: handleSignOut,
      );
    }

    if (resolved is AdminSession) {
      return AdminDashboardScreen(
        key: ValueKey('admin_${currentUser.uid}_${resolved.admin.id}'),
        initialAdmin: resolved.admin,
        currentTheme: themeOption,
        onSelectTheme: handleSelectTheme,
        onFactoryResetComplete: (diag) async {
          await ref.read(themePreferencesProvider).resetAllForFactoryReset();
          await ref
              .read(themeProvider.notifier)
              .applyRemoteTheme(ThemeModeOption.system);
          ref.read(appSessionProvider.notifier).setFactoryResetCompleted(diag);
          await ref.read(appSessionProvider.notifier).signOut();
          ref.read(appSessionProvider.notifier).setFactoryResetCompleted(diag);
        },
        onSignOut: handleSignOut,
      );
    }

    return const SizedBox.shrink();
  }
}

class _FactoryResetVerifiedOverlay extends StatelessWidget {
  final FactoryResetDiagnostics diagnostics;
  final VoidCallback onDismiss;

  const _FactoryResetVerifiedOverlay({
    required this.diagnostics,
    required this.onDismiss,
  });

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    return Material(
      color: Colors.black54,
      child: Center(
        child: AlertDialog(
          title: Row(
            children: [
              Icon(Icons.check_circle, color: scheme.tertiary),
              const SizedBox(width: 8),
              const Expanded(
                child: Text(
                  'Factory Reset Complete',
                  style: TextStyle(fontWeight: FontWeight.bold),
                ),
              ),
            ],
          ),
          content: SingleChildScrollView(
            child: Column(
              mainAxisSize: MainAxisSize.min,
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                Text(
                  'VIDYASAGAR ATTENDANCE has been restored to first-install state. Sign in with Google to create the first Admin.',
                  style: Theme.of(context).textTheme.bodySmall?.copyWith(
                        color: scheme.onSurfaceVariant,
                      ),
                ),
                const SizedBox(height: 12),
                Container(
                  padding: const EdgeInsets.all(12),
                  decoration: BoxDecoration(
                    color:
                        scheme.surfaceContainerHighest.withValues(alpha: 0.6),
                    borderRadius: BorderRadius.circular(12),
                  ),
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Text(
                        'Verification Diagnostics (${diagnostics.executedAtLabel})',
                        style: Theme.of(context)
                            .textTheme
                            .labelLarge
                            ?.copyWith(fontWeight: FontWeight.bold),
                      ),
                      const SizedBox(height: 6),
                      Text('Total Admins: ${diagnostics.totalAdmins}',
                          style: Theme.of(context).textTheme.bodySmall),
                      Text('Total Teachers: ${diagnostics.totalTeachers}',
                          style: Theme.of(context).textTheme.bodySmall),
                      Text('Total Students: ${diagnostics.totalStudents}',
                          style: Theme.of(context).textTheme.bodySmall),
                      Text(
                        'Total Classes: ${diagnostics.totalClasses} (Fresh Class 1–12)',
                        style: Theme.of(context).textTheme.bodySmall,
                      ),
                      Text(
                        'Total Attendance Records: ${diagnostics.totalAttendanceRecords}',
                        style: Theme.of(context).textTheme.bodySmall,
                      ),
                      Text('Total Reports: ${diagnostics.totalReports}',
                          style: Theme.of(context).textTheme.bodySmall),
                      Text(
                        'Total OTP Sessions: ${diagnostics.totalOtpSessions}',
                        style: Theme.of(context).textTheme.bodySmall,
                      ),
                      if (diagnostics.storageCleanupStatus.isNotEmpty) ...[
                        const SizedBox(height: 4),
                        Text(
                          diagnostics.storageCleanupStatus,
                          style: Theme.of(context)
                              .textTheme
                              .labelSmall
                              ?.copyWith(color: scheme.onSurfaceVariant),
                        ),
                      ],
                    ],
                  ),
                ),
              ],
            ),
          ),
          actions: [
            FilledButton(
              key: const Key('factory_reset_diagnostics_ok'),
              onPressed: onDismiss,
              child: const Text('Continue to Welcome'),
            ),
          ],
        ),
      ),
    );
  }
}
