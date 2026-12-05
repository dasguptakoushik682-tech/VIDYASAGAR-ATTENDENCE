package com.example.data

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import android.util.Base64
import android.util.Log
import android.webkit.MimeTypeMap
import com.google.firebase.Firebase
import com.google.firebase.app
import com.google.firebase.storage.FirebaseStorage
import com.google.firebase.storage.storage
import com.google.firebase.storage.storageMetadata
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.nio.ByteBuffer
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

data class StorageHealthStatus(
  val bucketConfigured: Boolean,
  val bucketName: String,
  val studentUploadPathTemplate: String = "avatars/students/{studentId}.jpg",
  val teacherUploadPathTemplate: String = "avatars/teachers/{teacherId}.jpg",
  val avatarFallbackMode: String =
    "Cloud photo sync (Firebase Storage with automatic compressed Firestore backup + Male/Female avatars)",
)

data class PhotoUploadDiagnostics(
  val selectedUri: String,
  val mimeType: String,
  val inputStreamResult: String,
  val decodeResult: String,
  val compressionResult: String,
)

data class PhotoUploadOutcome(
  val url: String,
  val storedInFirebaseStorage: Boolean,
  val statusMessage: String,
  val diagnostics: PhotoUploadDiagnostics? = null,
)

class StorageRepository {

  companion object {
    private const val TAG = "StorageRepo"
    private const val MAX_INPUT_BYTES = 25 * 1024 * 1024 // 25 MB safety limit
    private const val MAX_FALLBACK_JPEG_BYTES = 22_500 // ~30,000 Base64 chars (< 65,536 rule cap)

    private val SUPPORTED_IMAGE_MIMES =
      setOf(
        "image/jpeg",
        "image/jpg",
        "image/pjpeg",
        "image/png",
        "image/webp",
        "image/heic",
        "image/heif",
        "image/heic-sequence",
        "image/heif-sequence",
      )

    fun isSupportedProfileImageMime(mimeType: String?): Boolean {
      if (mimeType.isNullOrBlank()) return true // Unknown MIME falls through to magic bytes / decoder
      val normalized = mimeType.substringBefore(';').trim().lowercase(Locale.US)
      if (normalized in SUPPORTED_IMAGE_MIMES) return true
      return normalized.startsWith("image/") && normalized != "image/svg+xml"
    }

    fun detectImageMimeFromMagicBytes(bytes: ByteArray): String? {
      if (bytes.size >= 3 &&
        bytes[0] == 0xFF.toByte() &&
        bytes[1] == 0xD8.toByte() &&
        bytes[2] == 0xFF.toByte()
      ) {
        return "image/jpeg"
      }
      if (bytes.size >= 8 &&
        bytes[0] == 0x89.toByte() &&
        bytes[1] == 0x50.toByte() &&
        bytes[2] == 0x4E.toByte() &&
        bytes[3] == 0x47.toByte() &&
        bytes[4] == 0x0D.toByte() &&
        bytes[5] == 0x0A.toByte() &&
        bytes[6] == 0x1A.toByte() &&
        bytes[7] == 0x0A.toByte()
      ) {
        return "image/png"
      }
      if (bytes.size >= 12 &&
        bytes[0] == 'R'.code.toByte() &&
        bytes[1] == 'I'.code.toByte() &&
        bytes[2] == 'F'.code.toByte() &&
        bytes[3] == 'F'.code.toByte() &&
        bytes[8] == 'W'.code.toByte() &&
        bytes[9] == 'E'.code.toByte() &&
        bytes[10] == 'B'.code.toByte() &&
        bytes[11] == 'P'.code.toByte()
      ) {
        return "image/webp"
      }
      if (bytes.size >= 12 &&
        bytes[4] == 'f'.code.toByte() &&
        bytes[5] == 't'.code.toByte() &&
        bytes[6] == 'y'.code.toByte() &&
        bytes[7] == 'p'.code.toByte()
      ) {
        val brand = String(bytes, 8, 4, Charsets.US_ASCII).lowercase(Locale.US)
        return when (brand) {
          "heic", "heix", "hevc", "hevx" -> "image/heic"
          "mif1", "msf1", "heif" -> "image/heif"
          else -> null
        }
      }
      return null
    }
  }

