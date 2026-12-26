package com.yaz.contacts.core.handoff

import android.content.ComponentName
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.PersistableBundle
import android.provider.ContactsContract
import android.telecom.PhoneAccount
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.VectorPath
import androidx.compose.ui.graphics.vector.toPath
import com.yaz.contacts.HandOffActivity
import com.yaz.contacts.MainActivity
import com.yaz.contacts.core.contacts.Details
import com.yaz.contacts.core.security.SafeImages
import com.yaz.contacts.data.contacts.ContactStore
import com.yaz.contacts.ui.icon.AppIcons
import kotlin.math.max
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * A person on the home screen, and the app's own shortcuts on its icon
 * (a long press): a new contact, scanning someone's QR code.
 */
object Shortcuts {

    const val ACTION_NEW = "com.yaz.contacts.action.NEW"
    const val ACTION_SCAN = "com.yaz.contacts.action.SCAN"

    // Because pinned shortcuts persist across app upgrades these values should not be changed
    // though new ones may be added
    // https://raw.githubusercontent.com/LineageOS/android_packages_apps_Contacts/lineage-23.0/src/com/android/contacts/DynamicShortcuts.java#L74-L83
    private const val EXTRA_SHORTCUT_TYPE = "extraShortcutType"
    private const val SHORTCUT_TYPE_UNKNOWN = 0
    private const val SHORTCUT_TYPE_CONTACT_URI = 1
    private const val SHORTCUT_TYPE_ACTION_URI = 2

    // What draws a shortcut again: the accent under a monogram, the number, its action, the badge and its glyph's colour.
    private const val EXTRA_ACCENT = "accent"
    private const val EXTRA_NUMBER = "number"
    private const val EXTRA_ACTION = "action"
    private const val EXTRA_BADGE = "badge"
    private const val EXTRA_TINT = "tint"

    /**
     * Asks the launcher to place [d] on the home screen; false when it cannot. Their page, or with [phoneNumber] the
     * call or the message of [shortcutAction] itself, its glyph in [tint] on a [badge].
     */
    suspend fun pin(context: Context, d: Details, accent: Int, phoneNumber: String? = null, shortcutAction: String = Intent.ACTION_VIEW, badge: Int = 0, tint: Int = 0): Boolean {
        val manager = context.getSystemService(ShortcutManager::class.java) ?: return false
        if (!manager.isRequestPinShortcutSupported) return false
        val extras = PersistableBundle()
        extras.putInt(EXTRA_SHORTCUT_TYPE, if (phoneNumber == null) SHORTCUT_TYPE_CONTACT_URI else SHORTCUT_TYPE_ACTION_URI)
        extras.putInt(EXTRA_ACCENT, accent)
        if (phoneNumber != null) {
            extras.putString(EXTRA_NUMBER, phoneNumber)
            extras.putString(EXTRA_ACTION, shortcutAction)
            extras.putInt(EXTRA_BADGE, badge)
            extras.putInt(EXTRA_TINT, tint)
        }
        val info = builderForContactShortcut(context, d, null, extras).build()
        return withContext(Dispatchers.IO) { runCatching { manager.requestPinShortcut(info, null) }.getOrDefault(false) }
    }

    /**
     * The people pinned on the home screen drawn again as they are now, their photo and name with them, when the
     * contacts were read again; a person who is gone leaves a page that says so, back when a sync brings them back.
     * The model updates its contact shortcuts alone. A call or a message carries the same face, so it is drawn again
     * too, but never disabled: its number still works.
     * https://raw.githubusercontent.com/LineageOS/android_packages_apps_Contacts/lineage-23.0/src/com/android/contacts/DynamicShortcuts.java#updatePinned
     */
    suspend fun updatePinned(context: Context, store: ContactStore) = withContext(Dispatchers.IO) {
        // Guard here because this could be run after permissions are revoked (maybe)
        if (!store.canRead()) return@withContext
        val mShortcutManager = context.getSystemService(ShortcutManager::class.java) ?: return@withContext
        val updates = ArrayList<ShortcutInfo>()
        val removedIds = ArrayList<String>()
        val enable = ArrayList<String>()

        for (shortcut in runCatching { mShortcutManager.pinnedShortcuts }.getOrDefault(emptyList())) {
            val extras = shortcut.extras
            val type = extras?.getInt(EXTRA_SHORTCUT_TYPE, SHORTCUT_TYPE_UNKNOWN) ?: SHORTCUT_TYPE_UNKNOWN
            if (extras == null || type == SHORTCUT_TYPE_UNKNOWN) continue

            // The contact ID may have changed but that's OK because it is just an optimization
            val contactId = extras.getLong(ContactsContract.Contacts._ID)

            val update = createShortcutForUri(context, store, ContactsContract.Contacts.getLookupUri(contactId, extras.getString(ContactsContract.Contacts.LOOKUP_KEY)), shortcut)
            if (update != null) {
                updates.add(update)
                if (!shortcut.isEnabled) {
                    // Handle the case that a contact is disabled because it doesn't exist but
                    // later is created (for instance by a sync)
                    enable.add(update.id)
                }
            } else if (shortcut.isEnabled && type == SHORTCUT_TYPE_CONTACT_URI) {
                removedIds.add(shortcut.id)
            }
        }

        runCatching {
            if (updates.isNotEmpty()) mShortcutManager.updateShortcuts(updates)
            if (enable.isNotEmpty()) mShortcutManager.enableShortcuts(enable)
            if (removedIds.isNotEmpty()) mShortcutManager.disableShortcuts(removedIds, "Contact was removed")
        }
    }

