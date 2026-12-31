package io.github.abhijithreji.outflow.core.security

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

enum class AutoLockTimeout(val key: String, val label: String, val durationMs: Long?) {
    IMMEDIATE("IMMEDIATE", "Immediately", 0L),
    THIRTY_SECONDS("THIRTY_SECONDS", "30 seconds", 30_000L),
    ONE_MINUTE("ONE_MINUTE", "1 minute", 60_000L),
    FIVE_MINUTES("FIVE_MINUTES", "5 minutes", 300_000L),
    COLD_LAUNCH_ONLY("COLD_LAUNCH_ONLY", "Cold launch only", null);

    companion object {
        fun fromKey(key: String?): AutoLockTimeout =
            entries.firstOrNull { it.key == key } ?: ONE_MINUTE
    }
}

data class PinVerifier(
    val version: Int,
    val iterations: Int,
    val saltBase64: String,
    val hashBase64: String,
)

data class LockoutState(
    val failedAttempts: Int = 0,
    val lockoutDurationMs: Long = 0L,
    val deadlineElapsedMs: Long = 0L,
    val bootId: String? = null,
)

data class LockoutEvaluation(
    val remainingMs: Long,
    val needsReapplyPersist: Boolean = false,
    val updatedState: LockoutState,
)

/**
 * Pure JVM security logic for App Lock PIN hashing, verification, lockout cooldown,
 * and background auto-lock timeout evaluation (PRD §7).
 */
object AppLockEngine {
    const val CURRENT_VERIFIER_VERSION = 1
    const val DEFAULT_ITERATIONS = 120_000
    const val SALT_BYTES = 16
    const val KEY_BITS = 256
    private const val KDF_ALGORITHM = "PBKDF2WithHmacSHA256"

    private val secureRandom = SecureRandom()

    fun isValidPinFormat(pin: String): Boolean =
        pin.length in 4..6 && pin.all { it in '0'..'9' }

    fun createVerifier(
        pin: String,
        iterations: Int = DEFAULT_ITERATIONS,
        salt: ByteArray = ByteArray(SALT_BYTES).also { secureRandom.nextBytes(it) },
    ): PinVerifier {
        require(isValidPinFormat(pin)) { "PIN must be 4 to 6 digits." }
        require(iterations >= DEFAULT_ITERATIONS) { "PIN iteration count too low." }
        require(salt.size == SALT_BYTES) { "Salt must be $SALT_BYTES bytes." }
        val chars = pin.toCharArray()
        val derived = derive(chars, salt, iterations)
        chars.fill('\u0000')
        return try {
            PinVerifier(
                version = CURRENT_VERIFIER_VERSION,
                iterations = iterations,
                saltBase64 = Base64.getEncoder().encodeToString(salt),
                hashBase64 = Base64.getEncoder().encodeToString(derived),
            )
        } finally {
            derived.fill(0)
        }
    }

    fun verifyPin(pin: String, verifier: PinVerifier): Boolean {
        if (!isValidPinFormat(pin)) return false
        if (verifier.version != CURRENT_VERIFIER_VERSION || verifier.iterations < 1) return false
        val salt = runCatching { Base64.getDecoder().decode(verifier.saltBase64) }.getOrNull() ?: return false
        val expected = runCatching { Base64.getDecoder().decode(verifier.hashBase64) }.getOrNull() ?: return false
        if (salt.size != SALT_BYTES || expected.size != KEY_BITS / 8) return false
        val chars = pin.toCharArray()
        val actual = derive(chars, salt, verifier.iterations)
        chars.fill('\u0000')
        return try {
            MessageDigest.isEqual(expected, actual)
        } finally {
            actual.fill(0)
        }
    }

    private fun derive(pinChars: CharArray, salt: ByteArray, iterations: Int): ByteArray {
        val spec = PBEKeySpec(pinChars, salt, iterations, KEY_BITS)
        return try {
            SecretKeyFactory.getInstance(KDF_ALGORITHM).generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    /**
     * PRD §7 lockout schedule:
     * - After 5 failures: 30 s
     * - After 8 failures: 2 min
     * - After 10+ failures: 5 min per failed attempt
     */
    fun lockoutDurationForFailures(failedAttempts: Int): Long = when {
        failedAttempts >= 10 -> 300_000L
        failedAttempts >= 8 -> 120_000L
        failedAttempts >= 5 -> 30_000L
        else -> 0L
    }

    fun recordFailure(
        previous: LockoutState,
        nowElapsedMs: Long,
        currentBootId: String,
    ): LockoutState {
        val nextCount = previous.failedAttempts + 1
        val duration = lockoutDurationForFailures(nextCount)
        return if (duration > 0L) {
            LockoutState(
                failedAttempts = nextCount,
                lockoutDurationMs = duration,
                deadlineElapsedMs = nowElapsedMs + duration,
                bootId = currentBootId,
            )
        } else {
            LockoutState(failedAttempts = nextCount)
        }
    }

    /**
     * Evaluates remaining cooldown. On the same boot, retains the exact elapsed-realtime deadline.
     * On a different boot with an active cooldown, reapplies the duration once and flags persistence.
     */
    fun evaluateLockout(
        state: LockoutState,
        nowElapsedMs: Long,
        currentBootId: String,
    ): LockoutEvaluation {
        if (state.lockoutDurationMs <= 0L || state.deadlineElapsedMs <= 0L) {
            return LockoutEvaluation(remainingMs = 0L, updatedState = state)
        }
        return if (state.bootId != null && state.bootId != currentBootId) {
            val newState = state.copy(
                deadlineElapsedMs = nowElapsedMs + state.lockoutDurationMs,
                bootId = currentBootId,
            )
            LockoutEvaluation(
                remainingMs = state.lockoutDurationMs,
                needsReapplyPersist = true,
                updatedState = newState,
            )
        } else {
            val remaining = (state.deadlineElapsedMs - nowElapsedMs).coerceAtLeast(0L)
            LockoutEvaluation(remainingMs = remaining, updatedState = state)
        }
    }

    fun shouldLockAfterBackground(
        timeout: AutoLockTimeout,
        backgroundedElapsedMs: Long?,
        nowElapsedMs: Long,
    ): Boolean {
        val limit = timeout.durationMs ?: return false
        val bgAt = backgroundedElapsedMs ?: return false
        return (nowElapsedMs - bgAt) >= limit
    }
}
