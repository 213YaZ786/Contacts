package com.yaz.contacts.feature.pick

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ShapeDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.yaz.contacts.core.contacts.Contacts
import com.yaz.contacts.core.contacts.Details
import com.yaz.contacts.core.dial.Numbers
import com.yaz.contacts.data.contacts.ContactStore
import com.yaz.contacts.data.settings.SettingsStore
import com.yaz.contacts.feature.common.LineWidth
import com.yaz.contacts.feature.common.PageButtons
import com.yaz.contacts.feature.common.PageButtonsRoom
import com.yaz.contacts.feature.common.PersonLine
import com.yaz.contacts.feature.main.SetupStep
import com.yaz.contacts.feature.main.SetupZone
import com.yaz.contacts.feature.main.rememberSetup
import com.yaz.contacts.ui.component.BoldButton
import com.yaz.contacts.ui.component.CARD_CONTENT_START
import com.yaz.contacts.ui.component.EmptyZone
import com.yaz.contacts.ui.component.softBottomEdge
import com.yaz.contacts.ui.component.FloatingFrame
import com.yaz.contacts.ui.component.FloatingTop
import com.yaz.contacts.ui.component.LoadingMark
import com.yaz.contacts.ui.component.SearchPill
import com.yaz.contacts.ui.component.ZoneSurface
import com.yaz.contacts.ui.component.rememberHaptics
import com.yaz.contacts.ui.component.PageGutter
import com.yaz.contacts.ui.icon.AppIcons
import org.koin.compose.koinInject

/**
 * What Android draws over the bottom of the window, the system bars, the keyboard and the display cutout, as one inset:
 * a list ends above it, so its last row can be scrolled clear of the keyboard, and at rest it ends where it did. The
 * model pads its whole content view by these insets; our pages run under the bars, so the same inset is the room given
 * at the bottom of each list.
 * https://raw.githubusercontent.com/LineageOS/android_packages_apps_Contacts/lineage-24.0/src/com/android/contacts/MoreContactUtils.java#setupEdgeToEdge
 */
@Composable
internal fun edgeToEdgeBottom(): Dp {
    val insets = WindowInsets.systemBars.union(WindowInsets.ime).union(WindowInsets.displayCutout)
    return insets.asPaddingValues().calculateBottomPadding()
}

/**
 * Another app gave a number or an address to keep: in a new contact, or
 * added to someone already here, chosen from the list.
 */
