package com.exittimer.app.admin

import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.os.Build
import kotlinx.coroutines.delay

/**
 * TECHNICAL NOTE — read before modifying this class.
 *
 * There is no public Android API that lets a normal (non-system) application, Device Owner
 * or not, call the equivalent of `am force-stop <package>` on an arbitrary target app.
 * That capability is guarded by the FORCE_STOP_PACKAGES permission, which is
 * protectionLevel="signature|privileged" and is granted only to platform/system-signed
 * components (e.g. the Settings app, the shell user via ADB). No DevicePolicyManager call
 * delegates this permission to a Device Owner app. Claiming otherwise would be fabricating
 * a capability, so this class does not attempt it.
 *
 * The closest API that a Device Owner app CAN legitimately call is:
 *
 *   DevicePolicyManager.setPackagesSuspended(admin, packageNames, suspended)
 *
 * Confirmed behavior (per AOSP PackageManagerService / DevicePolicyManager docs):
 *  - Only callable by: Device Owner, Profile Owner, an app holding the device-policy
 *    "APPS_CONTROL" delegation, or (Android 14+) the MANAGE_DEVICE_POLICY_APPS_CONTROL
 *    permission holder.
 *  - When the target package is suspended while it has a foreground activity, the system
 *    finishes/evicts that activity stack and shows the platform "app is suspended" screen
 *    (or on newer versions silently returns to the Home launcher), removing the target
 *    app from the foreground.
 *  - It does NOT guarantee the Linux process is killed immediately — the process may
 *    continue to exist briefly in a cached/background state until the system's normal
 *    low-memory process reaper reclaims it. From the user's perspective the app is
 *    unusable and off-screen, satisfying "not hidden, not just a notification, not just
 *    Home" in spirit, but it is weaker than a guaranteed kill(-9) of the process.
 *  - While suspended, the target package cannot be relaunched (its icon shows the
 *    suspended badge / a toast blocks the launch), which is why the unsuspend step below
 *    is required before the monitoring cycle can detect the next reopen.
 *  - Suspension does not touch app data, cache, or the installed APK.
 *
 * This is the mechanism this app uses, and it is presented to the user exactly as what it
 * is: an officially authorized, Device-Owner-gated suspend/evict cycle — not a fabricated
 * "true kill -9" claim.
 */
class DeviceOwnerManager(context: Context) {

    private val appContext = context.applicationContext
    private val devicePolicyManager =
        appContext.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
    private val adminComponent =
        ComponentName(appContext, ExitTimerDeviceAdminReceiver::class.java)

    enum class TerminationCapability {
        /** Device Owner is active; setPackagesSuspended is callable. */
        AUTHORIZED_SUSPEND_EVICT,

        /** Not Device Owner: no authorized hard-termination path exists on this install. */
        UNAVAILABLE
    }

    fun isDeviceOwner(): Boolean =
        devicePolicyManager.isDeviceOwnerApp(appContext.packageName)

    fun capability(): TerminationCapability =
        if (isDeviceOwner()) TerminationCapability.AUTHORIZED_SUSPEND_EVICT
        else TerminationCapability.UNAVAILABLE

    /**
     * ADB command the user must run (Windows, with the device connected and USB debugging
     * enabled, and NO accounts configured on the device — Device Owner provisioning fails
     * if any user account already exists):
     *
     *   adb shell dpm set-device-owner com.exittimer.app/.admin.ExitTimerDeviceAdminReceiver
     *
     * Returned here only for display in the UI; this class never attempts to run it itself.
     */
    fun provisioningCommand(): String =
        "adb shell dpm set-device-owner com.exittimer.app/.admin.ExitTimerDeviceAdminReceiver"

    /**
     * Executes one authorized suspend -> brief hold -> unsuspend cycle against [packageName].
     *
     * Returns true if the suspend call was accepted by the platform, false if this app is
     * not Device Owner (no fabricated fallback is performed — see class doc).
     */
    suspend fun hardStopAndReleaseForNextLaunch(
        packageName: String,
        releaseDelayMillis: Long = 1200L
    ): Boolean {
        if (!isDeviceOwner()) return false

        val rejected = devicePolicyManager.setPackagesSuspended(
            adminComponent,
            arrayOf(packageName),
            true
        )
        if (rejected?.contains(packageName) == true) {
            // Platform refused to suspend this package (e.g. it is itself a device-admin
            // package, or is otherwise protected). Do not claim success.
            return false
        }

        // Hold the suspension briefly so the foreground eviction is observed by the user,
        // then release it so the package is launchable again and the monitoring loop can
        // detect the next genuine reopen via UsageStatsManager.
        delay(releaseDelayMillis)

        devicePolicyManager.setPackagesSuspended(
            adminComponent,
            arrayOf(packageName),
            false
        )
        return true
    }

    fun isPackageProtectedFromSuspension(packageName: String): Boolean {
        // Device admin / device owner packages and core system packages cannot be
        // suspended by policy; surface this in the UI's "Protected application list"
        // rather than silently failing at countdown-zero.
        return packageName == appContext.packageName ||
            devicePolicyManager.isAdminActive(
                ComponentName(packageName, packageName)
            )
    }

    companion object {
        val MIN_SUPPORTED_SDK = Build.VERSION_CODES.O
    }
}
