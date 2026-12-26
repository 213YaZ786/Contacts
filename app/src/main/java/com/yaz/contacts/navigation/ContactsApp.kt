package com.yaz.contacts.navigation

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.yaz.contacts.BuildConfig
import com.yaz.contacts.core.contacts.Details
import com.yaz.contacts.core.handoff.Drafts
import com.yaz.contacts.core.handoff.PickKind
import com.yaz.contacts.data.contacts.ContactWriter
import com.yaz.contacts.data.settings.SettingsStore
import com.yaz.contacts.feature.common.UndoPill
import com.yaz.contacts.feature.common.rememberUndo
import com.yaz.contacts.feature.contact.ContactScreen
import com.yaz.contacts.feature.edit.EditorScreen
import com.yaz.contacts.feature.list.ListScreen
import com.yaz.contacts.feature.main.WelcomeScreen
import com.yaz.contacts.feature.pick.ChooseScreen
import com.yaz.contacts.feature.pick.ImportScreen
import com.yaz.contacts.feature.pick.PickScreen
import com.yaz.contacts.feature.settings.SettingsScreen
import com.yaz.contacts.feature.tidy.LabelScreen
import com.yaz.contacts.feature.tidy.TidyScreen
import com.yaz.contacts.feature.tidy.TrashScreen
import com.yaz.contacts.ui.component.LocalLeftHanded
import com.yaz.contacts.ui.component.OneHandedMode
import com.yaz.contacts.ui.component.StartRevealOverlay
import com.yaz.contacts.ui.component.StartRevealState
import com.yaz.contacts.ui.component.UpdatePrompt
import com.yaz.contacts.ui.component.chosenTint
import com.yaz.contacts.ui.component.rememberHaptics
import com.yaz.contacts.ui.component.startRevealHole
import com.yaz.contacts.ui.glass.LocalGlass
import com.yaz.contacts.ui.glass.LocalGlassBackdrop
import com.yaz.contacts.ui.glass.ElevationTokens
import com.yaz.contacts.ui.glass.glassFloating
import com.yaz.contacts.ui.glass.glassGround
import com.yaz.contacts.ui.glass.glassSource
import com.yaz.contacts.ui.glass.rememberGlassBackdrop
import com.yaz.contacts.ui.icon.AppIcons
import kotlinx.coroutines.withTimeoutOrNull
import org.koin.compose.koinInject
import kotlin.math.roundToInt

/**
 * The page that reads a business card, given as a CompositionLocal so a test draws its own: the camera and the text
 * engine are not on the JVM.
 * https://developer.android.com/guide/navigation/use-graph/programmatic
 */
val LocalCardScreen = androidx.compose.runtime.staticCompositionLocalOf<@Composable (() -> Unit, (Details) -> Unit) -> Unit> {
    { onBack, onDetails -> com.yaz.contacts.feature.scan.CardScanScreen(onBack = onBack, onDetails = onDetails) }
}

/**
 * How the app was opened: from the launcher (the list), or by another app
 * asking for one thing, which ends by going back to that app with [finish]
 * (a result for a pick or a save, nothing when cancelled).
 */
