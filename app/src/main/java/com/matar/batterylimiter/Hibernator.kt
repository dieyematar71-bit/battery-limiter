package com.matar.batterylimiter

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo

/**
 * « Hibernation » des applications installées par l'utilisateur : demande au système
 * d'arrêter leurs processus en arrière-plan pour réduire l'activité pendant la charge.
 * Limites d'Android : seuls les processus d'arrière-plan sont arrêtés, les applications
 * ne sont pas désactivées et peuvent se relancer (notifications push, alarmes).
 */
object Hibernator {
    /** Retourne le nombre d'applications auxquelles la demande a été envoyée. */
    fun run(ctx: Context): Int {
        val pm = ctx.packageManager
        val am = ctx.getSystemService(ActivityManager::class.java) ?: return 0
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        @Suppress("DEPRECATION")
        val packages = pm.queryIntentActivities(launcher, 0)
            .map { it.activityInfo.packageName }
            .toSet()

        var count = 0
        for (pkg in packages) {
            if (pkg == ctx.packageName) continue
            val info = try {
                pm.getApplicationInfo(pkg, 0)
            } catch (e: Exception) {
                continue
            }
            if (info.flags and ApplicationInfo.FLAG_SYSTEM != 0) continue
            am.killBackgroundProcesses(pkg)
            count++
        }
        return count
    }
}
