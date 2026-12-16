package com.gidelim.app.data.remote

import android.content.Context
import android.util.Log
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import java.security.MessageDigest
import java.util.UUID

// Google Cloud'daki "Web application" OAuth istemcisinin kimliği (Supabase'deki Google ayarıyla aynı).
// Gizli bir bilgi değildir; uygulamanın içinde durması normaldir.
private const val GOOGLE_WEB_CLIENT_ID = "699159160589-g7e29ti73mhgcucsqvts1aubfp19q426.apps.googleusercontent.com"

sealed interface GoogleIdResult {
    data class Success(val idToken: String, val rawNonce: String) : GoogleIdResult
    data object Cancelled : GoogleIdResult   // kullanıcı hesap seçiciyi kapattı
    data object NoAccount : GoogleIdResult   // telefonda Google hesabı yok
    data object Failed : GoogleIdResult
}

// Telefonun Google hesap seçicisini açar, seçilen hesabın kimlik jetonunu döndürür.
// Jetona tek seferlik bir değerin (nonce) SHA-256 özeti konur; Supabase değerin kendisiyle karşılaştırır.
suspend fun requestGoogleIdToken(context: Context): GoogleIdResult {
    val rawNonce = UUID.randomUUID().toString()
    val hashedNonce = MessageDigest.getInstance("SHA-256")
        .digest(rawNonce.toByteArray())
        .joinToString("") { "%02x".format(it) }
    val option = GetSignInWithGoogleOption.Builder(GOOGLE_WEB_CLIENT_ID)
        .setNonce(hashedNonce)
        .build()
    val request = GetCredentialRequest.Builder().addCredentialOption(option).build()
    return try {
        val credential = CredentialManager.create(context).getCredential(context, request).credential
        if (credential is CustomCredential && credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
            GoogleIdResult.Success(GoogleIdTokenCredential.createFrom(credential.data).idToken, rawNonce)
        } else {
            GoogleIdResult.Failed
        }
    } catch (e: GetCredentialCancellationException) {
        GoogleIdResult.Cancelled
    } catch (e: NoCredentialException) {
        GoogleIdResult.NoAccount
    } catch (e: Exception) {
        if (e is kotlin.coroutines.cancellation.CancellationException) throw e
        Log.w("Gidelim", "Google ile giriş başarısız", e)
        GoogleIdResult.Failed
    }
}