  private data class LoadedUriImage(
    val bytes: ByteArray,
    val mimeType: String,
    val inputStreamResult: String,
  )

  private data class DecodedImage(
    val bitmap: Bitmap,
    val decodeResult: String,
  )

  private fun resolveStorage(): FirebaseStorage {
    val bucket = runCatching { Firebase.app.options.storageBucket }.getOrNull()?.trim().orEmpty()
    return if (bucket.isNotBlank()) {
      val normalized = if (bucket.startsWith("gs://")) bucket else "gs://$bucket"
      runCatching { Firebase.storage(normalized) }.getOrElse { Firebase.storage }
    } else {
      Firebase.storage
    }
  }

  fun inspectStorageConfiguration(): StorageHealthStatus {
    val configuredBucket =
      runCatching { Firebase.app.options.storageBucket }.getOrNull()?.trim().orEmpty()
        .ifBlank { runCatching { resolveStorage().reference.bucket }.getOrDefault("") }
    return StorageHealthStatus(
      bucketConfigured = configuredBucket.isNotBlank(),
      bucketName = configuredBucket.ifBlank { "Firestore Cloud Photo Fallback Active" },
    )
  }

  suspend fun deleteAllUploadedAvatars(): String =
    withContext(Dispatchers.IO) {
      val folders = listOf("avatars/students", "avatars/teachers", "avatars/admins")
      var deletedCount = 0
      var storageErrors = 0
      val storage = runCatching { resolveStorage() }.getOrNull()
      if (storage == null) {
        return@withContext "Storage unavailable; cleared all Firestore photo references."
      }
      for (folder in folders) {
        val listResult =
          try {
            storage.reference.child(folder).listAll().await()
          } catch (e: CancellationException) {
            throw e
          } catch (e: Exception) {
            storageErrors++
            Log.w(TAG, "Storage listAll skipped for $folder (${e.message})")
            null
          } ?: continue

        for (item in listResult.items) {
          try {
            item.delete().await()
            deletedCount++
          } catch (e: CancellationException) {
            throw e
          } catch (e: Exception) {
            storageErrors++
            Log.w(TAG, "Failed to delete storage item ${item.path}: ${e.message}")
          }
        }
      }
      if (storageErrors > 0 && deletedCount == 0) {
        "Cleared all Firestore photo URLs/avatars (Storage bucket unprovisioned or empty)."
      } else {
        "Deleted $deletedCount Firebase Storage photo(s) and cleared all Firestore photo references."
      }
    }

  suspend fun uploadProfilePhoto(
    context: Context,
    folder: String,
    ownerId: String,
    uri: Uri,
  ): Result<String> = uploadProfilePhotoWithDetails(context, folder, ownerId, uri).map { it.url }

