package com.selfblock.guardian

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.view.inputmethod.InputMethodManager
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
 * open). "Use PIN" / cancelling drops to the PIN field with the
 * keyboard already up, no tap needed to raise it (7.7, user).
 * EITHER ONE alone unlocks; cancelling never re-loops fingerprint,
 * and the fingerprint button stays for manual retry.
 */
class AppOpenLockPromptActivity : FragmentActivity() {

    companion object {
        /** Custom Block entry: also accept the master PIN (pin_hash)
         *  and fingerprint, even if the separate App Open Lock
         *  password was never set. */
        const val EXTRA_ACCEPT_MASTER_PIN = "accept_master_pin"

        /** IRON WILL gate (7.8): Back/cancel just returns
         *  RESULT_CANCELED to the caller instead of going Home,
         *  so cancelling IRON WILL lands back in the app. */
        const val EXTRA_CANCEL_RETURNS = "cancel_returns"

        /** Optional prompt title (e.g. "Unlock IRON WILL"). */
        const val EXTRA_TITLE = "prompt_title"
    }

    private var biometricPrompt: BiometricPrompt? = null
    private var succeeded = false
    private var canUseBiometric = false
    private var autoPromptShown = false
    private var hasPin = false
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

        hasPin = storedPinHash != null || masterPinHash != null
        if (!hasPin) {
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
            fingerprintButton.setOnClickListener {
                hideKeyboard()
                showBiometricPrompt()
            }
        } else {
            fingerprintButton.visibility = View.GONE
            if (!hasPin) {
                Toast.makeText(this, "Fingerprint unavailable — opening without it this time.", Toast.LENGTH_LONG).show()
                succeed()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (succeeded) return
        if (canUseBiometric && !autoPromptShown) {
            autoPromptShown = true
            pinInput.post { showBiometricPrompt() }
        } else if (!canUseBiometric) {
            // No fingerprint to offer: PIN is the way in, so
            // focus it and raise the keyboard automatically.
            showPinKeyboard()
        }
    }

    /** Focus the PIN field and raise the soft keyboard on its
     *  own, like the fingerprint offer appears on its own. */
    private fun showPinKeyboard() {
        if (succeeded || isFinishing || !hasPin) return
        if (pinInput.visibility != View.VISIBLE) return
        pinInput.post {
            if (succeeded || isFinishing) return@post
            pinInput.requestFocus()
            pinInput.setSelection(pinInput.text.length)
            val imm = getSystemService(Context.INPUT_METHOD_SERVICE)
                as? InputMethodManager
            imm?.showSoftInput(pinInput, InputMethodManager.SHOW_IMPLICIT)
        }
    }

    private fun hideKeyboard() {
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE)
            as? InputMethodManager
        imm?.hideSoftInputFromWindow(pinInput.windowToken, 0)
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
                    // "Use PIN" tap, cancel, or failure: land on
                    // the PIN field with keyboard already up.
                    // Never re-loops fingerprint.
                    showPinKeyboard()
                }
            }
        )
        biometricPrompt = prompt
        prompt.authenticate(
            BiometricPrompt.PromptInfo.Builder()
                .setTitle(intent.getStringExtra(EXTRA_TITLE)
                    ?: "Unlock Self Controller")
                .setSubtitle("Use your fingerprint")
                .setNegativeButtonText(if (hasPin) "Use PIN" else "Cancel")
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
        if (intent.getBooleanExtra(EXTRA_CANCEL_RETURNS, false)) {
            AppOpenLock.promptShowing = false
            setResult(Activity.RESULT_CANCELED)
            finish()
            return
        }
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
