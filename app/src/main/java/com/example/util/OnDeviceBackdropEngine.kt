package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import com.example.model.BackdropPromptSpec
import com.example.model.EnvironmentPreset
import com.example.model.ScenePlacementPlan
import com.google.android.gms.common.moduleinstall.ModuleInstall
import com.google.android.gms.common.moduleinstall.ModuleInstallRequest
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.subject.SubjectSegmentation
import com.google.mlkit.vision.segmentation.subject.SubjectSegmentationResult
import com.google.mlkit.vision.segmentation.subject.SubjectSegmenterOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import java.nio.FloatBuffer
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.max
import kotlin.math.roundToInt

object OnDeviceBackdropEngine {

    private val segmenter by lazy {
        val options = SubjectSegmenterOptions.Builder()
            .enableForegroundConfidenceMask()
            .build()
        SubjectSegmentation.getClient(options)
    }

    suspend fun extractSubjectCutout(
        context: Context,
        sourceBitmap: Bitmap
    ): Bitmap {
        ensureSubjectModuleAvailable(context)
        val result = segmentSubject(sourceBitmap)
        val confidenceMask = result.foregroundConfidenceMask
            ?: throw IllegalStateException("Subject segmentation returned no confidence mask.")

        val width = sourceBitmap.width
        val height = sourceBitmap.height
        val totalPixels = width * height

        val fgPixels = IntArray(totalPixels)
        sourceBitmap.getPixels(fgPixels, 0, width, 0, 0, width, height)

        confidenceMask.rewind()
        val maskValues = FloatArray(totalPixels)
        confidenceMask.get(maskValues, 0, minOf(totalPixels, confidenceMask.remaining()))

        var detectedForegroundCount = 0
        val outPixels = IntArray(totalPixels)

        for (idx in 0 until totalPixels) {
            val confidence = maskValues[idx].coerceIn(0f, 1f)
            if (confidence > 0.5f) detectedForegroundCount++

            val alpha = (smoothStep(0.26f, 0.86f, confidence) * 255f).roundToInt().coerceIn(0, 255)
            if (alpha == 0) {
                outPixels[idx] = Color.TRANSPARENT
            } else {
                val fg = fgPixels[idx]
                outPixels[idx] = Color.argb(alpha, Color.red(fg), Color.green(fg), Color.blue(fg))
            }
        }

        if (detectedForegroundCount < totalPixels * 0.005f) {
            throw IllegalStateException(
                "No foreground subject was detected for Free on-device cutout. Try another photo, tap \"Skip to Polish\", or switch to Pro Cloud AI (Blaze)."
            )
        }

        return Bitmap.createBitmap(outPixels, width, height, Bitmap.Config.ARGB_8888)
    }

    fun prepareBackdropSource(
        context: Context,
        targetWidth: Int,
        targetHeight: Int,
        preset: EnvironmentPreset?,
        backdropSpec: BackdropPromptSpec?,
        customBackdrop: Bitmap?
    ): Bitmap {
        return when {
            customBackdrop != null -> customBackdrop.copy(Bitmap.Config.ARGB_8888, false)
            else -> renderProceduralBackdrop(
                preset = preset,
                spec = backdropSpec,
                width = targetWidth,
                height = targetHeight
            )
        }
    }

