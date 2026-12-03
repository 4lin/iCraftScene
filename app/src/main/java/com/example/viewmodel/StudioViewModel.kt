package com.example.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.StudioAiRepository
import com.example.model.AccountPlanTier
import com.example.model.AdminPreviewOverride
import com.example.model.AiRegenMode
import com.example.model.BackdropPromptSpec
import com.example.model.BrushStroke
import com.example.model.DefaultEnvironmentPresets
import com.example.model.EnvironmentPreset
import com.example.model.ExportResolution
import com.example.model.PolishAdjustments
import com.example.model.PolishSuggestion
import com.example.model.ScenePlacementPlan
import com.example.model.StudioPlan
import com.example.model.StudioStage
import com.example.model.StudioUiState
import com.example.model.SubjectFixAdjustments
import com.example.util.BitmapPipeline
import com.example.util.OnDeviceBackdropEngine
import com.example.util.OnDeviceWatermarkRemover
import com.google.firebase.ai.type.QuotaExceededException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val TAG = "StudioViewModel"

class StudioViewModel @JvmOverloads constructor(
    application: Application,
    private val aiRepository: StudioAiRepository = StudioAiRepository()
) : AndroidViewModel(application) {

    private val _uiState = MutableStateFlow(StudioUiState())
    val uiState: StateFlow<StudioUiState> = _uiState.asStateFlow()

    private var activeBackdropJob: Job? = null
    private var activeRecompositeJob: Job? = null
    private var activeSuggestionsJob: Job? = null
    private var activePolishJob: Job? = null
    private var activeTextCleanJob: Job? = null
    private var activePromptPrepJob: Job? = null
    private var activeSubjectFixJob: Job? = null
    private var activeRegenJob: Job? = null

    fun onPhotoSelected(uri: Uri) {
        activeBackdropJob?.cancel()
        activeRecompositeJob?.cancel()
        activeSuggestionsJob?.cancel()
        activePolishJob?.cancel()
        activeTextCleanJob?.cancel()
        activePromptPrepJob?.cancel()
        activeSubjectFixJob?.cancel()

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoadingPhoto = true,
                    backdropError = null,
                    isQuotaBlocked = false
                )
            }
            try {
                val decoded = withContext(Dispatchers.IO) {
                    BitmapPipeline.decodeBitmapFromUri(getApplication(), uri, maxDimension = 2048)
                }
                val current = _uiState.value
                val currentPlan = current.selectedPlan
                val keepAiFit = current.useAiSmartSceneFit
                val keepUnlimited = current.hasUnlimitedAccess
                val keepIsAdmin = current.isAdminUser
                val keepResolution = current.exportResolution.let { res ->
                    if (res.requiresPaid && !keepUnlimited && currentPlan != StudioPlan.PRO_CLOUD_AI) {
                        ExportResolution.UHD_2K
                    } else {
                        res
                    }
                }
                _uiState.value = StudioUiState(
                    stage = StudioStage.ENVIRONMENT,
                    selectedPlan = currentPlan,
                    hasUnlimitedAccess = keepUnlimited,
                    isAdminUser = keepIsAdmin,
                    exportResolution = keepResolution,
                    useAiSmartSceneFit = keepAiFit,
                    rawUploadedBitmap = decoded,
                    originalBitmap = decoded,
                    isLoadingPhoto = false
                )
                preparePromptInBackground(DefaultEnvironmentPresets.first().label)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to load selected photo", e)
                _uiState.update {
                    it.copy(
                        isLoadingPhoto = false,
                        backdropError = e.localizedMessage
                            ?: "Could not load the selected photo. Please try another image."
                    )
                }
            }
        }
    }

    fun syncAccountEntitlement(
        isAdminAccount: Boolean,
        accountPlanTier: AccountPlanTier,
        adminPreviewOverride: AdminPreviewOverride
    ) {
        _uiState.update { state ->
            if (isAdminAccount) {
                when (adminPreviewOverride) {
                    AdminPreviewOverride.UNLIMITED_ADMIN -> state.copy(
                        isAdminUser = true,
                        hasUnlimitedAccess = true,
                        selectedPlan = StudioPlan.PRO_CLOUD_AI,
                        aiRegenNotice = null,
                        resolutionNotice = null
                    )
                    AdminPreviewOverride.PRO_MODE -> state.copy(
                        isAdminUser = true,
                        hasUnlimitedAccess = false,
                        selectedPlan = StudioPlan.PRO_CLOUD_AI,
                        aiRegenNotice = null,
                        resolutionNotice = null
                    )
                    AdminPreviewOverride.FREE_LOCKED_PREVIEW -> state.copy(
                        isAdminUser = true,
                        hasUnlimitedAccess = false,
                        selectedPlan = StudioPlan.FREE_ON_DEVICE,
                        exportResolution = if (state.exportResolution.requiresPaid) ExportResolution.UHD_2K else state.exportResolution
                    )
                }
            } else {
                val targetPlan = when (accountPlanTier) {
                    AccountPlanTier.PRO, AccountPlanTier.ADMIN_UNLIMITED -> StudioPlan.PRO_CLOUD_AI
                    AccountPlanTier.FREE -> StudioPlan.FREE_ON_DEVICE
                }
                state.copy(
                    isAdminUser = false,
                    hasUnlimitedAccess = false,
                    selectedPlan = targetPlan,
                    exportResolution = if (targetPlan == StudioPlan.FREE_ON_DEVICE && state.exportResolution.requiresPaid) {
                        ExportResolution.UHD_2K
                    } else {
                        state.exportResolution
                    }
                )
            }
        }
    }

    fun selectPlan(plan: StudioPlan) {
        _uiState.update { state ->
            val adjustedResolution = if (!state.hasUnlimitedAccess &&
                plan == StudioPlan.FREE_ON_DEVICE &&
                state.exportResolution.requiresPaid
            ) {
                ExportResolution.UHD_2K
            } else {
                state.exportResolution
            }
            state.copy(
                selectedPlan = plan,
                exportResolution = adjustedResolution,
                resolutionNotice = null,
                aiRegenNotice = null,
                backdropError = null,
                isQuotaBlocked = false,
                polishError = null
            )
        }
    }

    fun selectExportResolution(resolution: ExportResolution) {
        val current = _uiState.value
        if (resolution.requiresPaid && !current.isProOrAdminUnlocked) {
            _uiState.update {
                it.copy(
                    resolutionNotice = "4K (3840px) export unlocks on Pro Paid Plan."
                )
            }
            return
        }
        _uiState.update {
            it.copy(
                exportResolution = resolution,
                resolutionNotice = null,
                exportResult = null
            )
        }
    }

    fun unlock4KWithProPlan() {
        _uiState.update {
            it.copy(
                selectedPlan = StudioPlan.PRO_CLOUD_AI,
                exportResolution = ExportResolution.UHD_4K,
                resolutionNotice = null,
                aiRegenNotice = null,
                backdropError = null,
                isQuotaBlocked = false,
                polishError = null
            )
        }
    }

    fun unlockProFeatures() {
        _uiState.update {
            it.copy(
                selectedPlan = StudioPlan.PRO_CLOUD_AI,
                aiRegenNotice = null,
                resolutionNotice = null,
                backdropError = null,
                isQuotaBlocked = false,
                polishError = null
            )
        }
    }

    fun switchToFreeAndApply() {
        _uiState.update { state ->
            state.copy(
                selectedPlan = StudioPlan.FREE_ON_DEVICE,
                exportResolution = if (state.exportResolution.requiresPaid) ExportResolution.UHD_2K else state.exportResolution,
                resolutionNotice = null,
                backdropError = null,
                isQuotaBlocked = false,
                polishError = null
            )
        }
        generateNewBackdrop()
    }

    fun onCustomBackdropSelected(uri: Uri) {
        viewModelScope.launch {
            try {
                val backdrop = withContext(Dispatchers.IO) {
                    BitmapPipeline.decodeBitmapFromUri(getApplication(), uri, maxDimension = 2048)
                }
                _uiState.update {
                    it.copy(
                        customBackdropBitmap = backdrop,
                        customBackdropName = "Device Photo (${backdrop.width}×${backdrop.height})",
                        selectedPresetId = null,
                        selectedSceneTitle = "Device Photo",
                        activeBackdropSpec = null,
                        cachedBackdropBitmap = null,
                        backdropError = null
                    )
                }
                reapplySubjectFixIfActive()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to load custom backdrop photo", e)
                _uiState.update {
                    it.copy(
                        backdropError = e.localizedMessage
                            ?: "Could not load the selected backdrop image."
                    )
                }
            }
        }
    }

    fun clearCustomBackdrop() {
        val defaultPreset = DefaultEnvironmentPresets.first()
        _uiState.update {
            it.copy(
                customBackdropBitmap = null,
                customBackdropName = null,
                selectedPresetId = defaultPreset.id,
                selectedSceneTitle = defaultPreset.label,
                environmentPrompt = defaultPreset.promptDescription,
                activeBackdropSpec = null,
                cachedBackdropBitmap = null,
                backdropError = null
            )
        }
        preparePromptInBackground(defaultPreset.label)
        reapplySubjectFixIfActive()
    }

    fun toggleAiSmartSceneFit(enabled: Boolean) {
        _uiState.update {
            it.copy(useAiSmartSceneFit = enabled)
        }
    }

    fun updateBackdropBlur(blur: Float) {
        val clamped = blur.coerceIn(0f, 0.85f)
        val current = _uiState.value
        _uiState.update {
            it.copy(
                backdropBlur = clamped,
                aiPolishedBitmap = if (it.cachedCutoutBitmap != null) null else it.aiPolishedBitmap,
                exportResult = null
            )
        }
        val cutout = current.cachedCutoutBitmap
        val backdrop = current.cachedBackdropBitmap
        if (current.stage == StudioStage.POLISH && cutout != null && backdrop != null) {
            recompositeCachedScene(cutout, backdrop, current.placementPlan, clamped, current.subjectFix)
        }
    }

    fun selectEnvironmentPreset(preset: EnvironmentPreset) {
        _uiState.update {
            it.copy(
                selectedPresetId = preset.id,
                selectedSceneTitle = preset.label,
                customBackdropBitmap = null,
                customBackdropName = null,
                cachedBackdropBitmap = null,
                environmentPrompt = preset.promptDescription,
                activeBackdropSpec = BackdropPromptSpec(
                    title = preset.label,
                    prompt = preset.promptDescription,
                    isWaterScene = preset.isWaterDefault,
                    topColorHex = preset.topColorHex,
                    midColorHex = preset.midColorHex,
                    bottomColorHex = preset.bottomColorHex,
                    glowColorHex = preset.glowColorHex
                ),
                backdropError = null,
                isQuotaBlocked = false
            )
        }
        preparePromptInBackground(preset.label)
    }

    fun updateSceneTitle(title: String) {
        val matchedPreset = DefaultEnvironmentPresets.firstOrNull {
            it.label.equals(title.trim(), ignoreCase = true)
        }
        _uiState.update {
            it.copy(
                selectedSceneTitle = title,
                selectedPresetId = matchedPreset?.id,
                customBackdropBitmap = null,
                customBackdropName = null,
                cachedBackdropBitmap = null,
                environmentPrompt = matchedPreset?.promptDescription ?: title,
                backdropError = null,
                isQuotaBlocked = false
            )
        }
        if (title.trim().length >= 3) {
            preparePromptInBackground(title.trim(), debounceMs = 420L)
        }
    }

    fun updateEnvironmentPrompt(prompt: String) {
        _uiState.update {
            it.copy(
                environmentPrompt = prompt,
                selectedPresetId = DefaultEnvironmentPresets
                    .firstOrNull { preset -> preset.promptDescription == prompt }
                    ?.id,
                backdropError = null,
                isQuotaBlocked = false
            )
        }
    }

    private fun preparePromptInBackground(title: String, debounceMs: Long = 80L) {
        activePromptPrepJob?.cancel()
        activePromptPrepJob = viewModelScope.launch {
            if (debounceMs > 0L) delay(debounceMs)
            _uiState.update { it.copy(isPreparingPrompt = true) }
            try {
                val spec = withContext(Dispatchers.Default) {
                    aiRepository.prepareBackdropPrompt(title)
                }
                _uiState.update { state ->
                    if (state.selectedSceneTitle.trim().equals(title.trim(), ignoreCase = true)) {
                        state.copy(
                            activeBackdropSpec = spec,
                            environmentPrompt = spec.prompt,
                            isPreparingPrompt = false
                        )
                    } else {
                        state.copy(isPreparingPrompt = false)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Background prompt preparation skipped/offline for \"$title\"", e)
                _uiState.update { it.copy(isPreparingPrompt = false) }
            }
        }
    }

    fun autoFixSubjectLightFree() {
        val current = _uiState.value
        val source = current.rawUploadedBitmap ?: current.originalBitmap ?: return
        val backdrop = current.customBackdropBitmap ?: current.cachedBackdropBitmap
        val sceneTitle = current.selectedSceneTitle.ifBlank { current.environmentPrompt }

        activeSubjectFixJob?.cancel()
        activeSubjectFixJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isFixingSubjectLight = true,
                    subjectFixError = null
                )
            }
            try {
                val (recommendedFix, fixedOriginal) = withContext(Dispatchers.Default) {
                    val analysis = aiRepository.analyzeSubjectLightAndClarity(
                        subjectBitmap = source,
                        backdropBitmap = backdrop,
                        sceneTitle = sceneTitle
                    )
                    val fixed = BitmapPipeline.applySubjectFixToBitmap(source, analysis, backdrop)
                    analysis to fixed
                }

                val cutout = current.cachedCutoutBitmap
                val cachedBg = current.cachedBackdropBitmap
                val recomposited = if (cutout != null && cachedBg != null && current.hasReplacedBackground) {
                    withContext(Dispatchers.Default) {
                        val fixedCutout = BitmapPipeline.applySubjectFixToBitmap(cutout, recommendedFix, cachedBg)
                        OnDeviceBackdropEngine.compositeWithPlacement(
                            cutoutBitmap = fixedCutout,
                            backdropSource = cachedBg,
                            placement = current.placementPlan,
                            backdropBlur = current.backdropBlur
                        ).also {
                            if (fixedCutout !== cutout) fixedCutout.recycle()
                        }
                    }
                } else {
                    null
                }

                _uiState.update { state ->
                    state.copy(
                        subjectFix = recommendedFix,
                        originalBitmap = fixedOriginal,
                        environmentResultBitmap = recomposited ?: state.environmentResultBitmap,
                        aiPolishedBitmap = if (recomposited != null) null else state.aiPolishedBitmap,
                        isFixingSubjectLight = false,
                        subjectFixError = null,
                        exportResult = null
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI subject light fix failed", e)
                _uiState.update {
                    it.copy(
                        isFixingSubjectLight = false,
                        subjectFixError = "Auto-fix unavailable offline. Adjust sliders below to fix light & clarity."
                    )
                }
            }
        }
    }

    fun proFixSubjectLight() {
        val current = _uiState.value
        if (!current.isProOrAdminUnlocked) {
            _uiState.update {
                it.copy(
                    aiRegenNotice = "Pro Relight is locked on Free Studio. Switch to Pro Mode or Unlimited Admin to unlock."
                )
            }
            return
        }
        val source = current.originalBitmap ?: current.rawUploadedBitmap ?: return
        val backdrop = current.customBackdropBitmap ?: current.cachedBackdropBitmap
        val sceneTitle = current.selectedSceneTitle.ifBlank { current.environmentPrompt }

        activeSubjectFixJob?.cancel()
        activeSubjectFixJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isFixingSubjectLight = true,
                    subjectFixError = null
                )
            }
            try {
                val restored = withContext(Dispatchers.Default) {
                    aiRepository.fixPhotoLightAndClarityPro(
                        sourceBitmap = source,
                        backdropBitmap = backdrop,
                        sceneTitle = sceneTitle
                    )
                }
                _uiState.update {
                    it.copy(
                        rawUploadedBitmap = restored,
                        originalBitmap = restored,
                        subjectFix = SubjectFixAdjustments(
                            aiDiagnosticNote = "Pro AI cleared glare, balanced shadows & matched scene lighting."
                        ),
                        cachedCutoutBitmap = null,
                        environmentResultBitmap = null,
                        aiPolishedBitmap = null,
                        isFixingSubjectLight = false,
                        subjectFixError = null,
                        exportResult = null
                    )
                }
            } catch (e: QuotaExceededException) {
                Log.e(TAG, "Pro light fix quota exceeded", e)
                _uiState.update {
                    it.copy(
                        isFixingSubjectLight = false,
                        subjectFixError = "Pro relight requires Blaze quota. Use AI Auto-Fix (Free) or sliders below!"
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Pro subject light fix failed", e)
                _uiState.update {
                    it.copy(
                        isFixingSubjectLight = false,
                        subjectFixError = e.localizedMessage ?: "Pro light fix failed."
                    )
                }
            }
        }
    }

    fun updateSubjectFix(transform: (SubjectFixAdjustments) -> SubjectFixAdjustments) {
        val current = _uiState.value
        val updatedFix = transform(current.subjectFix)
        _uiState.update {
            it.copy(
                subjectFix = updatedFix,
                subjectFixError = null,
                exportResult = null
            )
        }
        applySubjectFixDebounced(updatedFix)
    }

    fun resetSubjectFix() {
        activeSubjectFixJob?.cancel()
        val current = _uiState.value
        val raw = current.rawUploadedBitmap ?: return
        val resetFix = SubjectFixAdjustments()
        _uiState.update {
            it.copy(
                subjectFix = resetFix,
                originalBitmap = raw,
                subjectFixError = null,
                aiPolishedBitmap = null,
                exportResult = null
            )
        }
        val cutout = current.cachedCutoutBitmap
        val backdrop = current.cachedBackdropBitmap
        if (cutout != null && backdrop != null && current.hasReplacedBackground) {
            recompositeCachedScene(cutout, backdrop, current.placementPlan, current.backdropBlur, resetFix)
        }
    }

    private fun reapplySubjectFixIfActive() {
        val fix = _uiState.value.subjectFix
        if (!fix.isDefault) {
            applySubjectFixDebounced(fix)
        }
    }

    private fun applySubjectFixDebounced(fix: SubjectFixAdjustments) {
        activeSubjectFixJob?.cancel()
        activeSubjectFixJob = viewModelScope.launch {
            delay(75L)
            val current = _uiState.value
            val raw = current.rawUploadedBitmap ?: return@launch
            val backdrop = current.customBackdropBitmap ?: current.cachedBackdropBitmap
            val fixedOriginal = withContext(Dispatchers.Default) {
                BitmapPipeline.applySubjectFixToBitmap(raw, fix, backdrop)
            }
            val cutout = current.cachedCutoutBitmap
            val cachedBg = current.cachedBackdropBitmap
            val recomposited = if (cutout != null && cachedBg != null && current.hasReplacedBackground) {
                withContext(Dispatchers.Default) {
                    val fixedCutout = BitmapPipeline.applySubjectFixToBitmap(cutout, fix, cachedBg)
                    OnDeviceBackdropEngine.compositeWithPlacement(
                        cutoutBitmap = fixedCutout,
                        backdropSource = cachedBg,
                        placement = current.placementPlan,
                        backdropBlur = current.backdropBlur
                    ).also {
                        if (fixedCutout !== cutout) fixedCutout.recycle()
                    }
                }
            } else {
                null
            }

            _uiState.update { state ->
                state.copy(
                    originalBitmap = fixedOriginal,
                    environmentResultBitmap = recomposited ?: state.environmentResultBitmap,
                    aiPolishedBitmap = if (recomposited != null) null else state.aiPolishedBitmap
                )
            }
        }
    }

    fun skipToPolish() {
        if (_uiState.value.originalBitmap == null) return
        _uiState.update {
            it.copy(
                stage = StudioStage.POLISH,
                backdropError = null,
                isQuotaBlocked = false
            )
        }
        if (_uiState.value.polishSuggestions.isEmpty()) {
            fetchPolishSuggestions()
        }
    }

    fun generateNewBackdrop() {
        val current = _uiState.value
        val source = current.originalBitmap ?: return
        val rawForSegmentation = current.rawUploadedBitmap ?: source

        if (current.selectedPlan == StudioPlan.PRO_CLOUD_AI &&
            current.environmentPrompt.isBlank() &&
            current.selectedSceneTitle.isBlank() &&
            current.customBackdropBitmap == null
        ) {
            _uiState.update {
                it.copy(backdropError = "Pick a scene title, type one, or choose a photo from your phone.")
            }
            return
        }

        if (current.selectedPlan == StudioPlan.FREE_ON_DEVICE &&
            current.customBackdropBitmap == null &&
            current.selectedPresetId == null &&
            current.selectedSceneTitle.isBlank()
        ) {
            _uiState.update {
                it.copy(backdropError = "Select a scene title or choose a photo from your device.")
            }
            return
        }

        activeBackdropJob?.cancel()
        activeRecompositeJob?.cancel()
        activeSuggestionsJob?.cancel()
        activePolishJob?.cancel()

        activeBackdropJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isGeneratingBackdrop = true,
                    backdropError = null,
                    isQuotaBlocked = false,
                    exportResult = null,
                    exportError = null
                )
            }
            try {
                when (current.selectedPlan) {
                    StudioPlan.FREE_ON_DEVICE -> {
                        val preset = DefaultEnvironmentPresets.firstOrNull {
                            it.id == current.selectedPresetId
                        }
                        val preparedSpec = if (current.customBackdropBitmap == null &&
                            current.activeBackdropSpec == null &&
                            current.selectedSceneTitle.isNotBlank()
                        ) {
                            try {
                                withContext(Dispatchers.Default) {
                                    aiRepository.prepareBackdropPrompt(current.selectedSceneTitle)
                                }
                            } catch (e: CancellationException) {
                                throw e
                            } catch (_: Exception) {
                                null
                            }
                        } else {
                            current.activeBackdropSpec
                        }

                        val (cutout, backdropSource, plan, composited) = withContext(Dispatchers.Default) {
                            val extractedCutout = current.cachedCutoutBitmap
                                ?: OnDeviceBackdropEngine.extractSubjectCutout(getApplication(), rawForSegmentation)
                            val preparedBackdrop = OnDeviceBackdropEngine.prepareBackdropSource(
                                context = getApplication(),
                                targetWidth = source.width,
                                targetHeight = source.height,
                                preset = preset,
                                backdropSpec = preparedSpec,
                                customBackdrop = current.customBackdropBitmap
                            )
                            val analyzedPlan = if (current.useAiSmartSceneFit) {
                                try {
                                    aiRepository.analyzeScenePlacement(source, preparedBackdrop)
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (e: Exception) {
                                    Log.w(TAG, "AI scene placement unavailable; using default framing", e)
                                    val fallbackWater = preparedSpec?.isWaterScene ?: preset?.isWaterDefault ?: false
                                    ScenePlacementPlan(
                                        isWaterScene = fallbackWater,
                                        waterBlendRatio = if (fallbackWater) 0.22f else 0f,
                                        sceneExplanation = "Balanced framing applied (AI scene fit offline)."
                                    )
                                }
                            } else {
                                ScenePlacementPlan(
                                    sceneExplanation = "Standard centered framing (AI Smart Scene Fit off)."
                                )
                            }
                            val adjustedCutout = BitmapPipeline.applySubjectFixToBitmap(
                                source = extractedCutout,
                                fix = current.subjectFix,
                                backdropBitmap = preparedBackdrop
                            )
                            val rendered = OnDeviceBackdropEngine.compositeWithPlacement(
                                cutoutBitmap = adjustedCutout,
                                backdropSource = preparedBackdrop,
                                placement = analyzedPlan,
                                backdropBlur = current.backdropBlur
                            )
                            if (adjustedCutout !== extractedCutout) {
                                adjustedCutout.recycle()
                            }
                            Quad(extractedCutout, preparedBackdrop, analyzedPlan, rendered)
                        }
                        _uiState.update {
                            it.copy(
                                stage = StudioStage.POLISH,
                                activeBackdropSpec = preparedSpec ?: it.activeBackdropSpec,
                                environmentPrompt = preparedSpec?.prompt ?: it.environmentPrompt,
                                cachedCutoutBitmap = cutout,
                                cachedBackdropBitmap = backdropSource,
                                placementPlan = plan,
                                environmentResultBitmap = composited,
                                aiPolishedBitmap = null,
                                isGeneratingBackdrop = false,
                                backdropError = null,
                                isQuotaBlocked = false,
                                adjustments = PolishAdjustments(),
                                selectedSuggestionId = null,
                                polishSuggestions = emptyList(),
                                sceneSummary = null,
                                polishError = null
                            )
                        }
                    }

                    StudioPlan.PRO_CLOUD_AI -> {
                        val effectivePrompt = current.environmentPrompt.ifBlank {
                            current.selectedSceneTitle
                        }.trim()
                        val composited = withContext(Dispatchers.Default) {
                            aiRepository.replaceBackground(
                                sourceBitmap = source,
                                environmentDescription = effectivePrompt,
                                customBackdrop = current.customBackdropBitmap
                            )
                        }
                        _uiState.update {
                            it.copy(
                                stage = StudioStage.POLISH,
                                cachedCutoutBitmap = null,
                                cachedBackdropBitmap = null,
                                placementPlan = ScenePlacementPlan(),
                                environmentResultBitmap = composited,
                                aiPolishedBitmap = null,
                                isGeneratingBackdrop = false,
                                backdropError = null,
                                isQuotaBlocked = false,
                                adjustments = PolishAdjustments(),
                                selectedSuggestionId = null,
                                polishSuggestions = emptyList(),
                                sceneSummary = null,
                                polishError = null
                            )
                        }
                    }
                }
                fetchPolishSuggestions()
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Background replacement timed out", e)
                _uiState.update {
                    it.copy(
                        isGeneratingBackdrop = false,
                        backdropError = "Background replacement timed out. Please try again."
                    )
                }
            } catch (e: QuotaExceededException) {
                Log.e(TAG, "Quota exceeded during background replacement", e)
                _uiState.update {
                    it.copy(
                        isGeneratingBackdrop = false,
                        isQuotaBlocked = true,
                        backdropError = "Pro Cloud AI requires the Firebase Blaze plan (or higher quota). Switch to Free Studio below to replace the background on-device at no cost."
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Background replacement failed", e)
                _uiState.update {
                    it.copy(
                        isGeneratingBackdrop = false,
                        backdropError = e.localizedMessage ?: "Failed to replace background."
                    )
                }
            }
        }
    }

    fun updatePlacementPlan(transform: (ScenePlacementPlan) -> ScenePlacementPlan) {
        val current = _uiState.value
        val cutout = current.cachedCutoutBitmap ?: return
        val backdrop = current.cachedBackdropBitmap ?: return
        val updatedPlan = transform(current.placementPlan)
        _uiState.update {
            it.copy(
                placementPlan = updatedPlan,
                aiPolishedBitmap = null,
                exportResult = null
            )
        }
        recompositeCachedScene(cutout, backdrop, updatedPlan, current.backdropBlur, current.subjectFix)
    }

    fun reanalyzeScenePlacement() {
        val current = _uiState.value
        val source = current.originalBitmap ?: return
        val cutout = current.cachedCutoutBitmap ?: return
        val backdrop = current.cachedBackdropBitmap ?: return

        activeBackdropJob?.cancel()
        activeRecompositeJob?.cancel()
        activeBackdropJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isGeneratingBackdrop = true,
                    backdropError = null,
                    suggestionsError = null
                )
            }
            try {
                val (plan, composited) = withContext(Dispatchers.Default) {
                    val analyzed = aiRepository.analyzeScenePlacement(source, backdrop)
                    val fixedCutout = BitmapPipeline.applySubjectFixToBitmap(cutout, current.subjectFix, backdrop)
                    val rendered = OnDeviceBackdropEngine.compositeWithPlacement(
                        cutoutBitmap = fixedCutout,
                        backdropSource = backdrop,
                        placement = analyzed,
                        backdropBlur = _uiState.value.backdropBlur
                    )
                    if (fixedCutout !== cutout) fixedCutout.recycle()
                    analyzed to rendered
                }
                _uiState.update {
                    it.copy(
                        isGeneratingBackdrop = false,
                        placementPlan = plan,
                        environmentResultBitmap = composited,
                        aiPolishedBitmap = null,
                        exportResult = null
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Re-analyze placement failed", e)
                _uiState.update {
                    it.copy(
                        isGeneratingBackdrop = false,
                        suggestionsError = e.localizedMessage ?: "Could not re-fit scene with AI."
                    )
                }
            }
        }
    }

    private fun recompositeCachedScene(
        cutout: Bitmap,
        backdrop: Bitmap,
        plan: ScenePlacementPlan,
        blur: Float,
        subjectFix: SubjectFixAdjustments
    ) {
        activeRecompositeJob?.cancel()
        activeRecompositeJob = viewModelScope.launch {
            delay(16L)
            val composited = withContext(Dispatchers.Default) {
                val fixedCutout = BitmapPipeline.applySubjectFixToBitmap(cutout, subjectFix, backdrop)
                OnDeviceBackdropEngine.compositeWithPlacement(
                    cutoutBitmap = fixedCutout,
                    backdropSource = backdrop,
                    placement = plan,
                    backdropBlur = blur
                ).also {
                    if (fixedCutout !== cutout) fixedCutout.recycle()
                }
            }
            _uiState.update {
                it.copy(environmentResultBitmap = composited)
            }
        }
    }

    fun fetchPolishSuggestions() {
        val current = _uiState.value
        val targetBitmap = current.environmentResultBitmap ?: current.originalBitmap ?: return
        val envDescription = buildString {
            append(
                when {
                    current.customBackdropBitmap != null -> "Custom user-selected gallery backdrop"
                    current.environmentPrompt.isNotBlank() -> current.environmentPrompt
                    current.selectedSceneTitle.isNotBlank() -> current.selectedSceneTitle
                    else -> "Studio lighting portrait"
                }
            )
            if (current.cachedCutoutBitmap != null) {
                append(". Scene grounding: ")
                append(current.placementPlan.sceneExplanation)
            }
        }

        activeSuggestionsJob?.cancel()
        activeSuggestionsJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoadingSuggestions = true,
                    suggestionsError = null
                )
            }
            try {
                val analysis = withContext(Dispatchers.Default) {
                    aiRepository.generatePolishSuggestions(targetBitmap, envDescription)
                }
                _uiState.update {
                    it.copy(
                        isLoadingSuggestions = false,
                        sceneSummary = analysis.sceneSummary,
                        polishSuggestions = analysis.suggestions,
                        suggestionsError = null
                    )
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Lighting suggestions timed out", e)
                _uiState.update {
                    it.copy(
                        isLoadingSuggestions = false,
                        suggestionsError = "Lighting analysis timed out. You can retry or tune sliders manually."
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to generate polish suggestions", e)
                _uiState.update {
                    it.copy(
                        isLoadingSuggestions = false,
                        suggestionsError = e.localizedMessage ?: "Could not load AI lighting suggestions."
                    )
                }
            }
        }
    }

    fun applyPolishSuggestion(suggestion: PolishSuggestion) {
        _uiState.update {
            it.copy(
                selectedSuggestionId = suggestion.id,
                adjustments = suggestion.adjustments,
                customPolishPrompt = suggestion.aiFinishPrompt,
                polishError = null,
                exportResult = null
            )
        }
    }

    fun updateCustomPolishPrompt(prompt: String) {
        _uiState.update {
            it.copy(customPolishPrompt = prompt, polishError = null)
        }
    }

    fun updateAdjustments(transform: (PolishAdjustments) -> PolishAdjustments) {
        _uiState.update {
            it.copy(
                adjustments = transform(it.adjustments),
                exportResult = null
            )
        }
    }

    fun resetAdjustments() {
        _uiState.update {
            it.copy(
                adjustments = PolishAdjustments(),
                selectedSuggestionId = null,
                aiPolishedBitmap = null,
                polishError = null,
                exportResult = null
            )
        }
    }

    fun applyAiGenerativePolish() {
        val current = _uiState.value
        val base = current.environmentResultBitmap ?: current.originalBitmap ?: return
        val instruction = current.customPolishPrompt.trim()
        if (instruction.isBlank()) {
            _uiState.update {
                it.copy(polishError = "Choose a suggestion or describe the lighting/filter polish you want.")
            }
            return
        }

        activePolishJob?.cancel()
        activePolishJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isApplyingAiPolish = true,
                    polishError = null,
                    exportResult = null
                )
            }
            try {
                val polished = withContext(Dispatchers.Default) {
                    aiRepository.applyGenerativePolish(base, instruction)
                }
                _uiState.update {
                    it.copy(
                        aiPolishedBitmap = polished,
                        adjustments = PolishAdjustments(),
                        isApplyingAiPolish = false,
                        polishError = null
                    )
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI polish timed out", e)
                _uiState.update {
                    it.copy(
                        isApplyingAiPolish = false,
                        polishError = "AI polish pass timed out after 60s. Please retry."
                    )
                }
            } catch (e: QuotaExceededException) {
                Log.e(TAG, "Quota exceeded during AI polish", e)
                _uiState.update {
                    it.copy(
                        isApplyingAiPolish = false,
                        polishError = "Generative AI relighting requires the Firebase Blaze plan. You can still use all free AI suggestions and sliders below and export in 2K!"
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI polish failed", e)
                _uiState.update {
                    it.copy(
                        isApplyingAiPolish = false,
                        polishError = e.localizedMessage ?: "Failed to apply AI polish."
                    )
                }
            }
        }
    }

    fun navigateToStage(stage: StudioStage) {
        val current = _uiState.value
        val allowed = when (stage) {
            StudioStage.UPLOAD -> true
            StudioStage.ENVIRONMENT -> current.originalBitmap != null
            StudioStage.POLISH -> current.originalBitmap != null
            StudioStage.EXPORTED -> current.exportResult != null
        }
        if (allowed) {
            _uiState.update { it.copy(stage = stage) }
            if (stage == StudioStage.POLISH && current.polishSuggestions.isEmpty() && !current.isLoadingSuggestions) {
                fetchPolishSuggestions()
            }
        }
    }

    fun applyAiImageRegeneration(mode: AiRegenMode) {
        val current = _uiState.value
        if (!current.isProOrAdminUnlocked) {
            _uiState.update {
                it.copy(
                    aiRegenNotice = "${mode.title} is locked on Free Studio. Unlock Pro Mode (or Admin Unlimited) to rescue shadows, over-lit shots, or regenerate with AI."
                )
            }
            return
        }
        val base = current.activePreviewBitmap ?: return
        val backdrop = current.customBackdropBitmap ?: current.cachedBackdropBitmap
        val sceneTitle = current.selectedSceneTitle.ifBlank { current.environmentPrompt }

        activeRegenJob?.cancel()
        activeRegenJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isRegeneratingImage = true,
                    aiRegenNotice = null,
                    polishError = null,
                    exportResult = null
                )
            }
            try {
                val regenerated = withContext(Dispatchers.Default) {
                    aiRepository.regenerateImageQualityPro(
                        sourceBitmap = base,
                        mode = mode,
                        sceneTitle = sceneTitle,
                        backdropBitmap = backdrop
                    )
                }
                _uiState.update { state ->
                    if (state.hasReplacedBackground) {
                        state.copy(
                            aiPolishedBitmap = regenerated,
                            adjustments = PolishAdjustments(),
                            isRegeneratingImage = false,
                            aiRegenNotice = null,
                            polishError = null,
                            sceneSummary = "${mode.title} applied with Pro AI."
                        )
                    } else {
                        state.copy(
                            rawUploadedBitmap = regenerated,
                            originalBitmap = regenerated,
                            aiPolishedBitmap = null,
                            subjectFix = SubjectFixAdjustments(
                                aiDiagnosticNote = "${mode.title} completed with Pro AI."
                            ),
                            isRegeneratingImage = false,
                            aiRegenNotice = null,
                            polishError = null,
                            sceneSummary = "${mode.title} applied with Pro AI."
                        )
                    }
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI image regeneration timed out", e)
                _uiState.update {
                    it.copy(
                        isRegeneratingImage = false,
                        polishError = "AI regeneration timed out after 60s. Please retry."
                    )
                }
            } catch (e: QuotaExceededException) {
                Log.e(TAG, "Quota exceeded during AI regeneration", e)
                _uiState.update {
                    it.copy(
                        isRegeneratingImage = false,
                        polishError = "AI regeneration requires Blaze quota. Sliders and free lighting fix remain available."
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI image regeneration failed", e)
                _uiState.update {
                    it.copy(
                        isRegeneratingImage = false,
                        polishError = e.localizedMessage ?: "AI regeneration failed."
                    )
                }
            }
        }
    }

    fun dismissAiRegenNotice() {
        _uiState.update { it.copy(aiRegenNotice = null) }
    }

    fun exportFinalHighResToGallery(onExportSucceeded: () -> Unit = {}) {
        val current = _uiState.value
        val activeBitmap = current.activePreviewBitmap ?: return
        val adjustments = current.adjustments
        val targetMinLongEdge = if (current.exportResolution.requiresPaid &&
            !current.isProOrAdminUnlocked
        ) {
            ExportResolution.UHD_2K.minLongEdge
        } else {
            current.exportResolution.minLongEdge
        }

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isExporting = true,
                    exportError = null
                )
            }
            try {
                val result = withContext(Dispatchers.IO) {
                    val rendered = BitmapPipeline.renderHighResolutionBitmap(
                        source = activeBitmap,
                        adjustments = adjustments,
                        minLongEdge = targetMinLongEdge
                    )
                    try {
                        BitmapPipeline.saveHighResToGallery(getApplication(), rendered)
                    } finally {
                        if (rendered !== activeBitmap) {
                            rendered.recycle()
                        }
                    }
                }
                _uiState.update {
                    it.copy(
                        stage = StudioStage.EXPORTED,
                        isExporting = false,
                        exportResult = result,
                        exportError = null
                    )
                }
                onExportSucceeded()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "High-res export failed", e)
                _uiState.update {
                    it.copy(
                        isExporting = false,
                        exportError = e.localizedMessage ?: "Failed to export image to gallery."
                    )
                }
            }
        }
    }

    fun scanPhotoForText() {
        val source = _uiState.value.originalBitmap ?: return
        activeTextCleanJob?.cancel()
        activeTextCleanJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isDetectingText = true,
                    textRemovalError = null,
                    textRemovalMessage = null
                )
            }
            try {
                val regions = withContext(Dispatchers.Default) {
                    aiRepository.detectTextAndWatermarks(source)
                }
                val message = if (regions.isEmpty()) {
                    "No text found. Use Brush to mark any watermark."
                } else {
                    "Found ${regions.size} text area${if (regions.size == 1) "" else "s"} — tap Remove."
                }
                _uiState.update {
                    it.copy(
                        isDetectingText = false,
                        detectedTextRegions = regions,
                        textRemovalMessage = message,
                        textRemovalError = null
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Text scan failed", e)
                _uiState.update {
                    it.copy(
                        isDetectingText = false,
                        textRemovalError = "Auto-scan unavailable offline. Use Brush to paint over text."
                    )
                }
            }
        }
    }

    fun toggleTextRegion(regionId: String) {
        _uiState.update { state ->
            state.copy(
                detectedTextRegions = state.detectedTextRegions.map { region ->
                    if (region.id == regionId) region.copy(isSelected = !region.isSelected) else region
                },
                textRemovalError = null
            )
        }
    }

    fun setTextBrushActive(active: Boolean) {
        _uiState.update {
            it.copy(isTextBrushActive = active, textRemovalError = null)
        }
    }

    fun updateBrushSize(radius: Float) {
        _uiState.update {
            it.copy(brushSizeRatio = radius.coerceIn(0.012f, 0.06f))
        }
    }

    fun addBrushStroke(stroke: BrushStroke) {
        if (stroke.points.isEmpty()) return
        _uiState.update {
            it.copy(
                brushStrokes = it.brushStrokes + stroke,
                textRemovalError = null
            )
        }
    }

    fun clearTextMarks() {
        _uiState.update {
            it.copy(
                detectedTextRegions = emptyList(),
                brushStrokes = emptyList(),
                textRemovalMessage = null,
                textRemovalError = null
            )
        }
    }

    fun removeMarkedTextFree() {
        val current = _uiState.value
        val rawSource = current.rawUploadedBitmap ?: current.originalBitmap ?: return
        val selectedBoxes = current.detectedTextRegions.filter { it.isSelected }
        if (selectedBoxes.isEmpty() && current.brushStrokes.isEmpty()) {
            _uiState.update {
                it.copy(textRemovalError = "Tap Scan Text or paint over watermark with Brush first.")
            }
            return
        }

        activeTextCleanJob?.cancel()
        activeTextCleanJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isRemovingText = true,
                    textRemovalError = null,
                    textRemovalMessage = null
                )
            }
            try {
                val (cleanedRaw, cleanedDisplay) = withContext(Dispatchers.Default) {
                    val cleaned = OnDeviceWatermarkRemover.removeWatermarks(
                        source = rawSource,
                        regions = selectedBoxes,
                        brushStrokes = current.brushStrokes
                    )
                    val fixed = BitmapPipeline.applySubjectFixToBitmap(
                        source = cleaned,
                        fix = current.subjectFix,
                        backdropBitmap = current.customBackdropBitmap ?: current.cachedBackdropBitmap
                    )
                    cleaned to fixed
                }
                val backup = current.uncleanedOriginalBitmap ?: rawSource
                _uiState.update {
                    it.copy(
                        rawUploadedBitmap = cleanedRaw,
                        originalBitmap = cleanedDisplay,
                        uncleanedOriginalBitmap = backup,
                        cachedCutoutBitmap = null,
                        environmentResultBitmap = null,
                        aiPolishedBitmap = null,
                        detectedTextRegions = emptyList(),
                        brushStrokes = emptyList(),
                        isTextBrushActive = false,
                        isRemovingText = false,
                        textRemovalMessage = "Text removed! Tap Undo anytime.",
                        textRemovalError = null,
                        exportResult = null
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Free text removal failed", e)
                _uiState.update {
                    it.copy(
                        isRemovingText = false,
                        textRemovalError = e.localizedMessage ?: "Failed to remove marked text."
                    )
                }
            }
        }
    }

    fun removeMarkedTextPro() {
        val current = _uiState.value
        val rawSource = current.rawUploadedBitmap ?: current.originalBitmap ?: return
        activeTextCleanJob?.cancel()
        activeTextCleanJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isRemovingText = true,
                    textRemovalError = null,
                    textRemovalMessage = null
                )
            }
            try {
                val (cleanedRaw, cleanedDisplay) = withContext(Dispatchers.Default) {
                    val cleaned = aiRepository.removeTextAndWatermarksPro(rawSource, current.detectedTextRegions)
                    val fixed = BitmapPipeline.applySubjectFixToBitmap(
                        source = cleaned,
                        fix = current.subjectFix,
                        backdropBitmap = current.customBackdropBitmap ?: current.cachedBackdropBitmap
                    )
                    cleaned to fixed
                }
                val backup = current.uncleanedOriginalBitmap ?: rawSource
                _uiState.update {
                    it.copy(
                        rawUploadedBitmap = cleanedRaw,
                        originalBitmap = cleanedDisplay,
                        uncleanedOriginalBitmap = backup,
                        cachedCutoutBitmap = null,
                        environmentResultBitmap = null,
                        aiPolishedBitmap = null,
                        detectedTextRegions = emptyList(),
                        brushStrokes = emptyList(),
                        isTextBrushActive = false,
                        isRemovingText = false,
                        textRemovalMessage = "Watermark cleaned with Pro AI.",
                        textRemovalError = null,
                        exportResult = null
                    )
                }
            } catch (e: QuotaExceededException) {
                Log.e(TAG, "Quota exceeded during Pro text cleanup", e)
                _uiState.update {
                    it.copy(
                        isRemovingText = false,
                        textRemovalError = "Pro AI clean requires Blaze quota. Use Scan + Remove (Free)!"
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Pro text removal failed", e)
                _uiState.update {
                    it.copy(
                        isRemovingText = false,
                        textRemovalError = e.localizedMessage ?: "Pro cleanup failed."
                    )
                }
            }
        }
    }

    fun undoTextCleanup() {
        val current = _uiState.value
        val backup = current.uncleanedOriginalBitmap ?: return
        viewModelScope.launch {
            val restoredDisplay = withContext(Dispatchers.Default) {
                BitmapPipeline.applySubjectFixToBitmap(
                    source = backup,
                    fix = current.subjectFix,
                    backdropBitmap = current.customBackdropBitmap ?: current.cachedBackdropBitmap
                )
            }
            _uiState.update {
                it.copy(
                    rawUploadedBitmap = backup,
                    originalBitmap = restoredDisplay,
                    uncleanedOriginalBitmap = null,
                    cachedCutoutBitmap = null,
                    environmentResultBitmap = null,
                    aiPolishedBitmap = null,
                    detectedTextRegions = emptyList(),
                    brushStrokes = emptyList(),
                    textRemovalMessage = "Original photo restored.",
                    textRemovalError = null,
                    exportResult = null
                )
            }
        }
    }

    fun startOver() {
        activeBackdropJob?.cancel()
        activeRecompositeJob?.cancel()
        activeSuggestionsJob?.cancel()
        activePolishJob?.cancel()
        activeTextCleanJob?.cancel()
        activePromptPrepJob?.cancel()
        activeSubjectFixJob?.cancel()
        activeRegenJob?.cancel()
        val current = _uiState.value
        val currentPlan = current.selectedPlan
        val keepAiFit = current.useAiSmartSceneFit
        val keepUnlimited = current.hasUnlimitedAccess
        val keepIsAdmin = current.isAdminUser
        val keepResolution = current.exportResolution.let { res ->
            if (res.requiresPaid && !keepUnlimited && currentPlan != StudioPlan.PRO_CLOUD_AI) {
                ExportResolution.UHD_2K
            } else {
                res
            }
        }
        _uiState.value = StudioUiState(
            selectedPlan = currentPlan,
            hasUnlimitedAccess = keepUnlimited,
            isAdminUser = keepIsAdmin,
            exportResolution = keepResolution,
            useAiSmartSceneFit = keepAiFit
        )
    }

    private data class Quad<A, B, C, D>(
        val first: A,
        val second: B,
        val third: C,
        val fourth: D
    )
}
