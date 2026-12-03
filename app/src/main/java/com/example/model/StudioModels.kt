package com.example.model

import android.graphics.Bitmap
import android.net.Uri

enum class StudioStage {
    UPLOAD,
    ENVIRONMENT,
    POLISH,
    EXPORTED
}

enum class StudioPlan(
    val title: String,
    val badge: String,
    val description: String
) {
    FREE_ON_DEVICE(
        title = "Free Studio",
        badge = "FREE • ADS",
        description = "AI prompts, light/text fix, water fit & 2K"
    ),
    PRO_CLOUD_AI(
        title = "Pro Paid Plan",
        badge = "PRO • 4K",
        description = "Ad-free Pro relight, cloud scenes & 4K"
    )
}

enum class ExportResolution(
    val label: String,
    val detail: String,
    val minLongEdge: Int,
    val requiresPaid: Boolean
) {
    HD_1080(
        label = "HD",
        detail = "1080px",
        minLongEdge = 1080,
        requiresPaid = false
    ),
    UHD_2K(
        label = "2K",
        detail = "2048px",
        minLongEdge = 2048,
        requiresPaid = false
    ),
    UHD_4K(
        label = "4K",
        detail = "3840px",
        minLongEdge = 3840,
        requiresPaid = true
    )
}

data class EnvironmentPreset(
    val id: String,
    val label: String,
    val promptDescription: String,
    val topColorHex: String = "#1D283A",
    val midColorHex: String = "#3B4F66",
    val bottomColorHex: String = "#18202C",
    val glowColorHex: String = "#F5A623",
    val isWaterDefault: Boolean = false
)

data class BackdropPromptSpec(
    val title: String = "",
    val prompt: String = "",
    val isWaterScene: Boolean = false,
    val topColorHex: String = "#1D283A",
    val midColorHex: String = "#3B4F66",
    val bottomColorHex: String = "#18202C",
    val glowColorHex: String = "#F5A623"
)

data class SubjectFixAdjustments(
    val brightness: Float = 0f,
    val shadowLift: Float = 0f,
    val highlightRecovery: Float = 0f,
    val clarity: Float = 0f,
    val warmth: Float = 0f,
    val sceneOverlayMatch: Float = 0f,
    val aiDiagnosticNote: String? = null
) {
    val isDefault: Boolean
        get() = brightness == 0f &&
            shadowLift == 0f &&
            highlightRecovery == 0f &&
            clarity == 0f &&
            warmth == 0f &&
            sceneOverlayMatch == 0f
}

data class ScenePlacementPlan(
    val backdropType: String = "studio",
    val isWaterScene: Boolean = false,
    val sceneExplanation: String = "Balanced framing & ambient color match.",
    val subjectScale: Float = 0.92f,
    val subjectHorizontalOffset: Float = 0f,
    val subjectBottomY: Float = 1.0f,
    val waterBlendRatio: Float = 0f,
    val backdropZoom: Float = 1.0f,
    val backdropVerticalBias: Float = 0.5f,
    val contactShadowOpacity: Float = 0.22f,
    val subjectExposureShift: Float = 0f,
    val subjectWarmthShift: Float = 0f,
    val ambientTintRed: Int = 255,
    val ambientTintGreen: Int = 255,
    val ambientTintBlue: Int = 255,
    val ambientTintStrength: Float = 0f
)

data class PolishAdjustments(
    val exposure: Float = 0f,
    val contrast: Float = 1f,
    val saturation: Float = 1f,
    val warmth: Float = 0f,
    val vignette: Float = 0f
) {
    val isDefault: Boolean
        get() = exposure == 0f &&
            contrast == 1f &&
            saturation == 1f &&
            warmth == 0f &&
            vignette == 0f
}

data class PolishSuggestion(
    val id: String,
    val title: String,
    val rationale: String,
    val adjustments: PolishAdjustments,
    val aiFinishPrompt: String
)

data class ExportResult(
    val uri: Uri,
    val displayName: String,
    val width: Int,
    val height: Int,
    val locationLabel: String
)

data class TextRegion(
    val id: String,
    val label: String,
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
    val isSelected: Boolean = true
)

data class BrushPoint(
    val x: Float,
    val y: Float
)

data class BrushStroke(
    val points: List<BrushPoint>,
    val normalizedRadius: Float = 0.026f
)

enum class AiRegenMode(
    val title: String,
    val subtitle: String
) {
    SHADOW_RESCUE(
        title = "Shadow Rescue",
        subtitle = "Lift dark shadows"
    ),
    OVERLIT_RESCUE(
        title = "Over-Lit Fix",
        subtitle = "Tame harsh brights"
    ),
    STUDIO_REGEN(
        title = "AI Regenerate",
        subtitle = "Studio clarity & light"
    )
}

