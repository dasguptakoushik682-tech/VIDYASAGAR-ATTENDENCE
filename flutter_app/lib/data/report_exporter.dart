import 'dart:typed_data';
import 'package:excel/excel.dart' as xl;
import 'package:file_saver/file_saver.dart';
import 'package:flutter/material.dart';
import 'package:intl/intl.dart';
import 'package:pdf/pdf.dart';
import 'package:pdf/widgets.dart' as pw;
import '../core/utils/date_and_report_utils.dart';
import '../models/models.dart';
import 'report_file_io.dart';

enum ExportFormat {
  pdf('PDF', 'pdf', 'application/pdf'),
  excel(
    'Excel (.xlsx)',
    'xlsx',
    'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet',
  );

  final String label;
  final String extension;
  final String mimeType;
  const ExportFormat(this.label, this.extension, this.mimeType);
}

class ReportExportPayload {
  final String title;
  final String subtitle;
  final String periodLabel;
  final String generatedBy;
  final List<StudentProfile> students;
  final List<AttendanceRecord> records;
  final List<ClassReportRow> classRows;
  final String fileSlug;

  const ReportExportPayload({
    required this.title,
    required this.subtitle,
    required this.periodLabel,
    required this.generatedBy,
    required this.students,
    required this.records,
    this.classRows = const [],
    this.fileSlug = 'attendance_report',
  });
}

class GeneratedReportFile {
  final String? filePath;
  final String fileName;
  final ExportFormat format;
  final Uint8List bytes;

  const GeneratedReportFile({
    this.filePath,
    required this.fileName,
    required this.format,
    required this.bytes,
  });

  int get sizeBytes => bytes.length;
}

class ReportExporter {
  static String _safeBaseName(String slug) {
    final cleanSlug = slug
        .toLowerCase()
        .replaceAll(RegExp(r'[^a-z0-9_\-]'), '_')
        .replaceAll(RegExp(r'^_+|_+$'), '');
    final finalSlug = cleanSlug.isEmpty ? 'report' : cleanSlug;
    final stamp = DateFormat('yyyyMMdd_HHmmss', 'en_US').format(DateTime.now());
    return 'vidyasagar_${finalSlug}_$stamp';
  }

  static Future<GeneratedReportFile> exportPdf(
      ReportExportPayload payload) async {
    final bytes = await buildPdfBytes(payload);
    final fileName =
        '${_safeBaseName(payload.fileSlug)}.${ExportFormat.pdf.extension}';
    final path = await writeTempReportFile(fileName, bytes);
    return GeneratedReportFile(
      filePath: path,
      fileName: fileName,
      format: ExportFormat.pdf,
      bytes: bytes,
    );
  }

  static Future<GeneratedReportFile> exportExcel(
      ReportExportPayload payload) async {
    final bytes = buildExcelWorkbookBytes(payload);
    final fileName =
        '${_safeBaseName(payload.fileSlug)}.${ExportFormat.excel.extension}';
    final path = await writeTempReportFile(fileName, bytes);
    return GeneratedReportFile(
      filePath: path,
      fileName: fileName,
      format: ExportFormat.excel,
      bytes: bytes,
    );
  }

