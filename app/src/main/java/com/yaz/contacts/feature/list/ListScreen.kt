package com.yaz.contacts.feature.list

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.yaz.contacts.core.contacts.Contact
import com.yaz.contacts.core.contacts.Contacts
import com.yaz.contacts.core.dial.Numbers
import com.yaz.contacts.core.handoff.Reach
import com.yaz.contacts.data.contacts.ContactStore
import com.yaz.contacts.data.contacts.ContactWriter
import com.yaz.contacts.data.contacts.Trash
import com.yaz.contacts.data.settings.SettingsStore
import com.yaz.contacts.feature.common.DeleteQuestion
import com.yaz.contacts.feature.common.EvenRows
import com.yaz.contacts.feature.common.FaceTile
import com.yaz.contacts.feature.common.IconControl
import com.yaz.contacts.feature.common.TextControl
import com.yaz.contacts.feature.common.LineWidth
import com.yaz.contacts.feature.common.ListHeading
import com.yaz.contacts.feature.common.PersonLine
import com.yaz.contacts.feature.common.rememberUndo
import com.yaz.contacts.feature.main.TabFrame
import com.yaz.contacts.ui.component.CARD_CONTENT_START
import com.yaz.contacts.ui.component.EmptyZone
import com.yaz.contacts.ui.component.FloatingPane
import com.yaz.contacts.ui.component.LoadingMark
import com.yaz.contacts.ui.component.LocalLeftHanded
import com.yaz.contacts.ui.component.OneHandedMode
import com.yaz.contacts.ui.component.PillItem
import com.yaz.contacts.ui.component.PillMenu
import com.yaz.contacts.ui.component.PillMotion
import com.yaz.contacts.ui.component.SearchPill
import com.yaz.contacts.ui.component.rememberHaptics
import com.yaz.contacts.ui.component.rememberPillMenu
import com.yaz.contacts.ui.glass.LocalGlass
import com.yaz.contacts.ui.component.PageGutter
import com.yaz.contacts.ui.icon.AppIcons
import com.yaz.contacts.ui.theme.AnswerGreen
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

/** What the list shows: everyone, the favourites, or one label. */
sealed interface Filter {
    data object All : Filter
    data object Favorites : Filter
    data object Recent : Filter
    data class Label(val id: Long) : Filter
    data object Private : Filter
}

