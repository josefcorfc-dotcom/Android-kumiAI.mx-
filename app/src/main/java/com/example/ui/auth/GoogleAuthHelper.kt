package com.example.ui.auth

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.example.R
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.Firebase
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

sealed interface GoogleSignInOutcome {
    data object Success : GoogleSignInOutcome
    data object Cancelled : GoogleSignInOutcome
    data class Error(val message: String) : GoogleSignInOutcome
}

internal tailrec fun Context?.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

suspend fun attemptAutoSignIn(context: Context) {
    val activity = context.findActivity() ?: return
    val webClientId = context.getString(R.string.default_web_client_id)
    if (webClientId.isBlank()) return

    val credentialManager = CredentialManager.create(activity)
    val googleIdOption = GetGoogleIdOption.Builder()
        .setFilterByAuthorizedAccounts(true)
        .setServerClientId(webClientId)
        .setAutoSelectEnabled(true)
        .build()

    val request = GetCredentialRequest.Builder()
        .addCredentialOption(googleIdOption)
        .build()

    try {
        val result = credentialManager.getCredential(activity, request)
        val credential = result.credential
        if (credential is CustomCredential &&
            credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
        ) {
            val googleToken = GoogleIdTokenCredential.createFrom(credential.data)
            val firebaseCred = GoogleAuthProvider.getCredential(googleToken.idToken, null)
            Firebase.auth.signInWithCredential(firebaseCred).await()
        }
    } catch (e: CancellationException) {
        throw e
    } catch (_: NoCredentialException) {
        // Expected on first launch before the user signs in explicitly
    } catch (_: GetCredentialCancellationException) {
        // User dismissed one-tap prompt; interactive button remains visible
    } catch (e: Exception) {
        Log.w("Auth", "Auto sign-in skipped", e)
    }
}

suspend fun signInWithGoogle(context: Context): GoogleSignInOutcome {
    val activity = context.findActivity()
        ?: return GoogleSignInOutcome.Error("No se pudo iniciar la sesión desde este contexto.")

    val webClientId = context.getString(R.string.default_web_client_id)
    if (webClientId.isBlank()) {
        return GoogleSignInOutcome.Error("Falta configurar el cliente Web de Google Sign-In.")
    }

    val credentialManager = CredentialManager.create(activity)
    val signInOption = GetSignInWithGoogleOption.Builder(webClientId)
        .build()

    val request = GetCredentialRequest.Builder()
        .addCredentialOption(signInOption)
        .build()

    return try {
        val result = credentialManager.getCredential(activity, request)
        val credential = result.credential
        if (credential is CustomCredential &&
            credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
        ) {
            val googleToken = GoogleIdTokenCredential.createFrom(credential.data)
            val firebaseCred = GoogleAuthProvider.getCredential(googleToken.idToken, null)
            Firebase.auth.signInWithCredential(firebaseCred).await()
            GoogleSignInOutcome.Success
        } else {
            GoogleSignInOutcome.Error("Credencial de Google no reconocida.")
        }
    } catch (e: GetCredentialCancellationException) {
        Log.w("Auth", "Inicio de sesión con Google cancelado por el usuario", e)
        GoogleSignInOutcome.Cancelled
    } catch (e: CancellationException) {
        throw e
    } catch (e: GetCredentialException) {
        Log.e("Auth", "Error de Credential Manager al iniciar sesión", e)
        GoogleSignInOutcome.Error(
            e.errorMessage?.toString()
                ?: "No se pudo completar el inicio de sesión con Google. Verifica tu conexión."
        )
    } catch (e: Exception) {
        Log.e("Auth", "Error inesperado de autenticación con Google", e)
        GoogleSignInOutcome.Error(
            e.localizedMessage ?: "Error al autenticar con Firebase."
        )
    }
}

suspend fun signOutGoogle(context: Context) {
    withContext(NonCancellable) {
        try {
            val credentialManager = CredentialManager.create(context.applicationContext)
            credentialManager.clearCredentialState(ClearCredentialStateRequest())
        } catch (e: Exception) {
            Log.w("Auth", "clearCredentialState falló al cerrar sesión", e)
        } finally {
            Firebase.auth.signOut()
        }
    }
}
