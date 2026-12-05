package com.example.data.firebase

import android.content.Context
import android.util.Log
import com.example.data.preferences.AuthResult
import com.example.data.preferences.UserPreferencesRepository
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthRecentLoginRequiredException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.google.firebase.auth.UserProfileChangeRequest

/**
 * Abstraction for Royal Chess authentication supporting Firebase Email/Password,
 * Guest mode, and Google Play compliant full account deletion, with safe fallback to
 * local Jetpack DataStore until a matching app/google-services.json is configured.
 */
interface AuthRepository {
    val isCloudAuthAvailable: Boolean
    fun currentCloudUid(): String?
    suspend fun signIn(email: String, password: String): AuthResult
    suspend fun createAccount(displayName: String, email: String, password: String): AuthResult
    suspend fun sendPasswordResetEmail(email: String): AuthResult
    suspend fun continueAsGuest()
    suspend fun signOut()
    suspend fun deleteAccount(
        cloudSyncRepository: CloudSyncRepository,
        avatarRepository: ProfileAvatarRepository,
        confirmPassword: String? = null
    ): AuthResult
}

class HybridAuthRepository(
    private val context: Context,
    private val localPreferences: UserPreferencesRepository
) : AuthRepository {

    companion object {
        private const val TAG = "RoyalChessAuthRepo"
    }

    override val isCloudAuthAvailable: Boolean
        get() = FirebaseAvailability.isConfigured(context)

    override fun currentCloudUid(): String? {
        if (!isCloudAuthAvailable) return null
        return try {
            FirebaseAuth.getInstance().currentUser?.uid
        } catch (t: Throwable) {
            Log.w(TAG, "Unable to read Firebase currentUser: ${t.message}")
            null
        }
    }

    override suspend fun signIn(email: String, password: String): AuthResult {
        val cleanEmail = email.trim().lowercase()
        if (!isCloudAuthAvailable) {
            return localPreferences.signIn(cleanEmail, password)
        }

        return try {
            val auth = FirebaseAuth.getInstance()
            val result = auth.signInWithEmailAndPassword(cleanEmail, password).awaitResult()
            val firebaseUser = result.user
            val resolvedName = firebaseUser?.displayName?.takeIf { it.isNotBlank() }
                ?: cleanEmail.substringBefore("@").replaceFirstChar { it.uppercase() }
            localPreferences.syncAuthenticatedCloudSession(
                uid = firebaseUser?.uid.orEmpty(),
                displayName = resolvedName,
                email = firebaseUser?.email ?: cleanEmail
            )
            AuthResult.Success
        } catch (e: FirebaseAuthInvalidUserException) {
            AuthResult.Error("No account found for this email. Switch to Create Account to register.")
        } catch (e: FirebaseAuthInvalidCredentialsException) {
            AuthResult.Error("Incorrect email or password.")
        } catch (e: Exception) {
            Log.w(TAG, "Firebase signIn error: ${e.message}")
            AuthResult.Error(e.localizedMessage ?: "Sign in failed. Please check your connection and try again.")
        }
    }

    override suspend fun createAccount(displayName: String, email: String, password: String): AuthResult {
        val cleanName = displayName.trim().take(24)
        val cleanEmail = email.trim().lowercase()
        if (!isCloudAuthAvailable) {
            return localPreferences.createAccount(cleanName, cleanEmail, password)
        }

        return try {
            val auth = FirebaseAuth.getInstance()
            val result = auth.createUserWithEmailAndPassword(cleanEmail, password).awaitResult()
            val firebaseUser = result.user
            if (firebaseUser != null && cleanName.isNotBlank()) {
                val profileUpdate = UserProfileChangeRequest.Builder()
                    .setDisplayName(cleanName)
                    .build()
                runCatching { firebaseUser.updateProfile(profileUpdate).awaitResult() }
            }
            localPreferences.syncAuthenticatedCloudSession(
                uid = firebaseUser?.uid.orEmpty(),
                displayName = cleanName.ifBlank { cleanEmail.substringBefore("@") },
                email = firebaseUser?.email ?: cleanEmail
            )
            AuthResult.Success
        } catch (e: FirebaseAuthUserCollisionException) {
            AuthResult.Error("An account with this email already exists. Switch to Sign In.")
        } catch (e: FirebaseAuthWeakPasswordException) {
            AuthResult.Error("Password is too weak. Please use at least 6 characters.")
        } catch (e: Exception) {
            Log.w(TAG, "Firebase createAccount error: ${e.message}")
            AuthResult.Error(e.localizedMessage ?: "Could not create account. Please try again.")
        }
    }

    override suspend fun sendPasswordResetEmail(email: String): AuthResult {
        val cleanEmail = email.trim().lowercase()
        val emailParts = cleanEmail.split("@")
        if (emailParts.size != 2 || emailParts[0].isBlank() || !emailParts[1].contains(".")) {
            return AuthResult.Error("Please enter a valid email address.")
        }
        if (!isCloudAuthAvailable) {
            return AuthResult.Error("Password reset requires Firebase Authentication (cloud sync is unavailable in local mode).")
        }

        return try {
            FirebaseAuth.getInstance().sendPasswordResetEmail(cleanEmail).awaitResult()
            AuthResult.Success
        } catch (e: FirebaseAuthInvalidUserException) {
            AuthResult.Error("No Royal Chess account is registered with this email address.")
        } catch (e: FirebaseAuthInvalidCredentialsException) {
            AuthResult.Error("Please enter a valid email address.")
        } catch (e: Exception) {
            Log.w(TAG, "Firebase sendPasswordResetEmail error: ${e.message}")
            AuthResult.Error(e.localizedMessage ?: "Could not send password reset email. Check your connection and try again.")
        }
    }

    override suspend fun continueAsGuest() {
        if (isCloudAuthAvailable) {
            runCatching { FirebaseAuth.getInstance().signOut() }
        }
        localPreferences.continueAsGuest()
    }

    override suspend fun signOut() {
        if (isCloudAuthAvailable) {
            runCatching { FirebaseAuth.getInstance().signOut() }
        }
        localPreferences.signOut()
    }

    override suspend fun deleteAccount(
        cloudSyncRepository: CloudSyncRepository,
        avatarRepository: ProfileAvatarRepository,
        confirmPassword: String?
    ): AuthResult {
        val uid = currentCloudUid()

        if (isCloudAuthAvailable && uid != null) {
            val user = runCatching { FirebaseAuth.getInstance().currentUser }.getOrNull()
            if (user != null) {
                try {
                    val email = user.email
                    if (!email.isNullOrBlank() && !confirmPassword.isNullOrBlank()) {
                        val credential = EmailAuthProvider.getCredential(email, confirmPassword)
                        user.reauthenticate(credential).awaitResult()
                    }
                    // Permanently clear Firestore avatar fields, profile/matches/leaderboard, then delete Auth user
                    avatarRepository.deleteAvatar(uid)
                    cloudSyncRepository.deleteUserCloudData(uid)
                    user.delete().awaitResult()
                } catch (e: FirebaseAuthInvalidCredentialsException) {
                    return AuthResult.Error("Incorrect password. Please re-enter your account password to confirm deletion.")
                } catch (e: FirebaseAuthRecentLoginRequiredException) {
                    return AuthResult.Error("Please enter your password to verify your identity before deleting your account.")
                } catch (e: Exception) {
                    Log.w(TAG, "Firebase account deletion failed: ${e.message}")
                    return AuthResult.Error(e.localizedMessage ?: "Unable to delete cloud account. Please try again.")
                }
            }
        } else {
            avatarRepository.deleteAvatar(null)
        }

        localPreferences.deleteLocalAccountAndData()
        return AuthResult.Success
    }
}
