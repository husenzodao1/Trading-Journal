package com.journal.app.data.repo

import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.providers.builtin.Email
import io.github.jan.supabase.auth.status.SessionStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

enum class AuthState { Loading, SignedOut, SignedIn }

@Singleton
class AuthRepository @Inject constructor(private val supabase: SupabaseClient) {
    val state: Flow<AuthState> = supabase.auth.sessionStatus.map {
        when (it) {
            is SessionStatus.Authenticated -> AuthState.SignedIn
            is SessionStatus.Initializing -> AuthState.Loading
            else -> AuthState.SignedOut
        }
    }
    fun userId(): String? = supabase.auth.currentUserOrNull()?.id

    suspend fun signIn(email: String, password: String) = supabase.auth.signInWith(Email) { this.email = email; this.password = password }
    suspend fun signUp(email: String, password: String) = supabase.auth.signUpWith(Email) { this.email = email; this.password = password }
    suspend fun signOut() = supabase.auth.signOut()

    fun message(e: Throwable): String {
        val m = e.message.orEmpty()
        return when {
            "Invalid login credentials" in m -> "Почта ё рамз нодуруст аст"
            "already registered" in m -> "Ин почта аллакай сабт шудааст"
            "Email not confirmed" in m -> "Почтаро тасдиқ кунед"
            else -> "Хатогӣ рух дод. Шабакаро санҷед"
        }
    }
}