@Composable
fun ContactsApp(start: String, finish: ((Intent?) -> Unit)? = null, then: androidx.compose.runtime.MutableState<String?>? = null) {
    val navController = rememberNavController()
    // A screen asked from outside the list (an icon shortcut), opened over it once.
    val next = then?.value
    androidx.compose.runtime.LaunchedEffect(next) {
        if (next != null) {
            navController.popBackStack(start, inclusive = false)
            navController.navigate(next)
            then.value = null
        }
    }
    // The only owner of the window insets: screens below draw under the bars
    // and take them as padding themselves. Transparent, because the page's
    // ground with its ambient light is painted once under the whole app.
    // The scaffold's padding stays unused: the insets are only the screens' own, and using it would move every page.
    @Suppress("UnusedMaterial3ScaffoldPaddingParameter")
    Scaffold(containerColor = Color.Transparent, contentColor = MaterialTheme.colorScheme.onBackground) { _ ->
        Box(Modifier.fillMaxSize()) {
            ContactsNavHost(navController, start, finish)
            // Over the list the pill clears the dock, as Frontr gives its screens the dock's clearance:
            // https://raw.githubusercontent.com/213YaZ786/Frontr/main/app/src/main/java/com/frontr/app/navigation/FrontrApp.kt#L506-L527
            val onList = navController.currentBackStackEntryAsState().value?.destination?.route == Routes.LIST
            CompositionLocalProvider(com.yaz.contacts.ui.component.LocalDockPadding provides if (onList) com.yaz.contacts.ui.component.DockClearance else 0.dp) {
                UndoPill(rememberUndo())
            }
        }
    }
}