/**
 * Everyone in the phone's contacts: the favourites as faces on top, then
 * A to Z under their letter, with the search and the filters floating in
 * glass. A tap opens a person, a long press offers the rest.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ListScreen(
    onOpen: (Long) -> Unit, onOpenPrivate: (String) -> Unit, onMakeMe: () -> Unit, onOpenSettings: () -> Unit, onOpenTidy: () -> Unit, onImport: (android.net.Uri) -> Unit = {}, onImportText: (String) -> Unit = {},
    // Everyone, as the store reads them; a screenshot test gives fixed people here, the phone's store being empty on the JVM.
    all: List<Contact>? = koinInject<ContactStore>().contacts.collectAsState().value,
    // People already chosen when the list opens; a screenshot test draws the choosing mode so, none by default.
    chosenAtFirst: List<Long> = emptyList()
) {
    val store: ContactStore = koinInject()
    val settingsStore: SettingsStore = koinInject()
    val settings by settingsStore.settings.collectAsState()
    // No contact yet: a file of cards or the SIM's, straight from the empty list.
    val importer = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) { uri -> uri?.let(onImport) }
    val importScope = androidx.compose.runtime.rememberCoroutineScope()
    val firstHaptics = rememberHaptics()
    val groups by store.groups.collectAsState()
    val privateBook: com.yaz.contacts.data.contacts.PrivateBook = koinInject()
    val hidden by privateBook.people.collectAsState()
    // Read again on coming back: the permission may have been given meanwhile.
    var canRead by remember { mutableStateOf(store.canRead()) }
    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) {
        canRead = store.canRead()
        store.refresh()
        onPauseOrDispose { }
    }
    val setup = com.yaz.contacts.feature.main.rememberSetup()

    var query by rememberSaveable { mutableStateOf("") }
    // Recent on the left, everyone in the middle (opened first), favourites
    // on the right, swiped as Dialer's tabs; private ones and a label are
    // views of their own, reached from the title.
    val pager = androidx.compose.foundation.pager.rememberPagerState(initialPage = 1) { 3 }
    var special by rememberSaveable { mutableStateOf("") }
    val specialFilter: Filter? = when {
        special == "private" -> Filter.Private
        special.startsWith("label/") -> special.removePrefix("label/").toLongOrNull()?.let { Filter.Label(it) }
        else -> null
    }
    fun pageFilter(page: Int): Filter = when (page) { 0 -> Filter.Recent; 2 -> Filter.Favorites; else -> Filter.All }
    // Each page's list state is kept here, so a drag on the floating header scrolls the page in view.
    val pageLists = List(3) { androidx.compose.foundation.lazy.rememberLazyListState() }
    val specialList = androidx.compose.foundation.lazy.rememberLazyListState()
    val importScrolls = List(3) { androidx.compose.foundation.rememberScrollState() }
    val tabTitles = remember { listOf("For you", "Contacts", "Favorites") }
    val mirrored = androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl
    val filter: Filter = specialFilter ?: pageFilter(pager.currentPage)
    val order = settings.sortOrder
    val people = remember(all, order, settings.shownAccounts, settings.onlyWithNumbers) {
        val list = all.orEmpty().let { list ->
            if (settings.shownAccounts.isEmpty()) list else list.filter { c -> c.accounts.any { it in settings.shownAccounts } }
        }.let { list -> if (settings.onlyWithNumbers) list.filter { it.phones.isNotEmpty() } else list }
        Contacts.sorted(list, order)
    }
    // For you's sections, loaded together as soon as the contacts are and kept while the app is open: the user's card,
    // when each person was last called or written (from Dialer and SMS, held in memory only), the numbers talked with
    // often. Read again when the contacts change and on coming back, the last ones shown meanwhile.
    // https://raw.githubusercontent.com/LineageOS/android_packages_apps_Contacts/lineage-24.0/src/com/android/contacts/list/FavoritesAndContactsLoader.java#loadInBackground
    // not ported: mLoadFavorites, MergeCursor, getExtras, extras (in app/src/main/java/com/yaz/contacts/feature/list/Reminders.kt#FavoritesAndContactsLoader)
    val changes by store.changes.collectAsState()
    val loader: FavoritesAndContactsLoader = koinInject()
    val loaded by loader.loaded.collectAsState()
    LaunchedEffect(people, changes, canRead) { if (all != null) loader.loadInBackground(people) }
    val lastTalk = loaded?.second.orEmpty()
    fun listFor(f: Filter): List<Contact> {
        val filtered = when (f) {
            Filter.All -> people
            Filter.Favorites -> people.filter { it.starred }
            // Talked with or added lately, the latest first.
            Filter.Recent -> {
                val since = System.currentTimeMillis() - 30L * 24 * 3600 * 1000
                people.filter { maxOf(lastTalk[it.id] ?: 0L, it.updated) > since }.sortedByDescending { maxOf(lastTalk[it.id] ?: 0L, it.updated) }
            }
            is Filter.Label -> people.filter { f.id in it.groups }
            Filter.Private -> emptyList()
        }
        return Contacts.search(filtered, query)
    }
    val shown = remember(people, filter, query, lastTalk) { listFor(filter) }
    val favorites = remember(people) { people.filter { it.starred } }
    val usedLabels = remember(groups, people) { groups.filter { g -> people.any { g.id in it.groups } } }

    // A picture of the contacts to undo changes from, once a day, when the app is opened.
    val snapshots: com.yaz.contacts.data.contacts.Snapshots = koinInject()
    LaunchedEffect(all != null) { if (all != null) snapshots.takeIfDue() }
    val me = loaded?.first
    val undo = rememberUndo()
    val trash: Trash = koinInject()
    val scope = rememberCoroutineScope()
    // The pages slide on the theme's spatial spring, as every animation here.
    // https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/MaterialTheme.kt#motionScheme
    val motion = MaterialTheme.motionScheme
    var deleting by remember { mutableStateOf<List<Contact>>(emptyList()) }
    // Several people chosen at once, by a long press then taps.
    var selectedIds by rememberSaveable { mutableStateOf(chosenAtFirst) }
    val selected = selectedIds.toSet()
    val selecting = selected.isNotEmpty()
    fun toggle(id: Long) {
        selectedIds = if (id in selected) selectedIds - id else selectedIds + id
    }
    var labelling by remember { mutableStateOf(false) }
    var choosingView by remember { mutableStateOf(false) }
    // The search row's height, its room kept while choosing: the list stays under the finger, and on Done too.
    var searchRoom by rememberSaveable { androidx.compose.runtime.mutableIntStateOf(0) }
    // For you and Favorites open their search from a magnifier, in the title's place, as SMS's list does; All has its bar
    // and needs none, so what was open there is closed once All is reached.
    // https://raw.githubusercontent.com/213YaZ786/SMS/main/app/src/main/java/com/yaz/sms/feature/conversations/ConversationsScreen.kt#ListTopRow
    // not ported: ListTopRow (in app/src/main/java/com/yaz/contacts/feature/main/TabFrame.kt#ListTopRow)
    var searching by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(pager.currentPage) { if (pager.currentPage == 1) searching = false }
    val searchable = canRead && people.isNotEmpty()
    val sideTab = specialFilter == null && pager.currentPage != 1
    val searchOpen = sideTab && searchable && !selecting && (searching || query.isNotEmpty())
    // Typed or emptied from one of those two tabs, the three lists are at their first row, All too, as SMS's list when its
    // search opens or is folded away: kept by key instead, All would be left at the person found. Asked as the composition
    // is applied, before the lists are measured; from All's own bar nothing changes.
    // https://raw.githubusercontent.com/213YaZ786/SMS/main/app/src/main/java/com/yaz/sms/feature/conversations/ConversationsScreen.kt#L594-L605
    // https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/foundation/foundation/src/commonMain/kotlin/androidx/compose/foundation/lazy/LazyListState.kt#requestScrollToItem
    // not ported: requestScrollToItem itself and snapToItemIndexInternal (platform: LazyListState's own, called as they are)
    var wasSearching by remember { mutableStateOf(query.isNotEmpty()) }
    androidx.compose.runtime.SideEffect {
        if (wasSearching != query.isNotEmpty() && sideTab) pageLists.forEach { it.requestScrollToItem(0) }
        wasSearching = query.isNotEmpty()
    }
    // The height of All's bar, for the padding of the page that has it.
    val searchBarRow = remember { com.yaz.contacts.feature.main.ControlsRowHeights() }
    // The height of the choosing mode's actions at the bottom, so the list ends above them.
    var selectRoom by remember { mutableStateOf(0.dp) }
    // People saved twice: a red dot on Tidy up until they are merged or set apart.
    val tidyWaiting = remember(all) { com.yaz.contacts.core.contacts.Duplicates.find(all.orEmpty()).isNotEmpty() }
    // System Back as PeopleActivity's maybeHandleInListFragment takes it: it ends the choosing mode, then clears the
    // search, then goes back to everyone from a view of its own (private, a label) or a side tab; with none of these the
    // Back goes out.
    // https://raw.githubusercontent.com/LineageOS/android_packages_apps_Contacts/lineage-24.0/src/com/android/contacts/activities/PeopleActivity.java#maybeHandleInListFragment
    // https://raw.githubusercontent.com/LineageOS/android_packages_apps_Contacts/lineage-24.0/src/com/android/contacts/activities/PeopleActivity.java#isListFragmentInSelectionMode
    // https://raw.githubusercontent.com/LineageOS/android_packages_apps_Contacts/lineage-24.0/src/com/android/contacts/activities/PeopleActivity.java#isListFragmentInSearchMode
    // not ported: wasSearchResultClicked, resetSearchResultClicked, logScreenView, logSearchEvent, createSearchState (platform: no usage logging)
    fun isListFragmentInSelectionMode(): Boolean = selecting
    fun isListFragmentInSearchMode(): Boolean = query.isNotEmpty() || searching
    fun isAllContactsFilter(): Boolean = specialFilter == null && pager.currentPage == 1
    fun switchToAllContacts() {
        if (specialFilter != null) special = "" else scope.launch { pager.animateScrollToPage(1, animationSpec = motion.defaultSpatialSpec()) }
    }
    // Returns true if the back event is handled in this method.
    fun maybeHandleInListFragment(): Boolean {
        if (isListFragmentInSelectionMode()) {
            selectedIds = emptyList() // setSelectionMode(false)
            return true
        }
        if (isListFragmentInSearchMode()) {
            query = "" // setSearchMode(false)
            searching = false
            return true
        }
        if (!isAllContactsFilter()) {
            switchToAllContacts()
            return true
        }
        return false
    }
    androidx.activity.compose.BackHandler(enabled = isListFragmentInSelectionMode() || isListFragmentInSearchMode() || !isAllContactsFilter()) {
        maybeHandleInListFragment()
    }
    val writer: ContactWriter = koinInject()
    val context = LocalContext.current
    val haptics = rememberHaptics()

    Box(Modifier.fillMaxSize()) {
        TabFrame(
            title = when (filter) {
                Filter.All -> "Contacts"
                Filter.Favorites -> "Favorites"
                Filter.Recent -> "For you"
                Filter.Private -> "Private"
                is Filter.Label -> groups.firstOrNull { it.id == filter.id }?.title ?: "Contacts"
            },
            // The title opens the other views (private people, labels) when there are any.
            onTitle = if (hidden.isNotEmpty() || usedLabels.isNotEmpty() || specialFilter != null) ({ choosingView = true }) else null,
            onOpenSettings = onOpenSettings,
            onOpenTidy = onOpenTidy,
            tidyWaiting = tidyWaiting,
            tabTitles = if (specialFilter != null) emptyList() else tabTitles,
            searchOpen = searchOpen,
            onSearch = if (sideTab && searchable && !selecting) ({ searching = true }) else null,
            search = {
                SearchPill(
                    query, { query = it; searching = true },
                    hint = "Search",
                    modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth(),
                    floating = true, autoFocus = searching && query.isEmpty(),
                    onClose = { searching = false }
                )
            },
            scroll = when {
                specialFilter != null -> specialList
                people.isEmpty() -> importScrolls[pager.currentPage]
                else -> pageLists[pager.currentPage]
            },
            // The top fade once per page on screen: each page's offset and the pageSize, from the pager's layoutInfo
            // (PagerLayoutInfo's visiblePagesInfo), mirrored right to left, with that page's own list.
            // https://raw.githubusercontent.com/213YaZ786/Dialer/main/app/src/main/java/com/yaz/dialer/navigation/DialerApp.kt#L709-L722
            fadeSpans = if (specialFilter != null) null else ({
                val layoutInfo = pager.layoutInfo
                val viewportWidth = layoutInfo.viewportSize.width.toFloat()
                layoutInfo.visiblePagesInfo.map { page ->
                    val start = page.offset.toFloat().coerceIn(0f, viewportWidth)
                    val end = (page.offset + layoutInfo.pageSize).toFloat().coerceIn(0f, viewportWidth)
                    val scroll = if (people.isEmpty()) importScrolls[page.index] else pageLists[page.index]
                    if (mirrored) com.yaz.contacts.feature.main.FadeSpan(viewportWidth - end, viewportWidth - start, scroll, page.index == 1)
                    else com.yaz.contacts.feature.main.FadeSpan(start, end, scroll, page.index == 1)
                }
            }),
            // All's bar goes with its page when the tabs are swiped; a view of its own keeps it in place.
            controlsRow = searchBarRow,
            controlsPage = { if (specialFilter != null) 0f else 1 - (pager.currentPage + pager.currentPageOffsetFraction) },
            // In glass over the list, as Dialer's tabs: recent, everyone, favourites. While choosing, the mode's actions
            // take the dock's place, Done among them, within the thumb's reach (ui-rules 26); the top keeps no Close.
            overlay = {
                if (selecting) {
                    val chosen = people.filter { it.id in selected }
                    val density = androidx.compose.ui.platform.LocalDensity.current
                    // Left-handed: Done first, on the thumb's side, and the number chosen last, as FlorisBoard's ImeUi
                    // lays its OneHandedPanel before or after the keyboard by OneHandedMode; the others keep their order.
                    // https://raw.githubusercontent.com/florisboard/florisboard/v0.5.2/app/src/main/kotlin/dev/patrickgold/florisboard/FlorisImeService.kt#ImeUi
                    // not ported: ImeUi's keyboard, IME window and OneHandedPanel's weight (platform: an app, no keyboard)
                    val oneHandedMode = if (LocalLeftHanded.current) OneHandedMode.START else OneHandedMode.END
                    // Measured with the navigation bar under it, so the list ends above the actions at any font size.
                    Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().onSizeChanged { selectRoom = with(density) { it.height.toDp() } }.windowInsetsPadding(androidx.compose.foundation.layout.WindowInsets.navigationBars).padding(start = PageGutter, end = PageGutter, top = 8.dp, bottom = 16.dp), contentAlignment = Alignment.Center) {
                        EvenRows(minSlot = 56.dp, modifier = Modifier.widthIn(max = 560.dp)) {
                            if (oneHandedMode == OneHandedMode.END) TextControl("${chosen.size}", true) { selectedIds = if (selected.size == shown.size) emptyList() else shown.map { it.id } }
                            if (oneHandedMode == OneHandedMode.START) TextControl("Done", false) { selectedIds = emptyList() }
                            IconControl(AppIcons.Share, "Share") { Reach.share(context, chosen.map { it.lookup }, "${chosen.size} contacts") }
                            val numbers = chosen.mapNotNull { it.phones.firstOrNull() }
                            if (numbers.isNotEmpty() && Reach.canMessage(context)) IconControl(AppIcons.Message, "Message all") { Reach.message(context, numbers) }
                            IconControl(AppIcons.Label, "Add to a label") { labelling = true }
                            if (chosen.size >= 2) IconControl(AppIcons.Merge, "Merge into one") {
                                scope.launch {
                                    if (writer.merge(chosen.map { it.id })) {
                                        haptics.done()
                                        selectedIds = emptyList()
                                        undo.show("Merged into one", null)
                                    } else haptics.reject()
                                }
                            }
                            IconControl(AppIcons.Delete, "Delete", MaterialTheme.colorScheme.error) { deleting = chosen }
                            if (oneHandedMode == OneHandedMode.END) TextControl("Done", false) { selectedIds = emptyList() }
                            if (oneHandedMode == OneHandedMode.START) TextControl("${chosen.size}", true) { selectedIds = if (selected.size == shown.size) emptyList() else shown.map { it.id } }
                        }
                    }
                } else if (canRead && people.isNotEmpty()) {
                    val position = if (specialFilter != null) -1f else pager.currentPage + pager.currentPageOffsetFraction
                    com.yaz.contacts.ui.component.FloatingDock(
                        items = listOf(
                            com.yaz.contacts.ui.component.DockItem(AppIcons.AutoAwesome, "For you"),
                            com.yaz.contacts.ui.component.DockItem(AppIcons.Contacts, "All"),
                            com.yaz.contacts.ui.component.DockItem(AppIcons.Star, "Favorites")
                        ),
                        position = position,
                        onSelect = { i ->
                            if (i != pager.currentPage || specialFilter != null) haptics.firm()
                            special = ""
                            scope.launch { pager.animateScrollToPage(i, animationSpec = motion.defaultSpatialSpec()) }
                        },
                        modifier = Modifier.align(Alignment.BottomCenter).windowInsetsPadding(androidx.compose.foundation.layout.WindowInsets.navigationBars).padding(bottom = 16.dp)
                    )
                }
            },
            controls = if (!searchable) null else ({
                val room = with(androidx.compose.ui.platform.LocalDensity.current) { searchRoom.toDp() }
                Box(Modifier.fillMaxWidth().heightIn(min = room)) {
                    // https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/animation/animation/src/commonMain/kotlin/androidx/compose/animation/AnimatedVisibility.kt#AnimatedVisibility
                    androidx.compose.animation.AnimatedVisibility(
                        visible = !selecting,
                        enter = androidx.compose.animation.fadeIn(MaterialTheme.motionScheme.defaultEffectsSpec()),
                        exit = androidx.compose.animation.fadeOut(MaterialTheme.motionScheme.fastEffectsSpec())
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier.fillMaxWidth().onSizeChanged { searchRoom = it.height }.padding(horizontal = PageGutter, vertical = 6.dp)
                        ) {
                            SearchPill(
                                query, { query = it },
                                hint = "Search ${people.size} contacts",
                                modifier = Modifier.widthIn(max = 560.dp).weight(1f, fill = false).fillMaxWidth(),
                                floating = true
                            )
                        }
                    }
                }
            })
        ) { framePadding ->
            val barPadding = remember(framePadding) { com.yaz.contacts.feature.main.ControlsPadding(framePadding, searchBarRow) }
            @Composable
            fun Page(f: Filter, state: androidx.compose.foundation.lazy.LazyListState, importScroll: androidx.compose.foundation.ScrollState = androidx.compose.foundation.rememberScrollState()) {
                // For you and Favorites start under the header; All and a view of its own under their search bar.
                val padding = if (f == Filter.Recent || f == Filter.Favorites) framePadding else barPadding
                val list = remember(people, f, query, lastTalk) { listFor(f) }
                when {
                    // While the setup card above asks, nothing more is said; once refused there, said here with its way back.
                    !canRead -> if (setup.cardStep != com.yaz.contacts.feature.main.SetupStep.CONTACTS) EmptyZone(
                        title = "Contacts not allowed",
                        message = "",
                        icon = AppIcons.Contacts,
                        actionLabel = "Allow",
                        onAction = { setup.run(com.yaz.contacts.feature.main.SetupStep.CONTACTS) },
                        modifier = Modifier.fillMaxSize().padding(padding)
                    )
                    f == Filter.Private -> PrivateList(hidden, query, padding, onOpenPrivate, state)
                    all == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { LoadingMark(size = 72.dp) }
                    people.isEmpty() -> FirstImport(
                        padding,
                        onImportFile = { importer.launch(arrayOf("text/x-vcard", "text/vcard", "text/directory", "text/plain", "application/octet-stream")) },
                        onImportSim = {
                            importScope.launch {
                                val text = com.yaz.contacts.data.contacts.Transfer.simCards(context)
                                if (text.isBlank()) firstHaptics.reject() else onImportText(text)
                            }
                        },
                        scroll = importScroll
                    )
                    // Every section at once: until they are in, what the app shows for a list still loading.
                    f == Filter.Recent && query.isBlank() && loaded == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { LoadingMark(size = 72.dp) }
                    f == Filter.Recent && query.isBlank() -> ForYouPage(
                        people = people,
                        lately = list,
                        me = me,
                        onMe = { me?.let { onOpen(it.id) } ?: onMakeMe() },
                        lastFirst = settings.lastNameFirst,
                        padding = padding,
                        onOpen = onOpen,
                        state = state
                    )
                    // A card's long press opens the person's menu, as their line in All, without Select: the cards
                    // have no choosing mode (requests.md point 6).
                    f == Filter.Favorites && query.isBlank() && list.isNotEmpty() -> FavoriteCards(list, padding, onOpen = onOpen, menu = { c, held -> ContactMenu(held, c, onDelete = { deleting = listOf(it) }, onSelect = null) }, state = state)
                    list.isEmpty() -> EmptyZone(
                        title = if (query.isNotBlank()) "No one found" else when (f) {
                            Filter.Recent -> "No one lately"
                            Filter.Favorites -> "No favorites yet"
                            else -> "No one here yet"
                        },
                        // One thing said, the title alone: no line telling how to use the app.
                        message = "",
                        icon = if (f == Filter.Favorites) AppIcons.Star else AppIcons.Search,
                        // Centred in the room left between the header and the dock (Material 3's Scaffold padding,
                        // https://github.com/androidx/androidx/blob/androidx-main/compose/material3/material3/samples/src/main/java/androidx/compose/material3/samples/ScaffoldSamples.kt);
                        // the same room above and below crushed it under a tall header (the user, 2026-10-31: the Sunny star squashed).
                        modifier = Modifier.fillMaxSize().padding(top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding())
                    )
                    else -> PeopleList(
                        shown = list,
                        // Everyone, plain: the card, birthdays and the rest are in For you, favourites on their own tab.
                        favorites = emptyList(),
                        birthdays = emptyList(),
                        grouped = f != Filter.Recent,
                        // The rail's room goes by the page before the search, so a search never moves the lines sideways.
                        railRoom = f != Filter.Recent && when (f) {
                            Filter.Favorites -> favorites
                            is Filter.Label -> people.filter { f.id in it.groups }
                            else -> people
                        }.size >= RAIL_FROM,
                        lastFirst = settings.lastNameFirst,
                        me = null,
                        onMe = { me?.let { onOpen(it.id) } ?: onMakeMe() },
                        order = order,
                        // While choosing, the list ends above the mode's actions rather than the dock.
                        padding = if (selecting) PaddingValues(top = padding.calculateTopPadding(), bottom = maxOf(padding.calculateBottomPadding(), selectRoom + 8.dp)) else padding,
                        onOpen = { id -> if (selecting) toggle(id) else onOpen(id) },
                        onDelete = { deleting = listOf(it) },
                        selected = selected,
                        onSelect = { id ->
                            haptics.firm()
                            toggle(id)
                        },
                        list = state
                    )
                }
            }
            val shownSpecial = specialFilter
            if (shownSpecial != null) Page(shownSpecial, specialList)
            else androidx.compose.foundation.pager.HorizontalPager(
                state = pager,
                // The three stay alive, so a swipe never reloads or loses the scroll.
                beyondViewportPageCount = 2,
                modifier = Modifier.fillMaxSize()
            ) { page -> Page(pageFilter(page), pageLists[page], importScrolls[page]) }
        }
    }

    // Glass capsules: Modules' ChoiceDialog (SMS's commit 8de995b is the model); a tap picks and closes.
    // The options are the values of `special`: "" everyone, "private", "label/<id>".
    if (choosingView) com.yaz.contacts.ui.component.ChoiceDialog(
        title = "Show",
        icon = AppIcons.Contacts,
        options = listOf("" to "Everyone") +
            (if (hidden.isNotEmpty()) listOf("private" to "Private") else emptyList()) +
            usedLabels.map { g -> "label/${g.id}" to g.title },
        selected = special,
        onPick = { special = it },
        onDismiss = { choosingView = false }
    )
    if (deleting.isNotEmpty()) {
        val those = deleting
        val what = if (those.size == 1) those[0].name.ifBlank { "this contact" } else "${those.size} contacts"
        DeleteQuestion(what, settings.trashDays, onDismiss = { deleting = emptyList() }) {
            deleting = emptyList()
            selectedIds = emptyList()
            scope.launch {
                val gone = mutableListOf<Long>()
                for (c in those) {
                    val details = store.details(c.id) ?: continue
                    if (trash.delete(details, details.accounts.firstOrNull())) gone += details.id
                }
                if (gone.isEmpty()) return@launch
                undo.show(if (gone.size == 1) "${those[0].name.ifBlank { "Contact" }} deleted" else "${gone.size} contacts deleted") {
                    scope.launch {
                        val accounts = store.accounts()
                        trash.entries.value.filter { it.details.id in gone }.forEach { trash.restore(it, accounts) }
                    }
                }
            }
        }
    }
    if (labelling) {
        LabelChoice(groups = groups, onDismiss = { labelling = false }) { group ->
            labelling = false
            scope.launch {
                if (writer.setInGroup(group, selected, true)) {
                    haptics.done()
                    undo.show("Added to the label", null)
                    selectedIds = emptyList()
                }
            }
        }
    }
}

/** The label to put the chosen people in. */
@Composable
private fun LabelChoice(groups: List<com.yaz.contacts.core.contacts.Group>, onDismiss: () -> Unit, onPick: (Long) -> Unit) {
    com.yaz.contacts.ui.component.ZoneAlertDialog(
        onDismissRequest = onDismiss,
        icon = { androidx.compose.material3.Icon(AppIcons.Label, null) },
        title = { Text("Add to a label") },
        text = {
            if (groups.isEmpty()) Text("No label yet")
            else androidx.compose.foundation.layout.Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                groups.forEach { g ->
                    // A choice inside a dialog: Material 3's large corner, 16 dp (ShapeDefaults,
                    // https://developer.android.com/reference/kotlin/androidx/compose/material3/ShapeDefaults).
                    com.yaz.contacts.ui.component.ZoneSurface(shape = androidx.compose.material3.ShapeDefaults.Large, onClick = { onPick(g.id) }, modifier = Modifier.fillMaxWidth()) {
                        Text(g.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp))
                    }
                }
            }
        },
        confirmButton = { com.yaz.contacts.ui.component.QuietButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
private fun PeopleList(
    shown: List<Contact>,
    favorites: List<Contact>,
    birthdays: List<Triple<Contact, Long, Int?>>,
    grouped: Boolean,
    railRoom: Boolean,
    lastFirst: Boolean,
    me: Contact?,
    onMe: () -> Unit,
    order: com.yaz.contacts.core.contacts.SortOrder,
    padding: PaddingValues,
    onOpen: (Long) -> Unit,
    onDelete: (Contact) -> Unit,
    selected: Set<Long>,
    onSelect: (Long) -> Unit,
    list: androidx.compose.foundation.lazy.LazyListState
) {
    // Recent ones keep their order, latest first, under one heading.
    val groups = remember(shown, order, grouped) { if (grouped) shown.groupBy { Contacts.bucketOf(it, order) } else mapOf("Talked with or added lately" to shown) }
    val rail = grouped && shown.size >= RAIL_FROM
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val motion = MaterialTheme.motionScheme
    // Left-handed: the letter rail on the left and the list's room for it on that side, as FlorisBoard's ImeUi lays its
    // OneHandedPanel before or after the keyboard by OneHandedMode.
    // https://raw.githubusercontent.com/florisboard/florisboard/v0.5.2/app/src/main/kotlin/dev/patrickgold/florisboard/FlorisImeService.kt#ImeUi
    // not ported: ImeUi's keyboard, IME window and OneHandedPanel's weight (platform: an app, no keyboard)
    val oneHandedMode = if (LocalLeftHanded.current) OneHandedMode.START else OneHandedMode.END
    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            state = list,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = if (railRoom && oneHandedMode == OneHandedMode.START) 48.dp else PageGutter,
                end = if (railRoom && oneHandedMode == OneHandedMode.END) 48.dp else PageGutter,
                top = padding.calculateTopPadding() + 4.dp, bottom = padding.calculateBottomPadding()
            ),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // The user's own card first, to share in a tap.
            if (me != null) item(key = "me") {
                PersonLine(
                    name = if (me === NO_CARD) "My card" else me.name.ifBlank { "My card" },
                    photo = me.photo,
                    subtitle = if (me === NO_CARD) "Make yours" else "My card",
                    starred = false,
                    onOpen = onMe
                )
            }
            if (me != null) item(key = "shared") { SharedWithYouCard(shown, onOpen) }
            if (grouped && me != null) {
                item(key = "touch") { KeepInTouch(shown, onOpen) }
                item(key = "often") {
                    val save = LocalSave.current
                    TalkedOften(shown, onSave = { number -> save.value?.invoke(number) })
                }
            }
            if (birthdays.isNotEmpty()) {
                item(key = "bday") { BirthdayCardShown(birthdays, onOpen) }
            }
            if (favorites.isNotEmpty()) {
                item(key = "fav/title") { ListHeading("Favorites") }
                item(key = "fav/tiles") {
                    EvenRows(minSlot = 76.dp, gap = 4.dp, modifier = Modifier.widthIn(max = LineWidth)) {
                        favorites.forEach { c ->
                            val menu = rememberPillMenu()
                            Box(menu.tracker) {
                                FaceTile(c.name, c.photo, onOpen = { onOpen(c.id) }, onLongPress = { if (selected.isEmpty()) menu.open() else onSelect(c.id) }, look = c.look)
                                ContactMenu(menu, c, onDelete, onSelect)
                            }
                        }
                    }
                }
            }
            groups.forEach { (letter, group) ->
                item(key = "letter/$letter") { ListHeading(letter) }
                items(group, key = { "c/${it.id}" }) { c ->
                    val menu = rememberPillMenu()
                    // No swipe on a line: it would fight the swipe between tabs (the user, 2026-10-29); the long press keeps its menu.
                    Box(menu.tracker.animateItem(fadeInSpec = motion.defaultEffectsSpec(), placementSpec = motion.defaultSpatialSpec(), fadeOutSpec = motion.fastEffectsSpec())) {
                        PersonLine(
                            name = Contacts.shown(c, lastFirst),
                            photo = c.photo,
                            subtitle = c.company ?: c.phones.firstOrNull()?.let { Numbers.format(context, it) } ?: c.emails.firstOrNull(),
                            starred = c.starred,
                            onOpen = { onOpen(c.id) },
                            selected = c.id in selected,
                            look = c.look,
                            onLongPress = { if (selected.isEmpty()) menu.open() else onSelect(c.id) }
                        )
                        ContactMenu(menu, c, onDelete, onSelect)
                    }
                }
            }
            item(key = "count") {
                Text(
                    if (shown.size == 1) "1 contact" else "${shown.size} contacts",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp)
                )
            }
        }
        if (rail) {
            // The items above the first heading, as the LazyColumn above emits them: my card and Shared with you, Keep in
            // touch and Talked with often, the birthdays, the favourites' heading and tiles. Counting one too many put the
            // jump on the letter's first person, its heading left above it under the search pill (requests.md point 9).
            val favCount = (if (me != null) 2 else 0) + (if (grouped && me != null) 2 else 0) + (if (birthdays.isNotEmpty()) 1 else 0) + (if (favorites.isNotEmpty()) 2 else 0)
            LetterRail(
                letters = groups.keys.toList(),
                onLetter = { letter ->
                    var at = favCount
                    for ((l, group) in groups) {
                        if (l == letter) break
                        at += 1 + group.size
                    }
                    // scrollToItem brings the heading to the top of the viewport, which starts under the top content
                    // padding: FloatingFrame's measured header, the search pill included, so the heading sits just under it.
                    // https://github.com/androidx/androidx/blob/androidx-main/compose/foundation/foundation/src/commonMain/kotlin/androidx/compose/foundation/lazy/LazyListState.kt#scrollToItem
                    scope.launch { list.scrollToItem(at) }
                },
                // At the edge: the rail's 48 dp target holds its own margin around the chip.
                modifier = Modifier
                    .align(if (oneHandedMode == OneHandedMode.START) Alignment.CenterStart else Alignment.CenterEnd)
                    .padding(top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding())
            )
        }
    }
}

