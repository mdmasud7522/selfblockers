package com.selfblock.guardian

import android.app.Activity
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import java.security.MessageDigest

class MainActivity : Activity() {

    private val screenCaptureRequestCode = 9001
    private val notificationPermissionRequestCode = 9002
    private val appOpenLockRequestCode = 9003

    private lateinit var pinInput: EditText
    private lateinit var savePinButton: Button
    private lateinit var pinLockedText: TextView

    private lateinit var accessibilityButton: android.view.View
    private lateinit var overlayButton: android.view.View
    private lateinit var adminButton: android.view.View

    private var lockPromptShowing = false
    // Set when the App Open Lock prompt is cancelled (Back): this activity
    // is finishing to Home and onResume must NOT launch the prompt again.
    // onActivityResult runs before onResume, and finish() there does not
    // stop onResume from running -- that ordering was the Back loop.
    private var exitAfterLockCancel = false

    // Scanning state observer: dot turns green/red the moment the
    // service state actually changes (1.6), not on a guessed delay.
    private val scanStateListener: () -> Unit = {
        runOnUiThread {
            if (!isFinishing) {
                refreshStatusIndicators()
                NotificationHelper.checkPermissionWarnings(this)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        pinInput = findViewById(R.id.pinSetupInput)
        savePinButton = findViewById(R.id.savePinButton)
        pinLockedText = findViewById(R.id.pinLockedText)

        accessibilityButton = findViewById(R.id.accessibilityButton)
        overlayButton = findViewById(R.id.overlayButton)
        adminButton = findViewById(R.id.adminButton)

        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(
                arrayOf(android.Manifest.permission.POST_NOTIFICATIONS),
                notificationPermissionRequestCode
            )
        }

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

        accessibilityButton.setOnClickListener {
            if (isLockedDown("accessibility")) {
                Toast.makeText(this, "Already enabled and locked. Use 'I know the PIN' to change it.", Toast.LENGTH_SHORT).show()
            } else {
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            }
        }

        overlayButton.setOnClickListener {
            if (isLockedDown("overlay")) {
                Toast.makeText(this, "Already enabled and locked. Use 'I know the PIN' to change it.", Toast.LENGTH_SHORT).show()
            } else {
                startActivity(
                    Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:$packageName")
                    )
                )
            }
        }

        adminButton.setOnClickListener {
            if (isLockedDown("admin")) {
                Toast.makeText(this, "Already enabled and locked. Use 'I know the PIN' to change it.", Toast.LENGTH_SHORT).show()
            } else {
                val admin = ComponentName(this, MyDeviceAdminReceiver::class.java)
                val intent = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
                intent.putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, admin)
                intent.putExtra(
                    DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                    "Keeps this blocker from being removed with one tap."
                )
                startActivity(intent)
            }
        }

        findViewById<android.view.View>(R.id.imageScanButton).setOnClickListener {
            val scanPrefs = getSharedPreferences("guardian_prefs", MODE_PRIVATE)
            if (ScreenCaptureService.isRunning) {
                // Once scanning is ON it cannot be turned off from here.
                // The only way to stop it is 'Turn protection off' with
                // the correct PIN (PinUnlockActivity stops the service).
                Toast.makeText(this, "Scanning cannot be turned off. Use 'Turn protection off' with your PIN.", Toast.LENGTH_LONG).show()
                refreshStatusIndicators()
                return@setOnClickListener
            }
            // Toggle ON (or restart after reboot): remember the choice,
            // then run the existing model check + capture-consent flow.
            scanPrefs.edit().putBoolean(ScreenCaptureService.KEY_IMAGE_SCAN_ENABLED, true)
                .remove(ScreenCaptureService.KEY_SCAN_LAST_ERROR)
                .remove(ScreenCaptureService.KEY_SCAN_LAST_ERROR_AT)
                .apply()
            // Plain stream check: openFd() throws for compressed
            // assets and wrongly reported the model as missing.
            val hasModel = try {
                assets.open("nsfw_model.tflite").use { it.read() >= 0 }
            } catch (_: Exception) { false }
            if (!hasModel) {
                Toast.makeText(this, "Image scanning model is not installed yet. Keyword blocking still works.", Toast.LENGTH_LONG).show()
                return@setOnClickListener
            }
            try {
                val projectionManager =
                    getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                startActivityForResult(
                    projectionManager.createScreenCaptureIntent(), screenCaptureRequestCode
                )
            } catch (e: Exception) {
                Toast.makeText(
                    this,
                    "Image scanning could not start: ${e.javaClass.simpleName}: ${e.message}",
                    Toast.LENGTH_LONG
                ).show()
            }
        }

        findViewById<android.view.View>(R.id.streakButton).setOnClickListener {
            startActivity(Intent(this, StreakActivity::class.java))
        }

        findViewById<android.view.View>(R.id.blockAppsButton).setOnClickListener {
            startActivity(Intent(this, AppPickerActivity::class.java))
        }

