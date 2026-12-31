package io.github.abhijithreji.outflow.core.security

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppLockEngineTest {

    @Test
    fun pinFormatValidation_enforces4To6Digits() {
        assertTrue(AppLockEngine.isValidPinFormat("1234"))
        assertTrue(AppLockEngine.isValidPinFormat("009911"))
        assertFalse(AppLockEngine.isValidPinFormat("123"))
        assertFalse(AppLockEngine.isValidPinFormat("1234567"))
        assertFalse(AppLockEngine.isValidPinFormat("12a4"))
        assertFalse(AppLockEngine.isValidPinFormat(""))
    }

    @Test
    fun verifier_roundTripsCorrectPinAndRejectsWrongPin() {
        val verifier = AppLockEngine.createVerifier("482619")
        assertEquals(AppLockEngine.CURRENT_VERIFIER_VERSION, verifier.version)
        assertTrue(verifier.iterations >= AppLockEngine.DEFAULT_ITERATIONS)
        assertTrue(AppLockEngine.verifyPin("482619", verifier))
        assertFalse(AppLockEngine.verifyPin("482618", verifier))
        assertFalse(AppLockEngine.verifyPin("4826", verifier))
    }

    @Test
    fun lockoutSchedule_escalatesAt5_8_10() {
        assertEquals(0L, AppLockEngine.lockoutDurationForFailures(4))
        assertEquals(30_000L, AppLockEngine.lockoutDurationForFailures(5))
        assertEquals(30_000L, AppLockEngine.lockoutDurationForFailures(7))
        assertEquals(120_000L, AppLockEngine.lockoutDurationForFailures(8))
        assertEquals(120_000L, AppLockEngine.lockoutDurationForFailures(9))
        assertEquals(300_000L, AppLockEngine.lockoutDurationForFailures(10))
        assertEquals(300_000L, AppLockEngine.lockoutDurationForFailures(12))
    }

    @Test
    fun evaluateLockout_sameBootRetainsDeadlineAndRebootReappliesOnce() {
        var state = LockoutState()
        repeat(5) {
            state = AppLockEngine.recordFailure(state, nowElapsedMs = 1_000L, currentBootId = "10")
        }
        assertEquals(30_000L, state.lockoutDurationMs)
        assertEquals(31_000L, state.deadlineElapsedMs)

        val sameBoot = AppLockEngine.evaluateLockout(state, nowElapsedMs = 11_000L, currentBootId = "10")
        assertEquals(20_000L, sameBoot.remainingMs)
        assertFalse(sameBoot.needsReapplyPersist)

        val rebooted = AppLockEngine.evaluateLockout(state, nowElapsedMs = 500L, currentBootId = "11")
        assertEquals(30_000L, rebooted.remainingMs)
        assertTrue(rebooted.needsReapplyPersist)
        assertEquals(30_500L, rebooted.updatedState.deadlineElapsedMs)
        assertEquals("11", rebooted.updatedState.bootId)
    }

    @Test
    fun autoLockTimeout_respectsColdLaunchOnlyAndImmediate() {
        assertTrue(AppLockEngine.shouldLockAfterBackground(AutoLockTimeout.IMMEDIATE, 100L, 100L))
        assertFalse(AppLockEngine.shouldLockAfterBackground(AutoLockTimeout.ONE_MINUTE, 100L, 59_000L))
        assertTrue(AppLockEngine.shouldLockAfterBackground(AutoLockTimeout.ONE_MINUTE, 100L, 60_100L))
        assertFalse(AppLockEngine.shouldLockAfterBackground(AutoLockTimeout.COLD_LAUNCH_ONLY, 0L, 999_999_999L))
    }
}
