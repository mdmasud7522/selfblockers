package com.selfblock.guardian

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.Toast
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import java.security.MessageDigest

/**
 * App Open Lock prompt (1.6): PIN OR fingerprint -- EITHER ONE unlocks.
 * No auto-shown biometric prompt covering the PIN field, no second
 * prompt after a PIN unlock: PIN success cancels biometrics, and
 * fingerprint success finishes without asking for the PIN.
 */
class AppOpenLockPromptActivity : FragmentActivity() {

    private var biometricPrompt: BiometricPrompt? = null
    private var succeeded = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_app_open_lock_prompt)

        val prefs = getSharedPreferences(AppOpenLock.PREFS, MODE_PRIVATE)
        val storedPinHash = prefs.getString(AppOpenLock.KEY_PIN_HASH, null)
        val fingerprintEnabled = prefs.getBoolean(AppOpenLock.KEY_FINGERPRINT_ENABLED, false)

        val pinInput = findViewById<EditText>(R.id.openLockPromptPinInput)
        val unlockButton = findViewById<Button>(R.id.openLockPromptUnlockButton)
        val fingerprintButton = findViewById<Button>(R.id.openLockPromptFingerprintButton)

        if (storedPinHash == null) {
            pinInput.visibility = View.GONE
            unlockButton.visibility = View.GONE
        } else {
            unlockButton.setOnClickListener {
                if (succeeded) return@setOnClickListener
                val entered = pinInput.text.toString()
                if (hash(entered) == storedPinHash) {
                    biometricPrompt?.cancelAuthentication()
                    succeed()
                } else {
                    Toast.makeText(this, "Wrong PIN", Toast.LENGTH_SHORT).show()
                    pinInput.text.clear()
                }
            }
        }

        val canUseBiometric = fingerprintEnabled && BiometricManager.from(this)
            .canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK) ==
            BiometricManager.BIOMETRIC_SUCCESS

        if (canUseBiometric) {
            fingerprintButton.visibility = View.VISIBLE
            fingerprintButton.setOnClickListener { showBiometricPrompt() }
            // Fingerprint-only setup (no PIN): nothing else to show, so
            // offer the fingerprint straight away. With a PIN set, the
            // user picks either one -- no auto prompt over the PIN field.
            if (storedPinHash == null) showBiometricPrompt()
        } else {
            fingerprintButton.visibility = View.GONE
            if (storedPinHash == null) {
                // Fingerprint-only was set but biometrics are unavailable:
                // do not lock the user out of their own app forever.
                Toast.makeText(this, "Fingerprint unavailable — opening without it this time.", Toast.LENGTH_LONG).show()
                succeed()
            }
        }
    }

    override fun onDestroy() {
        biometricPrompt?.cancelAuthentication()
        super.onDestroy()
    }

    private fun showBiometricPrompt() {
        if (succeeded || isFinishing) return
        val prompt = BiometricPrompt(
            this,
            ContextCompat.getMainExecutor(this),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    succeed()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    // Cancelled / "Use PIN instead": stay on PIN field.
                }
            }
        )
        biometricPrompt = prompt
        prompt.authenticate(
            BiometricPrompt.PromptInfo.Builder()
                .setTitle("Unlock Self Controller")
                .setSubtitle("Use your fingerprint, or cancel to type the PIN")
                .setNegativeButtonText("Use PIN instead")
                .build()
        )
    }

    private fun succeed() {
        if (succeeded) return
        succeeded = true
        biometricPrompt?.cancelAuthentication()
        AppOpenLock.markVerified()
        LockSessionService.start(this)
        setResult(Activity.RESULT_OK)
        finish()
    }

    override fun onBackPressed() {
        if (isFinishing) return
        biometricPrompt?.cancelAuthentication()
        setResult(Activity.RESULT_CANCELED)
        val homeIntent = Intent(Intent.ACTION_MAIN)
        homeIntent.addCategory(Intent.CATEGORY_HOME)
        homeIntent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        startActivity(homeIntent)
        finish()
    }

    private fun hash(input: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray())
        return bytes.joinToString("") { "%02x".format(it) }
    }
}
