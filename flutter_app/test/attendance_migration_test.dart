import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:vidyasagar_attendance/core/security/access_code_security.dart';
import 'package:vidyasagar_attendance/core/theme/app_theme.dart';
import 'package:vidyasagar_attendance/core/utils/date_and_report_utils.dart';
import 'package:vidyasagar_attendance/data/report_exporter.dart';
import 'package:vidyasagar_attendance/firebase_options.dart';
import 'package:vidyasagar_attendance/models/models.dart';
import 'package:vidyasagar_attendance/ui/screens/admin_reports_settings_tabs.dart';
import 'package:vidyasagar_attendance/ui/screens/auth_screen.dart';

void main() {
  group('AccessCodeSecurity & Models parity tests', () {
    test('AccessCodeSecurity accepts exact institute code hash', () {
      const sample = 'sample_wrong_code';
      expect(AccessCodeSecurity.verifyAndHash(sample), isNull);
      expect(
        AccessCodeSecurity.sha256Hex('200604'),
        AccessCodeSecurity.expectedSha256,
      );
      expect(
        AccessCodeSecurity.verifyAndHash(' 200604 '),
        AccessCodeSecurity.expectedSha256,
      );
    });

    test('Class tier and attendance mode split Junior (1-8) vs Senior (9-12)',
        () {
      expect(ClassTier.fromLevel(1), ClassTier.junior);
      expect(ClassTier.fromLevel(8), ClassTier.junior);
      expect(ClassTier.fromLevel(9), ClassTier.senior);
      expect(ClassTier.fromLevel(12), ClassTier.senior);

      expect(AttendanceMode.fromLevel(8), AttendanceMode.manual);
      expect(AttendanceMode.fromLevel(9), AttendanceMode.otp);
    });

    test('FactoryResetValidator enforces exact uppercase RESET', () {
      expect(FactoryResetValidator.isResetKeywordValid('RESET'), isTrue);
      expect(FactoryResetValidator.isResetKeywordValid('reset'), isFalse);
      expect(FactoryResetValidator.isResetKeywordValid('RESET '), isFalse);
      expect(FactoryResetValidator.isResetKeywordValid(''), isFalse);
    });
  });

  group('AttendanceAnalytics & DateKeyUtils tests', () {
    test('DateKeyUtils formats and validates keys cleanly', () {
      final sampleDate = DateTime(2026, 4, 15);
      expect(DateKeyUtils.todayKey(sampleDate), '2026-04-15');
      expect(DateKeyUtils.currentMonthKey(sampleDate), '2026-04');
      expect(DateKeyUtils.currentYearKey(sampleDate), '2026');
      expect(DateKeyUtils.isValidDateKey('2026-04-15'), isTrue);
      expect(DateKeyUtils.isValidDateKey('2026-4-15'), isFalse);
      expect(DateKeyUtils.lastNDaysKeys(3, sampleDate), {
        '2026-04-15',
        '2026-04-14',
        '2026-04-13',
      });
    });

    test('AttendanceSummary triggers < 75% Low Attendance warning properly', () {
      AttendanceRecord rec(String id, AttendanceStatus st) => AttendanceRecord(
            id: id,
            classId: 'class_9_A',
            dateKey: '2026-04-0$id',
            studentId: 'stu_1',
            studentName: 'Aarav Sen',
            rollNumber: '01',
            status: st.firestoreValue,
          );

      // 2 of 4 present = 50% -> Low attendance (< 75%)
      final lowSummary = AttendanceAnalytics.summarize([
        rec('1', AttendanceStatus.present),
        rec('2', AttendanceStatus.present),
        rec('3', AttendanceStatus.absent),
        rec('4', AttendanceStatus.absent),
      ]);
      expect(lowSummary.totalDays, 4);
      expect(lowSummary.presentDays, 2);
      expect(lowSummary.absentDays, 2);
      expect(lowSummary.percentage, closeTo(50.0, 0.01));
      expect(lowSummary.isLowAttendance, isTrue);

      // 3 of 4 present = 75% -> Not low attendance (>= 75%)
      final okSummary = AttendanceAnalytics.summarize([
        rec('1', AttendanceStatus.present),
        rec('2', AttendanceStatus.present),
        rec('3', AttendanceStatus.present),
        rec('4', AttendanceStatus.absent),
      ]);
      expect(okSummary.percentage, closeTo(75.0, 0.01));
      expect(okSummary.isLowAttendance, isFalse);
    });

    test('Leaderboard ranks students by percentage then present days then roll',
        () {
      const s1 = StudentProfile(
        id: 's1',
        fullName: 'Rohan Das',
        rollNumber: '01',
        classLevel: 10,
        classId: 'class_10_A',
      );
      const s2 = StudentProfile(
        id: 's2',
        fullName: 'Ananya Roy',
        rollNumber: '02',
        classLevel: 10,
        classId: 'class_10_A',
      );
      final records = [
        const AttendanceRecord(
          id: 'r1',
          studentId: 's1',
          classId: 'class_10_A',
          status: 'PRESENT',
        ),
        const AttendanceRecord(
          id: 'r2',
          studentId: 's1',
          classId: 'class_10_A',
          status: 'ABSENT',
        ),
        const AttendanceRecord(
          id: 'r3',
          studentId: 's2',
          classId: 'class_10_A',
          status: 'PRESENT',
        ),
        const AttendanceRecord(
          id: 'r4',
          studentId: 's2',
          classId: 'class_10_A',
          status: 'PRESENT',
        ),
      ];
      final leaderboard = AttendanceAnalytics.buildClassLeaderboard(
        students: [s1, s2],
        records: records,
      );
      expect(leaderboard.length, 2);
      expect(leaderboard.first.student.id, 's2');
      expect(leaderboard.first.rank, 1);
      expect(leaderboard.first.percentage, closeTo(100.0, 0.01));
    });
  });

  group('Widget smoke tests', () {
    testWidgets('AuthScreen renders Institute branding and Google CTA',
        (tester) async {
      await tester.pumpWidget(
        ProviderScope(
          child: MaterialApp(
            theme: AppTheme.light(),
            home: AuthScreen(
              currentTheme: ThemeModeOption.system,
              onSelectTheme: (_) {},
              onAuthSuccess: () {},
            ),
          ),
        ),
      );
      expect(find.text('VIDYASAGAR INSTITUTE ATTENDANCE'), findsOneWidget);
      expect(find.byKey(const Key('google_sign_in_button')), findsOneWidget);
      expect(find.text('Junior Manual Roll Call (Classes 1–8)'), findsOneWidget);
      expect(find.text('Senior Daily OTP (Classes 9–12)'), findsOneWidget);
    });

    testWidgets('FactoryResetFlowDialog enforces 4-step confirmation',
        (tester) async {
      String? executedCode;
      await tester.pumpWidget(
        MaterialApp(
          theme: AppTheme.light(),
          home: Scaffold(
            body: FactoryResetFlowDialog(
              onExecuteReset: (code) => executedCode = code,
            ),
          ),
        ),
      );

      // Step 1 warning text
      expect(find.text('Factory Reset (Step 1 of 4)'), findsOneWidget);
      expect(
        find.textContaining(
            'Factory Reset will permanently delete all attendance records'),
        findsOneWidget,
      );
      await tester.tap(find.byKey(const Key('factory_reset_step1_continue')));
      await tester.pumpAndSettle();

      // Step 2 requires exact RESET keyword
      expect(find.text('Factory Reset (Step 2 of 4)'), findsOneWidget);
      await tester.enterText(
          find.byKey(const Key('factory_reset_keyword_input')), 'reset');
      await tester.pump();
      await tester.tap(find.byKey(const Key('factory_reset_step2_continue')));
      await tester.pump();
      // Should still be on step 2 because button is disabled for lowercase 'reset'
      expect(find.text('Factory Reset (Step 2 of 4)'), findsOneWidget);

      await tester.enterText(
          find.byKey(const Key('factory_reset_keyword_input')), 'RESET');
      await tester.pump();
      await tester.tap(find.byKey(const Key('factory_reset_step2_continue')));
      await tester.pumpAndSettle();

      // Step 3 requires Admin Access Code
      expect(find.text('Factory Reset (Step 3 of 4)'), findsOneWidget);
      await tester.enterText(
          find.byKey(const Key('factory_reset_access_code_input')), '200604');
      await tester.pump();
      await tester.tap(find.byKey(const Key('factory_reset_step3_continue')));
      await tester.pumpAndSettle();

      // Step 4 final warning
      expect(find.text('Factory Reset (Step 4 of 4)'), findsOneWidget);
      expect(find.text('Are you absolutely sure?'), findsOneWidget);
      await tester.tap(find.byKey(const Key('factory_reset_final_button')));
      await tester.pumpAndSettle();
      expect(executedCode, '200604');
    });

    testWidgets('AuthScreen adapts cleanly to desktop Web viewport',
        (tester) async {
      await tester.binding.setSurfaceSize(const Size(1200, 800));
      addTearDown(() => tester.binding.setSurfaceSize(null));

      await tester.pumpWidget(
        ProviderScope(
          child: MaterialApp(
            theme: AppTheme.light(),
            home: AuthScreen(
              currentTheme: ThemeModeOption.system,
              onSelectTheme: (_) {},
              onAuthSuccess: () {},
            ),
          ),
        ),
      );
      expect(find.text('VIDYASAGAR INSTITUTE ATTENDANCE'), findsOneWidget);
      expect(find.byKey(const Key('google_sign_in_button')), findsOneWidget);
    });
  });

  group('Web Firebase & Export parity tests', () {
    test('DefaultFirebaseOptions.web targets shared Firebase project and DB',
        () {
      expect(DefaultFirebaseOptions.web.projectId, 'gen-lang-client-0599956093');
      expect(
        DefaultFirebaseOptions.web.storageBucket,
        'gen-lang-client-0599956093.firebasestorage.app',
      );
      expect(
        DefaultFirebaseOptions.firestoreDatabaseId,
        'ai-studio-android-vidyasag-76ba9523-150c-4825-a43a-5b74033fb2c4',
      );
    });

    test('ReportExporter generates PDF & XLSX bytes in-memory without dart:io',
        () async {
      const payload = ReportExportPayload(
        title: 'Class 10 Daily Report',
        subtitle: 'Senior (9–12)',
        periodLabel: '2026-12-05',
        generatedBy: 'Admin',
        students: [
          StudentProfile(
            id: 'stu1',
            fullName: 'Ananya Roy',
            rollNumber: '01',
            className: 'Class 10',
            classLevel: 10,
            section: 'A',
          ),
        ],
        records: [
          AttendanceRecord(
            id: 'rec1',
            studentId: 'stu1',
            studentName: 'Ananya Roy',
            rollNumber: '01',
            classId: 'class_10_A',
            className: 'Class 10',
            dateKey: '2026-12-05',
            status: 'PRESENT',
            method: 'OTP',
            markedByName: 'Ananya Roy',
          ),
        ],
      );

      final pdfBytes = await ReportExporter.buildPdfBytes(payload);
      expect(pdfBytes.length, greaterThan(100));
      expect(String.fromCharCodes(pdfBytes.take(4)), '%PDF');

      final xlsxBytes = ReportExporter.buildExcelWorkbookBytes(payload);
      expect(xlsxBytes.length, greaterThan(100));
      expect(String.fromCharCodes(xlsxBytes.take(2)), 'PK');
    });
  });
}