  suspend fun uploadProfilePhotoWithDetails(
    context: Context,
    folder: String,
    ownerId: String,
    uri: Uri,
  ): Result<PhotoUploadOutcome> {
    val selectedUriStr = uri.toString()
    var resolvedMime = "unknown"
    var streamDiag = "not attempted"
    var decodeDiag = "not attempted"
    var compressionDiag = "not attempted"

    return try {
      require(folder in setOf("students", "teachers", "admins")) {
        "Unsupported storage folder: $folder"
      }
      require(ownerId.isNotBlank()) { "Owner ID is required for photo upload." }

      val loaded = loadImageBytesFromUri(context, uri)
      resolvedMime = loaded.mimeType
      streamDiag = loaded.inputStreamResult

      val decoded = decodeBytesToOrientedBitmap(context, loaded.bytes, loaded.mimeType, maxDim = 512)
      decodeDiag = decoded.decodeResult
      val orientedBitmap = decoded.bitmap

      val storageBytes =
        try {
          compressBitmapToJpeg(orientedBitmap, quality = 82)
        } catch (t: Throwable) {
          orientedBitmap.recycle()
          throw t
        }

      val storageResult =
        runCatching {
          val storage = resolveStorage()
          val ref = storage.reference.child("avatars/$folder/$ownerId.jpg")
          val metadata = storageMetadata {
            contentType = "image/jpeg"
            setCustomMetadata("ownerId", ownerId)
            setCustomMetadata("folder", folder)
          }
          ref.putBytes(storageBytes, metadata).await()
          ref.downloadUrl.await().toString()
        }

      val storageUrl = storageResult.getOrNull()
      if (!storageUrl.isNullOrBlank()) {
        val width = orientedBitmap.width
        val height = orientedBitmap.height
        orientedBitmap.recycle()
        compressionDiag =
          "Firebase Storage JPEG ${storageBytes.size} bytes (${width}x$height)"
        val diagnostics =
          PhotoUploadDiagnostics(
            selectedUri = selectedUriStr,
            mimeType = resolvedMime,
            inputStreamResult = streamDiag,
            decodeResult = decodeDiag,
            compressionResult = compressionDiag,
          )
        logDiagnostics("SUCCESS (Firebase Storage)", diagnostics)
        return Result.success(
          PhotoUploadOutcome(
            url = storageUrl,
            storedInFirebaseStorage = true,
            statusMessage = "Profile photo uploaded to Firebase Storage!",
            diagnostics = diagnostics,
          )
        )
      }

      val storageErr = storageResult.exceptionOrNull()
      if (storageErr is CancellationException) {
        orientedBitmap.recycle()
        throw storageErr
      }
      Log.w(
        TAG,
        "Firebase Storage unavailable (${storageErr?.message}); using compressed Firestore photo sync.",
      )

      val (dataUrl, compactSize) = buildCompactDataUrl(orientedBitmap)
      orientedBitmap.recycle()
      compressionDiag =
        "Firestore DataURL JPEG $compactSize bytes (${dataUrl.length} chars; initial 512px JPEG=${storageBytes.size} bytes)"
      val diagnostics =
        PhotoUploadDiagnostics(
          selectedUri = selectedUriStr,
          mimeType = resolvedMime,
          inputStreamResult = streamDiag,
          decodeResult = decodeDiag,
          compressionResult = compressionDiag,
        )
      logDiagnostics("SUCCESS (Firestore Cloud Fallback)", diagnostics)

      Result.success(
        PhotoUploadOutcome(
          url = dataUrl,
          storedInFirebaseStorage = false,
          statusMessage = "Profile photo saved and synced to Firestore!",
          diagnostics = diagnostics,
        )
      )
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      val failedDiagnostics =
        PhotoUploadDiagnostics(
          selectedUri = selectedUriStr,
          mimeType = resolvedMime,
          inputStreamResult = streamDiag,
          decodeResult = decodeDiag,
          compressionResult = compressionDiag,
        )
      logDiagnostics("FAILED (${e.localizedMessage ?: e::class.java.simpleName})", failedDiagnostics, e)
      Result.failure(
        IllegalStateException(
          "Could not read selected image. Keeping default avatar (${e.localizedMessage ?: "Invalid image"})."
        )
      )
    }
  }

  private fun logDiagnostics(
    status: String,
    diag: PhotoUploadDiagnostics,
    error: Throwable? = null,
  ) {
    val msg =
      "[PhotoDiagnostics] Status=$status | Selected URI=${diag.selectedUri} | " +
        "MIME Type=${diag.mimeType} | InputStream Result=${diag.inputStreamResult} | " +
        "Decode Result=${diag.decodeResult} | Compression Result=${diag.compressionResult}"
    if (error != null) Log.w(TAG, msg, error) else Log.i(TAG, msg)
  }