@Composable
private fun ContactsNavHost(nav: NavHostController, start: String, finish: ((Intent?) -> Unit)?) {
    val drafts: Drafts = koinInject()
    /** Back: the screen before, or the app that asked when this was its only screen. */
    fun back() {
        if (nav.previousBackStackEntry != null) nav.popBackStack() else finish?.invoke(null)
    }

    // The theme's expressive springs: the scale on its spatial spec, the fade on its effects spec (Suite U19).
    // https://github.com/androidx/androidx/blob/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/MotionScheme.kt#expressive
    val motion = MaterialTheme.motionScheme
    NavHost(
        navController = nav,
        startDestination = start,
        // Opening scales up from slightly small, going back scales down, from Material's fade through start:
        // https://raw.githubusercontent.com/material-components/material-components-android/master/lib/java/com/google/android/material/transition/MaterialFadeThrough.java#DEFAULT_START_SCALE
        enterTransition = { scaleIn(initialScale = 0.92f, animationSpec = motion.defaultSpatialSpec()) + fadeIn(animationSpec = motion.defaultEffectsSpec()) },
        exitTransition = { fadeOut(animationSpec = motion.defaultEffectsSpec()) },
        popEnterTransition = { fadeIn(animationSpec = motion.defaultEffectsSpec()) },
        popExitTransition = { scaleOut(targetScale = 0.92f, animationSpec = motion.defaultSpatialSpec()) + fadeOut(animationSpec = motion.defaultEffectsSpec()) },
        modifier = Modifier.fillMaxSize()
    ) {
        composable(Routes.LIST) {
            val saveNumber = remember {
                androidx.compose.runtime.mutableStateOf<((String) -> Unit)?>({ number ->
                    nav.navigate(Routes.choose(drafts.put(Details(phones = listOf(com.yaz.contacts.core.contacts.Labelled(kind = android.provider.ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE, value = number))))))
                })
            }
            androidx.compose.runtime.CompositionLocalProvider(
                com.yaz.contacts.feature.list.LocalImport provides { held -> nav.navigate("import?uri=" + Uri.encode("text:$held")) },
                com.yaz.contacts.feature.list.LocalSave provides saveNumber
            ) {
            Main(
                onOpen = { nav.navigate(Routes.contact(it)) },
                onMakeMe = { nav.navigate(Routes.edit(me = true)) },
                onEdit = { nav.navigate(Routes.edit(it)) },
                onScan = { nav.navigate(Routes.SCAN) },
                onPoster = { nav.navigate(Routes.poster(it)) },
                onTap = { nav.navigate(Routes.tap(true)) },
                onPrivate = { nav.navigate(Routes.private(it)) },
                onGive = { nav.navigate(Routes.tap(true, it)) },
                onOpenSettings = { nav.navigate(Routes.SETTINGS) },
                onOpenTidy = { nav.navigate(Routes.TIDY) },
                onAdd = { nav.navigate(Routes.edit()) },
                onImport = { nav.navigate(Routes.import(it)) },
                onImportText = { text -> nav.navigate("import?uri=" + Uri.encode("text:" + drafts.put(text))) }
            )
            }
        }
        composable(Routes.CONTACT, arguments = listOf(navArgument("id") { type = NavType.LongType })) { entry ->
            val id = entry.arguments?.getLong("id") ?: return@composable
            ReadableScroll {
                ContactScreen(
                    id = id,
                    onBack = ::back,
                    onEdit = { nav.navigate(Routes.edit(it)) },
                    onDeleted = ::back,
                    onScan = { nav.navigate(Routes.SCAN) },
                    onTap = { nav.navigate(Routes.tap(true)) },
                    onPoster = { nav.navigate(Routes.poster(it)) },
                    onMoved = { moved ->
                        nav.popBackStack()
                        nav.navigate(Routes.contact(moved))
                    },
                    onPrivate = { hidden ->
                        nav.popBackStack()
                        nav.navigate(Routes.private(hidden))
                    },
                    onGive = { nav.navigate(Routes.tap(true, it)) }
                )
            }
        }
        composable(Routes.PRIVATE) { entry ->
            val id = entry.arguments?.getString("id") ?: return@composable
            ReadableScroll {
                com.yaz.contacts.feature.contact.PrivateScreen(id = id, onBack = ::back, onPublic = { shown ->
                    nav.popBackStack()
                    nav.navigate(Routes.contact(shown))
                })
            }
        }
        composable(
            Routes.EDIT,
            arguments = listOf(
                navArgument("id") { type = NavType.LongType; defaultValue = -1L },
                navArgument("draft") { type = NavType.LongType; defaultValue = -1L },
                navArgument("me") { type = NavType.BoolType; defaultValue = false }
            )
        ) { entry ->
            val id = entry.arguments?.getLong("id")?.takeIf { it >= 0 }
            val me = entry.arguments?.getBoolean("me") == true
            val given = entry.arguments?.getLong("draft")?.takeIf { it >= 0 }
            val prefill = given?.let { drafts.peek(it) as? Details }
            val card by entry.savedStateHandle.getStateFlow("card", -1L).collectAsState()
            ReadableScroll {
                EditorScreen(
                    contactId = id,
                    prefill = prefill,
                    me = me,
                    onCard = { nav.navigate(Routes.CARD) },
                    card = drafts.peek(card) as? Details,
                    onCardTaken = { entry.savedStateHandle["card"] = -1L },
                    // AOSP's onEditOtherRawContactRequested: the person's editor, given what was typed, and this one ends.
                    // https://raw.githubusercontent.com/LineageOS/android_packages_apps_Contacts/lineage-24.0/src/com/android/contacts/activities/ContactEditorActivity.java#onEditOtherRawContactRequested
                    onEditOtherRawContactRequested = { contactId, values, mUpdatedPhotos ->
                        nav.navigate(Routes.edit(contactId, drafts.put(values))) { popUpTo(Routes.EDIT) { inclusive = true } }
                        // The photo chosen goes to that editor, as the card read does, before it is drawn.
                        nav.currentBackStackEntry?.savedStateHandle?.set("mUpdatedPhotos", mUpdatedPhotos)
                    },
                    mUpdatedPhotos = entry.savedStateHandle["mUpdatedPhotos"],
                    onClose = ::back,
                    onSaved = { saved ->
                        // The caller asked for this editor itself when the app opened on it (an insert, an edit). A new
                        // contact, or one the chooser handed a draft for, is shown once saved.
                        onSaveFinished(nav, saved, finish.takeIf { start.startsWith("edit?") }, startActivityInApp = id == null || given != null)
                    }
                )
            }
        }
        composable(Routes.CHOOSE, arguments = listOf(navArgument("draft") { type = NavType.LongType; defaultValue = -1L })) { entry ->
            val draft = entry.arguments?.getLong("draft") ?: -1L
            ReadableScroll {
                ChooseScreen(
                    adding = drafts.peek(draft) as? Details,
                    onClose = ::back,
                    onNew = { startActivityAndForwardResult(nav, Routes.edit(null, draft)) },
                    onExisting = { startActivityAndForwardResult(nav, Routes.edit(it, draft)) }
                )
            }
        }
        composable(Routes.PICK, arguments = listOf(navArgument("kind") { type = NavType.StringType })) { entry ->
            val kind = runCatching { PickKind.valueOf(entry.arguments?.getString("kind").orEmpty()) }.getOrDefault(PickKind.CONTACT)
            ReadableScroll {
                PickScreen(
                    kind = kind,
                    title = when (kind) {
                        PickKind.CONTACT -> "Choose a contact"
                        PickKind.PHONE -> "Choose a number"
                        PickKind.EMAIL -> "Choose an email"
                        PickKind.POSTAL -> "Choose an address"
                    },
                    onClose = ::back,
                    onPicked = { uri ->
                        // Only this row, and only to read.
                        finish?.invoke(Intent().setData(uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
                    }
                )
            }
        }
        composable(
            Routes.IMPORT,
            arguments = listOf(
                navArgument("uri") { type = NavType.StringType; defaultValue = "" },
                navArgument("person") { type = NavType.BoolType; defaultValue = false }
            )
        ) { entry ->
            val raw = entry.arguments?.getString("uri").orEmpty()
            // Given in person (touching phones, a QR code in front of the user): their chat invite may be used.
            val person = entry.arguments?.getBoolean("person") == true
            // "text:N" is cards held in Drafts (the SIM's), anything else a file.
            val held = raw.removePrefix("text:").takeIf { raw.startsWith("text:") }?.toLongOrNull()?.let { drafts.peek(it) as? String }
            ReadableScroll {
                ImportScreen(
                    source = if (held == null && raw.isNotBlank()) Uri.parse(raw) else null,
                    text = held,
                    inPerson = person,
                    onClose = ::back,
                    onDone = { if (finish != null) finish(null) else back() }
                )
            }
        }
        composable(Routes.SETTINGS) { ReadableScroll { SettingsScreen(onBack = ::back) } }
        composable(Routes.TIDY) {
            ReadableScroll {
                TidyScreen(
                    onBack = ::back,
                    onOpen = { nav.navigate(Routes.contact(it)) },
                    onTrash = { nav.navigate(Routes.TRASH) },
                    onUndo = { nav.navigate(Routes.UNDO) },
                    onScan = { nav.navigate(Routes.SCAN) },
                    onTap = { nav.navigate(Routes.tap(false)) },
                    onCard = { nav.navigate(Routes.CARD) },
                    onLabel = { nav.navigate(Routes.label(it)) },
                    onImport = { nav.navigate(Routes.import(it)) },
                    onImportText = { text -> nav.navigate("import?uri=" + Uri.encode("text:" + drafts.put(text))) }
                )
            }
        }
        composable(Routes.POSTER, arguments = listOf(navArgument("id") { type = NavType.LongType })) { entry ->
            val id = entry.arguments?.getLong("id") ?: return@composable
            com.yaz.contacts.feature.contact.PosterScreen(id, onBack = ::back)
        }
        composable(Routes.TAP, arguments = listOf(
            navArgument("give") { type = NavType.BoolType; defaultValue = true },
            navArgument("id") { type = NavType.LongType; defaultValue = -1L }
        )) { entry ->
            val give = entry.arguments?.getBoolean("give") != false
            val id = entry.arguments?.getLong("id") ?: -1L
            val own = id <= 0L
            val store: com.yaz.contacts.data.contacts.ContactStore = koinInject()
            // The card as it goes to the other phone, the user's or a contact's, and its poster, read once.
            val context = androidx.compose.ui.platform.LocalContext.current
            val me by androidx.compose.runtime.produceState<com.yaz.contacts.core.contacts.Details?>(null) {
                if (give) value = if (own) store.me()?.let { store.details(it.id) } else store.details(id)
            }
            val mePhoto by androidx.compose.runtime.produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, me, com.yaz.contacts.ui.component.ContactPhotoManager.refreshes) {
                val d = me ?: return@produceState
                value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    runCatching {
                        val uri = if (own) android.provider.ContactsContract.Profile.CONTENT_URI
                        else android.content.ContentUris.withAppendedId(android.provider.ContactsContract.Contacts.CONTENT_URI, d.id)
                        android.provider.ContactsContract.Contacts.openContactPhotoInputStream(context.contentResolver, uri, true)?.use { it.readBytes() }
                    }.getOrNull()?.let { com.yaz.contacts.core.security.SafeImages.decode(context, it, 1440) }
                }?.asImageBitmap()
            }
            val settingsStore: SettingsStore = koinInject()
            // The encrypted chat's invite of this phone goes in the user's own card, when SMS has one.
            val invite by androidx.compose.runtime.produceState<String?>(null) { if (give && own) value = com.yaz.contacts.core.handoff.ChatLink.invite(context) }
            val card = me?.let { d ->
                if (own) com.yaz.contacts.core.vcard.VCard.short(com.yaz.contacts.core.contacts.Shareable.keep(d, settingsStore.current.keptBack), look = true, chat = invite)
                else com.yaz.contacts.core.vcard.VCard.short(d, look = false)
            }
            com.yaz.contacts.feature.nfc.TapScreen(give = give, own = own, me = me, mePhoto = mePhoto, card = card, onBack = ::back, onCard = { text ->
                nav.popBackStack()
                nav.navigate("import?uri=" + Uri.encode("text:" + drafts.put(text)) + "&person=true")
            })
        }
        composable(Routes.CARD) {
            val cardScreen = LocalCardScreen.current
            // Opened from the editor, the card goes back to it as the previous screen's result; from Tidy up, it opens one.
            // https://developer.android.com/guide/navigation/use-graph/programmatic
            cardScreen(::back) { details ->
                val editor = nav.previousBackStackEntry?.takeIf { it.destination.route == Routes.EDIT }
                if (editor != null) {
                    editor.savedStateHandle["card"] = drafts.put(details)
                    nav.popBackStack()
                } else {
                    nav.popBackStack()
                    nav.navigate(Routes.edit(null, drafts.put(details)))
                }
            }
        }
        composable(Routes.SCAN) {
            com.yaz.contacts.feature.scan.ScanScreen(onBack = ::back, onCard = { text ->
                nav.popBackStack()
                nav.navigate("import?uri=" + Uri.encode("text:" + drafts.put(text)) + "&person=true")
            })
        }
        composable(Routes.UNDO) { ReadableScroll { com.yaz.contacts.feature.tidy.UndoScreen(onBack = ::back) } }
        composable(Routes.TRASH) { ReadableScroll { TrashScreen(onBack = ::back, onRestored = { }) } }
        composable(Routes.LABEL, arguments = listOf(navArgument("id") { type = NavType.LongType })) { entry ->
            val id = entry.arguments?.getLong("id") ?: return@composable
            ReadableScroll { LabelScreen(id, onBack = ::back, onOpen = { nav.navigate(Routes.contact(it)) }) }
        }
    }
    // After the NavHost, so it takes the back gesture before the NavHost's
    // predictive pop can.
    PlainBack(nav)
}

