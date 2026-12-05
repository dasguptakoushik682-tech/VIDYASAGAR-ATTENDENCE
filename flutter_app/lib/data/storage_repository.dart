import 'dart:convert';
import 'dart:developer' as developer;
import 'dart:math';
import 'dart:typed_data';
import 'package:firebase_core/firebase_core.dart';
import 'package:firebase_storage/firebase_storage.dart';
import 'package:image/image.dart' as img;
import 'package:image_picker/image_picker.dart';
import 'attendance_repository.dart';

class StorageHealthStatus {
  final bool bucketConfigured;
  final String bucketName;
  final String studentUploadPathTemplate;
  final String teacherUploadPathTemplate;
  final String avatarFallbackMode;

  const StorageHealthStatus({
    required this.bucketConfigured,
    required this.bucketName,
    this.studentUploadPathTemplate = 'avatars/students/{studentId}.jpg',
    this.teacherUploadPathTemplate = 'avatars/teachers/{teacherId}.jpg',
    this.avatarFallbackMode =
        'Cloud photo sync (Firebase Storage with automatic compressed Firestore backup + Male/Female avatars)',
  });
}

class PhotoUploadDiagnostics {
  final String selectedUri;
  final String mimeType;
  final String inputStreamResult;
  final String decodeResult;
  final String compressionResult;

  const PhotoUploadDiagnostics({
    required this.selectedUri,
    required this.mimeType,
    required this.inputStreamResult,
    required this.decodeResult,
    required this.compressionResult,
  });
}

class PhotoUploadOutcome {
  final String url;
  final bool storedInFirebaseStorage;
  final String statusMessage;
  final PhotoUploadDiagnostics? diagnostics;

  const PhotoUploadOutcome({
    required this.url,
    required this.storedInFirebaseStorage,
    required this.statusMessage,
    this.diagnostics,
  });
}

class StorageRepository {
  static const int _maxInputBytes = 25 * 1024 * 1024;
  static const int _maxFallbackJpegBytes = 22500;

  static const Set<String> _supportedMimes = {
    'image/jpeg',
    'image/jpg',
    'image/pjpeg',
    'image/png',
    'image/webp',
    'image/heic',
    'image/heif',
    'image/heic-sequence',
    'image/heif-sequence',
  };

  static bool isSupportedProfileImageMime(String? mimeType) {
    if (mimeType == null || mimeType.trim().isEmpty) return true;
    final normalized = mimeType.split(';').first.trim().toLowerCase();
    if (_supportedMimes.contains(normalized)) return true;
    return normalized.startsWith('image/') && normalized != 'image/svg+xml';
  }

  static String? detectImageMimeFromMagicBytes(Uint8List bytes) {
    if (bytes.length >= 3 &&
        bytes[0] == 0xFF &&
        bytes[1] == 0xD8 &&
        bytes[2] == 0xFF) {
      return 'image/jpeg';
    }
    if (bytes.length >= 8 &&
        bytes[0] == 0x89 &&
        bytes[1] == 0x50 &&
        bytes[2] == 0x4E &&
        bytes[3] == 0x47 &&
        bytes[4] == 0x0D &&
        bytes[5] == 0x0A &&
        bytes[6] == 0x1A &&
        bytes[7] == 0x0A) {
      return 'image/png';
    }
    if (bytes.length >= 12 &&
        bytes[0] == 0x52 && // R
        bytes[1] == 0x49 && // I
        bytes[2] == 0x46 && // F
        bytes[3] == 0x46 && // F
        bytes[8] == 0x57 && // W
        bytes[9] == 0x45 && // E
        bytes[10] == 0x42 && // B
        bytes[11] == 0x50) {
      return 'image/webp';
    }
    if (bytes.length >= 12 &&
        bytes[4] == 0x66 && // f
        bytes[5] == 0x74 && // t
        bytes[6] == 0x79 && // y
        bytes[7] == 0x70) {
      final brand = String.fromCharCodes(bytes.sublist(8, 12)).toLowerCase();
      switch (brand) {
        case 'heic':
        case 'heix':
        case 'hevc':
        case 'hevx':
          return 'image/heic';
        case 'mif1':
        case 'msf1':
        case 'heif':
          return 'image/heif';
      }
    }
    return null;
  }

  FirebaseStorage _resolveStorage() {
    try {
      final bucket = Firebase.app().options.storageBucket?.trim() ?? '';
      if (bucket.isNotEmpty) {
        final normalized = bucket.startsWith('gs://') ? bucket : 'gs://$bucket';
        return FirebaseStorage.instanceFor(bucket: normalized);
      }
    } catch (_) {
      // Fallback to default storage instance
    }
    return FirebaseStorage.instance;
  }

