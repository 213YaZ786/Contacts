package com.yaz.contacts.feature.settings

import androidx.lifecycle.ViewModel
import com.yaz.contacts.core.contacts.SortOrder
import com.yaz.contacts.core.update.UpdateMode
import com.yaz.contacts.data.settings.Settings
import com.yaz.contacts.data.settings.SettingsStore
import com.yaz.contacts.data.settings.ThemeMode
import com.yaz.contacts.ui.component.OneHandedMode
import kotlinx.coroutines.flow.StateFlow

class SettingsViewModel(val store: SettingsStore) : ViewModel() {

    val settings: StateFlow<Settings> = store.settings

    fun setTheme(mode: ThemeMode) = store.update { it.copy(themeMode = mode) }
    fun setPureBlack(on: Boolean) = store.update { it.copy(pureBlack = on) }
    fun setGlass(on: Boolean) = store.update { it.copy(glass = on) }
    fun setTextScale(scale: Float) = store.update { it.copy(textScale = scale) }
    fun setUpdates(mode: UpdateMode) = store.update { it.copy(updates = mode) }
    fun setHideInRecents(on: Boolean) = store.update { it.copy(hideInRecents = on) }
    fun setSortOrder(order: SortOrder) = store.update { it.copy(sortOrder = order) }
    fun setLastNameFirst(on: Boolean) = store.update { it.copy(lastNameFirst = on) }
    fun setDefaultAccount(key: String) = store.update { it.copy(defaultAccount = key) }
    fun setTrashDays(days: Int) = store.update { it.copy(trashDays = days) }
    fun setLock(on: Boolean) = store.update { it.copy(lock = on) }
    fun setLockAfter(seconds: Int) = store.update { it.copy(lockAfterSeconds = seconds) }
    fun setOnlyWithNumbers(on: Boolean) = store.update { it.copy(onlyWithNumbers = on) }
    fun setShownAccounts(keys: Set<String>) = store.update { it.copy(shownAccounts = keys) }
    // Left-handed: FlorisBoard's one-handed side, START once on, END else.
    // https://raw.githubusercontent.com/florisboard/florisboard/v0.5.2/app/src/main/kotlin/dev/patrickgold/florisboard/ime/onehanded/OneHandedMode.kt#OneHandedMode
    fun setLeftHanded(on: Boolean) = store.update { it.copy(oneHandedMode = if (on) OneHandedMode.START else OneHandedMode.END) }
    // Settings > Guide: the welcome pages again. Taken from Dialer's replayGuide
    // (https://github.com/213YaZ786/Dialer/blob/main/app/src/main/java/com/yaz/dialer/feature/settings/SettingsViewModel.kt).
    fun replayGuide() = store.update { it.copy(welcomeSeen = false) }
}
