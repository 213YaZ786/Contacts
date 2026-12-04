package com.yaz.contacts.screenshot

import android.Manifest
import android.accounts.Account
import android.accounts.AccountManager
import android.content.SyncAdapterType
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_STRONG
import android.hardware.biometrics.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import android.os.Looper
import android.provider.ContactsContract
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.unit.TextUnit
import androidx.lifecycle.Lifecycle
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.yaz.contacts.core.contacts.Contact
import com.yaz.contacts.core.contacts.SortOrder
import com.yaz.contacts.core.security.AppLock
import com.yaz.contacts.data.contacts.ContactWriter
import com.yaz.contacts.data.contacts.Trash
import com.yaz.contacts.data.settings.Settings
import com.yaz.contacts.data.settings.SettingsStore
import com.yaz.contacts.data.settings.ThemeMode
import com.yaz.contacts.feature.edit.EditorScreen
import com.yaz.contacts.feature.list.ListScreen
import com.yaz.contacts.feature.main.Locked
import com.yaz.contacts.hideWhenAsked
import com.yaz.contacts.ui.glass.GlassLook
import com.yaz.contacts.ui.glass.LocalGlass
import com.yaz.contacts.ui.glass.rememberGlassLook
import com.yaz.contacts.ui.theme.AppSurface
import com.yaz.contacts.ui.theme.AppTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.GlobalContext
import org.robolectric.Robolectric
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowBiometricManager
import org.robolectric.shadows.ShadowContentResolver
import org.robolectric.shadows.ShadowSystemClock
import java.io.File
import java.time.Duration

/**
 * Every setting of Contacts turned one way, then the other, and its effect read where the user meets it (requests.md
 * point 10: "a feature only if it can be turned off; every setting tested both ways"). The screens are the app's own,
 * drawn on the rule's activity with the stores from ScreenshotBase's Koin and the store changed in between, as
 * ScreenSecurityTest does; a screen found by its text as Frontr's SettingsScreenshotTest taps a node found by its text
 * https://github.com/213YaZ786/Frontr/blob/main/app/src/test/java/com/frontr/app/screenshot/SettingsScreenshotTest.kt
 * and settled as Compose's testing guide does (https://developer.android.com/develop/ui/compose/testing/apis).
 * Android's accounts through Robolectric's ShadowAccountManager and ShadowContentResolver.setSyncAdapterTypes
 * (https://github.com/robolectric/robolectric/blob/master/shadows/framework/src/main/java/org/robolectric/shadows/ShadowContentResolver.java),
 * the clock moved by ShadowSystemClock.advanceBy
 * (https://github.com/robolectric/robolectric/blob/master/shadows/framework/src/main/java/org/robolectric/shadows/ShadowSystemClock.java).
 * updates is left out: its two sides are the update kit's own tests (core/update), and Settings shows it only while
 * the app updates itself.
 */
@RunWith(AndroidJUnit4::class)
@Config(application = android.app.Application::class, sdk = [36])
class SettingsBothWaysTest : ScreenshotBase() {

    @Before
    fun allowContacts() {
        shadowOf(compose.activity.application).grantPermissions(Manifest.permission.READ_CONTACTS, Manifest.permission.WRITE_CONTACTS)
        RuntimeEnvironment.setQualifiers("w411dp-h914dp-420dpi")
    }

    // AppLock is held in memory for the process: what a test opened is closed again.
    @After
    fun closeTheLock() {
        appLockOpen().value = false
    }

    private fun store(): SettingsStore = GlobalContext.get().get()

    private fun change(transform: (Settings) -> Settings) {
        store().update(transform)
        compose.waitForIdle()
    }

    private fun shows(text: String): Boolean = compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

    private fun top(text: String): Float = compose.onAllNodesWithText(text).onFirst().fetchSemanticsNode().boundsInRoot.top

    private fun list(people: List<Contact>) {
        compose.activity.setContent {
            AppTheme(darkTheme = false, dynamicColor = false) {
                ListScreen(onOpen = {}, onOpenPrivate = {}, onMakeMe = {}, onOpenSettings = {}, onOpenTidy = {}, all = people)
            }
        }
        compose.waitForIdle()
    }

    // The list's names: "Joëlle Martin", then "Martin, Joëlle".
    @Test
    fun lastNameFirst() {
        list(People.everyone)
        change { it.copy(lastNameFirst = false) }
        assertTrue(shows("Joëlle Martin"))
        assertFalse(shows("Martin, Joëlle"))
        change { it.copy(lastNameFirst = true) }
        assertTrue(shows("Martin, Joëlle"))
        assertFalse(shows("Joëlle Martin"))
    }

