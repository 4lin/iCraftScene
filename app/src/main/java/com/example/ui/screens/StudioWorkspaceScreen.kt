package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.BrightnessMedium
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Landscape
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Water
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.AiRegenMode
import com.example.model.BrushStroke
import com.example.model.EnvironmentPreset
import com.example.model.ExportResolution
import com.example.model.PolishAdjustments
import com.example.model.PolishSuggestion
import com.example.model.ScenePlacementPlan
import com.example.model.StudioPlan
import com.example.model.StudioStage
import com.example.model.StudioUiState
import com.example.model.SubjectFixAdjustments
import com.example.ui.components.FreeVersionAdSlot
import com.example.ui.components.InteractivePhotoCanvas
import com.example.ui.components.StudioErrorBanner

private enum class EnvironmentToolTab {
    SCENES,
    FIX_LIGHT,
    CLEAN_TEXT,
    FIT_BLUR,
    ENGINE
}

private enum class PolishToolTab {
    PLACEMENT,
    FIX_LIGHT,
    AI_LOOKS,
    TUNE,
    SIZE
}

@Composable
fun StudioWorkspaceScreen(
    uiState: StudioUiState,
    onSelectStage: (StudioStage) -> Unit,
    onSelectPlan: (StudioPlan) -> Unit,
    onUnlockPro: () -> Unit,
    onSelectExportResolution: (ExportResolution) -> Unit,
    onUnlock4KWithProPlan: () -> Unit,
    onSwitchToFreeAndApply: () -> Unit,
    onSelectPreset: (EnvironmentPreset) -> Unit,
    onSceneTitleChange: (String) -> Unit,
    onEnvironmentPromptChange: (String) -> Unit,
    onPickCustomBackdrop: () -> Unit,
    onClearCustomBackdrop: () -> Unit,
    onToggleAiSmartSceneFit: (Boolean) -> Unit,
    onBackdropBlurChange: (Float) -> Unit,
    onReplaceBackground: () -> Unit,
    onSkipToPolish: () -> Unit,
    onAutoFixSubjectLightFree: () -> Unit,
    onProFixSubjectLight: () -> Unit,
    onUpdateSubjectFix: ((SubjectFixAdjustments) -> SubjectFixAdjustments) -> Unit,
    onResetSubjectFix: () -> Unit,
    onUpdatePlacement: ((ScenePlacementPlan) -> ScenePlacementPlan) -> Unit,
    onReanalyzePlacement: () -> Unit,
    onRetrySuggestions: () -> Unit,
    onSelectSuggestion: (PolishSuggestion) -> Unit,
    onCustomPolishPromptChange: (String) -> Unit,
    onApplyAiPolish: () -> Unit,
    onApplyAiRegen: (AiRegenMode) -> Unit,
    onDismissAiRegenNotice: () -> Unit,
    onAdjustmentsChange: ((PolishAdjustments) -> PolishAdjustments) -> Unit,
    onResetAdjustments: () -> Unit,
    onScanPhotoForText: () -> Unit,
    onToggleTextRegion: (String) -> Unit,
    onSetTextBrushActive: (Boolean) -> Unit,
    onUpdateBrushSize: (Float) -> Unit,
    onAddBrushStroke: (BrushStroke) -> Unit,
    onClearTextMarks: () -> Unit,
    onRemoveTextFree: () -> Unit,
    onRemoveTextPro: () -> Unit,
    onUndoTextCleanup: () -> Unit,
    onExportToGallery: () -> Unit,
    onOpenInGallery: () -> Unit,
    onStartNewPhoto: () -> Unit,
    modifier: Modifier = Modifier
) {
    val originalBitmap = uiState.originalBitmap ?: return
    val activeBitmap = uiState.activePreviewBitmap ?: originalBitmap

    // On Free plan, leave bottom menu collapsed initially so the lower half clearly serves the Free ad stage;
    // tapping Menu or any bottom quick pill smoothly expands tools upward while keeping photo visual contact.
    var activeEnvTab by remember {
        mutableStateOf<EnvironmentToolTab?>(
            if (uiState.isProOrAdminUnlocked) EnvironmentToolTab.SCENES else null
        )
    }
    var activePolishTab by remember {
        mutableStateOf<PolishToolTab?>(
            if (uiState.isProOrAdminUnlocked) PolishToolTab.AI_LOOKS else null
        )
    }

    LaunchedEffect(uiState.stage, uiState.placementPlan.isWaterScene, uiState.cachedCutoutBitmap) {
        if (uiState.stage == StudioStage.POLISH &&
            uiState.cachedCutoutBitmap != null &&
            uiState.placementPlan.isWaterScene &&
            activePolishTab != null
        ) {
            activePolishTab = PolishToolTab.PLACEMENT
        } else if (uiState.stage == StudioStage.POLISH &&
            activePolishTab == PolishToolTab.PLACEMENT &&
            uiState.cachedCutoutBitmap == null
        ) {
            activePolishTab = PolishToolTab.AI_LOOKS
        }
    }

    LaunchedEffect(uiState.stage, activeEnvTab) {
        if ((uiState.stage != StudioStage.ENVIRONMENT || activeEnvTab != EnvironmentToolTab.CLEAN_TEXT) && uiState.isTextBrushActive) {
            onSetTextBrushActive(false)
        }
    }

    val isCanvasBusy = uiState.isGeneratingBackdrop ||
        uiState.isApplyingAiPolish ||
        uiState.isRegeneratingImage ||
        uiState.isRemovingText ||
        uiState.isFixingSubjectLight

    val busyMessage = when {
        uiState.isRemovingText -> "Removing text & watermarks…"
        uiState.isFixingSubjectLight -> "Fixing photo light & clarity…"
        uiState.isRegeneratingImage -> "Regenerating photo quality…"
        uiState.isGeneratingBackdrop && uiState.selectedPlan == StudioPlan.FREE_ON_DEVICE ->
            "Matching subject & scene…"
        uiState.isGeneratingBackdrop -> stringResource(R.string.loading_backdrop)
        uiState.isApplyingAiPolish -> "Applying Pro AI finish…"
        else -> ""
    }
    val showTextOverlays = uiState.stage == StudioStage.ENVIRONMENT && activeEnvTab == EnvironmentToolTab.CLEAN_TEXT

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isExpandedLayout = maxWidth >= 720.dp

        if (isExpandedLayout) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1.1f)
                        .fillMaxHeight(),
                    contentAlignment = Alignment.Center
                ) {
                    InteractivePhotoCanvas(
                        originalBitmap = originalBitmap,
                        activeBitmap = activeBitmap,
                        hasReplacedBackground = uiState.hasReplacedBackground,
                        hasSubjectLightFix = !uiState.subjectFix.isDefault,
                        adjustments = uiState.adjustments,
                        isBusy = isCanvasBusy,
                        busyMessage = busyMessage,
                        showTextOverlays = showTextOverlays,
                        detectedTextRegions = uiState.detectedTextRegions,
                        brushStrokes = uiState.brushStrokes,
                        isTextBrushActive = uiState.isTextBrushActive && showTextOverlays,
                        brushSizeRatio = uiState.brushSizeRatio,
                        onToggleTextRegion = onToggleTextRegion,
                        onAddBrushStroke = onAddBrushStroke
                    )
                }

                Column(
                    modifier = Modifier
                        .weight(0.9f)
                        .fillMaxHeight(),
                    verticalArrangement = Arrangement.Bottom
                ) {
                    WorkspaceBottomControls(
                        uiState = uiState,
                        activeEnvTab = activeEnvTab,
                        onEnvTabClick = { tab -> activeEnvTab = if (activeEnvTab == tab) null else tab },
                        onToggleEnvMenu = {
                            activeEnvTab = if (activeEnvTab == null) EnvironmentToolTab.SCENES else null
                        },
                        onCollapseEnvTab = { activeEnvTab = null },
                        activePolishTab = activePolishTab,
                        onPolishTabClick = { tab -> activePolishTab = if (activePolishTab == tab) null else tab },
                        onTogglePolishMenu = {
                            activePolishTab = if (activePolishTab == null) {
                                if (uiState.placementPlan.isWaterScene && uiState.cachedCutoutBitmap != null) {
                                    PolishToolTab.PLACEMENT
                                } else {
                                    PolishToolTab.AI_LOOKS
                                }
                            } else {
                                null
                            }
                        },
                        onCollapsePolishTab = { activePolishTab = null },
                        maxTrayHeight = 360,
                        onSelectStage = onSelectStage,
                        onSelectPlan = onSelectPlan,
                        onUnlockPro = onUnlockPro,
                        onSelectExportResolution = onSelectExportResolution,
                        onUnlock4KWithProPlan = onUnlock4KWithProPlan,
                        onSwitchToFreeAndApply = onSwitchToFreeAndApply,
                        onSelectPreset = onSelectPreset,
                        onSceneTitleChange = onSceneTitleChange,
                        onEnvironmentPromptChange = onEnvironmentPromptChange,
                        onPickCustomBackdrop = onPickCustomBackdrop,
                        onClearCustomBackdrop = onClearCustomBackdrop,
                        onToggleAiSmartSceneFit = onToggleAiSmartSceneFit,
                        onBackdropBlurChange = onBackdropBlurChange,
                        onReplaceBackground = onReplaceBackground,
                        onSkipToPolish = onSkipToPolish,
                        onAutoFixSubjectLightFree = onAutoFixSubjectLightFree,
                        onProFixSubjectLight = onProFixSubjectLight,
                        onUpdateSubjectFix = onUpdateSubjectFix,
                        onResetSubjectFix = onResetSubjectFix,
                        onUpdatePlacement = onUpdatePlacement,
                        onReanalyzePlacement = onReanalyzePlacement,
                        onRetrySuggestions = onRetrySuggestions,
                        onSelectSuggestion = onSelectSuggestion,
                        onCustomPolishPromptChange = onCustomPolishPromptChange,
                        onApplyAiPolish = onApplyAiPolish,
                        onApplyAiRegen = onApplyAiRegen,
                        onDismissAiRegenNotice = onDismissAiRegenNotice,
                        onAdjustmentsChange = onAdjustmentsChange,
                        onResetAdjustments = onResetAdjustments,
                        onScanPhotoForText = onScanPhotoForText,
                        onToggleTextRegion = onToggleTextRegion,
                        onSetTextBrushActive = onSetTextBrushActive,
                        onUpdateBrushSize = onUpdateBrushSize,
                        onClearTextMarks = onClearTextMarks,
                        onRemoveTextFree = onRemoveTextFree,
                        onRemoveTextPro = onRemoveTextPro,
                        onUndoTextCleanup = onUndoTextCleanup,
                        onExportToGallery = onExportToGallery,
                        onOpenInGallery = onOpenInGallery,
                        onStartNewPhoto = onStartNewPhoto
                    )
                }
            }
        } else {
            // Portrait phone layout: Photo Canvas always remains visible above bottom menu & lower-half Free ad container
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .navigationBarsPadding()
                    .animateContentSize(spring(stiffness = Spring.StiffnessMediumLow))
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    InteractivePhotoCanvas(
                        originalBitmap = originalBitmap,
                        activeBitmap = activeBitmap,
                        hasReplacedBackground = uiState.hasReplacedBackground,
                        hasSubjectLightFix = !uiState.subjectFix.isDefault,
                        adjustments = uiState.adjustments,
                        isBusy = isCanvasBusy,
                        busyMessage = busyMessage,
                        showTextOverlays = showTextOverlays,
                        detectedTextRegions = uiState.detectedTextRegions,
                        brushStrokes = uiState.brushStrokes,
                        isTextBrushActive = uiState.isTextBrushActive && showTextOverlays,
                        brushSizeRatio = uiState.brushSizeRatio,
                        onToggleTextRegion = onToggleTextRegion,
                        onAddBrushStroke = onAddBrushStroke
                    )
                }

                WorkspaceBottomControls(
                    uiState = uiState,
                    activeEnvTab = activeEnvTab,
                    onEnvTabClick = { tab -> activeEnvTab = if (activeEnvTab == tab) null else tab },
                    onToggleEnvMenu = {
                        activeEnvTab = if (activeEnvTab == null) EnvironmentToolTab.SCENES else null
                    },
                    onCollapseEnvTab = { activeEnvTab = null },
                    activePolishTab = activePolishTab,
                    onPolishTabClick = { tab -> activePolishTab = if (activePolishTab == tab) null else tab },
                    onTogglePolishMenu = {
                        activePolishTab = if (activePolishTab == null) {
                            if (uiState.placementPlan.isWaterScene && uiState.cachedCutoutBitmap != null) {
                                PolishToolTab.PLACEMENT
                            } else {
                                PolishToolTab.AI_LOOKS
                            }
                        } else {
                            null
                        }
                    },
                    onCollapsePolishTab = { activePolishTab = null },
                    maxTrayHeight = 205,
                    onSelectStage = onSelectStage,
                    onSelectPlan = onSelectPlan,
                    onUnlockPro = onUnlockPro,
                    onSelectExportResolution = onSelectExportResolution,
                    onUnlock4KWithProPlan = onUnlock4KWithProPlan,
                    onSwitchToFreeAndApply = onSwitchToFreeAndApply,
                    onSelectPreset = onSelectPreset,
                    onSceneTitleChange = onSceneTitleChange,
                    onEnvironmentPromptChange = onEnvironmentPromptChange,
                    onPickCustomBackdrop = onPickCustomBackdrop,
                    onClearCustomBackdrop = onClearCustomBackdrop,
                    onToggleAiSmartSceneFit = onToggleAiSmartSceneFit,
                    onBackdropBlurChange = onBackdropBlurChange,
                    onReplaceBackground = onReplaceBackground,
                    onSkipToPolish = onSkipToPolish,
                    onAutoFixSubjectLightFree = onAutoFixSubjectLightFree,
                    onProFixSubjectLight = onProFixSubjectLight,
                    onUpdateSubjectFix = onUpdateSubjectFix,
                    onResetSubjectFix = onResetSubjectFix,
                    onUpdatePlacement = onUpdatePlacement,
                    onReanalyzePlacement = onReanalyzePlacement,
                    onRetrySuggestions = onRetrySuggestions,
                    onSelectSuggestion = onSelectSuggestion,
                    onCustomPolishPromptChange = onCustomPolishPromptChange,
                    onApplyAiPolish = onApplyAiPolish,
                    onApplyAiRegen = onApplyAiRegen,
                    onDismissAiRegenNotice = onDismissAiRegenNotice,
                    onAdjustmentsChange = onAdjustmentsChange,
                    onResetAdjustments = onResetAdjustments,
                    onScanPhotoForText = onScanPhotoForText,
                    onToggleTextRegion = onToggleTextRegion,
                    onSetTextBrushActive = onSetTextBrushActive,
                    onUpdateBrushSize = onUpdateBrushSize,
                    onClearTextMarks = onClearTextMarks,
                    onRemoveTextFree = onRemoveTextFree,
                    onRemoveTextPro = onRemoveTextPro,
                    onUndoTextCleanup = onUndoTextCleanup,
                    onExportToGallery = onExportToGallery,
                    onOpenInGallery = onOpenInGallery,
                    onStartNewPhoto = onStartNewPhoto,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }
    }
}