  private suspend fun loadImageBytesFromUri(context: Context, uri: Uri): LoadedUriImage =
    withContext(Dispatchers.IO) {
      val appContext = context.applicationContext ?: context
      val resolver = appContext.contentResolver

      // Persist read grant when supported by document pickers (Photo Picker URIs throw SecurityException, which is expected).
      runCatching {
        resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
      }

      val resolverMime = runCatching { resolver.getType(uri) }.getOrNull()
      val displayName = queryDisplayName(resolver, uri)
      val guessedExtMime =
        displayName
          ?.substringAfterLast('.', "")
          ?.takeIf { it.isNotBlank() }
          ?.let { MimeTypeMap.getSingleton().getMimeTypeFromExtension(it.lowercase(Locale.US)) }
          ?: MimeTypeMap.getFileExtensionFromUrl(uri.toString())
            .takeIf { it.isNotBlank() }
            ?.let { MimeTypeMap.getSingleton().getMimeTypeFromExtension(it.lowercase(Locale.US)) }

      val candidateMime = resolverMime ?: guessedExtMime ?: "unknown"
      if (candidateMime != "unknown" && !isSupportedProfileImageMime(candidateMime)) {
        throw IllegalArgumentException("Unsupported file type: $candidateMime")
      }

      val errors = mutableListOf<String>()
      val opened =
        openStreamWithFallbacks(resolver, uri, errors)
          ?: throw IllegalArgumentException(
            "Cannot open selected image (${errors.joinToString("; ").ifBlank { "no stream" }})"
          )

      val (sourceMethod, rawStream) = opened
      val bytes =
        rawStream.use { input ->
          readStreamUpTo(input, MAX_INPUT_BYTES)
        }

      if (bytes.isEmpty()) {
        throw IllegalArgumentException("Selected image file is empty (opened via $sourceMethod)")
      }

      val magicMime = detectImageMimeFromMagicBytes(bytes)
      val effectiveMime = magicMime ?: candidateMime
      if (effectiveMime != "unknown" && !isSupportedProfileImageMime(effectiveMime)) {
        throw IllegalArgumentException("Unsupported image format: $effectiveMime")
      }

      LoadedUriImage(
        bytes = bytes,
        mimeType = effectiveMime,
        inputStreamResult = "OK via $sourceMethod (${bytes.size} bytes)",
      )
    }

  private fun openStreamWithFallbacks(
    resolver: ContentResolver,
    uri: Uri,
    errors: MutableList<String>,
  ): Pair<String, InputStream>? {
    // 1. Standard ContentResolver.openInputStream
    runCatching { resolver.openInputStream(uri) }
      .onSuccess { stream ->
        if (stream != null) return "openInputStream" to stream
        errors += "openInputStream returned null"
      }
      .onFailure { errors += "openInputStream: ${it.localizedMessage ?: it::class.java.simpleName}" }

    // 2. AssetFileDescriptor
    runCatching { resolver.openAssetFileDescriptor(uri, "r")?.createInputStream() }
      .onSuccess { stream ->
        if (stream != null) return "openAssetFileDescriptor" to stream
        errors += "openAssetFileDescriptor returned null"
      }
      .onFailure {
        errors += "openAssetFileDescriptor: ${it.localizedMessage ?: it::class.java.simpleName}"
      }

    // 3. TypedAssetFileDescriptor (handles cloud/virtual providers such as Google Photos / Drive)
    val streamTypes =
      runCatching { resolver.getStreamTypes(uri, "image/*")?.toList().orEmpty() }
        .getOrDefault(emptyList())
    val typedCandidates = (streamTypes + "image/*").distinct()
    for (mime in typedCandidates) {
      runCatching { resolver.openTypedAssetFileDescriptor(uri, mime, null)?.createInputStream() }
        .onSuccess { stream ->
          if (stream != null) return "openTypedAssetFileDescriptor($mime)" to stream
        }
        .onFailure {
          errors += "openTypedAssetFileDescriptor($mime): ${it.localizedMessage ?: it::class.java.simpleName}"
        }
    }

    // 4. ParcelFileDescriptor
    runCatching {
      resolver.openFileDescriptor(uri, "r")?.let { ParcelFileDescriptor.AutoCloseInputStream(it) }
    }
      .onSuccess { stream ->
        if (stream != null) return "openFileDescriptor" to stream
        errors += "openFileDescriptor returned null"
      }
      .onFailure {
        errors += "openFileDescriptor: ${it.localizedMessage ?: it::class.java.simpleName}"
      }

    // 5. Direct file:// fallback
    if (uri.scheme.equals(ContentResolver.SCHEME_FILE, ignoreCase = true) && !uri.path.isNullOrBlank()) {
      runCatching { FileInputStream(File(uri.path!!)) }
        .onSuccess { stream -> return "FileInputStream" to stream }
        .onFailure { errors += "FileInputStream: ${it.localizedMessage ?: it::class.java.simpleName}" }
    }

    return null
  }