/** The long press menu of a person: call, write, star, share, choose (when [onSelect] is given), delete last in red. */
@Composable
private fun ContactMenu(menu: com.yaz.contacts.ui.component.PillMenuState, c: Contact, onDelete: (Contact) -> Unit, onSelect: ((Long) -> Unit)?) {
    val context = LocalContext.current
    val writer: ContactWriter = koinInject()
    val scope = rememberCoroutineScope()
    val haptics = rememberHaptics()
    // The theme's colours, the phone's own under dynamic colour: the star in the accent, deleting in error.
    val colors = MaterialTheme.colorScheme
    PillMenu(
        menu,
        listOfNotNull(
            c.phones.firstOrNull()?.let { number -> PillItem(AppIcons.Call, "Call", PillMotion.BOUNCE, AnswerGreen) { Reach.call(context, number) } },
            c.phones.firstOrNull()?.takeIf { Reach.canMessage(context) }?.let { number -> PillItem(AppIcons.Message, "Message", PillMotion.WIGGLE) { Reach.message(context, listOf(number)) } },
            if (c.phones.isEmpty()) c.emails.firstOrNull()?.let { email -> PillItem(AppIcons.Email, "Email", PillMotion.WIGGLE) { Reach.email(context, listOf(email)) } } else null,
            PillItem(if (c.starred) AppIcons.StarOutline else AppIcons.Star, if (c.starred) "Unfavorite" else "Favorite", PillMotion.BOUNCE, colors.primary) {
                haptics.toggle(!c.starred)
                scope.launch { writer.star(c.id, !c.starred) }
            },
            PillItem(AppIcons.Share, "Share", PillMotion.BOUNCE) { Reach.share(context, listOf(c.lookup), c.name) },
            onSelect?.let { select -> PillItem(AppIcons.CheckCircle, "Select", PillMotion.BOUNCE) { select(c.id) } },
            PillItem(AppIcons.Delete, "Delete", PillMotion.DROP, colors.error, danger = true) { onDelete(c) }
        ),
        columns = 2
    )
}

