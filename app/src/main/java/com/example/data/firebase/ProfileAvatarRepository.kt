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
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

sealed interface AvatarUploadResult {
    data class Success(
        val avatarUrl: String,
        val photoBase64: String,
        val uploadedToCloud: Boolean
    ) : AvatarUploadResult
    data class Error(val message: String) : AvatarUploadResult
}

/**
 * Handles crash-proof profile picture reading (copying ContentResolver stream immediately
 * before switching dispatchers so temporary Photo Picker URI grants never expire),
 * resizing & center-cropping to exact 150x150 JPEG encoded as Base64 strictly under 50KB,
 * and persisting directly in the user's Cloud Firestore document (`users/{uid}.photoBase64`)
 * so profile pictures permanently survive logouts and sync across devices.
 */
class ProfileAvatarRepository(
    private val context: Context,
    private val authRepository: AuthRepository
) {
    companion object {
        private const val TAG = "RoyalChessAvatarRepo"
        private const val AVATAR_TARGET_SIZE_PX = 150
        private const val MAX_BASE64_CHARS = 49_500 // Strictly under 50KB
        private const val DATA_URI_PREFIX = "data:image/jpeg;base64,"
        private const val LOCAL_AVATAR_DIR = "avatars"

        fun toDataUri(photoBase64: String): String {
            val trimmed = photoBase64.trim()
            if (trimmed.isBlank()) return ""
            return if (trimmed.startsWith("data:image/")) trimmed else "$DATA_URI_PREFIX$trimmed"
        }

        fun extractBase64(avatarValue: String): String {
            val trimmed = avatarValue.trim()
            if (trimmed.isBlank()) return ""
            return when {
                trimmed.startsWith("data:image/") -> trimmed.substringAfter("base64,", "")
                trimmed.startsWith("http://") || trimmed.startsWith("https://") ||
                    trimmed.startsWith("file://") || trimmed.startsWith("content://") -> ""
                trimmed.length >= 64 -> trimmed
                else -> ""
            }
        }

        fun decodeBase64ToBytes(avatarValue: String): ByteArray? {
            val raw = extractBase64(avatarValue)
            if (raw.isBlank()) return null
            return try {
                Base64.decode(raw, Base64.DEFAULT)
            } catch (_: Throwable) {
                null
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

    /**
     * Copies the URI immediately on the calling context before hopping to [Dispatchers.IO].
     */
    suspend fun uploadProfilePhoto(sourceUri: Uri): AvatarUploadResult {
        val tempFile = copyUriToTempCacheFile(context, sourceUri)
            ?: return AvatarUploadResult.Error("Could not read the selected image. Please choose another photo.")
        return uploadProfilePhotoFromCacheFile(tempFile)
    }

    /**
     * Decodes a pre-copied cache file off the main thread, crops & resizes to 150x150 JPEG,
     * encodes to Base64 (< 50KB), and saves directly inside Firebase Firestore `users/{uid}.photoBase64`
     * and `leaderboard/{uid}.photoBase64`.
     */
    suspend fun uploadProfilePhotoFromCacheFile(tempCacheFile: File): AvatarUploadResult = withContext(Dispatchers.IO) {
        try {
            val base64String = decodeResizeAndEncodeBase64(tempCacheFile)
                ?: return@withContext AvatarUploadResult.Error("Could not decode the selected image. Please try a JPG or PNG photo.")

            val dataUri = toDataUri(base64String)
            val uid = authRepository.currentCloudUid()

            if (!FirebaseAvailability.isConfigured(context) || uid.isNullOrBlank()) {
                return@withContext AvatarUploadResult.Success(
                    avatarUrl = dataUri,
                    photoBase64 = base64String,
                    uploadedToCloud = false
                )
            }

            return@withContext try {
                val db = FirebaseFirestore.getInstance()
                val avatarPatch = mapOf(
                    "photoBase64" to base64String,
                    "avatarUrl" to dataUri,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                db.collection("users")
                    .document(uid)
                    .set(avatarPatch, SetOptions.merge())
                    .awaitResult()

                runCatching {
                    db.collection("leaderboard")
                        .document(uid)
                        .set(
                            mapOf(
                                "photoBase64" to base64String,
                                "avatarUrl" to dataUri,
                                "updatedAt" to FieldValue.serverTimestamp()
                            ),
                            SetOptions.merge()
                        )
                        .awaitResult()
                }

                AvatarUploadResult.Success(
                    avatarUrl = dataUri,
                    photoBase64 = base64String,
                    uploadedToCloud = true
                )
            } catch (t: Throwable) {
                Log.w(TAG, "Firestore photoBase64 sync failed, keeping local Base64 copy: ${t.message}")
                AvatarUploadResult.Success(
                    avatarUrl = dataUri,
                    photoBase64 = base64String,
                    uploadedToCloud = false
                )
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Avatar processing failed: ${t.message}")
            AvatarUploadResult.Error("Failed to update profile picture. Please try again.")
        } finally {
            runCatching { if (tempCacheFile.exists()) tempCacheFile.delete() }
        }
    }

    suspend fun deleteAvatar(uid: String?) = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(context.filesDir, LOCAL_AVATAR_DIR)
            if (dir.exists()) {
                dir.listFiles()?.forEach { it.delete() }
            }
        }
        if (FirebaseAvailability.isConfigured(context) && !uid.isNullOrBlank()) {
            runCatching {
                val db = FirebaseFirestore.getInstance()
                val clearPatch = mapOf(
                    "photoBase64" to "",
                    "avatarUrl" to ""
                )
                db.collection("users").document(uid).set(clearPatch, SetOptions.merge()).awaitResult()
                db.collection("leaderboard").document(uid).set(clearPatch, SetOptions.merge()).awaitResult()
            }.onFailure { error ->
                Log.d(TAG, "Firestore avatar clear skipped: ${error.message}")
            }
        }
    }

    /**
     * Center-crops and scales any picked image to 150x150 JPEG and iteratively compresses
     * until the resulting Base64 string is guaranteed strictly under 50KB.
     */
    internal fun decodeResizeAndEncodeBase64(file: File): String? {
        if (!file.exists() || file.length() <= 0L) return null

        val decodedBitmap = decodeWithImageDecoder(file) ?: decodeWithBitmapFactory(file) ?: return null
        return try {
            val squareSize = minOf(decodedBitmap.width, decodedBitmap.height)
            if (squareSize <= 0) return null

            val xOffset = (decodedBitmap.width - squareSize) / 2
            val yOffset = (decodedBitmap.height - squareSize) / 2
            val cropped = Bitmap.createBitmap(decodedBitmap, xOffset, yOffset, squareSize, squareSize)
            if (cropped !== decodedBitmap) decodedBitmap.recycle()

            val scaled = if (cropped.width != AVATAR_TARGET_SIZE_PX || cropped.height != AVATAR_TARGET_SIZE_PX) {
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

            var encoded: String? = null
            val qualitySteps = intArrayOf(82, 72, 62, 52, 42, 32, 24)
            for (quality in qualitySteps) {
                val output = ByteArrayOutputStream()
                val ok = scaled.compress(Bitmap.CompressFormat.JPEG, quality, output)
                if (!ok || output.size() == 0) continue
                val candidate = Base64.encodeToString(output.toByteArray(), Base64.NO_WRAP)
                encoded = candidate
                if (candidate.length <= MAX_BASE64_CHARS) {
                    break
                }
            }
            scaled.recycle()

            encoded?.takeIf { it.isNotBlank() && it.length <= MAX_BASE64_CHARS }
        } catch (t: Throwable) {
            Log.w(TAG, "Bitmap 150x150 crop/Base64 encode error: ${t.message}")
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
