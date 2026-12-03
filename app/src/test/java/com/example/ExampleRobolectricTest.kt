package com.example

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ApplicationProvider
import com.example.model.AccountPlanTier
import com.example.model.AdminPreviewOverride
import com.example.model.AiRegenMode
import com.example.model.ExportResolution
import com.example.model.StudioPlan
import com.example.util.BitmapPipeline
import com.example.viewmodel.StudioViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.FileOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun `read app name from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("ISceneCraft", appName)
    }

    @Test
    fun `studio view model instantiates and enforces free vs admin entitlements`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val viewModel = ViewModelProvider.AndroidViewModelFactory
            .getInstance(app)
            .create(StudioViewModel::class.java)
        assertNotNull(viewModel)

        // Normal Free account locks AI Regen and 4K
        viewModel.syncAccountEntitlement(
            isAdminAccount = false,
            accountPlanTier = AccountPlanTier.FREE,
            adminPreviewOverride = AdminPreviewOverride.UNLIMITED_ADMIN
        )
        assertFalse(viewModel.uiState.value.isProOrAdminUnlocked)
        viewModel.applyAiImageRegeneration(AiRegenMode.SHADOW_RESCUE)
        assertNotNull(viewModel.uiState.value.aiRegenNotice)
        viewModel.selectExportResolution(ExportResolution.UHD_4K)
        assertEquals(ExportResolution.UHD_2K, viewModel.uiState.value.exportResolution)

        // Unlimited Admin unlocks Pro features & 4K without lock
        viewModel.syncAccountEntitlement(
            isAdminAccount = true,
            accountPlanTier = AccountPlanTier.ADMIN_UNLIMITED,
            adminPreviewOverride = AdminPreviewOverride.UNLIMITED_ADMIN
        )
        assertTrue(viewModel.uiState.value.hasUnlimitedAccess)
        assertTrue(viewModel.uiState.value.isProOrAdminUnlocked)
        viewModel.selectExportResolution(ExportResolution.UHD_4K)
        assertEquals(ExportResolution.UHD_4K, viewModel.uiState.value.exportResolution)

        // Admin testing Free Locked Preview behaves like Free user
        viewModel.syncAccountEntitlement(
            isAdminAccount = true,
            accountPlanTier = AccountPlanTier.ADMIN_UNLIMITED,
            adminPreviewOverride = AdminPreviewOverride.FREE_LOCKED_PREVIEW
        )
        assertTrue(viewModel.uiState.value.isAdminUser)
        assertFalse(viewModel.uiState.value.isProOrAdminUnlocked)
        assertEquals(StudioPlan.FREE_ON_DEVICE, viewModel.uiState.value.selectedPlan)
        assertEquals(ExportResolution.UHD_2K, viewModel.uiState.value.exportResolution)
    }

    @Test
    fun `main activity renders sign in and register screen when signed out`() {
        composeRule.onNodeWithTag("auth_tab_sign_in").assertIsDisplayed()
        composeRule.onNodeWithTag("auth_tab_register").assertIsDisplayed()
        composeRule.onNodeWithTag("google_sign_in_button").assertIsDisplayed()

        composeRule.onNodeWithTag("auth_tab_register").performClick()
        composeRule.onNodeWithTag("register_display_name_input").assertIsDisplayed()
    }

    @Test
    fun `decode bitmap from uri produces argb8888 bitmap`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val sampleFile = File(context.cacheDir, "test_upload.jpg")
        val sourceBitmap = Bitmap.createBitmap(640, 480, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.CYAN)
        }
        FileOutputStream(sampleFile).use { out ->
            sourceBitmap.compress(Bitmap.CompressFormat.JPEG, 95, out)
        }
        try {
            val decoded = BitmapPipeline.decodeBitmapFromUri(context, Uri.fromFile(sampleFile))
            assertEquals(640, decoded.width)
            assertEquals(480, decoded.height)
            assertEquals(Bitmap.Config.ARGB_8888, decoded.config)
        } finally {
            sampleFile.delete()
        }
    }
}
