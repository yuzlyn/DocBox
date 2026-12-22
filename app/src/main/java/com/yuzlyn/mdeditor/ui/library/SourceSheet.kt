package com.yuzlyn.mdeditor.ui.library

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.yuzlyn.mdeditor.data.source.*
import com.yuzlyn.mdeditor.ui.component.BackNavigationIcon
import com.yuzlyn.mdeditor.ui.component.ConstrainedContent
import com.yuzlyn.mdeditor.ui.i18n.AppStrings
import com.yuzlyn.mdeditor.ui.i18n.LocalAppStrings
import com.yuzlyn.mdeditor.ui.screen.SegmentedSettingRow
import com.yuzlyn.mdeditor.ui.screen.SettingPosition
import com.yuzlyn.mdeditor.ui.screen.SettingsRow
import com.yuzlyn.mdeditor.ui.theme.AppIcons
import com.yuzlyn.mdeditor.ui.theme.AppMotion
import com.yuzlyn.mdeditor.ui.theme.AppScaffold
import com.yuzlyn.mdeditor.ui.theme.AppSheet
import com.yuzlyn.mdeditor.ui.theme.AppSheetBody
import com.yuzlyn.mdeditor.ui.theme.Space
import com.yuzlyn.mdeditor.ui.theme.appScrollPadding
import com.yuzlyn.mdeditor.ui.theme.topBarOffset
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.json.JSONObject
import ui.feice.mochi.anim.mochiReduceMotion
import ui.feice.mochi.basic.*
import ui.feice.mochi.effect.overscroll.MochiScrollDefaults
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.withMochiItemAnimation
import ui.feice.mochi.theme.MochiTheme

internal fun AppStrings.explain(error: SourceError, signingIn: Boolean = false) =
    when (error.problem) {
        Problem.AUTH ->
            when {
                !signingIn -> sourceAuth
                error.status == 401 || error.status == 403 ->
                    "$sourceForbidden · HTTP ${error.status}"
                error.status != null && error.status in 300..399 ->
                    "$sourceLoginRedirect · HTTP ${error.status}"
                else -> sourceLoginFailed + (error.status?.let { " · HTTP $it" } ?: "")
            }
        Problem.LOGIN_SITE -> "$sourceLoginSiteChanged · HTTP ${error.status}"
        Problem.NOT_BOOK -> sourceNotBook
        Problem.ADDRESS -> sourceBadAddress
        Problem.FORMAT -> sourceBadFormat
        Problem.LIMIT -> sourceLimit
        Problem.VERIFY -> sourceVerification + (error.status?.let { " · HTTP $it" } ?: "")
        Problem.DNS -> "$sourceNetwork · DNS"
        Problem.TIMEOUT -> sourceTimeout
        Problem.TLS -> "$sourceNetwork · TLS"
        Problem.NETWORK ->
            when (error.status) {
                403 -> "$sourceForbidden · HTTP 403"
                null -> sourceNetwork
                else -> "$sourceNetwork · HTTP ${error.status}"
            }
        Problem.RULE -> sourceRule
        Problem.SCRIPT -> sourceScript
        Problem.EMPTY -> sourceEmpty
        Problem.DISABLED -> sourceDisabled
        Problem.STORAGE -> sourceStorage
    }

@Composable
internal fun SourcePanel(
    title: String,
    message: String?,
    busy: Boolean,
    onDismiss: () -> Unit,
    initial: MochiSheetDetent = MochiSheetDetent.Medium,
    content: LazyListScope.(() -> Unit) -> Unit,
) {
    AppSheet(initial = initial, onDismiss = onDismiss) { state ->
        SourcePanelBody(title, message, busy) { content { state.hide() } }
    }
}

@Composable
private fun SourcePanelBody(
    title: String,
    message: String?,
    busy: Boolean,
    modifier: Modifier = Modifier,
    content: LazyListScope.() -> Unit,
) {
    val strings = LocalAppStrings.current
    // MochiSheet already consumes the IME inset. A second inset hides the import action.
    AppSheetBody(title, modifier = modifier, scroll = false) {
        key(title) {
            LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
                contentPadding = appScrollPadding(bottom = Space.s300),
            ) {
                if (!message.isNullOrBlank())
                    item { Text(message, style = MochiTheme.textStyles.bodyMedium) }
                if (busy) item { MochiListRow(title = strings.sourceLoading, loading = true) }
                else content()
            }
        }
    }
}

