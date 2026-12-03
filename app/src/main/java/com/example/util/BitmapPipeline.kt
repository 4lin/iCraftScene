package com.example.util

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.media.ExifInterface
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import com.example.model.ExportResult
import com.example.model.PolishAdjustments
import com.example.model.SubjectFixAdjustments
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private const val TAG = "BitmapPipeline"

object BitmapPipeline {

    fun decodeBitmapFromUri(
        context: Context,
        uri: Uri,
        maxDimension: Int = 2048
    ): Bitmap {
        val tempFile = File.createTempFile("scenecraft_import_", ".tmp", context.cacheDir)
        try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(tempFile).use { output ->
                    input.copyTo(output)
                }
            } ?: throw IOException("Unable to open the selected photo from your device.")

            if (tempFile.length() == 0L) {
                throw IOException("The selected photo file is empty.")
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                try {
                    val source = ImageDecoder.createSource(tempFile)
                    val decoded = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                        val srcWidth = info.size.width
                        val srcHeight = info.size.height
                        val longEdge = max(srcWidth, srcHeight)
                        if (longEdge > maxDimension && longEdge > 0) {
                            val scale = maxDimension.toFloat() / longEdge.toFloat()
                            decoder.setTargetSize(
                                max(1, (srcWidth * scale).roundToInt()),
                                max(1, (srcHeight * scale).roundToInt())
                            )
                        }
                    }
                    return ensureArgb8888(decoded)
                } catch (e: Exception) {
                    Log.w(TAG, "ImageDecoder failed, falling back to BitmapFactory", e)
                }
            }

            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(tempFile.absolutePath, bounds)

            val srcWidth = bounds.outWidth
            val srcHeight = bounds.outHeight
            if (srcWidth <= 0 || srcHeight <= 0) {
                throw IOException("Unsupported or corrupted image format.")
            }

            var inSampleSize = 1
            while ((srcWidth / inSampleSize) > maxDimension * 2 ||
                (srcHeight / inSampleSize) > maxDimension * 2
            ) {
                inSampleSize *= 2
            }

            val decodeOptions = BitmapFactory.Options().apply {
                this.inSampleSize = inSampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }

            val decoded = BitmapFactory.decodeFile(tempFile.absolutePath, decodeOptions)
                ?: throw IOException("Could not decode the selected photo.")

            val orientation = try {
                ExifInterface(tempFile.absolutePath).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            } catch (e: Exception) {
                Log.w(TAG, "Unable to read EXIF orientation", e)
                ExifInterface.ORIENTATION_NORMAL
            }

            val oriented = applyExifOrientation(decoded, orientation)
            if (oriented !== decoded) {
                decoded.recycle()
            }

            return ensureArgb8888(capToMaxDimension(oriented, maxDimension))
        } finally {
            if (tempFile.exists()) {
                tempFile.delete()
            }
        }
    }

    private fun ensureArgb8888(bitmap: Bitmap): Bitmap {
        if (bitmap.config == Bitmap.Config.ARGB_8888) return bitmap
        val converted = bitmap.copy(Bitmap.Config.ARGB_8888, false)
        if (converted != null) {
            bitmap.recycle()
            return converted
        }
        return bitmap
    }

    private fun applyExifOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.preScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.preScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.preScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.preScale(-1f, 1f)
            }
            else -> return bitmap
        }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    private fun capToMaxDimension(bitmap: Bitmap, maxDimension: Int): Bitmap {
        val longEdge = max(bitmap.width, bitmap.height)
        if (longEdge <= maxDimension) return bitmap
        val scale = maxDimension.toFloat() / longEdge.toFloat()
        val targetWidth = max(1, (bitmap.width * scale).roundToInt())
        val targetHeight = max(1, (bitmap.height * scale).roundToInt())
        val scaled = Bitmap.createScaledBitmap(bitmap, targetWidth, targetHeight, true)
        if (scaled !== bitmap) {
            bitmap.recycle()
        }
        return scaled
    }

    fun scaleDownForAi(bitmap: Bitmap, maxDimension: Int = 1280): Bitmap {
        val longEdge = max(bitmap.width, bitmap.height)
        if (longEdge <= maxDimension) return bitmap
        val scale = maxDimension.toFloat() / longEdge.toFloat()
        val targetWidth = max(1, (bitmap.width * scale).roundToInt())
        val targetHeight = max(1, (bitmap.height * scale).roundToInt())
        return Bitmap.createScaledBitmap(bitmap, targetWidth, targetHeight, true)
    }

    fun buildColorMatrixValues(
        adjustments: PolishAdjustments,
        subjectFix: SubjectFixAdjustments? = null
    ): FloatArray {
        val satBoost = if (subjectFix != null && !subjectFix.isDefault) {
            1f + subjectFix.clarity * 0.18f
        } else {
            1f
        }
        val satMatrix = ColorMatrix().apply {
            setSaturation((adjustments.saturation * satBoost).coerceIn(0f, 1.8f))
        }

        val fixContrast = if (subjectFix != null) {
            1f + subjectFix.clarity * 0.22f - subjectFix.highlightRecovery * 0.08f
        } else {
            1f
        }
        val c = (adjustments.contrast * fixContrast).coerceIn(0.6f, 1.65f)
        val translate = 128f * (1f - c)
        val fixExposure = if (subjectFix != null) {
            (subjectFix.brightness + subjectFix.shadowLift * 0.24f - subjectFix.highlightRecovery * 0.18f) * 115f
        } else {
            0f
        }
        val expOffset = adjustments.exposure.coerceIn(-0.5f, 0.5f) * 125f + fixExposure
        val warmth = (adjustments.warmth + (subjectFix?.warmth ?: 0f)).coerceIn(-0.5f, 0.5f)
        val redShift = warmth * 44f
        val greenShift = warmth * 10f
        val blueShift = -warmth * 44f

        val toneMatrix = ColorMatrix(
            floatArrayOf(
                c, 0f, 0f, 0f, translate + expOffset + redShift,
                0f, c, 0f, 0f, translate + expOffset + greenShift,
                0f, 0f, c, 0f, translate + expOffset + blueShift,
                0f, 0f, 0f, 1f, 0f
            )
        )

        toneMatrix.preConcat(satMatrix)
        return toneMatrix.array.copyOf()
    }

    fun applySubjectFixToBitmap(
        source: Bitmap,
        fix: SubjectFixAdjustments,
        backdropBitmap: Bitmap? = null
    ): Bitmap {
        if (fix.isDefault) return source

        val w = source.width
        val h = source.height
        val total = w * h
        val srcPixels = IntArray(total)
        source.getPixels(srcPixels, 0, w, 0, 0, w, h)

        var bgAvgR = 232f
        var bgAvgG = 226f
        var bgAvgB = 216f
        if (backdropBitmap != null && fix.sceneOverlayMatch > 0.01f) {
            val tiny = Bitmap.createScaledBitmap(backdropBitmap, 12, 12, true)
            val bgPixels = IntArray(144)
            tiny.getPixels(bgPixels, 0, 12, 0, 0, 12, 12)
            tiny.recycle()
            var sr = 0L
            var sg = 0L
            var sb = 0L
            for (px in bgPixels) {
                sr += Color.red(px)
                sg += Color.green(px)
                sb += Color.blue(px)
            }
            bgAvgR = sr / 144f
            bgAvgG = sg / 144f
            bgAvgB = sb / 144f
        }

        val hasClarity = kotlin.math.abs(fix.clarity) > 0.02f
        val blurredLum = if (hasClarity) {
            val downW = max(16, w / 6)
            val downH = max(16, h / 6)
            val small = Bitmap.createScaledBitmap(source, downW, downH, true)
            val smooth = Bitmap.createScaledBitmap(small, w, h, true)
            if (small !== smooth) small.recycle()
            val smoothPixels = IntArray(total)
            smooth.getPixels(smoothPixels, 0, w, 0, 0, w, h)
            smooth.recycle()
            smoothPixels
        } else {
            null
        }

        val brightShift = fix.brightness.coerceIn(-0.4f, 0.4f) * 95f
        val shadowLift = fix.shadowLift.coerceIn(0f, 0.65f)
        val highlightRecovery = fix.highlightRecovery.coerceIn(0f, 0.7f)
        val clarity = fix.clarity.coerceIn(-0.25f, 0.7f)
        val warmth = fix.warmth.coerceIn(-0.35f, 0.35f)
        val overlayMatch = fix.sceneOverlayMatch.coerceIn(0f, 0.5f)
        val outPixels = IntArray(total)

        for (i in 0 until total) {
            val px = srcPixels[i]
            val a = Color.alpha(px)
            if (a == 0) {
                outPixels[i] = 0
                continue
            }
            var r = Color.red(px).toFloat()
            var g = Color.green(px).toFloat()
            var b = Color.blue(px).toFloat()

            val lum = (0.299f * r + 0.587f * g + 0.114f * b) / 255f

            // Lift dark backlit shadows non-linearly
            if (shadowLift > 0.01f && lum < 0.65f) {
                val weight = ((0.65f - lum) / 0.65f)
                val boost = shadowLift * weight * weight * 115f
                r += boost
                g += boost
                b += boost
            }

            // Compress harsh blown-out glare/highlights smoothly
            if (highlightRecovery > 0.01f && lum > 0.52f) {
                val weight = ((lum - 0.52f) / 0.48f).coerceIn(0f, 1f)
                val pull = highlightRecovery * weight * 92f
                r -= pull
                g -= pull
                b -= pull
            }

            // De-haze / clarity local micro-contrast
            if (blurredLum != null) {
                val bpx = blurredLum[i]
                val br = Color.red(bpx).toFloat()
                val bg = Color.green(bpx).toFloat()
                val bb = Color.blue(bpx).toFloat()
                val detailBoost = clarity * 0.72f
                r += (r - br) * detailBoost
                g += (g - bg) * detailBoost
                b += (b - bb) * detailBoost
            }

            // Brightness + Warmth
            r += brightShift + warmth * 40f
            g += brightShift + warmth * 10f
            b += brightShift - warmth * 40f

            // Subtle ambient scene overlay match for visual cohesion with chosen backdrop
            if (overlayMatch > 0.01f) {
                val mix = overlayMatch * 0.32f
                r = r * (1f - mix) + bgAvgR * mix
                g = g * (1f - mix) + bgAvgG * mix
                b = b * (1f - mix) + bgAvgB * mix
            }

            outPixels[i] = Color.argb(
                a,
                r.roundToInt().coerceIn(0, 255),
                g.roundToInt().coerceIn(0, 255),
                b.roundToInt().coerceIn(0, 255)
            )
        }

        return Bitmap.createBitmap(outPixels, w, h, Bitmap.Config.ARGB_8888)
    }

    fun renderHighResolutionBitmap(
        source: Bitmap,
        adjustments: PolishAdjustments,
        minLongEdge: Int = 2048
    ): Bitmap {
        val currentLongEdge = max(source.width, source.height)
        val targetWidth: Int
        val targetHeight: Int
        if (currentLongEdge < minLongEdge && currentLongEdge > 0) {
            val scale = minLongEdge.toFloat() / currentLongEdge.toFloat()
            targetWidth = max(1, (source.width * scale).roundToInt())
            targetHeight = max(1, (source.height * scale).roundToInt())
        } else {
            targetWidth = source.width
            targetHeight = source.height
        }

        val scaledSource = if (targetWidth != source.width || targetHeight != source.height) {
            Bitmap.createScaledBitmap(source, targetWidth, targetHeight, true)
        } else {
            source
        }

        val output = Bitmap.createBitmap(targetWidth, targetHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(ColorMatrix(buildColorMatrixValues(adjustments)))
        }
        canvas.drawBitmap(scaledSource, 0f, 0f, paint)

        if (scaledSource !== source) {
            scaledSource.recycle()
        }

        val vignetteStrength = adjustments.vignette.coerceIn(0f, 0.8f)
        if (vignetteStrength > 0.01f) {
            val cx = targetWidth / 2f
            val cy = targetHeight / 2f
            val radius = max(targetWidth, targetHeight) * 0.75f
            val edgeAlpha = (min(0.85f, vignetteStrength) * 255f).roundToInt().coerceIn(0, 230)
            val edgeColor = (edgeAlpha shl 24)
            val vignettePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    cx,
                    cy,
                    radius,
                    intArrayOf(0x00000000, 0x00000000, edgeColor),
                    floatArrayOf(0f, 0.52f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(0f, 0f, targetWidth.toFloat(), targetHeight.toFloat(), vignettePaint)
        }

        return output
    }

    fun saveHighResToGallery(
        context: Context,
        bitmap: Bitmap
    ): ExportResult {
        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val displayName = "ISceneCraft_$timestamp.jpg"
        val jpegQuality = if (max(bitmap.width, bitmap.height) >= 3840) 98 else 97

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val relativePath = "${Environment.DIRECTORY_PICTURES}/ISceneCraft"
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                put(MediaStore.Images.Media.RELATIVE_PATH, relativePath)
                put(MediaStore.Images.Media.WIDTH, bitmap.width)
                put(MediaStore.Images.Media.HEIGHT, bitmap.height)
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }

            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: throw IOException("Failed to create MediaStore gallery entry.")

            try {
                resolver.openOutputStream(uri)?.use { out ->
                    if (!bitmap.compress(Bitmap.CompressFormat.JPEG, jpegQuality, out)) {
                        throw IOException("Failed to encode high-resolution JPEG.")
                    }
                } ?: throw IOException("Unable to open gallery output stream.")

                val completeValues = ContentValues().apply {
                    put(MediaStore.Images.Media.IS_PENDING, 0)
                }
                resolver.update(uri, completeValues, null, null)

                return ExportResult(
                    uri = uri,
                    displayName = displayName,
                    width = bitmap.width,
                    height = bitmap.height,
                    locationLabel = "Pictures/ISceneCraft"
                )
            } catch (e: Exception) {
                resolver.delete(uri, null, null)
                throw e
            }
        } else {
            @Suppress("DEPRECATION")
            val picturesDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES)
            val appDir = File(picturesDir, "ISceneCraft").apply {
                if (!exists()) mkdirs()
            }
            val file = File(appDir, displayName)
            FileOutputStream(file).use { out ->
                if (!bitmap.compress(Bitmap.CompressFormat.JPEG, jpegQuality, out)) {
                    throw IOException("Failed to encode high-resolution JPEG.")
                }
            }
            MediaScannerConnection.scanFile(
                context,
                arrayOf(file.absolutePath),
                arrayOf("image/jpeg"),
                null
            )
            val uri = Uri.fromFile(file)
            return ExportResult(
                uri = uri,
                displayName = displayName,
                width = bitmap.width,
                height = bitmap.height,
                locationLabel = "Pictures/ISceneCraft"
            )
        }
    }
}
