package com.redstar.redefinebili.roaming

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Test

class HostMatchTest {
    @Test fun fallBackOnMissingOrReusedSymbolsAndStopAtFirstCompleteMatch() {
        val expected = String::class.java.getDeclaredMethod("length")
        val found = matchHost(
            { throw NoClassDefFoundError("optional dependency") },
            { String::class.java.getDeclaredMethod("missing") },
            { expected.also { require(it.returnType == String::class.java) } },
            { expected },
            { error("already matched") },
        )
        assertSame(expected, found)
    }

    @Test fun outerSectionSeesFinalMismatchAndUnrelatedFailuresAreNeverRetried() {
        val mismatch = NoSuchFieldException("property")
        assertSame(mismatch, assertThrows(NoSuchFieldException::class.java) {
            matchHost<String>({ throw ClassCastException() }, { throw mismatch })
        })
        var attempts = 0
        assertThrows(IllegalStateException::class.java) {
            matchHost({ attempts++; error("unexpected failure") }, { attempts++; "unrelated" })
        }
        assertEquals(1, attempts)
    }
}
