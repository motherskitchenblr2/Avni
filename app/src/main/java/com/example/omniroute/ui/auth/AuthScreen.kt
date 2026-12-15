package com.example.omniroute.ui.auth

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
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
import com.example.omniroute.R
import com.example.omniroute.ui.theme.*
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

tailrec fun Context?.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

suspend fun signOutCleanly(context: Context, auth: FirebaseAuth = Firebase.auth) {
    withContext(NonCancellable) {
        try {
            val credentialManager = CredentialManager.create(context)
            credentialManager.clearCredentialState(ClearCredentialStateRequest())
        } catch (e: Exception) {
            Log.w("AuthScreen", "Could not clear credential state: ${e.message}")
        }
        auth.signOut()
    }
}

@Composable
fun AuthScreen(
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val webClientId = remember(context) { context.getString(R.string.default_web_client_id) }

    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    // Defer silent auto sign-in until after the initial Activity surface frame commits
    LaunchedEffect(Unit) {
        delay(450)
        val activity = context.findActivity() ?: return@LaunchedEffect
        try {
            val googleIdOption = GetGoogleIdOption.Builder()
                .setFilterByAuthorizedAccounts(true)
                .setServerClientId(webClientId)
                .setAutoSelectEnabled(true)
                .build()
            val request = GetCredentialRequest.Builder()
                .addCredentialOption(googleIdOption)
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
            }
        } catch (_: NoCredentialException) {
            // Normal for first-time sign-in; show interactive button
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.d("AuthScreen", "Silent auto sign-in skipped: ${e.message}")
        }
    }

    fun launchInteractiveGoogleSignIn() {
        val activity = context.findActivity()
        if (activity == null) {
            errorMessage = "Unable to locate host activity for Google Sign-In."
            return
        }
        scope.launch {
            isLoading = true
            errorMessage = null
            try {
                // Exactly one option per request (keeps API 36 bottom sheet responsive)
                val signInOption = GetSignInWithGoogleOption.Builder(webClientId).build()
                val request = GetCredentialRequest.Builder()
                    .addCredentialOption(signInOption)
                    .build()
                val result = credentialManager.getCredential(activity, request)
                val credential = result.credential
                if (credential is CustomCredential &&
                    credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
                ) {
                    val googleCredential = GoogleIdTokenCredential.createFrom(credential.data)
                    Firebase.auth.signInWithCredential(
                        GoogleAuthProvider.getCredential(googleCredential.idToken, null)
                    ).await()
                } else {
                    errorMessage = "Unsupported credential type returned."
                }
            } catch (e: GetCredentialCancellationException) {
                Log.w(
                    "AuthScreen",
                    "Google Sign-In cancelled (check SHA-1/package registration if unexpected): ${e.message}"
                )
                errorMessage = "Sign-in was cancelled. Select a Google account to continue."
            } catch (e: GetCredentialException) {
                Log.e("AuthScreen", "Credential Manager error: ${e.message}", e)
                errorMessage = e.localizedMessage ?: "Google Sign-In failed. Please try again."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("AuthScreen", "Firebase Auth sign-in failed: ${e.message}", e)
                errorMessage = e.localizedMessage ?: "Authentication failed. Please try again."
            } finally {
                isLoading = false
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(OmniBg)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = OmniSurface,
            shape = RoundedCornerShape(24.dp),
            border = BorderStroke(
                1.dp,
                Brush.verticalGradient(listOf(OmniCyan.copy(alpha = 0.6f), OmniPurple.copy(alpha = 0.35f)))
            ),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 460.dp)
        ) {
            Column(
                modifier = Modifier.padding(28.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(68.dp)
                        .clip(CircleShape)
                        .background(OmniCyanGlow),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Router,
                        contentDescription = "OmniRoute Gateway",
                        tint = OmniCyan,
                        modifier = Modifier.size(34.dp)
                    )
                }

                Spacer(modifier = Modifier.height(18.dp))

                Text(
                    text = "OmniRoute Gateway",
                    style = MaterialTheme.typography.headlineLarge,
                    color = OmniTextPrimary,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = "Sign in to sync your providers, routing combos, and live API usage telemetry across Android & Web on Firebase Free Tier.",
                    color = OmniTextSecondary,
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(22.dp))

                // Security & Sync highlights
                Surface(
                    color = OmniCardDeep,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, OmniBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        AuthFeatureRow(
                            icon = Icons.Default.CloudSync,
                            tint = OmniCyan,
                            text = "Real-time Android ↔ Web Console sync via Firestore"
                        )
                        AuthFeatureRow(
                            icon = Icons.Default.Lock,
                            tint = OmniGreen,
                            text = "Zero-trust per-user isolation · no raw API keys in cloud"
                        )
                        AuthFeatureRow(
                            icon = Icons.Default.VerifiedUser,
                            tint = OmniPurple,
                            text = "Zero-budget Firebase Free Tier architecture"
                        )
                    }
                }

                if (errorMessage != null) {
                    Spacer(modifier = Modifier.height(14.dp))
                    Surface(
                        color = OmniRed.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, OmniRed.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = errorMessage ?: "",
                            color = OmniRed,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(22.dp))

                Button(
                    onClick = { launchInteractiveGoogleSignIn() },
                    enabled = !isLoading,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = OmniCyan,
                        contentColor = OmniBg,
                        disabledContainerColor = OmniSurfaceVariant,
                        disabledContentColor = OmniTextMuted
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("google_sign_in_button")
                ) {
                    if (isLoading) {
                        CircularProgressIndicator(
                            color = OmniCyan,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text("Signing in...", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    } else {
                        Text(
                            text = "Continue with Google",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 15.sp
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = "Protected by Firebase Authentication",
                    color = OmniTextMuted,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
        }
    }
}

@Composable
private fun AuthFeatureRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: Color,
    text: String
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(16.dp)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = text,
            color = OmniTextSecondary,
            fontSize = 12.sp
        )
    }
}