  static Future<Uint8List> buildPdfBytes(ReportExportPayload payload) async {
    final pdf = pw.Document();
    final overall = AttendanceAnalytics.summarize(payload.records);
    final grouped = <String, List<AttendanceRecord>>{};
    for (final rec in payload.records) {
      grouped.putIfAbsent(rec.studentId, () => []).add(rec);
    }
    final sortedStudents = [...payload.students]..sort((a, b) {
        final cmp1 = a.classLevel.compareTo(b.classLevel);
        if (cmp1 != 0) return cmp1;
        final cmp2 = a.section.compareTo(b.section);
        return cmp2 != 0 ? cmp2 : a.rollNumber.compareTo(b.rollNumber);
      });

    final generatedAt =
        DateFormat('dd MMM yyyy, HH:mm', 'en_US').format(DateTime.now());
    final navy = PdfColor.fromInt(0xFF102A43);
    final slate = PdfColor.fromInt(0xFF475569);
    final altBg = PdfColor.fromInt(0xFFF5F7FA);
    final green = PdfColor.fromInt(0xFF047857);
    final red = PdfColor.fromInt(0xFFB91C1C);

    pdf.addPage(
      pw.MultiPage(
        pageFormat: PdfPageFormat.a4,
        margin: const pw.EdgeInsets.all(28),
        header: (context) => context.pageNumber == 1
            ? pw.SizedBox.shrink()
            : pw.Padding(
                padding: const pw.EdgeInsets.only(bottom: 10),
                child: pw.Column(
                  crossAxisAlignment: pw.CrossAxisAlignment.start,
                  children: [
                    pw.Text(
                      'VIDYASAGAR INSTITUTE ATTENDANCE REPORT (Page ${context.pageNumber})',
                      style: pw.TextStyle(color: slate, fontSize: 9.5),
                    ),
                    pw.Divider(thickness: 0.8),
                  ],
                ),
              ),
        build: (context) => [
          pw.Text(
            'VIDYASAGAR INSTITUTE ATTENDANCE APP',
            style: pw.TextStyle(
              color: navy,
              fontSize: 17,
              fontWeight: pw.FontWeight.bold,
            ),
          ),
          pw.SizedBox(height: 4),
          pw.Text(
            payload.title,
            style: pw.TextStyle(
              color: navy,
              fontSize: 12,
              fontWeight: pw.FontWeight.bold,
            ),
          ),
          pw.SizedBox(height: 2),
          pw.Text(
            '${payload.subtitle} | Period: ${payload.periodLabel}',
            style: pw.TextStyle(color: slate, fontSize: 10),
          ),
          pw.Text(
            'Generated by ${payload.generatedBy} on $generatedAt',
            style: pw.TextStyle(color: slate, fontSize: 9.5),
          ),
          pw.Divider(thickness: 0.8),
          pw.SizedBox(height: 6),
          pw.Text(
            'Summary: Students ${payload.students.length}   |   Present Marks: ${overall.presentDays}   |   Absent Marks: ${overall.absentDays}   |   Rate: ${overall.percentage.toInt()}%',
            style: pw.TextStyle(
              color: navy,
              fontSize: 11,
              fontWeight: pw.FontWeight.bold,
            ),
          ),
          pw.SizedBox(height: 12),
          if (payload.classRows.isNotEmpty) ...[
            pw.Text(
              'Class-wise Breakdown',
              style: pw.TextStyle(
                color: navy,
                fontSize: 11.5,
                fontWeight: pw.FontWeight.bold,
              ),
            ),
            pw.SizedBox(height: 6),
            pw.TableHelper.fromTextArray(
              headerDecoration: pw.BoxDecoration(color: navy),
              headerStyle: pw.TextStyle(
                color: PdfColors.white,
                fontSize: 9,
                fontWeight: pw.FontWeight.bold,
              ),
              cellStyle: const pw.TextStyle(fontSize: 9),
              oddRowDecoration: pw.BoxDecoration(color: altBg),
              headers: const ['Class', 'Students', 'Present', 'Absent', 'Rate'],
              data: payload.classRows
                  .map((r) => [
                        r.className,
                        r.totalStudents.toString(),
                        r.presentCount.toString(),
                        r.absentCount.toString(),
                        '${r.percentage.toInt()}%',
                      ])
                  .toList(),
            ),
            pw.SizedBox(height: 14),
          ],
          pw.Text(
            'Student Attendance Breakdown (${sortedStudents.length})',
            style: pw.TextStyle(
              color: navy,
              fontSize: 11.5,
              fontWeight: pw.FontWeight.bold,
            ),
          ),
          pw.SizedBox(height: 6),
          pw.Table(
            border: pw.TableBorder.all(color: PdfColor.fromInt(0xFFCBD5E1), width: 0.4),
            columnWidths: const {
              0: pw.FlexColumnWidth(1.2),
              1: pw.FlexColumnWidth(2.6),
              2: pw.FlexColumnWidth(1.8),
              3: pw.FlexColumnWidth(1.1),
              4: pw.FlexColumnWidth(1.0),
              5: pw.FlexColumnWidth(1.6),
            },
            children: [
              pw.TableRow(
                decoration: pw.BoxDecoration(color: navy),
                children: ['Roll', 'Student Name', 'Class', 'P / A', 'Rate', 'Standing']
                    .map((h) => pw.Padding(
                          padding: const pw.EdgeInsets.all(5),
                          child: pw.Text(
                            h,
                            style: pw.TextStyle(
                              color: PdfColors.white,
                              fontSize: 9,
                              fontWeight: pw.FontWeight.bold,
                            ),
                          ),
                        ))
                    .toList(),
              ),
              ...List.generate(sortedStudents.length, (idx) {
                final stu = sortedStudents[idx];
                final s = AttendanceAnalytics.summarize(grouped[stu.id] ?? const []);
                final standing = s.totalDays == 0
                    ? 'No Records'
                    : s.isLowAttendance
                        ? 'Low (<75%)'
                        : 'Good';
                final standingColor = s.totalDays == 0
                    ? slate
                    : s.isLowAttendance
                        ? red
                        : green;
                return pw.TableRow(
                  decoration: idx.isOdd ? pw.BoxDecoration(color: altBg) : null,
                  children: [
                    _pdfCell(stu.rollNumber),
                    _pdfCell(stu.fullName),
                    _pdfCell('${stu.className} ${stu.section}'),
                    _pdfCell('${s.presentDays}/${s.absentDays}'),
                    _pdfCell(s.totalDays == 0 ? '-' : '${s.percentage.toInt()}%'),
                    pw.Padding(
                      padding: const pw.EdgeInsets.all(5),
                      child: pw.Text(
                        standing,
                        style: pw.TextStyle(
                          color: standingColor,
                          fontSize: 8.8,
                          fontWeight: pw.FontWeight.bold,
                        ),
                      ),
                    ),
                  ],
                );
              }),
            ],
          ),
        ],
      ),
    );
    return Uint8List.fromList(await pdf.save());
  }

