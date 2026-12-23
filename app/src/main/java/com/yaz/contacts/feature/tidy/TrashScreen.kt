package com.yaz.contacts.feature.tidy

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.yaz.contacts.data.contacts.ContactStore
import com.yaz.contacts.data.contacts.Trash
import com.yaz.contacts.data.settings.SettingsStore
import com.yaz.contacts.feature.common.PersonLine
import com.yaz.contacts.feature.common.rememberUndo
import com.yaz.contacts.ui.component.BoldButton
import com.yaz.contacts.ui.component.EmptyZone
import com.yaz.contacts.ui.component.QuietButton
import com.yaz.contacts.ui.component.FloatingFrame
import com.yaz.contacts.ui.component.FloatingTop
import com.yaz.contacts.ui.component.ZoneAlertDialog
import com.yaz.contacts.ui.component.rememberHaptics
import com.yaz.contacts.ui.component.PageGutter
import com.yaz.contacts.ui.icon.AppIcons
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

/**
 * A contact leaving the trash for good is asked first, as AOSP's ContactDeletionInteraction shows its question: the icon,
 * the question, Cancel, then the action.
 * https://raw.githubusercontent.com/LineageOS/android_packages_apps_Contacts/lineage-24.0/src/com/android/contacts/interactions/ContactDeletionInteraction.java#showDialog
 */
@Composable
private fun ShowDialog(what: String, onDismiss: () -> Unit, doDeleteContact: () -> Unit) {
    // The positive button.
    fun onClick() = doDeleteContact()
    ZoneAlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(AppIcons.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
        title = { Text("Delete $what for good?") },
        confirmButton = { BoldButton(filled = true, onClick = { onClick() }) { Text("Delete", color = MaterialTheme.colorScheme.error) } },
        dismissButton = { QuietButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

/** Deleted contacts while they wait: each can come back as it was, or go for good. */
@Composable
fun TrashScreen(
    onBack: () -> Unit, onRestored: (Long) -> Unit,
    // The deleted contacts as the trash's folder reads them; a screenshot test gives fixed ones, the folder being empty on the JVM.
    shown: List<Trash.Entry>? = null
) {
    val trash: Trash = koinInject()
    val store: ContactStore = koinInject()
    val settingsStore: SettingsStore = koinInject()
    val settings by settingsStore.settings.collectAsState()
    val stored by trash.entries.collectAsState()
    val entries = shown ?: stored
    val haptics = rememberHaptics()
    val scope = rememberCoroutineScope()
    val undo = rememberUndo()
    var emptying by remember { mutableStateOf(false) }
    var forgetting by remember { mutableStateOf<Trash.Entry?>(null) }
    LaunchedEffect(Unit) { trash.load(settings.trashDays) }

    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    FloatingFrame(
        bottom = 24.dp,
        scroll = listState,
        softEdge = true,
        // The title bare and pinned, no back arrow (the system back leaves); Empty the trash ends the list, under the
        // people it empties (Frontr's point 55).
        // https://github.com/213YaZ786/Frontr/blob/main/app/src/main/java/com/frontr/app/feature/search/SearchScreen.kt#SearchScreen
        top = { FloatingTop(title = "Trash") }
    ) { padding ->
        if (entries.isEmpty()) {
            EmptyZone(title = "The trash is empty", message = "", icon = AppIcons.DeleteOutline, modifier = Modifier.fillMaxSize().padding(padding))
            return@FloatingFrame
        }
        // Lines move and fade on the theme's springs, as every animation here.
        // https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/MaterialTheme.kt#motionScheme
        val motion = MaterialTheme.motionScheme
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(start = PageGutter, end = PageGutter, top = padding.calculateTopPadding() + 4.dp, bottom = padding.calculateBottomPadding()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxSize()
        ) {
            items(entries, key = { it.id }) { e ->
                Box(Modifier.animateItem(fadeInSpec = motion.defaultEffectsSpec(), placementSpec = motion.defaultSpatialSpec(), fadeOutSpec = motion.fastEffectsSpec())) {
                    PersonLine(
                        name = e.name.ifBlank { "No name" },
                        photo = null,
                        subtitle = "Deleted " + DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(e.deletedAt)),
                        starred = false,
                        onOpen = {},
                        trailing = {
                            Row {
                                TextButton(onClick = {
                                    scope.launch {
                                        val saved = trash.restore(e, store.accounts())
                                        if (saved != null) {
                                            haptics.done()
                                            undo.show("${e.name} is back", null)
                                            onRestored(saved.contactId)
                                        } else haptics.reject()
                                    }
                                }) { Text("Restore") }
                                IconButton(onClick = {
                                    haptics.tick()
                                    forgetting = e
                                }) { Icon(AppIcons.Close, "Delete for good") }
                            }
                        }
                    )
                }
            }
            item(key = "empty") {
                BoldButton(onClick = { emptying = true }, modifier = Modifier.padding(top = 16.dp)) {
                    // https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/Button.kt#ButtonDefaults
                    Icon(AppIcons.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(ButtonDefaults.IconSize))
                    Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                    Text("Empty the trash", color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
    forgetting?.let { e ->
        ShowDialog(e.name.ifBlank { "this contact" }, onDismiss = { forgetting = null }) {
            forgetting = null
            haptics.reject()
            scope.launch { trash.forget(e) }
        }
    }
    if (emptying) {
        ZoneAlertDialog(
            onDismissRequest = { emptying = false },
            title = { Text("Empty the trash?") },
            text = { Text(if (entries.size == 1) "1 contact gone for good" else "${entries.size} contacts gone for good") },
            confirmButton = {
                BoldButton(filled = true, onClick = {
                    emptying = false
                    haptics.reject()
                    scope.launch { trash.empty() }
                }) { Text("Empty", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { QuietButton(onClick = { emptying = false }) { Text("Cancel") } }
        )
    }
}