        findViewById<android.view.View>(R.id.appLockButton).setOnClickListener {
            startActivity(Intent(this, AppLockActivity::class.java))
        }

        findViewById<android.view.View>(R.id.customBlockButton).setOnClickListener {
            startActivity(Intent(this, CustomBlockActivity::class.java))
        }

        findViewById<android.view.View>(R.id.appOpenLockButton).setOnClickListener {
            startActivity(Intent(this, AppOpenLockSetupActivity::class.java))
        }

        findViewById<android.view.View>(R.id.helpButton).setOnClickListener {
            startActivity(Intent(this, HelpActivity::class.java))
        }

        findViewById<android.view.View>(R.id.contactDeveloperButton).setOnClickListener {
            startActivity(Intent(this, ContactDeveloperActivity::class.java))
        }

        findViewById<android.view.View>(R.id.privacyPolicyButton).setOnClickListener {
            startActivity(Intent(this, PrivacyPolicyActivity::class.java))
        }

        findViewById<android.view.View>(R.id.unlockScreenButton).setOnClickListener {
            startActivity(Intent(this, PinUnlockActivity::class.java))
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == screenCaptureRequestCode && resultCode == RESULT_OK && data != null) {
            val serviceIntent = Intent(this, ScreenCaptureService::class.java)
            serviceIntent.putExtra(ScreenCaptureService.EXTRA_RESULT_CODE, resultCode)
            serviceIntent.putExtra(ScreenCaptureService.EXTRA_RESULT_DATA, data)
            try {
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                    startForegroundService(serviceIntent)
                } else {
                    startService(serviceIntent)
                }
                Toast.makeText(this, "Starting image scanning...", Toast.LENGTH_SHORT).show()
            } catch (e: Throwable) {
                Toast.makeText(
                    this,
                    "Image scanning could not start: ${e.javaClass.simpleName}: ${e.message}",
                    Toast.LENGTH_LONG
                ).show()
            }
            refreshStatusIndicators()
            NotificationHelper.checkPermissionWarnings(this)
            val handler = android.os.Handler(android.os.Looper.getMainLooper())
            handler.postDelayed({ if (!isFinishing) refreshStatusIndicators() }, 900L)
            handler.postDelayed({ if (!isFinishing) refreshStatusIndicators() }, 2500L)
        } else if (requestCode == screenCaptureRequestCode) {
            // Consent declined: scanning stays off, keyword blocking unaffected.
            Toast.makeText(this, "Image scanning not started.", Toast.LENGTH_SHORT).show()
            refreshStatusIndicators()
        } else if (requestCode == appOpenLockRequestCode) {
            lockPromptShowing = false
            if (resultCode != RESULT_OK) {
                exitAfterLockCancel = true
                finish()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (exitAfterLockCancel || isFinishing) return

        if (AppOpenLock.isConfigured(this) && !AppOpenLock.isVerifiedNow() && !lockPromptShowing) {
            lockPromptShowing = true
            startActivityForResult(
                Intent(this, AppOpenLockPromptActivity::class.java),
                appOpenLockRequestCode
            )
            return
        }

        LockSessionService.start(this)
        ScreenCaptureService.addStateListener(scanStateListener)
        if (DeviceOwnerHelper.isDeviceOwner(this)) {
            DeviceOwnerHelper.lockDownUninstall(this)
        }
        updatePinLockState()
        refreshStatusIndicators()
        NotificationHelper.checkPermissionWarnings(this)
        // Scanning/admin/accessibility state can settle a moment after
        // returning from Settings or starting the capture service;
        // refresh again so the tile dot actually turns green.
        val handler = android.os.Handler(android.os.Looper.getMainLooper())
        handler.postDelayed({ if (!isFinishing) refreshStatusIndicators() }, 900L)
        handler.postDelayed({ if (!isFinishing) refreshStatusIndicators() }, 2500L)
        // If scanning failed to start, the service recorded why.
        // Show it once here too, in case the service toast was
        // suppressed or the process was killed before it showed.
        handler.postDelayed({
            if (!isFinishing && !ScreenCaptureService.isRunning) {
                val prefs = getSharedPreferences("guardian_prefs", MODE_PRIVATE)
                val err = prefs.getString(ScreenCaptureService.KEY_SCAN_LAST_ERROR, null)
                val at = prefs.getLong(ScreenCaptureService.KEY_SCAN_LAST_ERROR_AT, 0L)
                if (!err.isNullOrEmpty() &&
                    System.currentTimeMillis() - at in 0..120_000L) {
                    Toast.makeText(
                        this,
                        "Image scanning could not start ($err). Tap Start scanning again.",
                        Toast.LENGTH_LONG
                    ).show()
                    prefs.edit()
                        .remove(ScreenCaptureService.KEY_SCAN_LAST_ERROR)
                        .remove(ScreenCaptureService.KEY_SCAN_LAST_ERROR_AT)
                        .apply()
                }
            }
        }, 3000L)
    }

    override fun onPause() {
        ScreenCaptureService.removeStateListener(scanStateListener)
        super.onPause()
    }

    private fun isLockedDown(which: String): Boolean {
        val hasPin = getSharedPreferences("guardian_prefs", MODE_PRIVATE)
            .getString("pin_hash", null) != null
        if (!hasPin) return false
        return when (which) {
            "accessibility" -> isAccessibilityServiceEnabled()
            "overlay" -> Settings.canDrawOverlays(this)
            "admin" -> {
                val dpm = getSystemService(DEVICE_POLICY_SERVICE) as DevicePolicyManager
                dpm.isAdminActive(ComponentName(this, MyDeviceAdminReceiver::class.java))
            }
            else -> false
        }
    }

    private fun isAccessibilityServiceEnabled(): Boolean =
        NotificationHelper.isAccessibilityEnabled(this)

    private fun refreshStatusIndicators() {
        applyStatus(accessibilityButton, R.id.accessibilityToggleDot, isAccessibilityServiceEnabled(), isLockedDown("accessibility"))
        applyStatus(overlayButton, R.id.overlayToggleDot, Settings.canDrawOverlays(this), isLockedDown("overlay"))
        val dpm = getSystemService(DEVICE_POLICY_SERVICE) as DevicePolicyManager
        val adminOn = dpm.isAdminActive(ComponentName(this, MyDeviceAdminReceiver::class.java))
        applyStatus(adminButton, R.id.adminToggleDot, adminOn, isLockedDown("admin"))
        val scanEnabled = getSharedPreferences("guardian_prefs", MODE_PRIVATE)
            .getBoolean(ScreenCaptureService.KEY_IMAGE_SCAN_ENABLED, true)
        val scanOn = scanEnabled && ScreenCaptureService.isRunning
        val scanTile = findViewById<android.view.View>(R.id.imageScanButton)
        applyStatus(scanTile, R.id.imageScanToggleDot, scanOn, scanOn)
        // Once ON the tile is disabled like the other locked core
        // tiles: it cannot be tapped to stop scanning. Only the
        // PIN 'Turn protection off' flow stops it, which also
        // re-enables this tile. If the system kills projection,
        // scanOn goes false and the tile is tappable again.
        scanTile.isEnabled = !scanOn
        scanTile.isClickable = !scanOn
        // Tile always reads "Start scanning" (screenshot); it never
        // offers to stop. Green only while the service truly runs, so
        // if the system kills projection the dot goes red and tapping
        // restarts the consent flow.
        findViewById<TextView>(R.id.imageScanTitle).text = "Start"
        findViewById<TextView>(R.id.imageScanSubtitle).text = when {
            scanOn -> "scanning: on"
            !scanEnabled -> "scanning: off"
            else -> "scanning"
        }
        refreshMoreDots()
    }

    /**
     * Red dot on a More card only while that feature is actually active:
     * Block Apps = a timer is running, App Lock = at least one app is
     * locked, Custom Block = custom entries exist. Otherwise no dot.
     */
    private fun refreshMoreDots() {
        val prefs = getSharedPreferences("guardian_prefs", MODE_PRIVATE)
        val now = System.currentTimeMillis()
        val timerActive = BlockTimerStore.getAllBlocked(prefs).values
            .any { it == Long.MAX_VALUE || it > now }
        val lockActive =
            (prefs.getStringSet("applock_enabled_packages", emptySet())
                ?: emptySet()).isNotEmpty()
        val customActive = CustomBlocklist.allEntries(prefs).isNotEmpty()
        findViewById<android.view.View>(R.id.blockAppsDot).visibility =
            if (timerActive) android.view.View.VISIBLE else android.view.View.GONE
        findViewById<android.view.View>(R.id.appLockDot).visibility =
            if (lockActive) android.view.View.VISIBLE else android.view.View.GONE
        findViewById<android.view.View>(R.id.customBlockDot).visibility =
            if (customActive) android.view.View.VISIBLE else android.view.View.GONE
    }

    /** Pill toggle: green dot at top = ON, red dot at bottom = OFF (screenshot style). */
    private fun applyStatus(tile: android.view.View, dotId: Int, enabled: Boolean, locked: Boolean) {
        val dot = findViewById<android.view.View>(dotId)
        val lp = dot.layoutParams as android.widget.FrameLayout.LayoutParams
        lp.gravity = (if (enabled) android.view.Gravity.TOP else android.view.Gravity.BOTTOM) or
            android.view.Gravity.CENTER_HORIZONTAL
        val m = (3 * resources.displayMetrics.density).toInt()
        lp.topMargin = if (enabled) m else 0
        lp.bottomMargin = if (enabled) 0 else m
        dot.layoutParams = lp
        dot.setBackgroundResource(if (enabled) R.drawable.dot_green else R.drawable.dot_red)
        tile.alpha = if (locked) 0.55f else 1f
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