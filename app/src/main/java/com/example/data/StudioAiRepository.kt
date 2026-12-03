package com.example.data

import android.graphics.Bitmap
import android.util.Log
import com.example.model.AiRegenMode
import com.example.model.BackdropPromptSpec
import com.example.model.PolishAdjustments
import com.example.model.PolishSuggestion
import com.example.model.ScenePlacementPlan
import com.example.model.SubjectFixAdjustments
import com.example.model.TextRegion
import com.example.util.BitmapPipeline
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.AspectRatio
import com.google.firebase.ai.type.ImageConfig
import com.google.firebase.ai.type.ImagePart
import com.google.firebase.ai.type.ImageSize
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "StudioAiRepository"
private const val IMAGE_TIMEOUT_MS = 60_000L
private const val TEXT_PRIMARY_TIMEOUT_MS = 25_000L
private const val TEXT_FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded"
)

data class PolishAnalysisResult(
    val sceneSummary: String,
    val suggestions: List<PolishSuggestion>
)

class StudioAiRepository {

    private val scenePlacementSchema = Schema.obj(
        properties = mapOf(
            "backdropType" to Schema.enumeration(
                values = listOf("water", "shoreline", "indoor_floor", "outdoor_ground", "sky_horizon", "studio_bokeh"),
                description = "Primary surface or environment category detected in the background image"
            ),
            "isWaterScene" to Schema.boolean(
                description = "True if placing a standing person at the bottom of this background would put them on or inside water (ocean, sea, lake, pool, river)"
            ),
            "sceneExplanation" to Schema.string(
                description = "Concise 1-sentence explanation of what surface/lighting was identified and how framing, scale, water blend, or tint were adjusted"
            ),
            "subjectScale" to Schema.double(
                description = "Scale factor for the subject relative to frame height, from 0.50 to 1.05"
            ),
            "subjectHorizontalOffset" to Schema.double(
                description = "Horizontal offset from center, from -0.22 (left) to 0.22 (right), 0.0 is centered"
            ),
            "subjectBottomY" to Schema.double(
                description = "Normalized Y coordinate (0.62 to 1.0) where the bottom of the subject should sit; e.g. 0.88-0.96 for water immersion or horizon grounding, 1.0 for waist-up edge"
            ),
            "waterBlendRatio" to Schema.double(
                description = "Fraction of the subject bottom edge (0.0 to 0.34) to smoothly blend into water ripples/reflection; 0.0 when not in water"
            ),
            "backdropZoom" to Schema.double(
                description = "Zoom crop on the background from 1.0 (full) to 1.45 (closer framing on shore/horizon)"
            ),
            "backdropVerticalBias" to Schema.double(
                description = "Vertical crop bias from 0.0 (top) to 1.0 (bottom), 0.5 centered"
            ),
            "contactShadowOpacity" to Schema.double(
                description = "Soft ground/water contact shadow opacity from 0.0 to 0.45"
            ),
            "subjectExposureShift" to Schema.double(
                description = "Exposure shift for the subject from -0.20 to 0.20 to match backdrop brightness"
            ),
            "subjectWarmthShift" to Schema.double(
                description = "Warmth shift for the subject from -0.22 (cool) to 0.22 (warm) to match backdrop color temperature"
            ),
            "ambientTintRed" to Schema.integer(
                description = "Dominant backdrop ambient light red channel 0-255"
            ),
            "ambientTintGreen" to Schema.integer(
                description = "Dominant backdrop ambient light green channel 0-255"
            ),
            "ambientTintBlue" to Schema.integer(
                description = "Dominant backdrop ambient light blue channel 0-255"
            ),
            "ambientTintStrength" to Schema.double(
                description = "Strength of ambient light tint cast onto the subject, 0.0 to 0.22"
            )
        )
    )

