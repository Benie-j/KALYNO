package ci.kalyno.app.data.notifications

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Build
import android.util.Log
import androidx.compose.runtime.mutableStateOf
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import ci.kalyno.app.R
import ci.kalyno.app.data.AppPrefs
import ci.kalyno.app.data.StreakLogic
import ci.kalyno.app.data.StreakStore
import ci.kalyno.app.data.widget.KalynoWidget
import ci.kalyno.app.data.dashboard.DashboardRepository
import ci.kalyno.app.data.dashboard.MissionStatus
import ci.kalyno.app.data.dashboard.StudentId
import kotlinx.coroutines.CancellationException
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.concurrent.TimeUnit

/**
 * Rappels système (l'appli peut être fermée) : cartes à découvrir dans le Dojo et révisions urgentes FSRS.
 *
 * Une tâche WorkManager périodique (survit au redémarrage du téléphone) relance le calcul du tableau de bord
 * ([DashboardRepository.load]) : les chiffres notifiés sont donc exactement ceux que l'élève verra dans le Dojo.
 * Anti-spam : une notification de chaque type par jour au maximum, et aucune la nuit.
 */
object StudyReminders {

    private const val WORK_NAME = "kalyno-study-reminders"
    private const val PERIOD_HOURS = 3L

    internal const val EXTRA_OPEN_DOJO = "ci.kalyno.app.OPEN_DOJO"

    /** Destination demandée quand l'élève touche une notification ; MainScreen l'ouvre puis la remet à null. */
    val pendingTarget = mutableStateOf<NotificationTarget.Target?>(null)

    internal const val CHANNEL_URGENT = "kalyno_urgent_reviews"
    internal const val CHANNEL_DOJO = "kalyno_dojo_new_cards"
    internal const val CHANNEL_STREAK = "kalyno_streak_alert"
    internal const val CHANNEL_HABIT = "kalyno_habit_hour"
    internal const val ID_URGENT = 4101
    internal const val ID_DOJO = 4102
    internal const val ID_STREAK = 4103
    internal const val ID_HABIT = 4104
    internal const val KEY_HABIT = "habit"
    internal const val KEY_SLOT = "slot"
    internal const val KEY_OCCURRENCE = "occurrence"
    private const val HABIT_WORK = "kalyno-reminder-habit"
    private const val SLOT_PREFIX = "kalyno-slot"
    private const val HABIT_PREFIX = "kalyno-habit"
    private const val CATCHUP_PREFIX = "kalyno-catchup"
    private const val TAG_HABIT = "kalyno-habit-chain"

    /**
     * À `false` : plus de créneaux fixes (12 h 30, 17 h 30, 19 h 30, heure d'habitude). Un contrôle toutes les 15 minutes
     * (le minimum d'Android) annonce ce qui vient de devenir disponible : nouvelles révisions urgentes, nouvelles cartes du Dojo.
     */
    internal const val FIXED_SLOTS_ENABLED = false
    private const val AVAILABILITY_WORK = "kalyno-availability"
    private const val CHECK_EVERY_MINUTES = 15L

    /**
     * Interrupteur des limites d'envoi : heures de silence (21 h à 7 h), une notification de chaque type par jour,
     * fenêtre du soir de la série. À `false`, les rappels partent à toute heure et à chaque passage. Remettre `true` pour les rétablir.
     */
    internal const val LIMITS_ENABLED = false

    /** Heures de silence : de 21 h à 7 h (heure du téléphone), rien n'est envoyé (si [LIMITS_ENABLED]). */
    internal const val QUIET_FROM_HOUR = 21
    internal const val QUIET_UNTIL_HOUR = 7

    /** Heures d'envoi (heure du téléphone) : pause de midi et sortie des cours. Modifiable ici. */
    internal val SLOTS = listOf(LocalTime.of(12, 30), LocalTime.of(17, 30), LocalTime.of(19, 30))

    private const val OLD_WORK_NAME = "kalyno-study-reminders"
    internal const val TAG = "KalynoReminders"

