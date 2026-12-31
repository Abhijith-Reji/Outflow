package io.github.abhijithreji.outflow.feature.lock

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.abhijithreji.outflow.core.security.AppLockEngine
import io.github.abhijithreji.outflow.core.security.AppLockStore
import io.github.abhijithreji.outflow.core.security.AutoLockTimeout
import io.github.abhijithreji.outflow.core.security.LockoutState
import io.github.abhijithreji.outflow.core.security.PinVerifier
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

data class AppLockUiState(
    val initialized: Boolean = false,
    val isEnabled: Boolean = false,
    val biometricEnabled: Boolean = false,
    val pinLength: Int = 0,
    val isLocked: Boolean = false,
    val isResettingPin: Boolean = false,
    val failedAttempts: Int = 0,
    val lockoutRemainingSec: Int = 0,
    val isBusy: Boolean = false,
    val errorMessage: String? = null,
    val errorTick: Int = 0,
)

@HiltViewModel
class AppLockViewModel @Inject constructor(
    private val store: AppLockStore,
) : ViewModel() {

    private val _uiState = MutableStateFlow(AppLockUiState())
    val uiState: StateFlow<AppLockUiState> = _uiState.asStateFlow()

    private var cachedVerifier: PinVerifier? = null
    private var cachedLockout: LockoutState = LockoutState()
    private var backgroundedAtElapsedMs: Long? = null
    private var countdownJob: Job? = null

    init {
        viewModelScope.launch {
            val snap = store.getSnapshot()
            cachedVerifier = snap.verifier
            val eval = AppLockEngine.evaluateLockout(
                state = snap.lockoutState,
                nowElapsedMs = store.elapsedRealtimeMs(),
                currentBootId = store.currentBootId(),
            )
            cachedLockout = eval.updatedState
            if (eval.needsReapplyPersist) {
                store.persistLockout(eval.updatedState)
            }
            _uiState.value = AppLockUiState(
                initialized = true,
                isEnabled = snap.isEnabled,
                biometricEnabled = snap.biometricEnabled,
                pinLength = snap.pinLength,
                isLocked = snap.isEnabled,
                failedAttempts = eval.updatedState.failedAttempts,
                lockoutRemainingSec = ((eval.remainingMs + 999L) / 1000L).toInt(),
            )
            if (eval.remainingMs > 0L) startCountdown()
        }
    }

    fun onAppBackgrounded() {
        if (_uiState.value.isEnabled) {
            backgroundedAtElapsedMs = store.elapsedRealtimeMs()
        }
    }

    fun onAppResumed(timeout: AutoLockTimeout) {
        val state = _uiState.value
        if (!state.initialized || !state.isEnabled) return
        val shouldLock = AppLockEngine.shouldLockAfterBackground(
            timeout = timeout,
            backgroundedElapsedMs = backgroundedAtElapsedMs,
            nowElapsedMs = store.elapsedRealtimeMs(),
        )
        backgroundedAtElapsedMs = null
        if (shouldLock && !state.isLocked) {
            _uiState.update { it.copy(isLocked = true, errorMessage = null, isResettingPin = false) }
            refreshLockout()
        }
    }

    private fun refreshLockout() {
        val eval = AppLockEngine.evaluateLockout(
            state = cachedLockout,
            nowElapsedMs = store.elapsedRealtimeMs(),
            currentBootId = store.currentBootId(),
        )
        cachedLockout = eval.updatedState
        if (eval.needsReapplyPersist) {
            viewModelScope.launch { store.persistLockout(eval.updatedState) }
        }
        val sec = ((eval.remainingMs + 999L) / 1000L).toInt()
        _uiState.update { it.copy(lockoutRemainingSec = sec, failedAttempts = eval.updatedState.failedAttempts) }
        if (sec > 0) startCountdown()
    }

    private fun startCountdown() {
        countdownJob?.cancel()
        countdownJob = viewModelScope.launch {
            while (true) {
                val eval = AppLockEngine.evaluateLockout(
                    state = cachedLockout,
                    nowElapsedMs = store.elapsedRealtimeMs(),
                    currentBootId = store.currentBootId(),
                )
                val sec = ((eval.remainingMs + 999L) / 1000L).toInt()
                _uiState.update { it.copy(lockoutRemainingSec = sec) }
                if (sec <= 0) break
                delay(500L)
            }
        }
    }

    fun verifyAndUnlock(pin: String) {
        val state = _uiState.value
        if (state.isBusy || state.lockoutRemainingSec > 0) return
        val verifier = cachedVerifier ?: return
        _uiState.update { it.copy(isBusy = true, errorMessage = null) }
        viewModelScope.launch {
            val ok = withContext(Dispatchers.Default) {
                AppLockEngine.verifyPin(pin, verifier)
            }
            if (ok) {
                store.clearLockout()
                val upgradedLength = if (_uiState.value.pinLength == 0) {
                    store.saveLegacyPinLength(pin.length)
                    pin.length
                } else _uiState.value.pinLength
                cachedLockout = LockoutState()
                countdownJob?.cancel()
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        isLocked = false,
                        isResettingPin = false,
                        pinLength = upgradedLength,
                        failedAttempts = 0,
                        lockoutRemainingSec = 0,
                        errorMessage = null,
                    )
                }
            } else {
                val updated = AppLockEngine.recordFailure(
                    previous = cachedLockout,
                    nowElapsedMs = store.elapsedRealtimeMs(),
                    currentBootId = store.currentBootId(),
                )
                // Persist failure before allowing another attempt (PRD §7).
                store.persistLockout(updated)
                cachedLockout = updated
                val sec = if (updated.lockoutDurationMs > 0L) {
                    ((updated.lockoutDurationMs + 999L) / 1000L).toInt()
                } else 0
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        failedAttempts = updated.failedAttempts,
                        lockoutRemainingSec = sec,
                        errorMessage = if (sec > 0) "Too many attempts. Try again in ${sec}s." else "Incorrect PIN.",
                        errorTick = it.errorTick + 1,
                    )
                }
                if (sec > 0) startCountdown()
            }
        }
    }

    fun onBiometricUnlockSuccess() {
        viewModelScope.launch {
            store.clearLockout()
            cachedLockout = LockoutState()
            countdownJob?.cancel()
            _uiState.update {
                it.copy(
                    isLocked = false,
                    isResettingPin = false,
                    failedAttempts = 0,
                    lockoutRemainingSec = 0,
                    errorMessage = null,
                )
            }
        }
    }

    fun clearError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    fun setError(message: String) {
        _uiState.update { it.copy(errorMessage = message) }
    }

    fun beginResetAfterDeviceCredential() {
        viewModelScope.launch {
            store.clearLockout()
            cachedLockout = LockoutState()
            countdownJob?.cancel()
            _uiState.update {
                it.copy(
                    isResettingPin = true,
                    failedAttempts = 0,
                    lockoutRemainingSec = 0,
                    errorMessage = null,
                )
            }
        }
    }

    fun cancelReset() {
        _uiState.update { it.copy(isResettingPin = false, errorMessage = null) }
    }

    suspend fun saveNewPin(pin: String, biometricEnabled: Boolean): Boolean {
        if (!AppLockEngine.isValidPinFormat(pin)) return false
        _uiState.update { it.copy(isBusy = true, errorMessage = null) }
        val verifier = withContext(Dispatchers.Default) {
            AppLockEngine.createVerifier(pin)
        }
        store.savePin(verifier, biometricEnabled, pin.length)
        cachedVerifier = verifier
        cachedLockout = LockoutState()
        countdownJob?.cancel()
        _uiState.update {
            it.copy(
                isEnabled = true,
                biometricEnabled = biometricEnabled,
                pinLength = pin.length,
                isLocked = false,
                isResettingPin = false,
                failedAttempts = 0,
                lockoutRemainingSec = 0,
                isBusy = false,
                errorMessage = null,
            )
        }
        return true
    }

    suspend fun verifyCurrentPinForSettings(pin: String): Boolean {
        val verifier = cachedVerifier ?: return false
        val eval = AppLockEngine.evaluateLockout(
            state = cachedLockout,
            nowElapsedMs = store.elapsedRealtimeMs(),
            currentBootId = store.currentBootId(),
        )
        if (eval.remainingMs > 0L) return false
        val ok = withContext(Dispatchers.Default) { AppLockEngine.verifyPin(pin, verifier) }
        if (ok) {
            store.clearLockout()
            cachedLockout = LockoutState()
            _uiState.update { it.copy(failedAttempts = 0, lockoutRemainingSec = 0) }
        } else {
            val updated = AppLockEngine.recordFailure(
                previous = cachedLockout,
                nowElapsedMs = store.elapsedRealtimeMs(),
                currentBootId = store.currentBootId(),
            )
            store.persistLockout(updated)
            cachedLockout = updated
            val sec = if (updated.lockoutDurationMs > 0L) {
                ((updated.lockoutDurationMs + 999L) / 1000L).toInt()
            } else 0
            _uiState.update { it.copy(failedAttempts = updated.failedAttempts, lockoutRemainingSec = sec) }
            if (sec > 0) startCountdown()
        }
        return ok
    }

    fun setBiometricEnabled(enabled: Boolean) {
        viewModelScope.launch {
            store.setBiometricEnabled(enabled)
            _uiState.update { it.copy(biometricEnabled = enabled) }
        }
    }

    fun disableLock() {
        viewModelScope.launch {
            store.disableAndClearPin()
            cachedVerifier = null
            cachedLockout = LockoutState()
            countdownJob?.cancel()
            _uiState.update {
                it.copy(
                    isEnabled = false,
                    biometricEnabled = false,
                    pinLength = 0,
                    isLocked = false,
                    isResettingPin = false,
                    failedAttempts = 0,
                    lockoutRemainingSec = 0,
                    errorMessage = null,
                )
            }
        }
    }
}
