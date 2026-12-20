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

class AppOpenLockPromptActivity : FragmentActivity() {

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
                val entered = pinInput.text.toString()
                if (hash(entered) == storedPinHash) {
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
            showBiometricPrompt()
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

    private fun showBiometricPrompt() {
        val executor = ContextCompat.getMainExecutor(this)
        val biometricPrompt = BiometricPrompt(
            this,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    succeed()
                }
            }
        )
        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle("Unlock Self Controller")
            .setSubtitle("Use your fingerprint")
            .setNegativeButtonText("Use PIN instead")
            .build()
        biometricPrompt.authenticate(promptInfo)
    }

    private fun succeed() {
        AppOpenLock.markVerified()
        setResult(Activity.RESULT_OK)
        finish()
    }

    override fun onBackPressed() {
        // Back = leave without unlocking. Go Home first, then finish, so
        // the caller never becomes the foreground screen again. The caller
        // (MainActivity) must also not re-launch this prompt from its
        // onResume after a cancel -- see exitAfterLockCancel there, which
        // is what actually broke the old Back -> prompt -> Back loop.
        if (isFinishing) return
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