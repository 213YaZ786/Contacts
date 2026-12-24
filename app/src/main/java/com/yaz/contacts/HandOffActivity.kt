package com.yaz.contacts

import android.app.Activity
import android.content.ClipData
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.produceState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.yaz.contacts.core.contacts.Details
import com.yaz.contacts.core.contacts.Labelled
import com.yaz.contacts.core.handoff.Drafts
import com.yaz.contacts.core.handoff.HandOff
import com.yaz.contacts.core.handoff.HandOffs
import com.yaz.contacts.data.contacts.ContactStore
import com.yaz.contacts.data.settings.SettingsStore
import com.yaz.contacts.navigation.ContactsApp
import com.yaz.contacts.navigation.Routes
import com.yaz.contacts.ui.component.EmptyZone
import com.yaz.contacts.ui.component.LoadingMark
import com.yaz.contacts.ui.icon.AppIcons
import com.yaz.contacts.ui.theme.AppSurface
import com.yaz.contacts.feature.main.Locked
import android.content.Context
import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.yaz.contacts.core.contacts.Contact
import com.yaz.contacts.core.handoff.PickKind
import com.yaz.contacts.core.security.SafeImages
import com.yaz.contacts.data.contacts.ContactWriter
import com.yaz.contacts.feature.edit.CropDialog
import com.yaz.contacts.feature.pick.PickScreen
import com.yaz.contacts.navigation.ReadableScroll
import kotlinx.coroutines.launch
import org.koin.android.ext.android.inject
import org.koin.compose.koinInject

/**
 * What another app asks of the contacts app: a contact to show, to make,
 * to change or to pick, a card to read. It opens over that app and goes
 * back to it when done; nothing is saved or sent without the user.
 */
class HandOffActivity : ComponentActivity() {

    private val settings: SettingsStore by inject()
    private val store: ContactStore by inject()
    private val drafts: Drafts by inject()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val request = HandOffs.of(intent)
        if (request == null) {
            finish()
            return
        }
        // Nothing of another app can float over Save, Delete or a pick.
        window.setHideOverlayWindows(true)
        hideWhenAsked(this, settings)
        setContent {
            AppSurface { Locked {
                val start by produceState<String?>(null) { value = startOf(request) }
                when (val route = start) {
                    null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { LoadingMark(size = 72.dp) }
                    // Back to the app that gave the picture: saved or not; which person took it is not told.
                    ATTACH -> ReadableScroll {
                        AttachPhotoActivity((request as HandOff.AttachPhoto).inputUri, finish = { resultCode ->
                            setResult(resultCode)
                            finish()
                        })
                    }
                    GONE -> EmptyZone(
                        title = "This contact is gone",
                        message = "It was deleted, or is not on this phone.",
                        icon = AppIcons.Person,
                        actionLabel = "Close",
                        onAction = ::finish,
                        modifier = Modifier.fillMaxSize()
                    )
                    else -> ContactsApp(route, finish = ::done)
                }
            } }
        }
    }

    /** Where the request starts, once its contact is found. */
    private suspend fun startOf(request: HandOff): String = when (request) {
        is HandOff.Show -> store.resolve(request.uri)?.let { Routes.contact(it) } ?: GONE
        is HandOff.Edit -> store.resolve(request.uri)?.let { Routes.edit(it, drafts.put(request.prefill)) } ?: GONE
        is HandOff.Insert -> Routes.edit(null, drafts.put(request.prefill))
        is HandOff.InsertOrEdit -> Routes.choose(drafts.put(request.prefill))
        is HandOff.Pick -> Routes.pick(request.kind.name)
        is HandOff.Import -> Routes.import(request.uri)
        is HandOff.ImportText -> "import?uri=" + android.net.Uri.encode("text:" + drafts.put(request.text))
        is HandOff.ShowOrCreate -> store.findBy(request.scheme, request.value)?.let { Routes.contact(it) } ?: run {
            val name = request.name?.let { HandOffs.split(it) }
            val prefill = if (request.scheme == "tel") Details(phones = listOf(Labelled(kind = android.provider.ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE, value = request.value)))
            else Details(emails = listOf(Labelled(kind = android.provider.ContactsContract.CommonDataKinds.Email.TYPE_HOME, value = request.value)))
            Routes.choose(drafts.put(if (name != null) prefill.copy(name = name) else prefill))
        }
        is HandOff.AttachPhoto -> ATTACH
    }

    /** Back to the app that asked: with the row picked or the contact saved, or nothing. */
    private fun done(result: Intent?) {
        if (result?.data != null) {
            val uri: Uri = result.data!!
            result.clipData = ClipData.newRawUri("contact", uri)
            setResult(Activity.RESULT_OK, result)
        } else setResult(Activity.RESULT_CANCELED)
        finish()
    }

    private companion object {
        const val GONE = "gone"
        const val ATTACH = "attach"
    }
}

