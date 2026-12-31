package ci.kalyno.app.data

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Télécharge les nouveautés de la classe de l'élève sans bloquer l'écran. */
object ContentSync {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null
    private var jobLevel: String? = null

    /** Ouverture ou retour dans l'appli. Renvoie la tâche en cours, pour l'attendre si besoin. */
    @Synchronized
    fun start(context: Context): Job? {
        val app = context.applicationContext
        val level = AppPrefs(app).level ?: return null
        job?.takeIf { it.isActive && jobLevel == level }?.let { return it }
        jobLevel = level
        return scope.launch { runCatching { ContentGate(app).load(level) } }.also { job = it }
    }

    /** Appli fermée (notification de nouveauté) : WorkManager attend le réseau puis télécharge. */
    fun enqueue(context: Context) {
        val work = OneTimeWorkRequestBuilder<ContentSyncWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        WorkManager.getInstance(context.applicationContext)
            .enqueueUniqueWork("kalyno-content-sync", ExistingWorkPolicy.APPEND_OR_REPLACE, work)
    }
}

class ContentSyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val level = AppPrefs(applicationContext).level ?: return Result.success()
        return try {
            ContentGate(applicationContext).load(level)
            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (runAttemptCount < 3) Result.retry() else Result.success()
        }
    }
}
