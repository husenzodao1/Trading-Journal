package com.journal.app.data.auth

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.journal.app.BuildConfig
import com.journal.app.i18n.tr
import dagger.hilt.android.qualifiers.ApplicationContext
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
data class AuthConfig(
    val mode: String = "owner",
    @SerialName("google_client_id") val googleClientId: String? = null,
    @SerialName("supabase_url") val supabaseUrl: String? = null,
    @SerialName("supabase_anon_key") val anonKey: String? = null,
)

@Serializable
private data class TokenResp(
    @SerialName("access_token") val accessToken: String,
    @SerialName("refresh_token") val refreshToken: String,
    @SerialName("expires_at") val expiresAt: Long? = null,
    @SerialName("expires_in") val expiresIn: Long? = null,
    val user: TokenUser? = null,
)
@Serializable private data class TokenUser(val email: String? = null)

class AuthException(message: String) : Exception(message)

/**
 * Sign-in: Google (Credential Manager → ID token → Supabase `grant_type=id_token` session).
 * Tokens live in app-private storage; refreshed automatically before they expire.
 * In owner mode (server AUTH_MODE=owner) the button simply opens the journal.
 */
@Singleton
class AuthStore @Inject constructor(@ApplicationContext private val ctx: Context, private val http: HttpClient, private val json: Json) {
    private val prefs = ctx.getSharedPreferences("tj_auth", Context.MODE_PRIVATE)
    private val lock = Mutex()
    private val base = BuildConfig.API_BASE_URL.trimEnd('/')

    var signedIn by mutableStateOf(prefs.getString("refresh", null) != null || prefs.getBoolean("owner_entered", false)); private set
    val email: String? get() = prefs.getString("email", null)

    suspend fun config(): AuthConfig {
        val r = http.get("$base/api/auth/config")
        if (!r.status.isSuccess()) throw AuthException(tr("Сервер недоступен"))
        return json.decodeFromString(AuthConfig.serializer(), r.bodyAsText()).also { prefs.edit().putString("cfg", json.encodeToString(AuthConfig.serializer(), it)).apply() }
    }
    private fun cachedConfig(): AuthConfig? = prefs.getString("cfg", null)?.let { runCatching { json.decodeFromString(AuthConfig.serializer(), it) }.getOrNull() }

    /** Whole sign-in flow; activity context is required by Credential Manager */
    suspend fun signIn(activity: Context) {
        val cfg = config()
        if (cfg.mode != "google") { prefs.edit().putBoolean("owner_entered", true).apply(); signedIn = true; return }
        val clientId = cfg.googleClientId ?: throw AuthException(tr("Google вход ещё не настроен на сервере"))
        val cm = CredentialManager.create(activity)
        val idToken = try {
            val req = GetCredentialRequest.Builder().addCredentialOption(GetGoogleIdOption.Builder().setFilterByAuthorizedAccounts(false).setServerClientId(clientId).setAutoSelectEnabled(true).build()).build()
            token(cm.getCredential(activity, req).credential)
        } catch (e: androidx.credentials.exceptions.NoCredentialException) {
            // No account offered by the bottom sheet → explicit «Sign in with Google» dialog
            val req = GetCredentialRequest.Builder().addCredentialOption(GetSignInWithGoogleOption.Builder(clientId).build()).build()
            token(cm.getCredential(activity, req).credential)
        }
        exchange(cfg, buildJsonObject { put("provider", "google"); put("id_token", idToken) }, "id_token")
    }

    private fun token(c: androidx.credentials.Credential): String {
        if (c is CustomCredential && c.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) return GoogleIdTokenCredential.createFrom(c.data).idToken
        throw AuthException(tr("Неподдерживаемый тип входа"))
    }

    private suspend fun exchange(cfg: AuthConfig, body: kotlinx.serialization.json.JsonObject, grant: String) {
        val url = cfg.supabaseUrl ?: throw AuthException(tr("Нет адреса Supabase"))
        val r = http.post("$url/auth/v1/token?grant_type=$grant") {
            header("apikey", cfg.anonKey ?: ""); contentType(ContentType.Application.Json); setBody(body.toString())
        }
        val text = r.bodyAsText()
        if (!r.status.isSuccess()) throw AuthException(if (grant == "refresh_token") tr("Сессия истекла — войдите снова") else tr("Вход не выполнен"))
        val t = json.decodeFromString(TokenResp.serializer(), text)
        val exp = t.expiresAt ?: (System.currentTimeMillis() / 1000 + (t.expiresIn ?: 3600))
        prefs.edit().putString("access", t.accessToken).putString("refresh", t.refreshToken).putLong("exp", exp).apply {
            t.user?.email?.let { putString("email", it) }
        }.apply()
        signedIn = true
    }

    /** Valid access token (refreshed if it expires within a minute); null in owner mode */
    suspend fun accessToken(): String? = lock.withLock {
        val refresh = prefs.getString("refresh", null) ?: return@withLock null
        val exp = prefs.getLong("exp", 0)
        if (exp - 60 > System.currentTimeMillis() / 1000) return@withLock prefs.getString("access", null)
        val cfg = cachedConfig() ?: runCatching { config() }.getOrNull() ?: return@withLock prefs.getString("access", null)
        runCatching { exchange(cfg, buildJsonObject { put("refresh_token", refresh) }, "refresh_token") }
            .onFailure { if (it is AuthException) signOut() }
        prefs.getString("access", null)
    }

    fun signOut() {
        prefs.edit().remove("access").remove("refresh").remove("exp").remove("email").putBoolean("owner_entered", false).apply()
        signedIn = false
    }
}
