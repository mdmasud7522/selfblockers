package com.selfblock.guardian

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

class AppLockPromptActivity : FragmentActivity() {

    companion object {
        const val EXTRA_PACKAGE = "locked_package"
    }

    private var targetPackage = ""
    private var biometricShown = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_app_lock_prompt)

        targetPackage = intent.getStringExtra(EXTRA_PACKAGE) ?: ""
        val pinInput = findViewById<EditText>(R.id.lockPinInput)
        val unlockButton = findViewById<Button>(R.id.unlockButton)
        val fingerprintButton = findViewById<Button>(R.id.lockFingerprintButton)

        unlockButton.setOnClickListener {
            val entered = pinInput.text.toString()
            val storedHash = getSharedPreferences("guardian_prefs", MODE_PRIVATE)
                .getString("applock_pin_hash", null)
            if (storedHash != null && hash(entered) == storedHash) {
                unlockAndOpen()
            } else {
                Toast.makeText(this, "Wrong password", Toast.LENGTH_SHORT).show()
                pinInput.text.clear()
            }
        }

        // Fingerprint first when available/enrolled; the App Lock
        // password above always remains as fallback.
        val canUseBiometric = BiometricManager.from(this)
            .canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK) ==
            BiometricManager.BIOMETRIC_SUCCESS
        if (canUseBiometric) {
            fingerprintButton.visibility = View.VISIBLE
            fingerprintButton.setOnClickListener { showBiometricPrompt() }
        }
    }

    override fun onResume() {
        super.onResume()
        BlockAccessibilityService.promptShowing = true
        if (!biometricShown &&
            findViewById<Button>(R.id.lockFingerprintButton).visibility == View.VISIBLE
        ) {
            biometricShown = true
            showBiometricPrompt()
        }
    }

    override fun onPause() {
        // Prompt no longer on screen: enforcement may launch it again on
        // the next window event (fixes "works once, then stops").
        BlockAccessibilityService.promptShowing = false
        super.onPause()
    }

    private fun showBiometricPrompt() {
        val prompt = BiometricPrompt(
            this,
            ContextCompat.getMainExecutor(this),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(
                    result: BiometricPrompt.AuthenticationResult
                ) {
                    unlockAndOpen()
                }
            }
        )
        prompt.authenticate(
            BiometricPrompt.PromptInfo.Builder()
                .setTitle("Unlock app")
                .setSubtitle("Use your fingerprint, or cancel to type the password")
                .setNegativeButtonText("Use password")
                .build()
        )
    }

    private fun unlockAndOpen() {
        if (isFinishing) return
        BlockAccessibilityService.markUnlocked(targetPackage)
        try {
            val launch = packageManager.getLaunchIntentForPackage(targetPackage)
            if (launch != null) {
                launch.addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                startActivity(launch)
            }
        } catch (_: Exception) {
        }
        finish()
    }

    override fun onBackPressed() {
        val homeIntent = Intent(Intent.ACTION_MAIN)
        homeIntent.addCategory(Intent.CATEGORY_HOME)
        homeIntent.flags = Intent.FLAG_ACTIVITY_NEW_TASK
        startActivity(homeIntent)
        finish()
    }

    private fun hash(input: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray())
        return bytes.joinToString("") { "%02x".format(it) }
    }
}
