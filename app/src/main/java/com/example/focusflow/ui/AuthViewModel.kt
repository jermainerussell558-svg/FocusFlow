package com.example.focusflow.ui

import android.app.Application
import android.content.Context
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.focusflow.R
import com.example.focusflow.sync.SyncManager
import com.google.android.gms.tasks.Task
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

// Turns a Google Play services Task into something a coroutine can wait for.
private suspend fun <T> Task<T>.awaitResult(): T = suspendCancellableCoroutine { cont ->
    addOnSuccessListener { cont.resume(it) }
    addOnFailureListener { cont.resumeWithException(it) }
}

// Holds the signed-in user for the whole app.
class AuthViewModel(app: Application) : AndroidViewModel(app) {
    private val auth = FirebaseAuth.getInstance()

    private val _user = MutableStateFlow(auth.currentUser)
    val user: StateFlow<FirebaseUser?> = _user

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message

    // Firebase tells us whenever the user signs in or out.
    private val listener = FirebaseAuth.AuthStateListener { _user.value = it.currentUser }
    init { auth.addAuthStateListener(listener) }
    override fun onCleared() { auth.removeAuthStateListener(listener) }

    fun signIn(activityContext: Context) {
        viewModelScope.launch {
            _busy.value = true
            _message.value = null
            try {
                // 1. Ask Android's Credential Manager to show the Google account picker.
                val option = GetGoogleIdOption.Builder()
                    .setServerClientId(activityContext.getString(R.string.default_web_client_id))
                    .setFilterByAuthorizedAccounts(false)
                    .build()
                val request = GetCredentialRequest.Builder().addCredentialOption(option).build()
                val result = CredentialManager.create(activityContext)
                    .getCredential(activityContext, request)

                // 2. Exchange the Google ID token for a Firebase sign-in.
                val credential = result.credential
                if (credential is CustomCredential &&
                    credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
                ) {
                    val idToken = GoogleIdTokenCredential.createFrom(credential.data).idToken
                    auth.signInWithCredential(GoogleAuthProvider.getCredential(idToken, null))
                        .awaitResult()
                    SyncManager.requestSync(activityContext)
                } else {
                    _message.value = activityContext.getString(R.string.auth_unexpected)
                }
            } catch (e: GetCredentialCancellationException) {
                _message.value = activityContext.getString(R.string.auth_cancelled)
            } catch (e: NoCredentialException) {
                _message.value = activityContext.getString(R.string.auth_no_account)
            } catch (e: Exception) {
                _message.value = activityContext.getString(R.string.auth_failed, e.localizedMessage ?: "")
            } finally {
                _busy.value = false
            }
        }
    }

    fun signOut(context: Context) {
        auth.signOut()
        viewModelScope.launch {
            // Also clear Android's saved credential state (recommended by the docs).
            runCatching { CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest()) }
        }
    }
}