internal fun Source.loginStatus(strings: AppStrings): String? =
    when {
        !enabled || auth == null -> null
        SourceNetwork.signedIn(this) -> strings.sourceSignedIn
        auth?.optBoolean("optional") == true -> strings.sourceLoginOptional
        else -> strings.sourceLoginRequired
    }

internal fun Source.caption(strings: AppStrings): String {
    val group = JSONObject(config).str("group")
    return listOfNotNull(
            strings.sourcePriority.takeIf { priority },
            loginStatus(strings),
            host.takeUnless { needsOrigin },
            group.takeIf { it.isNotBlank() },
            if (scripted) "JS" else null,
        )
        .joinToString(" · ")
}

@Composable
internal fun filteredSources(entries: List<Source>, query: String): List<Source> =
    remember(entries, query) {
        val needle = query.trim()
        if (needle.isEmpty()) entries
        else entries.filter { it.name.contains(needle, true) || it.base.contains(needle, true) }
    }

internal fun LazyListScope.sourceFilter(
    entries: List<Source>,
    query: String,
    settingsPage: Boolean = false,
    onChange: (String) -> Unit,
) {
    if (entries.size > 8 || query.isNotEmpty())
        item {
            // The settings LazyColumn already supplies a 2 dp gap between items.
            val spacing = if (settingsPage) Space.s150 - Space.s25 else 0.dp
            MochiTextField(
                value = query,
                onValueChange = onChange,
                placeholder = LocalAppStrings.current.searchPageTitle,
                modifier = Modifier.fillMaxWidth().padding(vertical = spacing),
            )
        }
    else if (settingsPage && entries.isNotEmpty()) item { Spacer(Modifier.height(Space.s150)) }
}

@Composable
internal fun SourceManager(onDismiss: () -> Unit) = SourceManagerContent(page = false, onDismiss)

@Composable
internal fun BookSourceSettingsScreen(onBack: () -> Unit) =
    SourceManagerContent(page = true, onBack)

