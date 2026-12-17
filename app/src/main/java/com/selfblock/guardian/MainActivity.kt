package com.selfblock.guardian

import android.app.admin.DevicePolicyManager
import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import java.security.MessageDigest

class MainActivity : Activity() {

    private val screenCaptureRequestCode = 9001

    private lateinit var pinInput: EditText
    private lateinit var savePinButton: Button
    private lateinit var pinLockedText: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        pinInput = findViewById(R.id.pinSetupInput)
        savePinButton = findViewById(R.id.savePinButton)
        pinLockedText = findViewById(R.id.pinLockedText)

        savePinButton.setOnClickListener {
            val pin = pinInput.text.toString()
            if (pin.length < 4) {
                Toast.makeText(this, "Use at least 4 digits", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            getSharedPreferences("guardian_prefs", MODE_PRIVATE).edit()
                .putString("pin_hash", hash(pin))
                .apply()
            pinInput.text.clear()
            Toast.makeText(this, "PIN saved. Hand it to your accountability partner now.", Toast.LENGTH_LONG).show()
            updatePinLockState()
        }

        findViewById<Button>(R.id.accessibilityButton).setOnClickListener {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }

        findViewById<Button>(R.id.overlayButton).setOnClickListener {
            startActivity(
                Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:$packageName")
                )
            )
        }

        findViewById<Button>(R.id.adminButton).setOnClickListener {
            val admin = ComponentName(this, MyDeviceAdminReceiver::class.java)
            val intent = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
            intent.putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, admin)
            intent.putExtra(
                DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                "Keeps this blocker from being removed with one tap."
            )
            startActivity(intent)
        }

        findViewById<Button>(R.id.imageScanButton).setOnClickListener {
            val projectionManager =
                getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            startActivityForResult(
                projectionManager.createScreenCaptureIntent(), screenCaptureRequestCode
            )
        }

        findViewById<Button>(R.id.streakButton).setOnClickListener {
            startActivity(Intent(this, StreakActivity::class.java))
        }

        findViewById<Button>(R.id.unlockScreenButton).setOnClickListener {
            startActivity(Intent(this, PinUnlockActivity::class.java))
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == screenCaptureRequestCode && resultCode == RESULT_OK && data != null) {
            val serviceIntent = Intent(this, ScreenCaptureService::class.java)
            serviceIntent.putExtra(ScreenCaptureService.EXTRA_RESULT_CODE, resultCode)
            serviceIntent.putExtra(ScreenCaptureService.EXTRA_RESULT_DATA, data)
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                startForegroundService(serviceIntent)
            } else {
                startService(serviceIntent)
            }
            Toast.makeText(this, "Image scanning started.", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onResume() {
        super.onResume()
        if (DeviceOwnerHelper.isDeviceOwner(this)) {
            DeviceOwnerHelper.lockDownUninstall(this)
            Toast.makeText(this, "Device Owner mode active — uninstall is blocked at the OS level.", Toast.LENGTH_LONG).show()
        }
        updatePinLockState()
    }

    private fun updatePinLockState() {
        val hasPin = getSharedPreferences("guardian_prefs", MODE_PRIVATE)
            .getString("pin_hash", null) != null
        if (hasPin) {
            pinInput.visibility = android.view.View.GONE
            savePinButton.visibility = android.view.View.GONE
            pinLockedText.visibility = android.view.View.VISIBLE
        } else {
            pinInput.visibility = android.view.View.VISIBLE
            savePinButton.visibility = android.view.View.VISIBLE
            pinLockedText.visibility = android.view.View.GONE
        }
    }

    private fun hash(input: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray())
        return bytes.joinToString("") { "%02x".format(it) }
    }
}