/**
 * Cards people shared through the encrypted chat, on top of the list until
 * applied or ignored on their page; one from someone not saved opens as a
 * new contact to save.
 */
@Composable
internal fun SharedWithYouCard(people: List<Contact>, onOpen: (Long) -> Unit) {
    val offers: com.yaz.contacts.data.contacts.Offers = koinInject()
    val all by offers.offers.collectAsState()
    if (all.isEmpty()) return
    val drafts: com.yaz.contacts.core.handoff.Drafts = koinInject()
    val nav = LocalImport.current
    // Its heading over its people, each on their own capsule as everywhere in the list (PersonLine).
    androidx.compose.foundation.layout.Column(
        verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp),
        modifier = Modifier.widthIn(max = LineWidth).fillMaxWidth()
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = CARD_CONTENT_START, top = 10.dp)) {
            androidx.compose.material3.Icon(AppIcons.Update, null, tint = LocalGlass.current?.headingTint ?: MaterialTheme.colorScheme.primary)
            Text("Shared with you", style = MaterialTheme.typography.titleSmall, color = LocalGlass.current?.headingTint ?: MaterialTheme.colorScheme.primary, modifier = Modifier.padding(start = 10.dp))
        }
        all.forEach { offer ->
            val key = com.yaz.contacts.data.contacts.Offers.key(offer.number)
            val who = people.firstOrNull { c -> c.phones.any { com.yaz.contacts.data.contacts.Offers.key(it) == key } }
            val title = who?.name ?: com.yaz.contacts.core.vcard.VCard.parse(offer.card, max = 1).firstOrNull()?.title ?: offer.number
            PersonLine(
                name = title,
                photo = who?.photo,
                subtitle = if (who != null) "Their card changed" else "Not in your contacts yet",
                starred = false,
                onOpen = { if (who != null) onOpen(who.id) else nav(drafts.put(offer.card)) },
                accent = true,
                look = who?.look
            )
        }
    }
}

