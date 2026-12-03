package com.yaz.contacts.screenshot

import android.provider.ContactsContract.CommonDataKinds.Email
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.CommonDataKinds.StructuredPostal
import com.yaz.contacts.core.contacts.Account
import com.yaz.contacts.core.contacts.Address
import com.yaz.contacts.core.contacts.Contact
import com.yaz.contacts.core.contacts.Details
import com.yaz.contacts.core.contacts.Labelled
import com.yaz.contacts.core.contacts.Name
import com.yaz.contacts.core.contacts.Organization

/**
 * The fixed people every picture draws, as Frontr's ListingScreenshotTest draws the real app over fixed subreddits
 * https://github.com/213YaZ786/Frontr/blob/main/app/src/test/java/com/frontr/app/screenshot/ListingScreenshotTest.kt
 * The edge cases of a list of people (YAZ's note): a very long name, an Arabic name, an empty name, a company, a number
 * that stays raw, favourites. No photo: each face is the app's monogram, never a face. Changed lately means within the
 * month before FIXED_NOW, so For you shows them; no birthday, java.time's clock being the JDK's own.
 */
internal object People {

    private const val DAY = 24L * 3600 * 1000

    private fun person(
        id: Long, name: String, alternative: String = name, starred: Boolean = false, phones: List<String> = emptyList(),
        emails: List<String> = emptyList(), company: String? = null, daysAgo: Long = 200
    ) = Contact(
        id = id, lookup = "lookup$id", name = name, alternative = alternative, photo = null, starred = starred,
        phones = phones, emails = emails, company = company, accounts = setOf(""), updated = FIXED_NOW - daysAgo * DAY
    )

    val longName = person(
        1, "Marie-Christine Delacroix-Beaumont de la Tour-d'Auvergne", "Delacroix-Beaumont de la Tour-d'Auvergne, Marie-Christine",
        starred = true, phones = listOf("+33612345678"), emails = listOf("marie-christine.delacroix-beaumont@example.org"), daysAgo = 2
    )
    val arabic = person(2, "يوسف بن علي", starred = true, phones = listOf("+213551234567"), daysAgo = 5)
    val noName = person(3, "", phones = listOf("0611111111"), daysAgo = 9)
    val company = person(4, "Joëlle Martin", "Martin, Joëlle", phones = listOf("+33698765432"), company = "Atelier Lumière")
    val rawNumber = person(5, "Bob", phones = listOf("5550199"))
    val others = listOf(
        person(6, "Valentina Ivanova", "Ivanova, Valentina", starred = true, phones = listOf("+79161234567")),
        person(7, "Kenji Watanabe", "Watanabe, Kenji", phones = listOf("+819012345678")),
        person(8, "Amazigh Ait Ali", "Ait Ali, Amazigh", phones = listOf("+213661234567"), emails = listOf("amazigh@example.org")),
        person(9, "Sofia Rossi", "Rossi, Sofia", phones = listOf("+393331234567")),
        person(10, "Lukas Schneider", "Schneider, Lukas", emails = listOf("lukas@example.de"))
    )

    /** Everyone, three of them favourites, three changed lately. */
    val everyone = listOf(longName, arabic, noName, company, rawNumber) + others

    /** People, none a favourite, none changed lately: For you and Favorites empty. */
    val quiet = everyone.map { it.copy(starred = false, updated = FIXED_NOW - 200 * DAY) }

    private val phone = Account(null, null, "This phone")

    /** The longest page: every kind of field filled. */
    val longDetails = Details(
        id = 1, lookup = "lookup1", accounts = listOf(phone), display = longName.name,
        name = Name(given = "Marie-Christine", family = "Delacroix-Beaumont de la Tour-d'Auvergne"),
        organization = Organization(company = "Atelier Lumière", title = "Directrice artistique"),
        phones = listOf(
            Labelled(rowId = 11, kind = Phone.TYPE_MOBILE, value = "+33612345678", primary = true),
            Labelled(rowId = 12, kind = Phone.TYPE_WORK, value = "+33140000000")
        ),
        emails = listOf(Labelled(rowId = 13, kind = Email.TYPE_HOME, value = "marie-christine.delacroix-beaumont@example.org")),
        addresses = listOf(
            Address(rowId = 14, kind = StructuredPostal.TYPE_HOME, street = "12 rue de la Paix", postcode = "75002", city = "Paris", country = "France")
        ),
        note = Labelled(rowId = 15, kind = 0, value = "Atelier ouvert le samedi"),
        starred = true
    )

    /** An Arabic name, right to left, one number. */
    val arabicDetails = Details(
        id = 2, lookup = "lookup2", accounts = listOf(phone), display = arabic.name,
        name = Name(given = "يوسف", family = "بن علي"),
        phones = listOf(Labelled(rowId = 21, kind = Phone.TYPE_MOBILE, value = "+213551234567", primary = true))
    )
}
