package com.example.auth

import android.content.Context
import android.util.Log
import android.util.Patterns
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.google.firebase.auth.UserProfileChangeRequest
import com.google.firebase.auth.auth
import com.google.firebase.Firebase
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Source
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.security.MessageDigest
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

class AccountNotFoundAuthException(message: String) : IllegalStateException(message)

data class EmailAccountSession(
    val accountKey: String,
    val email: String,
    val displayName: String,
    val authProvider: String = "EMAIL_PASSWORD",
    val createdAtMs: Long = 0L,
    val lastLoginAtMs: Long = 0L
)

private data class StoredAccountRecord(
    val accountKey: String,
    val email: String,
    val displayName: String,
    val passwordSalt: String,
    val passwordHash: String,
    val authProvider: String,
    val firebaseUid: String?,
    val createdAtMs: Long,
    val lastLoginAtMs: Long
)

/**
 * Manages cross-device Gmail/Email & Password account registration and login
 * backed by Firebase Auth + salted PBKDF2-HMAC-SHA256 Firestore named-DB sync.
 * Plaintext passwords are never stored locally or in Firestore.
 */
object EmailAccountRepository {

    private const val TAG = "EmailAccountRepository"
    private const val PREFS_NAME = "pulse_email_account_prefs"
    private const val KEY_ACCOUNT_KEY = "account_key"
    private const val KEY_EMAIL = "email"
    private const val KEY_DISPLAY_NAME = "display_name"
    private const val KEY_PROVIDER = "auth_provider"
    private const val KEY_CREATED_AT = "created_at_ms"
    private const val KEY_LAST_LOGIN = "last_login_ms"

    private const val HUB_SESSION_ID = "pulse_pair_instant_one_shot"
    private const val DEFAULT_PROJECT_ID = "gen-lang-client-0040983236"
    private const val DEFAULT_DB_ID = "ai-studio-android-pulsesms-d91f8c0e-d0eb-454c-a3c4-23804c092a8d"
    private const val PBKDF2_ITERATIONS = 100_000
    private const val PBKDF2_KEY_BITS = 256