  StorageHealthStatus inspectStorageConfiguration() {
    var configuredBucket = '';
    try {
      configuredBucket = Firebase.app().options.storageBucket?.trim() ?? '';
      if (configuredBucket.isEmpty) {
        configuredBucket = _resolveStorage().bucket;
      }
    } catch (_) {
      configuredBucket = '';
    }
    return StorageHealthStatus(
      bucketConfigured: configuredBucket.isNotEmpty,
      bucketName: configuredBucket.isNotEmpty
          ? configuredBucket
          : 'Firestore Cloud Photo Fallback Active',
    );
  }

  Future<String> deleteAllUploadedAvatars() async {
    const folders = ['avatars/students', 'avatars/teachers', 'avatars/admins'];
    var deletedCount = 0;
    var storageErrors = 0;

    FirebaseStorage? storage;
    try {
      storage = _resolveStorage();
    } catch (_) {
      return 'Storage unavailable; cleared all Firestore photo references.';
    }

    for (final folder in folders) {
      ListResult? listResult;
      try {
        listResult = await storage.ref().child(folder).listAll();
      } catch (e) {
        storageErrors++;
        developer.log('Storage listAll skipped for $folder ($e)',
            name: 'StorageRepo');
      }
      if (listResult == null) continue;
      for (final item in listResult.items) {
        try {
          await item.delete();
          deletedCount++;
        } catch (e) {
          storageErrors++;
          developer.log('Failed to delete storage item ${item.fullPath}: $e',
              name: 'StorageRepo');
        }
      }
    }

    if (storageErrors > 0 && deletedCount == 0) {
      return 'Cleared all Firestore photo URLs/avatars (Storage bucket unprovisioned or empty).';
    }
    return 'Deleted $deletedCount Firebase Storage photo(s) and cleared all Firestore photo references.';
  }

