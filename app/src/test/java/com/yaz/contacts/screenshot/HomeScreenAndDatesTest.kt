package com.yaz.contacts.screenshot

import android.Manifest
import android.content.ComponentName
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.database.Cursor
import android.database.MatrixCursor
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Looper
import android.os.SystemClock
import android.provider.CalendarContract
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds.Event
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import com.yaz.contacts.core.contacts.Contact
import com.yaz.contacts.core.contacts.Dates
import com.yaz.contacts.core.contacts.Details
import com.yaz.contacts.core.contacts.EventDate
import com.yaz.contacts.core.contacts.Labelled
import com.yaz.contacts.core.dial.Numbers
import com.yaz.contacts.core.handoff.Shortcuts
import com.yaz.contacts.data.contacts.ContactStore
import com.yaz.contacts.data.contacts.PrivateBook
import com.yaz.contacts.feature.contact.ContactScreen
import com.yaz.contacts.feature.contact.PrivateScreen
import com.yaz.contacts.feature.contact.remindIntent
import com.yaz.contacts.feature.list.ForYouPage
import com.yaz.contacts.navigation.ReadableScroll
import com.yaz.contacts.ui.glass.LocalGlass
import com.yaz.contacts.ui.glass.glassGround
import com.yaz.contacts.ui.glass.rememberGlassLook
import com.yaz.contacts.ui.icon.AppIcons
import com.yaz.contacts.ui.theme.AnswerGreen
import com.yaz.contacts.ui.theme.AppTheme
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.math.hypot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.GlobalContext
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowToast

