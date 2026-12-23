package com.yaz.contacts.feature.pick

import android.content.Context
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import com.yaz.contacts.ui.component.ChoiceDialog
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.foundation.clickable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import com.yaz.contacts.core.contacts.Account
import com.yaz.contacts.core.dial.Numbers
import com.yaz.contacts.core.vcard.Card
import com.yaz.contacts.core.vcard.VCard
import com.yaz.contacts.data.contacts.ContactStore
import com.yaz.contacts.data.contacts.ContactWriter
import com.yaz.contacts.data.settings.SettingsStore
import com.yaz.contacts.feature.common.PageButtons
import com.yaz.contacts.feature.common.PageButtonsRoom
import com.yaz.contacts.feature.common.PersonLine
import com.yaz.contacts.feature.contact.accountLabel
import com.yaz.contacts.feature.main.SetupStep
import com.yaz.contacts.feature.main.rememberSetup
import com.yaz.contacts.ui.component.softBottomEdge
import com.yaz.contacts.ui.component.BoldButton
import com.yaz.contacts.ui.component.EmptyZone
import com.yaz.contacts.ui.component.FloatingFrame
import com.yaz.contacts.ui.component.FloatingPane
import com.yaz.contacts.ui.component.FloatingTop
import com.yaz.contacts.ui.component.LoadingMark
import com.yaz.contacts.ui.component.rememberHaptics
import com.yaz.contacts.ui.component.PageGutter
import com.yaz.contacts.ui.icon.AppIcons
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.compose.koinInject

/** One import: how far it is of its [totalCount] cards, and the page told when it ends. */
class ImportRequest internal constructor(val jobId: String, val totalCount: Int) {
    var currentCount by mutableIntStateOf(0)
        internal set
    internal var saved: Int? = null
    internal var page: ((Int) -> Unit)? = null
    private var told = false

    /** The page showing it, told the count saved, once, at once when it has ended; null while no page shows. */
    fun watch(listener: ((Int) -> Unit)?) {
        page = listener
        tell()
    }

    internal fun tell() {
        val count = saved ?: return
        val listener = page ?: return
        if (told) return
        told = true
        listener(count)
    }
}

/**
 * The imports, run outside the page that asked for them, on the application's scope (Android's coroutines best practices,
 * an external scope for work that outlives its screen: https://developer.android.com/kotlin/coroutines/coroutines-best-practices):
 * Back or the app lock never stops one half way, with no service and no notification. As the model's import goes on once
 * ImportVCardActivity is gone and its NotificationImportExportListener says how it ended, here the page is told when it
 * still shows, else a toast says it.
 */
class Imports(private val mContext: Context, private val writer: ContactWriter, private val scope: kotlinx.coroutines.CoroutineScope) {
    private val requests = HashMap<String, ImportRequest>()

    operator fun get(jobId: String): ImportRequest? = requests[jobId]

    /** Saves [cards] one after another into [account]; the id to find the import by. */
    fun start(cards: List<Card>, account: Account?, inPerson: Boolean): String {
        val request = ImportRequest(java.util.UUID.randomUUID().toString(), cards.size)
        requests[request.jobId] = request
        scope.launch {
            var count = 0
            for (card in cards) {
                val photo = card.photo?.let { bytes -> com.yaz.contacts.core.security.SafeImages.decode(mContext, bytes) }
                if (writer.save(null, card.details, account, photo) != null) {
                    count++
                    // Met in person: their encrypted chat starts in SMS, already proven.
                    val number = card.details.phones.firstOrNull()?.value
                    if (inPerson && card.chat != null && number != null) com.yaz.contacts.core.handoff.ChatLink.join(mContext, card.chat, number)
                }
                request.currentCount = count
            }
            request.saved = count
            when {
                request.page != null -> request.tell()
                count > 0 -> onImportFinished(request, count)
                else -> onImportFailed(request)
            }
        }
        return request.jobId
    }

    /**
     * https://raw.githubusercontent.com/LineageOS/android_packages_apps_Contacts/lineage-24.0/src/com/android/contacts/vcard/NotificationImportExportListener.java#onImportFinished
     * The model's finished notification becomes the toast of its handleMessage, without the tap that opens the contact.
     */
    private fun onImportFinished(request: ImportRequest, count: Int) {
        val description = when {
            count < request.totalCount -> "$count of ${request.totalCount} contacts imported"
            count == 1 -> "1 contact imported"
            else -> "$count contacts imported"
        }
        handleMessage(description)
    }

    /**
     * https://raw.githubusercontent.com/LineageOS/android_packages_apps_Contacts/lineage-24.0/src/com/android/contacts/vcard/NotificationImportExportListener.java#onImportFailed
     */
    private fun onImportFailed(request: ImportRequest) {
        handleMessage(if (request.totalCount == 1) "Could not import the contact" else "Could not import the contacts")
    }

    /**
     * https://raw.githubusercontent.com/LineageOS/android_packages_apps_Contacts/lineage-24.0/src/com/android/contacts/vcard/NotificationImportExportListener.java#handleMessage
     */
    private fun handleMessage(text: String): Boolean {
        android.widget.Toast.makeText(mContext, text, android.widget.Toast.LENGTH_LONG).show()
        return true
    }
}

