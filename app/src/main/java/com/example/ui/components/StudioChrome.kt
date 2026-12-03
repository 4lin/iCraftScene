package com.example.ui.components

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.AddAPhoto
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Camera
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Compare
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PlayCircleOutline
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.BrushPoint
import com.example.model.BrushStroke
import com.example.model.PolishAdjustments
import com.example.model.StudioStage
import com.example.model.TextRegion
import com.example.util.BitmapPipeline

@Composable
fun StudioTopBar(
    currentStage: StudioStage,
    hasPhoto: Boolean,
    hasBackdrop: Boolean,
    hasExported: Boolean,
    isAdminUser: Boolean = false,
    hasUnlimitedAccess: Boolean = false,
    isProUnlocked: Boolean = false,
    onBackClick: () -> Unit,
    onOpenAccountClick: () -> Unit = {},
    onSelectStage: (StudioStage) -> Unit,
    onChangePhoto: () -> Unit,
    onTakePhoto: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showSourceMenu by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background.copy(alpha = 0.96f))
            .statusBarsPadding()
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                IconButton(
                    onClick = onBackClick,
                    colors = IconButtonDefaults.iconButtonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = MaterialTheme.colorScheme.onSurface
                    ),
                    modifier = Modifier
                        .size(40.dp)
                        .minimumInteractiveComponentSize()
                        .border(
                            1.dp,
                            MaterialTheme.colorScheme.outlineVariant,
                            CircleShape
                        )
                        .testTag("on_screen_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = if (hasPhoto) "Back or exit studio" else "Exit studio",
                        modifier = Modifier.size(19.dp)
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    MaterialTheme.colorScheme.primary,
                                    MaterialTheme.colorScheme.secondary
                                )
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Camera,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(15.dp)
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = stringResource(R.string.studio_tagline),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = when {
                        hasUnlimitedAccess -> MaterialTheme.colorScheme.secondaryContainer
                        isProUnlocked -> MaterialTheme.colorScheme.primaryContainer
                        else -> MaterialTheme.colorScheme.surfaceVariant
                    },
                    border = BorderStroke(
                        1.dp,
                        when {
                            hasUnlimitedAccess -> MaterialTheme.colorScheme.secondary
                            isProUnlocked -> MaterialTheme.colorScheme.primary
                            else -> MaterialTheme.colorScheme.outlineVariant
                        }
                    ),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(50))
                        .clickable(onClick = onOpenAccountClick)
                        .testTag("account_badge_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = when {
                                isAdminUser -> Icons.Rounded.AdminPanelSettings
                                isProUnlocked -> Icons.Rounded.VerifiedUser
                                else -> Icons.Rounded.AccountCircle
                            },
                            contentDescription = "Open account & plan settings",
                            tint = when {
                                hasUnlimitedAccess -> MaterialTheme.colorScheme.secondary
                                isProUnlocked -> MaterialTheme.colorScheme.primary
                                else -> MaterialTheme.colorScheme.onSurface
                            },
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = when {
                                hasUnlimitedAccess -> "ADMIN"
                                isProUnlocked -> "PRO"
                                else -> "ACCT"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = when {
                                hasUnlimitedAccess -> MaterialTheme.colorScheme.onSecondaryContainer
                                isProUnlocked -> MaterialTheme.colorScheme.onPrimaryContainer
                                else -> MaterialTheme.colorScheme.onSurface
                            }
                        )
                    }
                }

                if (hasPhoto) {
                    Box {
                        IconButton(
                            onClick = { showSourceMenu = true },
                            colors = IconButtonDefaults.iconButtonColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                contentColor = MaterialTheme.colorScheme.primary
                            ),
                            modifier = Modifier
                                .size(44.dp)
                                .minimumInteractiveComponentSize()
                                .border(
                                    1.dp,
                                    MaterialTheme.colorScheme.outline,
                                    CircleShape
                                )
                                .testTag("change_photo_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AddAPhoto,
                                contentDescription = "Change or capture photo",
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        DropdownMenu(
                            expanded = showSourceMenu,
                            onDismissRequest = { showSourceMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("Choose from Gallery") },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.PhotoLibrary,
                                        contentDescription = null
                                    )
                                },
                                onClick = {
                                    showSourceMenu = false
                                    onChangePhoto()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Take Photo") },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.PhotoCamera,
                                        contentDescription = null
                                    )
                                },
                                onClick = {
                                    showSourceMenu = false
                                    onTakePhoto()
                                }
                            )
                        }
                    }
                }
            }
        }

        if (hasPhoto) {
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                StageChip(
                    label = stringResource(R.string.step_1_label),
                    isActive = currentStage == StudioStage.UPLOAD,
                    isEnabled = true,
                    isComplete = hasPhoto,
                    onClick = { onSelectStage(StudioStage.UPLOAD) }
                )
                StageChip(
                    label = stringResource(R.string.step_2_label),
                    isActive = currentStage == StudioStage.ENVIRONMENT,
                    isEnabled = hasPhoto,
                    isComplete = hasBackdrop,
                    onClick = { onSelectStage(StudioStage.ENVIRONMENT) }
                )
                StageChip(
                    label = stringResource(R.string.step_3_label),
                    isActive = currentStage == StudioStage.POLISH,
                    isEnabled = hasBackdrop || currentStage == StudioStage.POLISH,
                    isComplete = hasExported,
                    onClick = { onSelectStage(StudioStage.POLISH) }
                )
                StageChip(
                    label = stringResource(R.string.step_4_label),
                    isActive = currentStage == StudioStage.EXPORTED,
                    isEnabled = hasExported,
                    isComplete = hasExported,
                    onClick = { onSelectStage(StudioStage.EXPORTED) }
                )
            }
        }
    }
}

