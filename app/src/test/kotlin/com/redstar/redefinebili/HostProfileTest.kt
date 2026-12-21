package com.redstar.redefinebili

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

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

    @Test fun integratedBuildDoesNotExpandTheOfficialWhitelist() {
        assertTrue(supportsHostBuild(INTEGRATED_BILI, BUILD_924))
        assertTrue(supportsHostBuild(BILI, BUILD_924))
        assertTrue(supportsHostBuild(BILI, 9_200_300))
        assertFalse(supportsHostBuild(INTEGRATED_BILI, 9_200_300))
        assertFalse(supportsHostBuild(INTEGRATED_BILI, BUILD_924 + 1))
        assertFalse(supportsHostBuild("com.redstar.bili.uitest", BUILD_924))
    }

    @Test fun official924IsAnExactBuildNotAVersionRange() {
        assertTrue(supportsPage(BILI, 9_240_300, MAIN))
        assertTrue(supportsPage(BILI, 9_240_300, DETAILS))
        assertFalse(supportsPage(BILI, 9_240_300, "com.bilibili.video.story.StoryVideoActivity"))
        assertFalse(supportsPage(BILI, 9_240_299, MAIN))
        assertFalse(supportsPage(BILI, 9_240_301, DETAILS))
    }

    @Test fun versionAndActivitiesAreExplicit() {
        assertTrue(supportsPage(BILI, 9_200_300, MAIN))
        assertTrue(supportsPage(BILI, 9_200_300, DETAILS))
        assertTrue(supportsPage(INTEGRATED_BILI, BUILD_924, MAIN))
        assertTrue(supportsPage(INTEGRATED_BILI, BUILD_924, DETAILS))
        assertFalse(supportsPage(INTEGRATED_BILI, 9_200_300, MAIN))
        assertFalse(supportsPage(BILI, 9_200_300, "com.bilibili.video.story.StoryVideoActivity"))
        assertFalse(supportsPage(BILI, 9_200_301, DETAILS))
    }

    @Test fun parentMayAlreadyHaveConsumedTheBottomInset() {
        assertEquals(48, remainingInset(48, 960, 960))
        assertEquals(24, remainingInset(48, 960, 936))
        assertEquals(0, remainingInset(48, 960, 896))
        assertEquals(48, remainingInset(48, 960, 1000))
    }
}
