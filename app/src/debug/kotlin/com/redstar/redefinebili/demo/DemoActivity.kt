@file:Suppress("OVERRIDE_DEPRECATION")

package com.redstar.redefinebili.demo

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.LinearLayout.LayoutParams as Row
import android.widget.RelativeLayout
import android.widget.ScrollView
import android.widget.Toast
import com.redstar.redefinebili.attachDemoDock
import com.redstar.redefinebili.navigation.DockTouchDelegate
import com.redstar.redefinebili.showSettings

/** A host with one real navigation row. The same views own input with or without the module. */
class DemoActivity : Activity() {
    private enum class Tab(val key: String, val title: String, val glyph: Glyph, val videos: List<Int>) {
        Home("home", "首页", Glyph.HOME, films.indices.toList()),
        Discover("discover", "发现", Glyph.DISCOVER, listOf(3, 2, 1, 4)),
        Feed("feed", "动态", Glyph.FEED, listOf(2, 4, 0, 5)),
        Post("publish", "发布", Glyph.POST, emptyList()),
        Saved("saved", "收藏", Glyph.SAVED, listOf(1, 5, 0, 3)),
        Later("later", "稍后", Glyph.LATER, listOf(5, 0, 2)),
        Profile("profile", "我的", Glyph.PERSON, listOf(4, 1, 2, 0))
    }

