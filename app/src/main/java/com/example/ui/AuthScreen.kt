package com.example.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.SystemClock
import android.util.Log
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Login
import androidx.compose.material.icons.outlined.OpenInBrowser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.example.R
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.NavyInk
import com.example.ui.theme.PaidGreen
import com.example.ui.theme.PureWhite
import com.example.ui.theme.RoyalBlue
import com.example.ui.theme.RoyalBlueDark
import com.example.ui.theme.RoyalBlueLight
import com.example.ui.theme.SlateMuted
import com.example.ui.theme.SurfaceCard
import com.example.ui.theme.SurfacePill
import com.example.ui.theme.UnpaidRed
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.OAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

tailrec fun Context?.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

fun FirebaseAuth.authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
    val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
        trySend(firebaseAuth.currentUser)
    }
    addAuthStateListener(listener)
    awaitClose { removeAuthStateListener(listener) }
}

suspend fun signOutGoogle(context: Context) {
    withContext(NonCancellable) {
        runCatching {
            CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest())
        }.onFailure { error ->
            Log.w("Auth", "Clear credential state failed", error)
        }
        Firebase.auth.signOut()
    }
}

private suspend fun attemptAutoSignIn(
    context: Context,
    credentialManager: CredentialManager
): Boolean {
    if (Firebase.auth.currentUser != null) return true
    val activity = context.findActivity() ?: return false
    val serverClientId = runCatching { context.getString(R.string.default_web_client_id) }.getOrNull()
        ?: return false
    val googleIdOption = GetGoogleIdOption.Builder()
        .setFilterByAuthorizedAccounts(true)
        .setServerClientId(serverClientId)
        .setAutoSelectEnabled(true)
        .build()

    val request = GetCredentialRequest.Builder()
        .addCredentialOption(googleIdOption)
        .build()

    return try {
        val result = withTimeoutOrNull(4_000L) {
            credentialManager.getCredential(activity, request)
        } ?: return false
        val credential = result.credential
        if (credential is CustomCredential &&
            credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
        ) {
            val idToken = GoogleIdTokenCredential.createFrom(credential.data).idToken
            Firebase.auth.signInWithCredential(
                GoogleAuthProvider.getCredential(idToken, null)
            ).await()
            true
        } else {
            false
        }
    } catch (e: CancellationException) {
        throw e
    } catch (_: NoCredentialException) {
        false
    } catch (e: GetCredentialException) {
        Log.w("Auth", "Silent Google sign-in skipped: ${e.message}", e)
        false
    } catch (e: Exception) {
        Log.w("Auth", "Silent Google sign-in error: ${e.message}", e)
        false
    }
}

private suspend fun signInWithFirebaseGoogleWebOAuth(activity: Activity): Result<Unit> {
    return try {
        val pendingTask = Firebase.auth.pendingAuthResult
        if (pendingTask != null) {
            pendingTask.await()
            return Result.success(Unit)
        }
        val provider = OAuthProvider.newBuilder("google.com")
            .addCustomParameter("prompt", "select_account")
            .build()
        Firebase.auth.startActivityForSignInWithProvider(activity, provider).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: FirebaseAuthException) {
        Log.e("Auth", "Firebase Google OAuth failed [${e.errorCode}]: ${e.message}", e)
        Result.failure(
            IllegalStateException(
                "No se pudo completar el inicio de sesión con Google (${e.errorCode}). Verifica tu conexión e inténtalo nuevamente."
            )
        )
    } catch (e: Exception) {
        Log.e("Auth", "Firebase Google OAuth failed: ${e.message}", e)
        Result.failure(
            IllegalStateException(
                "No se pudo abrir el inicio de sesión con Google en el navegador. Verifica que tengas conexión e inténtalo nuevamente."
            )
        )
    }
}

