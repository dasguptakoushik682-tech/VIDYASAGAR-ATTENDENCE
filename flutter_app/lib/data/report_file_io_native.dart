import 'dart:io';
import 'dart:typed_data';
import 'dart:ui';
import 'package:path_provider/path_provider.dart';
import 'package:share_plus/share_plus.dart';

Future<String?> writeTempReportFile(String fileName, Uint8List bytes) async {
  final dir = await getTemporaryDirectory();
  final exportsDir = Directory('${dir.path}/exports');
  if (!await exportsDir.exists()) {
    await exportsDir.create(recursive: true);
  }
  final target = File('${exportsDir.path}/$fileName');
  await target.writeAsBytes(bytes, flush: true);
  return target.path;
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
  final xfile = filePath != null
      ? XFile(filePath, mimeType: mimeType)
      : XFile.fromData(bytes, name: fileName, mimeType: mimeType);
  await Share.shareXFiles(
    [xfile],
    subject: subject,
    sharePositionOrigin: sharePositionOrigin,
  );
}
