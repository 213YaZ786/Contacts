package com.yaz.contacts.screenshot

import android.provider.ContactsContract.CommonDataKinds.Email
import android.provider.ContactsContract.CommonDataKinds.Event
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.CommonDataKinds.StructuredPostal
import com.yaz.contacts.core.contacts.Account
import com.yaz.contacts.core.contacts.Address
import com.yaz.contacts.core.contacts.Contact
import com.yaz.contacts.core.contacts.Details
import com.yaz.contacts.core.contacts.Group
import com.yaz.contacts.core.contacts.Labelled
import com.yaz.contacts.core.contacts.Name
import com.yaz.contacts.core.contacts.Organization
import com.yaz.contacts.data.contacts.PrivateBook
import com.yaz.contacts.data.contacts.Trash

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

    /** A single word of 40 letters, no space: it shrinks to 14 sp at most, then breaks, never cut. */
    val longWord = person(13, "Wolfeschlegelsteinhausenbergerdorffvoral", starred = true, phones = listOf("+4915112345678"), daysAgo = 3)

    /** Everyone, four of them favourites, four changed lately. */
    val everyone = listOf(longName, arabic, noName, company, rawNumber, longWord) + others

    /** One person for each letter the others leave out, monograms on their colour, no face (requests.md point 7). */
    private val restOfAlphabet = listOf(
        person(20, "Chloé Dubois", "Dubois, Chloé", phones = listOf("+33611223344")),
        person(21, "Diego Fernández", "Fernández, Diego", phones = listOf("+34612345678")),
        person(22, "Emma Larsen", "Larsen, Emma", phones = listOf("+4520123456")),
        person(23, "Fatima Zahra Benali", "Benali, Fatima Zahra", phones = listOf("+212612345678")),
        person(24, "Giulia Bianchi", "Bianchi, Giulia", phones = listOf("+393401234567")),
        person(25, "Hana Novák", "Novák, Hana", phones = listOf("+420601234567")),
        person(26, "Ingrid Johansson", "Johansson, Ingrid", phones = listOf("+46701234567")),
        person(27, "Noah Müller", "Müller, Noah", phones = listOf("+41791234567")),
        person(28, "Olga Petrova", "Petrova, Olga", phones = listOf("+79031234567")),
        person(29, "Pedro Alves", "Alves, Pedro", phones = listOf("+351912345678")),
        person(30, "Quentin Moreau", "Moreau, Quentin", phones = listOf("+33622334455")),
        person(31, "Rania Haddad", "Haddad, Rania", phones = listOf("+96170123456")),
        person(32, "Tomás Ortega", "Ortega, Tomás", phones = listOf("+5215512345678")),
        person(33, "Uma Patel", "Patel, Uma", phones = listOf("+919812345678")),
        person(34, "Xavier Laurent", "Laurent, Xavier", phones = listOf("+32470123456")),
        person(35, "Yuki Tanaka", "Tanaka, Yuki", phones = listOf("+818012345678")),
        person(36, "Zeynep Kaya", "Kaya, Zeynep", phones = listOf("+905321234567"))
    )

    /** Everyone and one person per missing letter: the rail holds the 26 letters, the Arabic one and #. */
    val alphabet = everyone + restOfAlphabet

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

    /** A page whose name is one word of 40 letters. */
    val longWordDetails = Details(
        id = 13, lookup = "lookup13", accounts = listOf(phone), display = longWord.name,
        name = Name(given = longWord.name),
        phones = listOf(Labelled(rowId = 131, kind = Phone.TYPE_MOBILE, value = "+4915112345678", primary = true))
    )

    /** The Arabic page with dates: a birthday with its year, an anniversary without one, both months away from FIXED_NOW. */
    val datedDetails = arabicDetails.copy(
        events = listOf(
            Labelled(rowId = 22, kind = Event.TYPE_BIRTHDAY, value = "1990-03-12"),
            Labelled(rowId = 23, kind = Event.TYPE_ANNIVERSARY, value = "--06-05")
        )
    )

    /** Everyone, one with a birthday in 3 days and one with an anniversary tomorrow, counted from FIXED_NOW. */
    val dated = everyone.map {
        when (it.id) {
            4L -> it.copy(birthday = "--12-06")
            6L -> it.copy(anniversary = "2016-12-04")
            else -> it
        }
    }

    /** Two labels, the first with five people in it (the long name, the Arabic one and the long word among them), the second empty. */
    val labels = listOf(
        Group(id = 1, title = "Atelier Lumière, équipe du samedi", account = "", count = 5),
        Group(id = 2, title = "Family", account = "", count = 0)
    )

    /** Everyone, five of them in the first label. */
    val labelled = everyone.map { if (it.id in setOf(1L, 2L, 4L, 8L, 13L)) it.copy(groups = setOf(1L)) else it }

    /** Two pairs saved twice: the long name and the company once more, same numbers. */
    val twice = everyone + listOf(
        person(11, "Marie-Christine Delacroix-Beaumont", phones = listOf("+33612345678")),
        person(12, "Joëlle Martin", "Martin, Joëlle", phones = listOf("+33698765432"))
    )

    /** The trash: the long name, the long word, the Arabic name, an empty name and Bob, deleted lately. */
    val trash = listOf(
        Trash.Entry(id = "t1", deletedAt = FIXED_NOW - 1 * DAY, name = longName.name, details = longDetails, account = phone),
        Trash.Entry(id = "t4", deletedAt = FIXED_NOW - 2 * DAY, name = longWord.name, details = longWordDetails, account = phone),
        Trash.Entry(id = "t5", deletedAt = FIXED_NOW - 2 * DAY, name = arabic.name, details = arabicDetails, account = phone),
        Trash.Entry(id = "t2", deletedAt = FIXED_NOW - 3 * DAY, name = "", details = Details(id = 3, phones = listOf(Labelled(kind = Phone.TYPE_MOBILE, value = "0611111111"))), account = phone),
        Trash.Entry(id = "t3", deletedAt = FIXED_NOW - 12 * DAY, name = "Bob", details = Details(id = 5, display = "Bob"), account = phone)
    )

    /** The days the undo page offers: today, yesterday, a week and a month back. */
    val days = listOf(0L, 1L, 7L, 29L).map { FIXED_NOW - it * DAY }

    /** A private person: the Arabic one, kept sealed. */
    val private = listOf(PrivateBook.Person(id = "p1", details = arabicDetails, at = FIXED_NOW - 2 * DAY))

    /** A card as another phone's QR code or a file gives it: three people, one of them with a long name. */
    val cards = """
        BEGIN:VCARD
        VERSION:3.0
        N:Delacroix-Beaumont de la Tour-d'Auvergne;Marie-Christine;;;
        FN:Marie-Christine Delacroix-Beaumont de la Tour-d'Auvergne
        TEL;TYPE=CELL:+33612345678
        EMAIL:marie-christine.delacroix-beaumont@example.org
        END:VCARD
        BEGIN:VCARD
        VERSION:3.0
        N:بن علي;يوسف;;;
        FN:يوسف بن علي
        TEL;TYPE=CELL:+213551234567
        END:VCARD
        BEGIN:VCARD
        VERSION:3.0
        N:Martin;Joëlle;;;
        FN:Joëlle Martin
        ORG:Atelier Lumière
        TEL;TYPE=CELL:+33698765432
        END:VCARD
    """.trimIndent().replace("\n", "\r\n")
}