/**
 * ContactEditorActivity's onSaveFinished: an editor that is to finish on save (mFinishActivityOnSaveCompleted, here the
 * one the caller asked for) sets the saved contact as its result ([setResult]); else the saved contact is shown in the
 * app and the editor finishes. An editor opened over a page or the list goes back to it, which shows what was saved.
 * https://raw.githubusercontent.com/LineageOS/android_packages_apps_Contacts/lineage-24.0/src/com/android/contacts/activities/ContactEditorActivity.java#onSaveFinished
 */
private fun onSaveFinished(nav: NavHostController, saved: ContactWriter.Saved, setResult: ((Intent?) -> Unit)?, startActivityInApp: Boolean) {
    val resultIntent = Intent().setData(saved.uri)
    if (setResult != null) setResult(resultIntent)
    else if (startActivityInApp) nav.navigate(Routes.contact(saved.contactId)) { popUpTo(Routes.EDIT) { inclusive = true } }
    else nav.popBackStack()
}

/**
 * ContactSelectionActivity's startActivityAndForwardResult: the chooser hands what it was given to the editor and
 * finishes, so Back from there leaves to whoever asked for the chooser.
 * https://raw.githubusercontent.com/LineageOS/android_packages_apps_Contacts/lineage-24.0/src/com/android/contacts/activities/ContactSelectionActivity.java#startActivityAndForwardResult
 */
