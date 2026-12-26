package com.yaz.contacts.feature.list

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ShapeDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yaz.contacts.core.contacts.Contact
import com.yaz.contacts.core.contacts.Contacts
import com.yaz.contacts.core.dial.Numbers
import com.yaz.contacts.core.handoff.Reach
import com.yaz.contacts.feature.common.ListHeading
import com.yaz.contacts.feature.common.PersonLine
import com.yaz.contacts.ui.component.ContactAvatar
import com.yaz.contacts.ui.component.PillMenuState
import com.yaz.contacts.ui.component.ZoneSurface
import com.yaz.contacts.ui.component.rememberPillMenu
import com.yaz.contacts.ui.component.rememberHaptics
import com.yaz.contacts.ui.component.PageGutter
import com.yaz.contacts.ui.icon.AppIcons
import com.yaz.contacts.ui.theme.AnswerGreen

/**
 * The left tab: everything that changes, the list of everyone stays plain.
 * The user's card, cards shared with them, people to keep in touch with,
 * numbers talked with often but not saved, the birthdays of the week, and
 * the people talked with or added lately.
 */
@Composable
fun ForYouPage(
    people: List<Contact>,
    lately: List<Contact>,
    me: Contact?,
    onMe: () -> Unit,
    lastFirst: Boolean,
    padding: PaddingValues,
    onOpen: (Long) -> Unit,
    state: androidx.compose.foundation.lazy.LazyListState
) {
    val context = LocalContext.current
    // Today by the phone's clock (System.currentTimeMillis, which a test holds still).
    val today = java.time.Instant.ofEpochMilli(System.currentTimeMillis()).atZone(java.time.ZoneId.systemDefault()).toLocalDate()
    val birthdays = remember(people, today) { Contacts.birthdays(people, today) }
    val anniversaries = remember(people, today) { Contacts.birthdays(people, today) { it.anniversary } }
    LazyColumn(
        state = state,
        modifier = Modifier.fillMaxSize(),
        // 12 dp under the header's buttons, 4 dp of them the header's own: Dialer's tabs start there.
        contentPadding = PaddingValues(start = PageGutter, end = PageGutter, top = padding.calculateTopPadding() + 8.dp, bottom = padding.calculateBottomPadding()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        item(key = "me") {
            val card = me ?: NO_CARD
            PersonLine(
                name = if (card === NO_CARD) "My card" else card.name.ifBlank { "My card" },
                photo = card.photo,
                subtitle = if (card === NO_CARD) "Make yours" else "My card",
                starred = false,
                onOpen = onMe
            )
        }
        item(key = "shared") { SharedWithYouCard(people, onOpen) }
        item(key = "touch") { KeepInTouch(people, onOpen) }
        item(key = "often") {
            val save = LocalSave.current
            TalkedOften(people, onSave = { number -> save.value?.invoke(number) })
        }
        if (birthdays.isNotEmpty() || anniversaries.isNotEmpty()) item(key = "bday") { BirthdayCardShown(birthdays, onOpen, anniversaries) }
        if (lately.isNotEmpty()) {
            item(key = "lately/title") { ListHeading("Talked with or added lately") }
            items(lately, key = { "l/${it.id}" }) { c ->
                PersonLine(
                    name = Contacts.shown(c, lastFirst),
                    photo = c.photo,
                    subtitle = c.phones.firstOrNull()?.let { Numbers.format(context, it) } ?: c.emails.firstOrNull(),
                    starred = c.starred,
                    onOpen = { onOpen(c.id) },
                    look = c.look
                )
            }
        }
    }
}

/**
 * The right tab: the few favourites as large cards, two to a row (one on a
 * narrow screen is never the case: a phone is wide enough for two), their
 * face big, their name, and a call or a message in one tap. A long press
 * lifts the card into the person's long press menu, [menu], the one their
 * line in All opens (requests.md point 6), as the list's line wires it: the
 * kit's PillMenu tracker on the card, its open() on the long press.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FavoriteCards(favorites: List<Contact>, padding: PaddingValues, onOpen: (Long) -> Unit, menu: @Composable (Contact, PillMenuState) -> Unit, state: androidx.compose.foundation.lazy.LazyListState) {
    val context = LocalContext.current
    val haptics = rememberHaptics()
    LazyColumn(
        state = state,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = PageGutter, end = PageGutter, top = padding.calculateTopPadding() + 8.dp, bottom = padding.calculateBottomPadding()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        items(favorites.chunked(2), key = { row -> "fav/" + row.joinToString("-") { it.id.toString() } }) { row ->
          // The names of a row whole, wrapping, at one size: a single long word shrinks last, never under 14 sp (the
          // kit's rememberGroupLabelSize over the two names). Measured out here, since the row below asks its cards
          // for their intrinsic height, which a BoxWithConstraints inside them cannot answer.
          androidx.compose.foundation.layout.BoxWithConstraints(Modifier.widthIn(max = 640.dp).fillMaxWidth()) {
            // Hyphens.Auto with LineBreak.Simple, as the kit's WholeText: Android breaks after a hyphen only then, so
            // "Marie-Christine" is never cut inside a word on a narrow card.
            val nameStyle = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold, lineBreak = LineBreak.Simple, hyphens = Hyphens.Auto)
            val nameSize = com.yaz.contacts.ui.component.rememberGroupLabelSize(row.map { it.name }, nameStyle, (maxWidth - 12.dp) / 2 - 20.dp)
            // The two of a row as tall as each other, the actions on one line.
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.widthIn(max = 640.dp).fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Max)) {
                row.forEach { c -> key(c.id) {
                    // A card on the page: Material 3's extra large corner, 28 dp (ShapeDefaults,
                    // https://developer.android.com/reference/kotlin/androidx/compose/material3/ShapeDefaults).
                    val shape = ShapeDefaults.ExtraLarge
                    // The card is what lifts: the tracker records it, the long press opens its menu (open() gives the firm tick).
                    val held = rememberPillMenu()
                    menu(c, held)
                    ZoneSurface(
                        shape = shape,
                        modifier = Modifier.weight(1f).fillMaxHeight().then(held.tracker).clip(shape).combinedClickable(
                            onClick = { haptics.tick(); onOpen(c.id) },
                            onLongClickLabel = "More",
                            onLongClick = held::open
                        )
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxSize().padding(top = 18.dp, bottom = 14.dp, start = 10.dp, end = 10.dp)) {
                            ContactAvatar(c.name, c.photoFull ?: c.photo, 104.dp, look = c.look?.forAvatar())
                            Spacer(Modifier.height(10.dp))
                            // The name whole: the card grows with it, its row's twin with it (IntrinsicSize.Max).
                            Text(c.name, style = nameStyle.copy(fontSize = nameSize, lineHeight = nameStyle.lineHeight * (nameSize.value / nameStyle.fontSize.value)), textAlign = TextAlign.Center)
                            Spacer(Modifier.weight(1f).height(10.dp))
                            val number = c.phones.firstOrNull()
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                if (number != null) RoundAction(AppIcons.Call, "Call", AnswerGreen) { Reach.call(context, number) }
                                if (number != null && Reach.canMessage(context)) RoundAction(AppIcons.Message, "Message", MaterialTheme.colorScheme.primary) { Reach.message(context, listOf(number)) }
                                if (number == null) c.emails.firstOrNull()?.let { email -> RoundAction(AppIcons.Email, "Email", MaterialTheme.colorScheme.primary) { Reach.email(context, listOf(email)) } }
                            }
                        }
                    }
                } }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
          }
        }
    }
}

@Composable
private fun RoundAction(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, tint: androidx.compose.ui.graphics.Color, onClick: () -> Unit) {
    val haptics = rememberHaptics()
    ZoneSurface(shape = CircleShape, modifier = Modifier.size(48.dp).clip(CircleShape).combinedClickableCompat(label) { haptics.tick(); onClick() }) {
        Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) { Icon(icon, contentDescription = label, tint = tint) }
    }
}

@OptIn(ExperimentalFoundationApi::class)
private fun Modifier.combinedClickableCompat(label: String, onClick: () -> Unit) = this.combinedClickable(onClickLabel = label, onClick = onClick)
