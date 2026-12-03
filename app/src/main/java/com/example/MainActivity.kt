package com.example

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.UserAccountRepository
import com.example.model.AccountPlanTier
import com.example.model.AccountUiState
import com.example.model.AdminPreviewOverride
import com.example.model.StudioPlan
import com.example.model.StudioStage
import com.example.ui.components.StudioTopBar
import com.example.ui.screens.AccountStudioDialog
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.StudioWorkspaceScreen
import com.example.ui.screens.UploadHeroScreen
import com.example.ui.screens.signOutAccount
import com.example.ui.theme.SceneCraftTheme
import com.example.viewmodel.StudioViewModel
import com.example.viewmodel.UserAccountViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import java.io.File

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Configure Firebase App Check with launch intent before rendering UI or creating ViewModels.
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        setContent {
            SceneCraftTheme {
                SceneCraftAppRoot()
            }
        }
    }
}

private fun authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
    val auth = Firebase.auth
    val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
        trySend(firebaseAuth.currentUser)
    }
    auth.addAuthStateListener(listener)
    trySend(auth.currentUser)
    awaitClose { auth.removeAuthStateListener(listener) }
}

@Composable
fun SceneCraftAppRoot() {
    val currentUser by remember { authStateFlow() }
        .collectAsStateWithLifecycle(initialValue = Firebase.auth.currentUser)
    var pendingDisplayName by remember { mutableStateOf<String?>(null) }

    val activeUser = currentUser
    if (activeUser == null) {
        AuthScreen(
            onBeforeGoogleSignIn = { name -> pendingDisplayName = name },
            onAuthSuccess = {}
        )
    } else {
        key(activeUser.uid) {
            AuthenticatedStudioShell(
                user = activeUser,
                pendingDisplayName = pendingDisplayName,
                onSignedOutCleanup = { pendingDisplayName = null }
            )
        }
    }
}

