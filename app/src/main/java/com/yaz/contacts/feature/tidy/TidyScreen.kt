package com.yaz.contacts.feature.tidy

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ShapeDefaults
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.yaz.contacts.core.contacts.Account
import com.yaz.contacts.core.contacts.Duplicates
import com.yaz.contacts.data.contacts.ContactStore
import com.yaz.contacts.data.contacts.ContactWriter
import com.yaz.contacts.data.contacts.Transfer
import com.yaz.contacts.data.contacts.Trash
import com.yaz.contacts.data.settings.SettingsStore
import com.yaz.contacts.feature.common.rememberUndo
import com.yaz.contacts.feature.contact.InfoRow
import com.yaz.contacts.feature.contact.InfoZone
import com.yaz.contacts.feature.contact.accountLabel
import com.yaz.contacts.ui.component.BoldButton
import com.yaz.contacts.ui.component.ContactAvatar
import com.yaz.contacts.ui.component.QuietButton
import com.yaz.contacts.ui.component.FloatingFrame
import com.yaz.contacts.ui.component.FloatingTop
import com.yaz.contacts.ui.component.ZoneAlertDialog
import com.yaz.contacts.ui.component.ZoneSurface
import com.yaz.contacts.ui.component.rememberHaptics
import com.yaz.contacts.ui.component.PageGutter
import com.yaz.contacts.ui.icon.AppIcons
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

