package com.yaz.contacts.screenshot

import android.Manifest
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.yaz.contacts.feature.tidy.LabelScreen
import com.yaz.contacts.feature.tidy.TidyScreen
import com.yaz.contacts.feature.tidy.TrashScreen
import com.yaz.contacts.feature.tidy.UndoScreen
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The tidy pages drawn by the app's own screens over fixed data (their optional parameters, the stores being empty on the
 * JVM): Tidy up with two people saved twice and two labels, a label with four people, the trash with three, the days the
 * undo page offers. Each title bare and pinned, no back arrow. Written as Frontr's SettingsScreenshotTest
 * https://github.com/213YaZ786/Frontr/blob/main/app/src/test/java/com/frontr/app/screenshot/SettingsScreenshotTest.kt
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = android.app.Application::class, sdk = [36])
class TidyScreenshotTest : ScreenshotBase() {

    @Before
    fun allowContacts() {
        shadowOf(compose.activity.application).grantPermissions(Manifest.permission.READ_CONTACTS, Manifest.permission.WRITE_CONTACTS)
    }

    private val tidy: @androidx.compose.runtime.Composable () -> Unit = {
        TidyScreen(
            onBack = {}, onOpen = {}, onTrash = {}, onUndo = {}, onScan = {}, onTap = {}, onCard = {}, onLabel = {},
            onImport = {}, onImportText = {}, everyone = People.twice, labels = People.labels
        )
    }

    private val label: @androidx.compose.runtime.Composable () -> Unit = {
        LabelScreen(id = 1, onBack = {}, onOpen = {}, everyone = People.labelled, labels = People.labels)
    }

    private val trash: @androidx.compose.runtime.Composable () -> Unit = {
        TrashScreen(onBack = {}, onRestored = {}, shown = People.trash)
    }

    private val undo: @androidx.compose.runtime.Composable () -> Unit = {
        UndoScreen(onBack = {}, shownTimes = People.days)
    }

    @Test
    fun tidy() = capture("tidy", body = tidy)

    @Test
    fun tidyEdge() = captureEdge("tidy", body = tidy)

    @Test
    fun label() = capture("label", body = label)

    @Test
    fun labelEdge() = captureEdge("label", body = label)

    @Test
    fun trash() = capture("trash", body = trash)

    @Test
    fun trashEdge() = captureEdge("trash", body = trash)

    @Test
    fun undo() = capture("undo", body = undo)

    @Test
    fun undoEdge() = captureEdge("undo", body = undo)

    // A backup that could not be saved: said on its own row with Try again, as Frontr's ListingScreenshotTest draws a
    // failure: https://github.com/213YaZ786/Frontr/blob/main/app/src/test/java/com/frontr/app/screenshot/ListingScreenshotTest.kt
    private val backupFailed: @androidx.compose.runtime.Composable () -> Unit = {
        androidx.compose.foundation.layout.Column(
            androidx.compose.ui.Modifier.padding(horizontal = 16.dp, vertical = 48.dp)
        ) {
            com.yaz.contacts.feature.tidy.BackupZone(accounts = emptyList(), failedBefore = true)
        }
    }

    // https://github.com/213YaZ786/Frontr/blob/main/app/src/test/java/com/frontr/app/screenshot/ListingScreenshotTest.kt
    @Test
    fun backupFailed() = capture("backup_failed", body = backupFailed)

    // https://github.com/213YaZ786/Frontr/blob/main/app/src/test/java/com/frontr/app/screenshot/ListingScreenshotTest.kt
    @Test
    fun backupFailedEdge() = captureEdge("backup_failed", body = backupFailed)
}
