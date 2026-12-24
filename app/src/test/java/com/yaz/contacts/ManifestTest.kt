package com.yaz.contacts

import java.io.File
import java.util.Properties
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element

// Requests.md point 8, read in the merged manifest the unit tests run on, named by the Android Gradle plugin in
// com/android/tools/test_config.properties (android_merged_manifest), as Store's ManifestTest reads it
// (https://github.com/213YaZ786/Store/blob/main/app/src/test/java/com/yaz/store/ManifestTest.kt): Store's door as
// StoreLink's header asks for it (the permission, Store and, in a debug build, the debug Store in the queries), and
// enforceIntentFilter on the application while every component other apps reach keeps its filters.
class ManifestTest {

    private val android = "http://schemas.android.com/apk/res/android"

    private fun merged(): Element {
        val props = Properties()
        val stream = javaClass.classLoader!!.getResourceAsStream("com/android/tools/test_config.properties")
        assertNotNull("test_config.properties missing", stream)
        stream!!.use { props.load(it) }
        val file = File(props.getProperty("android_merged_manifest"))
        val factory = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
        return factory.newDocumentBuilder().parse(file).documentElement
    }

    private fun Element.attr(name: String): String = getAttributeNS(android, name)

    private fun Element.all(tag: String): List<Element> {
        val nodes = getElementsByTagName(tag)
        return (0 until nodes.length).map { nodes.item(it) as Element }
    }

    private fun application(): Element = merged().all("application").single()

    private fun component(tag: String, name: String): Element = application().all(tag).single { it.attr("name") == name }

    private fun actions(component: Element): Set<String> = component.all("action").map { it.attr("name") }.toSet()

    @Test
    fun `the application enforces intent filters and keeps memtag sync`() {
        val application = application()
        assertEquals("enforceIntentFilter", application.attr("intentMatchingFlags"))
        assertEquals("sync", application.attr("memtagMode"))
    }

    // Predictive back off (the user, 2026-12-04), the opt-out of https://developer.android.com/guide/navigation/custom-back/predictive-back-gesture#opt-predictive
    @Test
    fun `the application turns predictive back off`() {
        assertEquals("false", application().attr("enableOnBackInvokedCallback"))
    }

    @Test
    fun `Store's door is asked for`() {
        val names = merged().all("uses-permission").map { it.attr("name") }
        assertTrue("com.yaz.store.permission.DOOR" in names)
    }

    // The debug Store's door stands behind its own permission, or a debug build never reaches it (StoreLink's header).
    @Test
    fun `the debug Store's door is asked for in a debug build`() {
        val names = merged().all("uses-permission").map { it.attr("name") }
        assertTrue("com.yaz.store.debug.permission.DOOR" in names)
    }

    // The unit tests run on the debug build, whose manifest adds the debug Store (src/debug/AndroidManifest.xml).
    @Test
    fun `Store and the debug Store are seen`() {
        val packages = merged().all("queries").flatMap { it.all("package") }.map { it.attr("name") }.toSet()
        assertTrue("com.yaz.store" in packages)
        assertTrue("com.yaz.store.debug" in packages)
    }

    // SMS's ChatDoor and its encrypted call, the debug SMS's too (Sisters asks it in a debug build): the provider by its
    // authority and the activity by its intent filter's signature, as Android's package visibility has them declared.
    // https://developer.android.com/training/package-visibility/declaring
    @Test
    fun `SMS's chat door and its encrypted call are asked for and seen`() {
        val permissions = merged().all("uses-permission").map { it.attr("name") }
        assertTrue("com.yaz.sms.permission.CHAT" in permissions)
        assertTrue("com.yaz.sms.debug.permission.CHAT" in permissions)
        val queries = merged().all("queries")
        val providers = queries.flatMap { it.all("provider") }.map { it.attr("authorities") }.toSet()
        assertTrue(providers.containsAll(listOf("com.yaz.sms.chat", "com.yaz.sms.debug.chat")))
        val call = queries.flatMap { it.all("intent") }.single { "com.yaz.sms.action.ENCRYPTED_CALL" in actions(it) }
        assertEquals(listOf("smsto"), call.all("data").map { it.attr("scheme") })
    }

    @Test
    fun `the hand-off keeps every action other apps send it`() {
        val handOff = component("activity", "com.yaz.contacts.HandOffActivity")
        assertEquals("true", handOff.attr("exported"))
        assertEquals(
            setOf(
                "android.intent.action.VIEW",
                "android.provider.action.QUICK_CONTACT",
                "android.intent.action.INSERT",
                "android.intent.action.EDIT",
                "android.intent.action.INSERT_OR_EDIT",
                "android.intent.action.PICK",
                "android.intent.action.GET_CONTENT",
                "com.android.contacts.action.SHOW_OR_CREATE_CONTACT"
            ),
            actions(handOff)
        )
        val main = component("activity", "com.yaz.contacts.MainActivity")
        assertEquals(setOf("android.intent.action.MAIN", "android.intent.action.VIEW"), actions(main))
    }

    // "The contacts app" is asked for by its category, and an implicit intent only finds a filter with DEFAULT, as the
    // model's (https://raw.githubusercontent.com/LineageOS/android_packages_apps_Contacts/lineage-24.0/AndroidManifest.xml#intent-filter).
    @Test
    fun `the launcher entry is also the contacts category`() {
        val main = component("activity", "com.yaz.contacts.MainActivity")
        val launcher = main.all("intent-filter").single { "android.intent.action.MAIN" in actions(it) }
        val categories = launcher.all("category").map { it.attr("name") }.toSet()
        assertTrue("android.intent.category.LAUNCHER" in categories)
        assertTrue("android.intent.category.APP_CONTACTS" in categories)
        assertTrue("android.intent.category.DEFAULT" in categories)
    }

    // Another app's "Use as" asks for ATTACH_DATA on an image, as the model's AttachPhotoActivity is declared
    // (https://raw.githubusercontent.com/LineageOS/android_packages_apps_Contacts/lineage-24.0/AndroidManifest.xml#intent-filter).
    @Test
    fun `a picture can be given as a contact's photo`() {
        val alias = component("activity-alias", "com.yaz.contacts.AttachPhoto")
        assertEquals("com.yaz.contacts.HandOffActivity", alias.attr("targetActivity"))
        assertEquals("true", alias.attr("exported"))
        assertEquals(setOf("android.intent.action.ATTACH_DATA"), actions(alias))
        assertEquals(setOf("android.intent.category.DEFAULT"), alias.all("category").map { it.attr("name") }.toSet())
        assertEquals(listOf("image/*"), alias.all("data").map { it.attr("mimeType") })
    }

    @Test
    fun `the NFC card, the tag and the widget keep their filters behind the system's permission`() {
        val nfc = component("activity-alias", "com.yaz.contacts.NfcCard")
        assertEquals(setOf("android.nfc.action.NDEF_DISCOVERED"), actions(nfc))
        assertEquals("android.permission.DISPATCH_NFC_MESSAGE", nfc.attr("permission"))
        val tag = component("service", "com.yaz.contacts.core.nfc.CardTagService")
        assertEquals(setOf("android.nfc.cardemulation.action.HOST_APDU_SERVICE"), actions(tag))
        assertEquals("android.permission.BIND_NFC_SERVICE", tag.attr("permission"))
        val widget = component("receiver", "com.yaz.contacts.widget.FavoritesWidget")
        assertEquals(setOf("android.appwidget.action.APPWIDGET_UPDATE"), actions(widget))
        assertEquals("android.permission.BIND_APPWIDGET", widget.attr("permission"))
    }
}