/**
 * Keeping the contacts in order: people saved twice joined into one,
 * labels, the trash, cards in and out of the phone, the SIM's contacts.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TidyScreen(
    onBack: () -> Unit, onOpen: (Long) -> Unit, onTrash: () -> Unit, onUndo: () -> Unit, onScan: () -> Unit, onTap: () -> Unit, onCard: () -> Unit, onLabel: (Long) -> Unit, onImport: (Uri) -> Unit, onImportText: (String) -> Unit,
    // Everyone and the labels, as the store reads them; a screenshot test gives fixed ones, the store being empty on the JVM.
    everyone: List<com.yaz.contacts.core.contacts.Contact>? = null, labels: List<com.yaz.contacts.core.contacts.Group>? = null
) {
    val store: ContactStore = koinInject()
    val writer: ContactWriter = koinInject()
    val trash: Trash = koinInject()
    val settingsStore: SettingsStore = koinInject()
    val settings by settingsStore.settings.collectAsState()
    val storedAll by store.contacts.collectAsState()
    val storedGroups by store.groups.collectAsState()
    val all = everyone ?: storedAll
    val groups = labels ?: storedGroups
    val inTrash by trash.entries.collectAsState()
    val context = LocalContext.current
    val haptics = rememberHaptics()
    val scope = rememberCoroutineScope()
    val undo = rememberUndo()
    LaunchedEffect(Unit) {
        store.refresh()
        trash.load(settings.trashDays)
    }
    val duplicates = remember(all) { Duplicates.find(all.orEmpty()) }
    var naming by remember { mutableStateOf(false) }
    val known by androidx.compose.runtime.produceState(emptyList<Account>()) { value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { store.accounts() } }

    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(onImport) }
    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/x-vcard")) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        val keys = all.orEmpty().map { it.lookup }.filter { it.isNotBlank() }
        scope.launch {
            val count = Transfer.export(context, keys, uri)
            if (count > 0) haptics.done() else haptics.reject()
            undo.show(if (count == 1) "1 contact saved to the file" else "$count contacts saved to the file", null)
        }
    }

    val pageScroll = rememberScrollState()
    FloatingFrame(
        bottom = 24.dp,
        scroll = pageScroll,
        // The title bare and pinned, no back arrow: the system back leaves (Frontr's point 55).
        // https://github.com/213YaZ786/Frontr/blob/main/app/src/main/java/com/frontr/app/feature/search/SearchScreen.kt#SearchScreen
        softEdge = true,
        top = { FloatingTop(title = "Tidy up") }
    ) { padding ->
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxSize().verticalScroll(pageScroll).padding(horizontal = PageGutter)
        ) {
            Spacer(Modifier.height(padding.calculateTopPadding()))
            // Joined with a comma, as AOSP Dialer's CallLogEntryText.java (https://android.googlesource.com/platform/packages/apps/Dialer/+/refs/heads/main/java/com/android/dialer/calllogutils/CallLogEntryText.java).
            InfoZone(if (duplicates.isEmpty()) "Saved twice" else "Saved twice, ${duplicates.size}") {
                if (duplicates.isEmpty()) InfoRow(AppIcons.CheckCircle, "No one is saved twice", null, onClick = null)
                duplicates.forEach { group ->
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
                        FlowRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            group.forEach { c ->
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(end = 4.dp)) {
                                    ContactAvatar(c.name, c.photo, 32.dp)
                                    // The name whole, wrapping in its button, a long word shrinking last.
                                    TextButton(onClick = { onOpen(c.id) }) { com.yaz.contacts.feature.common.WrappedName(c.name, MaterialTheme.typography.labelLarge) }
                                }
                            }
                        }
                        TextButton(onClick = {
                            scope.launch {
                                if (writer.merge(group.map { it.id })) {
                                    haptics.done()
                                    undo.show("Merged into one", null)
                                } else haptics.reject()
                            }
                        }) { Text("Merge") }
                    }
                }
                if (duplicates.size > 1) InfoRow(AppIcons.Merge, "Merge all", null, onClick = {
                    scope.launch {
                        var done = 0
                        duplicates.forEach { if (writer.merge(it.map { c -> c.id })) done++ }
                        haptics.done()
                        undo.show("$done merged", null)
                    }
                })
            }
            // How many contacts each account holds, as Google's sync card shows.
            InfoZone("Accounts") {
                val counts = remember(all, known) {
                    known.map { a -> a to all.orEmpty().count { c -> a.key in c.accounts } }.filter { it.second > 0 || it.first.type != null }
                }
                counts.forEach { (a, n) -> InfoRow(AppIcons.Account, accountLabel(a), if (n == 1) "1 contact" else "$n contacts", onClick = null) }
            }
            InfoZone("Labels") {
                groups.forEach { g -> InfoRow(AppIcons.Label, g.title, (if (g.count == 1) "1 contact, " else "${g.count} contacts, ") + accountName(g.account, known), onClick = { onLabel(g.id) }) }
                InfoRow(AppIcons.Add, "New label", null, onClick = { naming = true })
            }
            InfoZone("In and out") {
                InfoRow(AppIcons.PhotoCamera, "Scan a contact's QR code", null, onClick = onScan)
                InfoRow(AppIcons.ContactPage, "Scan a business card", null, onClick = onCard)
                if (context.packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_NFC)) InfoRow(AppIcons.Nfc, "Get a card by Drop", "Phone or NFC tag", onClick = onTap)
                InfoRow(AppIcons.Download, "Import from a file", "Contact cards (.vcf)", onClick = { importer.launch(arrayOf("text/x-vcard", "text/vcard", "text/directory", "text/plain", "application/octet-stream")) })
                InfoRow(AppIcons.Upload, "Export to a file", if (all.orEmpty().size == 1) "1 contact (.vcf)" else "${all.orEmpty().size} contacts (.vcf)", onClick = { exporter.launch("contacts.vcf") })
                InfoRow(AppIcons.SimCard, "Import from the SIM card", null, onClick = {
                    scope.launch {
                        val text = Transfer.simCards(context)
                        if (text.isBlank()) {
                            haptics.reject()
                            undo.show("No contact on the SIM card", null)
                        } else onImportText(text)
                    }
                })
            }
            BackupZone(known)
            InfoZone("Going back") {
                InfoRow(AppIcons.History, "Undo changes", "Up to 30 days back", onClick = onUndo)
                InfoRow(AppIcons.DeleteOutline, if (inTrash.isEmpty()) "Trash: empty" else "Trash: ${inTrash.size} deleted", "Kept ${settings.trashDays} days", onClick = onTrash)
            }
            Spacer(Modifier.height(24.dp))
            Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
        }
    }

    if (naming) {
        var title by remember { mutableStateOf("") }
        val accounts = known
        var account by remember { mutableStateOf<Account?>(accounts.firstOrNull { it.key == settings.defaultAccount } ?: accounts.firstOrNull { it.type != null } ?: accounts.firstOrNull()) }
        ZoneAlertDialog(
            onDismissRequest = { naming = false },
            icon = { androidx.compose.material3.Icon(AppIcons.Label, null) },
            title = { Text("New label") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    // A field inside a dialog: Material 3's large corner, 16 dp (ShapeDefaults,
                    // https://developer.android.com/reference/kotlin/androidx/compose/material3/ShapeDefaults).
                    OutlinedTextField(title, { title = it.take(60) }, label = { Text("Name") }, singleLine = true, shape = ShapeDefaults.Large, modifier = Modifier.fillMaxWidth())
                    if (accounts.size > 1) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        accounts.forEach { a ->
                            ZoneSurface(shape = RoundedCornerShape(50), accent = a.key == account?.key, onClick = { account = a }) {
                                // An account's name whole (a long address wraps, never cut).
                                com.yaz.contacts.feature.common.WrappedName(accountLabel(a), MaterialTheme.typography.labelLarge, modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp).widthIn(max = 240.dp))
                            }
                        }
                    }
                }
            },
            confirmButton = {
                BoldButton(filled = true, onClick = {
                    val a = account ?: return@BoldButton
                    if (title.isBlank()) return@BoldButton
                    naming = false
                    scope.launch { writer.createGroup(title, a)?.let { haptics.done(); onLabel(it) } }
                }) { Text("Create") }
            },
            dismissButton = { QuietButton(onClick = { naming = false }) { Text("Cancel") } }
        )
    }
}

private fun accountName(key: String, accounts: List<Account>): String =
    accounts.firstOrNull { it.key == key }?.let(::accountLabel) ?: if (key.isEmpty()) "This phone" else key.substringAfter('/')