/**
 * Contact cards from a file, a message or a QR code: read on the phone,
 * shown first, saved only when the user says so, in the account chosen.
 * [reading] is where the file is read and parsed, Dispatchers.IO by default; a screenshot test gives its own, so the
 * page is drawn on what it read (Android's coroutines best practices, "Inject Dispatchers":
 * https://developer.android.com/kotlin/coroutines/coroutines-best-practices).
 */
@Composable
fun ImportScreen(
    source: Uri?, text: String? = null, inPerson: Boolean = false, onClose: () -> Unit, onDone: (Int) -> Unit,
    reading: kotlin.coroutines.CoroutineContext = Dispatchers.IO
) {
    val context = LocalContext.current
    val store: ContactStore = koinInject()
    val imports: Imports = koinInject()
    val settingsStore: SettingsStore = koinInject()
    val haptics = rememberHaptics()
    var cards by remember { mutableStateOf<List<Card>?>(null) }
    var chosen by remember { mutableStateOf<Set<Int>>(emptySet()) }
    var accounts by remember { mutableStateOf<List<Account>>(emptyList()) }
    var account by remember { mutableStateOf<Account?>(null) }
    var choosingAccount by remember { mutableStateOf(false) }
    // The import this page started, kept with its saved state: the app lock takes the page away and gives it back.
    var started by rememberSaveable { mutableStateOf<String?>(null) }
    val running = started?.let { imports[it] }
    val ended by rememberUpdatedState(onDone)
    LifecycleStartEffect(running) {
        running?.watch { count ->
            if (count > 0) haptics.done() else haptics.reject()
            ended(count)
        }
        onStopOrDispose { running?.watch(null) }
    }
    // Why no card shows, said on the page; Try again reads the file once more.
    var error by remember { mutableStateOf<ImportError?>(null) }
    var attempt by remember { mutableIntStateOf(0) }
    // No setup card here: Save asks for contacts when they are refused, and the accounts are read again once allowed.
    val setup = rememberSetup()

    LaunchedEffect(source, text, attempt, store.canWrite()) {
        cards = null
        error = null
        accounts = store.accounts()
        val saved = settingsStore.current.defaultAccount
        account = accounts.firstOrNull { it.key == saved } ?: accounts.firstOrNull { it.type != null } ?: accounts.firstOrNull()
        // Null when the file could not be opened or read (gone, too large, refused): said as such, not as an empty file.
        val raw = withContext(reading) { text ?: source?.let { readText(context, it) } }
        val read = if (raw == null) emptyList() else withContext(reading) { VCard.parse(raw) }
        error = when {
            raw == null -> ImportError.UNREADABLE
            read.isEmpty() -> ImportError.NO_CONTACT
            else -> null
        }
        cards = read
        chosen = read.indices.toSet()
    }

    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    // The buttons' measured height (PageButtons' room): the list ends above them, at any font size.
    val buttonsRoom = remember { mutableStateOf(PageButtonsRoom) }
    // The title bare and pinned, no Close in a bar: Save (filled) and Cancel are two buttons at the bottom, in the
    // thumb's reach, as the editor has them (Frontr's point 55, Suite U10); the system back leaves too.
    // https://github.com/213YaZ786/Frontr/blob/main/app/src/main/java/com/frontr/app/feature/search/SearchScreen.kt#SearchScreen
    // The buttons' row: https://github.com/androidx/androidx/blob/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/AlertDialog.kt#AlertDialogFlowRow
    // not ported: SearchScreen (Frontr's search page; only its bare pinned title is taken here), AlertDialogFlowRow
    // (ported once, in feature/common/PageButtons.kt, which this page calls).
    FloatingFrame(
        bottom = buttonsRoom.value + 24.dp + navBottom,
        scroll = listState,
        softEdge = true,
        overlay = {
            PageButtons(Modifier.align(Alignment.BottomCenter), room = buttonsRoom) {
                val list = cards.orEmpty()
                if (running != null) {
                    LoadingMark(size = 48.dp)
                    Text("${running.currentCount} of ${running.totalCount}", style = MaterialTheme.typography.bodyMedium)
                } else {
                    if (list.isNotEmpty()) BoldButton(filled = true, enabled = chosen.isNotEmpty(), onClick = {
                        if (store.canWrite()) started = imports.start(chosen.sorted().map { list[it] }, account, inPerson)
                        else setup.run(SetupStep.CONTACTS)
                    }) { Text(if (chosen.size == 1) "Save contact" else "Save ${chosen.size} contacts") }
                    BoldButton(onClick = onClose) { Text("Cancel") }
                }
            }
        },
        top = {
            FloatingTop(title = cards?.let { if (it.size > 1) "${it.size} contacts" else "Contact card" } ?: "Contact card")
            if (accounts.size > 1 && !cards.isNullOrEmpty()) {
                Row(horizontalArrangement = Arrangement.Center, modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                    FloatingPane(shape = CircleShape, onClick = { choosingAccount = true }) {
                        // At least Material's 48 dp target, its words in the middle.
                        // https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/InteractiveComponentSize.kt#minimumInteractiveComponentSize
                        Text("Save in " + (account?.let(::accountLabel) ?: "This phone"), style = MaterialTheme.typography.labelLarge, modifier = Modifier.minimumInteractiveComponentSize().padding(horizontal = 16.dp, vertical = 9.dp))
                    }
                }
            }
        }
    ) { padding ->
        val list = cards
        val failed = error
        when {
            list == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { LoadingMark(size = 72.dp) }
            failed != null -> ErrorPanel(
                failed,
                onRetry = {
                    haptics.tick()
                    attempt++
                },
                modifier = Modifier.fillMaxSize().padding(top = padding.calculateTopPadding(), bottom = buttonsRoom.value + navBottom)
            )
            else -> LazyColumn(
                state = listState,
                contentPadding = PaddingValues(start = PageGutter, end = PageGutter, top = padding.calculateTopPadding() + 4.dp, bottom = 24.dp + buttonsRoom.value + navBottom),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                // Rows fade while more lie below, gone from the buttons' top edge down (the room less the 16 dp above them):
                // the kit's softBottomEdge.
                // https://raw.githubusercontent.com/android/snippets/main/compose/snippets/src/main/java/com/example/compose/snippets/graphics/GraphicsModifiersSnippets.kt#FadedEdgeBox
                modifier = Modifier.fillMaxSize().softBottomEdge({ buttonsRoom.value - 16.dp + navBottom }, { if (listState.canScrollForward) 1f else 0f })
            ) {
                itemsIndexed(list) { i, card ->
                    PersonLine(
                        name = card.title.ifBlank { "No name" },
                        photo = null,
                        subtitle = card.details.phones.firstOrNull()?.value?.let { Numbers.format(context, it) } ?: card.details.emails.firstOrNull()?.value ?: card.details.organization.company.ifBlank { null },
                        starred = false,
                        selected = i in chosen,
                        look = card.details.look.takeIf { !it.isDefault },
                        onOpen = {
                            haptics.toggle(i !in chosen)
                            chosen = if (i in chosen) chosen - i else chosen + i
                        }
                    )
                }
            }
        }
    }
    if (choosingAccount) {
        // Glass capsules: Modules' ChoiceDialog (SMS's commit 8de995b is the model); a tap picks and closes.
        ChoiceDialog(
            title = "Save in",
            options = accounts.map { a -> a.key to accountLabel(a) },
            selected = account?.key,
            onPick = { key -> accounts.firstOrNull { it.key == key }?.let { account = it } },
            onDismiss = { choosingAccount = false }
        )
    }
}