@Composable
private fun WorkspaceBottomControls(
    uiState: StudioUiState,
    activeEnvTab: EnvironmentToolTab?,
    onEnvTabClick: (EnvironmentToolTab) -> Unit,
    onToggleEnvMenu: () -> Unit,
    onCollapseEnvTab: () -> Unit,
    activePolishTab: PolishToolTab?,
    onPolishTabClick: (PolishToolTab) -> Unit,
    onTogglePolishMenu: () -> Unit,
    onCollapsePolishTab: () -> Unit,
    maxTrayHeight: Int,
    onSelectStage: (StudioStage) -> Unit,
    onSelectPlan: (StudioPlan) -> Unit,
    onUnlockPro: () -> Unit,
    onSelectExportResolution: (ExportResolution) -> Unit,
    onUnlock4KWithProPlan: () -> Unit,
    onSwitchToFreeAndApply: () -> Unit,
    onSelectPreset: (EnvironmentPreset) -> Unit,
    onSceneTitleChange: (String) -> Unit,
    onEnvironmentPromptChange: (String) -> Unit,
    onPickCustomBackdrop: () -> Unit,
    onClearCustomBackdrop: () -> Unit,
    onToggleAiSmartSceneFit: (Boolean) -> Unit,
    onBackdropBlurChange: (Float) -> Unit,
    onReplaceBackground: () -> Unit,
    onSkipToPolish: () -> Unit,
    onAutoFixSubjectLightFree: () -> Unit,
    onProFixSubjectLight: () -> Unit,
    onUpdateSubjectFix: ((SubjectFixAdjustments) -> SubjectFixAdjustments) -> Unit,
    onResetSubjectFix: () -> Unit,
    onUpdatePlacement: ((ScenePlacementPlan) -> ScenePlacementPlan) -> Unit,
    onReanalyzePlacement: () -> Unit,
    onRetrySuggestions: () -> Unit,
    onSelectSuggestion: (PolishSuggestion) -> Unit,
    onCustomPolishPromptChange: (String) -> Unit,
    onApplyAiPolish: () -> Unit,
    onApplyAiRegen: (AiRegenMode) -> Unit,
    onDismissAiRegenNotice: () -> Unit,
    onAdjustmentsChange: ((PolishAdjustments) -> PolishAdjustments) -> Unit,
    onResetAdjustments: () -> Unit,
    onScanPhotoForText: () -> Unit,
    onToggleTextRegion: (String) -> Unit,
    onSetTextBrushActive: (Boolean) -> Unit,
    onUpdateBrushSize: (Float) -> Unit,
    onClearTextMarks: () -> Unit,
    onRemoveTextFree: () -> Unit,
    onRemoveTextPro: () -> Unit,
    onUndoTextCleanup: () -> Unit,
    onExportToGallery: () -> Unit,
    onOpenInGallery: () -> Unit,
    onStartNewPhoto: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isFreePlan = uiState.selectedPlan == StudioPlan.FREE_ON_DEVICE
    val showFreeAds = !uiState.isProOrAdminUnlocked

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        when (uiState.stage) {
            StudioStage.UPLOAD -> Unit

            StudioStage.ENVIRONMENT -> {
                if (uiState.backdropError != null) {
                    StudioErrorBanner(
                        message = uiState.backdropError,
                        onRetry = if (uiState.isQuotaBlocked) null else onReplaceBackground
                    )
                    if (uiState.isQuotaBlocked) {
                        Button(
                            onClick = onSwitchToFreeAndApply,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.tertiary,
                                contentColor = MaterialTheme.colorScheme.onTertiary
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(44.dp)
                                .testTag("switch_to_free_button")
                        ) {
                            Icon(Icons.Rounded.Bolt, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Switch to Free Studio & Apply")
                        }
                    }
                }

                // Smooth expandable tool drawer opening from bottom menu
                AnimatedVisibility(
                    visible = activeEnvTab != null,
                    enter = expandVertically(spring(stiffness = Spring.StiffnessMediumLow)) + fadeIn(),
                    exit = shrinkVertically(spring(stiffness = Spring.StiffnessMedium)) + fadeOut()
                ) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = maxTrayHeight.dp)
                                .verticalScroll(rememberScrollState())
                                .padding(12.dp)
                        ) {
                            Column {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = when (activeEnvTab) {
                                            EnvironmentToolTab.SCENES -> stringResource(R.string.prompt_environment_question)
                                            EnvironmentToolTab.FIX_LIGHT -> "Fix Photo Light & Clarity"
                                            EnvironmentToolTab.CLEAN_TEXT -> "Remove Text & Watermarks"
                                            EnvironmentToolTab.FIT_BLUR -> "Smart Fit & Blur"
                                            EnvironmentToolTab.ENGINE -> "Plan Engine"
                                            null -> ""
                                        },
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    IconButton(
                                        onClick = onCollapseEnvTab,
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.KeyboardArrowDown,
                                            contentDescription = "Collapse menu",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                AnimatedContent(
                                    targetState = activeEnvTab,
                                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                                    label = "env_tray"
                                ) { tab ->
                                    when (tab) {
                                        EnvironmentToolTab.SCENES -> EnvironmentSceneTray(
                                            uiState = uiState,
                                            onSelectPreset = onSelectPreset,
                                            onSceneTitleChange = onSceneTitleChange,
                                            onPromptChange = onEnvironmentPromptChange,
                                            onClearCustomBackdrop = onClearCustomBackdrop
                                        )
                                        EnvironmentToolTab.FIX_LIGHT -> SubjectLightFixTray(
                                            uiState = uiState,
                                            onAutoFixFree = onAutoFixSubjectLightFree,
                                            onProFixLight = onProFixSubjectLight,
                                            onUpdateSubjectFix = onUpdateSubjectFix,
                                            onResetSubjectFix = onResetSubjectFix
                                        )
                                        EnvironmentToolTab.CLEAN_TEXT -> TextWatermarkCleanTray(
                                            uiState = uiState,
                                            onScanText = onScanPhotoForText,
                                            onToggleTextRegion = onToggleTextRegion,
                                            onToggleBrush = onSetTextBrushActive,
                                            onBrushSizeChange = onUpdateBrushSize,
                                            onClearMarks = onClearTextMarks,
                                            onRemoveFree = onRemoveTextFree,
                                            onRemovePro = onRemoveTextPro,
                                            onUndoClean = onUndoTextCleanup
                                        )
                                        EnvironmentToolTab.FIT_BLUR -> EnvironmentFitAndBlurTray(
                                            uiState = uiState,
                                            onToggleAiSmartSceneFit = onToggleAiSmartSceneFit,
                                            onBackdropBlurChange = onBackdropBlurChange
                                        )
                                        EnvironmentToolTab.ENGINE -> StudioPlanSelectorCard(
                                            selectedPlan = uiState.selectedPlan,
                                            onSelectPlan = onSelectPlan
                                        )
                                        null -> Unit
                                    }
                                }
                            }
                        }
                    }
                }

                // Dedicated lower-half Ad stage for Free plan (hidden on Pro & Unlimited Admin)
                if (showFreeAds) {
                    FreeVersionAdSlot(
                        expanded = activeEnvTab == null,
                        onUpgradeToProClick = onUnlockPro
                    )
                }

                // Bottom Menu Bar
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            DockActionPill(
                                icon = if (activeEnvTab != null) Icons.Rounded.Close else Icons.Rounded.Menu,
                                label = "Menu",
                                isActive = activeEnvTab != null,
                                accent = MaterialTheme.colorScheme.primary,
                                onClick = onToggleEnvMenu,
                                modifier = Modifier.testTag("bottom_menu_toggle")
                            )
                            DockActionPill(
                                icon = Icons.Rounded.Landscape,
                                label = "Scene",
                                isActive = activeEnvTab == EnvironmentToolTab.SCENES,
                                onClick = { onEnvTabClick(EnvironmentToolTab.SCENES) },
                                modifier = Modifier.testTag("env_scene_tab_button")
                            )
                            DockActionPill(
                                icon = Icons.Rounded.BrightnessMedium,
                                label = "Fix Light",
                                isActive = activeEnvTab == EnvironmentToolTab.FIX_LIGHT,
                                accent = MaterialTheme.colorScheme.secondary,
                                badgeDot = !uiState.subjectFix.isDefault,
                                onClick = { onEnvTabClick(EnvironmentToolTab.FIX_LIGHT) },
                                modifier = Modifier.testTag("fix_light_tab_button")
                            )
                            DockActionPill(
                                icon = Icons.Rounded.CleaningServices,
                                label = "Erase",
                                isActive = activeEnvTab == EnvironmentToolTab.CLEAN_TEXT,
                                accent = MaterialTheme.colorScheme.tertiary,
                                badgeDot = uiState.detectedTextRegions.isNotEmpty() || uiState.brushStrokes.isNotEmpty() || uiState.hasCleanedOriginal,
                                onClick = { onEnvTabClick(EnvironmentToolTab.CLEAN_TEXT) },
                                modifier = Modifier.testTag("clean_text_tab_button")
                            )
                            DockActionPill(
                                icon = Icons.Rounded.AddPhotoAlternate,
                                label = "Phone",
                                isActive = uiState.customBackdropBitmap != null,
                                accent = MaterialTheme.colorScheme.tertiary,
                                badgeDot = uiState.customBackdropBitmap != null,
                                onClick = onPickCustomBackdrop,
                                modifier = Modifier.testTag("pick_custom_backdrop_button")
                            )
                            DockActionPill(
                                icon = Icons.Rounded.Water,
                                label = "Fit",
                                isActive = activeEnvTab == EnvironmentToolTab.FIT_BLUR,
                                accent = MaterialTheme.colorScheme.tertiary,
                                badgeDot = uiState.useAiSmartSceneFit,
                                onClick = { onEnvTabClick(EnvironmentToolTab.FIT_BLUR) }
                            )
                            DockActionPill(
                                icon = Icons.Rounded.Bolt,
                                label = if (isFreePlan) "Free" else "Pro",
                                isActive = activeEnvTab == EnvironmentToolTab.ENGINE,
                                accent = if (isFreePlan) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary,
                                onClick = { onEnvTabClick(EnvironmentToolTab.ENGINE) }
                            )
                            TextButton(
                                onClick = onSkipToPolish,
                                enabled = !uiState.isGeneratingBackdrop,
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                modifier = Modifier.testTag("skip_to_polish_button")
                            ) {
                                Text(
                                    text = "Skip",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                            }
                        }

                        Button(
                            onClick = onReplaceBackground,
                            enabled = !uiState.isGeneratingBackdrop &&
                                (isFreePlan ||
                                    uiState.environmentPrompt.isNotBlank() ||
                                    uiState.selectedSceneTitle.isNotBlank() ||
                                    uiState.customBackdropBitmap != null),
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isFreePlan) {
                                    MaterialTheme.colorScheme.tertiary
                                } else {
                                    MaterialTheme.colorScheme.primary
                                },
                                contentColor = if (isFreePlan) {
                                    MaterialTheme.colorScheme.onTertiary
                                } else {
                                    MaterialTheme.colorScheme.onPrimary
                                }
                            ),
                            modifier = Modifier
                                .height(46.dp)
                                .testTag("replace_background_button")
                        ) {
                            if (uiState.isGeneratingBackdrop) {
                                CircularProgressIndicator(
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(16.dp)
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    modifier = Modifier.size(17.dp)
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text("Apply", style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }
            }

            StudioStage.POLISH -> {
                if (uiState.exportError != null) {
                    StudioErrorBanner(
                        message = uiState.exportError,
                        onRetry = onExportToGallery
                    )
                }

                AnimatedVisibility(
                    visible = activePolishTab != null,
                    enter = expandVertically(spring(stiffness = Spring.StiffnessMediumLow)) + fadeIn(),
                    exit = shrinkVertically(spring(stiffness = Spring.StiffnessMedium)) + fadeOut()
                ) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = maxTrayHeight.dp)
                                .verticalScroll(rememberScrollState())
                                .padding(12.dp)
                        ) {
                            Column {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = when (activePolishTab) {
                                            PolishToolTab.PLACEMENT -> "Placement & Water Blend"
                                            PolishToolTab.FIX_LIGHT -> "Fix Photo Light & Scene Overlay"
                                            PolishToolTab.AI_LOOKS -> "AI Finish Looks"
                                            PolishToolTab.TUNE -> "Manual Filters"
                                            PolishToolTab.SIZE -> "Export Size"
                                            null -> ""
                                        },
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.secondary
                                    )
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        TextButton(
                                            onClick = { onSelectStage(StudioStage.ENVIRONMENT) },
                                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                            modifier = Modifier.testTag("change_environment_button")
                                        ) {
                                            Text(
                                                text = "Scene",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        IconButton(
                                            onClick = onCollapsePolishTab,
                                            modifier = Modifier.size(28.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.KeyboardArrowDown,
                                                contentDescription = "Collapse menu",
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                AnimatedContent(
                                    targetState = activePolishTab,
                                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                                    label = "polish_tray"
                                ) { tab ->
                                    when (tab) {
                                        PolishToolTab.PLACEMENT -> {
                                            if (uiState.cachedCutoutBitmap != null && uiState.cachedBackdropBitmap != null) {
                                                PlacementAdjustmentTray(
                                                    placement = uiState.placementPlan,
                                                    backdropBlur = uiState.backdropBlur,
                                                    isBusy = uiState.isGeneratingBackdrop,
                                                    onUpdatePlacement = onUpdatePlacement,
                                                    onBackdropBlurChange = onBackdropBlurChange,
                                                    onReanalyzePlacement = onReanalyzePlacement
                                                )
                                            }
                                        }
                                        PolishToolTab.FIX_LIGHT -> SubjectLightFixTray(
                                            uiState = uiState,
                                            onAutoFixFree = onAutoFixSubjectLightFree,
                                            onProFixLight = onProFixSubjectLight,
                                            onUpdateSubjectFix = onUpdateSubjectFix,
                                            onResetSubjectFix = onResetSubjectFix
                                        )
                                        PolishToolTab.AI_LOOKS -> AiPolishLooksTray(
                                            uiState = uiState,
                                            onRetrySuggestions = onRetrySuggestions,
                                            onSelectSuggestion = onSelectSuggestion,
                                            onCustomPolishPromptChange = onCustomPolishPromptChange,
                                            onApplyAiPolish = onApplyAiPolish,
                                            onApplyAiRegen = onApplyAiRegen,
                                            onUnlockPro = onUnlockPro,
                                            onDismissAiRegenNotice = onDismissAiRegenNotice
                                        )
                                        PolishToolTab.TUNE -> FilterSlidersTray(
                                            adjustments = uiState.adjustments,
                                            onAdjustmentsChange = onAdjustmentsChange,
                                            onResetAdjustments = onResetAdjustments
                                        )
                                        PolishToolTab.SIZE -> ExportResolutionTray(
                                            selectedPlan = uiState.selectedPlan,
                                            selectedResolution = uiState.exportResolution,
                                            resolutionNotice = uiState.resolutionNotice,
                                            onSelectResolution = onSelectExportResolution,
                                            onUnlock4KWithProPlan = onUnlock4KWithProPlan,
                                            isProUnlocked = uiState.isProOrAdminUnlocked
                                        )
                                        null -> Unit
                                    }
                                }
                            }
                        }
                    }
                }

                if (showFreeAds) {
                    FreeVersionAdSlot(
                        expanded = activePolishTab == null,
                        onUpgradeToProClick = onUnlockPro
                    )
                }

                // Bottom Menu Bar (Polish & Export)
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            DockActionPill(
                                icon = if (activePolishTab != null) Icons.Rounded.Close else Icons.Rounded.Menu,
                                label = "Menu",
                                isActive = activePolishTab != null,
                                accent = MaterialTheme.colorScheme.primary,
                                onClick = onTogglePolishMenu,
                                modifier = Modifier.testTag("bottom_polish_menu_toggle")
                            )
                            if (uiState.cachedCutoutBitmap != null && uiState.cachedBackdropBitmap != null) {
                                DockActionPill(
                                    icon = if (uiState.placementPlan.isWaterScene) {
                                        Icons.Rounded.Water
                                    } else {
                                        Icons.Rounded.Layers
                                    },
                                    label = if (uiState.placementPlan.isWaterScene) "Water" else "Fit",
                                    isActive = activePolishTab == PolishToolTab.PLACEMENT,
                                    accent = if (uiState.placementPlan.isWaterScene) {
                                        MaterialTheme.colorScheme.tertiary
                                    } else {
                                        MaterialTheme.colorScheme.primary
                                    },
                                    badgeDot = uiState.placementPlan.isWaterScene,
                                    onClick = { onPolishTabClick(PolishToolTab.PLACEMENT) }
                                )
                            }
                            DockActionPill(
                                icon = Icons.Rounded.BrightnessMedium,
                                label = "Fix Light",
                                isActive = activePolishTab == PolishToolTab.FIX_LIGHT,
                                accent = MaterialTheme.colorScheme.secondary,
                                badgeDot = !uiState.subjectFix.isDefault,
                                onClick = { onPolishTabClick(PolishToolTab.FIX_LIGHT) }
                            )
                            DockActionPill(
                                icon = Icons.Rounded.AutoAwesome,
                                label = "Looks",
                                isActive = activePolishTab == PolishToolTab.AI_LOOKS,
                                accent = MaterialTheme.colorScheme.secondary,
                                onClick = { onPolishTabClick(PolishToolTab.AI_LOOKS) }
                            )
                            DockActionPill(
                                icon = Icons.Rounded.Tune,
                                label = "Tune",
                                isActive = activePolishTab == PolishToolTab.TUNE,
                                onClick = { onPolishTabClick(PolishToolTab.TUNE) }
                            )
                            DockActionPill(
                                icon = Icons.Rounded.HighQuality,
                                label = uiState.exportResolution.label,
                                isActive = activePolishTab == PolishToolTab.SIZE,
                                accent = if (uiState.exportResolution == ExportResolution.UHD_4K) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.tertiary
                                },
                                onClick = { onPolishTabClick(PolishToolTab.SIZE) }
                            )
                        }

                        Button(
                            onClick = onExportToGallery,
                            enabled = !uiState.isExporting && !uiState.isApplyingAiPolish && !uiState.isGeneratingBackdrop,
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            modifier = Modifier
                                .height(46.dp)
                                .testTag("export_gallery_button")
                        ) {
                            if (uiState.isExporting) {
                                CircularProgressIndicator(
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(16.dp)
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.Download,
                                    contentDescription = null,
                                    modifier = Modifier.size(17.dp)
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = "${stringResource(R.string.action_export_gallery)} ${uiState.exportResolution.label}",
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        }
                    }
                }
            }

            StudioStage.EXPORTED -> {
                val exportResult = uiState.exportResult
                if (exportResult != null) {
                    ExportedSuccessPanel(
                        exportResult = exportResult,
                        onOpenInGallery = onOpenInGallery,
                        onContinueEditing = { onSelectStage(StudioStage.POLISH) },
                        onStartNewPhoto = onStartNewPhoto
                    )
                }
                if (showFreeAds) {
                    FreeVersionAdSlot(
                        expanded = false,
                        onUpgradeToProClick = onUnlockPro
                    )
                }
            }
        }
    }
}
