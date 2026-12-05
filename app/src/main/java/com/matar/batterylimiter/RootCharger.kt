package com.matar.batterylimiter

/**
 * Mode expérimental (téléphone rooté uniquement) : tente de couper / rétablir
 * la charge en écrivant dans le noyau. Les chemins varient selon les appareils ;
 * rien ne garantit qu'un d'entre eux existe sur le Camon 20.
 */
object RootCharger {
    private class Target(val path: String, val on: String, val off: String)

    private val targets = listOf(
        Target("/sys/class/power_supply/battery/input_suspend", "0", "1"),
        Target("/sys/class/power_supply/battery/charging_enabled", "1", "0"),
        Target("/sys/class/power_supply/battery/battery_charging_enabled", "1", "0"),
        Target("/sys/devices/platform/mt-battery/disable_charger", "0", "1"),
    )

    /** Retourne true si une commande a réellement été appliquée. */
    fun setCharging(enable: Boolean): Boolean {
        for (t in targets) {
            val v = if (enable) t.on else t.off
            val out = runSu("if [ -e '${t.path}' ]; then echo $v > '${t.path}' && echo OK; fi")
            if (out.contains("OK")) return true
        }
        return false
    }

    private fun runSu(cmd: String): String = try {
        val p = Runtime.getRuntime().exec(arrayOf("su", "-c", cmd))
        val o = p.inputStream.bufferedReader().readText()
        p.waitFor()
        o
    } catch (e: Exception) {
        ""
    }
}
