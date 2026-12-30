package ci.kalyno.app.data.auth

import android.content.Context
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Session Supabase obtenue après la connexion Google. */
data class AuthSession(
    val accessToken: String,
    val refreshToken: String,
    val expiresAtMillis: Long,
    val userId: String,
    val email: String?,
    val name: String?
)

/** Stockage local de la session, du choix d'inscription et des repères de synchronisation. */
class AuthStore(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences("kalyno_auth", Context.MODE_PRIVATE)

    fun isSignedIn(): Boolean =
        prefs.getString(KEY_USER_ID, null) != null && prefs.getString(KEY_REFRESH_TOKEN, null) != null

    fun userId(): String? = prefs.getString(KEY_USER_ID, null)

    fun userName(): String? = prefs.getString(KEY_NAME, null)

    fun userEmail(): String? = prefs.getString(KEY_EMAIL, null)

    /** Session complète, ou null si l'élève n'est pas connecté. */
    fun session(): AuthSession? {
        val userId = prefs.getString(KEY_USER_ID, null) ?: return null
        val access = secret(KEY_ACCESS_TOKEN) ?: return null
        val refresh = secret(KEY_REFRESH_TOKEN) ?: return null
        return AuthSession(
            accessToken = access,
            refreshToken = refresh,
            expiresAtMillis = prefs.getLong(KEY_EXPIRES_AT, 0L),
            userId = userId,
            email = prefs.getString(KEY_EMAIL, null),
            name = prefs.getString(KEY_NAME, null)
        )
    }

    /**
     * Jeton relu et déchiffré. Un ancien jeton encore en clair est relu tel quel puis rechiffré aussitôt
     * (migration silencieuse) ; un jeton chiffré illisible donne null : l'élève est considéré déconnecté.
     */
    private fun secret(key: String): String? {
        val stored = prefs.getString(key, null) ?: return null
        val plain = TokenCipher.reveal(stored) ?: return null
        if (!TokenCipher.isEncrypted(stored)) {
            val encrypted = TokenCipher.protect(plain)
            if (TokenCipher.isEncrypted(encrypted)) prefs.edit().putString(key, encrypted).apply()
        }
        return plain
    }

    /**
     * Vrai si les données de ce téléphone appartiennent à un autre compte. Le propriétaire survit à la
     * déconnexion et à l'expiration de session, pour ne jamais verser sa progression dans un autre compte.
     */
    fun holdsDataOfAnotherAccount(userId: String): Boolean {
        val owner = prefs.getString(KEY_OWNER, null) ?: prefs.getString(KEY_USER_ID, null)
        return owner != null && owner != userId
    }

    /** Écrit tout de suite sur le disque (avant l'arrêt du processus). */
    fun flush() {
        prefs.edit().commit()
    }

    fun saveSession(session: AuthSession) {
        val editor = prefs.edit().putString(KEY_OWNER, session.userId)
        // Un autre compte se connecte : les repères de synchronisation de l'ancien ne valent plus
        if (prefs.getString(KEY_USER_ID, null) != session.userId) {
            editor.remove(KEY_LAST_PUSH).remove(KEY_LAST_PULL).remove(KEY_PROFILE_SIGNATURE)
                .remove(KEY_LOG_PUSH_ID).remove(KEY_LOG_PULL_AT)
        }
        editor
            .putString(KEY_USER_ID, session.userId)
            .putString(KEY_EMAIL, session.email)
            .putString(KEY_NAME, session.name)
            .putString(KEY_ACCESS_TOKEN, TokenCipher.protect(session.accessToken))
            .putString(KEY_REFRESH_TOKEN, TokenCipher.protect(session.refreshToken))
            .putLong(KEY_EXPIRES_AT, session.expiresAtMillis)
            .apply()
    }

    /**
     * Point unique de renouvellement : un seul appel à la fois, car chaque jeton de renouvellement ne sert qu'une fois.
     * Si le serveur ne reconnaît plus le jeton, les jetons sont effacés et l'app redemande la connexion
     * (la progression locale et les repères de synchronisation sont conservés).
     */
    suspend fun refreshSession(staleAccessToken: String): AuthSession = refreshLock.withLock {
        val current = session() ?: throw AuthException("Reconnecte-toi à ton compte.", sessionRevoked = true)
        // Un autre appel a déjà renouvelé la session pendant l'attente
        if (current.accessToken != staleAccessToken) return@withLock current
        try {
            SupabaseAuthApi().refresh(current.refreshToken).also { saveSession(it) }
        } catch (e: AuthException) {
            if (e.sessionRevoked) {
                prefs.edit().remove(KEY_ACCESS_TOKEN).remove(KEY_REFRESH_TOKEN).remove(KEY_EXPIRES_AT).apply()
                expired.tryEmit(Unit)
            }
            throw e
        }
    }

    /** Déconnexion : efface la session, garde le choix d'inscription déjà fait. */
    fun signOut() {
        val owner = prefs.getString(KEY_OWNER, null) ?: prefs.getString(KEY_USER_ID, null)
        prefs.edit()
            .putString(KEY_OWNER, owner)
            .remove(KEY_USER_ID)
            .remove(KEY_EMAIL)
            .remove(KEY_NAME)
            .remove(KEY_ACCESS_TOKEN)
            .remove(KEY_REFRESH_TOKEN)
            .remove(KEY_EXPIRES_AT)
            .remove(KEY_LAST_PUSH)
            .remove(KEY_LAST_PULL)
            .remove(KEY_PROFILE_SIGNATURE)
            .remove(KEY_LOG_PUSH_ID)
            .remove(KEY_LOG_PULL_AT)
            .apply()
    }

    // ----- Repères de synchronisation cloud -----

    fun lastPushAt(): Long = prefs.getLong(KEY_LAST_PUSH, 0L)

    fun setLastPushAt(value: Long) {
        prefs.edit().putLong(KEY_LAST_PUSH, value).apply()
    }

    fun lastPullAt(): Long = prefs.getLong(KEY_LAST_PULL, 0L)

    fun setLastPullAt(value: Long) {
        prefs.edit().putLong(KEY_LAST_PULL, value).apply()
    }

    /** Dernier identifiant local d'historique déjà envoyé au cloud. */
    fun lastLogPushId(): Long = prefs.getLong(KEY_LOG_PUSH_ID, 0L)

    fun setLastLogPushId(value: Long) {
        prefs.edit().putLong(KEY_LOG_PUSH_ID, value).apply()
    }

    /** Instant de la dernière révision récupérée depuis le cloud. */
    fun lastLogPullAt(): Long = prefs.getLong(KEY_LOG_PULL_AT, 0L)

    fun setLastLogPullAt(value: Long) {
        prefs.edit().putLong(KEY_LOG_PULL_AT, value).apply()
    }

    fun profileSignature(): String? = prefs.getString(KEY_PROFILE_SIGNATURE, null)

    fun setProfileSignature(value: String) {
        prefs.edit().putString(KEY_PROFILE_SIGNATURE, value).apply()
    }

    companion object {
        private val refreshLock = Mutex()
        private val expired = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

        /** Émis quand la session enregistrée est refusée définitivement par le serveur. */
        val sessionExpired = expired.asSharedFlow()

        private const val KEY_USER_ID = "user_id"
        private const val KEY_OWNER = "data_owner"
        private const val KEY_EMAIL = "email"
        private const val KEY_NAME = "name"
        private const val KEY_ACCESS_TOKEN = "access_token"
        private const val KEY_REFRESH_TOKEN = "refresh_token"
        private const val KEY_EXPIRES_AT = "expires_at"
        private const val KEY_LAST_PUSH = "sync_last_push"
        private const val KEY_LAST_PULL = "sync_last_pull"
        private const val KEY_PROFILE_SIGNATURE = "sync_profile_signature"
        private const val KEY_LOG_PUSH_ID = "sync_log_push_id"
        private const val KEY_LOG_PULL_AT = "sync_log_pull_at"
    }
}