/** AttachPhotoActivity's requests: the picker, then the cropper. */
private const val REQUEST_PICK_CONTACT = 1
private const val REQUEST_CROP_PHOTO = 2

/**
 * AOSP's AttachPhotoActivity: a picture another app gives ("Use as", ACTION_ATTACH_DATA) becomes a contact's photo.
 * As its onCreate, a contact is picked first (here only from those that can be changed, the model taking any); as its
 * onActivityResult, the picture is then cropped, the contact loaded and saved. Leaving the pick or the crop ends it with nothing written; a picture that
 * cannot be read, or a save that fails, is said on the page.
 * https://raw.githubusercontent.com/LineageOS/android_packages_apps_Contacts/lineage-24.0/src/com/android/contacts/activities/AttachPhotoActivity.java#onCreate
 * https://raw.githubusercontent.com/LineageOS/android_packages_apps_Contacts/lineage-24.0/src/com/android/contacts/activities/AttachPhotoActivity.java#onActivityResult
 * not ported: onCreate (platform: a composable, no activity of its own)
 * not ported: onContactLoaded (platform: a Kotlin lambda, no listener interface)
 */
@Composable
internal fun AttachPhotoActivity(
    inputUri: Uri, finish: (Int) -> Unit,
    // Everyone, as the store reads them; a screenshot test gives fixed people here, the store being empty on the JVM.
    everyone: List<Contact>? = null,
    // The isolated decoder; a test gives a fixed one, the JVM having no pipe to another process.
    decode: suspend (Context, Uri) -> Bitmap? = { context, uri -> SafeImages.decode(context, uri) }
) {
    val store: ContactStore = koinInject()
    val writer: ContactWriter = koinInject()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // The person picked outlives the screen (the app lock, Android ending the process); the picture is read again.
    var mContactUri by rememberSaveable { mutableStateOf<Uri?>(null) }
    var mTempPhoto by remember { mutableStateOf<Bitmap?>(null) }
    var saving by remember { mutableStateOf(false) }
    var failed by rememberSaveable { mutableStateOf<String?>(null) }

    fun loadContact(contactUri: Uri, onContactLoaded: suspend (Details?) -> Unit) {
        scope.launch { onContactLoaded(store.resolve(contactUri)?.let { store.details(it) }) }
    }

    fun onActivityResult(requestCode: Int, resultCode: Int, result: Uri? = null, mCroppedPhoto: Bitmap? = null) {
        if (requestCode == REQUEST_PICK_CONTACT) {
            if (resultCode != Activity.RESULT_OK) {
                finish(Activity.RESULT_CANCELED)
                return
            }
            // A contact was picked: the cropper follows, once the picture is read.
            mContactUri = result
        } else if (requestCode == REQUEST_CROP_PHOTO) {
            // The temporary photo is let go, whatever the cropper answered.
            mTempPhoto = null
            if (resultCode != Activity.RESULT_OK || mCroppedPhoto == null) {
                finish(Activity.RESULT_CANCELED)
                return
            }
            saving = true
            loadContact(mContactUri ?: return) { contact ->
                if (contact != null && writer.saveContact(contact, mCroppedPhoto)) finish(Activity.RESULT_OK)
                else {
                    failed = "Could not save"
                    saving = false
                }
            }
        }
    }

    // The model copies inputUri to a temporary file of its own (savePhotoFromUriToUri) and hands that to the cropper;
    // here the isolated decoder reads it, as a photo chosen in the editor, bounded in bytes and size.
    LaunchedEffect(mContactUri) {
        if (mContactUri == null || failed != null) return@LaunchedEffect
        mTempPhoto = decode(context, inputUri)
        if (mTempPhoto == null) failed = "Can't read this picture"
    }

    val message = failed
    when {
        message != null -> EmptyZone(
            title = message, message = "", icon = AppIcons.Photo,
            actionLabel = "Close", onAction = { finish(Activity.RESULT_CANCELED) }, modifier = Modifier.fillMaxSize()
        )
        saving -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { LoadingMark(size = 72.dp) }
        else -> PickScreen(
            kind = PickKind.CONTACT, title = "Choose a contact", everyone = everyone, editable = true,
            onClose = { onActivityResult(REQUEST_PICK_CONTACT, Activity.RESULT_CANCELED) },
            onPicked = { result -> onActivityResult(REQUEST_PICK_CONTACT, Activity.RESULT_OK, result) }
        )
    }

    mTempPhoto?.let { bitmap ->
        CropDialog(bitmap, onDismiss = { onActivityResult(REQUEST_CROP_PHOTO, Activity.RESULT_CANCELED) }) { mCroppedPhoto ->
            onActivityResult(REQUEST_CROP_PHOTO, Activity.RESULT_OK, mCroppedPhoto = mCroppedPhoto)
        }
    }
}