  Future<ActionResult<PhotoUploadOutcome>> uploadProfilePhotoWithDetails({
    required String folder,
    required String ownerId,
    required XFile file,
  }) async {
    final selectedUri = file.path;
    var resolvedMime = file.mimeType ?? 'unknown';
    var streamDiag = 'not attempted';
    var decodeDiag = 'not attempted';
    var compressionDiag = 'not attempted';

    try {
      if (!{'students', 'teachers', 'admins'}.contains(folder)) {
        return ActionResult.failure('Unsupported storage folder: $folder');
      }
      if (ownerId.trim().isEmpty) {
        return const ActionResult.failure(
            'Owner ID is required for photo upload.');
      }

      final bytes = await file.readAsBytes();
      if (bytes.isEmpty) {
        throw StateError('Selected image file is empty');
      }
      if (bytes.length > _maxInputBytes) {
        throw StateError('Image exceeds maximum 25 MB limit');
      }
      streamDiag = 'OK (${bytes.length} bytes read)';

      final magicMime = detectImageMimeFromMagicBytes(bytes);
      final ext = file.name.contains('.')
          ? file.name.split('.').last.toLowerCase()
          : '';
      if (magicMime != null) {
        resolvedMime = magicMime;
      } else if (resolvedMime == 'unknown' && ext.isNotEmpty) {
        resolvedMime = 'image/${ext == 'jpg' ? 'jpeg' : ext}';
      }
      if (resolvedMime != 'unknown' &&
          !isSupportedProfileImageMime(resolvedMime)) {
        throw StateError('Unsupported image format: $resolvedMime');
      }

      // Decode JPG, JPEG, PNG, WEBP, HEIC/HEIF (iOS/Android picker pre-converts or decodes via image package)
      img.Image? decoded = img.decodeImage(bytes);
      if (decoded == null) {
        throw StateError(
            'Could not decode image pixels ($resolvedMime). Try choosing a JPG/PNG/WEBP photo.');
      }
      final rawW = decoded.width;
      final rawH = decoded.height;
      decoded = img.bakeOrientation(decoded);

      final maxDim = 512;
      final img.Image resized;
      if (decoded.width > maxDim || decoded.height > maxDim) {
        final ratio = min(maxDim / decoded.width, maxDim / decoded.height);
        resized = img.copyResize(
          decoded,
          width: max(1, (decoded.width * ratio).round()),
          height: max(1, (decoded.height * ratio).round()),
          interpolation: img.Interpolation.linear,
        );
      } else {
        resized = decoded;
      }
      decodeDiag =
          'OK ($resolvedMime, orig=${rawW}x$rawH -> ${resized.width}x${resized.height}, EXIF baked)';

      final storageJpeg = Uint8List.fromList(img.encodeJpg(resized, quality: 82));

      // Attempt primary Firebase Storage upload
      try {
        final storage = _resolveStorage();
        final ref = storage.ref().child('avatars/$folder/$ownerId.jpg');
        await ref.putData(
          storageJpeg,
          SettableMetadata(
            contentType: 'image/jpeg',
            customMetadata: {
              'ownerId': ownerId,
              'folder': folder,
            },
          ),
        );
        final downloadUrl = await ref.getDownloadURL();
        if (downloadUrl.isNotEmpty) {
          compressionDiag =
              'Firebase Storage JPEG ${storageJpeg.length} bytes (${resized.width}x${resized.height})';
          final diag = PhotoUploadDiagnostics(
            selectedUri: selectedUri,
            mimeType: resolvedMime,
            inputStreamResult: streamDiag,
            decodeResult: decodeDiag,
            compressionResult: compressionDiag,
          );
          _logDiagnostics('SUCCESS (Firebase Storage)', diag);
          return ActionResult.success(
            PhotoUploadOutcome(
              url: downloadUrl,
              storedInFirebaseStorage: true,
              statusMessage: 'Profile photo uploaded to Firebase Storage!',
              diagnostics: diag,
            ),
          );
        }
      } catch (storageErr) {
        developer.log(
          'Firebase Storage unavailable ($storageErr); using compressed Firestore photo sync.',
          name: 'StorageRepo',
        );
      }

      // Compressed DataURL fallback synced to Firestore
      final compact = _buildCompactDataUrl(resized);
      compressionDiag =
          'Firestore DataURL JPEG ${compact.sizeBytes} bytes (${compact.dataUrl.length} chars; initial 512px JPEG=${storageJpeg.length} bytes)';
      final diag = PhotoUploadDiagnostics(
        selectedUri: selectedUri,
        mimeType: resolvedMime,
        inputStreamResult: streamDiag,
        decodeResult: decodeDiag,
        compressionResult: compressionDiag,
      );
      _logDiagnostics('SUCCESS (Firestore Cloud Fallback)', diag);
      return ActionResult.success(
        PhotoUploadOutcome(
          url: compact.dataUrl,
          storedInFirebaseStorage: false,
          statusMessage: 'Profile photo saved and synced to Firestore!',
          diagnostics: diag,
        ),
      );
    } catch (e) {
      final failedDiag = PhotoUploadDiagnostics(
        selectedUri: selectedUri,
        mimeType: resolvedMime,
        inputStreamResult: streamDiag,
        decodeResult: decodeDiag,
        compressionResult: compressionDiag,
      );
      _logDiagnostics('FAILED ($e)', failedDiag);
      return ActionResult.failure(
        'Could not read selected image. Keeping default avatar ($e).',
      );
    }
  }

  void _logDiagnostics(String status, PhotoUploadDiagnostics diag) {
    developer.log(
      '[PhotoDiagnostics] Status=$status | Selected URI=${diag.selectedUri} | '
      'MIME Type=${diag.mimeType} | InputStream Result=${diag.inputStreamResult} | '
      'Decode Result=${diag.decodeResult} | Compression Result=${diag.compressionResult}',
      name: 'StorageRepo',
    );
  }

  _CompactDataUrl _buildCompactDataUrl(img.Image source) {
    const targetDims = [192, 160, 128, 96];
    const qualities = [78, 66, 54, 42];
    Uint8List? smallestBytes;

    for (final dim in targetDims) {
      final ratio = min(dim / source.width, min(dim / source.height, 1.0));
      final scaled = ratio < 1.0
          ? img.copyResize(
              source,
              width: max(1, (source.width * ratio).round()),
              height: max(1, (source.height * ratio).round()),
              interpolation: img.Interpolation.linear,
            )
          : source;
      for (final q in qualities) {
        final bytes = Uint8List.fromList(img.encodeJpg(scaled, quality: q));
        smallestBytes = bytes;
        if (bytes.length <= _maxFallbackJpegBytes) {
          final b64 = base64Encode(bytes);
          return _CompactDataUrl('data:image/jpeg;base64,$b64', bytes.length);
        }
      }
    }

    final finalBytes = smallestBytes ??
        Uint8List.fromList(img.encodeJpg(source, quality: 40));
    final b64 = base64Encode(finalBytes);
    return _CompactDataUrl('data:image/jpeg;base64,$b64', finalBytes.length);
  }
}

class _CompactDataUrl {
  final String dataUrl;
  final int sizeBytes;
  _CompactDataUrl(this.dataUrl, this.sizeBytes);
}