private fun startActivityAndForwardResult(nav: NavHostController, intent: String) {
    // Forward extras to the new activity (the draft's id, in the route), then finish this one.
    nav.navigate(intent) { popUpTo(Routes.CHOOSE) { inclusive = true } }
}

/** The list, the way to a new contact floating over it, the first launch page until closed. */
@Composable
private fun Main(onOpen: (Long) -> Unit, onMakeMe: () -> Unit, onEdit: (Long) -> Unit, onScan: () -> Unit, onPoster: (Long) -> Unit, onTap: () -> Unit, onGive: (Long) -> Unit, onPrivate: (String) -> Unit, onOpenSettings: () -> Unit, onOpenTidy: () -> Unit, onAdd: () -> Unit, onImport: (Uri) -> Unit, onImportText: (String) -> Unit) {
    val store: SettingsStore = koinInject()
    var showWelcome by rememberSaveable { mutableStateOf(!store.current.welcomeSeen) }
    val settings by store.settings.collectAsState()
    // Settings > Guide asks for the welcome pages again, then the show (as Dialer's DialerApp).
    // Opened again from Settings once it was closed: the button reads Done (Language's `reopened`, read on entry,
    // since closing the first guide sets welcomeSeen while the screen is still leaving), as SMS's Main.
    var reopened by rememberSaveable { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(settings.welcomeSeen) {
        if (!settings.welcomeSeen) {
            if (!showWelcome) reopened = true
            showWelcome = true
        }
    }
    if (!showWelcome && !BuildConfig.DEBUG) UpdatePrompt(settings.updates, BuildConfig.VERSION_NAME)

    val look = LocalGlass.current
    val backdrop = rememberGlassBackdrop()
    // A wide window shows the list and the person side by side.
    var picked by rememberSaveable { mutableStateOf<Long?>(null) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= 840.dp
        Box(Modifier.fillMaxSize().then(if (look != null) Modifier.glassSource(backdrop, look) else Modifier)) {
            if (!wide) {
                ReadableScroll { ListScreen(onOpen = onOpen, onOpenPrivate = onPrivate, onMakeMe = onMakeMe, onOpenSettings = onOpenSettings, onOpenTidy = onOpenTidy, onImport = onImport, onImportText = onImportText) }
            } else androidx.compose.foundation.layout.Row(Modifier.fillMaxSize()) {
                Box(Modifier.weight(0.42f).fillMaxSize()) {
                    ListScreen(onOpen = { picked = it }, onOpenPrivate = onPrivate, onMakeMe = { picked = null; onMakeMe() }, onOpenSettings = onOpenSettings, onOpenTidy = onOpenTidy, onImport = onImport, onImportText = onImportText)
                }
                Box(Modifier.weight(0.58f).fillMaxSize()) {
                    // On the theme's effects spring, as every animation here.
                    // https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/MaterialTheme.kt#motionScheme
                    androidx.compose.animation.Crossfade(picked, animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec(), label = "pane") { id ->
                        if (id == null) com.yaz.contacts.ui.component.EmptyZone(
                            title = "Choose someone",
                            message = "",
                            icon = AppIcons.Person,
                            modifier = Modifier.fillMaxSize()
                        ) else ContactScreen(id = id, onBack = { picked = null }, onEdit = onEdit, onDeleted = { picked = null }, onMoved = { picked = it }, onScan = onScan, onPoster = onPoster, onTap = onTap, onPrivate = { picked = null; onPrivate(it) }, onGive = onGive)
                    }
                }
            }
        }
        CompositionLocalProvider(LocalGlassBackdrop provides backdrop.takeIf { look != null }) {
            // Above the sections' pill at the bottom of the list; side by side, over the list alone, never the person.
            Box(if (wide) Modifier.fillMaxWidth(0.42f).fillMaxHeight() else Modifier.fillMaxSize()) {
                MovableAddButton(onClick = onAdd, above = com.yaz.contacts.ui.component.DockClearance)
            }
        }
        // The guide stays drawn while the app opens from the Start button outward. Not saved: a turn of the screen ends it.
        // Ported from FrontrApp's MainTabs, its guide overlay and closeWelcome:
        // https://github.com/213YaZ786/Frontr/blob/main/app/src/main/java/com/frontr/app/navigation/FrontrApp.kt#MainTabs
        // not ported: MainTabs (its tabs, dock and pager; Main here is the list's own frame, only the guide part is taken)
        // not ported: go (MainTabs' tab switch; Contacts' guide has no tab to land on, so no openAccounts either)
        // not ported: the predictive back's progress (the app turns predictive back off, PlainBack; a plain BackHandler
        // closes the guide)
        val startReveal = remember { StartRevealState() }
        var revealing by remember { mutableStateOf(false) }
        LaunchedEffect(revealing) {
            if (revealing) startReveal.startRipple { revealing = false }
        }

        // [origin] is the Start button's centre, null when the guide closes any other way (back).
        fun closeWelcome(origin: Offset? = null) {
            showWelcome = false
            reopened = false
            if (!store.current.welcomeSeen) store.update { it.copy(welcomeSeen = true) }
            if (origin != null && origin != Offset.Unspecified) {
                startReveal.origin = origin
                startReveal.currentPlayTime = 0f
                revealing = true
            }
        }
        BackHandler(enabled = showWelcome) { closeWelcome() }

        // Above the list and the add button. A Surface also stops touches from reaching the screen underneath.
        if (showWelcome || revealing) {
            // Opaque over the app, with the page's ground and its ambient light. While the reveal runs, a hole opens in it.
            Surface(
                Modifier
                    .fillMaxSize()
                    .then(if (revealing) Modifier.startRevealHole(startReveal) else Modifier)
                    .glassGround(LocalGlass.current, MaterialTheme.colorScheme.background),
                color = Color.Transparent,
                contentColor = MaterialTheme.colorScheme.onBackground
            ) {
                Readable {
                    WelcomeScreen(reopened = reopened, onStart = { origin -> closeWelcome(origin) })
                }
            }
        }
        // The sparkle ripple over the guide and the app, gone with the reveal.
        if (revealing) StartRevealOverlay(startReveal)
    }
}

/**
 * The way to a new contact: a round pane of glass washed with the accent.
 * A tap opens it; held, it lifts and follows the finger anywhere, and
 * stays where it is let go, kept for next time. Until moved it sits at
 * the thumb's side, [above] the bottom edge. Left-handed its place is
 * mirrored, the usual one and the kept one, which is stored as a right
 * hand's: FlorisBoard's ImeUi lays its OneHandedPanel on the other side
 * by OneHandedMode.
 * https://raw.githubusercontent.com/florisboard/florisboard/v0.5.2/app/src/main/kotlin/dev/patrickgold/florisboard/FlorisImeService.kt#ImeUi
 * not ported: ImeUi's keyboard, IME window and OneHandedPanel's weight (platform: an app, no keyboard)
 */
@Composable
internal fun MovableAddButton(onClick: () -> Unit, above: Dp) {
    val haptics = rememberHaptics()
    val store: SettingsStore = koinInject()
    val settings by store.settings.collectAsState()
    val look = LocalGlass.current
    val backdrop = LocalGlassBackdrop.current
    val density = LocalDensity.current
    val longPress = LocalViewConfiguration.current.longPressTimeoutMillis
    val oneHandedMode = if (LocalLeftHanded.current) OneHandedMode.START else OneHandedMode.END

    BoxWithConstraints(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(12.dp)) {
        val side = with(density) { ButtonSize.toPx() }
        val roomX = (constraints.maxWidth - side).coerceAtLeast(0f)
        val roomY = (constraints.maxHeight - side).coerceAtLeast(0f)
        // Inside the letter rail's 40 dp at the list's edge (12 dp of it this box's own padding), so it covers no letter.
        val usual = with(density) { Offset(roomX - 28.dp.toPx(), roomY - above.toPx()) }
        // A place saved before the pill at the bottom came stays above it.
        val saved = (if (settings.addX >= 0f) Offset(settings.addX * roomX, settings.addY * roomY) else null)?.let { Offset(it.x, minOf(it.y, usual.y)) }
        var dragging by remember { mutableStateOf<Offset?>(null) }
        val at = dragging ?: (saved ?: usual).let { if (oneHandedMode == OneHandedMode.START) Offset(roomX - it.x, it.y) else it }
        val current by rememberUpdatedState(at)
        val lift by animateFloatAsState(if (dragging != null) 1.14f else 1f, MaterialTheme.motionScheme.fastSpatialSpec(), label = "lift")
        val base = Modifier
            .offset { IntOffset(at.x.roundToInt(), at.y.roundToInt()) }
            .size(ButtonSize)
            .graphicsLayer {
                scaleX = lift
                scaleY = lift
            }
        Box(
            contentAlignment = Alignment.Center,
            modifier = when {
                // A FAB's resting elevation, as the kit's FloatingAction gives it (FabPrimaryContainerTokens'
                // ContainerElevation, Level3); the glass draws inside the circle only, so the shadow is not clipped.
                look != null && backdrop != null -> base.glassFloating(backdrop, CircleShape, look, tint = look.accentTint, lens = 1.4f, shadowElevation = ElevationTokens.Level3)
                else -> base.clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer)
            }
                .semantics {
                    role = Role.Button
                    contentDescription = "New contact"
                    // Its taps are read below by hand, so TalkBack is given the press here.
                    onClick(label = null) { onClick(); true }
                }
                .pointerInput(roomX, roomY, oneHandedMode) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        val up = withTimeoutOrNull(longPress) { waitForUpOrCancellation() }
                        if (up != null) {
                            haptics.firm()
                            onClick()
                            return@awaitEachGesture
                        }
                        haptics.firm()
                        var where = current
                        dragging = where
                        drag(down.id) { change ->
                            val d = change.positionChange()
                            change.consume()
                            where = Offset((where.x + d.x).coerceIn(0f, roomX), (where.y + d.y).coerceIn(0f, roomY))
                            dragging = where
                        }
                        haptics.tick()
                        val placed = where
                        store.update {
                            it.copy(
                                addX = if (roomX > 0f) (if (oneHandedMode == OneHandedMode.START) roomX - placed.x else placed.x) / roomX else 1f,
                                addY = if (roomY > 0f) placed.y / roomY else 1f
                            )
                        }
                        dragging = null
                    }
                }
        ) {
            // On the glass the sign reads against the accent wash over the ground, not its container.
            // https://raw.githubusercontent.com/213YaZ786/Dialer/main/app/src/main/java/com/yaz/dialer/navigation/DialerApp.kt#L994-L1001
            val scheme = MaterialTheme.colorScheme
            val sign = if (look != null && backdrop != null) chosenTint(look, scheme) else scheme.onPrimaryContainer
            Icon(AppIcons.PersonAdd, contentDescription = null, tint = sign)
        }
    }
}

private val ButtonSize = 64.dp
