package com.matar.batterylimiter

import android.content.Context

object Prefs {
    private fun sp(c: Context) = c.getSharedPreferences("prefs", Context.MODE_PRIVATE)

    fun limit(c: Context): Int = sp(c).getInt("limit", 85)
    fun setLimit(c: Context, v: Int) = sp(c).edit().putInt("limit", v).apply()

    fun enabled(c: Context): Boolean = sp(c).getBoolean("enabled", false)
    fun setEnabled(c: Context, v: Boolean) = sp(c).edit().putBoolean("enabled", v).apply()

    fun hibernate(c: Context): Boolean = sp(c).getBoolean("hibernate", false)
    fun setHibernate(c: Context, v: Boolean) = sp(c).edit().putBoolean("hibernate", v).apply()
}