    private val textDetectionSchema = Schema.obj(
        properties = mapOf(
            "textBoxes" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "label" to Schema.string(
                            description = "Short transcription or description of the detected text or watermark (e.g., 'Shot on Phone', 'Date stamp', 'Logo')"
                        ),
                        "ymin" to Schema.integer(
                            description = "Top coordinate in 0..1000 normalized image coordinates"
                        ),
                        "xmin" to Schema.integer(
                            description = "Left coordinate in 0..1000 normalized image coordinates"
                        ),
                        "ymax" to Schema.integer(
                            description = "Bottom coordinate in 0..1000 normalized image coordinates"
                        ),
                        "xmax" to Schema.integer(
                            description = "Right coordinate in 0..1000 normalized image coordinates"
                        )
                    )
                ),
                description = "List of all visible text overlays, camera watermarks, timestamps, logos, or captions detected in the image; empty array if none"
            )
        )
    )

    private val backdropPromptSchema = Schema.obj(
        properties = mapOf(
            "prompt" to Schema.string(
                description = "Detailed, photorealistic photography backdrop generation prompt expanded from the short title"
            ),
            "isWaterScene" to Schema.boolean(
                description = "True if the title implies water surface where a subject might stand or wade (ocean, sea, lake, pool, beach, waterfall)"
            ),
            "topColorHex" to Schema.string(
                description = "Top sky/ceiling atmospheric hex color like #2B2233"
            ),
            "midColorHex" to Schema.string(
                description = "Horizon/mid-ground ambient hex color like #99583D"
            ),
            "bottomColorHex" to Schema.string(
                description = "Lower foreground/surface hex color like #241B1E"
            ),
            "glowColorHex" to Schema.string(
                description = "Soft bokeh/highlight accent hex color like #F5A623"
            )
        )
    )

    private val subjectFixSchema = Schema.obj(
        properties = mapOf(
            "diagnosticNote" to Schema.string(
                description = "Short 1-sentence summary of detected glare, shadows, haze/blur, or color mismatch fixed for this photo"
            ),
            "brightness" to Schema.double(
                description = "Exposure fix between -0.35 (reduce bright glare) and 0.35 (brighten dark photo)"
            ),
            "shadowLift" to Schema.double(
                description = "Shadow recovery between 0.0 and 0.60 to reveal dark subject details"
            ),
            "highlightRecovery" to Schema.double(
                description = "Highlight/glare taming between 0.0 and 0.65 when photo has harsh bright light"
            ),
            "clarity" to Schema.double(
                description = "Dehaze & crispness boost between 0.0 and 0.65 when subject view is unclear or hazy"
            ),
            "warmth" to Schema.double(
                description = "Color temperature correction between -0.30 and 0.30 to harmonize with the backdrop"
            ),
            "sceneOverlayMatch" to Schema.double(
                description = "Ambient overlay integration strength between 0.0 and 0.40 to blend original photo lighting into the scene"
            )
        )
    )

    private val polishSuggestionSchema = Schema.obj(
        properties = mapOf(
            "sceneSummary" to Schema.string(
                description = "A concise one-sentence lighting and color critique of the composited photo."
            ),
            "suggestions" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "title" to Schema.string(
                            description = "Short 2-4 word polish preset title"
                        ),
                        "rationale" to Schema.string(
                            description = "One sentence explaining how this filter and lighting tweak improves the photo"
                        ),
                        "exposure" to Schema.double(
                            description = "Exposure shift between -0.25 and 0.25 (0.0 is neutral)"
                        ),
                        "contrast" to Schema.double(
                            description = "Contrast multiplier between 0.85 and 1.35 (1.0 is neutral)"
                        ),
                        "saturation" to Schema.double(
                            description = "Color saturation multiplier between 0.70 and 1.35 (1.0 is neutral)"
                        ),
                        "warmth" to Schema.double(
                            description = "Color temperature shift between -0.25 (cool) and 0.25 (warm)"
                        ),
                        "vignette" to Schema.double(
                            description = "Optical edge vignette strength between 0.0 and 0.50"
                        ),
                        "aiFinishPrompt" to Schema.string(
                            description = "Actionable creative lighting and color-grading instruction for an AI polish pass"
                        )
                    )
                ),
                description = "3 distinct, professional filter and lighting suggestions tailored to this specific photo"
            )
        )
    )

    private fun buildImageModel(
        modelName: String,
        aspectRatio: AspectRatio?
    ): GenerativeModel {
        val config = generationConfig {
            responseModalities = listOf(ResponseModality.IMAGE)
            if (aspectRatio != null) {
                imageConfig = ImageConfig.builder()
                    .setAspectRatio(aspectRatio)
                    .setImageSize(ImageSize.SIZE_2K)
                    .build()
            }
        }
        return Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = config
        )
    }

    private fun buildStructuredJsonModel(
        modelName: String,
        thinkingLevel: ThinkingLevel,
        schema: Schema
    ): GenerativeModel {
        return Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = schema
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig {
                    this.thinkingLevel = thinkingLevel
                }
            }
        )
    }

    private val primaryPlacementModel by lazy {
        buildStructuredJsonModel("gemini-4-hydrogen", ThinkingLevel.LOW, scenePlacementSchema)
    }

    private val fallbackPlacementModel by lazy {
        buildStructuredJsonModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL, scenePlacementSchema)
    }

    private val primaryAnalyzerModel by lazy {
        buildStructuredJsonModel("gemini-4-hydrogen", ThinkingLevel.LOW, polishSuggestionSchema)
    }

    private val fallbackAnalyzerModel by lazy {
        buildStructuredJsonModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL, polishSuggestionSchema)
    }

    private val primaryTextDetectorModel by lazy {
        buildStructuredJsonModel("gemini-4-hydrogen", ThinkingLevel.LOW, textDetectionSchema)
    }

    private val fallbackTextDetectorModel by lazy {
        buildStructuredJsonModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL, textDetectionSchema)
    }

    private val primaryPromptPrepModel by lazy {
        buildStructuredJsonModel("gemini-4-hydrogen", ThinkingLevel.LOW, backdropPromptSchema)
    }

    private val fallbackPromptPrepModel by lazy {
        buildStructuredJsonModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL, backdropPromptSchema)
    }

    private val primarySubjectFixModel by lazy {
        buildStructuredJsonModel("gemini-4-hydrogen", ThinkingLevel.LOW, subjectFixSchema)
    }

    private val fallbackSubjectFixModel by lazy {
        buildStructuredJsonModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL, subjectFixSchema)
    }

    suspend fun prepareBackdropPrompt(sceneTitle: String): BackdropPromptSpec {
        val cleanTitle = sceneTitle.trim().ifBlank { "Soft Daylight" }
        val prompt = content {
            text(
                "You are an art director for a photo backdrop generator. " +
                    "Expand the short scene title \"$cleanTitle\" into a rich, concise 1-2 sentence photography backdrop prompt describing lighting direction, depth of field, surface/grounding, and atmosphere (do NOT include a person in the prompt). " +
                    "Also provide matching hex colors (topColorHex, midColorHex, bottomColorHex, glowColorHex) and whether it involves standing/wading water (isWaterScene)."
            )
        }

        val jsonText = runTextWithFallback(
            primary = primaryPromptPrepModel,
            fallback = fallbackPromptPrepModel
        ) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                }
            }
            buffer.toString()
        }

        if (jsonText.isBlank()) {
            return BackdropPromptSpec(
                title = cleanTitle,
                prompt = "A photorealistic $cleanTitle environment with soft natural depth-of-field bokeh and balanced directional studio light"
            )
        }

        val root = JSONObject(jsonText)
        return BackdropPromptSpec(
            title = cleanTitle,
            prompt = root.optString("prompt", "").ifBlank {
                "A photorealistic $cleanTitle environment with natural lighting and shallow depth-of-field bokeh"
            },
            isWaterScene = root.optBoolean("isWaterScene", false),
            topColorHex = root.optString("topColorHex", "#1D283A"),
            midColorHex = root.optString("midColorHex", "#3B4F66"),
            bottomColorHex = root.optString("bottomColorHex", "#18202C"),
            glowColorHex = root.optString("glowColorHex", "#F5A623")
        )
    }

    suspend fun analyzeSubjectLightAndClarity(
        subjectBitmap: Bitmap,
        backdropBitmap: Bitmap?,
        sceneTitle: String
    ): SubjectFixAdjustments {
        val preparedSubject = BitmapPipeline.scaleDownForAi(subjectBitmap, maxDimension = 768)
        val prompt = if (backdropBitmap != null) {
            val preparedBg = BitmapPipeline.scaleDownForAi(backdropBitmap, maxDimension = 512)
            content {
                image(preparedSubject)
                image(preparedBg)
                text(
                    "Image 1 is the user's original uploaded photo. Image 2 is the selected backdrop. " +
                        "Inspect Image 1 for visual defects: harsh bright glare/overexposed hotspots, dark backlit shadows, haze/foggy contrast, unclear details, or color temperature mismatch with Image 2. " +
                        "Recommend repair parameters (brightness, shadowLift, highlightRecovery, clarity, warmth, sceneOverlayMatch) so Image 1 looks clear, evenly lit, and naturally integrated with Image 2."
                )
            }
        } else {
            content {
                image(preparedSubject)
                text(
                    "Inspect this uploaded photo for visual defects: harsh bright light/glare, dark backlit shadows, haze, unclear view, or uneven color cast. " +
                        "Target scene context: \"$sceneTitle\". " +
                        "Recommend repair parameters (brightness, shadowLift, highlightRecovery, clarity, warmth, sceneOverlayMatch) so the subject looks crisp, natural, and well-balanced for compositing."
                )
            }
        }

        val jsonText = runTextWithFallback(
            primary = primarySubjectFixModel,
            fallback = fallbackSubjectFixModel
        ) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                }
            }
            buffer.toString()
        }

        if (jsonText.isBlank()) {
            throw IllegalStateException("AI lighting repair returned empty values.")
        }

        val root = JSONObject(jsonText)
        return SubjectFixAdjustments(
            brightness = root.optDouble("brightness", 0.0).toFloat().coerceIn(-0.35f, 0.35f),
            shadowLift = root.optDouble("shadowLift", 0.16).toFloat().coerceIn(0f, 0.60f),
            highlightRecovery = root.optDouble("highlightRecovery", 0.20).toFloat().coerceIn(0f, 0.65f),
            clarity = root.optDouble("clarity", 0.24).toFloat().coerceIn(-0.15f, 0.65f),
            warmth = root.optDouble("warmth", 0.0).toFloat().coerceIn(-0.30f, 0.30f),
            sceneOverlayMatch = root.optDouble("sceneOverlayMatch", 0.16).toFloat().coerceIn(0f, 0.45f),
            aiDiagnosticNote = root.optString(
                "diagnosticNote",
                "Balanced highlights, lifted shadows, and boosted clarity."
            )
        )
    }

    suspend fun fixPhotoLightAndClarityPro(
        sourceBitmap: Bitmap,
        backdropBitmap: Bitmap?,
        sceneTitle: String
    ): Bitmap {
        val prepared = BitmapPipeline.scaleDownForAi(sourceBitmap, maxDimension = 1024)
        val aspectRatio = matchAspectRatio(prepared.width, prepared.height)
        val request = if (backdropBitmap != null) {
            val preparedBg = BitmapPipeline.scaleDownForAi(backdropBitmap, maxDimension = 768)
            content {
                image(prepared)
                image(preparedBg)
                text(
                    "Fix lighting defects, harsh glare, lens haze, and unclear/soft areas on the foreground subject in Image 1 while matching the ambient lighting and color tone of Image 2. " +
                        "Keep the person's identity, pose, and composition completely faithful."
                )
            }
        } else {
            content {
                image(prepared)
                text(
                    "Cleanly repair harsh bright glare, dark backlit shadows, lens haze, and unclear/low-clarity details in this photo so it fits naturally into a \"$sceneTitle\" scene. " +
                        "Preserve the subject's identity and natural textures faithfully."
                )
            }
        }
        return runImageEditWithBaselineFallback(aspectRatio, request)
    }

    suspend fun regenerateImageQualityPro(
        sourceBitmap: Bitmap,
        mode: AiRegenMode,
        sceneTitle: String,
        backdropBitmap: Bitmap? = null
    ): Bitmap {
        val prepared = BitmapPipeline.scaleDownForAi(sourceBitmap, maxDimension = 1024)
        val aspectRatio = matchAspectRatio(prepared.width, prepared.height)
        val instruction = when (mode) {
            AiRegenMode.SHADOW_RESCUE ->
                "This photograph has dark, underexposed shadows obscuring the subject and details. " +
                    "Lift and recover shadowed areas on the face, hair, clothing, and textures with natural studio fill lighting, clean tonal separation, and noise-free clarity while preserving identity and natural background mood ($sceneTitle)."
            AiRegenMode.OVERLIT_RESCUE ->
                "This photograph is overly bright / washed out with harsh highlights and glare ('enlightened too much'). " +
                    "Recover blown-out highlights, balance excessive brightness and harsh hotspots on skin and surfaces, restore rich natural contrast and color fidelity while keeping the subject's identity and \"$sceneTitle\" atmosphere completely faithful."
            AiRegenMode.STUDIO_REGEN ->
                "Perform a high-precision studio AI image regeneration and restoration on this photograph. " +
                    "Fix uneven lighting (whether shadowed or over-bright), sharpen natural textures and optical crispness, harmonize ambient bounce light with the \"$sceneTitle\" environment, and deliver clean editorial photographic realism while preserving the person's identity, pose, and composition."
        }
        val request = if (backdropBitmap != null) {
            val preparedBg = BitmapPipeline.scaleDownForAi(backdropBitmap, maxDimension = 768)
            content {
                image(prepared)
                image(preparedBg)
                text(
                    "$instruction Use Image 2 purely as lighting and color temperature reference so Image 1 blends seamlessly."
                )
            }
        } else {
            content {
                image(prepared)
                text(instruction)
            }
        }
        return runImageEditWithBaselineFallback(aspectRatio, request)
    }

    suspend fun detectTextAndWatermarks(sourceBitmap: Bitmap): List<TextRegion> {
        val prepared = BitmapPipeline.scaleDownForAi(sourceBitmap, maxDimension = 1024)
        val prompt = content {
            image(prepared)
            text(
                "Detect ALL overlaid text, phone camera brand/model watermarks (for example bottom-corner camera tags), date/time stamps, overlaid captions, logos, or translucent watermarks in this photo. " +
                    "Return tight bounding boxes around each text/watermark block using 0..1000 normalized coordinates (ymin, xmin, ymax, xmax). " +
                    "Do not include real-world background objects unless they are overlaid watermark text. If there is no overlaid text or watermark, return an empty array."
            )
        }

        val jsonText = runTextWithFallback(
            primary = primaryTextDetectorModel,
            fallback = fallbackTextDetectorModel
        ) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                }
            }
            buffer.toString()
        }

        if (jsonText.isBlank()) {
            return emptyList()
        }

        val root = JSONObject(jsonText)
        val boxes = root.optJSONArray("textBoxes") ?: return emptyList()
        return buildList {
            for (i in 0 until boxes.length()) {
                val obj = boxes.optJSONObject(i) ?: continue
                val ymin = (obj.optInt("ymin", 0) / 1000f).coerceIn(0f, 1f)
                val xmin = (obj.optInt("xmin", 0) / 1000f).coerceIn(0f, 1f)
                val ymax = (obj.optInt("ymax", 0) / 1000f).coerceIn(0f, 1f)
                val xmax = (obj.optInt("xmax", 0) / 1000f).coerceIn(0f, 1f)
                if (xmax > xmin + 0.005f && ymax > ymin + 0.005f) {
                    add(
                        TextRegion(
                            id = "text_box_$i",
                            label = obj.optString("label", "Text ${i + 1}").ifBlank { "Text ${i + 1}" },
                            left = xmin,
                            top = ymin,
                            right = xmax,
                            bottom = ymax,
                            isSelected = true
                        )
                    )
                }
            }
        }
    }

    suspend fun removeTextAndWatermarksPro(
        sourceBitmap: Bitmap,
        regions: List<TextRegion>
    ): Bitmap {
        val prepared = BitmapPipeline.scaleDownForAi(sourceBitmap, maxDimension = 1024)
        val aspectRatio = matchAspectRatio(prepared.width, prepared.height)
        val labelsSummary = regions.filter { it.isSelected }.joinToString(", ") { "\"${it.label}\"" }
        val targetClause = if (labelsSummary.isNotBlank()) {
            "Specifically remove these text/watermark overlays: $labelsSummary, plus any subtle camera watermarks, timestamps, or corner logos. "
        } else {
            "Remove all overlaid text, phone camera watermarks, corner logos, captions, and date/time stamps. "
        }
        val request = content {
            image(prepared)
            text(
                targetClause +
                    "Cleanly reconstruct the underlying background, skin, clothing, or textures where the text was, keeping the rest of the photograph completely identical."
            )
        }
        return runImageEditWithBaselineFallback(aspectRatio, request)
    }

    suspend fun analyzeScenePlacement(
        subjectBitmap: Bitmap,
        backdropBitmap: Bitmap
    ): ScenePlacementPlan {
        val preparedSubject = BitmapPipeline.scaleDownForAi(subjectBitmap, maxDimension = 640)
        val preparedBackdrop = BitmapPipeline.scaleDownForAi(backdropBitmap, maxDimension = 640)

        val prompt = content {
            image(preparedSubject)
            image(preparedBackdrop)
            text(
                "Image 1 is the foreground subject photo. Image 2 is the chosen background photo. " +
                    "Analyze Image 2 carefully to prevent awkward compositing (for example, a person appearing to float or stand unnaturally on top of open water). " +
                    "If Image 2 shows ocean, pool, lake, river, or beach water near the lower half, set isWaterScene=true, recommend natural framing (backdropZoom / backdropVerticalBias / subjectBottomY) and a waterBlendRatio (0.14 to 0.30) so the subject's lower edge blends realistically into water ripples instead of floating above waves. " +
                    "If Image 2 shows ground, street, floor, or studio, align subjectBottomY with the floor/horizon and set contactShadowOpacity appropriately. " +
                    "Also return subjectExposureShift, subjectWarmthShift, and ambientTintRGB/Strength so the subject's lighting matches Image 2."
            )
        }

        val jsonText = runTextWithFallback(
            primary = primaryPlacementModel,
            fallback = fallbackPlacementModel
        ) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                }
            }
            buffer.toString()
        }

        if (jsonText.isBlank()) {
            throw IllegalStateException("AI returned an empty scene placement plan.")
        }

        val root = JSONObject(jsonText)
        val isWater = root.optBoolean("isWaterScene", false)
        return ScenePlacementPlan(
            backdropType = root.optString("backdropType", "studio_bokeh"),
            isWaterScene = isWater,
            sceneExplanation = root.optString(
                "sceneExplanation",
                "Adjusted subject scale, horizon placement, and ambient lighting match."
            ),
            subjectScale = root.optDouble("subjectScale", 0.92).toFloat().coerceIn(0.45f, 1.08f),
            subjectHorizontalOffset = root.optDouble("subjectHorizontalOffset", 0.0).toFloat().coerceIn(-0.25f, 0.25f),
            subjectBottomY = root.optDouble("subjectBottomY", if (isWater) 0.94 else 1.0).toFloat().coerceIn(0.60f, 1.0f),
            waterBlendRatio = root.optDouble("waterBlendRatio", if (isWater) 0.22 else 0.0).toFloat().coerceIn(0f, 0.38f),
            backdropZoom = root.optDouble("backdropZoom", 1.0).toFloat().coerceIn(1.0f, 1.50f),
            backdropVerticalBias = root.optDouble("backdropVerticalBias", 0.5).toFloat().coerceIn(0f, 1f),
            contactShadowOpacity = root.optDouble("contactShadowOpacity", 0.22).toFloat().coerceIn(0f, 0.55f),
            subjectExposureShift = root.optDouble("subjectExposureShift", 0.0).toFloat().coerceIn(-0.25f, 0.25f),
            subjectWarmthShift = root.optDouble("subjectWarmthShift", 0.0).toFloat().coerceIn(-0.25f, 0.25f),
            ambientTintRed = root.optInt("ambientTintRed", 255).coerceIn(0, 255),
            ambientTintGreen = root.optInt("ambientTintGreen", 255).coerceIn(0, 255),
            ambientTintBlue = root.optInt("ambientTintBlue", 255).coerceIn(0, 255),
            ambientTintStrength = root.optDouble("ambientTintStrength", 0.06).toFloat().coerceIn(0f, 0.25f)
        )
    }

    suspend fun replaceBackground(
        sourceBitmap: Bitmap,
        environmentDescription: String,
        customBackdrop: Bitmap? = null
    ): Bitmap {
        val prepared = BitmapPipeline.scaleDownForAi(sourceBitmap, maxDimension = 1024)
        val aspectRatio = matchAspectRatio(prepared.width, prepared.height)

        val request = if (customBackdrop != null) {
            val preparedBg = BitmapPipeline.scaleDownForAi(customBackdrop, maxDimension = 1024)
            content {
                image(prepared)
                image(preparedBg)
                text(
                    "Place the main foreground subject from Image 1 naturally into the background scene of Image 2. " +
                        "Identify the surface in Image 2 (for instance, if Image 2 is water/ocean/pool, position or submerge the subject naturally in the water with realistic ripples and reflections rather than floating on top of water; if it is solid ground or indoor floor, cast natural contact shadows). " +
                        "Preserve the subject's identity, face, hair, and clothing, and match the color temperature, ambient bounce light, and depth of field of Image 2."
                )
            }
        } else {
            val promptText = buildString {
                append("Replace ONLY the background behind the main foreground subject with this environment: ")
                append(environmentDescription.trim())
                append(". ")
                append("Preserve the main subject's identity, facial features, expression, hair, clothing, pose, and sharp edges faithfully. ")
                append("Match ambient bounce light, rim highlights, shadow direction, depth of field, and color temperature between the subject and the new environment for a seamless, photorealistic editorial photograph.")
            }
            content {
                image(prepared)
                text(promptText)
            }
        }

        return runImageEditWithBaselineFallback(aspectRatio, request)
    }

    suspend fun applyGenerativePolish(
        compositedBitmap: Bitmap,
        polishInstruction: String
    ): Bitmap {
        val prepared = BitmapPipeline.scaleDownForAi(compositedBitmap, maxDimension = 1024)
        val aspectRatio = matchAspectRatio(prepared.width, prepared.height)

        val promptText = buildString {
            append("Perform a subtle, high-end professional finishing and lighting polish on this photograph: ")
            append(polishInstruction.trim())
            append(". ")
            append("Keep the subject, background geometry, and composition identical; refine only the lighting balance, rim light integration, color grading, filmic contrast, and studio polish.")
        }

        val request = content {
            image(prepared)
            text(promptText)
        }

        return runImageEditWithBaselineFallback(aspectRatio, request)
    }

    private suspend fun runImageEditWithBaselineFallback(
        aspectRatio: AspectRatio,
        request: com.google.firebase.ai.type.Content
    ): Bitmap {
        val response = try {
            withTimeout(40_000L) {
                try {
                    buildImageModel("gemini-nano-banana-2.1", aspectRatio).generateContent(request)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: ServerException) {
                    if (isTransientAiFailure(e)) throw e
                    val msg = e.message.orEmpty().lowercase()
                    if ("app check" in msg || "403" in msg || "401" in msg) throw e
                    Log.w(TAG, "ImageConfig edit failed (${e.message}); retrying with zero-config baseline", e)
                    buildImageModel("gemini-nano-banana-2.1", aspectRatio = null).generateContent(request)
                }
            }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary image model timed out; failing over to gemini-3.1-flash-lite-image", e)
            withTimeout(40_000L) {
                buildImageModel("gemini-3.1-flash-lite-image", aspectRatio = null).generateContent(request)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary image model hit quota/transient failure; failing over to gemini-3.1-flash-lite-image", e)
            withTimeout(40_000L) {
                buildImageModel("gemini-3.1-flash-lite-image", aspectRatio = null).generateContent(request)
            }
        }

        val imagePart = response.candidates.firstOrNull()
            ?.content?.parts?.filterIsInstance<ImagePart>()
            ?.firstOrNull()

        return imagePart?.image ?: throw IllegalStateException(
            "The AI model completed without returning an edited image."
        )
    }

    suspend fun generatePolishSuggestions(
        compositedBitmap: Bitmap,
        environmentDescription: String
    ): PolishAnalysisResult {
        val prepared = BitmapPipeline.scaleDownForAi(compositedBitmap, maxDimension = 896)
        val prompt = content {
            image(prepared)
            text(
                "You are a master editorial photo retoucher and colorist. " +
                    "The subject was just placed into this environment: \"$environmentDescription\". " +
                    "Evaluate the lighting harmony, color temperature, contrast, and atmosphere of this image, " +
                    "and recommend 3 distinct professional filter and lighting polish presets tailored to it."
            )
        }

        val jsonText = runTextWithFallback(
            primary = primaryAnalyzerModel,
            fallback = fallbackAnalyzerModel
        ) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                }
            }
            buffer.toString()
        }

        if (jsonText.isBlank()) {
            throw IllegalStateException("AI returned an empty lighting analysis.")
        }

        val root = JSONObject(jsonText)
        val summary = root.optString(
            "sceneSummary",
            "Ready for color grading and lighting polish."
        )
        val items = root.getJSONArray("suggestions")
        val suggestions = buildList {
            for (i in 0 until items.length()) {
                val obj = items.getJSONObject(i)
                add(
                    PolishSuggestion(
                        id = "ai_suggestion_$i",
                        title = obj.getString("title"),
                        rationale = obj.getString("rationale"),
                        adjustments = PolishAdjustments(
                            exposure = obj.optDouble("exposure", 0.0).toFloat().coerceIn(-0.35f, 0.35f),
                            contrast = obj.optDouble("contrast", 1.0).toFloat().coerceIn(0.75f, 1.45f),
                            saturation = obj.optDouble("saturation", 1.0).toFloat().coerceIn(0.4f, 1.5f),
                            warmth = obj.optDouble("warmth", 0.0).toFloat().coerceIn(-0.3f, 0.3f),
                            vignette = obj.optDouble("vignette", 0.15).toFloat().coerceIn(0f, 0.65f)
                        ),
                        aiFinishPrompt = obj.getString("aiFinishPrompt")
                    )
                )
            }
        }
        if (suggestions.isEmpty()) {
            throw IllegalStateException("No lighting suggestions were returned.")
        }
        return PolishAnalysisResult(sceneSummary = summary, suggestions = suggestions)
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runTextWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(TEXT_PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out; falling back to gemini-3.5-flash-lite", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(TEXT_FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    private fun matchAspectRatio(width: Int, height: Int): AspectRatio {
        if (width <= 0 || height <= 0) return AspectRatio.SQUARE_1x1
        val ratio = width.toFloat() / height.toFloat()
        return when {
            ratio >= 1.55f -> AspectRatio.LANDSCAPE_16x9
            ratio >= 1.18f -> AspectRatio.LANDSCAPE_4x3
            ratio <= 0.65f -> AspectRatio.PORTRAIT_9x16
            ratio <= 0.85f -> AspectRatio.PORTRAIT_3x4
            else -> AspectRatio.SQUARE_1x1
        }
    }
}