    /** https://raw.githubusercontent.com/LineageOS/android_packages_apps_Contacts/lineage-23.0/src/com/android/contacts/DynamicShortcuts.java#createShortcutForUri */
    private suspend fun createShortcutForUri(context: Context, store: ContactStore, contactUri: Uri, shortcut: ShortcutInfo): ShortcutInfo? {
        val contactId = ContentUris.parseId(contactUri)
        // The user's own card has no line in the contacts to look up.
        val id = (if (ContactsContract.isProfileId(contactId)) contactId else store.resolve(contactUri)) ?: return null
        val d = store.details(id) ?: return null
        return builderForContactShortcut(context, d, shortcut.id, PersistableBundle(shortcut.extras)).build()
    }

    /**
     * The shortcut of [d], their page or the call or message its [extras] say; its id is kept in [shortcutId] when it
     * is drawn again, the only way the home screen knows it.
     * https://raw.githubusercontent.com/LineageOS/android_packages_apps_Contacts/lineage-23.0/src/com/android/contacts/DynamicShortcuts.java#builderForContactShortcut
     */
    private suspend fun builderForContactShortcut(context: Context, d: Details, shortcutId: String?, extras: PersistableBundle): ShortcutInfo.Builder {
        extras.putLong(ContactsContract.Contacts._ID, d.id)
        extras.putString(ContactsContract.Contacts.LOOKUP_KEY, d.lookup)
        val bitmap = face(getContactPhoto(context, d), d, if (d.look.color != 0) d.look.color else extras.getInt(EXTRA_ACCENT))
        val phoneNumber = extras.getString(EXTRA_NUMBER)
        val builder = if (phoneNumber != null) createPhoneNumberShortcutIntent(
            context, d.display.ifBlank { "Contact" }, d.name.given, d.lookup, bitmap, phoneNumber,
            extras.getString(EXTRA_ACTION) ?: Intent.ACTION_DIAL, extras.getInt(EXTRA_BADGE), extras.getInt(EXTRA_TINT), shortcutId
        )
        else ShortcutInfo.Builder(context, shortcutId ?: ("contact-" + d.lookup.hashCode()))
            .setShortLabel(d.name.given.ifBlank { d.display }.take(20).ifBlank { "Contact" })
            .setLongLabel(d.display.take(40).ifBlank { "Contact" })
            .setIcon(Icon.createWithAdaptiveBitmap(bitmap))
            .setIntent(
                Intent(Intent.ACTION_VIEW, ContactsContract.Contacts.getLookupUri(d.id, d.lookup))
                    .setComponent(ComponentName(context, HandOffActivity::class.java))
            )
            .setDisabledMessage("This shortcut has been disabled")
        return builder.setExtras(extras)
    }

    /** https://raw.githubusercontent.com/LineageOS/android_packages_apps_Contacts/lineage-23.0/src/com/android/contacts/DynamicShortcuts.java#getContactPhoto */
    private suspend fun getContactPhoto(context: Context, d: Details): Bitmap? = withContext(Dispatchers.IO) {
        runCatching {
            ContactsContract.Contacts.openContactPhotoInputStream(context.contentResolver, ContactsContract.Contacts.getLookupUri(d.id, d.lookup), true)?.use { it.readBytes() }
        }.getOrNull()
    }?.let { SafeImages.decode(context, it, 432) }

    /** The app's icon shortcuts, set when the app opens (once is enough, they stay). */
    suspend fun publish(context: Context) = withContext(Dispatchers.IO) {
        val manager = context.getSystemService(ShortcutManager::class.java) ?: return@withContext
        if (manager.dynamicShortcuts.size >= 2) return@withContext
        fun shortcut(id: String, label: String, action: String, glyph: Int) = ShortcutInfo.Builder(context, id)
            .setShortLabel(label)
            .setIcon(Icon.createWithResource(context, glyph))
            .setIntent(Intent(action).setComponent(ComponentName(context, MainActivity::class.java)))
            .build()
        runCatching {
            manager.dynamicShortcuts = listOf(
                shortcut("new", "New contact", ACTION_NEW, com.yaz.contacts.R.drawable.ic_shortcut_add),
                shortcut("scan", "Scan a QR code", ACTION_SCAN, com.yaz.contacts.R.drawable.ic_shortcut_scan)
            )
        }
    }