private suspend fun signInWithGoogleButton(
    activity: Activity,
    credentialManager: CredentialManager
): Result<Unit> {
    val startMs = SystemClock.elapsedRealtime()
    return try {
        val serverClientId = activity.getString(R.string.default_web_client_id)
        val signInOption = GetSignInWithGoogleOption.Builder(serverClientId).build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(signInOption)
            .build()

        val result = credentialManager.getCredential(activity, request)
        val credential = result.credential
        if (credential is CustomCredential &&
            credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
        ) {
            val idToken = GoogleIdTokenCredential.createFrom(credential.data).idToken
            Firebase.auth.signInWithCredential(
                GoogleAuthProvider.getCredential(idToken, null)
            ).await()
            Result.success(Unit)
        } else {
            signInWithFirebaseGoogleWebOAuth(activity)
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: GetCredentialCancellationException) {
        val elapsedMs = SystemClock.elapsedRealtime() - startMs
        Log.w("Auth", "Google Sign-In cancelled or dismissed after ${elapsedMs}ms: ${e.message}", e)
        // If Credential Manager aborted immediately before a user could interact (e.g., OEM block or APK SHA-1 mismatch),
        // seamlessly fall back to Firebase Auth's Google web OAuth flow.
        if (elapsedMs < 650L) {
            signInWithFirebaseGoogleWebOAuth(activity)
        } else {
            Result.failure(
                IllegalStateException("Inicio con Google cancelado. Puedes reintentar o usar el botón de navegador.")
            )
        }
    } catch (e: GetCredentialException) {
        Log.w("Auth", "Credential Manager unavailable/failed (${e.type}), falling back to web OAuth: ${e.message}", e)
        signInWithFirebaseGoogleWebOAuth(activity)
    } catch (e: Exception) {
        Log.e("Auth", "Unexpected Google sign-in error, falling back to web OAuth", e)
        signInWithFirebaseGoogleWebOAuth(activity)
    }
}

@Composable
fun AuthScreen() {
    val context = LocalContext.current
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val scope = rememberCoroutineScope()
    var isSigningIn by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var autoSignInJob by remember { mutableStateOf<Job?>(null) }

    LaunchedEffect(Unit) {
        val job = launch {
            attemptAutoSignIn(context, credentialManager)
        }
        autoSignInJob = job
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(PureWhite)
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    brush = Brush.verticalGradient(
                        colors = listOf(RoyalBlueLight, RoyalBlue, RoyalBlueDark)
                    )
                )
                .statusBarsPadding()
                .padding(horizontal = 24.dp, vertical = 32.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 520.dp)
                    .align(Alignment.Center),
                horizontalAlignment = Alignment.Start
            ) {
                Surface(
                    shape = CircleShape,
                    color = PureWhite.copy(alpha = 0.16f),
                    modifier = Modifier.size(56.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.CalendarMonth,
                            contentDescription = null,
                            tint = PureWhite,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(18.dp))
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.displayLarge.copy(
                        fontSize = 40.sp,
                        lineHeight = 42.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    color = PureWhite
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.auth_hero_subtitle),
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontSize = 16.sp,
                        lineHeight = 22.sp
                    ),
                    color = PureWhite.copy(alpha = 0.9f)
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp)
                .align(Alignment.CenterHorizontally)
                .padding(horizontal = 24.dp, vertical = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            AuthFeatureRow(
                icon = Icons.Filled.CloudDone,
                title = stringResource(R.string.auth_feature_sync_title),
                subtitle = stringResource(R.string.auth_feature_sync_desc)
            )
            AuthFeatureRow(
                icon = Icons.Filled.CalendarMonth,
                title = stringResource(R.string.auth_feature_schedule_title),
                subtitle = stringResource(R.string.auth_feature_schedule_desc)
            )
            AuthFeatureRow(
                icon = Icons.Filled.Lock,
                title = stringResource(R.string.auth_feature_security_title),
                subtitle = stringResource(R.string.auth_feature_security_desc)
            )

            Spacer(modifier = Modifier.height(6.dp))

            if (errorMessage != null) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = UnpaidRed.copy(alpha = 0.1f),
                    border = BorderStroke(1.dp, UnpaidRed.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = errorMessage!!,
                        style = MaterialTheme.typography.bodyMedium,
                        color = UnpaidRed,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                    )
                }
            }

            Button(
                onClick = {
                    val activity = context.findActivity()
                    if (activity == null) {
                        errorMessage = "No se pudo iniciar sesión en esta pantalla."
                        return@Button
                    }
                    autoSignInJob?.cancel()
                    errorMessage = null
                    isSigningIn = true
                    scope.launch {
                        val result = signInWithGoogleButton(activity, credentialManager)
                        isSigningIn = false
                        result.onFailure { err ->
                            errorMessage = err.message ?: "Error al iniciar sesión con Google."
                        }
                    }
                },
                enabled = !isSigningIn,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .testTag("google_sign_in_button"),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = RoyalBlue,
                    contentColor = PureWhite
                )
            ) {
                if (isSigningIn) {
                    CircularProgressIndicator(
                        color = PureWhite,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = stringResource(R.string.auth_signing_in),
                        fontFamily = DisplayFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp
                    )
                } else {
                    Icon(
                        imageVector = Icons.Filled.Login,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = stringResource(R.string.auth_google_button),
                        fontFamily = DisplayFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp
                    )
                }
            }

            TextButton(
                onClick = {
                    val activity = context.findActivity()
                    if (activity == null) {
                        errorMessage = "No se pudo iniciar sesión en esta pantalla."
                        return@TextButton
                    }
                    autoSignInJob?.cancel()
                    errorMessage = null
                    isSigningIn = true
                    scope.launch {
                        val result = signInWithFirebaseGoogleWebOAuth(activity)
                        isSigningIn = false
                        result.onFailure { err ->
                            errorMessage = err.message ?: "Error al iniciar sesión en el navegador."
                        }
                    }
                },
                enabled = !isSigningIn,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("google_browser_sign_in_button")
            ) {
                Icon(
                    imageVector = Icons.Outlined.OpenInBrowser,
                    contentDescription = null,
                    tint = RoyalBlue,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.auth_google_browser_fallback),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = RoyalBlue
                )
            }

            Text(
                text = stringResource(R.string.auth_google_note),
                style = MaterialTheme.typography.bodySmall,
                color = SlateMuted,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun AuthFeatureRow(
    icon: ImageVector,
    title: String,
    subtitle: String
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = SurfaceCard
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = CircleShape,
                color = SurfacePill,
                modifier = Modifier.size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = if (icon == Icons.Filled.CloudDone) PaidGreen else RoyalBlue,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = NavyInk
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = SlateMuted
                )
            }
        }
    }
}
