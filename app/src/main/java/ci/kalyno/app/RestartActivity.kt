package ci.kalyno.app

import android.app.Activity
import android.app.NotificationManager
import android.app.job.JobScheduler
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Process
import ci.kalyno.app.data.widget.KalynoWidgetProvider
import java.io.File
import kotlin.system.exitProcess

/**
 * Déconnexion : vit dans un processus à part pour arrêter l'appli, effacer toutes les données
 * du compte, puis rouvrir KALYNO sur le premier écran. (clearApplicationUserData() efface aussi,
 * mais ferme l'appli sans pouvoir la rouvrir.)
 */
class RestartActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // L'ancien processus est arrêté d'abord : plus rien ne peut réécrire les données
        val oldPid = intent.getIntExtra(EXTRA_PID, -1)
        if (oldPid > 0) Process.killProcess(oldPid)

        getSystemService(NotificationManager::class.java)?.cancelAll()
        getSystemService(JobScheduler::class.java)?.cancelAll()
        File(applicationInfo.dataDir).listFiles()
            ?.filterNot { it.name == "lib" }
            ?.forEach { it.deleteRecursively() }
        externalCacheDir?.deleteRecursively()
        getExternalFilesDir(null)?.deleteRecursively()

        // Le widget ne doit plus afficher les chiffres du compte précédent
        val ids = AppWidgetManager.getInstance(this)
            .getAppWidgetIds(ComponentName(this, KalynoWidgetProvider::class.java))
        if (ids.isNotEmpty()) {
            sendBroadcast(
                Intent(this, KalynoWidgetProvider::class.java)
                    .setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
            )
        }

        startActivity(
            Intent(this, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        )
        finish()
        exitProcess(0)
    }

    companion object {
        private const val EXTRA_PID = "old_pid"

        fun wipeAndRestart(context: Context) {
            context.startActivity(
                Intent(context, RestartActivity::class.java)
                    .putExtra(EXTRA_PID, Process.myPid())
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            )
        }
    }
}
