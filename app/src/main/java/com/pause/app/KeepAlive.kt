package com.pause.app

import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings

/**
 * Helps keep Pause alive when the phone's own task cleaner would otherwise close it.
 *
 * Pause's guard is an Accessibility service, which Android runs on its own. It does not need the app
 * to be open. What stops it on many phones is the maker's "clean up" / "auto-start" manager, which
 * force-stops an app when you swipe it out of Recents. Only the user can change those switches, so this
 * file just finds the right screen and explains what to tap.
 */
object KeepAlive {

    fun brand(): String {
        val s = (Build.MANUFACTURER + " " + Build.BRAND).lowercase()
        return when {
            s.contains("xiaomi") || s.contains("redmi") || s.contains("poco") -> "xiaomi"
            s.contains("oneplus") -> "oneplus"
            s.contains("oppo") || s.contains("realme") -> "oppo"
            s.contains("vivo") || s.contains("iqoo") -> "vivo"
            s.contains("samsung") -> "samsung"
            s.contains("huawei") || s.contains("honor") -> "huawei"
            s.contains("tecno") || s.contains("infinix") || s.contains("itel") || s.contains("transsion") -> "transsion"
            else -> "other"
        }
    }

    fun buttonLabel(): String = when (brand()) {
        "xiaomi" -> "Open Xiaomi / Redmi / POCO settings"
        "oneplus" -> "Open OnePlus settings"
        "oppo" -> "Open Oppo / Realme settings"
        "vivo" -> "Open Vivo / iQOO settings"
        "samsung" -> "Open Samsung battery settings"
        "huawei" -> "Open Huawei / Honor settings"
        "transsion" -> "Open Tecno / Infinix settings"
        else -> "Open Pause's app settings"
    }

    fun autostartTip(): String = when (brand()) {
        "xiaomi" -> "Turn on Autostart for Pause and keep Battery saver on No restrictions. Also open Other " +
            "permissions and allow “Display pop-up windows while running in the background”, or the " +
            "stop screen cannot open over Instagram. If the button opens the wrong page: Settings → " +
            "Apps → Manage apps → Pause."
        "oneplus" -> "Allow Auto-launch for Pause, and set Settings → Battery → Battery optimisation " +
            "→ Pause → Don't optimise."
        "oppo" -> "Allow auto-launch and background activity: Settings → Battery → App battery " +
            "management → Pause."
        "vivo" -> "Allow Autostart and High background power consumption for Pause: Settings → Battery " +
            "→ Background power consumption."
        "samsung" -> "Settings → Battery → Background usage limits → Never auto sleeping apps " +
            "→ add Pause. Also switch off “Put unused apps to sleep”."
        "huawei" -> "Settings → Battery → App launch → Pause → Manage manually, then allow " +
            "auto-launch, secondary launch and run in background."
        "transsion" -> "Allow Pause under Phone Master → Auto-start, and set its battery use to unrestricted."
        else -> "Open the app's Battery page and allow background activity / auto-start for Pause. " +
            "The names differ a little on every phone."
    }

    fun lockTip(): String = when (brand()) {
        "xiaomi" -> "Open Recents, long-press the Pause card, then tap the lock icon. A locked app is skipped " +
            "when you clear Recents."
        "samsung" -> "Open Recents, tap the Pause icon above its card, then choose Keep open."
        "oneplus", "oppo" -> "Open Recents, tap the ⋮ menu on the Pause card and choose Lock."
        "vivo" -> "Open Recents and long-press the Pause card (or pull it down) to lock it."
        "huawei" -> "Open Recents and pull the Pause card down to lock it."
        else -> "Open Recents and look for a lock, pin or “Keep open” option on the Pause card."
    }

    /** True if the system lists Pause as exempt from battery optimisation. */
    fun isBatteryUnrestricted(ctx: Context): Boolean {
        val pm = ctx.getSystemService(Context.POWER_SERVICE) as PowerManager
        return pm.isIgnoringBatteryOptimizations(ctx.packageName)
    }

    fun requestBatteryUnrestricted(a: Activity) {
        try {
            a.startActivity(
                Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:" + a.packageName))
            )
        } catch (e: Exception) {
            try {
                a.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            } catch (e2: Exception) {
                openAppInfo(a)
            }
        }
    }

    /**
     * Tries the maker's auto-start / background screen. Returns true if one opened. If none did, it opens
     * Pause's normal App info page instead and returns false.
     */
    fun openAutostart(a: Activity): Boolean {
        for (i in candidates(a)) {
            try {
                a.startActivity(i)
                return true
            } catch (e: Exception) {
            }
        }
        openAppInfo(a)
        return false
    }

    fun openAppInfo(a: Activity) {
        try {
            a.startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + a.packageName))
            )
        } catch (e: Exception) {
        }
    }

    private fun candidates(a: Activity): List<Intent> {
        val out = ArrayList<Intent>()

        fun comp(pkg: String, cls: String) {
            val i = Intent()
            i.component = ComponentName(pkg, cls)
            out.add(i)
        }

        when (brand()) {
            "xiaomi" -> {
                val perm = Intent("miui.intent.action.APP_PERM_EDITOR")
                perm.setClassName("com.miui.securitycenter", "com.miui.permcenter.permissions.PermissionsEditorActivity")
                perm.putExtra("extra_pkgname", a.packageName)
                out.add(perm)
                comp("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity")
            }
            "oppo" -> {
                comp("com.coloros.safecenter", "com.coloros.safecenter.permission.startup.StartupAppListActivity")
                comp("com.oppo.safe", "com.oppo.safe.permission.startup.StartupAppListActivity")
                comp("com.coloros.safecenter", "com.coloros.safecenter.startupapp.StartupAppListActivity")
            }
            "oneplus" -> {
                comp("com.oneplus.security", "com.oneplus.security.chainlaunch.view.ChainLaunchAppListActivity")
            }
            "vivo" -> {
                comp("com.vivo.permissionmanager", "com.vivo.permissionmanager.activity.BgStartUpManagerActivity")
                comp("com.iqoo.secure", "com.iqoo.secure.ui.phoneoptimize.AddWhiteListActivity")
            }
            "samsung" -> {
                comp("com.samsung.android.lool", "com.samsung.android.sm.ui.battery.BatteryActivity")
                comp("com.samsung.android.lool", "com.samsung.android.sm.battery.ui.BatteryActivity")
            }
            "huawei" -> {
                comp("com.huawei.systemmanager", "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity")
                comp("com.huawei.systemmanager", "com.huawei.systemmanager.optimize.process.ProtectActivity")
            }
            "transsion" -> {
                comp("com.transsion.phonemaster", "com.cyin.himgr.autostart.AutoStartActivity")
            }
        }

        for (i in out) i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return out
    }
}