    fun compositeWithPlacement(
        cutoutBitmap: Bitmap,
        backdropSource: Bitmap,
        placement: ScenePlacementPlan,
        backdropBlur: Float
    ): Bitmap {
        val targetWidth = cutoutBitmap.width
        val targetHeight = cutoutBitmap.height

        // 1. Smart backdrop crop & zoom based on AI placement reframing
        val croppedBackdrop = cropToFillWithZoom(
            source = backdropSource,
            targetWidth = targetWidth,
            targetHeight = targetHeight,
            zoom = placement.backdropZoom,
            verticalBias = placement.backdropVerticalBias
        )

        val finalBackdrop = if (backdropBlur > 0.03f) {
            applyFastSoftBlur(croppedBackdrop, backdropBlur).also {
                if (it !== croppedBackdrop) croppedBackdrop.recycle()
            }
        } else {
            croppedBackdrop
        }

        val output = finalBackdrop.copy(Bitmap.Config.ARGB_8888, true)
        if (finalBackdrop !== backdropSource) {
            finalBackdrop.recycle()
        }

        val canvas = Canvas(output)

        // 2. Harmonize subject exposure, warmth, and ambient bounce tint
        val harmonizedCutout = applySubjectLightingMatch(cutoutBitmap, placement)

        // 3. Compute scaled dimensions & grounded placement
        val scale = placement.subjectScale.coerceIn(0.45f, 1.10f)
        val drawW = targetWidth * scale
        val drawH = targetHeight * scale
        val centerX = targetWidth * (0.5f + placement.subjectHorizontalOffset.coerceIn(-0.25f, 0.25f))
        val bottomY = targetHeight * placement.subjectBottomY.coerceIn(0.60f, 1.0f)
        val left = centerX - drawW / 2f
        val top = bottomY - drawH
        val dstRect = RectF(left, top, left + drawW, bottomY)

        // 4. Ground contact shadow OR water ripple reflection
        if (placement.isWaterScene && placement.waterBlendRatio > 0.02f) {
            drawWaterReflectionAndRipples(
                canvas = canvas,
                cutout = harmonizedCutout,
                subjectRect = dstRect,
                backdrop = output,
                waterBlendRatio = placement.waterBlendRatio
            )
            val submergedCutout = applyWaterSubmergeFade(
                cutout = harmonizedCutout,
                waterColor = sampleWaterColor(output, centerX.roundToInt(), bottomY.roundToInt()),
                waterBlendRatio = placement.waterBlendRatio
            )
            val fgPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            canvas.drawBitmap(submergedCutout, null, dstRect, fgPaint)
            submergedCutout.recycle()
        } else {
            if (placement.contactShadowOpacity > 0.02f) {
                drawGroundContactShadow(
                    canvas = canvas,
                    centerX = centerX,
                    bottomY = bottomY,
                    width = drawW * 0.56f,
                    opacity = placement.contactShadowOpacity
                )
            }
            val fgPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            canvas.drawBitmap(harmonizedCutout, null, dstRect, fgPaint)
        }

        if (harmonizedCutout !== cutoutBitmap) {
            harmonizedCutout.recycle()
        }

        return output
    }

    private fun applySubjectLightingMatch(
        cutout: Bitmap,
        placement: ScenePlacementPlan
    ): Bitmap {
        val expShift = placement.subjectExposureShift.coerceIn(-0.25f, 0.25f) * 110f
        val warmth = placement.subjectWarmthShift.coerceIn(-0.25f, 0.25f)
        val tintStrength = placement.ambientTintStrength.coerceIn(0f, 0.24f)

        val tintR = (placement.ambientTintRed - 128) * tintStrength * 0.45f
        val tintG = (placement.ambientTintGreen - 128) * tintStrength * 0.45f
        val tintB = (placement.ambientTintBlue - 128) * tintStrength * 0.45f

        val redOffset = expShift + warmth * 38f + tintR
        val greenOffset = expShift + warmth * 8f + tintG
        val blueOffset = expShift - warmth * 38f + tintB

        if (kotlin.math.abs(redOffset) < 1f &&
            kotlin.math.abs(greenOffset) < 1f &&
            kotlin.math.abs(blueOffset) < 1f
        ) {
            return cutout
        }

        val result = Bitmap.createBitmap(cutout.width, cutout.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(result)
        val matrix = ColorMatrix(
            floatArrayOf(
                1f, 0f, 0f, 0f, redOffset,
                0f, 1f, 0f, 0f, greenOffset,
                0f, 0f, 1f, 0f, blueOffset,
                0f, 0f, 0f, 1f, 0f
            )
        )
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(matrix)
        }
        canvas.drawBitmap(cutout, 0f, 0f, paint)
        return result
    }

    private fun sampleWaterColor(backdrop: Bitmap, cx: Int, cy: Int): Int {
        val sx = cx.coerceIn(0, backdrop.width - 1)
        val sy = cy.coerceIn(0, backdrop.height - 1)
        return backdrop.getPixel(sx, sy)
    }

    private fun applyWaterSubmergeFade(
        cutout: Bitmap,
        waterColor: Int,
        waterBlendRatio: Float
    ): Bitmap {
        val h = cutout.height
        val w = cutout.width
        val result = cutout.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(result)

        val blendStartY = h * (1f - waterBlendRatio.coerceIn(0.05f, 0.38f))
        val waterR = Color.red(waterColor)
        val waterG = Color.green(waterColor)
        val waterB = Color.blue(waterColor)

        // Tint lower edge with translucent water color (using SrcATop to affect subject pixels only)
        val tintPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP)
            shader = LinearGradient(
                0f, blendStartY, 0f, h.toFloat(),
                intArrayOf(
                    Color.argb(0, waterR, waterG, waterB),
                    Color.argb(145, waterR, waterG, waterB),
                    Color.argb(230, waterR, waterG, waterB)
                ),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, blendStartY, w.toFloat(), h.toFloat(), tintPaint)

        // Feather bottom alpha into water surface so feet/edge don't look pasted on top
        val maskPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
            shader = LinearGradient(
                0f, blendStartY, 0f, h.toFloat(),
                intArrayOf(
                    0xFFFFFFFF.toInt(),
                    0xAAFFFFFF.toInt(),
                    0x00FFFFFF
                ),
                floatArrayOf(0f, 0.65f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, blendStartY, w.toFloat(), h.toFloat(), maskPaint)
        return result
    }

