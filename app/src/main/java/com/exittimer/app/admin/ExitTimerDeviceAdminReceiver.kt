package com.exittimer.app.admin

import android.app.admin.DeviceAdminReceiver
import android.content.Context
import android.content.Intent
import android.widget.Toast

/**
 * DeviceAdminReceiver registered as the Device Owner component.
 *
 * This app requests NO lock/wipe policies (see device_admin_policies.xml). Being set as
 * Device Owner is required for exactly one reason: DevicePolicyManager.setPackagesSuspended()
 * can only be called by a Device Owner or Profile Owner app, or by an app holding the
 * MANAGE_DEVICE_POLICY_APPS_CONTROL / QUERY_ADMIN_POLICY role on Android 14+. There is no
 * lighter-weight official API that grants this capability.
 */
class ExitTimerDeviceAdminReceiver : DeviceAdminReceiver() {

    override fun onEnabled(context: Context, intent: Intent) {
        super.onEnabled(context, intent)
        Toast.makeText(context, "App Exit Timer: Device Admin aktif.", Toast.LENGTH_SHORT).show()
    }

    override fun onDisabled(context: Context, intent: Intent) {
        super.onDisabled(context, intent)
        Toast.makeText(
            context,
            "App Exit Timer: Device Admin dinonaktifkan. Hard termination tidak lagi tersedia.",
            Toast.LENGTH_LONG
        ).show()
    }
}
