package com.example.util

import android.graphics.Bitmap
import android.graphics.Color
import com.example.model.BrushStroke
import com.example.model.TextRegion
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

object OnDeviceWatermarkRemover {

    fun removeWatermarks(
        source: Bitmap,
        regions: List<TextRegion>,
        brushStrokes: List<BrushStroke>
    ): Bitmap {
        val activeRegions = regions.filter { it.isSelected }
        if (activeRegions.isEmpty() && brushStrokes.isEmpty()) {
            return source
        }

        val width = source.width
        val height = source.height
        val pixels = IntArray(width * height)
        source.getPixels(pixels, 0, width, 0, 0, width, height)

        val mask = BooleanArray(width * height)
        val feather = FloatArray(width * height)
        var dirtyMinX = width
        var dirtyMinY = height
        var dirtyMaxX = -1
        var dirtyMaxY = -1

        // 1. Paint detected text bounding boxes with slight margin
        val boxPadX = max(2, (width * 0.004f).roundToInt())
        val boxPadY = max(2, (height * 0.004f).roundToInt())
        for (region in activeRegions) {
            val left = (floor(region.left * width).toInt() - boxPadX).coerceIn(0, width - 1)
            val top = (floor(region.top * height).toInt() - boxPadY).coerceIn(0, height - 1)
            val right = (ceil(region.right * width).toInt() + boxPadX).coerceIn(0, width - 1)
            val bottom = (ceil(region.bottom * height).toInt() + boxPadY).coerceIn(0, height - 1)

            if (left <= right && top <= bottom) {
                dirtyMinX = min(dirtyMinX, left)
                dirtyMinY = min(dirtyMinY, top)
                dirtyMaxX = max(dirtyMaxX, right)
                dirtyMaxY = max(dirtyMaxY, bottom)
                for (y in top..bottom) {
                    val rowOffset = y * width
                    for (x in left..right) {
                        val idx = rowOffset + x
                        mask[idx] = true
                        feather[idx] = 1f
                    }
                }
            }
        }

        // 2. Paint manual finger-drawn brush capsules onto mask
        val minDim = min(width, height).toFloat()
        for (stroke in brushStrokes) {
            val pts = stroke.points
            if (pts.isEmpty()) continue
            val radiusPx = max(6f, stroke.normalizedRadius * minDim)
            val radiusSq = radiusPx * radiusPx

            for (i in pts.indices) {
                val p0x = pts[i].x * width
                val p0y = pts[i].y * height
                val p1x = if (i + 1 < pts.size) pts[i + 1].x * width else p0x
                val p1y = if (i + 1 < pts.size) pts[i + 1].y * height else p0y

                val minX = floor(min(p0x, p1x) - radiusPx).toInt().coerceIn(0, width - 1)
                val maxX = ceil(max(p0x, p1x) + radiusPx).toInt().coerceIn(0, width - 1)
                val minY = floor(min(p0y, p1y) - radiusPx).toInt().coerceIn(0, height - 1)
                val maxY = ceil(max(p0y, p1y) + radiusPx).toInt().coerceIn(0, height - 1)

                dirtyMinX = min(dirtyMinX, minX)
                dirtyMinY = min(dirtyMinY, minY)
                dirtyMaxX = max(dirtyMaxX, maxX)
                dirtyMaxY = max(dirtyMaxY, maxY)

                val vx = p1x - p0x
                val vy = p1y - p0y
                val lenSq = vx * vx + vy * vy

                for (y in minY..maxY) {
                    val rowOffset = y * width
                    for (x in minX..maxX) {
                        val wx = x - p0x
                        val wy = y - p0y
                        val t = if (lenSq > 0.001f) ((wx * vx + wy * vy) / lenSq).coerceIn(0f, 1f) else 0f
                        val cx = p0x + t * vx
                        val cy = p0y + t * vy
                        val dx = x - cx
                        val dy = y - cy
                        val distSq = dx * dx + dy * dy
                        if (distSq <= radiusSq) {
                            val idx = rowOffset + x
                            mask[idx] = true
                            val distRatio = sqrt(distSq) / radiusPx
                            val alpha = if (distRatio < 0.72f) 1f else (1f - (distRatio - 0.72f) / 0.28f).coerceIn(0f, 1f)
                            feather[idx] = max(feather[idx], alpha)
                        }
                    }
                }
            }
        }

        if (dirtyMaxX < dirtyMinX || dirtyMaxY < dirtyMinY) {
            return source
        }

        // Expand working bounds slightly to avoid boundary clipping
        val workMinX = max(1, dirtyMinX - 4)
        val workMinY = max(1, dirtyMinY - 4)
        val workMaxX = min(width - 2, dirtyMaxX + 4)
        val workMaxY = min(height - 2, dirtyMaxY + 4)
        val workW = workMaxX - workMinX + 1
        val workH = workMaxY - workMinY + 1

        val redBuf = FloatArray(workW * workH)
        val greenBuf = FloatArray(workW * workH)
        val blueBuf = FloatArray(workW * workH)

        // Initialize unmasked boundary pixels & 4-ray inverse-distance interpolation for masked pixels
        for (wy in 0 until workH) {
            val y = workMinY + wy
            val rowOffset = y * width
            val workRowOffset = wy * workW
            for (wx in 0 until workW) {
                val x = workMinX + wx
                val p = pixels[rowOffset + x]
                val wIdx = workRowOffset + wx
                redBuf[wIdx] = Color.red(p).toFloat()
                greenBuf[wIdx] = Color.green(p).toFloat()
                blueBuf[wIdx] = Color.blue(p).toFloat()
            }
        }

        // Pass 0: 4-direction inverse-distance boundary interpolation across every masked pixel
        for (wy in 0 until workH) {
            val y = workMinY + wy
            val rowOffset = y * width
            val workRowOffset = wy * workW
            for (wx in 0 until workW) {
                val x = workMinX + wx
                if (!mask[rowOffset + x]) continue

                var sumR = 0f
                var sumG = 0f
                var sumB = 0f
                var totalWeight = 0f

                // Scan left
                var lx = x - 1
                while (lx >= 0 && mask[rowOffset + lx]) lx--
                if (lx >= 0) {
                    val dist = (x - lx).toFloat()
                    val weight = 1f / (dist * dist + 0.5f)
                    val lp = pixels[rowOffset + lx]
                    sumR += Color.red(lp) * weight
                    sumG += Color.green(lp) * weight
                    sumB += Color.blue(lp) * weight
                    totalWeight += weight
                }

                // Scan right
                var rx = x + 1
                while (rx < width && mask[rowOffset + rx]) rx++
                if (rx < width) {
                    val dist = (rx - x).toFloat()
                    val weight = 1f / (dist * dist + 0.5f)
                    val rp = pixels[rowOffset + rx]
                    sumR += Color.red(rp) * weight
                    sumG += Color.green(rp) * weight
                    sumB += Color.blue(rp) * weight
                    totalWeight += weight
                }

                // Scan up
                var uy = y - 1
                while (uy >= 0 && mask[uy * width + x]) uy--
                if (uy >= 0) {
                    val dist = (y - uy).toFloat()
                    val weight = 1f / (dist * dist + 0.5f)
                    val up = pixels[uy * width + x]
                    sumR += Color.red(up) * weight
                    sumG += Color.green(up) * weight
                    sumB += Color.blue(up) * weight
                    totalWeight += weight
                }

                // Scan down
                var dy = y + 1
                while (dy < height && mask[dy * width + x]) dy++
                if (dy < height) {
                    val dist = (dy - y).toFloat()
                    val weight = 1f / (dist * dist + 0.5f)
                    val dp = pixels[dy * width + x]
                    sumR += Color.red(dp) * weight
                    sumG += Color.green(dp) * weight
                    sumB += Color.blue(dp) * weight
                    totalWeight += weight
                }

                if (totalWeight > 0f) {
                    val wIdx = workRowOffset + wx
                    redBuf[wIdx] = sumR / totalWeight
                    greenBuf[wIdx] = sumG / totalWeight
                    blueBuf[wIdx] = sumB / totalWeight
                }
            }
        }

        // Pass 1..14: Iterative multi-directional harmonic smoothing to remove scanline seams
        val nextR = redBuf.copyOf()
        val nextG = greenBuf.copyOf()
        val nextB = blueBuf.copyOf()

        repeat(14) {
            for (wy in 1 until workH - 1) {
                val y = workMinY + wy
                val rowOffset = y * width
                val workRowOffset = wy * workW
                for (wx in 1 until workW - 1) {
                    val x = workMinX + wx
                    if (!mask[rowOffset + x]) continue

                    val wIdx = workRowOffset + wx
                    val up = wIdx - workW
                    val dn = wIdx + workW
                    val lf = wIdx - 1
                    val rt = wIdx + 1

                    nextR[wIdx] = (redBuf[up] + redBuf[dn] + redBuf[lf] + redBuf[rt] +
                        0.5f * (redBuf[up - 1] + redBuf[up + 1] + redBuf[dn - 1] + redBuf[dn + 1])) / 6f
                    nextG[wIdx] = (greenBuf[up] + greenBuf[dn] + greenBuf[lf] + greenBuf[rt] +
                        0.5f * (greenBuf[up - 1] + greenBuf[up + 1] + greenBuf[dn - 1] + greenBuf[dn + 1])) / 6f
                    nextB[wIdx] = (blueBuf[up] + blueBuf[dn] + blueBuf[lf] + blueBuf[rt] +
                        0.5f * (blueBuf[up - 1] + blueBuf[up + 1] + blueBuf[dn - 1] + blueBuf[dn + 1])) / 6f
                }
            }
            System.arraycopy(nextR, 0, redBuf, 0, nextR.size)
            System.arraycopy(nextG, 0, greenBuf, 0, nextG.size)
            System.arraycopy(nextB, 0, blueBuf, 0, nextB.size)
        }

        // Write filled pixels back with subtle deterministic texture noise + feathered perimeter
        for (wy in 0 until workH) {
            val y = workMinY + wy
            val rowOffset = y * width
            val workRowOffset = wy * workW
            for (wx in 0 until workW) {
                val x = workMinX + wx
                val idx = rowOffset + x
                if (!mask[idx]) continue

                val wIdx = workRowOffset + wx
                val blend = feather[idx].coerceIn(0f, 1f)
                val grain = (((x * 374761393 + y * 668265263) ushr 24) and 0xFF) / 255f - 0.5f
                val microGrain = grain * 4.5f

                val fillR = (redBuf[wIdx] + microGrain).coerceIn(0f, 255f)
                val fillG = (greenBuf[wIdx] + microGrain).coerceIn(0f, 255f)
                val fillB = (blueBuf[wIdx] + microGrain).coerceIn(0f, 255f)

                val orig = pixels[idx]
                val finalR = (Color.red(orig) * (1f - blend) + fillR * blend).roundToInt().coerceIn(0, 255)
                val finalG = (Color.green(orig) * (1f - blend) + fillG * blend).roundToInt().coerceIn(0, 255)
                val finalB = (Color.blue(orig) * (1f - blend) + fillB * blend).roundToInt().coerceIn(0, 255)

                pixels[idx] = Color.argb(Color.alpha(orig), finalR, finalG, finalB)
            }
        }

        return Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
    }
}