  static pw.Widget _pdfCell(String text) => pw.Padding(
        padding: const pw.EdgeInsets.all(5),
        child: pw.Text(text, style: const pw.TextStyle(fontSize: 8.8)),
      );

  static Uint8List buildExcelWorkbookBytes(ReportExportPayload payload) {
    final workbook = xl.Excel.createExcel();
    final defaultSheet = workbook.getDefaultSheet() ?? 'Sheet1';
    workbook.rename(defaultSheet, 'Student Summary');
    final summarySheet = workbook['Student Summary'];
    final detailSheet = workbook['Daily Records'];

    void appendSummary(List<String> row) {
      summarySheet.appendRow(row.map((v) => xl.TextCellValue(v)).toList());
    }

    void appendDetail(List<String> row) {
      detailSheet.appendRow(row.map((v) => xl.TextCellValue(v)).toList());
    }

    final overall = AttendanceAnalytics.summarize(payload.records);
    final grouped = <String, List<AttendanceRecord>>{};
    for (final rec in payload.records) {
      grouped.putIfAbsent(rec.studentId, () => []).add(rec);
    }
    final sortedStudents = [...payload.students]..sort((a, b) {
        final cmp1 = a.classLevel.compareTo(b.classLevel);
        if (cmp1 != 0) return cmp1;
        final cmp2 = a.section.compareTo(b.section);
        return cmp2 != 0 ? cmp2 : a.rollNumber.compareTo(b.rollNumber);
      });
    final generatedAt =
        DateFormat('yyyy-MM-dd HH:mm', 'en_US').format(DateTime.now());

    appendSummary(['VIDYASAGAR INSTITUTE ATTENDANCE APP', payload.title]);
    appendSummary(['Scope', payload.subtitle, 'Period', payload.periodLabel]);
    appendSummary(
        ['Generated By', payload.generatedBy, 'Generated At', generatedAt]);
    appendSummary([
      'Total Students',
      payload.students.length.toString(),
      'Present Marks',
      overall.presentDays.toString(),
      'Absent Marks',
      overall.absentDays.toString(),
      'Overall %',
      '${overall.percentage.toInt()}%',
    ]);
    appendSummary([]);

    if (payload.classRows.isNotEmpty) {
      appendSummary(['CLASS BREAKDOWN']);
      appendSummary(
          ['Class', 'Total Students', 'Present', 'Absent', 'Attendance %']);
      for (final row in payload.classRows) {
        appendSummary([
          row.className,
          row.totalStudents.toString(),
          row.presentCount.toString(),
          row.absentCount.toString(),
          '${row.percentage.toInt()}%',
        ]);
      }
      appendSummary([]);
    }

    appendSummary(['STUDENT ATTENDANCE REPORT']);
    appendSummary([
      'Roll Number',
      'Student Name',
      'Class',
      'Section',
      'Gender',
      'Present Days',
      'Absent Days',
      'Total Days',
      'Attendance %',
      'Warning Status',
    ]);
    for (final stu in sortedStudents) {
      final s = AttendanceAnalytics.summarize(grouped[stu.id] ?? const []);
      final statusLabel = s.totalDays == 0
          ? 'No Records'
          : s.isLowAttendance
              ? 'Low Attendance (<75%)'
              : 'Good Standing';
      appendSummary([
        stu.rollNumber,
        stu.fullName,
        stu.className,
        stu.section,
        stu.genderEnum.label,
        s.presentDays.toString(),
        s.absentDays.toString(),
        s.totalDays.toString(),
        '${s.percentage.toInt()}%',
        statusLabel,
      ]);
    }

    appendDetail([
      'Date',
      'Class',
      'Roll Number',
      'Student Name',
      'Status',
      'Method',
      'Marked By',
      'Notes',
    ]);
    final sortedRecords = [...payload.records]
      ..sort((a, b) => b.dateKey.compareTo(a.dateKey));
    for (final rec in sortedRecords) {
      appendDetail([
        rec.dateKey,
        rec.className,
        rec.rollNumber,
        rec.studentName,
        rec.statusEnum.label,
        rec.methodEnum.label,
        rec.markedByName,
        rec.notes ?? '',
      ]);
    }

    final encoded = workbook.encode();
    return Uint8List.fromList(encoded ?? const []);
  }

  static Future<void> shareGeneratedFile(
    GeneratedReportFile generated, {
    Rect? sharePositionOrigin,
  }) async {
    await shareReportBytesOrFile(
      filePath: generated.filePath,
      fileName: generated.fileName,
      mimeType: generated.format.mimeType,
      bytes: generated.bytes,
      subject: 'Vidyasagar Attendance Report (${generated.format.label})',
      isPdf: generated.format == ExportFormat.pdf,
      sharePositionOrigin: sharePositionOrigin,
    );
  }

  static Future<String> saveGeneratedFileToDevice(
      GeneratedReportFile generated) async {
    final baseName = generated.fileName.replaceAll(
        RegExp('\\.${generated.format.extension}\$'), '');
    final savedPath = await FileSaver.instance.saveFile(
      name: baseName,
      bytes: generated.bytes,
      ext: generated.format.extension,
      mimeType: generated.format == ExportFormat.pdf
          ? MimeType.pdf
          : MimeType.microsoftExcel,
    );
    return savedPath;
  }
}
