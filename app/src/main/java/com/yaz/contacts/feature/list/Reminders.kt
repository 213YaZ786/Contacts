package com.yaz.contacts.feature.list

import android.content.Context
import android.database.sqlite.SQLiteException
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.ShapeDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.yaz.contacts.core.contacts.Contact
import com.yaz.contacts.core.dial.Numbers
import com.yaz.contacts.core.handoff.Reach
import com.yaz.contacts.core.handoff.Talks
import com.yaz.contacts.data.contacts.ContactStore
import com.yaz.contacts.data.settings.SettingsStore
import com.yaz.contacts.feature.common.LineWidth
import com.yaz.contacts.ui.component.ContactAvatar
import com.yaz.contacts.ui.component.ZoneSurface
import com.yaz.contacts.ui.component.rememberHaptics
import com.yaz.contacts.ui.icon.AppIcons
import com.yaz.contacts.ui.theme.AnswerGreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.koin.compose.koinInject

/**
 * For you's sections read together in one background pass and delivered once, as LineageOS Contacts' loader merges its
 * favorites with its contacts; the last delivery is kept while the app is open, so the tab comes back whole, and a later
 * change of the contacts delivers a new one.
 * https://raw.githubusercontent.com/LineageOS/android_packages_apps_Contacts/lineage-24.0/src/com/android/contacts/list/FavoritesAndContactsLoader.java#loadInBackground
 * not ported: mLoadFavorites (platform: For you always shows its sections)
 * not ported: MergeCursor (platform: no cursor crosses here)
 * not ported: getExtras (platform: no cursor crosses here)
 * not ported: extras (platform: no cursor crosses here)
 */
class FavoritesAndContactsLoader(private val context: Context, private val store: ContactStore) {
    private val _loaded = MutableStateFlow<Triple<Contact?, Map<Long, Long>, List<Pair<String, Int>>>?>(null)
    /** The user's card, when each person was last talked with, the numbers talked with often; null until first loaded. */
    val loaded: StateFlow<Triple<Contact?, Map<Long, Long>, List<Pair<String, Int>>>?> = _loaded.asStateFlow()

    // Delivered on the caller's side of the pass: a pass given up (its page left) delivers nothing, as a loader's
    // cancelled load.
    suspend fun loadInBackground(people: List<Contact>) {
        _loaded.value = withContext(Dispatchers.IO) {
            val favorites = loadFavoritesContacts()
            Triple(favorites.first, loadContacts(people), favorites.second)
        }
    }

    private suspend fun loadContacts(people: List<Contact>): Map<Long, Long> {
        val lastTalk = HashMap<Long, Long>()
        // Ignore NPEs, SQLiteExceptions and SecurityExceptions thrown by providers
        try {
            val pairs = people.flatMap { c -> c.phones.map { c.id to it } }
            pairs.chunked(500).forEach { chunk ->
                val at = Talks.last(context, chunk.map { it.second }) ?: return@forEach
                chunk.forEachIndexed { i, (id, _) -> if (at[i] > (lastTalk[id] ?: 0L)) lastTalk[id] = at[i] }
            }
        } catch (e: NullPointerException) {
            lastTalk.clear()
        } catch (e: SQLiteException) {
            lastTalk.clear()
        } catch (e: SecurityException) {
            lastTalk.clear()
        }
        return lastTalk
    }

    private suspend fun loadFavoritesContacts() = store.me() to Talks.frequent(context)
}

/**
 * People the user wants to keep in touch with and has not called or
 * written for longer than they chose, as Dialer and SMS know it; shown
 * when the list opens, no alarm of its own.
 */
