package com.redstar.redefinebili

import android.app.Activity
import com.bilibili.ship.theseus.detail.UnitedBizDetailsActivity
import com.bilibili.video.story.StoryTransparentActivity
import com.bilibili.video.story.StoryVideoActivity
import com.bilibili.video.story.StoryVideoActivityLegacy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import tv.danmaku.bili.MainActivityV2

class HostProfileTest {
    @Test fun rejectOtherPackagesAndBackgroundProcesses() {
        assertTrue(inScope(BILI, BILI, true))
        assertTrue(inScope(INTEGRATED_BILI, INTEGRATED_BILI, true))
        assertFalse(inScope(BILI, "$BILI:push", true))
        assertFalse(inScope(INTEGRATED_BILI, "$INTEGRATED_BILI:web", true))
        assertFalse(inScope(BILI, null, true))
        assertFalse(inScope(BILI, "", true))
        assertFalse(inScope(BILI, BILI, false))
        assertFalse(inScope(BILI, INTEGRATED_BILI, true))
        assertFalse(inScope("tv.danmaku.bilibilihd", "tv.danmaku.bilibilihd", true))
        assertFalse(inScope("com.redstar.bili.uitest", "com.redstar.bili.uitest", true))
    }

    @Test fun missingPlayersDoNotBlockTheLauncherButMissingLauncherIsRejected() {
        fun loader(hide: String) = object : ClassLoader(javaClass.classLoader) {
            override fun loadClass(name: String): Class<*> {
                if (name == hide) throw ClassNotFoundException(name)
                return super.loadClass(name)
            }
        }
        assertTrue(isBiliHost(loader(DETAILS)))
        assertTrue(isBiliHost(loader(STORY)))
        assertFalse(isBiliHost(loader(MAIN)))
    }

    @Test fun pagesMatchActivityClassesNotVersionNumbers() {
        assertTrue(supportsPage(MainActivityV2::class.java))
        assertTrue(supportsPage(UnitedBizDetailsActivity::class.java))
        assertTrue(supportsPage(StoryVideoActivity::class.java))
        assertTrue(supportsPage(StoryTransparentActivity::class.java))
        assertFalse(supportsPage(Activity::class.java))
        assertFalse(supportsPage(StoryVideoActivityLegacy::class.java))
    }

    @Test fun parentMayAlreadyHaveConsumedTheBottomInset() {
        assertEquals(48, remainingInset(48, 960, 960))
        assertEquals(24, remainingInset(48, 960, 936))
        assertEquals(0, remainingInset(48, 960, 896))
        assertEquals(48, remainingInset(48, 960, 1000))
    }
}
