package io.github.abhijithreji.outflow

import io.github.abhijithreji.outflow.core.designsystem.currentSecureFlagPolicy
import androidx.compose.ui.window.SecureFlagPolicy
import org.junit.Assert.assertEquals
import org.junit.Test

class SkeletonSmokeTest {
    @Test
    fun secureFlagPolicyMatchesPreference() {
        assertEquals(SecureFlagPolicy.SecureOn, currentSecureFlagPolicy(blockingEnabled = true))
        assertEquals(SecureFlagPolicy.SecureOff, currentSecureFlagPolicy(blockingEnabled = false))
    }
}
