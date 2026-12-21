package com.redstar.redefinebili.navigation

import android.content.Intent
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import androidx.test.platform.app.InstrumentationRegistry
import com.redstar.redefinebili.demo.DemoActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The floating row follows a landing finger on wide windows; narrow windows keep it still. */
class DockFollowTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext

    private fun ui(block: () -> Unit) {
        var error: Throwable? = null
        instrumentation.runOnMainSync { error = runCatching(block).exceptionOrNull() }
        error?.let { throw it }
        instrumentation.waitForIdleSync()
    }

    private fun shell(command: String) {
        val automation = instrumentation.uiAutomation ?: return
        val shell = automation.executeShellCommand(command)
        runCatching { shell.close() }
    }

    private fun item(page: DemoActivity, title: String): View {
        lateinit var found: View
        fun walk(view: View) {
            if (view.contentDescription?.startsWith("$title，第 ") == true) found = view
            if (view is android.view.ViewGroup) for (i in 0 until view.childCount) walk(view.getChildAt(i))
        }
        ui { walk(page.window.decorView) }
        return found
    }

    /** A tap that never navigates: the page header title is not clickable. */
    private fun tap(page: DemoActivity, x: Float, y: Float) {
        ui {
            val now = SystemClock.uptimeMillis()
            page.dispatchTouchEvent(MotionEvent.obtain(now, now, MotionEvent.ACTION_DOWN, x, y, 0))
            page.dispatchTouchEvent(MotionEvent.obtain(now, now, MotionEvent.ACTION_UP, x, y, 0))
        }
        // Let a slide finish, then settle any layout it triggered.
        Thread.sleep(500)
        instrumentation.waitForIdleSync()
    }

    @Test fun landingFingersMoveOnlyWideRows() {
        val page = instrumentation.startActivitySync(
            Intent(context, DemoActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        ) as DemoActivity
        try {
            val decor = page.window.decorView
            val density = context.resources.displayMetrics.density
            instrumentation.waitForIdleSync()
            Thread.sleep(400)
            shell("input keyevent 224")
            shell("input swipe ${decor.width / 2} ${decor.height * 8 / 10} ${decor.width / 2} ${decor.height * 3 / 10} 150")
            Thread.sleep(600)
            instrumentation.waitForIdleSync()
            val wide = useWideLayout(decor.width, decor.height, density)
            val home = item(page, "首页")
            val start = home.x
            val headerY = decor.height * 4 / 100f
            tap(page, decor.width * 0.25f, headerY)
            val afterLeft = home.x
            tap(page, decor.width * 0.75f, headerY)
            val afterRight = home.x
            if (wide && decor.hasWindowFocus()) {
                assertTrue(afterLeft < start)
                assertTrue(afterRight > afterLeft)
            } else {
                assertEquals(start, afterLeft, 0f)
                assertEquals(afterLeft, afterRight, 0f)
            }
            // Tapping the row itself switches tabs but never changes the side.
            val beforeDock = home.x
            tap(page, home.x + home.width / 2f, home.y + home.height / 2f)
            assertEquals(beforeDock, home.x, 0f)
        } finally {
            ui { page.finish() }
        }
    }
}