package com.redstar.redefinebili

import android.app.Activity
import android.app.AlertDialog
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.Switch
import android.widget.TextView
import com.redstar.redefinebili.roaming.Enhancement
import com.redstar.redefinebili.roaming.Enhancement.*
import com.redstar.redefinebili.roaming.Group
import com.redstar.redefinebili.roaming.MAX_RULE_TEXT
import com.redstar.redefinebili.roaming.RoamingOptions
import com.redstar.redefinebili.roaming.keywordSet
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlertDialog

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PreferencesTest {
    private val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
    private val prefs = activity.preferences()

    private fun open(build: Long? = BUILD_924): AlertDialog {
        showSettings(activity, build)
        return ShadowAlertDialog.getLatestAlertDialog()
    }

    private fun View.views(): Sequence<View> = sequence {
        yield(this@views)
        if (this@views is ViewGroup) for (i in 0 until childCount) yieldAll(getChildAt(i).views())
    }

    private fun AlertDialog.controls() = window!!.decorView.views().filterIsInstance<TextView>()
    private fun AlertDialog.item(text: String) = controls().first { it.text.toString().startsWith(text) }
    private fun AlertDialog.click(text: String) {
        item(text).performClick()
        shadowOf(Looper.getMainLooper()).idle()
    }

    @Test fun oldPreferencesPreservedAndIndependentSwitchesRoundTrip() {
        prefs.edit().putBoolean("dock", false).putBoolean("player", true).apply()
        assertEquals(Options(floating = false), Options.read(prefs))
        for (bits in 0 until 32) {
            val options = Options(floating = bits and 1 != 0, immersive = bits and 2 != 0,
                clearFullscreenShade = bits and 4 != 0,
                roaming = RoamingOptions(bits and 8 != 0, setOf(FEED_KEYWORDS, DEFAULT_PLAYBACK_SPEED),
                    setOf("C++", "(literal)"), setOf("作者"), 150),
                videoOnRight = bits and 16 != 0)
            options.save(prefs)
            val loaded = Options.read(prefs)
            assertEquals(options, loaded)
            assertEquals(options.roaming.active, loaded.roaming.enabled(FEED_KEYWORDS))
            assertFalse(loaded.roaming.enabled(PURIFY_SHARE))
        }
    }

    @Test fun landscapeSplitSideIsIndependentAndOnlyChangesOnApplyOrReset() {
        val label = "横屏分栏：左详情，右视频"
        val edit = open()
        edit.click("播放器状态栏沉浸")
        val side = edit.item(label) as Switch
        assertTrue(side.isEnabled)
        assertFalse(side.isChecked)
        edit.click(label)
        assertEquals(Options(), Options.read(prefs))
        edit.click("应用")
        val saved = Options(immersive = false, videoOnRight = true)
        assertEquals(saved, Options.read(prefs))

        val preview = open(null)
        assertTrue((preview.item(label) as Switch).isChecked)
        preview.click(label)
        preview.click("取消")
        assertEquals(saved, Options.read(prefs))

        val legacy = open(9_200_300L)
        assertNull(legacy.controls().firstOrNull { it.text.toString() == label })
        legacy.click("应用")
        assertEquals(saved, Options.read(prefs))
        open().click("恢复默认")
        assertEquals(Options(), Options.read(prefs))
    }

    @Test fun eachGroupShowsAllOfItsOwnSwitchesAndPersistsOnlyOnApply() {
        val dialog = open()
        dialog.click("启用漫游增强")
        for (group in Group.entries) {
            dialog.click(group.title)
            val edit = ShadowAlertDialog.getLatestAlertDialog()
            val expected = Enhancement.entries.filter { it.group == group }.map { it.title }
            assertEquals(expected, edit.controls().filterIsInstance<Switch>().map { it.text.toString() }.toList())
            expected.forEach { edit.click(it) }
            edit.click("确定")
            assertEquals(Options(), Options.read(prefs))
        }
        dialog.click("应用")
        assertEquals(Enhancement.entries.toSet(), Options.read(prefs).roaming.selected)
        assertEquals(Enhancement.entries.size, Enhancement.entries.map { it.key }.toSet().size)
    }

    @Test fun groupConfirmAndResetAreDraftsUntilTheOuterDialogIsApplied() {
        val edit = open()
        assertFalse((edit.item("启用漫游增强") as Switch).isChecked)
        assertTrue((edit.item("去除全屏顶部渐变") as Switch).isChecked)
        edit.click("启用漫游增强")
        edit.click(Group.FEED.title)
        val feed = ShadowAlertDialog.getLatestAlertDialog()
        feed.click(FEED_KEYWORDS.title)
        val rules = feed.controls().filterIsInstance<EditText>().toList()
        assertEquals(2, rules.size)
        rules[0].setText("  (星) \n\nA\n (星)")
        rules[1].setText("UP")
        feed.click("确定")
        assertEquals(Options(), Options.read(prefs))
        edit.click(Group.PLAYBACK.title)
        val player = ShadowAlertDialog.getLatestAlertDialog()
        player.click(DEFAULT_PLAYBACK_SPEED.title)
        player.click("1.5×")
        player.click("确定")
        edit.click("应用")
        val expected = RoamingOptions(true, setOf(FEED_KEYWORDS, DEFAULT_PLAYBACK_SPEED), setOf("(星)", "A"), setOf("UP"), 150)
        assertEquals(expected, Options.read(prefs).roaming)

        val cancel = open()
        cancel.click(Group.FEED.title)
        ShadowAlertDialog.getLatestAlertDialog().click("重置本组")
        cancel.click("取消")
        assertEquals(expected, Options.read(prefs).roaming)

        val reset = open()
        reset.click(Group.PLAYBACK.title)
        ShadowAlertDialog.getLatestAlertDialog().click("重置本组")
        reset.click("应用")
        assertEquals(expected.copy(selected = setOf(FEED_KEYWORDS), speed = 125), Options.read(prefs).roaming)
        open().click("恢复默认")
        assertEquals(Options(), Options.read(prefs))
    }

    @Test fun cancelGroupAndDisableMasterDoNotLoseSelections() {
        val saved = RoamingOptions(true, setOf(BLOCK_ACTIVITY_LABEL, PURIFY_SHARE))
        Options(roaming = saved).save(prefs)
        val dialog = open()
        dialog.click(Group.DETAIL.title)
        val group = ShadowAlertDialog.getLatestAlertDialog()
        group.click(BLOCK_ACTIVITY_LABEL.title)
        group.click("取消")
        dialog.click("启用漫游增强")
        dialog.click("应用")
        assertEquals(saved.copy(active = false), Options.read(prefs).roaming)
    }

    @Test fun unknownKeysAndOutOfRangeValuesAreNotActivated() {
        prefs.edit().putBoolean("roaming", true).putStringSet("roaming_options", setOf("unknown", "purify_share"))
            .putInt("speed_percent", 175).apply()
        assertEquals(RoamingOptions(true, setOf(PURIFY_SHARE)), RoamingOptions.read(prefs))
        assertEquals(MAX_RULE_TEXT, keywordSet("A".repeat(MAX_RULE_TEXT + 100)).single().length)
        val legacy = open(9_200_300L)
        assertNull(legacy.controls().firstOrNull { it.text.toString().contains("漫游") })
        assertNull(legacy.controls().firstOrNull { it.text.toString().contains("渐变") })
        legacy.click("应用")
        assertTrue(Options.read(prefs).roaming.enabled(PURIFY_SHARE))
    }
}
