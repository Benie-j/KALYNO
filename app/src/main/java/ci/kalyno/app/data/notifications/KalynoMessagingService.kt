package ci.kalyno.app.data.notifications

import android.content.Context
import android.util.Log
import ci.kalyno.app.data.dashboard.KalynoDatabase
import ci.kalyno.app.data.dashboard.StudentId
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Reçoit les notifications push envoyées par le serveur (fonction Supabase notify-content) dès qu'une
 * nouveauté est publiée : nouvelle leçon, nouvelles cartes, nouvelle annonce « À la une ».
 *
 * Les messages ne contiennent que des données : c'est l'appli qui compose le texte, ce qui lui permet
 * de savoir si la leçon est déjà terminée (alors les cartes sont dans le Dojo) et d'ouvrir le bon écran.
 */
class KalynoMessagingService : FirebaseMessagingService() {

    override fun onNewToken(token: String) {
        // Les abonnements aux sujets suivent l'appareil ; on les vérifie simplement
        PushSetup.sync(applicationContext)
    }

    override fun onMessageReceived(message: RemoteMessage) {
        val context = applicationContext
        val data = message.data
        Log.i("KalynoPush", "Push reçu : $data")
        ContentWatcher.createChannel(context)
        ci.kalyno.app.data.ContentSync.enqueue(context)

        when (data["type"]) {
            "lesson" -> ContentNotifications.lesson(context, data["lessonId"].orEmpty(), data["lessonTitle"].orEmpty())
            "cards" -> ContentNotifications.cards(context, data["lessonId"].orEmpty(), data["lessonTitle"].orEmpty())
            "banner" -> ContentNotifications.banner(context, data["bannerTitle"].orEmpty())
        }
    }
}

/** Textes et envoi des notifications de nouveautés reçues par push. */
internal object ContentNotifications {

    private const val ID_LESSON = 4103
    private const val ID_CARDS = 4104
    private const val ID_BANNER = 4105
    private const val LOOKUP_TIMEOUT_MS = 3_000L

    fun lesson(context: Context, lessonId: String, title: String) {
        val name = title.ifBlank { "Nouvelle leçon" }
        StudyReminders.post(
            context, ID_LESSON, ContentWatcher.CHANNEL,
            title = "Nouvelle leçon disponible",
            text = "« $name » vient d'être publiée. Viens la découvrir !",
            target = NotificationTarget.lesson(lessonId)
        )
    }

    fun cards(context: Context, lessonId: String, title: String) {
        // Lecture locale seulement, mais le thread du service push ne doit jamais rester bloqué :
        // au-delà de 3 s (ou en cas d'erreur), on notifie comme si la leçon n'était pas encore dans le Dojo.
        val completed = runCatching {
            runBlocking(Dispatchers.IO) {
                withTimeoutOrNull(LOOKUP_TIMEOUT_MS) {
                    KalynoDatabase.get(context).lessonProgressDao().completedLessonIds(StudentId.get(context))
                }
            }
        }.getOrNull().orEmpty()
        val inDojo = lessonId in completed
        val name = title.ifBlank { "ta leçon" }
        StudyReminders.post(
            context, ID_CARDS, ContentWatcher.CHANNEL,
            title = "Nouvelles cartes disponibles",
            text = if (inDojo) "Dans le Dojo · $name" else "Dans la leçon « $name »",
            target = if (inDojo) NotificationTarget.dojo() else NotificationTarget.lesson(lessonId)
        )
    }

    fun banner(context: Context, title: String) {
        StudyReminders.post(
            context, ID_BANNER, ContentWatcher.CHANNEL,
            title = "À la une sur KALYNO",
            text = title.ifBlank { "Une nouvelle annonce t'attend" },
            target = NotificationTarget.explorer()
        )
    }
}