    private val httpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(12, TimeUnit.SECONDS)
            .writeTimeout(12, TimeUnit.SECONDS)
            .build()
    }

    private val _sessionFlow = MutableStateFlow<EmailAccountSession?>(null)
    val sessionFlow: StateFlow<EmailAccountSession?> = _sessionFlow.asStateFlow()

    fun restoreSession(context: Context): EmailAccountSession? {
        val appContext = context.applicationContext ?: context
        val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val email = prefs.getString(KEY_EMAIL, null)?.trim()?.takeIf { it.isNotBlank() } ?: return null
        val key = prefs.getString(KEY_ACCOUNT_KEY, null)?.trim()?.takeIf { it.isNotBlank() } ?: return null
        val name = prefs.getString(KEY_DISPLAY_NAME, null)?.trim()?.takeIf { it.isNotBlank() }
            ?: email.substringBefore("@")
        val provider = prefs.getString(KEY_PROVIDER, "EMAIL_PASSWORD") ?: "EMAIL_PASSWORD"
        val created = prefs.getLong(KEY_CREATED_AT, 0L)
        val lastLogin = prefs.getLong(KEY_LAST_LOGIN, 0L)
        val session = EmailAccountSession(
            accountKey = key,
            email = email,
            displayName = name,
            authProvider = provider,
            createdAtMs = created,
            lastLoginAtMs = lastLogin
        )
        _sessionFlow.value = session
        return session
    }

    private fun saveSessionLocally(context: Context, session: EmailAccountSession) {
        val appContext = context.applicationContext ?: context
        appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putString(KEY_ACCOUNT_KEY, session.accountKey)
            .putString(KEY_EMAIL, session.email)
            .putString(KEY_DISPLAY_NAME, session.displayName)
            .putString(KEY_PROVIDER, session.authProvider)
            .putLong(KEY_CREATED_AT, session.createdAtMs)
            .putLong(KEY_LAST_LOGIN, session.lastLoginAtMs)
            .apply()
        _sessionFlow.value = session
    }

    fun logout(context: Context) {
        val appContext = context.applicationContext ?: context
        appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().clear().apply()
        _sessionFlow.value = null
    }

    suspend fun createAccount(
        context: Context,
        displayName: String,
        email: String,
        password: String
    ): Result<EmailAccountSession> = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext ?: context
        val cleanEmail = email.trim().lowercase(Locale.US)
        val cleanName = displayName.trim().ifBlank { cleanEmail.substringBefore("@") }.take(120)

        if (cleanEmail.length < 5 || !Patterns.EMAIL_ADDRESS.matcher(cleanEmail).matches()) {
            return@withContext Result.failure(IllegalArgumentException("সঠিক জিমেইল / ইমেইল অ্যাড্রেস লিখুন।"))
        }
        if (password.length < 6) {
            return@withContext Result.failure(IllegalArgumentException("পাসওয়ার্ড কমপক্ষে ৬ অক্ষরের হতে হবে।"))
        }

        val accountKey = deriveAccountKey(cleanEmail)
        val existing = fetchAccountRecord(appContext, accountKey)
        if (existing != null) {
            return@withContext Result.failure(
                IllegalStateException("এই ইমেইল দিয়ে আগেই অ্যাকাউন্ট তৈরি আছে। অনুগ্রহ করে লগইন করুন।")
            )
        }

        val saltBytes = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val saltHex = toHex(saltBytes)
        val hashHex = derivePbkdf2Hash(password, saltBytes)
        val nowMs = System.currentTimeMillis()

        var authProvider = "EMAIL_PASSWORD"
        var firebaseUid: String? = null
        val auth = resolveFirebaseAuth(appContext)
        if (auth != null) {
            try {
                val res = auth.createUserWithEmailAndPassword(cleanEmail, password).await()
                val fbUser = res.user
                if (fbUser != null) {
                    authProvider = "FIREBASE_EMAIL"
                    firebaseUid = fbUser.uid
                    try {
                        fbUser.updateProfile(
                            UserProfileChangeRequest.Builder().setDisplayName(cleanName).build()
                        ).await()
                    } catch (_: Throwable) {}
                }
            } catch (e: FirebaseAuthUserCollisionException) {
                return@withContext Result.failure(
                    IllegalStateException("এই ইমেইলটি আগেই নিবন্ধিত আছে। 'লগইন করুন' ট্যাব থেকে লগইন করুন।")
                )
            } catch (e: FirebaseAuthWeakPasswordException) {
                return@withContext Result.failure(
                    IllegalArgumentException("পাসওয়ার্ডটি খুবই দুর্বল। কমপক্ষে ৬ অক্ষরের শক্তিশালী পাসওয়ার্ড দিন।")
                )
            } catch (t: Throwable) {
                Log.w(TAG, "Firebase createUser notice (continuing with PBKDF2 directory): ${t.message}")
            }
        }

        val record = StoredAccountRecord(
            accountKey = accountKey,
            email = cleanEmail,
            displayName = cleanName,
            passwordSalt = saltHex,
            passwordHash = hashHex,
            authProvider = authProvider,
            firebaseUid = firebaseUid,
            createdAtMs = nowMs,
            lastLoginAtMs = nowMs
        )

        val saved = writeNewAccountRecord(appContext, record)
        if (!saved && firebaseUid == null) {
            return@withContext Result.failure(
                IllegalStateException("ক্লাউডে অ্যাকাউন্ট তৈরি করা যায়নি। ইন্টারনেট সংযোগ পরীক্ষা করে আবার চেষ্টা করুন।")
            )
        }

        val session = EmailAccountSession(
            accountKey = accountKey,
            email = cleanEmail,
            displayName = cleanName,
            authProvider = authProvider,
            createdAtMs = nowMs,
            lastLoginAtMs = nowMs
        )
        saveSessionLocally(appContext, session)
        Result.success(session)
    }

    suspend fun loginWithEmail(
        context: Context,
        email: String,
        password: String
    ): Result<EmailAccountSession> = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext ?: context
        val cleanEmail = email.trim().lowercase(Locale.US)

        if (cleanEmail.length < 5 || !Patterns.EMAIL_ADDRESS.matcher(cleanEmail).matches()) {
            return@withContext Result.failure(IllegalArgumentException("সঠিক জিমেইল / ইমেইল অ্যাড্রেস লিখুন।"))
        }
        if (password.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("আপনার পাসওয়ার্ড লিখুন।"))
        }

        val accountKey = deriveAccountKey(cleanEmail)
        val auth = resolveFirebaseAuth(appContext)
        var fbAuthenticatedUid: String? = null
        var fbDisplayName: String? = null
        var fbWrongPassword = false

        // 1. Try Firebase Auth Email/Password first (matches Web client behavior)
        if (auth != null) {
            try {
                val res = auth.signInWithEmailAndPassword(cleanEmail, password).await()
                val fbUser = res.user
                if (fbUser != null) {
                    fbAuthenticatedUid = fbUser.uid
                    fbDisplayName = fbUser.displayName?.takeIf { it.isNotBlank() }
                }
            } catch (e: FirebaseAuthInvalidCredentialsException) {
                val code = e.errorCode
                if (code == "ERROR_WRONG_PASSWORD") {
                    fbWrongPassword = true
                }
            } catch (_: FirebaseAuthInvalidUserException) {
            } catch (t: Throwable) {
                Log.w(TAG, "Firebase Email login notice: ${t.message}")
            }
        }

        // 2. Check cross-device PBKDF2 Firestore directory (always bypassing stale cache)
        val existing = fetchAccountRecord(appContext, accountKey)

        if (fbAuthenticatedUid != null) {
            val nowMs = System.currentTimeMillis()
            val resolvedName = fbDisplayName ?: existing?.displayName ?: cleanEmail.substringBefore("@")
            if (existing != null) {
                updateLoginMetadata(
                    appContext,
                    existing.copy(
                        displayName = resolvedName,
                        authProvider = "FIREBASE_EMAIL",
                        firebaseUid = fbAuthenticatedUid
                    ),
                    nowMs
                )
            } else {
                val saltBytes = ByteArray(16).also { SecureRandom().nextBytes(it) }
                writeNewAccountRecord(
                    appContext,
                    StoredAccountRecord(
                        accountKey = accountKey,
                        email = cleanEmail,
                        displayName = resolvedName,
                        passwordSalt = toHex(saltBytes),
                        passwordHash = derivePbkdf2Hash(password, saltBytes),
                        authProvider = "FIREBASE_EMAIL",
                        firebaseUid = fbAuthenticatedUid,
                        createdAtMs = nowMs,
                        lastLoginAtMs = nowMs
                    )
                )
            }
            val session = EmailAccountSession(
                accountKey = accountKey,
                email = cleanEmail,
                displayName = resolvedName,
                authProvider = "FIREBASE_EMAIL",
                createdAtMs = existing?.createdAtMs ?: nowMs,
                lastLoginAtMs = nowMs
            )
            saveSessionLocally(appContext, session)
            return@withContext Result.success(session)
        }

        if (existing == null) {
            if (fbWrongPassword) {
                return@withContext Result.failure(
                    IllegalArgumentException("পাসওয়ার্ডটি সঠিক নয়। আবার চেষ্টা করুন।")
                )
            }
            return@withContext Result.failure(
                AccountNotFoundAuthException(
                    "এই জিমেইলে কোনো পাসওয়ার্ড অ্যাকাউন্ট পাওয়া যায়নি। ওয়েবে Google দিয়ে লগইন করে থাকলে বা নতুন ইউজার হলে নিচের বাটনে ট্যাপ করে ১-সেকেন্ডেই অ্যাকাউন্ট খুলুন।"
                )
            )
        }

        val saltBytes = fromHex(existing.passwordSalt)
        if (saltBytes == null) {
            return@withContext Result.failure(IllegalStateException("অ্যাকাউন্ট ডেটা যাচাই করা যায়নি।"))
        }

        val derivedHash = derivePbkdf2Hash(password, saltBytes)
        val matches = MessageDigest.isEqual(
            derivedHash.toByteArray(Charsets.UTF_8),
            existing.passwordHash.toByteArray(Charsets.UTF_8)
        )
        if (!matches) {
            return@withContext Result.failure(IllegalArgumentException("পাসওয়ার্ডটি সঠিক নয়। আবার চেষ্টা করুন।"))
        }

        // Link to Firebase Auth silently if not yet linked
        var linkedUid = existing.firebaseUid
        var provider = existing.authProvider
        if (auth != null && linkedUid.isNullOrBlank()) {
            try {
                val linkRes = auth.createUserWithEmailAndPassword(cleanEmail, password).await()
                linkRes.user?.let { fbUser ->
                    linkedUid = fbUser.uid
                    provider = "FIREBASE_EMAIL"
                }
            } catch (_: Throwable) {}
        }

        val nowMs = System.currentTimeMillis()
        updateLoginMetadata(appContext, existing.copy(firebaseUid = linkedUid, authProvider = provider), nowMs)

        val session = EmailAccountSession(
            accountKey = existing.accountKey,
            email = existing.email,
            displayName = existing.displayName,
            authProvider = provider,
            createdAtMs = existing.createdAtMs,
            lastLoginAtMs = nowMs
        )
        saveSessionLocally(appContext, session)
        Result.success(session)
    }

    private fun deriveAccountKey(emailLower: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(emailLower.toByteArray(Charsets.UTF_8))
        return "acct_${toHex(digest).take(32)}"
    }

    private fun derivePbkdf2Hash(password: String, saltBytes: ByteArray): String {
        val spec = PBEKeySpec(password.toCharArray(), saltBytes, PBKDF2_ITERATIONS, PBKDF2_KEY_BITS)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val keyBytes = factory.generateSecret(spec).encoded
        spec.clearPassword()
        return toHex(keyBytes)
    }

    private fun toHex(bytes: ByteArray): String {
        return bytes.joinToString("") { "%02x".format(it) }
    }

    private fun fromHex(hex: String): ByteArray? {
        val clean = hex.trim()
        if (clean.length % 2 != 0 || clean.isEmpty()) return null
        return try {
            ByteArray(clean.length / 2) { idx ->
                clean.substring(idx * 2, idx * 2 + 2).toInt(16).toByte()
            }
        } catch (_: Throwable) {
            null
        }
    }

    @Suppress("DiscouragedApi")
    private fun resolveStringRes(context: Context, key: String): String? {
        return try {
            val id = context.resources.getIdentifier(key, "string", context.packageName)
            if (id != 0) context.getString(id).takeIf { it.isNotBlank() } else null
        } catch (_: Throwable) {
            null
        }
    }

    private fun resolveFirebaseApp(context: Context): FirebaseApp? {
        return try {
            if (FirebaseApp.getApps(context).isNotEmpty()) {
                FirebaseApp.getInstance()
            } else {
                val appId = resolveStringRes(context, "google_app_id")
                val apiKey = resolveStringRes(context, "google_api_key")
                if (!appId.isNullOrBlank() && !apiKey.isNullOrBlank()) {
                    val builder = FirebaseOptions.Builder()
                        .setApplicationId(appId)
                        .setApiKey(apiKey)
                    resolveStringRes(context, "project_id")?.let { builder.setProjectId(it) }
                    resolveStringRes(context, "gcm_defaultSenderId")?.let { builder.setGcmSenderId(it) }
                    FirebaseApp.initializeApp(context, builder.build())
                } else {
                    FirebaseApp.initializeApp(context)
                }
            }
        } catch (t: Throwable) {
            Log.w(TAG, "FirebaseApp init notice: ${t.message}")
            null
        }
    }

    private fun resolveFirebaseAuth(context: Context): FirebaseAuth? {
        return try {
            val app = resolveFirebaseApp(context) ?: return null
            Firebase.auth(app)
        } catch (t: Throwable) {
            Log.w(TAG, "FirebaseAuth init notice: ${t.message}")
            null
        }
    }

    private fun resolveFirestore(context: Context): FirebaseFirestore? {
        return try {
            val app = resolveFirebaseApp(context) ?: return null
            val dbId = resolveStringRes(context, "firestore_database_id") ?: DEFAULT_DB_ID
            FirebaseFirestore.getInstance(app, dbId)
        } catch (t: Throwable) {
            Log.w(TAG, "Firestore init notice: ${t.message}")
            null
        }
    }

    private suspend fun fetchAccountRecord(context: Context, accountKey: String): StoredAccountRecord? {
        val fs = resolveFirestore(context)
        if (fs != null) {
            val docRef = fs.collection("pairing_sessions")
                .document(HUB_SESSION_ID)
                .collection("accounts")
                .document(accountKey)
            try {
                // Prefer SERVER so cross-device accounts created on Web are never hidden by stale cache
                val snap = try {
                    docRef.get(Source.SERVER).await()
                } catch (_: Throwable) {
                    docRef.get().await()
                }
                if (snap.exists()) {
                    val email = snap.getString("email") ?: return null
                    val displayName = snap.getString("displayName") ?: email.substringBefore("@")
                    val salt = snap.getString("passwordSalt") ?: return null
                    val hash = snap.getString("passwordHash") ?: return null
                    val provider = snap.getString("authProvider") ?: "EMAIL_PASSWORD"
                    val uid = snap.getString("firebaseUid")
                    val created = snap.getLong("createdAtMs") ?: 0L
                    val lastLogin = snap.getLong("lastLoginAtMs") ?: 0L
                    return StoredAccountRecord(
                        accountKey = accountKey,
                        email = email,
                        displayName = displayName,
                        passwordSalt = salt,
                        passwordHash = hash,
                        authProvider = provider,
                        firebaseUid = uid,
                        createdAtMs = created,
                        lastLoginAtMs = lastLogin
                    )
                }
            } catch (t: Throwable) {
                Log.w(TAG, "Firestore account fetch error (${t.message}), trying REST fallback")
            }
        }
        return fetchAccountViaRest(context, accountKey)
    }

    private suspend fun writeNewAccountRecord(context: Context, record: StoredAccountRecord): Boolean {
        val fs = resolveFirestore(context)
        if (fs != null) {
            try {
                val payload = hashMapOf<String, Any>(
                    "accountKey" to record.accountKey,
                    "email" to record.email,
                    "displayName" to record.displayName,
                    "passwordSalt" to record.passwordSalt,
                    "passwordHash" to record.passwordHash,
                    "authProvider" to record.authProvider,
                    "createdAtMs" to record.createdAtMs,
                    "lastLoginAtMs" to record.lastLoginAtMs,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                record.firebaseUid?.takeIf { it.isNotBlank() }?.let {
                    payload["firebaseUid"] = it
                }
                fs.collection("pairing_sessions")
                    .document(HUB_SESSION_ID)
                    .collection("accounts")
                    .document(record.accountKey)
                    .set(payload)
                    .await()
                return true
            } catch (t: Throwable) {
                Log.w(TAG, "Firestore account create error (${t.message}), trying REST fallback")
            }
        }
        return createAccountViaRest(context, record)
    }

    private suspend fun updateLoginMetadata(context: Context, existing: StoredAccountRecord, nowMs: Long) {
        val fs = resolveFirestore(context)
        if (fs != null) {
            try {
                fs.collection("pairing_sessions")
                    .document(HUB_SESSION_ID)
                    .collection("accounts")
                    .document(existing.accountKey)
                    .set(
                        mapOf(
                            "displayName" to existing.displayName,
                            "lastLoginAtMs" to nowMs,
                            "authProvider" to existing.authProvider,
                            "updatedAt" to FieldValue.serverTimestamp()
                        ),
                        SetOptions.merge()
                    )
                    .await()
                return
            } catch (t: Throwable) {
                Log.w(TAG, "Firestore login timestamp update notice: ${t.message}")
            }
        }
        patchLoginViaRest(context, existing, nowMs)
    }

    private fun fetchAccountViaRest(context: Context, accountKey: String): StoredAccountRecord? {
        return try {
            val projectId = resolveStringRes(context, "project_id") ?: DEFAULT_PROJECT_ID
            val dbId = resolveStringRes(context, "firestore_database_id") ?: DEFAULT_DB_ID
            val url = "https://firestore.googleapis.com/v1/projects/$projectId/databases/$dbId/documents/pairing_sessions/$HUB_SESSION_ID/accounts/$accountKey"
            val req = Request.Builder().url(url).get().build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val body = resp.body?.string() ?: return null
                val fields = JSONObject(body).optJSONObject("fields") ?: return null
                val email = fields.optJSONObject("email")?.optString("stringValue")?.takeIf { it.isNotBlank() } ?: return null
                val name = fields.optJSONObject("displayName")?.optString("stringValue")?.takeIf { it.isNotBlank() } ?: email.substringBefore("@")
                val salt = fields.optJSONObject("passwordSalt")?.optString("stringValue")?.takeIf { it.isNotBlank() } ?: return null
                val hash = fields.optJSONObject("passwordHash")?.optString("stringValue")?.takeIf { it.isNotBlank() } ?: return null
                val provider = fields.optJSONObject("authProvider")?.optString("stringValue") ?: "EMAIL_PASSWORD"
                val uid = fields.optJSONObject("firebaseUid")?.optString("stringValue")?.takeIf { it.isNotBlank() }
                val created = fields.optJSONObject("createdAtMs")?.optString("integerValue")?.toLongOrNull() ?: 0L
                val lastLogin = fields.optJSONObject("lastLoginAtMs")?.optString("integerValue")?.toLongOrNull() ?: 0L
                StoredAccountRecord(accountKey, email, name, salt, hash, provider, uid, created, lastLogin)
            }
        } catch (_: Throwable) {
            null
        }
    }

    private fun createAccountViaRest(context: Context, record: StoredAccountRecord): Boolean {
        return try {
            val projectId = resolveStringRes(context, "project_id") ?: DEFAULT_PROJECT_ID
            val dbId = resolveStringRes(context, "firestore_database_id") ?: DEFAULT_DB_ID
            val iso = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }.format(Date())
            val fields = JSONObject().apply {
                put("accountKey", JSONObject().put("stringValue", record.accountKey))
                put("email", JSONObject().put("stringValue", record.email))
                put("displayName", JSONObject().put("stringValue", record.displayName))
                put("passwordSalt", JSONObject().put("stringValue", record.passwordSalt))
                put("passwordHash", JSONObject().put("stringValue", record.passwordHash))
                put("authProvider", JSONObject().put("stringValue", record.authProvider))
                put("createdAtMs", JSONObject().put("integerValue", record.createdAtMs.toString()))
                put("lastLoginAtMs", JSONObject().put("integerValue", record.lastLoginAtMs.toString()))
                put("updatedAt", JSONObject().put("timestampValue", iso))
            }
            val url = "https://firestore.googleapis.com/v1/projects/$projectId/databases/$dbId/documents/pairing_sessions/$HUB_SESSION_ID/accounts?documentId=${record.accountKey}"
            val req = Request.Builder()
                .url(url)
                .post(JSONObject().put("fields", fields).toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()
            httpClient.newCall(req).execute().use { it.isSuccessful }
        } catch (t: Throwable) {
            Log.w(TAG, "REST account create error: ${t.message}")
            false
        }
    }

    private fun patchLoginViaRest(context: Context, existing: StoredAccountRecord, nowMs: Long) {
        try {
            val projectId = resolveStringRes(context, "project_id") ?: DEFAULT_PROJECT_ID
            val dbId = resolveStringRes(context, "firestore_database_id") ?: DEFAULT_DB_ID
            val iso = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }.format(Date())
            val fields = JSONObject().apply {
                put("displayName", JSONObject().put("stringValue", existing.displayName))
                put("lastLoginAtMs", JSONObject().put("integerValue", nowMs.toString()))
                put("authProvider", JSONObject().put("stringValue", existing.authProvider))
                put("updatedAt", JSONObject().put("timestampValue", iso))
            }
            val mask = "updateMask.fieldPaths=displayName&updateMask.fieldPaths=lastLoginAtMs&updateMask.fieldPaths=authProvider&updateMask.fieldPaths=updatedAt"
            val url = "https://firestore.googleapis.com/v1/projects/$projectId/databases/$dbId/documents/pairing_sessions/$HUB_SESSION_ID/accounts/${existing.accountKey}?$mask"
            val req = Request.Builder()
                .url(url)
                .patch(JSONObject().put("fields", fields).toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()
            httpClient.newCall(req).execute().close()
        } catch (_: Throwable) {}
    }
}