    /**
     * The model's shortcut of a number: the call or the message itself, no activity of ours in between, on a direct
     * tel: or smsto: URI "so that it will always continue to work", cleared to the top, its id the action, the lookup
     * key and the URI's hash. The model hands a picker its result; the page asks the launcher to pin this one.
     * ACTION_DIAL, used when calls are not allowed, leaves the number ready in the phone app.
     * https://raw.githubusercontent.com/LineageOS/android_packages_apps_Contacts/lineage-24.0/src/com/android/contacts/ShortcutIntentBuilder.java#L313-L367
     */
    private fun createPhoneNumberShortcutIntent(context: Context, displayName: String, givenName: String, lookupKey: String, bitmapData: Bitmap, phoneNumber: String, shortcutAction: String, badge: Int, tint: Int, shortcutId: String?): ShortcutInfo.Builder {
        val icon: Bitmap
        val phoneUri: Uri
        val shortcutName: String
        if (Intent.ACTION_SENDTO != shortcutAction) {
            // Make the URI a direct tel: URI so that it will always continue to work
            phoneUri = Uri.fromParts(PhoneAccount.SCHEME_TEL, phoneNumber, null)
            icon = generatePhoneNumberIcon(bitmapData, AppIcons.Call, badge, tint)
            shortcutName = "Call $displayName"
        } else {
            phoneUri = Uri.fromParts("smsto", phoneNumber, null)
            icon = generatePhoneNumberIcon(bitmapData, AppIcons.Message, badge, tint)
            shortcutName = "Message $displayName"
        }

        val shortcutIntent = Intent(shortcutAction, phoneUri)
        shortcutIntent.flags = Intent.FLAG_ACTIVITY_CLEAR_TOP

        val compatAdaptiveIcon = Icon.createWithAdaptiveBitmap(icon)
        val id = shortcutId ?: (shortcutAction + lookupKey + phoneUri.toString().hashCode())
        return ShortcutInfo.Builder(context, id)
            .setShortLabel(givenName.ifBlank { displayName }.take(20))
            .setLongLabel(shortcutName.take(40))
            .setIcon(compatAdaptiveIcon)
            .setIntent(shortcutIntent)
    }

    /**
     * The face with the action's glyph over it, at the top right as the model draws its phone icon on an adaptive icon
     * of 108 dp. The model's 24 dp square there reaches past the circle launchers cut the icon to (72 dp across), so
     * the glyph is smaller, on a round badge of [badge] that reads on any photo, whole inside the adaptive icon's 66 dp
     * safe circle and above a monogram's initials.
     * https://raw.githubusercontent.com/LineageOS/android_packages_apps_Contacts/lineage-24.0/src/com/android/contacts/ShortcutIntentBuilder.java#L402-L470
     * not ported: the phone type's overlay text and the placement before Android 8 (platform: minSdk is 31)
     */
    internal fun generatePhoneNumberIcon(photo: Bitmap, actionIcon: ImageVector, badge: Int, tint: Int): Bitmap {
        val icon = photo.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(icon)
        val mIconSize = icon.width
        val density = mIconSize / 108f

        // Copy in the photo
        val photoPaint = Paint()
        photoPaint.isDither = true
        photoPaint.isFilterBitmap = true
        photoPaint.isAntiAlias = true

        // Draw the phone action icon as an overlay: a badge of 9 dp radius, its centre 9.5 dp right of the icon's and
        // 22 dp up, so 33 dp away at most: the safe circle. The glyph's left and top are 6 dp inside it.
        val left = mIconSize / 2f + 3.5f * density
        val top = mIconSize / 2f - 28 * density
        photoPaint.color = badge
        canvas.drawCircle(left + 6 * density, top + 6 * density, 9 * density, photoPaint)

        // Material's glyphs are drawn in a 24 unit square: 12 dp of it on the badge.
        val phoneIcon = android.graphics.Path()
        actionIcon.root.filterIsInstance<VectorPath>().forEach { phoneIcon.addPath(it.pathData.toPath().asAndroidPath()) }
        val dst = Matrix()
        dst.setScale(12 * density / actionIcon.viewportWidth, 12 * density / actionIcon.viewportHeight)
        dst.postTranslate(left, top)
        phoneIcon.transform(dst)
        photoPaint.color = tint
        canvas.drawPath(phoneIcon, photoPaint)
        return icon
    }

    /** The person's face for the home screen: their photo, else their monogram on their colour. */
    internal fun face(photo: Bitmap?, d: Details, colour: Int): Bitmap {
        val side = 432
        val out = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        if (photo != null) {
            val scale = max(side.toFloat() / photo.width, side.toFloat() / photo.height)
            val w = photo.width * scale
            val h = photo.height * scale
            canvas.drawBitmap(photo, Rect(0, 0, photo.width, photo.height), RectF((side - w) / 2, (side - h) / 2, (side + w) / 2, (side + h) / 2), Paint(Paint.FILTER_BITMAP_FLAG))
            return out
        }
        canvas.drawColor(colour)
        val text = d.look.emoji.ifBlank {
            d.look.letters.ifBlank { d.display.split(' ').filter { it.isNotBlank() }.take(2).joinToString("") { it.first().uppercase() } }
        }.ifBlank { "?" }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            textAlign = Paint.Align.CENTER
            textSize = if (text.length > 1) side * 0.26f else side * 0.32f
        }
        val y = side / 2f - (paint.descent() + paint.ascent()) / 2f
        canvas.drawText(text, side / 2f, y, paint)
        return out
    }
}
