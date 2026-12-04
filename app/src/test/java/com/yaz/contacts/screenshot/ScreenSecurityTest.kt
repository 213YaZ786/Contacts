package com.yaz.contacts.screenshot

import android.Manifest
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_STRONG
import android.hardware.biometrics.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.yaz.contacts.data.settings.SettingsStore
import com.yaz.contacts.feature.contact.PrivateScreen
import com.yaz.contacts.feature.list.ListScreen
import com.yaz.contacts.feature.main.Locked
import com.yaz.contacts.ui.theme.AppTheme
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.GlobalContext
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowBiometricManager

/**
 * Requests.md point 8: the private people's page and the lock screen keep the window out of screenshots, recordings
 * and casting (FLAG_SECURE read back from the window's attributes,
 * https://developer.android.com/reference/android/view/WindowManager.LayoutParams#FLAG_SECURE); the list does not,
 * and leaving the private page clears the flag (Advanced Protection off, as on the JVM). The screens drawn on the
 * rule's activity with the stores from ScreenshotBase's Koin, written as Frontr's SettingsScreenshotTest
 * (https://github.com/213YaZ786/Frontr/blob/main/app/src/test/java/com/frontr/app/screenshot/SettingsScreenshotTest.kt),
 * a screen's state switched and the composition settled as Compose's testing guide does
 * (https://developer.android.com/develop/ui/compose/testing/apis).
 */
@RunWith(AndroidJUnit4::class)
@Config(application = android.app.Application::class, sdk = [36])
class ScreenSecurityTest : ScreenshotBase() {

    @Before
    fun allowContacts() {
        shadowOf(compose.activity.application).grantPermissions(Manifest.permission.READ_CONTACTS, Manifest.permission.WRITE_CONTACTS)
        RuntimeEnvironment.setQualifiers("w411dp-h914dp-420dpi")
    }

    private fun secure(): Boolean =
        (compose.activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE) != 0

    @Test
    fun `the private page is secure, the list is not`() {
        var private by mutableStateOf(true)
        compose.activity.setContent {
            AppTheme(darkTheme = false, dynamicColor = false) {
                if (private) PrivateScreen(id = "p1", onBack = {}, onPublic = {}, shown = People.private)
                else ListScreen(onOpen = {}, onOpenPrivate = {}, onMakeMe = {}, onOpenSettings = {}, onOpenTidy = {}, all = People.alphabet)
            }
        }
        compose.waitForIdle()
        assertTrue(secure())
        private = false
        compose.waitForIdle()
        assertFalse(secure())
    }

    @Test
    fun `the list alone is not secure`() {
        compose.activity.setContent {
            AppTheme(darkTheme = false, dynamicColor = false) {
                ListScreen(onOpen = {}, onOpenPrivate = {}, onMakeMe = {}, onOpenSettings = {}, onOpenTidy = {}, all = People.alphabet)
            }
        }
        compose.waitForIdle()
        assertFalse(secure())
    }

    // The lock on, and the phone able to unlock it (Robolectric's biometric shadow answers success for a device
    // credential): the lock screen shows, the window is secure; once it leaves, the flag goes.
    @Test
    fun `the lock screen is secure while it shows`() {
        GlobalContext.get().get<SettingsStore>().update { it.copy(lock = true) }
        val biometrics = compose.activity.getSystemService(BiometricManager::class.java)
        Shadow.extract<ShadowBiometricManager>(biometrics).setAuthenticatorType(BIOMETRIC_STRONG or DEVICE_CREDENTIAL)
        var shown by mutableStateOf(true)
        compose.activity.setContent {
            AppTheme(darkTheme = false, dynamicColor = false) {
                if (shown) with(compose.activity) { Locked { Text("Inside") } }
            }
        }
        compose.waitForIdle()
        compose.onNodeWithText("Contacts is locked").assertExists()
        assertTrue(secure())
        shown = false
        compose.waitForIdle()
        assertFalse(secure())
    }
}