@Composable
private fun StageChip(
    label: String,
    isActive: Boolean,
    isEnabled: Boolean,
    isComplete: Boolean,
    onClick: () -> Unit
) {
    val containerColor = when {
        isActive -> MaterialTheme.colorScheme.primaryContainer
        isComplete -> MaterialTheme.colorScheme.surfaceVariant
        else -> MaterialTheme.colorScheme.surface
    }
    val borderColor = when {
        isActive -> MaterialTheme.colorScheme.primary
        isComplete -> MaterialTheme.colorScheme.secondary.copy(alpha = 0.55f)
        else -> MaterialTheme.colorScheme.outlineVariant
    }
    val contentColor = when {
        isActive -> MaterialTheme.colorScheme.onPrimaryContainer
        isEnabled -> MaterialTheme.colorScheme.onSurface
        else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
    }

    Surface(
        shape = RoundedCornerShape(50),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .clickable(enabled = isEnabled, onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isComplete && !isActive) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(12.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = contentColor
            )
        }
    }
}

@Composable
fun InteractivePhotoCanvas(
    originalBitmap: Bitmap,
    activeBitmap: Bitmap,
    hasReplacedBackground: Boolean,
    hasSubjectLightFix: Boolean = false,
    adjustments: PolishAdjustments,
    isBusy: Boolean,
    busyMessage: String,
    showTextOverlays: Boolean = false,
    detectedTextRegions: List<TextRegion> = emptyList(),
    brushStrokes: List<BrushStroke> = emptyList(),
    isTextBrushActive: Boolean = false,
    brushSizeRatio: Float = 0.026f,
    onToggleTextRegion: (String) -> Unit = {},
    onAddBrushStroke: (BrushStroke) -> Unit = {},
    modifier: Modifier = Modifier
) {
    var isComparingOriginal by remember { mutableStateOf(false) }
    val activeBrushPoints = remember { mutableStateListOf<BrushPoint>() }

    val displayedBitmap = if (isComparingOriginal && hasReplacedBackground) {
        originalBitmap
    } else {
        activeBitmap
    }

    val colorMatrixValues = remember(adjustments, isComparingOriginal) {
        if (isComparingOriginal) null else BitmapPipeline.buildColorMatrixValues(adjustments)
    }
    val imageBitmap = remember(displayedBitmap) { displayedBitmap.asImageBitmap() }
    val targetAspect = remember(displayedBitmap) {
        if (displayedBitmap.height > 0) {
            (displayedBitmap.width.toFloat() / displayedBitmap.height.toFloat()).coerceIn(0.32f, 2.8f)
        } else {
            1f
        }
    }

    val selectedBoxColor = MaterialTheme.colorScheme.tertiary
    val unselectedBoxColor = MaterialTheme.colorScheme.outline

    BoxWithConstraints(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        val frameSizeModifier = if (constraints.hasBoundedHeight && constraints.hasBoundedWidth && maxHeight > 0.dp) {
            val containerAspect = maxWidth / maxHeight
            if (containerAspect > targetAspect) {
                Modifier
                    .fillMaxHeight()
                    .aspectRatio(targetAspect)
            } else {
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(targetAspect)
            }
        } else {
            Modifier
                .fillMaxWidth()
                .aspectRatio(targetAspect)
        }

        Box(
            modifier = frameSizeModifier
                .clip(RoundedCornerShape(18.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                .border(
                    width = 1.dp,
                    color = if (isTextBrushActive) selectedBoxColor else MaterialTheme.colorScheme.outline,
                    shape = RoundedCornerShape(18.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            Image(
                bitmap = imageBitmap,
                contentDescription = if (isComparingOriginal) {
                    "Original uploaded photo"
                } else {
                    "Edited studio preview"
                },
                contentScale = ContentScale.Fit,
                colorFilter = colorMatrixValues?.let { ColorFilter.colorMatrix(ColorMatrix(it)) },
                modifier = Modifier.fillMaxSize()
            )

            // Real-time optical vignette overlay matching exported BitmapPipeline
            if (!isComparingOriginal && adjustments.vignette > 0.01f) {
                val vignetteAlpha = adjustments.vignette.coerceIn(0f, 0.8f)
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val radius = maxOf(size.width, size.height) * 0.75f
                    drawRect(
                        brush = Brush.radialGradient(
                            0f to Color.Transparent,
                            0.52f to Color.Transparent,
                            1f to Color.Black.copy(alpha = vignetteAlpha),
                            center = center,
                            radius = radius
                        )
                    )
                }
            }

            // Text / watermark boxes & finger-draw eraser overlay
            if (showTextOverlays && !isBusy && (detectedTextRegions.isNotEmpty() || brushStrokes.isNotEmpty() || isTextBrushActive)) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .then(
                            if (isTextBrushActive) {
                                Modifier.pointerInput(brushSizeRatio) {
                                    detectDragGestures(
                                        onDragStart = { startOffset ->
                                            activeBrushPoints.clear()
                                            activeBrushPoints.add(
                                                BrushPoint(
                                                    x = (startOffset.x / size.width).coerceIn(0f, 1f),
                                                    y = (startOffset.y / size.height).coerceIn(0f, 1f)
                                                )
                                            )
                                        },
                                        onDrag = { change, _ ->
                                            change.consume()
                                            activeBrushPoints.add(
                                                BrushPoint(
                                                    x = (change.position.x / size.width).coerceIn(0f, 1f),
                                                    y = (change.position.y / size.height).coerceIn(0f, 1f)
                                                )
                                            )
                                        },
                                        onDragEnd = {
                                            if (activeBrushPoints.isNotEmpty()) {
                                                onAddBrushStroke(
                                                    BrushStroke(
                                                        points = activeBrushPoints.toList(),
                                                        normalizedRadius = brushSizeRatio
                                                    )
                                                )
                                                activeBrushPoints.clear()
                                            }
                                        },
                                        onDragCancel = {
                                            activeBrushPoints.clear()
                                        }
                                    )
                                }
                            } else if (detectedTextRegions.isNotEmpty()) {
                                Modifier.pointerInput(detectedTextRegions) {
                                    detectTapGestures { tapOffset ->
                                        val nx = (tapOffset.x / size.width).coerceIn(0f, 1f)
                                        val ny = (tapOffset.y / size.height).coerceIn(0f, 1f)
                                        val hit = detectedTextRegions.firstOrNull { region ->
                                            nx in region.left..region.right && ny in region.top..region.bottom
                                        }
                                        if (hit != null) {
                                            onToggleTextRegion(hit.id)
                                        }
                                    }
                                }
                            } else {
                                Modifier
                            }
                        )
                ) {
                    val minSide = minOf(size.width, size.height)

                    // Detected watermark boxes
                    detectedTextRegions.forEach { region ->
                        val color = if (region.isSelected) selectedBoxColor else unselectedBoxColor
                        val rectLeft = region.left * size.width
                        val rectTop = region.top * size.height
                        val rectW = (region.right - region.left) * size.width
                        val rectH = (region.bottom - region.top) * size.height

                        if (region.isSelected) {
                            drawRoundRect(
                                color = color.copy(alpha = 0.24f),
                                topLeft = Offset(rectLeft, rectTop),
                                size = Size(rectW, rectH),
                                cornerRadius = CornerRadius(6f, 6f)
                            )
                        }
                        drawRoundRect(
                            color = color,
                            topLeft = Offset(rectLeft, rectTop),
                            size = Size(rectW, rectH),
                            cornerRadius = CornerRadius(6f, 6f),
                            style = Stroke(width = if (region.isSelected) 3f else 1.5f)
                        )
                    }

                    // Completed brush strokes
                    brushStrokes.forEach { stroke ->
                        val strokeWidthPx = maxOf(8f, stroke.normalizedRadius * 2f * minSide)
                        if (stroke.points.size == 1) {
                            val pt = stroke.points.first()
                            drawCircle(
                                color = selectedBoxColor.copy(alpha = 0.45f),
                                radius = strokeWidthPx / 2f,
                                center = Offset(pt.x * size.width, pt.y * size.height)
                            )
                        } else if (stroke.points.size > 1) {
                            val path = Path().apply {
                                val first = stroke.points.first()
                                moveTo(first.x * size.width, first.y * size.height)
                                for (i in 1 until stroke.points.size) {
                                    val pt = stroke.points[i]
                                    lineTo(pt.x * size.width, pt.y * size.height)
                                }
                            }
                            drawPath(
                                path = path,
                                color = selectedBoxColor.copy(alpha = 0.45f),
                                style = Stroke(
                                    width = strokeWidthPx,
                                    cap = StrokeCap.Round,
                                    join = StrokeJoin.Round
                                )
                            )
                        }
                    }

                    // Active in-progress finger brush stroke
                    if (activeBrushPoints.isNotEmpty()) {
                        val strokeWidthPx = maxOf(8f, brushSizeRatio * 2f * minSide)
                        if (activeBrushPoints.size == 1) {
                            val pt = activeBrushPoints.first()
                            drawCircle(
                                color = selectedBoxColor.copy(alpha = 0.58f),
                                radius = strokeWidthPx / 2f,
                                center = Offset(pt.x * size.width, pt.y * size.height)
                            )
                        } else {
                            val path = Path().apply {
                                val first = activeBrushPoints.first()
                                moveTo(first.x * size.width, first.y * size.height)
                                for (i in 1 until activeBrushPoints.size) {
                                    val pt = activeBrushPoints[i]
                                    lineTo(pt.x * size.width, pt.y * size.height)
                                }
                            }
                            drawPath(
                                path = path,
                                color = selectedBoxColor.copy(alpha = 0.58f),
                                style = Stroke(
                                    width = strokeWidthPx,
                                    cap = StrokeCap.Round,
                                    join = StrokeJoin.Round
                                )
                            )
                        }
                    }
                }
            }

            // Compact status pill
            Surface(
                shape = RoundedCornerShape(50),
                color = MaterialTheme.colorScheme.background.copy(alpha = 0.76f),
                border = BorderStroke(
                    1.dp,
                    if (isComparingOriginal) MaterialTheme.colorScheme.secondary
                    else MaterialTheme.colorScheme.outline
                ),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(10.dp)
            ) {
                Text(
                    text = when {
                        isTextBrushActive -> "DRAW OVER TEXT"
                        isComparingOriginal -> "ORIGINAL"
                        hasReplacedBackground && hasSubjectLightFix -> "${displayedBitmap.width}×${displayedBitmap.height} • AI • FIX"
                        hasReplacedBackground -> "${displayedBitmap.width}×${displayedBitmap.height} • AI"
                        hasSubjectLightFix -> "${displayedBitmap.width}×${displayedBitmap.height} • FIX"
                        else -> "${displayedBitmap.width}×${displayedBitmap.height}"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = when {
                        isTextBrushActive -> selectedBoxColor
                        isComparingOriginal -> MaterialTheme.colorScheme.secondary
                        else -> MaterialTheme.colorScheme.onBackground
                    },
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }

            // Hold-to-Compare compact pill
            if (hasReplacedBackground && !isBusy) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (isComparingOriginal) {
                        MaterialTheme.colorScheme.secondaryContainer
                    } else {
                        MaterialTheme.colorScheme.background.copy(alpha = 0.82f)
                    },
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.7f)),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(10.dp)
                        .minimumInteractiveComponentSize()
                        .pointerInput(Unit) {
                            detectTapGestures(
                                onPress = {
                                    isComparingOriginal = true
                                    tryAwaitRelease()
                                    isComparingOriginal = false
                                }
                            )
                        }
                        .testTag("compare_hold_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Compare,
                            contentDescription = "Hold to compare original photo",
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = stringResource(R.string.action_hold_compare),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }
                }
            }

            AnimatedVisibility(
                visible = isBusy,
                enter = fadeIn(tween(220)),
                exit = fadeOut(tween(220)),
                modifier = Modifier.fillMaxSize()
            ) {
                AiProcessingOverlay(message = busyMessage)
            }
        }
    }
}