@Composable
private fun AuthenticatedStudioShell(
    user: FirebaseUser,
    pendingDisplayName: String?,
    onSignedOutCleanup: () -> Unit
) {
    val accountViewModel: UserAccountViewModel = viewModel(
        key = "acct_${user.uid}",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                UserAccountViewModel(
                    repository = UserAccountRepository(app),
                    currentUserId = user.uid,
                    initialPendingDisplayName = pendingDisplayName
                )
            }
        }
    )

    val studioViewModel: StudioViewModel = viewModel(
        key = "studio_${user.uid}",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                StudioViewModel(app)
            }
        }
    )

    val accountState by accountViewModel.accountState.collectAsStateWithLifecycle()
    val adminPreviewOverride by accountViewModel.adminPreviewOverride.collectAsStateWithLifecycle()
    val adminUsers by accountViewModel.adminUsers.collectAsStateWithLifecycle()
    val accountFeedback by accountViewModel.accountFeedback.collectAsStateWithLifecycle()
    val uiState by studioViewModel.uiState.collectAsStateWithLifecycle()

    val context = LocalContext.current
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    var showExitDialog by remember { mutableStateOf(false) }
    var showAccountDialog by remember { mutableStateOf(false) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }

    val readyProfile = (accountState as? AccountUiState.Ready)?.profile

    LaunchedEffect(readyProfile, adminPreviewOverride) {
        if (readyProfile != null) {
            studioViewModel.syncAccountEntitlement(
                isAdminAccount = readyProfile.isAdminAccount,
                accountPlanTier = readyProfile.parsedPlanTier,
                adminPreviewOverride = adminPreviewOverride
            )
        }
    }

    // Intercept system back button at every step to confirm exit or step back safely.
    BackHandler(enabled = !showExitDialog && !showAccountDialog) {
        showExitDialog = true
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            studioViewModel.onPhotoSelected(uri)
        }
    }

    val fallbackContentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            studioViewModel.onPhotoSelected(uri)
        }
    }

    val cameraCaptureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { captured ->
        val uri = pendingCameraUri
        if (captured && uri != null) {
            studioViewModel.onPhotoSelected(uri)
        }
    }

    val customBackdropPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            studioViewModel.onCustomBackdropSelected(uri)
        }
    }

    val fallbackBackdropContentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            studioViewModel.onCustomBackdropSelected(uri)
        }
    }

    val triggerGalleryExport: () -> Unit = {
        studioViewModel.exportFinalHighResToGallery {
            accountViewModel.recordEditCompleted()
        }
    }

    val legacyStoragePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            triggerGalleryExport()
        } else {
            coroutineScope.launch {
                snackbarHostState.showSnackbar("Storage permission is required on Android 9 and below to save to Gallery.")
            }
        }
    }

    val launchPhotoPicker: () -> Unit = {
        try {
            photoPickerLauncher.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
            )
        } catch (_: ActivityNotFoundException) {
            fallbackContentLauncher.launch("image/*")
        } catch (_: Exception) {
            fallbackContentLauncher.launch("image/*")
        }
    }

    val launchCameraCapture: () -> Unit = {
        try {
            val cameraDir = File(context.cacheDir, "camera").apply { mkdirs() }
            val tempPhoto = File.createTempFile("capture_", ".jpg", cameraDir)
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                tempPhoto
            )
            pendingCameraUri = uri
            cameraCaptureLauncher.launch(uri)
        } catch (_: Exception) {
            coroutineScope.launch {
                snackbarHostState.showSnackbar("Unable to open camera on this device.")
            }
        }
        Unit
    }

    val launchBackdropPicker: () -> Unit = {
        try {
            customBackdropPickerLauncher.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
            )
        } catch (_: ActivityNotFoundException) {
            fallbackBackdropContentLauncher.launch("image/*")
        } catch (_: Exception) {
            fallbackBackdropContentLauncher.launch("image/*")
        }
    }

    val handleExportToGallery: () -> Unit = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            triggerGalleryExport()
        } else {
            val hasPermission = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.WRITE_EXTERNAL_STORAGE
            ) == PackageManager.PERMISSION_GRANTED
            if (hasPermission) {
                triggerGalleryExport()
            } else {
                legacyStoragePermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            }
        }
    }

    val handleOpenInGallery: () -> Unit = {
        val result = uiState.exportResult
        if (result != null) {
            val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(result.uri, "image/*")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            try {
                context.startActivity(viewIntent)
            } catch (_: Exception) {
                coroutineScope.launch {
                    snackbarHostState.showSnackbar("Saved in ${result.locationLabel} (${result.displayName})")
                }
            }
        }
    }

    val handlePlanSelection: (StudioPlan) -> Unit = { plan ->
        studioViewModel.selectPlan(plan)
        val profile = readyProfile
        if (profile != null) {
            if (profile.isAdminAccount) {
                accountViewModel.setAdminPreviewOverride(
                    if (plan == StudioPlan.FREE_ON_DEVICE) {
                        AdminPreviewOverride.FREE_LOCKED_PREVIEW
                    } else {
                        AdminPreviewOverride.UNLIMITED_ADMIN
                    }
                )
            } else {
                accountViewModel.syncPlanTier(
                    tier = if (plan == StudioPlan.PRO_CLOUD_AI) AccountPlanTier.PRO else AccountPlanTier.FREE,
                    isAdmin = false
                )
            }
        }
    }

    val handleUnlockPro: () -> Unit = {
        studioViewModel.unlockProFeatures()
        val profile = readyProfile
        if (profile != null) {
            if (profile.isAdminAccount) {
                accountViewModel.setAdminPreviewOverride(AdminPreviewOverride.UNLIMITED_ADMIN)
            } else {
                accountViewModel.syncPlanTier(AccountPlanTier.PRO, isAdmin = false)
            }
        }
    }

    val handleUnlock4K: () -> Unit = {
        studioViewModel.unlock4KWithProPlan()
        val profile = readyProfile
        if (profile != null) {
            if (profile.isAdminAccount) {
                accountViewModel.setAdminPreviewOverride(AdminPreviewOverride.UNLIMITED_ADMIN)
            } else {
                accountViewModel.syncPlanTier(AccountPlanTier.PRO, isAdmin = false)
            }
        }
    }

    val handleSwitchToFreeAndApply: () -> Unit = {
        if (readyProfile?.isAdminAccount == true) {
            accountViewModel.setAdminPreviewOverride(AdminPreviewOverride.FREE_LOCKED_PREVIEW)
        } else {
            accountViewModel.syncPlanTier(AccountPlanTier.FREE, isAdmin = false)
        }
        studioViewModel.switchToFreeAndApply()
    }

    if (showAccountDialog) {
        AccountStudioDialog(
            accountState = accountState,
            adminPreviewOverride = adminPreviewOverride,
            adminUsers = adminUsers,
            feedbackMessage = accountFeedback,
            onDismiss = { showAccountDialog = false },
            onUpdateDisplayName = accountViewModel::updateDisplayName,
            onSelectPlanTier = accountViewModel::syncPlanTier,
            onSelectAdminPreview = accountViewModel::setAdminPreviewOverride,
            onLoadAdminUsers = accountViewModel::loadRegisteredUsersForAdmin,
            onGrantAdmin = accountViewModel::grantAdminAccess,
            onClearFeedback = accountViewModel::clearFeedback,
            onSignOutClick = {
                showAccountDialog = false
                signOutAccount(
                    credentialManager = credentialManager,
                    scope = coroutineScope,
                    onSignOutComplete = onSignedOutCleanup
                )
            }
        )
    }

    if (showExitDialog) {
        val activeStep = if (uiState.originalBitmap == null) StudioStage.UPLOAD else uiState.stage
        val stepTitle = when (activeStep) {
            StudioStage.UPLOAD -> "Home"
            StudioStage.ENVIRONMENT -> "Backdrop Scene"
            StudioStage.POLISH -> "Polish & Export"
            StudioStage.EXPORTED -> "Saved Result"
        }

        AlertDialog(
            onDismissRequest = { showExitDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = {
                Text(
                    text = if (activeStep == StudioStage.UPLOAD) {
                        "Exit ISceneCraft?"
                    } else {
                        "Leave $stepTitle?"
                    },
                    style = MaterialTheme.typography.titleMedium
                )
            },
            text = {
                Text(
                    text = if (activeStep == StudioStage.UPLOAD) {
                        "Do you want to close the studio?"
                    } else {
                        "Go back a step or exit ISceneCraft?"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (activeStep != StudioStage.UPLOAD) {
                        TextButton(
                            onClick = {
                                showExitDialog = false
                                when (activeStep) {
                                    StudioStage.EXPORTED -> studioViewModel.navigateToStage(StudioStage.POLISH)
                                    StudioStage.POLISH -> studioViewModel.navigateToStage(StudioStage.ENVIRONMENT)
                                    StudioStage.ENVIRONMENT -> studioViewModel.startOver()
                                    StudioStage.UPLOAD -> Unit
                                }
                            },
                            modifier = Modifier.testTag("exit_dialog_back_step")
                        ) {
                            Text("Back Step")
                        }
                    }
                    Button(
                        onClick = {
                            showExitDialog = false
                            (context as? Activity)?.finish()
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError
                        ),
                        modifier = Modifier.testTag("exit_dialog_confirm")
                    ) {
                        Text("Exit App")
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showExitDialog = false },
                    modifier = Modifier.testTag("exit_dialog_cancel")
                ) {
                    Text("Stay")
                }
            }
        )
    }

    Scaffold(
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            StudioTopBar(
                currentStage = uiState.stage,
                hasPhoto = uiState.originalBitmap != null,
                hasBackdrop = uiState.hasReplacedBackground,
                hasExported = uiState.exportResult != null,
                isAdminUser = uiState.isAdminUser,
                hasUnlimitedAccess = uiState.hasUnlimitedAccess,
                isProUnlocked = uiState.isProOrAdminUnlocked,
                onBackClick = { showExitDialog = true },
                onOpenAccountClick = { showAccountDialog = true },
                onSelectStage = { targetStage ->
                    if (targetStage == StudioStage.UPLOAD) {
                        launchPhotoPicker()
                    } else {
                        studioViewModel.navigateToStage(targetStage)
                    }
                },
                onChangePhoto = launchPhotoPicker,
                onTakePhoto = launchCameraCapture
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                if (uiState.originalBitmap == null || uiState.stage == StudioStage.UPLOAD) {
                    UploadHeroScreen(
                        selectedPlan = uiState.selectedPlan,
                        hasUnlimitedAccess = uiState.hasUnlimitedAccess,
                        isAdminUser = uiState.isAdminUser,
                        onSelectPlan = handlePlanSelection,
                        isLoadingPhoto = uiState.isLoadingPhoto,
                        errorMessage = uiState.backdropError,
                        onUploadPhotoClick = launchPhotoPicker,
                        onTakePhotoClick = launchCameraCapture
                    )
                } else {
                    StudioWorkspaceScreen(
                        uiState = uiState,
                        onSelectStage = { targetStage ->
                            if (targetStage == StudioStage.UPLOAD) {
                                launchPhotoPicker()
                            } else {
                                studioViewModel.navigateToStage(targetStage)
                            }
                        },
                        onSelectPlan = handlePlanSelection,
                        onUnlockPro = handleUnlockPro,
                        onSelectExportResolution = studioViewModel::selectExportResolution,
                        onUnlock4KWithProPlan = handleUnlock4K,
                        onSwitchToFreeAndApply = handleSwitchToFreeAndApply,
                        onSelectPreset = studioViewModel::selectEnvironmentPreset,
                        onSceneTitleChange = studioViewModel::updateSceneTitle,
                        onEnvironmentPromptChange = studioViewModel::updateEnvironmentPrompt,
                        onPickCustomBackdrop = launchBackdropPicker,
                        onClearCustomBackdrop = studioViewModel::clearCustomBackdrop,
                        onToggleAiSmartSceneFit = studioViewModel::toggleAiSmartSceneFit,
                        onBackdropBlurChange = studioViewModel::updateBackdropBlur,
                        onReplaceBackground = studioViewModel::generateNewBackdrop,
                        onSkipToPolish = studioViewModel::skipToPolish,
                        onAutoFixSubjectLightFree = studioViewModel::autoFixSubjectLightFree,
                        onProFixSubjectLight = studioViewModel::proFixSubjectLight,
                        onUpdateSubjectFix = studioViewModel::updateSubjectFix,
                        onResetSubjectFix = studioViewModel::resetSubjectFix,
                        onUpdatePlacement = studioViewModel::updatePlacementPlan,
                        onReanalyzePlacement = studioViewModel::reanalyzeScenePlacement,
                        onRetrySuggestions = studioViewModel::fetchPolishSuggestions,
                        onSelectSuggestion = studioViewModel::applyPolishSuggestion,
                        onCustomPolishPromptChange = studioViewModel::updateCustomPolishPrompt,
                        onApplyAiPolish = studioViewModel::applyAiGenerativePolish,
                        onApplyAiRegen = studioViewModel::applyAiImageRegeneration,
                        onDismissAiRegenNotice = studioViewModel::dismissAiRegenNotice,
                        onAdjustmentsChange = studioViewModel::updateAdjustments,
                        onResetAdjustments = studioViewModel::resetAdjustments,
                        onScanPhotoForText = studioViewModel::scanPhotoForText,
                        onToggleTextRegion = studioViewModel::toggleTextRegion,
                        onSetTextBrushActive = studioViewModel::setTextBrushActive,
                        onUpdateBrushSize = studioViewModel::updateBrushSize,
                        onAddBrushStroke = studioViewModel::addBrushStroke,
                        onClearTextMarks = studioViewModel::clearTextMarks,
                        onRemoveTextFree = studioViewModel::removeMarkedTextFree,
                        onRemoveTextPro = studioViewModel::removeMarkedTextPro,
                        onUndoTextCleanup = studioViewModel::undoTextCleanup,
                        onExportToGallery = handleExportToGallery,
                        onOpenInGallery = handleOpenInGallery,
                        onStartNewPhoto = studioViewModel::startOver
                    )
                }
            }
        }
    }
}