    private fun drawWaterReflectionAndRipples(
        canvas: Canvas,
        cutout: Bitmap,
        subjectRect: RectF,
        backdrop: Bitmap,
        waterBlendRatio: Float
    ) {
        val reflectionHeight = (subjectRect.height() * 0.24f).coerceAtMost(
            (backdrop.height - subjectRect.bottom + subjectRect.height() * waterBlendRatio * 0.5f)
                .coerceAtLeast(30f)
        )
        val reflectionTop = subjectRect.bottom - subjectRect.height() * (waterBlendRatio * 0.22f)
        val reflectionRect = RectF(
            subjectRect.left,
            reflectionTop,
            subjectRect.right,
            (reflectionTop + reflectionHeight).coerceAtMost(backdrop.height.toFloat())
        )

        if (reflectionRect.height() > 8f) {
            canvas.save()
            canvas.scale(1f, -1f, subjectRect.centerX(), reflectionTop)
            val reflPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                alpha = 52
            }
            val shiftedRect = RectF(
                subjectRect.left,
                reflectionTop - reflectionHeight,
                subjectRect.right,
                reflectionTop
            )
            canvas.drawBitmap(cutout, null, shiftedRect, reflPaint)
            canvas.restore()
        }

        // Subtle concentric water ripple rings around contact zone
        val rippleY = subjectRect.bottom - subjectRect.height() * (waterBlendRatio * 0.18f)
        val ripplePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = max(2f, subjectRect.width() * 0.005f)
            color = Color.argb(72, 235, 248, 255)
        }
        val rx = subjectRect.width() * 0.28f
        val ry = max(6f, subjectRect.height() * 0.018f)
        canvas.drawOval(
            RectF(subjectRect.centerX() - rx, rippleY - ry, subjectRect.centerX() + rx, rippleY + ry),
            ripplePaint
        )
        ripplePaint.alpha = 40
        canvas.drawOval(
            RectF(
                subjectRect.centerX() - rx * 1.38f,
                rippleY - ry * 1.45f,
                subjectRect.centerX() + rx * 1.38f,
                rippleY + ry * 1.45f
            ),
            ripplePaint
        )
    }

    private fun drawGroundContactShadow(
        canvas: Canvas,
        centerX: Float,
        bottomY: Float,
        width: Float,
        opacity: Float
    ) {
        val rx = max(20f, width * 0.5f)
        val ry = max(8f, rx * 0.18f)
        val alpha = (opacity.coerceIn(0f, 0.6f) * 255f).roundToInt().coerceIn(0, 160)
        val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                centerX,
                bottomY,
                rx,
                intArrayOf(Color.argb(alpha, 8, 10, 14), Color.TRANSPARENT),
                floatArrayOf(0.1f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.save()
        canvas.scale(1f, ry / rx, centerX, bottomY)
        canvas.drawCircle(centerX, bottomY, rx, shadowPaint)
        canvas.restore()
    }

    private suspend fun ensureSubjectModuleAvailable(context: Context) {
        val moduleInstallClient = ModuleInstall.getClient(context)
        val available = suspendCancellableCoroutine { continuation ->
            moduleInstallClient.areModulesAvailable(segmenter)
                .addOnSuccessListener { response ->
                    if (continuation.isActive) {
                        continuation.resume(response.areModulesAvailable())
                    }
                }
                .addOnFailureListener {
                    if (continuation.isActive) {
                        continuation.resume(true)
                    }
                }
        }
        if (!available) {
            suspendCancellableCoroutine { continuation ->
                val request = ModuleInstallRequest.newBuilder()
                    .addApi(segmenter)
                    .build()
                moduleInstallClient.installModules(request)
                    .addOnSuccessListener {
                        if (continuation.isActive) continuation.resume(Unit)
                    }
                    .addOnFailureListener { e ->
                        if (continuation.isActive) {
                            continuation.resumeWithException(
                                IllegalStateException(
                                    "On-device cutout model is still downloading via Google Play Services (${e.localizedMessage}). Please try again in a moment."
                                )
                            )
                        }
                    }
            }
        }
    }

    private suspend fun segmentSubject(bitmap: Bitmap): SubjectSegmentationResult =
        suspendCancellableCoroutine { continuation ->
            val inputImage = InputImage.fromBitmap(bitmap, 0)
            segmenter.process(inputImage)
                .addOnSuccessListener { result ->
                    if (continuation.isActive) {
                        continuation.resume(result)
                    }
                }
                .addOnFailureListener { error ->
                    if (continuation.isActive) {
                        continuation.resumeWithException(error)
                    }
                }
        }

    private fun smoothStep(edge0: Float, edge1: Float, x: Float): Float {
        val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    private fun cropToFillWithZoom(
        source: Bitmap,
        targetWidth: Int,
        targetHeight: Int,
        zoom: Float,
        verticalBias: Float
    ): Bitmap {
        val result = Bitmap.createBitmap(targetWidth, targetHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(result)
        val srcRatio = source.width.toFloat() / source.height.toFloat()
        val dstRatio = targetWidth.toFloat() / targetHeight.toFloat()
        val z = zoom.coerceIn(1.0f, 1.6f)

        val baseCropW: Float
        val baseCropH: Float
        if (srcRatio > dstRatio) {
            baseCropH = source.height.toFloat()
            baseCropW = baseCropH * dstRatio
        } else {
            baseCropW = source.width.toFloat()
            baseCropH = baseCropW / dstRatio
        }

        val cropW = (baseCropW / z).roundToInt().coerceIn(1, source.width)
        val cropH = (baseCropH / z).roundToInt().coerceIn(1, source.height)
        val left = ((source.width - cropW) / 2f).roundToInt().coerceIn(0, source.width - cropW)
        val top = ((source.height - cropH) * verticalBias.coerceIn(0f, 1f)).roundToInt()
            .coerceIn(0, source.height - cropH)

        val srcRect = Rect(left, top, left + cropW, top + cropH)
        val dstRect = Rect(0, 0, targetWidth, targetHeight)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(source, srcRect, dstRect, paint)
        return result
    }

    private fun applyFastSoftBlur(source: Bitmap, strength: Float): Bitmap {
        val factor = (1f + strength.coerceIn(0f, 1f) * 14f)
        val smallW = max(24, (source.width / factor).roundToInt())
        val smallH = max(24, (source.height / factor).roundToInt())
        val downscaled = Bitmap.createScaledBitmap(source, smallW, smallH, true)
        val upscaled = Bitmap.createScaledBitmap(downscaled, source.width, source.height, true)
        if (downscaled !== upscaled) {
            downscaled.recycle()
        }
        return upscaled
    }

    private fun renderProceduralBackdrop(
        preset: EnvironmentPreset?,
        spec: BackdropPromptSpec?,
        width: Int,
        height: Int
    ): Bitmap {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val w = width.toFloat()
        val h = height.toFloat()

        val topColor = parseColorSafe(spec?.topColorHex ?: preset?.topColorHex, 0xFF1D283A.toInt())
        val midColor = parseColorSafe(spec?.midColorHex ?: preset?.midColorHex, 0xFF3B4F66.toInt())
        val bottomColor = parseColorSafe(spec?.bottomColorHex ?: preset?.bottomColorHex, 0xFF18202C.toInt())
        val glowColor = parseColorSafe(spec?.glowColorHex ?: preset?.glowColorHex, 0xFFF5A623.toInt())
        val isWater = spec?.isWaterScene ?: preset?.isWaterDefault ?: false

        val bgPaint = Paint().apply {
            shader = LinearGradient(
                0f, 0f, 0f, h,
                intArrayOf(topColor, midColor, bottomColor),
                floatArrayOf(0f, if (isWater) 0.54f else 0.48f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, w, h, bgPaint)

        val glowAlpha70 = Color.argb(115, Color.red(glowColor), Color.green(glowColor), Color.blue(glowColor))
        val glowAlpha40 = Color.argb(65, Color.red(glowColor), Color.green(glowColor), Color.blue(glowColor))

        drawBokehOrb(canvas, w * 0.72f, h * 0.30f, w * 0.46f, glowAlpha70)
        drawBokehOrb(canvas, w * 0.24f, h * 0.48f, w * 0.34f, glowAlpha40)

        if (isWater) {
            val shimmerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(46, Color.red(glowColor), Color.green(glowColor), Color.blue(glowColor))
                strokeWidth = max(2f, h * 0.004f)
            }
            for (step in 0..8) {
                val y = h * (0.58f + step * 0.045f)
                val halfSpan = w * (0.28f - step * 0.02f).coerceAtLeast(0.08f)
                canvas.drawLine(w * 0.5f - halfSpan, y, w * 0.5f + halfSpan, y, shimmerPaint)
            }
        } else {
            drawBokehOrb(canvas, w * 0.80f, h * 0.74f, w * 0.25f, glowAlpha40)
        }

        return bitmap
    }

    private fun parseColorSafe(hex: String?, fallback: Int): Int {
        if (hex.isNullOrBlank()) return fallback
        return try {
            Color.parseColor(if (hex.startsWith("#")) hex else "#$hex")
        } catch (_: IllegalArgumentException) {
            fallback
        }
    }

    private fun drawBokehOrb(canvas: Canvas, cx: Float, cy: Float, radius: Float, color: Int) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                cx,
                cy,
                radius,
                intArrayOf(color, Color.TRANSPARENT),
                floatArrayOf(0.15f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawCircle(cx, cy, radius, paint)
    }
}
