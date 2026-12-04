package com.yaz.contacts.feature.tidy

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.ShapeDefaults
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import com.yaz.contacts.ui.component.BoldButton
import com.yaz.contacts.ui.component.QuietButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.yaz.contacts.core.contacts.Account
import com.yaz.contacts.data.contacts.Backups
import com.yaz.contacts.data.contacts.ContactStore
import com.yaz.contacts.feature.common.rememberUndo
import com.yaz.contacts.feature.contact.InfoRow
import com.yaz.contacts.feature.contact.InfoZone
import com.yaz.contacts.feature.contact.accountLabel
import com.yaz.contacts.ui.component.LoadingMark
import com.yaz.contacts.ui.component.ZoneAlertDialog
import com.yaz.contacts.ui.component.rememberHaptics
import com.yaz.contacts.ui.icon.AppIcons
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

/**
 * The encrypted backup in Tidy up: every contact in a file only a
 * passphrase opens, made here and read back on any phone with this app.
 * [failedBefore] starts it on a failed backup (a screenshot test draws that state).
 */
@Composable
fun BackupZone(accounts: List<Account>, failedBefore: Boolean = false) {
    val backups: Backups = koinInject()
    val store: ContactStore = koinInject()
    val haptics = rememberHaptics()
    val undo = rememberUndo()
    val scope = rememberCoroutineScope()
    var making by remember { mutableStateOf(false) }
    var passphrase by remember { mutableStateOf<CharArray?>(null) }
    var opening by remember { mutableStateOf<Uri?>(null) }
    var book by remember { mutableStateOf<Backups.Book?>(null) }
    var working by remember { mutableStateOf<String?>(null) }
    // The last backup could not be written: said on its own row, with Try again, until the next one is made.
    var failed by remember { mutableStateOf(failedBefore) }
    // The file chosen to restore did not open with that passphrase: said on the restore row, Try again asks again.
    var unread by remember { mutableStateOf<Uri?>(null) }

    val create = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        val pass = passphrase
        passphrase = null
        if (uri == null || pass == null) return@rememberLauncherForActivityResult
        working = "Sealing your contacts…"
        failed = false
        scope.launch {
            val n = backups.make(uri, pass)
            pass.fill(' ')
            working = null
            if (n >= 0) {
                haptics.done()
                undo.show(if (n == 1) "1 contact in the backup" else "$n contacts in the backup", null)
            } else {
                haptics.reject()
                failed = true
            }
        }
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> opening = uri }

    // What is under way is said on the page, under the rows, the mark turning beside it, never in a pane over the page
    // that only says it (requests.md point 5); the rows wait meanwhile. As Frontr's MoreComments says its loading:
    // https://github.com/213YaZ786/Frontr/blob/main/app/src/main/java/com/frontr/app/feature/post/PostDetailScreen.kt#MoreComments
    InfoZone("Encrypted backup") {
        InfoRow(
            AppIcons.Lock,
            "Make an encrypted backup",
            if (failed) "The backup could not be saved" else "For a new phone",
            onClick = if (working == null) ({ making = true }) else null,
            trailing = if (failed && working == null) ({ QuietButton(onClick = { making = true }) { Text("Try again") } }) else null
        )
        InfoRow(
            AppIcons.Restore,
            "Restore an encrypted backup",
            if (unread != null) "Wrong passphrase, or not a backup" else null,
            onClick = if (working == null) ({ open.launch(arrayOf("*/*")) }) else null,
            trailing = if (unread != null && working == null) ({ QuietButton(onClick = { opening = unread }) { Text("Try again") } }) else null
        )
        working?.let { what -> InfoRow(AppIcons.History, what, null, onClick = null, trailing = { LoadingMark(size = 22.dp) }) }
    }

    if (making) PassphraseDialog(twice = true, title = "Passphrase for the backup", onDismiss = { making = false }) { pass ->
        making = false
        passphrase = pass
        val day = java.time.LocalDate.now().toString()
        create.launch("contacts-$day.yazbackup")
    }
    opening?.let { uri ->
        PassphraseDialog(twice = false, title = "Passphrase of the backup", onDismiss = { opening = null }) { pass ->
            opening = null
            unread = null
            working = "Opening the backup…"
            scope.launch {
                val read = backups.read(uri, pass)
                pass.fill(' ')
                working = null
                if (read == null) {
                    haptics.reject()
                    unread = uri
                } else book = read
            }
        }
    }
    book?.let { b ->
        var account by remember { mutableStateOf(accounts.firstOrNull { it.type != null } ?: accounts.firstOrNull()) }
        ZoneAlertDialog(
            onDismissRequest = { book = null },
            icon = { Icon(AppIcons.Restore, null) },
            title = { Text("${b.people.size} contacts") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Backup of " + DateFormat.getDateTimeInstance(DateFormat.LONG, DateFormat.SHORT).format(Date(b.at)))
                    if (accounts.size > 1) accounts.forEach { a ->
                        QuietButton(onClick = { account = a }) { Text((if (a.key == account?.key) "● " else "○ ") + accountLabel(a)) }
                    }
                    Text("Added as new contacts", style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                BoldButton(filled = true, onClick = {
                    val chosen = account
                    book = null
                    working = "Restoring…"
                    scope.launch {
                        val n = backups.restore(b, chosen)
                        working = null
                        haptics.done()
                        undo.show("$n contacts restored", null)
                        store.refresh()
                    }
                }) { Text("Restore") }
            },
            dismissButton = { QuietButton(onClick = { book = null }) { Text("Cancel") } }
        )
    }
}

/** A passphrase typed out of sight; asked twice when it is being chosen, at least 10 characters. */
@Composable
fun PassphraseDialog(twice: Boolean, title: String, onDismiss: () -> Unit, onDone: (CharArray) -> Unit) {
    var first by remember { mutableStateOf("") }
    var second by remember { mutableStateOf("") }
    val ready = if (twice) first.length >= 10 && first == second else first.isNotEmpty()
    ZoneAlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(AppIcons.Lock, null) },
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (twice) Text("At least 10 characters, never recoverable", style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(
                    first, { first = it.take(200) }, label = { Text("Passphrase") }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    // A field inside a dialog: Material 3's large corner, 16 dp (ShapeDefaults,
                    // https://developer.android.com/reference/kotlin/androidx/compose/material3/ShapeDefaults).
                    shape = ShapeDefaults.Large, modifier = Modifier.fillMaxWidth()
                )
                if (twice) OutlinedTextField(
                    second, { second = it.take(200) }, label = { Text("Once more") }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    isError = second.isNotEmpty() && second != first,
                    shape = ShapeDefaults.Large, modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = { BoldButton(filled = true, enabled = ready, onClick = { onDone(first.toCharArray()) }) { Text("Continue") } },
        dismissButton = { QuietButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