    // By first name Kenji comes before Lukas; by last name Schneider before Watanabe.
    @Test
    fun sortOrder() {
        list(People.others)
        change { it.copy(sortOrder = SortOrder.FIRST_NAME) }
        assertTrue(top("Kenji Watanabe") < top("Lukas Schneider"))
        change { it.copy(sortOrder = SortOrder.LAST_NAME) }
        assertTrue(top("Lukas Schneider") < top("Kenji Watanabe"))
    }

    // Valentina is saved in a Google account, the others on the phone: each account shows its own, none chosen all.
    @Test
    fun shownAccounts() {
        val google = "com.google/a@example.org"
        list(People.others.mapIndexed { i, c -> c.copy(accounts = setOf(if (i == 0) google else "")) })
        change { it.copy(shownAccounts = setOf(google)) }
        assertTrue(shows("Valentina Ivanova"))
        assertFalse(shows("Kenji Watanabe"))
        change { it.copy(shownAccounts = setOf("")) }
        assertFalse(shows("Valentina Ivanova"))
        assertTrue(shows("Kenji Watanabe"))
        change { it.copy(shownAccounts = emptySet()) }
        assertTrue(shows("Valentina Ivanova"))
        assertTrue(shows("Kenji Watanabe"))
    }

    // Lukas has an email and no number.
    @Test
    fun onlyWithNumbers() {
        list(People.others)
        change { it.copy(onlyWithNumbers = true) }
        assertFalse(shows("Lukas Schneider"))
        assertTrue(shows("Kenji Watanabe"))
        change { it.copy(onlyWithNumbers = false) }
        assertTrue(shows("Lukas Schneider"))
    }

    // A contact deleted 10 days ago stays in a 30 days trash and leaves a 7 days one; one deleted yesterday stays in
    // both. The trash's files are named by the time of deletion (Trash.delete), the clock is ScreenshotBase's.
    @Test
    fun trashDays() {
        val day = 24L * 3600 * 1000
        val context = compose.activity.applicationContext
        val trash = Trash(context, ContactWriter(context))
        val dir = File(context.filesDir, "trash")
        dir.listFiles().orEmpty().forEach { it.delete() }
        val tenDays = File(dir, "${FIXED_NOW - 10 * day}-a").apply { writeBytes(byteArrayOf(1)) }
        val yesterday = File(dir, "${FIXED_NOW - day}-b").apply { writeBytes(byteArrayOf(1)) }
        runBlocking { trash.load(30) }
        assertTrue(tenDays.exists())
        assertTrue(yesterday.exists())
        runBlocking { trash.load(7) }
        assertFalse(tenDays.exists())
        assertTrue(yesterday.exists())
    }

    private fun allowUnlock() {
        val biometrics = compose.activity.getSystemService(BiometricManager::class.java)
        Shadow.extract<ShadowBiometricManager>(biometrics).setAuthenticatorType(BIOMETRIC_STRONG or DEVICE_CREDENTIAL)
    }

    @Suppress("UNCHECKED_CAST")
    private fun appLockOpen(): MutableStateFlow<Boolean> =
        AppLock::class.java.getDeclaredField("_open").apply { isAccessible = true }.get(null) as MutableStateFlow<Boolean>

    private fun locked() {
        compose.activity.setContent {
            AppTheme(darkTheme = false, dynamicColor = false) {
                with(compose.activity) { Locked { Text("Inside") } }
            }
        }
        compose.waitForIdle()
    }

    // Off: the app opens straight away; on: the lock screen, nothing behind it.
    @Test
    fun lock() {
        allowUnlock()
        change { it.copy(lock = false) }
        locked()
        assertTrue(shows("Inside"))
        assertFalse(shows("Contacts is locked"))
        change { it.copy(lock = true) }
        assertTrue(shows("Contacts is locked"))
        assertFalse(shows("Inside"))
    }

    // Unlocked, then away 30 seconds: still open with "1 minute after you leave", locked with "As soon as you leave".
    @Test
    fun lockAfterSeconds() {
        allowUnlock()
        change { it.copy(lock = true, lockAfterSeconds = 60) }
        appLockOpen().value = true
        AppLock.leave()
        ShadowSystemClock.advanceBy(Duration.ofSeconds(30))
        locked()
        assertTrue(shows("Inside"))
        val scenario = compose.activityRule.scenario
        scenario.moveToState(Lifecycle.State.STARTED)
        ShadowSystemClock.advanceBy(Duration.ofSeconds(30))
        change { it.copy(lockAfterSeconds = 0) }
        scenario.moveToState(Lifecycle.State.RESUMED)
        compose.waitForIdle()
        assertTrue(shows("Contacts is locked"))
        assertFalse(shows("Inside"))
    }

    /** Records what the app asks of the recent apps screen. */
    class RecentsActivity : ComponentActivity() {
        val asked = mutableListOf<Boolean>()
        override fun setRecentsScreenshotEnabled(enabled: Boolean) {
            asked += enabled
        }
    }