    private val colors by lazy { Palette(this) }
    private val header by lazy { LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL } }
    private val bar by lazy { LinearLayout(this) }
    private val scroll by lazy { ScrollView(this) }
    private val list by lazy { LinearLayout(this).apply { orientation = LinearLayout.VERTICAL } }
    private var selected = Tab.Home
    private var count = 5
    private var post = true
    private var unread = true
    private var news = true
    private var search: EditText? = null
    private val positions = Bundle()
    private var lastArea: SafeArea? = null
    private var dockTouch: DockTouchDelegate? = null
    private val tabs get() = buildList<Tab> {
        val pages = count - if (post) 1 else 0
        add(Tab.Home)
        if (pages >= 5) add(Tab.Discover)
        if (pages >= 3) add(Tab.Feed)
        if (pages >= 4) add(Tab.Saved)
        if (pages == 6) add(Tab.Later)
        add(Tab.Profile)
        if (post) add(size / 2, Tab.Post)
    }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        if (state != null) {
            count = state.getInt("count", 5)
            post = state.getBoolean("post", true)
            selected = tabs.firstOrNull { it.key == state.getString("page") } ?: Tab.Home
            unread = state.getBoolean("feed", true)
            news = state.getBoolean("news", true)
            state.getBundle("positions")?.let(positions::putAll)
        }
        val root = RelativeLayout(this).apply { setBackgroundColor(colors.paper) }
        bar.id = View.generateViewId()
        bar.setBackgroundColor(colors.bar)
        val height = maxOf(dp(60), dp(39) + label("我的", 11f, colors.ink).lineHeight)
        root.addView(bar, RelativeLayout.LayoutParams(FILL, height).apply { addRule(RelativeLayout.ALIGN_PARENT_BOTTOM) })
        val body = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(body, RelativeLayout.LayoutParams(FILL, FILL).apply {
            addRule(RelativeLayout.ABOVE, bar.id)
            alignWithParent = true
        })
        body.addView(header, Row(FILL, WRAP))
        scroll.addView(list, FILL, WRAP)
        body.addView(scroll, Row(FILL, 0, 1f))
        scroll.isVerticalScrollBarEnabled = false
        header.setPadding(dp(12), dp(4), dp(4), dp(4))
        list.setPadding(dp(16), dp(6), dp(16), dp(12))
        edgeToEdge(root, !colors.dark) { area ->
            if (area != lastArea) {
                root.setPadding(area.left, area.top, area.right, 0)
                if (area.bottom != lastArea?.bottom) {
                    val params = bar.layoutParams as RelativeLayout.LayoutParams
                    params.bottomMargin = area.bottom
                    bar.layoutParams = params
                }
                bar.visibility = if (area.ime > 0) View.GONE else View.VISIBLE
                body.setPadding(0, 0, 0, area.ime)
                lastArea = area
            }
        }
        renderHeader()
        renderList()
        renderTabs()
        setContentView(root)
        if (Build.VERSION.SDK_INT >= 33) {
            onBackInvokedDispatcher.registerOnBackInvokedCallback(android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT) {
                goBack()
            }
        }
        attachDemoDock(this, bar).also { dockTouch = it }
    }

    /** The floating row follows a landing finger on wide screens; the host keeps its own dispatch. */
    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        dockTouch?.beforeTouch(event)
        val result = super.dispatchTouchEvent(event)
        if (event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL) {
            dockTouch?.afterTouch()
        }
        return result
    }

    private fun goBack() {
        when {
            search != null -> closeSearch()
            selected != Tab.Home -> switchTab(Tab.Home)
            else -> finish()
        }
    }

    // API 28–32 only; API 33+ is registered with OnBackInvokedDispatcher in onCreate.
    @android.annotation.SuppressLint("GestureBackNavigation")
    override fun onBackPressed() = goBack()

    override fun onSaveInstanceState(out: Bundle) {
        if (search == null) positions.putInt(selected.key, scroll.scrollY)
        out.putBundle("positions", positions)
        out.putInt("count", count); out.putBoolean("post", post)
        out.putBoolean("feed", unread); out.putBoolean("news", news)
        out.putString("page", selected.key)
        super.onSaveInstanceState(out)
    }

    private fun renderHeader() {
        header.removeAllViews()
        header.addView(label(selected.title, 24f, colors.ink, true).apply {
            setPadding(dp(4), 0, 0, 0); isAccessibilityHeading = true
        }, Row(0, WRAP, 1f))
        header.addView(action(Glyph.SEARCH, "搜索本页视频", colors.ink) { startSearch() })
        header.addView(action(Glyph.LAYOUT, "导航布局", colors.ink) { chooseLayout() })
        header.addView(action(Glyph.SETTINGS, "模块设置", colors.ink) { showSettings(this) })
    }

    private fun startSearch() {
        positions.putInt(selected.key, scroll.scrollY)
        header.removeAllViews()
        header.addView(action(Glyph.BACK, "关闭搜索", colors.ink) { closeSearch() })
        val field = EditText(this).apply {
            hint = "搜索本页视频"
            setSingleLine(true)
            imeOptions = EditorInfo.IME_ACTION_SEARCH
            setTextColor(colors.ink)
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
                override fun afterTextChanged(s: Editable?) { renderList(s.toString().trim()) }
            })
        }
        search = field
        header.addView(field, Row(0, WRAP, 1f))
        field.requestFocus()
        field.post { getSystemService(InputMethodManager::class.java)?.showSoftInput(field, 0) }
    }

    private fun closeSearch() {
        val field = search ?: return
        getSystemService(InputMethodManager::class.java)?.hideSoftInputFromWindow(field.windowToken, 0)
        search = null
        renderHeader()
        renderList()
    }

    private fun chooseLayout() {
        val choices = (3..6).flatMap { listOf(it to false, it to true) }
        val labels = choices.map { (n, withPost) -> "$n 项 · " + if (withPost) "含发布" else "无发布" }
        AlertDialog.Builder(this).setTitle("导航布局")
            .setSingleChoiceItems(labels.toTypedArray(), choices.indexOf(count to post)) { dialog, which ->
                count = choices[which].first; post = choices[which].second
                if (selected !in tabs) switchTab(Tab.Home)
                renderTabs()
                dialog.dismiss()
            }.setNegativeButton("取消", null).show()
    }

    private fun renderTabs() {
        bar.removeAllViews()
        val items = tabs
        val pages = items.filterNot { it == Tab.Post }
        for (tab in items) {
            val item = LinearLayout(this).apply {
                tag = tab.key
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                background = ripple()
                isFocusable = true
                descendantFocusability = LinearLayout.FOCUS_BLOCK_DESCENDANTS
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
                setOnClickListener { switchTab(tab) }
                setOnLongClickListener {
                    Toast.makeText(context, "长按了${tab.title}", Toast.LENGTH_SHORT).show(); true
                }
            }
            val cell = FrameLayout(this).apply { importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS }
            val icon = Symbol(this, tab.glyph, colors.muted)
            val caption = label(tab.title, 11f, colors.muted).apply { importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO }
            if (tab == Tab.Post) {
                icon.background = solid(colors.accent, 12)
                icon.tint = colors.paper
                cell.addView(icon, FrameLayout.LayoutParams(dp(40), dp(32), Gravity.CENTER))
                item.addView(cell, FILL, dp(36))
                item.contentDescription = "发布"
            } else {
                cell.addView(icon, FrameLayout.LayoutParams(dp(24), dp(24), Gravity.CENTER))
                val badge = label("", 9f, Color.WHITE, true).apply {
                    background = solid(0xFFC41E4A.toInt(), 12)
                    gravity = Gravity.CENTER
                    setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 9f)
                    text = if (tab == Tab.Feed) "99+" else ""
                }
                val number = tab == Tab.Feed
                cell.addView(badge, FrameLayout.LayoutParams(dp(if (number) 23 else 8), dp(if (number) 14 else 8), Gravity.TOP or Gravity.END).apply {
                    marginEnd = dp(if (number) 0 else 6)
                })
                item.addView(cell, dp(48), dp(28)); item.addView(caption, WRAP, WRAP)
                item.contentDescription = "${tab.title}，第 ${pages.indexOf(tab) + 1} 项，共 ${pages.size} 项"
            }
            bar.addView(item, Row(0, FILL, 1f))
        }
        refreshTabs()
    }

    private fun refreshTabs() {
        for (tab in tabs) {
            if (tab == Tab.Post) continue
            val item = bar.findViewWithTag<LinearLayout>(tab.key) ?: continue
            val cell = item.getChildAt(0) as FrameLayout
            val active = tab == selected
            val tint = if (active) colors.accent else colors.muted
            val icon = cell.getChildAt(0) as Symbol
            icon.tint = tint; icon.invalidate()
            (item.getChildAt(1) as android.widget.TextView).apply {
                setTextColor(tint); paint.isFakeBoldText = active
            }
            val hasBadge = (tab == Tab.Feed && unread) || (tab == Tab.Profile && news)
            cell.getChildAt(1).visibility = if (hasBadge) View.VISIBLE else View.GONE
            val name = item.contentDescription.toString().substringBefore('；')
            item.contentDescription = name + when {
                !hasBadge -> ""
                tab == Tab.Feed -> "；超过 99 条未读"
                else -> "；有更新"
            }
            item.isSelected = active
        }
        bar.requestLayout()
    }

    private fun switchTab(tab: Tab) {
        if (tab == Tab.Post) {
            AlertDialog.Builder(this).setTitle("发布").setMessage("演示模式不会上传内容。")
                .setNegativeButton("取消", null).show()
            return
        }
        val searching = search != null
        if (searching) closeSearch()
        if (selected == tab) { scroll.smoothScrollTo(0, 0); return }
        if (!searching) positions.putInt(selected.key, scroll.scrollY)
        selected = tab
        if (tab == Tab.Feed) unread = false
        if (tab == Tab.Profile) news = false
        refreshTabs()
        renderHeader()
        renderList()
    }

    private fun renderList(query: String = "") {
        list.removeAllViews()
        val results = selected.videos.filter { films[it].run { title.contains(query) || author.contains(query) } }
        if (results.isEmpty()) list.addView(label("没有找到相关视频", 16f, colors.muted).apply {
            setPadding(0, dp(32), 0, dp(32)); gravity = Gravity.CENTER
        })
        for ((order, index) in results.withIndex()) {
            val film = films[index]
            val wide = resources.configuration.screenWidthDp >= 600
            val hero = !wide && (order == 0 || resources.configuration.fontScale >= 1.5f)
            val row = LinearLayout(this).apply {
                orientation = if (hero) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
                foreground = ripple()
                isFocusable = true
                contentDescription = "播放预览，${film.title}，${film.author}，${film.duration}"
                setOnClickListener { startActivity(Intent(context, PlayerActivity::class.java).putExtra("film", index)) }
            }
            val thumb = FrameLayout(this).apply {
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
                background = solid(SKY, if (hero) 16 else 12)
                clipToOutline = true
                addView(Scenery(context, index), FILL, WRAP)
                addView(label(film.duration, 11f, Color.WHITE).apply {
                    setPadding(dp(5), dp(2), dp(5), dp(2)); background = solid(0xB3131322.toInt(), 5)
                }, FrameLayout.LayoutParams(WRAP, WRAP, Gravity.BOTTOM or Gravity.END).apply {
                    bottomMargin = dp(8); marginEnd = dp(8)
                })
                if (hero) addView(Symbol(context, Glyph.PLAY, Color.WHITE).apply {
                    background = solid(0x660D1024, 24)
                }, FrameLayout.LayoutParams(dp(44), dp(44), Gravity.BOTTOM or Gravity.START).apply {
                    marginStart = dp(12); bottomMargin = dp(12)
                })
            }
            row.addView(thumb, if (hero) Row(FILL, WRAP) else Row(if (wide) dp(236) else dp(132), WRAP))
            val info = LinearLayout(this).apply {
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
                orientation = LinearLayout.VERTICAL
                setPadding(if (hero) 0 else dp(12), dp(if (hero) 10 else 2), 0, 0)
                addView(label(film.title, if (hero) 19f else 16f, colors.ink, true), FILL, WRAP)
                addView(label(film.author, 13f, colors.muted), Row(FILL, WRAP).apply { topMargin = dp(6) })
            }
            row.addView(info, if (hero) Row(FILL, WRAP) else Row(0, WRAP, 1f))
            list.addView(row, Row(FILL, WRAP).apply { bottomMargin = dp(if (hero) 24 else 18) })
        }
        val y = if (search == null) positions.getInt(selected.key) else 0
        scroll.post { scroll.scrollTo(0, y) }
    }
}
