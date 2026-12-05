package com.example.data.firebase

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.util.Base64
import android.util.Log
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

sealed interface AvatarUploadResult {
    data class Success(val avatarDataUri: String) : AvatarUploadResult
    data class Error(val message: String) : AvatarUploadResult
}

/**
 * Handles permanent cloud profile pictures stored directly in Cloud Firestore (no Firebase Storage
 * or Blaze billing plan required):
 * 1. Immediately copies Photo Picker URI into an app cache file before temporary grants expire.
 * 2. Center-crops and scales to 200x200 JPEG, stepping down compression quality so the Base64
 *    string stays compact (~15-60 KB, well under Firestore's 1 MiB document limit).
 * 3. Saves `avatarBase64` and `avatarUrl` (`data:image/jpeg;base64,...`) to `users/{uid}` and
 *    `leaderboard/{uid}` in Cloud Firestore.
 */
class ProfileAvatarRepository(
    private val context: Context,
    private val authRepository: AuthRepository
) {
    companion object {
        private const val TAG = "RoyalChessAvatarRepo"
        private const val AVATAR_TARGET_SIZE_PX = 200
        private const val FALLBACK_SMALL_SIZE_PX = 160
        private const val MAX_RAW_JPEG_BYTES = 45 * 1024 // ~60 KB Base64, safely << 1 MiB Firestore limit
        private const val MAX_AVATAR_CHAR_LENGTH = 800_000
        private val COMPRESSION_QUALITIES = intArrayOf(75, 62, 50, 40, 30)
        private const val DATA_URI_PREFIX = "data:image/jpeg;base64,"

        /**
         * Returns true if [value] is an HTTP(S) URL or a valid compact Base64 data URI.
         */
        fun isValidAvatarValue(value: String): Boolean {
            val trimmed = value.trim()
            if (trimmed.isBlank()) return false
            return trimmed.startsWith("http://") ||
                trimmed.startsWith("https://") ||
                (trimmed.startsWith("data:image/") && trimmed.contains(";base64,"))
        }

        /**
         * Normalizes any stored avatar field (`avatarBase64`, `avatarUrl`, `photoUrl`) into a
         * uniform `data:image/jpeg;base64,...` data URI or `https://...` URL for UI/sync.
         */
        fun normalizeAvatarForCloud(vararg candidates: String?): String {
            for (rawCandidate in candidates) {
                val value = rawCandidate?.trim().orEmpty()
                if (value.isBlank()) continue
                if (value.startsWith("http://") || value.startsWith("https://")) {
                    return value
                }
                if (value.startsWith("data:image/") && value.contains(";base64,")) {
                    if (value.length <= MAX_AVATAR_CHAR_LENGTH) {
                        return value
                    }
                    continue
                }
                // Treat raw Base64 strings from `avatarBase64` cleanly
                val sanitized = value.replace("\\s".toRegex(), "")
                if (sanitized.length in 32..MAX_AVATAR_CHAR_LENGTH) {
                    return "$DATA_URI_PREFIX$sanitized"
                }
            }
            return ""
        }

        /**
         * Extracts the raw Base64 payload from a `data:image/...;base64,...` URI (or returns raw Base64).
         */
        fun extractRawBase64(avatarValue: String): String {
            val trimmed = avatarValue.trim()
            if (trimmed.isBlank() || trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
                return ""
            }
            val payload = if (trimmed.contains(";base64,")) {
                trimmed.substringAfter(";base64,")
            } else {
                trimmed
            }
            return payload.replace("\\s".toRegex(), "")
        }

        /**
         * Decodes a `data:image/...;base64,...` URI or raw Base64 string into raw JPEG/PNG bytes
         * for Coil image rendering. Returns null for HTTP URLs, blanks, or invalid Base64.
         */
        fun decodeBase64Bytes(avatarValue: String): ByteArray? {
            val trimmed = avatarValue.trim()
            if (trimmed.isBlank() || trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
                return null
            }
            val rawPayload = extractRawBase64(trimmed)
            if (rawPayload.isBlank()) return null
            return try {
                val decoded = Base64.decode(rawPayload, Base64.DEFAULT)
                if (decoded.isNotEmpty()) decoded else null
            } catch (_: IllegalArgumentException) {
                try {
                    val decodedUrlSafe = Base64.decode(rawPayload, Base64.URL_SAFE)
                    if (decodedUrlSafe.isNotEmpty()) decodedUrlSafe else null
                } catch (_: IllegalArgumentException) {
                    null
                }
            }
        }

        /**
         * Immediately copies the Photo Picker / ContentResolver URI into an app-private temp
         * cache file on the caller's context before any dispatcher switch, guaranteeing
         * temporary URI read permissions never expire before decoding.
         */
        fun copyUriToTempCacheFile(context: Context, sourceUri: Uri): File? {
            return try {
                val cacheDir = File(context.cacheDir, "avatar_picks").apply { mkdirs() }
                val tempFile = File(cacheDir, "pick_${System.currentTimeMillis()}.tmp")
                val resolver = context.contentResolver

                val copied = resolver.openInputStream(sourceUri)?.use { input ->
                    FileOutputStream(tempFile).use { output ->
                        input.copyTo(output, bufferSize = 16 * 1024)
                    }
                    true
                } ?: resolver.openFileDescriptor(sourceUri, "r")?.use { pfd ->
                    FileInputStream(pfd.fileDescriptor).use { input ->
                        FileOutputStream(tempFile).use { output ->
                            input.copyTo(output, bufferSize = 16 * 1024)
                        }
                    }
                    true
                } ?: false

                if (copied && tempFile.exists() && tempFile.length() > 0L) {
                    tempFile
                } else {
                    tempFile.delete()
                    null
                }
            } catch (t: Throwable) {
                Log.w(TAG, "Failed to copy selected photo URI to cache: ${t.message}")
                null
            }
        }
    }

    suspend fun uploadProfilePhoto(sourceUri: Uri): AvatarUploadResult {
        val tempFile = copyUriToTempCacheFile(context, sourceUri)
            ?: return AvatarUploadResult.Error("Could not read the selected image. Please choose another photo.")
        return uploadProfilePhotoFromCacheFile(tempFile)
    }

    suspend fun uploadProfilePhotoFromCacheFile(tempCacheFile: File): AvatarUploadResult = withContext(Dispatchers.IO) {
        try {
            if (!FirebaseAvailability.isConfigured(context)) {
                return@withContext AvatarUploadResult.Error(
                    "Cloud Firestore is unavailable in this build. Install the Firebase-configured APK and try again."
                )
            }
            val uid = authRepository.currentCloudUid()
            if (uid.isNullOrBlank()) {
                return@withContext AvatarUploadResult.Error(
                    "Your session is currently local-only. Sign out and sign in again (or create an account) to save your profile picture to Cloud Firestore."
                )
            }

            val jpegBytes = decodeResizeToCompactJpegBytes(tempCacheFile)
                ?: return@withContext AvatarUploadResult.Error(
                    "Could not process the selected image. Please try a JPG or PNG photo."
                )

            val rawBase64 = Base64.encodeToString(jpegBytes, Base64.NO_WRAP)
            if (rawBase64.isBlank()) {
                return@withContext AvatarUploadResult.Error("Could not encode profile picture. Please try again.")
            }

            val avatarDataUri = "$DATA_URI_PREFIX$rawBase64"

            val db = FirebaseFirestore.getInstance()
            val avatarPatch = mapOf(
                "uid" to uid,
                "avatarBase64" to rawBase64,
                "avatarUrl" to avatarDataUri,
                "photoUrl" to avatarDataUri,
                "updatedAt" to FieldValue.serverTimestamp()
            )

            db.collection("users")
                .document(uid)
                .set(avatarPatch, SetOptions.merge())
                .awaitResult()

            runCatching {
                db.collection("leaderboard")
                    .document(uid)
                    .set(avatarPatch, SetOptions.merge())
                    .awaitResult()
            }

            AvatarUploadResult.Success(avatarDataUri = avatarDataUri)
        } catch (t: Throwable) {
            val firestoreEx = (t as? FirebaseFirestoreException) ?: (t.cause as? FirebaseFirestoreException)
            Log.w(TAG, "Firestore Base64 profile photo save failed (code=${firestoreEx?.code}): ${t.message}")
            val message = when (firestoreEx?.code) {
                FirebaseFirestoreException.Code.PERMISSION_DENIED ->
                    "Cloud Firestore permission denied. Verify Firestore security rules allow writing users/{uid}."
                FirebaseFirestoreException.Code.UNAVAILABLE,
                FirebaseFirestoreException.Code.DEADLINE_EXCEEDED ->
                    "Cloud Firestore is unreachable right now. Check your internet connection and try again."
                FirebaseFirestoreException.Code.NOT_FOUND,
                FirebaseFirestoreException.Code.FAILED_PRECONDITION ->
                    "Cloud Firestore database is not enabled yet for this Firebase project."
                else ->
                    "Could not save profile photo to Cloud Firestore. Check your internet connection and try again."
            }
            AvatarUploadResult.Error(message)
        } finally {
            runCatching { if (tempCacheFile.exists()) tempCacheFile.delete() }
        }
    }

    suspend fun deleteAvatar(uid: String?) = withContext(Dispatchers.IO) {
        if (!FirebaseAvailability.isConfigured(context) || uid.isNullOrBlank()) return@withContext
        runCatching {
            val db = FirebaseFirestore.getInstance()
            val clearPatch = mapOf(
                "avatarBase64" to "",
                "avatarUrl" to "",
                "photoUrl" to ""
            )
            db.collection("users").document(uid).set(clearPatch, SetOptions.merge()).awaitResult()
            db.collection("leaderboard").document(uid).set(clearPatch, SetOptions.merge()).awaitResult()
        }.onFailure { error ->
            Log.d(TAG, "Firestore avatar clear skipped: ${error.message}")
        }
    }

    private fun decodeResizeToCompactJpegBytes(file: File): ByteArray? {
        if (!file.exists() || file.length() <= 0L) return null

        val decodedBitmap = decodeWithImageDecoder(file) ?: decodeWithBitmapFactory(file) ?: return null
        return try {
            val squareSize = minOf(decodedBitmap.width, decodedBitmap.height)
            if (squareSize <= 0) return null

            val xOffset = (decodedBitmap.width - squareSize) / 2
            val yOffset = (decodedBitmap.height - squareSize) / 2
            val cropped = Bitmap.createBitmap(decodedBitmap, xOffset, yOffset, squareSize, squareSize)
            if (cropped !== decodedBitmap) decodedBitmap.recycle()

            val scaled200 = if (cropped.width != AVATAR_TARGET_SIZE_PX || cropped.height != AVATAR_TARGET_SIZE_PX) {
                Bitmap.createScaledBitmap(
                    cropped,
                    AVATAR_TARGET_SIZE_PX,
                    AVATAR_TARGET_SIZE_PX,
                    true
                ).also {
                    if (it !== cropped) cropped.recycle()
                }
            } else {
                cropped
            }

            val output = ByteArrayOutputStream()
            var bestBytes: ByteArray? = null

            for (quality in COMPRESSION_QUALITIES) {
                output.reset()
                if (scaled200.compress(Bitmap.CompressFormat.JPEG, quality, output)) {
                    val candidate = output.toByteArray()
                    bestBytes = candidate
                    if (candidate.size <= MAX_RAW_JPEG_BYTES) {
                        scaled200.recycle()
                        return candidate
                    }
                }
            }

            // Extra downscale guard for very noisy images so Firestore document stays well under 1 MiB
            val scaledSmall = Bitmap.createScaledBitmap(
                scaled200,
                FALLBACK_SMALL_SIZE_PX,
                FALLBACK_SMALL_SIZE_PX,
                true
            )
            scaled200.recycle()
            output.reset()
            if (scaledSmall.compress(Bitmap.CompressFormat.JPEG, 45, output)) {
                val compact = output.toByteArray()
                if (compact.isNotEmpty()) bestBytes = compact
            }
            scaledSmall.recycle()
            bestBytes?.takeIf { it.isNotEmpty() }
        } catch (t: Throwable) {
            Log.w(TAG, "Bitmap crop/JPEG compression failed: ${t.message}")
            runCatching { if (!decodedBitmap.isRecycled) decodedBitmap.recycle() }
            null
        }
    }

    private fun decodeWithImageDecoder(file: File): Bitmap? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return null
        return try {
            val source = ImageDecoder.createSource(file)
            ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val rawW = info.size.width
                val rawH = info.size.height
                val minSide = minOf(rawW, rawH)
                val targetMin = AVATAR_TARGET_SIZE_PX * 2
                if (minSide > targetMin) {
                    val scale = targetMin.toFloat() / minSide.toFloat()
                    val targetW = (rawW * scale).toInt().coerceAtLeast(AVATAR_TARGET_SIZE_PX)
                    val targetH = (rawH * scale).toInt().coerceAtLeast(AVATAR_TARGET_SIZE_PX)
                    decoder.setTargetSize(targetW, targetH)
                }
            }
        } catch (t: Throwable) {
            Log.w(TAG, "ImageDecoder failed, falling back to BitmapFactory: ${t.message}")
            null
        }
    }

    private fun decodeWithBitmapFactory(file: File): Bitmap? {
        return try {
            val boundsOptions = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            FileInputStream(file).use { stream ->
                BitmapFactory.decodeStream(stream, null, boundsOptions)
            }
            val rawW = boundsOptions.outWidth
            val rawH = boundsOptions.outHeight
            if (rawW <= 0 || rawH <= 0) return null

            var sampleSize = 1
            while ((rawW / sampleSize) > AVATAR_TARGET_SIZE_PX * 2 && (rawH / sampleSize) > AVATAR_TARGET_SIZE_PX * 2) {
                sampleSize *= 2
            }

            val decodeOptions = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            FileInputStream(file).use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOptions)
            }
        } catch (t: Throwable) {
            Log.w(TAG, "BitmapFactory decode failed: ${t.message}")
            null
        }
    }
}