    // On: the recent apps screen gets no picture of the app; off: it does.
    @Test
    fun hideInRecents() {
        val activity = Robolectric.buildActivity(RecentsActivity::class.java).setup().get()
        store().update { it.copy(hideInRecents = true) }
        hideWhenAsked(activity, store())
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(false, activity.asked.last())
        store().update { it.copy(hideInRecents = false) }
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(true, activity.asked.last())
        store().update { it.copy(hideInRecents = true) }
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(false, activity.asked.last())
    }

    private class Seen(var scheme: ColorScheme? = null, var glass: GlassLook? = null, var body: TextUnit = TextUnit.Unspecified)

    // The app's own frame, AppSurface, as MainActivity draws every window in it: what it hands the screens.
    private fun surface(): Seen {
        val seen = Seen()
        compose.activity.setContent {
            with(compose.activity) {
                AppSurface {
                    val scheme = MaterialTheme.colorScheme
                    val glass = LocalGlass.current
                    val body = MaterialTheme.typography.bodyLarge.fontSize
                    SideEffect {
                        seen.scheme = scheme
                        seen.glass = glass
                        seen.body = body
                    }
                }
            }
        }
        compose.waitForIdle()
        return seen
    }

    // Light gives a light ground, Dark a dark one, whatever the system.
    @Test
    fun themeMode() {
        val seen = surface()
        change { it.copy(themeMode = ThemeMode.LIGHT) }
        assertTrue(seen.scheme!!.background.luminance() > 0.5f)
        change { it.copy(themeMode = ThemeMode.DARK) }
        assertTrue(seen.scheme!!.background.luminance() < 0.5f)
    }

    // At night the ground turns black, and back; by day it changes nothing.
    @Test
    fun pureBlack() {
        val seen = surface()
        change { it.copy(themeMode = ThemeMode.DARK, pureBlack = true) }
        assertEquals(Color.Black, seen.scheme!!.background)
        change { it.copy(pureBlack = false) }
        assertNotEquals(Color.Black, seen.scheme!!.background)
        change { it.copy(themeMode = ThemeMode.LIGHT, pureBlack = true) }
        assertNotEquals(Color.Black, seen.scheme!!.background)
    }

    // Off: no glass look reaches the controls, so GlassSwitch, BoldButton and the panes draw Material's own; on: back.
    @Test
    fun glass() {
        val seen = surface()
        change { it.copy(glass = false) }
        assertNull(seen.glass)
        change { it.copy(glass = true) }
        assertNotNull(seen.glass)
    }

    // Every text style grows by the step chosen, and comes back.
    @Test
    fun textScale() {
        val seen = surface()
        change { it.copy(textScale = 1f) }
        val normal = seen.body.value
        change { it.copy(textScale = 1.3f) }
        assertEquals(normal * 1.3f, seen.body.value, 0.01f)
        change { it.copy(textScale = 1f) }
        assertEquals(normal, seen.body.value, 0.01f)
    }

    // A Google account that syncs contacts beside the phone itself: a new contact goes to the one chosen.
    @Test
    fun defaultAccount() {
        val context = compose.activity.applicationContext
        ShadowContentResolver.setSyncAdapterTypes(arrayOf(SyncAdapterType(ContactsContract.AUTHORITY, "com.google", true, true)))
        shadowOf(AccountManager.get(context)).addAccount(Account("a@example.org", "com.google"))
        // Never chosen: the first account that syncs, so the contact is backed up.
        store().update { it.copy(defaultAccount = null) }
        editor(0)
        assertTrue(shows("Saved in Google, a@example.org"))
        store().update { it.copy(defaultAccount = "") }
        editor(1)
        assertTrue(shows("Saved in This phone"))
        assertFalse(shows("Saved in Google, a@example.org"))
        store().update { it.copy(defaultAccount = "com.google/a@example.org") }
        editor(2)
        assertTrue(shows("Saved in Google, a@example.org"))
        assertFalse(shows("Saved in This phone"))
    }

    // The editor of a new contact, its clock moved by hand as EditorAnswerTest does (a field's cursor never rests).
    // A key per opening, as ScreenshotBase's Frame: the activity keeps its composition, so the editor reads the
    // account again only as a new one.
    private fun editor(opening: Int) {
        compose.mainClock.autoAdvance = false
        compose.activity.setContent {
            AppTheme(darkTheme = false, dynamicColor = false) {
                val look = rememberGlassLook(MaterialTheme.colorScheme, true, quiet = true)
                androidx.compose.runtime.CompositionLocalProvider(LocalGlass provides look) {
                    androidx.compose.runtime.key(opening) {
                        EditorScreen(contactId = null, prefill = null, onClose = {}, onSaved = {})
                    }
                }
            }
        }
        repeat(10) {
            compose.mainClock.advanceTimeBy(100)
            shadowOf(Looper.getMainLooper()).idle()
        }
    }
}
