package com.redstar.redefinebili

import android.app.Activity
import android.app.AlertDialog
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.Switch
import android.widget.TextView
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
}
