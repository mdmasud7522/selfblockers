package com.selfblock.guardian

import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context

object DeviceOwnerHelper {

    private fun admin(context: Context) =
        ComponentName(context, MyDeviceAdminReceiver::class.java)

    private fun dpm(context: Context) =
        context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager

    fun isDeviceOwner(context: Context): Boolean =
        dpm(context).isDeviceOwnerApp(context.packageName)

    fun lockDownUninstall(context: Context) {
        if (!isDeviceOwner(context)) return
        val policyManager = dpm(context)
        val adminComponent = admin(context)
        policyManager.setUninstallBlocked(adminComponent, context.packageName, true)
        policyManager.addUserRestriction(adminComponent, android.os.UserManager.DISALLOW_UNINSTALL_APPS)
    }

    fun unlockUninstall(context: Context) {
        if (!isDeviceOwner(context)) return
        val policyManager = dpm(context)
        val adminComponent = admin(context)
        policyManager.setUninstallBlocked(adminComponent, context.packageName, false)
        policyManager.clearUserRestriction(adminComponent, android.os.UserManager.DISALLOW_UNINSTALL_APPS)
    }
}