@Composable
private fun SourceManagerContent(page: Boolean, onDismiss: () -> Unit) {
    val s = LocalAppStrings.current
    val store = SourceStore.get(LocalContext.current)
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    var adding by rememberSaveable { mutableStateOf(!page) }
    var address by remember { mutableStateOf("") }
    var test by rememberSaveable { mutableStateOf("") }
    var entries by remember { mutableStateOf(emptyList<Source>()) }
    var preview by remember { mutableStateOf<ImportBatch?>(null) }
    var selected by remember { mutableStateOf(emptySet<String>()) }
    var current by remember { mutableStateOf<Source?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var login by remember { mutableStateOf(false) }
    var signedIn by
        remember(current) { mutableStateOf(current?.let(SourceNetwork::signedIn) == true) }
    var site by remember { mutableStateOf("") }
    var editSite by remember { mutableStateOf(false) }
    var account by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var verification by
        remember(current, login, test, editSite) { mutableStateOf<SourceBrowserLink?>(null) }
    fun leaveLogin() {
        login = false
        site = ""
        editSite = false
        account = ""
        password = ""
        message = null
        focus.clearFocus()
    }
    fun cancelSiteEdit() {
        if (current?.needsOrigin != false) return leaveLogin()
        focus.clearFocus()
        message = null
        editSite = false
    }
    var removing by remember { mutableStateOf(false) }
    var operation by remember { mutableStateOf<Job?>(null) }
    var showProgress by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(true) }
    var reload by remember { mutableIntStateOf(0) }
    LaunchedEffect(store, reload) {
        try {
            entries = store.list()
        } catch (e: Exception) {
            message = s.explain(e.asSourceError())
        } finally {
            loading = false
        }
    }

    fun run(showLoading: Boolean = true, verifySource: Source? = null, action: suspend () -> Unit) {
        if (busy) return
        // Invalid URLs can fail synchronously before launch returns. Set the flag first.
        busy = true
        showProgress = showLoading
        focus.clearFocus()
        message = null
        verification = null
        operation =
            scope.launch {
                try {
                    action()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    val error = e.asSourceError()
                    verification = verifySource?.browserLink(error)
                    message =
                        if (verification != null) null
                        else s.explain(error, signingIn = login && !editSite)
                } finally {
                    busy = false
                }
            }
    }
    fun openLogin(entry: Source) {
        fun showLogin(target: Source) {
            message = null
            current = target
            editSite = target.needsOrigin
            login = true
        }
        if (!entry.needsOrigin) showLogin(entry)
        else
            run {
                val target = store.loginSite(entry)
                if (target != entry) {
                    store.save(listOf(target))
                    entries = store.list()
                }
                showLogin(target)
            }
    }
    suspend fun save(batch: ImportBatch) {
        store.save(batch.entries)
        entries = store.list()
        current = null
        preview = null
        selected = emptySet()
        address = ""
        adding = false
        message =
            listOfNotNull(
                    "${s.sourceImported} · ${batch.entries.size}",
                    if (batch.skipped > 0) "${s.sourceSkipped} · ${batch.skipped}" else null,
                    if (batch.entries.size > 32) s.sourceTooMany else null,
                    batch.entries
                        .filter { it.auth?.optBoolean("optional") == false }
                        .takeIf { it.isNotEmpty() }
                        ?.joinToString(
                            limit = 3,
                            truncated = "…",
                            postfix = " · ${s.sourceLoginRequired}",
                        ) {
                            it.name
                        },
                )
                .joinToString("\n")
    }
    fun submit() {
        val input = address.trim()
        if (input.isNotEmpty()) run { save(store.preview(input)) }
    }
    // Only a refresh needs a selection step: a subscription may have added unrelated sites.
    fun reviewUpdate(batch: ImportBatch, subscription: String) {
        preview = batch
        val existing =
            entries.filter { it.subscription == subscription }.mapTo(mutableSetOf()) { it.id }
        selected = batch.entries.map { it.id }.filter { it in existing }.toSet()
        if (!page) current = null
    }
    val pick =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) run { save(store.preview(uri)) }
        }
    val batch = preview
    val source = current
    var listFilter by rememberSaveable { mutableStateOf("") }
    var reviewFilter by remember(batch) { mutableStateOf("") }
    val filter = if (batch == null) listFilter else reviewFilter
    val candidates = batch?.entries ?: entries
    val visible = filteredSources(candidates, filter)
    val step =
        when {
            login && editSite ->
                if (source?.needsOrigin == true) SourceStep.SetupSite else SourceStep.EditSite
            login -> SourceStep.Login
            batch != null -> SourceStep.Review
            source != null -> SourceStep.Details
            adding -> SourceStep.Add
            else -> SourceStep.List
        }
    val title =
        when (step) {
            SourceStep.SetupSite,
            SourceStep.EditSite -> s.sourceEditSite
            SourceStep.Login -> s.sourceSignIn
            SourceStep.Review -> s.preview
            SourceStep.Details -> requireNotNull(source).name
            SourceStep.Add -> s.sourceAdd
            SourceStep.List -> s.sourceManage
        }
    // Keep the outgoing page intact until its exit finishes, even after state changes.
    val showForm = adding || (!page && entries.isEmpty())
    val confirming = removing
    val browserLink = verification
    val rows: LazyListScope.() -> Unit = {
        when {
            source != null && (step == SourceStep.EditSite || step == SourceStep.SetupSite) -> {
                item {
                    if (!page) MochiListRow(title = s.back, onClick = ::cancelSiteEdit)
                    fun confirmSite() {
                        if (site.isBlank()) return
                        run(showLoading = false) {
                            val updated = source.withOrigin(site.trim())
                            if (updated != source) {
                                store.save(listOf(updated))
                                entries = store.list()
                            }
                            current = updated
                            editSite = false
                        }
                    }
                    MochiTextField(
                        value = site,
                        onValueChange = { site = it },
                        placeholder = s.sourceSite,
                        keyboardOptions =
                            KeyboardOptions(
                                keyboardType = KeyboardType.Uri,
                                imeAction = ImeAction.Done,
                            ),
                        keyboardActions = KeyboardActions(onDone = { confirmSite() }),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    SourceActions(Modifier.padding(vertical = Space.s150), alignStart = true) {
                        SourceActionButton(
                            s.done,
                            AppIcons.Check,
                            enabled = site.isNotBlank(),
                            busy = busy,
                            onClick = ::confirmSite,
                        )
                    }
                }
            }
            step == SourceStep.Login && source != null -> {
                item {
                    if (!page) MochiListRow(title = s.back, onClick = ::leaveLogin)
                    val home = remember(source) { source.browserHome()?.toString() }
                    val origin = home ?: source.base.toHttpUrl().origin().toString()
                    if (source.userOrigin) {
                        SegmentedSettingRow(
                            SettingPosition(last = home == null),
                            SettingsRow(AppIcons.Edit, origin) {
                                focus.clearFocus()
                                account = ""
                                password = ""
                                message = null
                                site = origin
                                editSite = true
                            },
                        )
                        if (home != null) Spacer(Modifier.height(Space.s25))
                    } else
                        Text(
                            origin,
                            style = MochiTheme.textStyles.bodyMedium,
                            modifier = Modifier.padding(vertical = Space.s150),
                        )
                    if (home != null)
                        SourceVerificationRow(
                            source.name,
                            home,
                            settingPosition = SettingPosition(first = !source.userOrigin),
                            onOpened = { message = null },
                        )
                    Spacer(Modifier.height(Space.s150))
                    fun submitLogin() {
                        if (account.isBlank() || password.isEmpty()) return
                        val user = account.trim()
                        val secret = password
                        password = ""
                        run {
                            SourceNetwork.signIn(source, user, secret)
                            signedIn = true
                            leaveLogin()
                        }
                    }
                    MochiTextField(
                        value = account,
                        onValueChange = { account = it },
                        placeholder = s.sourceAccount,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(Space.s100))
                    MochiTextField(
                        value = password,
                        onValueChange = { password = it },
                        placeholder = s.sourcePassword,
                        secure = true,
                        singleLine = true,
                        keyboardOptions =
                            KeyboardOptions(
                                keyboardType = KeyboardType.Password,
                                imeAction = ImeAction.Done,
                            ),
                        keyboardActions = KeyboardActions(onDone = { submitLogin() }),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    SourceActions(Modifier.padding(vertical = Space.s150), alignStart = true) {
                        SourceActionButton(
                            s.sourceSignIn,
                            AppIcons.Person,
                            enabled = account.isNotBlank() && password.isNotEmpty(),
                            onClick = ::submitLogin,
                        )
                    }
                }
            }
            batch != null -> {
                item {
                    MochiListRow(
                        title = s.sourceImport,
                        value = "${selected.size} / ${batch.entries.size}",
                        enabled = selected.isNotEmpty(),
                        onClick = {
                            run {
                                save(
                                    batch.copy(entries = batch.entries.filter { it.id in selected })
                                )
                            }
                        },
                    )
                    MochiListRow(
                        title = s.cancel,
                        onClick = {
                            preview = null
                            message = null
                        },
                    )
                    if (batch.entries.size > 1)
                        MochiListRow(
                            title = if (selected.isEmpty()) s.selectAll else s.clear,
                            onClick = {
                                selected =
                                    if (selected.isEmpty()) visible.map { it.id }.toSet()
                                    else emptySet()
                            },
                        )
                }
                sourceFilter(candidates, filter) { reviewFilter = it }
                items(visible, key = { it.id }) { candidate ->
                    MochiListRow(
                        title = candidate.name,
                        subtitle = candidate.caption(s),
                        checked = candidate.id in selected,
                        onClick = {
                            if (candidate.id in selected) selected -= candidate.id
                            else selected += candidate.id
                        },
                    )
                }
            }
            source != null -> {
                item {
                    if (page)
                        Text(
                            source.caption(s),
                            style = MochiTheme.textStyles.bodyMedium,
                            color = MochiTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(bottom = Space.s150),
                        )
                    else
                        MochiListRow(
                            title = s.back,
                            subtitle = source.caption(s),
                            onClick = {
                                current = null
                                removing = false
                                message = null
                            },
                        )
                    if (confirming) {
                        SegmentedSettingRow(
                            SettingPosition(last = false),
                            SettingsRow(
                                AppIcons.Delete,
                                s.delete,
                                subtitle = s.sourceDelete,
                                showChevron = false,
                            ) {
                                run {
                                    store.delete(source)
                                    entries = store.list()
                                    current = null
                                    removing = false
                                }
                            },
                            destructive = true,
                        )
                        Spacer(Modifier.height(Space.s25))
                        SegmentedSettingRow(
                            SettingPosition(first = false),
                            SettingsRow(AppIcons.Close, s.cancel, showChevron = false) {
                                removing = false
                            },
                        )
                    } else {
                        val subscribed = source.subscription.isNotBlank()
                        val hasLogin = source.auth != null && source.enabled
                        // Keep the switches and their animations mounted while SQLite commits.
                        SegmentedSettingRow(
                            SettingPosition(last = false),
                            SettingsRow(
                                AppIcons.Tune,
                                if (source.enabled) s.sourceEnabled else s.sourceDisabled,
                                showChevron = false,
                                trailing = {
                                    MochiSwitch(
                                        source.enabled,
                                        onCheckedChange = null,
                                        modifier = Modifier.clearAndSetSemantics {},
                                    )
                                },
                            ) {
                                run(showLoading = false) {
                                    store.toggle(source)
                                    val updated = source.copy(enabled = !source.enabled)
                                    entries = store.list()
                                    if (current?.id == source.id) current = updated
                                }
                            },
                            switchState = source.enabled,
                        )
                        Spacer(Modifier.height(Space.s25))
                        SegmentedSettingRow(
                            SettingPosition(first = false, last = !subscribed && !hasLogin),
                            SettingsRow(
                                AppIcons.BookmarkBorder,
                                s.sourcePriority,
                                enabled = source.enabled || source.priority,
                                showChevron = false,
                                trailing = {
                                    MochiSwitch(
                                        source.priority,
                                        onCheckedChange = null,
                                        modifier = Modifier.clearAndSetSemantics {},
                                    )
                                },
                            ) {
                                run(showLoading = false) {
                                    if (store.togglePriority(source)) {
                                        entries = store.list()
                                        if (current?.id == source.id)
                                            current = entries.find { it.id == source.id }
                                    } else message = s.sourcePriorityLimit
                                }
                            },
                            switchState = source.priority,
                        )
                        if (subscribed) {
                            Spacer(Modifier.height(Space.s25))
                            SegmentedSettingRow(
                                SettingPosition(first = false, last = !hasLogin),
                                SettingsRow(AppIcons.Refresh, s.sourceUpdate) {
                                    run {
                                        reviewUpdate(
                                            store.preview(source.subscription),
                                            source.subscription,
                                        )
                                    }
                                },
                            )
                        }
                        AnimatedVisibility(
                            visible = source.enabled,
                            enter =
                                expandVertically(
                                    AppMotion.defaultSpatial(),
                                    expandFrom = Alignment.Top,
                                ) + fadeIn(AppMotion.defaultEffects()),
                            exit =
                                shrinkVertically(
                                    AppMotion.fastSpatial(),
                                    shrinkTowards = Alignment.Top,
                                ) + fadeOut(AppMotion.fastEffects()),
                        ) {
                            Column {
                                if (source.auth != null) {
                                    val signed = signedIn && SourceNetwork.signedIn(source)
                                    Spacer(Modifier.height(Space.s25))
                                    SegmentedSettingRow(
                                        SettingPosition(first = false),
                                        SettingsRow(
                                            AppIcons.Person,
                                            if (signed) s.sourceSignOut else s.sourceSignIn,
                                            enabled = source.enabled,
                                            showChevron = !signed,
                                        ) {
                                            if (signed) {
                                                SourceNetwork.signOut(source)
                                                signedIn = false
                                                message = null
                                            } else openLogin(source)
                                        },
                                    )
                                }
                                MochiTextField(
                                    value = test,
                                    onValueChange = { test = it },
                                    placeholder = s.sourceTestKey,
                                    modifier =
                                        Modifier.fillMaxWidth().padding(vertical = Space.s150),
                                )
                                SegmentedSettingRow(
                                    SettingPosition(last = browserLink == null),
                                    SettingsRow(
                                        AppIcons.Search,
                                        s.sourceCheck,
                                        showChevron = false,
                                        enabled = source.enabled && test.isNotBlank(),
                                    ) {
                                        run(verifySource = source) {
                                            val start = android.os.SystemClock.elapsedRealtime()
                                            val key = test.trim()
                                            val hits =
                                                withContext(Dispatchers.IO) {
                                                    store.engine.search(source, key)
                                                }
                                            message =
                                                "${s.resultsCount(hits.size)} · ${android.os.SystemClock.elapsedRealtime() - start} ms"
                                        }
                                    },
                                )
                                if (browserLink != null) {
                                    Spacer(Modifier.height(Space.s25))
                                    SourceVerificationRow(
                                        source.name,
                                        browserLink.url,
                                        settingPosition = SettingPosition(first = false),
                                        action = browserLink.action,
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(Space.s150))
                        SegmentedSettingRow(
                            SettingPosition(),
                            SettingsRow(AppIcons.Delete, s.delete, showChevron = false) {
                                removing = true
                            },
                            destructive = true,
                        )
                    }
                }
            }
            showForm -> {
                item {
                    MochiTextField(
                        value = address,
                        onValueChange = { address = it },
                        placeholder = s.sourceAddress,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { submit() }),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    val hasInput = address.isNotBlank()
                    SourceActions(
                        modifier =
                            Modifier.padding(vertical = Space.s150)
                                .animateContentSize(
                                    AppMotion.fastSpatial(),
                                    alignment = Alignment.TopStart,
                                ),
                        alignStart = true,
                    ) {
                        SourceActionButton(s.sourceFile, AppIcons.FileOpen, primary = !hasInput) {
                            pick.launch(arrayOf("application/json", "text/*", "*/*"))
                        }
                        if (hasInput)
                            SourceActionButton(
                                s.sourceImportAll,
                                AppIcons.Download,
                                onClick = ::submit,
                            )
                    }
                    if (!page && entries.isNotEmpty())
                        MochiListRow(
                            title = s.sourceManage,
                            chevron = true,
                            onClick = {
                                adding = false
                                message = null
                            },
                        )
                }
            }
            else -> {
                val add = {
                    adding = true
                    message = null
                }
                item {
                    if (page)
                        SegmentedSettingRow(
                            SettingPosition(),
                            SettingsRow(AppIcons.AddLink, s.sourceAdd, onClick = add),
                        )
                    else MochiListRow(title = s.sourceAdd, chevron = true, onClick = add)
                }
                sourceFilter(candidates, filter, settingsPage = page) { listFilter = it }
                itemsIndexed(visible, key = { _, entry -> entry.id }) { index, entry ->
                    val open = {
                        current = entry
                        message = null
                    }
                    if (page)
                        SegmentedSettingRow(
                            SettingPosition(index == 0, index == visible.lastIndex),
                            SettingsRow(
                                title = entry.name,
                                subtitle = entry.caption(s),
                                onClick = open,
                                trailing = if (entry.enabled) null else ({ Text(s.sourceDisabled) }),
                            ),
                        )
                    else
                        MochiListRow(
                            title = entry.name,
                            subtitle = entry.caption(s),
                            chevron = true,
                            value = if (entry.enabled) null else s.sourceDisabled,
                            onClick = open,
                        )
                }
            }
        }
    }

    val displayed = SourcePage(step, title, message, loading || (busy && showProgress), rows)
    if (!page) {
        SourceManagerPanel(displayed, onDismiss, ::cancelSiteEdit)
        return
    }

    // Keep the filtered list and its position while inspecting a source.
    val listState = rememberLazyListState()
    val nested = adding || source != null || batch != null
    // The title bar can retain its original click handler across content changes.
    val back by
        rememberUpdatedState<() -> Unit> {
            focus.clearFocus()
            when {
                login -> {
                    if (busy) operation?.cancel()
                    if (editSite) cancelSiteEdit() else leaveLogin()
                }
                !nested -> onDismiss()
                removing && !busy -> removing = false
                batch != null && !busy -> {
                    preview = null
                    selected = emptySet()
                    message = null
                }
                else -> {
                    if (busy) {
                        operation?.cancel()
                        loading = true
                        reload++
                    }
                    adding = false
                    removing = false
                    current = null
                    preview = null
                    selected = emptySet()
                    message = null
                }
            }
        }
    BackHandler(enabled = nested) { back() }
    SourceSettingsPages(displayed, listState) { back() }
}

private enum class SourceStep(val depth: Int) {
    List(0),
    Add(1),
    Details(1),
    SetupSite(2),
    Review(2),
    Login(3),
    EditSite(4),
}

private data class SourcePage(
    val step: SourceStep,
    val title: String,
    val message: String?,
    val loading: Boolean,
    val rows: LazyListScope.() -> Unit,
)

@Composable
private fun SourceManagerPanel(
    page: SourcePage,
    onDismiss: () -> Unit,
    onBackFromSite: () -> Unit,
) {
    AppSheet(initial = MochiSheetDetent.Large, onDismiss = onDismiss) {
        BackHandler(
            enabled = page.step == SourceStep.EditSite || page.step == SourceStep.SetupSite,
            onBack = onBackFromSite,
        )
        SourcePages(page, inSheet = true) { shown, active ->
            SourcePanelBody(
                shown.title,
                shown.message,
                shown.loading,
                if (active) Modifier else Modifier.clearAndSetSemantics {},
                shown.rows,
            )
        }
    }
}

@Composable
private fun SourcePages(
    page: SourcePage,
    inSheet: Boolean,
    content: @Composable (SourcePage, Boolean) -> Unit,
) {
    val slide = AppMotion.defaultSpatial<IntOffset>()
    // Outer navigation already animates Settings → Sources. Animate only child steps here.
    // A change in search results, status or selection is never a page change.
    AnimatedContent(
        targetState = page,
        contentKey = { if (inSheet && it.step.depth < 2) SourceStep.List else it.step },
        modifier = if (inSheet) Modifier.fillMaxWidth() else Modifier.fillMaxSize(),
        transitionSpec = {
            val forward = targetState.step.depth > initialState.step.depth
            // The sheet has a shared background, so its forms must travel side by side.
            val divisor = if (inSheet) 1 else 4
            val enter = slideInHorizontally(slide) { if (forward) it else -it / divisor }
            val exit = slideOutHorizontally(slide) { if (forward) -it / divisor else it }
            (enter togetherWith exit)
                .apply { targetContentZIndex = targetState.step.depth.toFloat() }
                .using(null)
        },
        label = "source-settings",
    ) { shown ->
        content(shown, shown.step == page.step)
    }
}

@Composable
private fun SourceSettingsPages(page: SourcePage, listState: LazyListState, onBack: () -> Unit) {
    val s = LocalAppStrings.current
    val reduce = mochiReduceMotion()
    SourcePages(page, inSheet = false) { shown, active ->
        val state = if (shown.step == SourceStep.List) listState else rememberLazyListState()
        AppScaffold(
            modifier = if (active) Modifier else Modifier.clearAndSetSemantics {},
            title = shown.title,
            scrollOffset = state::topBarOffset,
            navigationIcon = { BackNavigationIcon(onBack = onBack, description = s.back) },
        ) { topInset ->
            ConstrainedContent(maxWidth = 720.dp) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize().imePadding(),
                    state = state,
                    userScrollEnabled = active,
                    contentPadding = appScrollPadding(Space.s200, top = topInset + Space.s200),
                    verticalArrangement = Arrangement.spacedBy(Space.s25),
                    flingBehavior = MochiScrollDefaults.flingBehavior(),
                ) {
                    // The animated item wrapper adds a Box. Form items emit multiple vertical rows.
                    val items =
                        if (shown.step == SourceStep.List && !reduce) withMochiItemAnimation()
                        else this
                    if (!shown.message.isNullOrBlank())
                        items.item(key = "status") {
                            Text(shown.message, style = MochiTheme.textStyles.bodyMedium)
                        }
                    if (shown.loading)
                        items.item(key = "loading") {
                            MochiListRow(title = s.sourceLoading, loading = true)
                        }
                    else shown.rows(items)
                }
            }
        }
    }
}
