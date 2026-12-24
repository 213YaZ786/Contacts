package com.yaz.contacts.feature.edit

import com.yaz.contacts.core.contacts.Address
import com.yaz.contacts.core.contacts.Details
import com.yaz.contacts.core.contacts.Labelled
import com.yaz.contacts.core.contacts.Name
import org.junit.Assert.assertEquals
import org.junit.Test

class MergeTest {

    private fun phone(v: String) = Labelled(kind = 2, value = v)

    @Test
    fun anotherAppsNumberAddedOnlyWhenNew() {
        val base = Details(name = Name(given = "Joëlle"), phones = listOf(phone("06 98 76 54 32")), emails = listOf(Labelled(kind = 1, value = "jo@mail.fr")))
        val add = Details(name = Name(given = "Unknown"), phones = listOf(phone("+33698765432"), phone("0611111111")), emails = listOf(Labelled(kind = 1, value = "JO@mail.fr")))
        val merged = merge(base, add)
        assertEquals("Joëlle", merged.name.given)
        assertEquals(listOf("06 98 76 54 32", "0611111111"), merged.phones.map { it.value })
        assertEquals(1, merged.emails.size)
    }

    @Test
    fun aNewContactTakesTheGivenName() {
        val merged = merge(Details(), Details(name = Name(given = "Test", family = "Handoff"), phones = listOf(phone("0611111111"))))
        assertEquals("Handoff", merged.name.family)
        assertEquals(1, merged.phones.size)
    }

    // A note is not dropped on the ground: parseValues joins the two.
    // https://raw.githubusercontent.com/LineageOS/android_packages_apps_Contacts/lineage-24.0/tests/src/com/android/contacts/model/RawContactModifierTests.java#testParseExtrasIgnoreLimit
    @Test
    fun testParseExtrasIgnoreLimitNote() {
        val state = Details(note = Labelled(rowId = 4, kind = 0, value = "Met in 1843"))
        val extras = Details(note = Labelled(kind = 0, value = "Likes engines"))
        assertEquals(Labelled(rowId = 4, kind = 0, value = "Met in 1843\nLikes engines"), merge(state, extras).note)
    }

    // The model's testParseExtrasIgnoreLimit on its IM, and on the other rows a contact may hold many of: one already
    // there is not added twice.
    // https://raw.githubusercontent.com/LineageOS/android_packages_apps_Contacts/lineage-24.0/tests/src/com/android/contacts/model/RawContactModifierTests.java#testParseExtrasIgnoreLimit
    @Test
    fun testParseExtrasIgnoreLimit() {
        val im = Labelled(kind = 5, value = "example@example.com")
        val postal = Address(rowId = 4, kind = 1, street = "1600 Amphitheatre Parkway")
        val born = Labelled(rowId = 5, kind = 3, value = "1815-12-10")
        val state = Details(messengers = listOf(im), addresses = listOf(postal), events = listOf(born), relations = listOf(born), sips = listOf(im))
        val extras = Details(
            messengers = listOf(im), addresses = listOf(postal.copy(rowId = 0)), events = listOf(born.copy(rowId = 0), born.copy(rowId = 0, kind = 1)),
            relations = listOf(born.copy(rowId = 0)), sips = listOf(im)
        )
        val after = merge(state, extras)
        assertEquals("Broke account type rules", state.messengers, after.messengers)
        assertEquals(state.addresses, after.addresses)
        assertEquals(listOf(born, born.copy(rowId = 0, kind = 1)), after.events)
        assertEquals(state.relations, after.relations)
        assertEquals(state.sips, after.sips)
    }
}