@Composable
private fun AiProcessingOverlay(message: String) {
    val transition = rememberInfiniteTransition(label = "ai_shimmer")
    val sweep by transition.animateFloat(
        initialValue = -0.35f,
        targetValue = 1.35f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "sweep_progress"
    )
    val pulseScale by transition.animateFloat(
        initialValue = 0.88f,
        targetValue = 1.16f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1050, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "icon_pulse"
    )
    val sparkRotation by transition.animateFloat(
        initialValue = -10f,
        targetValue = 10f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1300, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "spark_tilt"
    )
    val primaryGlow = MaterialTheme.colorScheme.primary
    val secondaryGlow = MaterialTheme.colorScheme.secondary
    val backdropScrim = MaterialTheme.colorScheme.background

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(backdropScrim.copy(alpha = 0.56f))
            .semantics {
                contentDescription = message.ifBlank { "Applying studio edit" }
            }
            .testTag("ai_processing_overlay"),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val startX = size.width * sweep
            drawRect(
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color.Transparent,
                        primaryGlow.copy(alpha = 0.24f),
                        secondaryGlow.copy(alpha = 0.26f),
                        Color.Transparent
                    ),
                    start = Offset(startX - size.width * 0.4f, 0f),
                    end = Offset(startX + size.width * 0.4f, size.height)
                )
            )
        }

        // Dynamic icon-only loading indicator (zero visible text on the photo canvas)
        Box(contentAlignment = Alignment.Center) {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .scale(pulseScale)
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(
                            listOf(
                                primaryGlow.copy(alpha = 0.34f),
                                secondaryGlow.copy(alpha = 0.14f),
                                Color.Transparent
                            )
                        )
                    )
            )
            CircularProgressIndicator(
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.secondary.copy(alpha = 0.28f),
                strokeWidth = 3.dp,
                modifier = Modifier.size(54.dp)
            )
            Icon(
                imageVector = Icons.Rounded.AutoAwesome,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary,
                modifier = Modifier
                    .size(24.dp)
                    .scale(pulseScale)
                    .rotate(sparkRotation)
            )
        }
    }
}