    /**
     * À appeler au lancement de l'appli : programme la prochaine occurrence de chaque créneau. Sans effet si elle
     * l'est déjà. Chaque étape est isolée : un échec ailleurs ne doit jamais empêcher les rappels d'être programmés.
     */
    fun schedule(context: Context) {
        val app = context.applicationContext
        runCatching { createChannels(app) }
        runCatching { ContentWatcher.schedule(app) }
        runCatching { PushSetup.sync(app) }
        try {
            val manager = WorkManager.getInstance(app)
            cancelLegacyWork(manager)
            if (FIXED_SLOTS_ENABLED) {
                val now = LocalDateTime.now()
                SLOTS.forEach { slot ->
                    enqueueOccurrence(manager, slot, habit = false, occurrence = ReminderSchedule.nextOccurrence(slot, now))
                }
            } else {
                manager.cancelAllWorkByTag(TAG_HABIT) // plus de rappel à heure fixe
                val request = PeriodicWorkRequestBuilder<StudyReminderWorker>(CHECK_EVERY_MINUTES, TimeUnit.MINUTES)
                    .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 10, TimeUnit.MINUTES)
                    .build()
                manager.enqueueUniquePeriodicWork(AVAILABILITY_WORK, ExistingPeriodicWorkPolicy.KEEP, request)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Rappels non programmés : ${e.message}")
        }
        if (FIXED_SLOTS_ENABLED) scheduleHabit(app)
    }

    /** Anciennes tâches périodiques de 24 h (qui dérivaient) : retirées au profit des occurrences exactes. */
    private fun cancelLegacyWork(manager: WorkManager) {
        manager.cancelUniqueWork(OLD_WORK_NAME)
        manager.cancelUniqueWork(HABIT_WORK)
        SLOTS.forEach { manager.cancelUniqueWork("kalyno-reminder-${it.hour}h${it.minute}") }
    }

