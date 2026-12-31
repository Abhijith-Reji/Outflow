package io.github.abhijithreji.outflow.core.security

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity

/**
 * Wraps AndroidX BiometricPrompt and KeyguardManager device-credential recovery (PRD §7).
 * - Biometric unlock: BIOMETRIC_STRONG only, with app PIN fallback.
 * - Recovery: API 30+ DEVICE_CREDENTIAL via BiometricPrompt; API 26–29 KeyguardManager intent.
 */
object SystemAuthHelper {

    fun isDeviceScreenLockSet(context: Context): Boolean {
        val km = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager ?: return false
        return km.isDeviceSecure
    }

    fun isStrongBiometricAvailable(context: Context): Boolean {
        val bm = BiometricManager.from(context)
        return bm.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG) ==
            BiometricManager.BIOMETRIC_SUCCESS
    }

    fun promptStrongBiometric(
        activity: FragmentActivity,
        title: String = "Unlock Outflow",
        subtitle: String = "Verify with biometric",
        onSuccess: () -> Unit,
        onFallbackOrCancel: () -> Unit,
    ) {
        val executor = ContextCompat.getMainExecutor(activity)
        val prompt = BiometricPrompt(
            activity,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    onSuccess()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    onFallbackOrCancel()
                }
            },
        )
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)
            .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG)
            .setNegativeButtonText("Use PIN")
            .build()
        prompt.authenticate(info)
    }

    /**
     * Triggers Android device-credential confirmation for Forgot PIN recovery (API 30+).
     */
    fun promptDeviceCredentialApi30(
        activity: FragmentActivity,
        title: String = "Verify device lock",
        subtitle: String = "Confirm your Android PIN, pattern, or password to reset Outflow PIN.",
        onSuccess: () -> Unit,
        onCancelOrFail: () -> Unit,
    ) {
        val executor = ContextCompat.getMainExecutor(activity)
        val prompt = BiometricPrompt(
            activity,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    onSuccess()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    onCancelOrFail()
                }
            },
        )
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)
            .setAllowedAuthenticators(BiometricManager.Authenticators.DEVICE_CREDENTIAL)
            .build()
        prompt.authenticate(info)
    }

    /**
     * Legacy API 26–29 confirmation intent for Forgot PIN recovery.
     */
    @Suppress("DEPRECATION")
    fun createLegacyCredentialIntent(context: Context): Intent? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) return null
        val km = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager ?: return null
        return km.createConfirmDeviceCredentialIntent(
            "Verify device lock",
            "Confirm your Android PIN, pattern, or password to reset Outflow PIN.",
        )
    }
}