@Composable
fun ChooseScreen(
    adding: Details?, onClose: () -> Unit, onNew: () -> Unit, onExisting: (Long) -> Unit,
    // Everyone, as the store reads them; a screenshot test gives fixed people here, the store being empty on the JVM.
    everyone: List<com.yaz.contacts.core.contacts.Contact>? = null
) {
    val store: ContactStore = koinInject()
    val settingsStore: SettingsStore = koinInject()
    val settings by settingsStore.settings.collectAsState()
    val stored by store.contacts.collectAsState()
    val all = everyone ?: stored
    // Read again on coming back, as the list does: the permission may have been given meanwhile.
    var canRead by remember { mutableStateOf(store.canRead()) }
    LifecycleResumeEffect(Unit) {
        canRead = store.canRead()
        store.refresh()
        onPauseOrDispose { }
    }
    val setup = rememberSetup()
    val context = LocalContext.current
    val haptics = rememberHaptics()
    var query by rememberSaveable { mutableStateOf("") }
    val shown = remember(all, query, settings.sortOrder) { all?.let { Contacts.search(Contacts.sorted(it, settings.sortOrder), query) } }
    val what = adding?.phones?.firstOrNull()?.value?.let { Numbers.format(context, it) } ?: adding?.emails?.firstOrNull()?.value ?: adding?.name?.display()

    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    val bottomInset = edgeToEdgeBottom()
    // The title bare and pinned, no Close in a bar: Cancel is a button at the bottom, in the thumb's reach, and the
    // system back leaves too (Frontr's point 55, Suite U10).
    // https://github.com/213YaZ786/Frontr/blob/main/app/src/main/java/com/frontr/app/feature/search/SearchScreen.kt#SearchScreen
    // The buttons' measured height (PageButtons' room): the list ends above Cancel, at any font size.
    val buttonsRoom = remember { mutableStateOf(PageButtonsRoom) }
    FloatingFrame(
        bottom = buttonsRoom.value + 24.dp + bottomInset,
        scroll = listState,
        softEdge = true,
        overlay = {
            PageButtons(Modifier.align(Alignment.BottomCenter), room = buttonsRoom) {
                BoldButton(onClick = onClose) { Text("Cancel") }
            }
        },
        top = {
            FloatingTop(title = what?.let { "Add $it" } ?: "Add to contacts")
            Box(Modifier.fillMaxWidth().padding(top = 4.dp), contentAlignment = Alignment.TopCenter) { SetupZone() }
            Row(horizontalArrangement = Arrangement.Center, modifier = Modifier.fillMaxWidth().padding(horizontal = PageGutter, vertical = 6.dp)) {
                SearchPill(query, { query = it }, hint = "Find someone", modifier = Modifier.widthIn(max = 560.dp).weight(1f, fill = false).fillMaxWidth(), floating = true)
            }
        }
    ) { padding ->
        val list = shown
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(start = PageGutter, end = PageGutter, top = padding.calculateTopPadding() + 4.dp, bottom = padding.calculateBottomPadding()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            // Rows fade while more lie below, gone from Cancel's top edge down (the room less the 16 dp above it):
            // the kit's softBottomEdge.
            // https://raw.githubusercontent.com/android/snippets/main/compose/snippets/src/main/java/com/example/compose/snippets/graphics/GraphicsModifiersSnippets.kt#FadedEdgeBox
            modifier = Modifier.fillMaxSize().softBottomEdge({ buttonsRoom.value - 16.dp + bottomInset }, { if (listState.canScrollForward) 1f else 0f })
        ) {
            // The usual case first and clearly: a new person, in a large filled card.
            item(key = "new") {
                // A tile on the page: Material 3's extra large corner, 28 dp (ShapeDefaults,
                // https://developer.android.com/reference/kotlin/androidx/compose/material3/ShapeDefaults).
                val shape = ShapeDefaults.ExtraLarge
                androidx.compose.material3.Surface(
                    shape = shape,
                    color = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    // A filled card rests flat (Material's Level0 for a card on the page, Suite U19): its colour sets it apart.
                    onClick = {
                        haptics.firm()
                        onNew()
                    },
                    modifier = Modifier.widthIn(max = LineWidth).fillMaxWidth()
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 22.dp, vertical = 22.dp)) {
                        Box(
                            Modifier.size(52.dp).clip(androidx.compose.foundation.shape.CircleShape).background(MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.18f)),
                            contentAlignment = Alignment.Center
                        ) { Icon(AppIcons.PersonAdd, null, modifier = Modifier.size(28.dp)) }
                        Spacer(Modifier.width(18.dp))
                        Column {
                            Text("Create a new contact", style = MaterialTheme.typography.titleLarge)
                            what?.let { Text("With $it", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f)) }
                        }
                    }
                }
            }
            // Then, apart: the people already saved, to give them this number too; no heading while they cannot be read.
            if (list != null || canRead) item(key = "existing") {
                Text(
                    "Someone already saved",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.widthIn(max = LineWidth).fillMaxWidth().padding(start = CARD_CONTENT_START, top = 18.dp, bottom = 2.dp)
                )
            }
            when {
                // Refused: said once the setup card no longer asks, with its way back.
                list == null && !canRead -> if (setup.cardStep != SetupStep.CONTACTS) item(key = "refused") {
                    EmptyZone(title = "Contacts not allowed", message = "", icon = AppIcons.Contacts, actionLabel = "Allow", onAction = { setup.run(SetupStep.CONTACTS) })
                }
                list == null -> item { Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) { LoadingMark(size = 56.dp) } }
                else -> items(list, key = { it.id }) { c ->
                    PersonLine(
                        name = Contacts.shown(c, settings.lastNameFirst),
                        photo = c.photo,
                        subtitle = c.phones.firstOrNull()?.let { Numbers.format(context, it) } ?: c.emails.firstOrNull(),
                        starred = c.starred,
                        look = c.look,
                        onOpen = { onExisting(c.id) }
                    )
                }
            }
        }
    }
}
