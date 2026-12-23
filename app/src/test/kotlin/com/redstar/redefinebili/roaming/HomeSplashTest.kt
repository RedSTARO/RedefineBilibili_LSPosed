package com.redstar.redefinebili.roaming

import org.junit.Assert.*
import org.junit.Test

class HomeSplashTest {
    @Test fun bothSelectorsReceiveAnEmptyStrategyCopyWithoutClearingCachedCandidates() {
        val strategies = arrayListOf(Any(), Any())
        val kmp = listOf(Any(), strategies, Any(), "", true)
        for (args in listOf(kmp, kmp + Any())) {
            val result = requireNotNull(emptySplashStrategies(args))
            assertEquals(args.size, result.size)
            for (i in args.indices) if (i != 1) assertSame(args[i], result[i])
            assertTrue((result[1] as List<*>).isEmpty())
            assertSame(strategies, args[1])
            assertEquals(2, strategies.size)
            assertNull(emptySplashStrategies(result.toList()))
        }
        assertNull(emptySplashStrategies(listOf(Any(), null)))
        assertNull(emptySplashStrategies(listOf(Any(), "unknown")))
    }

    @Test fun birthdayDefaultSelectedCustomAndOtherSourcesAreNotPromotionalMaterial() {
        assertFalse(hideEventSplash(0))
        assertTrue(hideEventSplash(1))
        assertTrue(hideEventSplash(2))
        assertFalse(hideEventSplash(3))
        assertTrue(hideBrandSplash("brand", false, false, false))
        assertFalse(hideBrandSplash("brand", true, false, false))
        assertFalse(hideBrandSplash("brand", false, true, false))
        assertFalse(hideBrandSplash("brand", false, false, true))
        for (source in listOf("vip", "dlc", null)) assertFalse(hideBrandSplash(source, false, false, false))
    }
}