/** Why a file shows no card: it could not be read at all, or it holds none. */
internal enum class ImportError { UNREADABLE, NO_CONTACT }

/** Whether trying again can help: Frontr's ErrorAction, without the log Contacts does not keep. */
private enum class ErrorAction { RETRY, NONE }

/** What the person reads of a failure: Frontr's Presentation, its headline alone (one short line, no explanation). */
private class Presentation(val headline: String, val action: ErrorAction)

/** Each failure in the user's words; a file that holds no card stays so on a second read, so it offers no retry. */
private fun ImportError.present(): Presentation = when (this) {
    ImportError.UNREADABLE -> Presentation("This file could not be read", ErrorAction.RETRY)
    ImportError.NO_CONTACT -> Presentation("This file holds no contact", ErrorAction.NONE)
}

/**
 * A failure said on the page: its name, and Try again where trying again can help. Drawn in the kit's EmptyZone,
 * centred in the room between the title and the buttons, so the page reads as one state, not a list with a note.
 * Ported from https://github.com/213YaZ786/Frontr/blob/main/app/src/main/java/com/frontr/app/ui/component/ErrorPanel.kt#ErrorPanel
 * not ported: the explanation line (one short line on a page, ui-rules 1), the ZoneSurface around it (a zone only
 * around what is tapped), ErrorAction.OPEN_LOG (Contacts keeps no activity log), AppError's taxonomy (two cases here).
 */
@Composable
private fun ErrorPanel(
    error: ImportError,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    val presentation = error.present()
    EmptyZone(
        title = presentation.headline,
        message = "",
        icon = AppIcons.Contacts,
        modifier = modifier,
        actionLabel = when (presentation.action) {
            ErrorAction.RETRY -> "Try again"
            ErrorAction.NONE -> null
        },
        onAction = onRetry
    )
}

/** The text of a card file, at most 20 MB, as UTF-8 (2.1 cards say their own charset per line). */
fun readText(context: Context, uri: Uri): String? = runCatching {
    context.contentResolver.openInputStream(uri)?.use { input ->
        val out = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(64 * 1024)
        var total = 0
        while (true) {
            val n = input.read(buffer)
            if (n < 0) break
            total += n
            if (total > 20 * 1024 * 1024) return@runCatching null
            out.write(buffer, 0, n)
        }
        out.toByteArray().decodeToString()
    }
}.getOrNull()
