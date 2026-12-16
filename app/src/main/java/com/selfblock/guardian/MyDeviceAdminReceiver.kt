package com.selfblock.guardian

import android.app.admin.DeviceAdminReceiver
import android.content.Context
import android.content.Intent

class MyDeviceAdminReceiver : DeviceAdminReceiver() {

    override fun onDisableRequested(context: Context, intent: Intent): CharSequence {
        return "Disabling this turns off content blocking. If someone else holds your unlock PIN, ask them first."
    }
}