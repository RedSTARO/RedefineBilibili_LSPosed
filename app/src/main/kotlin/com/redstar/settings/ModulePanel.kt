// SPDX-License-Identifier: MIT · RedSTAR_LSPosed / kit v1
package com.redstar.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.*
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import top.yukonga.miuix.kmp.basic.*
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.basic.Close
import top.yukonga.miuix.kmp.icon.basic.Search
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.preference.WindowDropdownPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.window.WindowDialog

@Composable
internal fun ModulePanel(
    module: ModuleInfo, model: SettingsModel, back: (() -> Unit)? = null,
    extra: Pair<String, () -> Unit>? = null,
) {
    val pkg = module.pkg
    LifecycleResumeEffect(pkg) {
        model.load(pkg)
        onPauseOrDispose { }
    }
    val page = model.page.takeIf { model.target == pkg }
    val error = model.error.takeIf { model.target == pkg }
    val groups = remember(page) { page?.rows.orEmpty().groupBy { it.group } }
    var group by rememberSaveable(pkg) { mutableStateOf<String?>(null) }
    var search by rememberSaveable(pkg) { mutableStateOf("") }
    var showGuide by rememberSaveable(pkg) { mutableStateOf(false) }
    var editing by rememberSaveable(pkg) { mutableStateOf<String?>(null) }
    val selected = group?.takeIf { it in groups }
    val filtered = remember(page, search, selected) {
        val words = search.trim().split(' ', '　')
        page?.rows.orEmpty().filter { row ->
            (selected == null || selected == row.group) && words.all {
                "${row.group} ${row.title} ${row.summary} ${row.key}".contains(it, ignoreCase = true)
            }
        }
    }
    val mainList = rememberLazyListState()
    val detailList = rememberLazyListState()
    val detail = search.isNotBlank() || selected != null
    val list = if (detail) detailList else mainList
    val focus = LocalFocusManager.current
    LaunchedEffect(error) { if (error != null) list.scrollToItem(0) }
    LaunchedEffect(search, selected) { if (detail) detailList.scrollToItem(0) }
    val goBack: (() -> Unit)? = when {
        search.isNotBlank() -> ({ focus.clearFocus(); search = "" })
        selected != null -> ({ group = null })
        else -> back
    }
    BackHandler(enabled = goBack != null) { goBack?.invoke() }
    fun change(row: Setting, value: String) = model.change(pkg, row.key, value)
    val draw: @Composable (Setting) -> Unit = { row ->
        Field(row, !model.busy && error == null, { change(row, it) }, {
            model.clearSavedKey()
            editing = row.key
        })
    }
    Dashboard(title = selected ?: module.label, refreshing = model.busy, refresh = { model.load(pkg) },
        guide = { showGuide = true }, back = goBack, list = list) { wide, section ->
        if (error != null || page == null) item {
            Card(section) {
                if (error != null) ArrowPreference(title = "重新读取设置", summary = error, onClick = { model.load(pkg) })
                else BasicComponent(title = "正在读取设置…")
                if (error != null && page == null && extra != null) {
                    ArrowPreference(title = extra.first, onClick = extra.second)
                }
            }
        }
        if (page == null) return@Dashboard
        if (!detail) item {
            Box(section) { StatusCard(page.status, page.summary, module.icon) { showGuide = true } }
        }
        if (page.rows.size > 20 || search.isNotEmpty()) item(key = "search") {
            Card(section.padding(top = 12.dp, bottom = 4.dp)) { SearchField(search) { search = it } }
        }
        if (detail) {
            if (filtered.isEmpty()) item { Box(section) { Section("没有匹配的设置") } }
            // Long, device-dependent feature lists must remain lazy even in a single group.
            itemsIndexed(filtered, key = { _, row -> "row:${row.key}" }) { index, row ->
                Column(section.padding(top = 6.dp)) {
                    if (selected == null && filtered.getOrNull(index - 1)?.group != row.group) Section(row.group)
                    Card { draw(row) }
                }
            }
        } else {
            val names = groups.keys.filterNot { it == "更多" }
            val inline = names.take(3).takeWhile { groups.getValue(it).size <= 12 }
            val nested = names.drop(inline.size)
            val cards = @Composable { name: String ->
                Section(name)
                Card { groups.getValue(name).forEach { row -> key(row.key) { draw(row) } } }
            }
            val more = @Composable {
                if (nested.isNotEmpty()) {
                    Section("分组设置")
                    Card {
                        nested.forEach { name ->
                            val count = groups.getValue(name).count { it.type != "note" }
                            ArrowPreference(title = name, endActions = {
                                Text("$count 项", color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                            }, onClick = { group = name })
                        }
                    }
                }
                Section("更多")
                Card {
                    groups["更多"]?.forEach { row -> key(row.key) { draw(row) } }
                    if (extra != null) ArrowPreference(title = extra.first, onClick = extra.second)
                    ArrowPreference(title = "关于模块", summary = "${module.label} · v${module.version}",
                        onClick = { showGuide = true })
                }
            }
            item {
                if (wide && inline.isNotEmpty()) {
                    Row(section, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                        Column(Modifier.weight(1f)) { inline.forEach { cards(it) } }
                        Column(Modifier.weight(1f)) { more() }
                    }
                } else Column(section) { inline.forEach { cards(it) }; more() }
            }
        }
    }
    Guide(showGuide, "使用说明", "${module.label} · v${module.version}\n$pkg\n\n${page?.guide.orEmpty()}") {
        showGuide = false
    }
    val field = page?.rows?.firstOrNull { it.key == editing }
    LaunchedEffect(model.savedKey, editing) {
        if (editing != null && model.savedKey == editing) editing = null
    }
    if (field != null && field.enabled && (field.type == "text" || field.type == "reset")) {
        Editor(field, model.busy, error, dismiss = { editing = null }) { value -> change(field, value) }
    }
}

@Composable
private fun Field(row: Setting, ready: Boolean, change: (String) -> Unit, edit: () -> Unit) {
    val enabled = ready && row.enabled
    val summary = row.summary.ifBlank { null }
    when (row.type) {
        "toggle" -> {
            val checked = row.value.toBooleanStrict()
            SwitchPreference(title = row.title, summary = summary, checked = checked, enabled = enabled,
                insideMargin = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                modifier = Modifier.clearAndSetSemantics {
                    contentDescription = listOfNotNull(row.title, summary).joinToString("，")
                    role = Role.Switch
                    toggleableState = ToggleableState(checked)
                    if (enabled) onClick { change((!checked).toString()); true } else disabled()
                }, onCheckedChange = { change(it.toString()) })
        }
        "choice" -> WindowDropdownPreference(title = row.title, summary = summary, enabled = enabled,
            items = row.options.map { it.second }, selectedIndex = row.options.indexOfFirst { it.first == row.value },
            onSelectedIndexChange = { change(row.options[it].first) })
        "note" -> BasicComponent(title = row.title, summary = summary)
        "text", "reset" -> ArrowPreference(title = row.title, summary = summary, enabled = enabled, onClick = edit)
    }
}

@Composable
private fun SearchField(query: String, change: (String) -> Unit) {
    val colors = MiuixTheme.colorScheme
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(start = 16.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Icon(MiuixIcons.Basic.Search, null, Modifier.size(20.dp), tint = colors.onSurfaceVariantSummary)
        BasicTextField(value = query, onValueChange = { change(it.take(80)) }, singleLine = true,
            textStyle = MiuixTheme.textStyles.body1.copy(color = colors.onSurface),
            cursorBrush = SolidColor(colors.primary),
            modifier = Modifier.weight(1f).semantics { contentDescription = "搜索设置" },
            decorationBox = { input ->
                Box(Modifier.heightIn(min = 48.dp), contentAlignment = Alignment.CenterStart) {
                    if (query.isEmpty()) Text("搜索设置", color = colors.onSurfaceVariantSummary)
                    input()
                }
            })
        if (query.isNotEmpty()) IconButton(onClick = { change("") }, modifier = Modifier.size(48.dp)) {
            Icon(MiuixIcons.Basic.Close, "清空搜索", Modifier.size(18.dp))
        }
    }
}

@Composable
private fun Editor(row: Setting, busy: Boolean, error: String?, dismiss: () -> Unit, submit: (String) -> Unit) {
    val reset = row.type == "reset"
    var draft by rememberSaveable(row.key) { mutableStateOf(row.value) }
    WindowDialog(show = true, title = row.title,
        summary = error ?: if (reset) "将恢复此项的默认设置，是否继续？" else row.summary,
        onDismissRequest = dismiss) {
        val colors = MiuixTheme.colorScheme
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (!reset) {
                BasicTextField(value = draft, onValueChange = { draft = it.take(row.limit) }, enabled = !busy,
                    minLines = 3, maxLines = 6, cursorBrush = SolidColor(colors.primary),
                    textStyle = MiuixTheme.textStyles.body1.copy(color = colors.onSurface),
                    modifier = Modifier.fillMaxWidth().background(colors.background, RoundedCornerShape(14.dp))
                        .padding(14.dp).semantics { contentDescription = row.title })
                Text("${draft.length} / ${row.limit}", style = MiuixTheme.textStyles.body2,
                    color = colors.onSurfaceVariantSummary)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                TextButton("取消", dismiss, Modifier.weight(1f), minHeight = 48.dp)
                TextButton(if (reset) "恢复" else "保存", { submit(if (reset) "reset" else draft) },
                    Modifier.weight(1f), enabled = !busy && (!reset || error == null), minHeight = 48.dp,
                    colors = ButtonDefaults.textButtonColorsPrimary())
            }
        }
    }
}