    /**
     * Programme UNE occurrence (créneau fixe ou heure habituelle). Son nom contient la date : la reprogrammer le même
     * jour est sans effet, et celle du lendemain ne se heurte jamais à l'exécution en cours.
     */
    private fun enqueueOccurrence(manager: WorkManager, slot: LocalTime, habit: Boolean, occurrence: LocalDateTime) {
        val builder = OneTimeWorkRequestBuilder<StudyReminderWorker>()
            .setInitialDelay(ReminderSchedule.delayMillis(LocalDateTime.now(), occurrence), TimeUnit.MILLISECONDS)
            .setInputData(
                workDataOf(
                    KEY_SLOT to slot.toString(),
                    KEY_OCCURRENCE to occurrence.toLocalDate().toString(),
                    KEY_HABIT to habit
                )
            )
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 10, TimeUnit.MINUTES)
        if (habit) builder.addTag(TAG_HABIT)
        val name = ReminderSchedule.workName(if (habit) HABIT_PREFIX else SLOT_PREFIX, slot, occurrence.toLocalDate())
        manager.enqueueUniqueWork(name, ExistingWorkPolicy.KEEP, builder.build())
    }

    /**
     * Appelé au tout début de chaque exécution : programme la suivante avant de faire quoi que ce soit d'autre.
     * Même si la suite échoue, est ignorée (silence, permission) ou arrive en retard, la chaîne ne se casse jamais.
     */
    internal fun chainNext(context: Context, slotText: String, habit: Boolean, occurrenceText: String?) {
        try {
            val app = context.applicationContext
            // Heure habituelle changée entre-temps : la nouvelle chaîne est déjà en place, on n'en continue pas deux
            if (habit && StudyHabitStore(app).scheduledAt != slotText) return
            val slot = LocalTime.parse(slotText)
            val current = occurrenceText?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
            val next = ReminderSchedule.nextAfterRun(slot, LocalDateTime.now(), current)
            enqueueOccurrence(WorkManager.getInstance(app), slot, habit, next)
        } catch (e: Exception) {
            Log.w(TAG, "Occurrence suivante non programmée : ${e.message}")
        }
    }

    /** Exécution tombée dans les heures de silence : une nouvelle chance à la fin du silence, le matin. */
    internal fun scheduleCatchUp(context: Context) {
        try {
            val now = LocalDateTime.now()
            val at = ReminderSchedule.catchUpAt(now, QUIET_UNTIL_HOUR)
            val request = OneTimeWorkRequestBuilder<StudyReminderWorker>()
                .setInitialDelay(ReminderSchedule.delayMillis(now, at), TimeUnit.MILLISECONDS)
                .build()
            WorkManager.getInstance(context.applicationContext)
                .enqueueUniqueWork("$CATCHUP_PREFIX-${at.toLocalDate()}", ExistingWorkPolicy.KEEP, request)
        } catch (e: Exception) {
            Log.w(TAG, "Rattrapage non programmé : ${e.message}")
        }
    }

    /**
     * Programme (ou déplace, ou retire) le rappel à l'heure habituelle de révision de l'élève. Appelable souvent :
     * la prochaine occurrence est reprogrammée à chaque appel (sans doublon), ce qui répare une chaîne interrompue.
     */
    fun scheduleHabit(context: Context) {
        if (!FIXED_SLOTS_ENABLED) return
        try {
            val app = context.applicationContext
            val store = StudyHabitStore(app)
            val wanted = store.reminderTime(SLOTS)
            val manager = WorkManager.getInstance(app)
            if (wanted?.toString() != store.scheduledAt) {
                manager.cancelAllWorkByTag(TAG_HABIT) // heure changée ou rappel retiré
                Log.i(TAG, "Rappel à l'heure habituelle : ${wanted ?: "aucun"}")
            }
            if (wanted != null) {
                enqueueOccurrence(manager, wanted, habit = true, occurrence = ReminderSchedule.nextOccurrence(wanted, LocalDateTime.now()))
            }
            store.scheduledAt = wanted?.toString()
        } catch (e: Exception) {
            Log.w(TAG, "Rappel à l'heure habituelle non programmé : ${e.message}")
        }
    }

    /** Millisecondes jusqu'à la prochaine occurrence de [slot] (aujourd'hui si pas encore passée, sinon demain). */
    internal fun delayUntil(slot: LocalTime, now: LocalDateTime = LocalDateTime.now()): Long =
        ReminderSchedule.delayMillis(now, ReminderSchedule.nextOccurrence(slot, now))

    internal fun createChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_URGENT, "Révisions urgentes", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Alerte quand des notions risquent d'être oubliées."
            }
        )
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_DOJO, "Nouvelles cartes du Dojo", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Alerte quand de nouvelles cartes t'attendent dans le Dojo."
            }
        )
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_STREAK, "Série en danger", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Rappel du soir quand ta série risque de s'arrêter."
            }
        )
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_HABIT, "Ton heure de révision", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Un rappel à l'heure où tu révises d'habitude."
            }
        )
    }

    internal fun canNotify(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) return false
        return NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    /** Vrai si l'élève a coupé ce type de notification dans les réglages d'Android (canal sur « Aucune »). */
    internal fun isChannelBlocked(context: Context, channel: String): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
        val manager = context.getSystemService(NotificationManager::class.java) ?: return false
        return manager.getNotificationChannel(channel)?.importance == NotificationManager.IMPORTANCE_NONE
    }

    internal fun isQuietHour(now: LocalTime = LocalTime.now()): Boolean =
        LIMITS_ENABLED && (now.hour >= QUIET_FROM_HOUR || now.hour < QUIET_UNTIL_HOUR)

    /** Logo KALYNO en couleurs, dessiné en image pour la grande icône de la notification. */
    private fun largeIcon(context: Context): Bitmap? {
        val drawable = ContextCompat.getDrawable(context, R.drawable.ic_notification_large) ?: return null
        val size = 192
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        drawable.setBounds(0, 0, size, size)
        drawable.draw(Canvas(bitmap))
        return bitmap
    }

    @SuppressLint("MissingPermission") // vérifié par canNotify() avant tout appel
    internal fun post(
        context: Context,
        id: Int,
        channel: String,
        title: String,
        text: String,
        target: NotificationTarget.Target = NotificationTarget.dojo()
    ): Boolean {
        if (!canNotify(context)) return false
        if (isChannelBlocked(context, channel)) {
            Log.w(TAG, "Canal « $channel » coupé dans les réglages d'Android : rien n'est envoyé")
            return false
        }
        val launch = context.packageManager.getLaunchIntentForPackage(context.packageName)
            ?.apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                NotificationTarget.putInto(this, target)
            }
        val tap = launch?.let {
            PendingIntent.getActivity(context, id, it, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        }
        val notification = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_notification)
            .setLargeIcon(largeIcon(context))
            .setColor(ContextCompat.getColor(context, R.color.kalyno_blue))
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setContentIntent(tap)
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(context).notify(id, notification)
        return true
    }
}

class StudyReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    private val state = context.applicationContext.getSharedPreferences("kalyno_reminders", Context.MODE_PRIVATE)

    override suspend fun doWork(): Result {
        val context = applicationContext
        val habit = inputData.getBoolean(StudyReminders.KEY_HABIT, false)

        // D'abord la prochaine occurrence : quoi qu'il arrive ensuite, la chaîne des rappels continue
        if (StudyReminders.FIXED_SLOTS_ENABLED) {
            inputData.getString(StudyReminders.KEY_SLOT)?.let {
                StudyReminders.chainNext(context, it, habit, inputData.getString(StudyReminders.KEY_OCCURRENCE))
            }
        }

        val levelId = AppPrefs(context).level
        if (levelId == null) {
            Log.i(StudyReminders.TAG, "Ignoré : classe pas encore choisie")
            ReminderDiagnostics.record(context, "classe pas encore choisie")
            return Result.success()
        }
        if (StudyReminders.isQuietHour()) {
            Log.i(StudyReminders.TAG, "Ignoré : heures de silence")
            if (!habit) StudyReminders.scheduleCatchUp(context) // une nouvelle chance à la fin du silence
            ReminderDiagnostics.record(context, "heures de silence : rattrapage prévu le matin")
            return Result.success()
        }
        if (!StudyReminders.canNotify(context)) {
            // Autorisation refusée : inutile de calculer, et surtout ne rien marquer comme « envoyé »
            Log.w(StudyReminders.TAG, "Ignoré : notifications non autorisées pour KALYNO")
            ReminderDiagnostics.record(context, "notifications refusées pour KALYNO dans les réglages d'Android")
            return Result.success()
        }

        // Rappel à l'heure habituelle de révision : une seule notification, rien d'autre ce passage-là
        if (habit) return runHabit(context)

        // ----- Série en danger (rappel du soir, indépendant du réseau) -----
        val streakStore = StreakStore(context)
        val dayNumber = StreakLogic.dayOf(System.currentTimeMillis())
        val streakNow = streakStore.current()
        val streakDone = streakStore.doneToday()
        if (streakDone) {
            NotificationManagerCompat.from(context).cancel(StudyReminders.ID_STREAK)
        } else if (StreakReminder.shouldRemind(
                streak = streakNow,
                doneToday = false,
                // Sans limites : le rappel reste possible après 20 h (jusqu'à minuit), mais une seule fois par jour
                hour = LocalTime.now().hour.let { if (!StudyReminders.LIMITS_ENABLED && it >= StreakReminder.FROM_HOUR) StreakReminder.FROM_HOUR else it },
                lastSentDay = state.getLong(KEY_STREAK_DAY, -1L),
                today = dayNumber
            )
        ) {
            StudyReminders.createChannels(context)
            val streakSent = StudyReminders.post(
                context = context,
                id = StudyReminders.ID_STREAK,
                channel = StudyReminders.CHANNEL_STREAK,
                title = "Ta série est en danger",
                text = StreakReminder.message(streakNow, streakStore.shields(), dayNumber)
            )
            if (streakSent) state.edit().putLong(KEY_STREAK_DAY, dayNumber).apply()
            Log.i(StudyReminders.TAG, "Série en danger : $streakNow jours, envoyée = $streakSent")
        }

        val snapshot = try {
            DashboardRepository(context).load(levelId, StudentId.get(context))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(StudyReminders.TAG, "Chargement impossible : ${e.message}")
            ReminderDiagnostics.record(context, "chargement impossible (${e.javaClass.simpleName}), tentative ${runAttemptCount + 1}")
            return if (runAttemptCount < MAX_ATTEMPTS) Result.retry() else Result.success()
        }

        StudyReminders.createChannels(context)
        val today = LocalDate.now().toEpochDay()
        val manager = NotificationManagerCompat.from(context)

        // ----- Révisions urgentes (cartes dues selon FSRS) -----
        val urgent = snapshot.urgentTotal
        KalynoWidget.saveUrgent(context, urgent)
        val lastUrgent = state.getInt(KEY_URGENT_COUNT, 0)
        if (urgent <= 0) {
            manager.cancel(StudyReminders.ID_URGENT) // plus rien d'urgent : on retire l'alerte périmée
            state.edit().putInt(KEY_URGENT_COUNT, 0).apply()
        } else if (
            // Sans créneaux fixes : on prévient dès que de nouvelles révisions deviennent urgentes (le compte augmente)
            if (StudyReminders.FIXED_SLOTS_ENABLED) (!StudyReminders.LIMITS_ENABLED || state.getLong(KEY_URGENT_DAY, -1L) != today)
            else urgent > lastUrgent
        ) {
            val topic = snapshot.urgentTopics.firstOrNull()?.label
            val urgentSent = StudyReminders.post(
                context = context,
                id = StudyReminders.ID_URGENT,
                channel = StudyReminders.CHANNEL_URGENT,
                title = "Révisions urgentes",
                text = buildString {
                    append(if (urgent == 1) "1 notion à sauver" else "$urgent notions à sauver")
                    append(" dans le Dojo")
                    if (topic != null) append(" · $topic")
                    append(". Quelques minutes suffisent pour la garder en tête !")
                }
            )
            // Marqué « fait » seulement si la notification est vraiment partie
            if (urgentSent) state.edit().putLong(KEY_URGENT_DAY, today).putInt(KEY_URGENT_COUNT, urgent).apply()
            Log.i(StudyReminders.TAG, "Révisions urgentes : $urgent, envoyée = $urgentSent")
        }

        // ----- Nouvelles cartes disponibles (mission du jour) -----
        val mission = snapshot.mission
        if (snapshot.missionStatus == MissionStatus.READY && mission != null && mission.items.isNotEmpty()) {
            val signature = mission.items.map { it.cardId }.hashCode()
            val alreadyKnown = state.getInt(KEY_NEW_SIGNATURE, 0) == signature
            if (!alreadyKnown && state.getLong(KEY_NEW_DAY, -1L) != today) {
                val count = mission.items.size
                val dojoSent = StudyReminders.post(
                    context = context,
                    id = StudyReminders.ID_DOJO,
                    channel = StudyReminders.CHANNEL_DOJO,
                    title = "Nouvelles cartes dans le Dojo",
                    text = (if (count == 1) "1 nouvelle carte t'attend" else "$count nouvelles cartes t'attendent") +
                        ". Lance ta mission du jour !"
                )
                if (dojoSent) state.edit().putLong(KEY_NEW_DAY, today).putInt(KEY_NEW_SIGNATURE, signature).apply()
                Log.i(StudyReminders.TAG, "Nouvelles cartes : $count, envoyée = $dojoSent")
            }
        } else {
            manager.cancel(StudyReminders.ID_DOJO)
        }
        // Des révisions ont été faites (le compte baisse) : la prochaine hausse sera de nouveau annoncée
        if (urgent in 1 until lastUrgent) state.edit().putInt(KEY_URGENT_COUNT, urgent).apply()

        ReminderDiagnostics.record(
            context,
            "révisions urgentes : $urgent" + when {
                urgent <= 0 -> " (rien à réviser)"
                state.getInt(KEY_URGENT_COUNT, 0) >= urgent && !StudyReminders.FIXED_SLOTS_ENABLED -> " (déjà annoncé)"
                state.getLong(KEY_URGENT_DAY, -1L) == today -> " (rappel du jour envoyé)"
                else -> " (rappel non envoyé)"
            }
        )
        return Result.success()
    }

    private fun runHabit(context: Context): Result {
        val store = StreakStore(context)
        val today = StreakLogic.dayOf(System.currentTimeMillis())
        if (store.doneToday()) {
            NotificationManagerCompat.from(context).cancel(StudyReminders.ID_HABIT)
            ReminderDiagnostics.record(context, "rappel d'habitude : déjà révisé aujourd'hui")
            return Result.success() // déjà révisé aujourd'hui : on ne dérange pas
        }
        if (state.getLong(KEY_HABIT_DAY, -1L) == today) return Result.success()
        StudyReminders.createChannels(context)
        val sent = StudyReminders.post(
            context = context,
            id = StudyReminders.ID_HABIT,
            channel = StudyReminders.CHANNEL_HABIT,
            title = StudyHabit.title(),
            text = StudyHabit.message(store.current(), today)
        )
        if (sent) state.edit().putLong(KEY_HABIT_DAY, today).apply()
        Log.i(StudyReminders.TAG, "Rappel à l'heure habituelle : envoyé = $sent")
        ReminderDiagnostics.record(context, "rappel d'habitude : " + if (sent) "envoyé" else "non envoyé")
        return Result.success()
    }

    private companion object {
        const val MAX_ATTEMPTS = 2
        const val KEY_URGENT_DAY = "urgent_day"
        const val KEY_URGENT_COUNT = "urgent_count"
        const val KEY_NEW_DAY = "new_cards_day"
        const val KEY_NEW_SIGNATURE = "new_cards_signature"
        const val KEY_STREAK_DAY = "streak_alert_day"
        const val KEY_HABIT_DAY = "habit_alert_day"
    }
}