  private fun queryDisplayName(resolver: ContentResolver, uri: Uri): String? {
    return runCatching {
      resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
        if (cursor.moveToFirst()) {
          val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
          if (idx >= 0) cursor.getString(idx) else null
        } else {
          null
        }
      }
    }.getOrNull()
  }

  private fun readStreamUpTo(input: InputStream, maxBytes: Int): ByteArray {
    val buffer = ByteArray(16 * 1024)
    val out = ByteArrayOutputStream()
    var total = 0
    while (true) {
      val read = input.read(buffer)
      if (read <= 0) break
      total += read
      if (total > maxBytes) {
        throw IllegalArgumentException("Image exceeds maximum 25 MB limit")
      }
      out.write(buffer, 0, read)
    }
    return out.toByteArray()
  }

  private suspend fun decodeBytesToOrientedBitmap(
    context: Context,
    bytes: ByteArray,
    mimeType: String,
    maxDim: Int,
  ): DecodedImage =
    withContext(Dispatchers.IO) {
      // Android 9 (API 28)+ ImageDecoder handles JPG, JPEG, PNG, WEBP, HEIC, HEIF AND applies EXIF orientation automatically.
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        val imageDecoderResult =
          runCatching {
            val source = ImageDecoder.createSource(ByteBuffer.wrap(bytes))
            var origW = 0
            var origH = 0
            val bmp =
              ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                // Must be software-backed so Bitmap.compress / scaling never throws on Hardware bitmaps.
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                origW = info.size.width.coerceAtLeast(1)
                origH = info.size.height.coerceAtLeast(1)
                val ratio = minOf(maxDim.toFloat() / origW, maxDim.toFloat() / origH, 1f)
                if (ratio < 1f) {
                  decoder.setTargetSize(
                    (origW * ratio).toInt().coerceAtLeast(1),
                    (origH * ratio).toInt().coerceAtLeast(1),
                  )
                }
              }
            DecodedImage(
              bitmap = bmp,
              decodeResult =
                "ImageDecoder OK ($mimeType, orig=${origW}x$origH -> ${bmp.width}x${bmp.height}, EXIF auto-applied)",
            )
          }
        imageDecoderResult.getOrNull()?.let { return@withContext it }

        // Secondary API 28+ attempt via cache temp file (some HEIC/HEIF OEM codecs prefer file-backed source)
        val tempFileResult =
          runCatching {
            val cacheDir = (context.applicationContext ?: context).cacheDir
            val ext =
              when (mimeType) {
                "image/heic", "image/heic-sequence" -> ".heic"
                "image/heif", "image/heif-sequence" -> ".heif"
                "image/webp" -> ".webp"
                "image/png" -> ".png"
                else -> ".jpg"
              }
            val tmp = File.createTempFile("vsa_decode_", ext, cacheDir)
            try {
              tmp.writeBytes(bytes)
              var origW = 0
              var origH = 0
              val bmp =
                ImageDecoder.decodeBitmap(ImageDecoder.createSource(tmp)) { decoder, info, _ ->
                  decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                  origW = info.size.width.coerceAtLeast(1)
                  origH = info.size.height.coerceAtLeast(1)
                  val ratio = minOf(maxDim.toFloat() / origW, maxDim.toFloat() / origH, 1f)
                  if (ratio < 1f) {
                    decoder.setTargetSize(
                      (origW * ratio).toInt().coerceAtLeast(1),
                      (origH * ratio).toInt().coerceAtLeast(1),
                    )
                  }
                }
              DecodedImage(
                bitmap = bmp,
                decodeResult =
                  "ImageDecoder(TempFile) OK ($mimeType, orig=${origW}x$origH -> ${bmp.width}x${bmp.height}, EXIF auto-applied)",
              )
            } finally {
              tmp.delete()
            }
          }
        tempFileResult.getOrNull()?.let { return@withContext it }
      }

      // BitmapFactory path (API < 28 or fallback)
      val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
      BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)

      if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
        throw IllegalArgumentException("Unsupported or corrupted image format ($mimeType)")
      }

      var sampleSize = 1
      val rawW = bounds.outWidth.coerceAtLeast(1)
      val rawH = bounds.outHeight.coerceAtLeast(1)
      while ((rawW / sampleSize) > maxDim * 2 || (rawH / sampleSize) > maxDim * 2) {
        sampleSize *= 2
      }

      val decodeOpts =
        BitmapFactory.Options().apply {
          inSampleSize = sampleSize
          inPreferredConfig = Bitmap.Config.ARGB_8888
        }
      val decoded =
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts)
          ?: throw IllegalArgumentException("Could not decode image pixels ($mimeType)")

      val exifOrientation = readExifOrientation(bytes)
      val oriented = applyExifOrientation(decoded, exifOrientation)

      val ratio = minOf(maxDim.toFloat() / oriented.width, maxDim.toFloat() / oriented.height, 1f)
      val finalBmp =
        if (ratio < 1f) {
          val targetW = (oriented.width * ratio).toInt().coerceAtLeast(1)
          val targetH = (oriented.height * ratio).toInt().coerceAtLeast(1)
          Bitmap.createScaledBitmap(oriented, targetW, targetH, true).also {
            if (it !== oriented) oriented.recycle()
          }
        } else {
          oriented
        }

      DecodedImage(
        bitmap = finalBmp,
        decodeResult =
          "BitmapFactory OK ($mimeType, orig=${rawW}x$rawH, sample=$sampleSize, exif=$exifOrientation -> ${finalBmp.width}x${finalBmp.height})",
      )
    }

  private fun readExifOrientation(bytes: ByteArray): Int {
    return runCatching {
      ByteArrayInputStream(bytes).use { stream ->
        ExifInterface(stream).getAttributeInt(
          ExifInterface.TAG_ORIENTATION,
          ExifInterface.ORIENTATION_NORMAL,
        )
      }
    }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
  }

  private fun applyExifOrientation(source: Bitmap, orientation: Int): Bitmap {
    val matrix = Matrix()
    when (orientation) {
      ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.setScale(-1f, 1f)
      ExifInterface.ORIENTATION_ROTATE_180 -> matrix.setRotate(180f)
      ExifInterface.ORIENTATION_FLIP_VERTICAL -> {
        matrix.setRotate(180f)
        matrix.postScale(-1f, 1f)
      }
      ExifInterface.ORIENTATION_TRANSPOSE -> {
        matrix.setRotate(90f)
        matrix.postScale(-1f, 1f)
      }
      ExifInterface.ORIENTATION_ROTATE_90 -> matrix.setRotate(90f)
      ExifInterface.ORIENTATION_TRANSVERSE -> {
        matrix.setRotate(-90f)
        matrix.postScale(-1f, 1f)
      }
      ExifInterface.ORIENTATION_ROTATE_270 -> matrix.setRotate(270f)
      else -> return source
    }
    return Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true).also {
      if (it !== source) source.recycle()
    }
  }

  private suspend fun compressBitmapToJpeg(bitmap: Bitmap, quality: Int): ByteArray =
    withContext(Dispatchers.IO) {
      val out = ByteArrayOutputStream()
      val compressed = bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)
      if (!compressed) {
        throw IllegalStateException("Bitmap JPEG compression failed")
      }
      out.toByteArray()
    }

  private suspend fun buildCompactDataUrl(source: Bitmap): Pair<String, Int> =
    withContext(Dispatchers.IO) {
      val targetDims = listOf(192, 160, 128, 96)
      val qualities = listOf(78, 66, 54, 42)
      var smallestBytes: ByteArray? = null

      for (dim in targetDims) {
        val ratio = minOf(dim.toFloat() / source.width, dim.toFloat() / source.height, 1f)
        val w = (source.width * ratio).toInt().coerceAtLeast(1)
        val h = (source.height * ratio).toInt().coerceAtLeast(1)
        val scaled = if (ratio < 1f) Bitmap.createScaledBitmap(source, w, h, true) else source
        try {
          for (q in qualities) {
            val bytes = compressBitmapToJpeg(scaled, q)
            smallestBytes = bytes
            if (bytes.size <= MAX_FALLBACK_JPEG_BYTES) {
              val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
              return@withContext "data:image/jpeg;base64,$b64" to bytes.size
            }
          }
        } finally {
          if (scaled !== source) scaled.recycle()
        }
      }

      val finalBytes = smallestBytes ?: compressBitmapToJpeg(source, 40)
      val b64 = Base64.encodeToString(finalBytes, Base64.NO_WRAP)
      "data:image/jpeg;base64,$b64" to finalBytes.size
    }
}