@Composable
fun StudioErrorBanner(
    message: String,
    onRetry: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.errorContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.ErrorOutline,
                contentDescription = "Error",
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (onRetry != null) {
                TextButton(
                    onClick = onRetry,
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    )
                ) {
                    Text("Retry", style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

@Composable
fun FreeVersionAdSlot(
    expanded: Boolean,
    onUpgradeToProClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .fillMaxWidth()
            .testTag("free_ad_container")
    ) {
        if (expanded) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                text = "AD",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                        Text(
                            text = "Sponsored Ad Space • Free Plan",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .clickable(onClick = onUpgradeToProClick)
                            .testTag("ad_slot_upgrade_pro_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Bolt,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = "Ad-Free Pro",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(106.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    MaterialTheme.colorScheme.surfaceVariant,
                                    MaterialTheme.colorScheme.surfaceContainerHighest
                                )
                            )
                        )
                        .border(
                            1.dp,
                            MaterialTheme.colorScheme.outlineVariant,
                            RoundedCornerShape(12.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(horizontal = 16.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayCircleOutline,
                            contentDescription = "Free plan ad playback slot",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(28.dp)
                        )
                        Text(
                            text = "Video & Native Ad Slot",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Lower-half ad stage keeps Free Studio tools unlocked.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Text(
                            text = "AD",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    Icon(
                        imageVector = Icons.Rounded.PlayCircleOutline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Free Plan Ad Slot • Supports free editing",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = "Ad-Free Pro",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .clickable(onClick = onUpgradeToProClick)
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }
    }
}
