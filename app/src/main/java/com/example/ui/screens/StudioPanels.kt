package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.BrightnessMedium
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Draw
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Water
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.WbTwilight
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.AiRegenMode
import com.example.model.DefaultEnvironmentPresets
import com.example.model.EnvironmentPreset
import com.example.model.ExportResolution
import com.example.model.ExportResult
import com.example.model.PolishAdjustments
import com.example.model.PolishSuggestion
import com.example.model.ScenePlacementPlan
import com.example.model.StudioPlan
import com.example.model.StudioUiState
import com.example.model.SubjectFixAdjustments
import com.example.ui.components.StudioErrorBanner
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun StudioPlanSelectorCard(
    selectedPlan: StudioPlan,
    onSelectPlan: (StudioPlan) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        StudioPlan.entries.forEach { plan ->
            val isSelected = selectedPlan == plan
            val accent = if (plan == StudioPlan.FREE_ON_DEVICE) {
                MaterialTheme.colorScheme.tertiary
            } else {
                MaterialTheme.colorScheme.primary
            }
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (isSelected) {
                    accent.copy(alpha = 0.14f)
                } else {
                    MaterialTheme.colorScheme.surface
                },
                border = BorderStroke(
                    width = if (isSelected) 1.5.dp else 1.dp,
                    color = if (isSelected) accent else MaterialTheme.colorScheme.outlineVariant
                ),
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { onSelectPlan(plan) }
                    .testTag("plan_${plan.name.lowercase()}")
            ) {
                Column(modifier = Modifier.padding(11.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = if (plan == StudioPlan.FREE_ON_DEVICE) {
                                Icons.Rounded.Bolt
                            } else {
                                Icons.Rounded.Cloud
                            },
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = plan.badge,
                            style = MaterialTheme.typography.labelSmall,
                            color = accent
                        )
                    }
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = plan.title,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = plan.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
fun DockActionPill(
    icon: ImageVector,
    label: String,
    isActive: Boolean,
    accent: Color = MaterialTheme.colorScheme.primary,
    badgeDot: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (isActive) accent.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(
            width = if (isActive) 1.5.dp else 1.dp,
            color = if (isActive) accent else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = if (isActive) accent else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(18.dp)
                )
                if (badgeDot) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .size(6.dp)
                            .clip(RoundedCornerShape(50))
                            .background(MaterialTheme.colorScheme.tertiary)
                    )
                }
            }
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (isActive) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun EnvironmentSceneTray(
    uiState: StudioUiState,
    onSelectPreset: (EnvironmentPreset) -> Unit,
    onSceneTitleChange: (String) -> Unit,
    onPromptChange: (String) -> Unit,
    onClearCustomBackdrop: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (uiState.customBackdropName != null) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.tertiaryContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = uiState.customBackdropName,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = onClearCustomBackdrop,
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Clear custom backdrop",
                            tint = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }

        // Pure text-title scene chips (no example thumbnail images)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            DefaultEnvironmentPresets.forEach { preset ->
                val selected = uiState.selectedPresetId == preset.id && uiState.customBackdropBitmap == null
                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (selected) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    },
                    border = BorderStroke(
                        width = if (selected) 1.5.dp else 1.dp,
                        color = if (selected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.outlineVariant
                        }
                    ),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(50))
                        .clickable(enabled = !uiState.isGeneratingBackdrop) {
                            onSelectPreset(preset)
                        }
                        .testTag("preset_${preset.id}")
                ) {
                    Text(
                        text = preset.label,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (selected) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)
                    )
                }
            }
        }

        OutlinedTextField(
            value = uiState.selectedSceneTitle,
            onValueChange = onSceneTitleChange,
            enabled = !uiState.isGeneratingBackdrop,
            placeholder = { Text(stringResource(R.string.prompt_environment_hint)) },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("scene_title_input")
        )

        if (uiState.customBackdropBitmap == null) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (uiState.isPreparingPrompt) {
                        CircularProgressIndicator(
                            color = MaterialTheme.colorScheme.secondary,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(13.dp)
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                    Text(
                        text = if (uiState.isPreparingPrompt) {
                            "AI building prompt for \"${uiState.selectedSceneTitle}\"…"
                        } else {
                            "AI Prompt: ${uiState.environmentPrompt}"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        if (uiState.selectedPlan == StudioPlan.PRO_CLOUD_AI && uiState.customBackdropBitmap == null) {
            OutlinedTextField(
                value = uiState.environmentPrompt,
                onValueChange = onPromptChange,
                enabled = !uiState.isGeneratingBackdrop,
                label = { Text("Edit AI Scene Prompt") },
                singleLine = false,
                minLines = 1,
                maxLines = 2,
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MaterialTheme.colorScheme.secondary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("environment_prompt_input")
            )
        }
    }
}

@Composable
fun SubjectLightFixTray(
    uiState: StudioUiState,
    onAutoFixFree: () -> Unit,
    onProFixLight: () -> Unit,
    onUpdateSubjectFix: ((SubjectFixAdjustments) -> SubjectFixAdjustments) -> Unit,
    onResetSubjectFix: () -> Unit,
    modifier: Modifier = Modifier
) {
    val fix = uiState.subjectFix
    val isBusy = uiState.isFixingSubjectLight || uiState.isGeneratingBackdrop

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Button(
                onClick = onAutoFixFree,
                enabled = !isBusy,
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.tertiary,
                    contentColor = MaterialTheme.colorScheme.onTertiary
                ),
                modifier = Modifier
                    .height(38.dp)
                    .testTag("ai_fix_subject_button")
            ) {
                if (uiState.isFixingSubjectLight) {
                    CircularProgressIndicator(
                        color = MaterialTheme.colorScheme.onTertiary,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Fixing…", style = MaterialTheme.typography.labelMedium)
                } else {
                    Icon(
                        imageVector = Icons.Rounded.BrightnessMedium,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text("AI Auto-Fix (Free)", style = MaterialTheme.typography.labelMedium)
                }
            }

            val isProUnlocked = uiState.isProOrAdminUnlocked
            OutlinedButton(
                onClick = onProFixLight,
                enabled = !isBusy,
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                border = BorderStroke(
                    1.dp,
                    if (isProUnlocked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                ),
                modifier = Modifier
                    .height(38.dp)
                    .testTag("pro_fix_subject_button")
            ) {
                Icon(
                    imageVector = if (isProUnlocked) Icons.Rounded.AutoFixHigh else Icons.Rounded.Lock,
                    contentDescription = if (isProUnlocked) "Pro Relight unlocked" else "Pro Relight locked",
                    tint = if (isProUnlocked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = if (isProUnlocked) "Pro Relight" else "Pro Relight • PRO",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (isProUnlocked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (!fix.isDefault) {
                TextButton(
                    onClick = onResetSubjectFix,
                    enabled = !isBusy,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                    modifier = Modifier
                        .height(38.dp)
                        .testTag("reset_subject_fix_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.RestartAlt,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                    Text("Reset", style = MaterialTheme.typography.labelSmall)
                }
            }
        }

        if (uiState.subjectFixError != null) {
            StudioErrorBanner(message = uiState.subjectFixError)
        } else if (uiState.aiRegenNotice != null) {
            Text(
                text = uiState.aiRegenNotice,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        } else if (fix.aiDiagnosticNote != null) {
            Text(
                text = fix.aiDiagnosticNote,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.tertiary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        } else {
            Text(
                text = "Fix harsh light, dark shadows, haze or add a backdrop color overlay.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        StudioCompactSliderRow(
            label = "Light Balance",
            value = fix.brightness,
            valueRange = -0.35f..0.35f,
            formattedValue = String.format(Locale.US, "%+.0f%%", fix.brightness * 100f),
            accent = MaterialTheme.colorScheme.primary,
            onValueChange = { v -> onUpdateSubjectFix { it.copy(brightness = v) } }
        )
        StudioCompactSliderRow(
            label = "Tame Glare",
            value = fix.highlightRecovery,
            valueRange = 0f..0.65f,
            formattedValue = "${(fix.highlightRecovery * 100f).roundToInt()}%",
            accent = MaterialTheme.colorScheme.secondary,
            onValueChange = { v -> onUpdateSubjectFix { it.copy(highlightRecovery = v) } }
        )
        StudioCompactSliderRow(
            label = "Lift Shadows",
            value = fix.shadowLift,
            valueRange = 0f..0.60f,
            formattedValue = "${(fix.shadowLift * 100f).roundToInt()}%",
            accent = MaterialTheme.colorScheme.tertiary,
            onValueChange = { v -> onUpdateSubjectFix { it.copy(shadowLift = v) } }
        )
        StudioCompactSliderRow(
            label = "Clear View / Clarity",
            value = fix.clarity,
            valueRange = -0.20f..0.65f,
            formattedValue = "${(fix.clarity * 100f).roundToInt()}%",
            accent = MaterialTheme.colorScheme.secondary,
            onValueChange = { v -> onUpdateSubjectFix { it.copy(clarity = v) } }
        )
        StudioCompactSliderRow(
            label = "Scene Overlay Fit",
            value = fix.sceneOverlayMatch,
            valueRange = 0f..0.45f,
            formattedValue = "${(fix.sceneOverlayMatch * 100f).roundToInt()}%",
            accent = MaterialTheme.colorScheme.tertiary,
            onValueChange = { v -> onUpdateSubjectFix { it.copy(sceneOverlayMatch = v) } }
        )
    }
}

@Composable
fun EnvironmentFitAndBlurTray(
    uiState: StudioUiState,
    onToggleAiSmartSceneFit: (Boolean) -> Unit,
    onBackdropBlurChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (uiState.selectedPlan == StudioPlan.FREE_ON_DEVICE) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (uiState.useAiSmartSceneFit) {
                    MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f)
                } else {
                    MaterialTheme.colorScheme.surfaceVariant
                },
                border = BorderStroke(
                    1.dp,
                    if (uiState.useAiSmartSceneFit) {
                        MaterialTheme.colorScheme.tertiary.copy(alpha = 0.55f)
                    } else {
                        MaterialTheme.colorScheme.outlineVariant
                    }
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Water,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.size(18.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "AI Smart Fit (Water & Ground)",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Auto-detects water/floors, crops, blends ripples & light.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Switch(
                        checked = uiState.useAiSmartSceneFit,
                        onCheckedChange = onToggleAiSmartSceneFit,
                        enabled = !uiState.isGeneratingBackdrop,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = MaterialTheme.colorScheme.onTertiary,
                            checkedTrackColor = MaterialTheme.colorScheme.tertiary
                        ),
                        modifier = Modifier.testTag("ai_smart_fit_switch")
                    )
                }
            }

            StudioCompactSliderRow(
                label = "Depth Blur",
                value = uiState.backdropBlur,
                valueRange = 0f..0.85f,
                formattedValue = "${(uiState.backdropBlur * 100f).roundToInt()}%",
                accent = MaterialTheme.colorScheme.tertiary,
                onValueChange = onBackdropBlurChange
            )
        } else {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Pro Paid Plan automatically handles lighting, water contact, and depth blur.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }
    }
}

@Composable
fun PlacementAdjustmentTray(
    placement: ScenePlacementPlan,
    backdropBlur: Float,
    isBusy: Boolean,
    onUpdatePlacement: ((ScenePlacementPlan) -> ScenePlacementPlan) -> Unit,
    onBackdropBlurChange: (Float) -> Unit,
    onReanalyzePlacement: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = if (placement.isWaterScene) {
        MaterialTheme.colorScheme.tertiary
    } else {
        MaterialTheme.colorScheme.primary
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("scene_placement_card"),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = if (placement.isWaterScene) Icons.Rounded.Water else Icons.Rounded.Layers,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = if (placement.isWaterScene) "WATER DETECTED" else "SCENE FIT",
                    style = MaterialTheme.typography.labelSmall,
                    color = accent
                )
                Text(
                    text = "• ${placement.sceneExplanation}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }
            TextButton(
                onClick = onReanalyzePlacement,
                enabled = !isBusy,
                modifier = Modifier.testTag("refit_ai_placement_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(3.dp))
                Text("Re-fit", style = MaterialTheme.typography.labelSmall)
            }
        }

        StudioCompactSliderRow(
            label = "Subject Scale",
            value = placement.subjectScale,
            valueRange = 0.45f..1.08f,
            formattedValue = "${(placement.subjectScale * 100f).roundToInt()}%",
            accent = accent,
            onValueChange = { v -> onUpdatePlacement { it.copy(subjectScale = v) } }
        )
        StudioCompactSliderRow(
            label = "Vertical Position",
            value = placement.subjectBottomY,
            valueRange = 0.60f..1.00f,
            formattedValue = "${(placement.subjectBottomY * 100f).roundToInt()}%",
            accent = accent,
            onValueChange = { v -> onUpdatePlacement { it.copy(subjectBottomY = v) } }
        )
        StudioCompactSliderRow(
            label = "Water Blend & Ripples",
            value = placement.waterBlendRatio,
            valueRange = 0f..0.38f,
            formattedValue = if (placement.waterBlendRatio <= 0.02f) {
                "Off"
            } else {
                "${(placement.waterBlendRatio * 100f).roundToInt()}%"
            },
            accent = MaterialTheme.colorScheme.tertiary,
            onValueChange = { v ->
                onUpdatePlacement {
                    it.copy(
                        waterBlendRatio = v,
                        isWaterScene = v > 0.02f
                    )
                }
            }
        )
        StudioCompactSliderRow(
            label = "Backdrop Zoom",
            value = placement.backdropZoom,
            valueRange = 1.0f..1.50f,
            formattedValue = String.format(Locale.US, "%.2fx", placement.backdropZoom),
            accent = accent,
            onValueChange = { v -> onUpdatePlacement { it.copy(backdropZoom = v) } }
        )
        StudioCompactSliderRow(
            label = "Depth Blur",
            value = backdropBlur,
            valueRange = 0f..0.85f,
            formattedValue = "${(backdropBlur * 100f).roundToInt()}%",
            accent = accent,
            onValueChange = onBackdropBlurChange
        )
    }
}

@Composable
fun AiPolishLooksTray(
    uiState: StudioUiState,
    onRetrySuggestions: () -> Unit,
    onSelectSuggestion: (PolishSuggestion) -> Unit,
    onCustomPolishPromptChange: (String) -> Unit,
    onApplyAiPolish: () -> Unit,
    onApplyAiRegen: (AiRegenMode) -> Unit,
    onUnlockPro: () -> Unit,
    onDismissAiRegenNotice: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isProUnlocked = uiState.isProOrAdminUnlocked
    val isBusy = uiState.isRegeneratingImage || uiState.isApplyingAiPolish || uiState.isGeneratingBackdrop

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // AI Shadow Rescue, Over-Lit Recovery & AI Image Regeneration (Locked on Free, Unlocked on Pro & Unlimited Admin)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "AI Image Rescue & Regenerate",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Surface(
                shape = RoundedCornerShape(50),
                color = when {
                    uiState.hasUnlimitedAccess -> MaterialTheme.colorScheme.secondaryContainer
                    isProUnlocked -> MaterialTheme.colorScheme.primaryContainer
                    else -> MaterialTheme.colorScheme.surfaceVariant
                },
                border = BorderStroke(
                    1.dp,
                    when {
                        uiState.hasUnlimitedAccess -> MaterialTheme.colorScheme.secondary
                        isProUnlocked -> MaterialTheme.colorScheme.primary
                        else -> MaterialTheme.colorScheme.outlineVariant
                    }
                )
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = if (isProUnlocked) Icons.Rounded.AutoAwesome else Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = when {
                            uiState.hasUnlimitedAccess -> MaterialTheme.colorScheme.secondary
                            isProUnlocked -> MaterialTheme.colorScheme.primary
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.size(12.dp)
                    )
                    Text(
                        text = when {
                            uiState.hasUnlimitedAccess -> "UNLIMITED"
                            isProUnlocked -> "PRO ACTIVE"
                            else -> "PRO LOCKED"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = when {
                            uiState.hasUnlimitedAccess -> MaterialTheme.colorScheme.onSecondaryContainer
                            isProUnlocked -> MaterialTheme.colorScheme.onPrimaryContainer
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AiRegenMode.entries.forEach { mode ->
                val modeIcon = when (mode) {
                    AiRegenMode.SHADOW_RESCUE -> Icons.Rounded.WbTwilight
                    AiRegenMode.OVERLIT_RESCUE -> Icons.Rounded.WbSunny
                    AiRegenMode.STUDIO_REGEN -> Icons.Rounded.AutoFixHigh
                }
                val accent = if (isProUnlocked) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isProUnlocked) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f)
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    },
                    border = BorderStroke(
                        1.dp,
                        if (isProUnlocked) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                        } else {
                            MaterialTheme.colorScheme.outlineVariant
                        }
                    ),
                    modifier = Modifier
                        .width(146.dp)
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(enabled = !isBusy) { onApplyAiRegen(mode) }
                        .testTag("ai_regen_${mode.name.lowercase()}")
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = modeIcon,
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(16.dp)
                            )
                            Icon(
                                imageVector = if (isProUnlocked) Icons.Rounded.AutoAwesome else Icons.Rounded.Lock,
                                contentDescription = if (isProUnlocked) "Unlocked" else "Locked in Free mode",
                                tint = accent,
                                modifier = Modifier.size(13.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(5.dp))
                        Text(
                            text = mode.title,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = mode.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        if (uiState.aiRegenNotice != null && !isProUnlocked) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ai_regen_locked_notice")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = uiState.aiRegenNotice,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(
                        onClick = onUnlockPro,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                        modifier = Modifier.testTag("unlock_pro_regen_button")
                    ) {
                        Text(
                            text = "Unlock Pro",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    IconButton(
                        onClick = onDismissAiRegenNotice,
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Dismiss notice",
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = uiState.sceneSummary ?: stringResource(R.string.prompt_polish_question),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = onRetrySuggestions,
                enabled = !uiState.isLoadingSuggestions,
                modifier = Modifier.size(34.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = "Refresh AI suggestions",
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(16.dp)
                )
            }
        }

        when {
            uiState.isLoadingSuggestions -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    CircularProgressIndicator(
                        color = MaterialTheme.colorScheme.secondary,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.loading_suggestions),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            uiState.suggestionsError != null -> {
                StudioErrorBanner(
                    message = uiState.suggestionsError,
                    onRetry = onRetrySuggestions
                )
            }
            uiState.polishSuggestions.isNotEmpty() -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    uiState.polishSuggestions.forEach { suggestion ->
                        val selected = uiState.selectedSuggestionId == suggestion.id
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant
                            },
                            border = BorderStroke(
                                width = if (selected) 1.5.dp else 1.dp,
                                color = if (selected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.outlineVariant
                                }
                            ),
                            modifier = Modifier
                                .width(172.dp)
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onSelectSuggestion(suggestion) }
                                .testTag("polish_suggestion_${suggestion.id}")
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = suggestion.title,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (selected) {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = if (selected) "ON" else "TAP",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (selected) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.secondary
                                        }
                                    )
                                }
                                Spacer(modifier = Modifier.height(3.dp))
                                Text(
                                    text = suggestion.rationale,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        if (isProUnlocked) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = uiState.customPolishPrompt,
                    onValueChange = onCustomPolishPromptChange,
                    enabled = !isBusy,
                    placeholder = { Text(stringResource(R.string.prompt_custom_polish_hint)) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.secondary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("custom_polish_input")
                )
                OutlinedButton(
                    onClick = onApplyAiPolish,
                    enabled = !isBusy && uiState.customPolishPrompt.isNotBlank(),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("apply_ai_polish_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoFixHigh,
                        contentDescription = "Apply Pro AI polish",
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Pro", color = MaterialTheme.colorScheme.secondary)
                }
            }

            if (uiState.polishError != null) {
                StudioErrorBanner(
                    message = uiState.polishError,
                    onRetry = onApplyAiPolish
                )
            }
        } else if (uiState.polishError != null) {
            StudioErrorBanner(message = uiState.polishError)
        }
    }
}

@Composable
fun FilterSlidersTray(
    adjustments: PolishAdjustments,
    onAdjustmentsChange: ((PolishAdjustments) -> PolishAdjustments) -> Unit,
    onResetAdjustments: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Lighting & Color",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            TextButton(
                onClick = onResetAdjustments,
                modifier = Modifier.testTag("reset_polish_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.RestartAlt,
                    contentDescription = "Reset adjustments",
                    modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(3.dp))
                Text("Reset", style = MaterialTheme.typography.labelSmall)
            }
        }

        StudioCompactSliderRow(
            label = "Exposure",
            value = adjustments.exposure,
            valueRange = -0.35f..0.35f,
            formattedValue = String.format(Locale.US, "%+.2f EV", adjustments.exposure * 2f),
            onValueChange = { v -> onAdjustmentsChange { it.copy(exposure = v) } }
        )
        StudioCompactSliderRow(
            label = "Contrast",
            value = adjustments.contrast,
            valueRange = 0.75f..1.45f,
            formattedValue = "${((adjustments.contrast - 1f) * 100f).roundToInt()}%",
            onValueChange = { v -> onAdjustmentsChange { it.copy(contrast = v) } }
        )
        StudioCompactSliderRow(
            label = "Saturation",
            value = adjustments.saturation,
            valueRange = 0.0f..1.50f,
            formattedValue = "${(adjustments.saturation * 100f).roundToInt()}%",
            onValueChange = { v -> onAdjustmentsChange { it.copy(saturation = v) } }
        )
        StudioCompactSliderRow(
            label = "Warmth",
            value = adjustments.warmth,
            valueRange = -0.30f..0.30f,
            formattedValue = "${(adjustments.warmth * 100f).roundToInt()}",
            onValueChange = { v -> onAdjustmentsChange { it.copy(warmth = v) } }
        )
        StudioCompactSliderRow(
            label = "Vignette",
            value = adjustments.vignette,
            valueRange = 0f..0.65f,
            formattedValue = "${(adjustments.vignette * 100f).roundToInt()}%",
            onValueChange = { v -> onAdjustmentsChange { it.copy(vignette = v) } }
        )
    }
}

@Composable
fun ExportResolutionTray(
    selectedPlan: StudioPlan,
    selectedResolution: ExportResolution,
    resolutionNotice: String?,
    onSelectResolution: (ExportResolution) -> Unit,
    onUnlock4KWithProPlan: () -> Unit,
    isProUnlocked: Boolean = selectedPlan == StudioPlan.PRO_CLOUD_AI,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = "Output Resolution",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ExportResolution.entries.forEach { res ->
                val isSelected = selectedResolution == res
                val isLocked = res.requiresPaid && !isProUnlocked
                val accent = if (res == ExportResolution.UHD_4K) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.tertiary
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isSelected) accent.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(
                        width = if (isSelected) 1.5.dp else 1.dp,
                        color = if (isSelected) accent else MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onSelectResolution(res) }
                        .testTag("resolution_${res.name.lowercase()}")
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = res.label,
                                style = MaterialTheme.typography.titleSmall,
                                color = if (isSelected) accent else MaterialTheme.colorScheme.onSurface
                            )
                            if (res.requiresPaid) {
                                Icon(
                                    imageVector = if (isLocked) Icons.Rounded.Lock else Icons.Rounded.AutoAwesome,
                                    contentDescription = if (isLocked) "Pro plan required" else "Pro unlocked",
                                    tint = accent,
                                    modifier = Modifier.size(13.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = if (res.requiresPaid) "${res.detail} • PRO" else res.detail,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        if (resolutionNotice != null) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = resolutionNotice,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(
                        onClick = onUnlock4KWithProPlan,
                        modifier = Modifier.testTag("unlock_4k_pro_button")
                    ) {
                        Text(
                            text = "Use Pro 4K",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun TextWatermarkCleanTray(
    uiState: StudioUiState,
    onScanText: () -> Unit,
    onToggleTextRegion: (String) -> Unit,
    onToggleBrush: (Boolean) -> Unit,
    onBrushSizeChange: (Float) -> Unit,
    onClearMarks: () -> Unit,
    onRemoveFree: () -> Unit,
    onRemovePro: () -> Unit,
    onUndoClean: () -> Unit,
    modifier: Modifier = Modifier
) {
    val hasMarks = uiState.detectedTextRegions.any { it.isSelected } || uiState.brushStrokes.isNotEmpty()
    val isBusy = uiState.isDetectingText || uiState.isRemovingText

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Quick action row: Auto-Scan (Free AI) + Finger Brush + Undo / Clear
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(
                onClick = onScanText,
                enabled = !isBusy,
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary),
                modifier = Modifier
                    .height(36.dp)
                    .testTag("scan_text_button")
            ) {
                if (uiState.isDetectingText) {
                    CircularProgressIndicator(
                        color = MaterialTheme.colorScheme.secondary,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(14.dp)
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(15.dp)
                    )
                }
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                    text = if (uiState.isDetectingText) "Scanning…" else "Scan Text (Free)",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.secondary
                )
            }

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (uiState.isTextBrushActive) {
                    MaterialTheme.colorScheme.tertiary.copy(alpha = 0.18f)
                } else {
                    MaterialTheme.colorScheme.surfaceVariant
                },
                border = BorderStroke(
                    width = if (uiState.isTextBrushActive) 1.5.dp else 1.dp,
                    color = if (uiState.isTextBrushActive) {
                        MaterialTheme.colorScheme.tertiary
                    } else {
                        MaterialTheme.colorScheme.outlineVariant
                    }
                ),
                modifier = Modifier
                    .height(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(enabled = !isBusy) { onToggleBrush(!uiState.isTextBrushActive) }
                    .testTag("toggle_text_brush_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Draw,
                        contentDescription = "Brush mark tool",
                        tint = if (uiState.isTextBrushActive) {
                            MaterialTheme.colorScheme.tertiary
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = if (uiState.isTextBrushActive) "Brush On" else "Brush",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (uiState.isTextBrushActive) {
                            MaterialTheme.colorScheme.tertiary
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        }
                    )
                }
            }

            if (uiState.detectedTextRegions.isNotEmpty() || uiState.brushStrokes.isNotEmpty()) {
                TextButton(
                    onClick = onClearMarks,
                    enabled = !isBusy,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                    modifier = Modifier
                        .height(36.dp)
                        .testTag("clear_text_marks_button")
                ) {
                    Text("Clear", style = MaterialTheme.typography.labelSmall)
                }
            }

            if (uiState.hasCleanedOriginal) {
                TextButton(
                    onClick = onUndoClean,
                    enabled = !isBusy,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                    modifier = Modifier
                        .height(36.dp)
                        .testTag("undo_text_clean_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Undo,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Undo", style = MaterialTheme.typography.labelSmall)
                }
            }
        }

        if (uiState.isTextBrushActive) {
            StudioCompactSliderRow(
                label = "Brush Size",
                value = uiState.brushSizeRatio,
                valueRange = 0.012f..0.06f,
                formattedValue = "${(uiState.brushSizeRatio * 1000f).roundToInt()}px",
                accent = MaterialTheme.colorScheme.tertiary,
                onValueChange = onBrushSizeChange
            )
        }

        if (uiState.detectedTextRegions.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                uiState.detectedTextRegions.forEach { region ->
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = if (region.isSelected) {
                            MaterialTheme.colorScheme.tertiaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        },
                        border = BorderStroke(
                            1.dp,
                            if (region.isSelected) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .clickable(enabled = !isBusy) { onToggleTextRegion(region.id) }
                    ) {
                        Text(
                            text = region.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (region.isSelected) {
                                MaterialTheme.colorScheme.onTertiaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }
        }

        if (uiState.textRemovalError != null) {
            StudioErrorBanner(message = uiState.textRemovalError)
        } else if (uiState.textRemovalMessage != null) {
            Text(
                text = uiState.textRemovalMessage,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.tertiary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        } else if (!uiState.isTextBrushActive && uiState.detectedTextRegions.isEmpty() && uiState.brushStrokes.isEmpty()) {
            Text(
                text = "Tap Scan Text or draw with Brush over watermarks/timestamps.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        // Remove buttons
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = onRemoveFree,
                enabled = !isBusy && hasMarks,
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.tertiary,
                    contentColor = MaterialTheme.colorScheme.onTertiary
                ),
                modifier = Modifier
                    .weight(1f)
                    .height(42.dp)
                    .testTag("remove_text_free_button")
            ) {
                if (uiState.isRemovingText) {
                    CircularProgressIndicator(
                        color = MaterialTheme.colorScheme.onTertiary,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Cleaning…", style = MaterialTheme.typography.labelLarge)
                } else {
                    Icon(
                        imageVector = Icons.Rounded.CleaningServices,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Remove (Free)", style = MaterialTheme.typography.labelLarge)
                }
            }

            if (uiState.isProOrAdminUnlocked) {
                OutlinedButton(
                    onClick = onRemovePro,
                    enabled = !isBusy,
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                    modifier = Modifier
                        .height(42.dp)
                        .testTag("remove_text_pro_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = "Pro Clean",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@Composable
private fun StudioCompactSliderRow(
    label: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    formattedValue: String,
    accent: Color = MaterialTheme.colorScheme.primary,
    onValueChange: (Float) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = formattedValue,
                style = MaterialTheme.typography.labelSmall,
                color = accent
            )
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            colors = SliderDefaults.colors(
                thumbColor = accent,
                activeTrackColor = accent,
                inactiveTrackColor = MaterialTheme.colorScheme.surfaceVariant
            ),
            modifier = Modifier.height(32.dp)
        )
    }
}

@Composable
fun ExportedSuccessPanel(
    exportResult: ExportResult,
    onOpenInGallery: () -> Unit,
    onContinueEditing: () -> Unit,
    onStartNewPhoto: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.65f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = "Export succeeded",
                    tint = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Saved • ${exportResult.width}×${exportResult.height} px",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "${exportResult.locationLabel} (${exportResult.displayName})",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onOpenInGallery,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.tertiary,
                        contentColor = MaterialTheme.colorScheme.onTertiary
                    ),
                    modifier = Modifier
                        .weight(1.3f)
                        .height(44.dp)
                        .testTag("open_in_gallery_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Gallery", style = MaterialTheme.typography.labelLarge)
                }
                OutlinedButton(
                    onClick = onContinueEditing,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .testTag("continue_editing_button")
                ) {
                    Text("Edit", style = MaterialTheme.typography.labelLarge)
                }
                OutlinedButton(
                    onClick = onStartNewPhoto,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(0.9f)
                        .height(44.dp)
                        .testTag("new_photo_button")
                ) {
                    Text("New", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}