/** Saves a number as a new contact (or into one); given by the app's navigation. */
val LocalSave = androidx.compose.runtime.staticCompositionLocalOf<androidx.compose.runtime.MutableState<((String) -> Unit)?>> { androidx.compose.runtime.mutableStateOf(null) }

/** Opens the import screen for cards held in Drafts; given by the app's navigation. */
val LocalImport = androidx.compose.runtime.staticCompositionLocalOf<(Long) -> Unit> { {} }

/**
 * Birthdays today and in the week, on top of the list: a word to them goes
 * through the messaging app, a call through the phone app. [anniversaries]
 * stand among them by day, each marked as one.
 */
@Composable
internal fun BirthdayCardShown(birthdays: List<Triple<Contact, Long, Int?>>, onOpen: (Long) -> Unit, anniversaries: List<Triple<Contact, Long, Int?>> = emptyList()) {
    val context = LocalContext.current
    val coming = (birthdays.map { it to false } + anniversaries.map { it to true }).sortedBy { it.first.second }
    val heading = when {
        anniversaries.isEmpty() -> "Birthdays"
        birthdays.isEmpty() -> "Anniversaries"
        else -> "Birthdays and anniversaries"
    }
    // Its heading over its people, each on their own capsule as everywhere in the list (PersonLine).
    androidx.compose.foundation.layout.Column(
        verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp),
        modifier = Modifier.widthIn(max = LineWidth).fillMaxWidth()
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = CARD_CONTENT_START, top = 10.dp)) {
            androidx.compose.material3.Icon(if (birthdays.isEmpty()) AppIcons.Event else AppIcons.Cake, null, tint = LocalGlass.current?.headingTint ?: MaterialTheme.colorScheme.primary)
            Text(heading, style = MaterialTheme.typography.titleSmall, color = LocalGlass.current?.headingTint ?: MaterialTheme.colorScheme.primary, modifier = Modifier.padding(start = 10.dp))
        }
        coming.forEach { (event, anniversary) ->
            val (c, wait, age) = event
            val haptics = rememberHaptics()
            PersonLine(
                name = c.name,
                photo = c.photo,
                subtitle = when (wait) {
                    0L -> "Today"
                    1L -> "Tomorrow"
                    else -> "In $wait days"
                } + if (anniversary) ", anniversary" + (age?.takeIf { it > 0 }?.let { if (it == 1) ", 1 year" else ", $it years" } ?: "")
                else age?.let { ", $it" } ?: "", // joined with a comma, as AOSP Dialer's CallLogEntryText.java (https://android.googlesource.com/platform/packages/apps/Dialer/+/refs/heads/main/java/com/android/dialer/calllogutils/CallLogEntryText.java)
                starred = false,
                onOpen = { onOpen(c.id) },
                subtitleColor = if (wait == 0L) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                look = c.look,
                trailing = c.phones.firstOrNull()?.let { number ->
                    {
                        Row {
                            if (Reach.canMessage(context)) androidx.compose.material3.IconButton(onClick = { haptics.tick(); Reach.message(context, listOf(number)) }) {
                                androidx.compose.material3.Icon(AppIcons.Message, "Write to ${c.name}", tint = MaterialTheme.colorScheme.primary)
                            }
                            androidx.compose.material3.IconButton(onClick = { haptics.firm(); Reach.call(context, number) }) {
                                androidx.compose.material3.Icon(AppIcons.Call, "Call ${c.name}", tint = AnswerGreen)
                            }
                        }
                    }
                }
            )
        }
    }
}