data class StudioUiState(
    val stage: StudioStage = StudioStage.UPLOAD,
    val selectedPlan: StudioPlan = StudioPlan.FREE_ON_DEVICE,
    val hasUnlimitedAccess: Boolean = false,
    val isAdminUser: Boolean = false,
    val exportResolution: ExportResolution = ExportResolution.UHD_2K,
    val resolutionNotice: String? = null,
    val rawUploadedBitmap: Bitmap? = null,
    val originalBitmap: Bitmap? = null,
    val uncleanedOriginalBitmap: Bitmap? = null,
    val subjectFix: SubjectFixAdjustments = SubjectFixAdjustments(),
    val isFixingSubjectLight: Boolean = false,
    val isRegeneratingImage: Boolean = false,
    val aiRegenNotice: String? = null,
    val subjectFixError: String? = null,
    val detectedTextRegions: List<TextRegion> = emptyList(),
    val brushStrokes: List<BrushStroke> = emptyList(),
    val isTextBrushActive: Boolean = false,
    val brushSizeRatio: Float = 0.026f,
    val isDetectingText: Boolean = false,
    val isRemovingText: Boolean = false,
    val textRemovalMessage: String? = null,
    val textRemovalError: String? = null,
    val customBackdropBitmap: Bitmap? = null,
    val customBackdropName: String? = null,
    val useAiSmartSceneFit: Boolean = true,
    val backdropBlur: Float = 0.2f,
    val placementPlan: ScenePlacementPlan = ScenePlacementPlan(),
    val cachedCutoutBitmap: Bitmap? = null,
    val cachedBackdropBitmap: Bitmap? = null,
    val environmentResultBitmap: Bitmap? = null,
    val aiPolishedBitmap: Bitmap? = null,
    val isLoadingPhoto: Boolean = false,
    val selectedSceneTitle: String = DefaultEnvironmentPresets.first().label,
    val environmentPrompt: String = DefaultEnvironmentPresets.first().promptDescription,
    val activeBackdropSpec: BackdropPromptSpec? = null,
    val isPreparingPrompt: Boolean = false,
    val selectedPresetId: String? = DefaultEnvironmentPresets.first().id,
    val isGeneratingBackdrop: Boolean = false,
    val backdropError: String? = null,
    val isQuotaBlocked: Boolean = false,
    val isLoadingSuggestions: Boolean = false,
    val suggestionsError: String? = null,
    val sceneSummary: String? = null,
    val polishSuggestions: List<PolishSuggestion> = emptyList(),
    val selectedSuggestionId: String? = null,
    val adjustments: PolishAdjustments = PolishAdjustments(),
    val customPolishPrompt: String = "",
    val isApplyingAiPolish: Boolean = false,
    val polishError: String? = null,
    val isExporting: Boolean = false,
    val exportResult: ExportResult? = null,
    val exportError: String? = null
) {
    val activePreviewBitmap: Bitmap?
        get() = aiPolishedBitmap ?: environmentResultBitmap ?: originalBitmap

    val hasReplacedBackground: Boolean
        get() = environmentResultBitmap != null

    val hasCleanedOriginal: Boolean
        get() = uncleanedOriginalBitmap != null

    val isProOrAdminUnlocked: Boolean
        get() = hasUnlimitedAccess || selectedPlan == StudioPlan.PRO_CLOUD_AI
}

val DefaultEnvironmentPresets = listOf(
    EnvironmentPreset(
        id = "golden_rooftop",
        label = "Golden Rooftop",
        promptDescription = "A luxury city rooftop terrace at golden hour sunset, warm amber sunlight, soft architectural stone and glass railing, distant blurred skyline with creamy bokeh",
        topColorHex = "#2B2233",
        midColorHex = "#99583D",
        bottomColorHex = "#241B1E",
        glowColorHex = "#F5A623"
    ),
    EnvironmentPreset(
        id = "botanical_loft",
        label = "Botanical Loft",
        promptDescription = "A sunlit designer conservatory loft filled with lush tropical foliage, warm plaster walls, and dappled morning window light",
        topColorHex = "#203429",
        midColorHex = "#486852",
        bottomColorHex = "#1E2821",
        glowColorHex = "#CBE5B5"
    ),
    EnvironmentPreset(
        id = "alpine_peaks",
        label = "Alpine Sunrise",
        promptDescription = "A dramatic overlook in misty snow-dusted mountain peaks with crisp morning fog and warm sunrise glow",
        topColorHex = "#2A3E59",
        midColorHex = "#7A9BB8",
        bottomColorHex = "#2A343E",
        glowColorHex = "#FFD5A6"
    ),
    EnvironmentPreset(
        id = "obsidian_editorial",
        label = "Dark Luxury Studio",
        promptDescription = "A moody dark luxury portrait studio with dramatic directional key light, subtle warm rim glow, and textured slate backdrop",
        topColorHex = "#0B0D12",
        midColorHex = "#1B212C",
        bottomColorHex = "#090A0D",
        glowColorHex = "#D89A3C"
    ),
    EnvironmentPreset(
        id = "daylight_studio",
        label = "Soft Daylight",
        promptDescription = "A bright minimalist editorial photo studio with seamless warm stone backdrop and soft diffused natural window shadows",
        topColorHex = "#D8D2C8",
        midColorHex = "#C2B9AA",
        bottomColorHex = "#9D9385",
        glowColorHex = "#FFF7EA"
    ),
    EnvironmentPreset(
        id = "tokyo_neon",
        label = "Neon Rain Bokeh",
        promptDescription = "An atmospheric evening city street after rain with glowing cyan and amber neon lights reflected in soft bokeh",
        topColorHex = "#0A0F1D",
        midColorHex = "#14182D",
        bottomColorHex = "#1C1028",
        glowColorHex = "#00F0FF"
    ),
    EnvironmentPreset(
        id = "coastal_cliffs",
        label = "Ocean Sunset",
        promptDescription = "Sun-drenched Mediterranean ocean shore at sunset with warm golden reflections and calm turquoise water ripples",
        topColorHex = "#3E6C8E",
        midColorHex = "#F2C28B",
        bottomColorHex = "#143C4A",
        glowColorHex = "#FFE4B5",
        isWaterDefault = true
    )
)
