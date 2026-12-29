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
 * App Open Lock prompt (2.3): fingerprint FIRST, PIN as alternative.
 * Opening the lock screen automatically offers fingerprint (once per
 * open). "Try another way" / cancelling drops to the PIN field.
 * EITHER ONE alone unlocks; cancelling never re-loops fingerprint,
 * and the fingerprint button stays for manual retry.
 */
class AppOpenLockPromptActivity : FragmentActivity() {

    companion object {
        /** Custom Block entry: also accept the master PIN (pin_hash)
         *  and fingerprint, even if the separate App Open Lock
         *  password was never set. */
        const val EXTRA_ACCEPT_MASTER_PIN = "accept_master_pin"
    }

    private var biometricPrompt: BiometricPrompt? = null
    private var succeeded = false
    private var canUseBiometric = false
    private var autoPromptShown = false
    private lateinit var pinInput: EditText

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_app_open_lock_prompt)

        val prefs = getSharedPreferences(AppOpenLock.PREFS, MODE_PRIVATE)
        val acceptMasterPin = intent.getBooleanExtra(EXTRA_ACCEPT_MASTER_PIN, false)
        val storedPinHash = prefs.getString(AppOpenLock.KEY_PIN_HASH, null)
        val masterPinHash = if (acceptMasterPin) prefs.getString("pin_hash", null) else null
        val fingerprintEnabled = prefs.getBoolean(AppOpenLock.KEY_FINGERPRINT_ENABLED, false) ||
            acceptMasterPin

        pinInput = findViewById(R.id.openLockPromptPinInput)
        val unlockButton = findViewById<Button>(R.id.openLockPromptUnlockButton)
        val fingerprintButton = findViewById<Button>(R.id.openLockPromptFingerprintButton)

        if (storedPinHash == null && masterPinHash == null) {
            pinInput.visibility = View.GONE
            unlockButton.visibility = View.GONE
        } else {
            unlockButton.setOnClickListener {
                if (succeeded) return@setOnClickListener
                val entered = pinInput.text.toString()
                if (hash(entered) == storedPinHash ||
                    (masterPinHash != null && hash(entered) == masterPinHash)) {
                    biometricPrompt?.cancelAuthentication()
                    succeed()
                } else {
                    Toast.makeText(this, "Wrong PIN", Toast.LENGTH_SHORT).show()
                    pinInput.text.clear()
                }
            }
        }

        canUseBiometric = fingerprintEnabled && BiometricManager.from(this)
            .canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK) ==
            BiometricManager.BIOMETRIC_SUCCESS

        if (canUseBiometric) {
            fingerprintButton.visibility = View.VISIBLE
            fingerprintButton.setOnClickListener { showBiometricPrompt() }
        } else {
            fingerprintButton.visibility = View.GONE
            if (storedPinHash == null && masterPinHash == null) {
                Toast.makeText(this, "Fingerprint unavailable — opening without it this time.", Toast.LENGTH_LONG).show()
                succeed()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (canUseBiometric && !autoPromptShown && !succeeded) {
            autoPromptShown = true
            pinInput.post { showBiometricPrompt() }
        }
    }

    override fun onDestroy() {
        biometricPrompt?.cancelAuthentication()
        // 5.9: promptShowing was set true by enforcement and
        // NEVER cleared, so inner-screen lock worked once and
        // then silently stopped for the rest of the process.
        AppOpenLock.promptShowing = false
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
                    if (!succeeded && !isFinishing &&
                        pinInput.visibility == View.VISIBLE) {
                        pinInput.requestFocus()
                    }
                }
            }
        )
        biometricPrompt = prompt
        prompt.authenticate(
            BiometricPrompt.PromptInfo.Builder()
                .setTitle("Unlock Self Controller")
                .setSubtitle("Use your fingerprint")
                .setNegativeButtonText("Try another way")
                .build()
        )
    }

    private fun succeed() {
        if (succeeded) return
        succeeded = true
        biometricPrompt?.cancelAuthentication()
        AppOpenLock.promptShowing = false
        AppOpenLock.suppressPromptUntilBackground = false
        AppOpenLock.markVerified()
        LockSessionService.start(this)
        setResult(Activity.RESULT_OK)
        finish()
    }

    override fun onBackPressed() {
        if (isFinishing) return
        biometricPrompt?.cancelAuthentication()
        // Inner activity resumes briefly as this finishes; do
        // not relaunch the prompt in a loop. Cleared when the
        // app fully backgrounds, so reopening prompts again.
        AppOpenLock.suppressPromptUntilBackground = true
        AppOpenLock.promptShowing = false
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