@Composable
fun KeepInTouch(people: List<Contact>, onOpen: (Long) -> Unit) {
    val context = LocalContext.current
    val haptics = rememberHaptics()
    val loader: FavoritesAndContactsLoader = koinInject()
    val loaded by loader.loaded.collectAsState()
    val lastTalk = loaded?.second.orEmpty()
    val now = System.currentTimeMillis()
    val due = people.filter { (it.look?.every ?: 0) > 0 && it.phones.isNotEmpty() }.mapNotNull { c ->
        val last = lastTalk[c.id] ?: 0L
        val every = (c.look?.every ?: 0) * 24L * 3600 * 1000
        if (last > 0 && now - last > every) c to (now - last) / (24L * 3600 * 1000) else null
    }.sortedByDescending { it.second }
    if (due.isEmpty()) return
    // A card on the page: Material 3's extra large corner, 28 dp (ShapeDefaults,
    // https://developer.android.com/reference/kotlin/androidx/compose/material3/ShapeDefaults).
    ZoneSurface(shape = ShapeDefaults.ExtraLarge, modifier = Modifier.widthIn(max = LineWidth).fillMaxWidth()) {
        // Its heading and rows on the line of a person's row (PersonLine's 14 dp).
        Column(Modifier.padding(vertical = 6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 14.dp, top = 8.dp, bottom = 4.dp)) {
                Icon(AppIcons.History, null, tint = MaterialTheme.colorScheme.primary)
                Text("Keep in touch", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(start = 10.dp))
            }
            due.forEach { (c, days) ->
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable { haptics.tick(); onOpen(c.id) }.padding(start = 14.dp, end = 8.dp, top = 6.dp, bottom = 6.dp)) {
                    ContactAvatar(c.name, c.photo, 36.dp, look = c.look?.forAvatar())
                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                        com.yaz.contacts.feature.common.WrappedName(c.name, MaterialTheme.typography.titleMedium)
                        Text(if (days < 14) "$days days since you talked" else "${days / 7} weeks since you talked", style = MaterialTheme.typography.bodySmall)
                    }
                    if (Reach.canMessage(context)) IconButton(onClick = { haptics.tick(); Reach.message(context, listOf(c.phones.first())) }) { Icon(AppIcons.Message, "Write to ${c.name}", tint = MaterialTheme.colorScheme.primary) }
                    IconButton(onClick = { haptics.firm(); Reach.call(context, c.phones.first()) }) { Icon(AppIcons.Call, "Call ${c.name}", tint = AnswerGreen) }
                }
            }
        }
    }
}

/** Numbers the user talks with often but never saved, with a way to save them or wave them away. */
@Composable
fun TalkedOften(people: List<Contact>, onSave: (String) -> Unit) {
    val context = LocalContext.current
    val haptics = rememberHaptics()
    val store: SettingsStore = koinInject()
    val settings by store.settings.collectAsState()
    val hidden by org.koin.compose.koinInject<com.yaz.contacts.data.contacts.PrivateBook>().people.collectAsState()
    val saved = (people.flatMap { c -> c.phones.map { it.filter(Char::isDigit).takeLast(9) } } +
        hidden.flatMap { p -> p.details.phones.map { it.value.filter(Char::isDigit).takeLast(9) } }).toSet()
    val loader: FavoritesAndContactsLoader = koinInject()
    val loaded by loader.loaded.collectAsState()
    val shown = loaded?.third.orEmpty().filter { (n, _) -> n.filter(Char::isDigit).takeLast(9) !in saved && n !in settings.notToSave }.take(5)
    if (shown.isEmpty()) return
    ZoneSurface(shape = ShapeDefaults.ExtraLarge, modifier = Modifier.widthIn(max = LineWidth).fillMaxWidth()) {
        Column(Modifier.padding(vertical = 6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 14.dp, top = 8.dp, bottom = 4.dp)) {
                Icon(AppIcons.PersonAdd, null, tint = MaterialTheme.colorScheme.primary)
                Text("You talk with them often", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(start = 10.dp))
            }
            shown.forEach { (number, count) ->
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 8.dp, top = 4.dp, bottom = 4.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text(Numbers.format(context, number), style = MaterialTheme.typography.titleMedium)
                        Text("$count calls and messages lately", style = MaterialTheme.typography.bodySmall)
                    }
                    IconButton(onClick = { haptics.tick(); onSave(number) }) { Icon(AppIcons.PersonAdd, "Save $number", tint = MaterialTheme.colorScheme.primary) }
                    IconButton(onClick = {
                        haptics.tick()
                        store.update { it.copy(notToSave = it.notToSave + number) }
                    }) { Icon(AppIcons.Close, "Not this one") }
                }
            }
        }
    }
}
