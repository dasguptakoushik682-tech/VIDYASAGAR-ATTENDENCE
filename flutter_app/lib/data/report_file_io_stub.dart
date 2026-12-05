import 'dart:typed_data';
import 'dart:ui';
import 'package:file_saver/file_saver.dart';
import 'package:share_plus/share_plus.dart';

Future<String?> writeTempReportFile(String fileName, Uint8List bytes) async {
  // Flutter Web generates files in-memory and triggers browser downloads directly.
  return null;
}

Future<void> _downloadViaBrowser({
  required String fileName,
  required Uint8List bytes,
  required bool isPdf,
}) async {
  final ext = isPdf ? 'pdf' : 'xlsx';
  final baseName = fileName.replaceAll(RegExp('\\.$ext\$'), '');
  await FileSaver.instance.saveFile(
    name: baseName,
    bytes: bytes,
    ext: ext,
    mimeType: isPdf ? MimeType.pdf : MimeType.microsoftExcel,
  );
}

Future<void> shareReportBytesOrFile({
  required String? filePath,
  required String fileName,
  required String mimeType,
  required Uint8List bytes,
  required String subject,
  required bool isPdf,
  Rect? sharePositionOrigin,
}) async {
  try {
    final result = await Share.shareXFiles(
      [XFile.fromData(bytes, name: fileName, mimeType: mimeType)],
      subject: subject,
      sharePositionOrigin: sharePositionOrigin,
    );
    if (result.status == ShareResultStatus.unavailable) {
      await _downloadViaBrowser(fileName: fileName, bytes: bytes, isPdf: isPdf);
    }
  } catch (_) {
    // Desktop browsers without Web Share Level 2 fallback to direct browser download.
    await _downloadViaBrowser(fileName: fileName, bytes: bytes, isPdf: isPdf);
  }
}
