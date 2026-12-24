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

/**
 * App Lock prompt (2.3): fingerprint FIRST, password as alternative.
 * Opening the lock screen automatically offers fingerprint (once per
 * open). "Try another way" / cancelling drops to the password field.
 * EITHER ONE alone unlocks; cancelling never re-loops fingerprint,
 * and the fingerprint button stays for manual retry.
 */
class AppLockPromptActivity : FragmentActivity() {

    companion object {
        const val EXTRA_PACKAGE = "locked_package"
    }

    private var targetPackage = ""
    private var biometricPrompt: BiometricPrompt? = null
    private var unlocked = false
    private var canUseBiometric = false
    private var autoPromptShown = false
    private lateinit var pinInput: EditText

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_app_lock_prompt)

        targetPackage = intent.getStringExtra(EXTRA_PACKAGE) ?: ""
        pinInput = findViewById(R.id.lockPinInput)
        val unlockButton = findViewById<Button>(R.id.unlockButton)
        val fingerprintButton = findViewById<Button>(R.id.lockFingerprintButton)

        unlockButton.setOnClickListener {
            if (unlocked) return@setOnClickListener
            val entered = pinInput.text.toString()
            val storedHash = getSharedPreferences("guardian_prefs", MODE_PRIVATE)
                .getString("applock_pin_hash", null)
            if (storedHash != null && hash(entered) == storedHash) {
                biometricPrompt?.cancelAuthentication()
                unlockAndOpen()
            } else {
                Toast.makeText(this, "Wrong password", Toast.LENGTH_SHORT).show()
                pinInput.text.clear()
            }
        }

        canUseBiometric = BiometricManager.from(this)
            .canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK) ==
            BiometricManager.BIOMETRIC_SUCCESS
        if (canUseBiometric) {
            fingerprintButton.visibility = View.VISIBLE
            fingerprintButton.setOnClickListener { showBiometricPrompt() }
        } else {
            fingerprintButton.visibility = View.GONE
        }
    }

    override fun onResume() {
        super.onResume()
        BlockAccessibilityService.promptShowing = true
        if (canUseBiometric && !autoPromptShown && !unlocked) {
            autoPromptShown = true
            pinInput.post { showBiometricPrompt() }
        }
    }

    override fun onPause() {
        BlockAccessibilityService.promptShowing = false
        super.onPause()
    }

    override fun onDestroy() {
        biometricPrompt?.cancelAuthentication()
        super.onDestroy()
    }

    private fun showBiometricPrompt() {
        if (unlocked || isFinishing) return
        val prompt = BiometricPrompt(
            this,
            ContextCompat.getMainExecutor(this),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(
                    result: BiometricPrompt.AuthenticationResult
                ) {
                    unlockAndOpen()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    if (!unlocked && !isFinishing) pinInput.requestFocus()
                }
            }
        )
        biometricPrompt = prompt
        prompt.authenticate(
            BiometricPrompt.PromptInfo.Builder()
                .setTitle("Unlock app")
                .setSubtitle("Use your fingerprint")
                .setNegativeButtonText("Try another way")
                .build()
        )
    }

    private fun unlockAndOpen() {
        if (unlocked || isFinishing) return
        unlocked = true
        biometricPrompt?.cancelAuthentication()
        BlockAccessibilityService.markUnlocked(targetPackage)
        LockSessionService.start(this)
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
        biometricPrompt?.cancelAuthentication()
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