/**
 * A person on the home screen as a call or a message, and their dates: opened in the calendar, remembered every year,
 * anniversaries in For you's week. Written as LongPressMenuTest writes the page's tests (the real pages drawn in
 * ScreenshotBase's frame, rows held as a finger does, the menu's and dialog's rows found in their own window), the
 * pinned shortcut read back from ShortcutManager.
 * not ported: favorites, favoriteCardOpensThePersonsMenu, aSecondNumberCanBecomeTheDefault,
 * theDefaultNumberCanBeCleared, anEmailSendsAndCopies, anAddressOpensInMapsAndCopies, aNoteOnlyCopies,
 * aTapOpensNoMenu (in app/src/test/java/com/yaz/contacts/screenshot/LongPressMenuTest.kt#LongPressMenuTest)
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = android.app.Application::class, sdk = [36], qualifiers = "w411dp-h914dp-420dpi")
class HomeScreenAndDatesTest : ScreenshotBase() {

    private val second = "+33140000000"
    private val name = People.longName.name

    // The colours of the frame the page is drawn in, for the shortcut's icon.
    private var surface = 0
    private var primary = 0

    /** One date of each kind, counted from FIXED_NOW (3 December 2026). */
    private val dates = People.arabicDetails.copy(
        events = listOf(
            Labelled(rowId = 31, kind = Event.TYPE_BIRTHDAY, value = "1990-03-12"),
            Labelled(rowId = 32, kind = Event.TYPE_ANNIVERSARY, value = "--12-03"),
            Labelled(rowId = 33, kind = Event.TYPE_OTHER, value = "2019-01-15"),
            Labelled(rowId = 34, kind = Event.TYPE_CUSTOM, value = "1996-02-29", custom = "First met"),
            Labelled(rowId = 35, kind = Event.TYPE_OTHER, value = "--05-20"),
            Labelled(rowId = 36, kind = Event.TYPE_ANNIVERSARY, value = "2016-06-05")
        )
    )

    @Before
    fun allowContacts() {
        shadowOf(compose.activity.application).grantPermissions(Manifest.permission.READ_CONTACTS, Manifest.permission.WRITE_CONTACTS)
    }

    // ScreenshotBase's frame: AppSurface's theme, the quiet glass look and its ground, the readable column
    // ([readable] false for For you, a lazy list of its own).
    private fun show(readable: Boolean = true, body: @Composable () -> Unit) {
        compose.activity.setContent {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                AppTheme(darkTheme = false, dynamicColor = false) {
                    surface = MaterialTheme.colorScheme.surface.toArgb()
                    primary = MaterialTheme.colorScheme.primary.toArgb()
                    val look = rememberGlassLook(MaterialTheme.colorScheme, true, quiet = true)
                    CompositionLocalProvider(LocalGlass provides look, LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
                        Box(Modifier.fillMaxSize().glassGround(look, MaterialTheme.colorScheme.background)) {
                            if (readable) ReadableScroll { body() } else body()
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    private fun page(details: Details = People.longDetails) =
        show { ContactScreen(id = details.id, onBack = {}, onEdit = {}, onDeleted = {}, shown = details) }

    // A row of the open menu or dialog: each is a window of its own, the only one with a dialog above it.
    private fun inMenu(label: String) = compose.onNode(hasText(label) and hasClickAction() and hasAnyAncestor(isDialog()))

    private fun menuShows(label: String) =
        compose.onAllNodes(hasText(label) and hasAnyAncestor(isDialog())).fetchSemanticsNodes().isNotEmpty()

    // The node of [text] that takes a long press, in the page in view.
    private fun shown(text: String, substring: Boolean = false): SemanticsNodeInteraction {
        val width = compose.onRoot().fetchSemanticsNode().size.width
        val all = compose.onAllNodes(hasText(text, substring = substring) and SemanticsMatcher.keyIsDefined(SemanticsActions.OnLongClick))
        val i = all.fetchSemanticsNodes().indexOfFirst { it.positionInRoot.x < width && it.positionInRoot.x + it.size.width > 0f }
        return all[i]
    }

    private fun hold(node: SemanticsNodeInteraction) {
        node.performScrollTo()
        node.performTouchInput { longClick() }
        compose.waitForIdle()
    }

    private fun press(node: SemanticsNodeInteraction) {
        node.performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
    }

    private fun app() = shadowOf(compose.activity.application)

    private fun started(): Intent? = app().nextStartedActivity

    private fun pinned(): List<ShortcutInfo> = compose.activity.getSystemService(ShortcutManager::class.java).pinnedShortcuts

    // A messaging app on the phone, which Reach.canMessage looks for.
    private fun messagingApp() {
        val component = ComponentName("org.example.messaging", "org.example.messaging.Write")
        val packages = shadowOf(compose.activity.packageManager)
        packages.addActivityIfNotPresent(component)
        packages.addIntentFilterForActivity(component, IntentFilter(Intent.ACTION_SENDTO).apply {
            addCategory(Intent.CATEGORY_DEFAULT)
            addDataScheme("smsto")
        })
    }

    // "Add to the home screen", then the choice [what].
    private fun add(what: String) {
        press(compose.onNodeWithText("Add to the home screen").apply { performScrollTo() })
        press(inMenu(what))
    }

    private fun thePinned(): ShortcutInfo {
        compose.waitUntil(5_000) { pinned().isNotEmpty() }
        return pinned().single()
    }

    private fun assertDirect(info: ShortcutInfo, action: String, scheme: String, number: String, label: String) {
        val intent = info.intent!!
        assertEquals(action, intent.action)
        assertEquals(scheme, intent.data!!.scheme)
        assertEquals(number, intent.data!!.schemeSpecificPart)
        // Straight to the phone or the messaging app: no activity of ours named, none started.
        assertNull(intent.component)
        assertNull(intent.`package`)
        assertEquals(Intent.FLAG_ACTIVITY_CLEAR_TOP, intent.flags)
        assertEquals("Marie-Christine", info.shortLabel.toString())
        assertEquals(label.take(40), info.longLabel.toString())
        assertEquals(action + "lookup1" + Uri.fromParts(scheme, number, null).toString().hashCode(), info.id)
        assertNull(started())
    }

    // The icon given to the launcher (both getters are hidden from apps, not from the test).
    private fun iconOf(info: ShortcutInfo): Bitmap {
        val icon = ShortcutInfo::class.java.getMethod("getIcon").invoke(info) as Icon
        return Icon::class.java.getMethod("getBitmap").invoke(icon) as Bitmap
    }

    // The face is kept, its colour at the top; over it the badge at the top right, the action's glyph in [tint].
    private fun assertBadge(icon: Bitmap, tint: Int) {
        assertEquals(432, icon.width)
        assertEquals(primary, icon.getPixel(216, 40))
        assertEquals(surface, icon.getPixel(224, 128))
        assertTrue((230..278).any { x -> (104..152).any { y -> icon.getPixel(x, y) == tint } })
    }

    @Test
    fun aCallOnTheHomeScreenDialsTheNumberPickedAtOnce() {
        app().grantPermissions(Manifest.permission.CALL_PHONE)
        page()
        add("Call")
        // Two numbers: which one is asked, nothing pinned yet.
        assertTrue(pinned().isEmpty())
        press(inMenu(Numbers.format(compose.activity, second)))
        val info = thePinned()
        assertDirect(info, Intent.ACTION_CALL, "tel", second, "Call $name")
        assertBadge(iconOf(info), AnswerGreen.toArgb())
    }

    @Test
    fun aMessageOnTheHomeScreenOpensTheConversation() {
        messagingApp()
        page()
        add("Message")
        press(inMenu(Numbers.format(compose.activity, second)))
        val info = thePinned()
        assertDirect(info, Intent.ACTION_SENDTO, "smsto", second, "Message $name")
        assertBadge(iconOf(info), primary)
    }

    @Test
    fun theirPageOnTheHomeScreenOpensAsBefore() {
        page()
        add("Their page")
        val info = thePinned()
        assertEquals("contact-" + "lookup1".hashCode(), info.id)
        assertEquals(Intent.ACTION_VIEW, info.intent!!.action)
        assertEquals(ContactsContract.Contacts.getLookupUri(1, "lookup1"), info.intent!!.data)
        assertEquals("com.yaz.contacts.HandOffActivity", info.intent!!.component!!.className)
    }

    @Test
    fun refusedCallsLeaveTheNumberReadyInThePhoneApp() {
        page()
        add("Call")
        press(inMenu(Numbers.format(compose.activity, second)))
        compose.waitForIdle()
        val asked = shadowOf(compose.activity).lastRequestedPermission
        assertEquals(listOf(Manifest.permission.CALL_PHONE), asked.requestedPermissions.toList())
        assertTrue(pinned().isEmpty())
        compose.runOnUiThread {
            compose.activity.onRequestPermissionsResult(asked.requestCode, asked.requestedPermissions, intArrayOf(PackageManager.PERMISSION_DENIED))
        }
        assertEquals(Intent.ACTION_DIAL, thePinned().intent!!.action)
    }

    // The pinned shortcut read back as Robolectric's own test of a new one reads it.
    // https://github.com/robolectric/robolectric/blob/master/robolectric/src/test/java/org/robolectric/shadows/ShadowShortcutManagerTest.java#testPinningNewShortcut
    @Test
    fun withoutANumberTheirPageIsPinnedAtOnce() {
        messagingApp()
        page(People.longDetails.copy(phones = emptyList()))
        press(compose.onNodeWithText("Add to the home screen").apply { performScrollTo() })
        // Nothing to choose: no dialog.
        assertTrue(compose.onAllNodes(isDialog()).fetchSemanticsNodes().isEmpty())
        val info = thePinned()
        assertEquals("contact-" + "lookup1".hashCode(), info.id)
        assertEquals(Intent.ACTION_VIEW, info.intent!!.action)
    }

    /** The contacts' store with one person, renamed or gone at will, answering as EditorFormTest's TwoAccounts does. */
    class OnePerson : EditorFormTest.Writes() {
        @Volatile var name: String? = "Ada"
        override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor {
            val columns = projection ?: arrayOf("_id")
            val rows = MatrixCursor(columns)
            val shown = name
            if (uri.pathSegments.firstOrNull() == "contacts" && shown != null) {
                val row = mapOf(ContactsContract.Contacts._ID to 1L, ContactsContract.Contacts.LOOKUP_KEY to "lookup1", ContactsContract.Contacts.DISPLAY_NAME_PRIMARY to shown)
                rows.addRow(columns.map { row[it] })
            }
            return rows
        }
    }

    private fun bookOf(book: OnePerson, name: String?, store: ContactStore) {
        book.name = name
        kotlinx.coroutines.runBlocking { Shortcuts.updatePinned(compose.activity, store) }
    }

    // A person changed after they were pinned: their page and their call are drawn again under the same id, so the home
    // screen's own icons change; gone, their page says so and the call stays; back, the page works again. As the model's
    // test sets the resolver and the pinned shortcuts and asks for an update.
    // https://raw.githubusercontent.com/LineageOS/android_packages_apps_Contacts/lineage-23.0/src/com/android/contacts/DynamicShortcuts.java#updatePinned
    @Test
    fun aPinnedPersonFollowsTheirContact() {
        app().grantPermissions(Manifest.permission.CALL_PHONE)
        page()
        add("Their page")
        val pageId = thePinned().id
        add("Call")
        press(inMenu(Numbers.format(compose.activity, second)))
        compose.waitUntil(5_000) { pinned().size == 2 }
        val callId = pinned().single { it.id != pageId }.id
        fun shortcut(id: String) = pinned().single { it.id == id }
        assertEquals("Marie-Christine", shortcut(pageId).shortLabel.toString())

        val book = Robolectric.setupContentProvider(OnePerson::class.java, ContactsContract.AUTHORITY)
        val store = ContactStore(compose.activity, kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Default))
        bookOf(book, "Ada", store)
        assertEquals(setOf(pageId, callId), pinned().map { it.id }.toSet())
        assertEquals("Ada", shortcut(pageId).shortLabel.toString())
        assertEquals("Call Ada", shortcut(callId).longLabel.toString())
        assertEquals(second, shortcut(callId).intent!!.data!!.schemeSpecificPart)
        assertBadge(iconOf(shortcut(callId)), AnswerGreen.toArgb())

        // Robolectric 4.18 keeps a disabled shortcut apart and refuses to pin it again, as Android does, but does not mark
        // it: its FLAG_DISABLED (1 shl 6) is set here as its next version sets it.
        // https://raw.githubusercontent.com/robolectric/robolectric/master/shadows/framework/src/main/java/org/robolectric/shadows/ShadowShortcutManager.java#disableShortcuts
        val manager = compose.activity.getSystemService(ShortcutManager::class.java)
        fun disabled(id: String) = runCatching { manager.requestPinShortcut(shortcut(id), null) }.isFailure
        bookOf(book, null, store)
        assertTrue("A page of nobody", disabled(pageId))
        assertTrue("A call that still works, disabled", !disabled(callId))
        ShortcutInfo::class.java.getMethod("addFlags", Int::class.javaPrimitiveType).invoke(shortcut(pageId), 1 shl 6)

        // Drawn again from what the last update kept, not from the first pin.
        bookOf(book, "Ada Lovelace", store)
        assertTrue("Back, still disabled", !disabled(pageId))
        assertEquals("Ada Lovelace", shortcut(pageId).shortLabel.toString())
    }

    // The contacts read, then changed by anyone: each time the faces on screen are told to read their photo again.
    // https://github.com/robolectric/robolectric/blob/master/robolectric/src/test/java/org/robolectric/shadows/ShadowContentResolverTest.java#shouldRegisterContentObservers
    @Test
    fun theFacesAreReadAgainWithTheContacts() {
        Robolectric.setupContentProvider(OnePerson::class.java, ContactsContract.AUTHORITY)
        val store = ContactStore(compose.activity, kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Default))
        fun after(before: Int, what: String) = compose.waitUntil(what, 5_000) {
            shadowOf(Looper.getMainLooper()).idle()
            com.yaz.contacts.ui.component.ContactPhotoManager.refreshes > before
        }
        val start = com.yaz.contacts.ui.component.ContactPhotoManager.refreshes
        store.refresh()
        after(start, "Not read again with the contacts")
        val read = com.yaz.contacts.ui.component.ContactPhotoManager.refreshes
        compose.activity.contentResolver.notifyChange(ContactsContract.Contacts.CONTENT_URI, null)
        after(read, "Not read again when a contact changes")
    }

    // The choices over the page, drawn as LongPressMenuScreenshotTest draws a menu (a dialog is a window of its own).
    @Test
    fun addToTheHomeScreenPictures() {
        messagingApp()
        val ask = { press(compose.onNodeWithText("Add to the home screen").apply { performScrollTo() }) }
        val body: @Composable () -> Unit = { ContactScreen(id = 1, onBack = {}, onEdit = {}, onDeleted = {}, shown = People.longDetails) }
        capture("contact_add_home", interact = ask, window = true, body = body)
        captureEdge("contact_add_home", interact = ask, window = true, body = body)
    }

    // The pinned icons as a launcher cuts them: the adaptive icon's 108 dp seen through a circle of 72 dp, what must be
    // whole kept inside the 66 dp safe circle. A monogram, then a photo that is no face (a plain shape); the call, then
    // under it the message. The badge leaves every initial whole, one letter or two wide ones.
    // https://developer.android.com/develop/ui/views/launch/icon_design_adaptive
    // https://github.com/takahirom/roborazzi/blob/main/README.md
    @OptIn(ExperimentalRoborazziApi::class)
    @Test
    fun pinnedIconsPicture() {
        page()
        val photo = Bitmap.createBitmap(432, 432, Bitmap.Config.ARGB_8888)
        Canvas(photo).apply {
            drawColor(0xFF8D6E63.toInt())
            val hill = Path().apply { moveTo(0f, 432f); lineTo(216f, 120f); lineTo(432f, 432f); close() }
            drawPath(hill, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFD7CCC8.toInt() })
        }
        val actions = listOf(AppIcons.Call to AnswerGreen.toArgb(), AppIcons.Message to primary)

        listOf("" to People.longDetails, "M" to People.longDetails, "MW" to People.longDetails).forEach { (letters, details) ->
            val face = Shortcuts.face(null, details.copy(look = details.look.copy(letters = letters)), primary)
            actions.forEach { (glyph, tint) -> assertBadgeOnPlainGround(face, Shortcuts.generatePhoneNumberIcon(face, glyph, surface, tint)) }
        }

        // Each icon cut to the launcher's circle (72 dp, 288 px), on a grey the white badge and the faces stand out on.
        val sheet = Bitmap.createBitmap(2 * 320, 2 * 320, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(sheet)
        canvas.drawColor(0xFF9E9E9E.toInt())
        listOf(Shortcuts.face(null, People.longDetails, primary), Shortcuts.face(photo, People.longDetails, primary)).forEachIndexed { column, face ->
            actions.forEachIndexed { row, (glyph, tint) ->
                val x = 160f + 320 * column
                val y = 160f + 320 * row
                canvas.save()
                canvas.clipPath(Path().apply { addCircle(x, y, 144f, Path.Direction.CW) })
                canvas.drawBitmap(Shortcuts.generatePhoneNumberIcon(face, glyph, surface, tint), x - 216, y - 216, null)
                canvas.restore()
            }
        }
        sheet.captureRoboImage("src/test/screenshots/shortcut_icons.png", RoborazziOptions(compareOptions = RoborazziOptions.CompareOptions(changeThreshold = 0f)))
    }

    // What the badge changed: all inside the safe circle (33 dp, 132 px), and only the face's plain colour, no letter.
    // https://developer.android.com/develop/ui/views/launch/icon_design_adaptive
    private fun assertBadgeOnPlainGround(face: Bitmap, icon: Bitmap) {
        var changed = 0
        for (x in 0 until 432) for (y in 0 until 432) {
            if (face.getPixel(x, y) == icon.getPixel(x, y)) continue
            changed++
            assertTrue("Outside the safe circle at $x, $y", hypot(x + 0.5 - 216, y + 0.5 - 216) <= 133.0)
            assertEquals("A letter under the badge at $x, $y", primary, face.getPixel(x, y))
        }
        assertTrue("No badge", changed > 1000)
    }

    private fun spoken(value: String) = Dates.spoken(Dates.parse(value)!!)

    // The day the calendar was opened at.
    private fun opened(intent: Intent): LocalDate {
        assertEquals(Intent.ACTION_VIEW, intent.action)
        assertEquals(CalendarContract.AUTHORITY, intent.data!!.authority)
        assertEquals("time", intent.data!!.pathSegments.first())
        return Instant.ofEpochMilli(intent.data!!.lastPathSegment!!.toLong()).atZone(ZoneOffset.UTC).toLocalDate()
    }

    // As the model: the coming day for a birthday, an anniversary and a date with no year, else the date itself.
    // https://raw.githubusercontent.com/LineageOS/android_packages_apps_Contacts/lineage-24.0/src/com/android/contacts/quickcontact/QuickContactActivity.java#L1666-L1681
    @Test
    fun aDateRowOpensTheCalendarAtTheDayTheModelOpens() {
        page(dates)
        listOf(
            "1990-03-12" to LocalDate.of(2027, 3, 12),
            "--12-03" to LocalDate.of(2026, 12, 3),
            "2016-06-05" to LocalDate.of(2027, 6, 5),
            "2019-01-15" to LocalDate.of(2019, 1, 15),
            "1996-02-29" to LocalDate.of(1996, 2, 29),
            "--05-20" to LocalDate.of(2027, 5, 20)
        ).forEach { (value, day) ->
            press(shown(spoken(value)).apply { performScrollTo() })
            assertEquals(value, day, opened(started()!!))
        }
    }

    @Test
    fun remindMeEveryYearFillsInAYearlyEvent() {
        page(dates)
        listOf(
            Triple("1990-03-12", "Birthday of ${People.arabic.name}", LocalDate.of(2027, 3, 12)),
            Triple("--12-03", "Anniversary of ${People.arabic.name}", LocalDate.of(2026, 12, 3)),
            Triple("1996-02-29", "First met", LocalDate.of(2027, 2, 28))
        ).forEach { (value, title, day) ->
            hold(shown(spoken(value)))
            press(inMenu("Remind me every year"))
            compose.waitUntil(5_000) { app().peekNextStartedActivity() != null }
            val intent = started()!!
            assertEquals(Intent.ACTION_INSERT, intent.action)
            assertEquals(CalendarContract.Events.CONTENT_URI, intent.data)
            assertEquals(title, intent.getStringExtra(CalendarContract.Events.TITLE))
            val rule = if (value.endsWith("02-29")) "FREQ=YEARLY;BYMONTH=2;BYMONTHDAY=-1" else "FREQ=YEARLY"
            assertEquals(rule, intent.getStringExtra(CalendarContract.Events.RRULE))
            assertTrue(intent.getBooleanExtra(CalendarContract.EXTRA_EVENT_ALL_DAY, false))
            val noon = day.atTime(12, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
            assertEquals(noon, intent.getLongExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, 0L))
            assertEquals(noon, intent.getLongExtra(CalendarContract.EXTRA_EVENT_END_TIME, 0L))
        }
    }

    // Every year on February's last day (RFC 5545 3.3.10, BYMONTHDAY=-1), from the coming February's: asked in a
    // common year and in a leap year, before 29 February, on it and after.
    // https://www.rfc-editor.org/rfc/rfc5545.txt
    @Test
    fun aTwentyNinthOfFebruaryIsRememberedEveryYear() {
        listOf(
            LocalDate.of(2027, 1, 31) to LocalDate.of(2027, 2, 28),
            LocalDate.of(2027, 3, 5) to LocalDate.of(2028, 2, 29),
            LocalDate.of(2028, 1, 31) to LocalDate.of(2028, 2, 29),
            LocalDate.of(2028, 2, 29) to LocalDate.of(2028, 2, 29),
            LocalDate.of(2028, 3, 1) to LocalDate.of(2029, 2, 28)
        ).forEach { (today, start) ->
            assertTrue(SystemClock.setCurrentTimeMillis(today.atTime(9, 0).toInstant(ZoneOffset.UTC).toEpochMilli()))
            val intent = remindIntent("Birthday of $name", EventDate(1996, 2, 29))
            val begin = intent.getLongExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, 0L)
            assertEquals("$today", start, Instant.ofEpochMilli(begin).atZone(ZoneOffset.UTC).toLocalDate())
            assertEquals("FREQ=YEARLY;BYMONTH=2;BYMONTHDAY=-1", intent.getStringExtra(CalendarContract.Events.RRULE))
        }
    }

    @Test
    fun aPrivatePersonIsNeverNamedToTheCalendar() {
        show {
            PrivateScreen(id = "p1", onBack = {}, onPublic = {}, shown = listOf(PrivateBook.Person(id = "p1", details = dates, at = FIXED_NOW)))
        }
        hold(shown(spoken("1990-03-12")))
        assertTrue(menuShows("Copy"))
        assertTrue(!menuShows("Remind me every year"))
    }

    @Test
    fun withoutACalendarAppADateSaysSo() {
        page(dates)
        app().checkActivities(true)
        press(shown(spoken("1990-03-12")).apply { performScrollTo() })
        assertEquals("No calendar app", ShadowToast.getTextOfLatestToast())
        ShadowToast.reset()
        hold(shown(spoken("1990-03-12")))
        press(inMenu("Remind me every year"))
        compose.waitUntil(5_000) { ShadowToast.getTextOfLatestToast() != null }
        assertEquals("No calendar app", ShadowToast.getTextOfLatestToast())
    }

    private fun forYou(people: List<Contact>) = show(readable = false) {
        ForYouPage(people, lately = emptyList(), me = null, onMe = {}, lastFirst = false, padding = PaddingValues(), onOpen = {}, state = rememberLazyListState())
    }

    private fun shows(text: String) = compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()

    private fun top(text: String) = compose.onNodeWithText(text).fetchSemanticsNode().positionInRoot.y

    @Test
    fun theWeekCardListsAnniversariesAmongBirthdays() {
        forYou(People.dated)
        assertTrue(shows("Birthdays and anniversaries"))
        assertTrue(shows("In 3 days"))
        assertTrue(top("Tomorrow, anniversary, 10 years") < top("In 3 days"))
    }

    /**
     * The contacts provider with one person, a birthday and an anniversary among their data rows, set up as
     * Robolectric's setupContentProvider sets one up.
     * https://github.com/robolectric/robolectric/blob/master/robolectric/src/main/java/org/robolectric/Robolectric.java#setupContentProvider
     */
    class Book : ContentProvider() {
        override fun onCreate() = true
        override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor? = when (uri.lastPathSegment) {
            "contacts" -> MatrixCursor(projection).apply {
                val row = mapOf(ContactsContract.Contacts._ID to 7L, ContactsContract.Contacts.LOOKUP_KEY to "lookup7", ContactsContract.Contacts.DISPLAY_NAME_PRIMARY to "Amel")
                addRow(projection!!.map { row[it] })
            }
            "data" -> MatrixCursor(projection).apply {
                addRow(arrayOf<Any>(7L, Event.CONTENT_ITEM_TYPE, "--12-06", Event.TYPE_BIRTHDAY))
                addRow(arrayOf<Any>(7L, Event.CONTENT_ITEM_TYPE, "2016-12-04", Event.TYPE_ANNIVERSARY))
            }
            else -> null
        }
        override fun getType(uri: Uri): String? = null
        override fun insert(uri: Uri, values: ContentValues?): Uri? = null
        override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
        override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0
    }

    @Test
    fun theListReadsTheAnniversaryBesideTheBirthday() {
        Robolectric.setupContentProvider(Book::class.java, ContactsContract.AUTHORITY)
        val store = GlobalContext.get().get<ContactStore>()
        store.refresh()
        // Read off the main thread, published on it: the paused looper is run by hand.
        compose.waitUntil(5_000) {
            shadowOf(Looper.getMainLooper()).idle()
            !store.contacts.value.isNullOrEmpty()
        }
        val person = store.contacts.value!!.single()
        assertEquals("--12-06", person.birthday)
        assertEquals("2016-12-04", person.anniversary)
    }

    @Test
    fun anniversariesAloneMakeTheWeekCard() {
        forYou(People.dated.map { it.copy(birthday = null) })
        assertTrue(shows("Anniversaries"))
        assertTrue(shows("Tomorrow, anniversary, 10 years"))
        assertTrue(!shows("In 3 days"))
    }
}
