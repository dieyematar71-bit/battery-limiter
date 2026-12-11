package com.matar.batterylimiter

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context

/**
 * Filet de sécurité : si le système (ou un nettoyeur de type Phone Master) a arrêté
 * le service, cette tâche périodique tente de le relancer. Elle ne peut pas agir si
 * l'application a été « forcée à s'arrêter » : seule la liste blanche du nettoyeur
 * ou l'ouverture de l'application permet alors de repartir.
 */
class WatchdogJob : JobService() {
    override fun onStartJob(params: JobParameters): Boolean {
        if (Prefs.enabled(this) && !ChargeService.running) {
            try {
                ChargeService.start(applicationContext)
            } catch (e: Exception) {
                // Démarrage en arrière-plan refusé par le système : on réessaiera.
            }
        }
        return false
    }

    override fun onStopJob(params: JobParameters?): Boolean = false
}

object Watchdog {
    private const val ID_PERIODIC = 100
    private const val ID_CHARGING = 101
    private const val PERIOD_MS = 15 * 60 * 1000L

    fun schedule(c: Context) {
        val js = c.getSystemService(JobScheduler::class.java) ?: return
        val cn = ComponentName(c, WatchdogJob::class.java)
        try {
            if (js.getPendingJob(ID_PERIODIC) == null) {
                js.schedule(
                    JobInfo.Builder(ID_PERIODIC, cn)
                        .setPeriodic(PERIOD_MS)
                        .setPersisted(true)
                        .build()
                )
            }
            if (js.getPendingJob(ID_CHARGING) == null) {
                js.schedule(
                    JobInfo.Builder(ID_CHARGING, cn)
                        .setPeriodic(PERIOD_MS)
                        .setRequiresCharging(true)
                        .setPersisted(true)
                        .build()
                )
            }
        } catch (e: Exception) {
            // Planification refusée : sans conséquence sur le reste de l'application.
        }
    }

    fun cancel(c: Context) {
        val js = c.getSystemService(JobScheduler::class.java) ?: return
        js.cancel(ID_PERIODIC)
        js.cancel(ID_CHARGING)
    }
}
