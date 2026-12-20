package com.selfblock.guardian

import android.app.Activity
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import java.security.MessageDigest

class PinUnlockActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_pin_unlock)

        val pinInput = findViewById<EditText>(R.id.pinInput)
        val error = findViewById<TextView>(R.id.pinError)

        findViewById<Button>(R.id.unlockButton).setOnClickListener {
            val entered = pinInput.text.toString()
            val prefs = getSharedPreferences("guardian_prefs", MODE_PRIVATE)
            val stored = prefs.getString("pin_hash", null)

            if (stored == null) {
                error.text = "No PIN has been set up yet."
                return@setOnClickListener
            }

            if (hash(entered) == stored) {
                DeviceOwnerHelper.unlockUninstall(this)
                val dpm = getSystemService(DEVICE_POLICY_SERVICE) as DevicePolicyManager
                val admin = ComponentName(this, MyDeviceAdminReceiver::class.java)
                if (dpm.isAdminActive(admin)) {
                    dpm.removeActiveAdmin(admin)
                }
                // Legitimate PIN flow is the only way to stop scanning.
                prefs.edit().remove("pin_hash")
                    .putBoolean(ScreenCaptureService.KEY_IMAGE_SCAN_ENABLED, false)
                    .apply()
                stopService(Intent(this, ScreenCaptureService::class.java))
                startActivity(Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS))
                finish()
            } else {
                error.text = "Wrong PIN."
            }
        }
    }

    private fun hash(input: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray())
        return bytes.joinToString("") { "%02x".format(it) }
    }
}