/** Stands for the user's card before they made one. */
internal val NO_CARD = Contact(-1L, "", "", "", null, false)

/** From this many contacts, the letters stand at the edge of the list. */
private const val RAIL_FROM = 12


/** The people kept private, found by name, number or email. */
@Composable
private fun PrivateList(people: List<com.yaz.contacts.data.contacts.PrivateBook.Person>, query: String, padding: androidx.compose.foundation.layout.PaddingValues, onOpen: (String) -> Unit, state: androidx.compose.foundation.lazy.LazyListState) {
    val q = query.trim().lowercase()
    val digits = q.filter(Char::isDigit)
    val shown = remember(people, q) {
        if (q.isBlank()) people else people.filter { p ->
            val d = p.details
            d.display.lowercase().contains(q) ||
                d.emails.any { it.value.lowercase().contains(q) } ||
                (digits.length >= 3 && d.phones.any { it.value.filter(Char::isDigit).contains(digits) })
        }
    }
    if (shown.isEmpty()) {
        EmptyZone(
            title = if (people.isEmpty()) "No one private" else "No one found",
            message = "",
            icon = AppIcons.Lock,
            modifier = Modifier.fillMaxSize().padding(padding)
        )
        return
    }
    val motion = MaterialTheme.motionScheme
    androidx.compose.foundation.lazy.LazyColumn(
        state = state,
        contentPadding = androidx.compose.foundation.layout.PaddingValues(start = PageGutter, end = PageGutter, top = padding.calculateTopPadding() + 8.dp, bottom = padding.calculateBottomPadding() + 96.dp),
        verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.fillMaxSize()
    ) {
        items(shown.size, key = { shown[it].id }) { i ->
            val p = shown[i]
            PersonLine(
                name = p.details.display,
                photo = null,
                subtitle = p.details.phones.firstOrNull()?.value ?: p.details.emails.firstOrNull()?.value,
                starred = false,
                onOpen = { onOpen(p.id) },
                look = p.details.look,
                modifier = Modifier.animateItem(fadeInSpec = motion.defaultEffectsSpec(), placementSpec = motion.defaultSpatialSpec(), fadeOutSpec = motion.fastEffectsSpec())
            )
        }
    }
}
