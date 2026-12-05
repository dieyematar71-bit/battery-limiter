package com.matar.batterylimiter

import android.Manifest
import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import android.graphics.Typeface

class MainActivity : Activity() {

    private lateinit var status: TextView
    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) = refresh(i)
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(buildUi())
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }
    }

    override fun onStart() {
        super.onStart()
        registerReceiver(receiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED))?.let { refresh(it) }
    }

    override fun onStop() {
        unregisterReceiver(receiver)
        super.onStop()
    }

    private fun refresh(i: Intent) {
        val level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
        val plugged = i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
        val pct = if (level >= 0 && scale > 0) level * 100 / scale else 0
        status.text = "Batterie : $pct %\nÉtat : " + if (plugged) "branché" else "sur batterie"
    }

    private fun buildUi(): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(32), dp(20), dp(20))
        }

        root.addView(TextView(this).apply {
            text = "Limiteur de charge"
            textSize = 26f
            setTypeface(typeface, Typeface.BOLD)
        })

        status = TextView(this).apply {
            textSize = 18f
            setPadding(0, dp(16), 0, dp(16))
        }
        root.addView(status)

        val limitLabel = TextView(this).apply {
            textSize = 16f
            text = "Limite : ${Prefs.limit(this@MainActivity)} %"
        }
        root.addView(limitLabel)

        val seek = SeekBar(this).apply {
            min = 50
            max = 100
            progress = Prefs.limit(this@MainActivity)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar, p: Int, fromUser: Boolean) {
                    limitLabel.text = "Limite : $p %"
                }
                override fun onStartTrackingTouch(s: SeekBar) {}
                override fun onStopTrackingTouch(s: SeekBar) {
                    Prefs.setLimit(this@MainActivity, s.progress)
                    if (Prefs.enabled(this@MainActivity)) ChargeService.start(this@MainActivity)
                }
            })
        }
        root.addView(seek)

        val monitor = Switch(this).apply {
            text = "Activer la surveillance"
            textSize = 16f
            isChecked = Prefs.enabled(this@MainActivity)
            setPadding(0, dp(20), 0, dp(8))
            setOnCheckedChangeListener { _, on ->
                Prefs.setEnabled(this@MainActivity, on)
                if (on) ChargeService.start(this@MainActivity) else ChargeService.stop(this@MainActivity)
            }
        }
        root.addView(monitor)

        val rootSwitch = Switch(this).apply {
            text = "Mode root (expérimental : coupe réellement la charge)"
            textSize = 14f
            isChecked = Prefs.root(this@MainActivity)
            setPadding(0, dp(8), 0, dp(8))
            setOnCheckedChangeListener { _, on ->
                Prefs.setRoot(this@MainActivity, on)
                if (Prefs.enabled(this@MainActivity)) ChargeService.start(this@MainActivity)
            }
        }
        root.addView(rootSwitch)

        root.addView(TextView(this).apply {
            textSize = 14f
            setPadding(0, dp(16), 0, dp(16))
            text = "Sans root, Android interdit à une application d'arrêter la charge : " +
                "l'application déclenche une alarme et une notification dès que la limite " +
                "est atteinte, pour que vous débranchiez le chargeur. L'alarme s'arrête " +
                "au débranchement."
        })

        root.addView(Button(this).apply {
            text = "Désactiver l'optimisation de batterie"
            setOnClickListener {
                startActivity(
                    Intent(
                        Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                        Uri.parse("package:$packageName")
                    )
                )
            }
        })

        return ScrollView(this).apply { addView(root) }
    }
}
