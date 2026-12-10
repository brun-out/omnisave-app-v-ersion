package com.example.data.remote

import android.content.Context
import android.util.Log
import androidx.annotation.Keep
import com.example.R
import com.example.data.model.MonographSelfDestructMode
import com.example.service.MonographCryptoHelper
import com.example.service.refreshFirebaseIdToken
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await
import org.json.JSONArray
import org.json.JSONObject
import java.util.Date

enum class OperationType(val value: String) {
    CREATE("create"),
    UPDATE("update"),
    DELETE("delete"),
    LIST("list"),
    GET("get"),
    WRITE("write"),
}

fun handleFirestoreError(exception: Throwable, operationType: OperationType, path: String?): String {
    val causes = generateSequence(exception) { it.cause }
    val rootError = causes.firstOrNull { it is FirebaseFirestoreException }
        ?: causes.firstOrNull { it !is CancellationException }
        ?: exception

    val currentUser = runCatching { Firebase.auth.currentUser }.getOrNull()

    val providerInfoList = currentUser?.providerData?.map { provider ->
        JSONObject().apply {
            put("providerId", provider.providerId)
            put("email", provider.email)
        }
    } ?: emptyList()

    val authInfoJson = JSONObject().apply {
        put("userId", currentUser?.uid)
        put("email", currentUser?.email)
        put("emailVerified", currentUser?.isEmailVerified)
        put("tenantId", currentUser?.tenantId)
        put("providerInfo", JSONArray(providerInfoList))
    }

    val errorInfoJson = JSONObject().apply {
        put("error", rootError.message ?: rootError.toString())
        put("operationType", operationType.value)
        put("path", path)
        put("authInfo", authInfoJson)
    }

    val jsonString = errorInfoJson.toString()
    Log.e("FirestoreError", "Firestore Error: $jsonString")
    return jsonString
}

@Keep
@IgnoreExtraProperties
data class CloudMonograph(
    @DocumentId val slug: String = "",
    val authorUid: String = "",
    val title: String = "",
    val entryType: String = "NOTE",
    val content: String = "",
    val externalUrl: String? = null,
    val tags: List<String> = emptyList(),
    val passwordProtected: Boolean = false,
    val encryptedPayload: String? = null,
    val encryptionSalt: String? = null,
    val encryptionIv: String? = null,
    val selfDestructMode: String = MonographSelfDestructMode.NONE.name,
    val published: Boolean = true,
    val viewConsumed: Boolean = false,
    val expiresAt: Timestamp? = null,
    @ServerTimestamp val publishedAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class PublishedMonographResult(
    val slug: String,
    val publicUrl: String,
    val expiresAtMs: Long?
)

class MonographAuthPermissionException(
    message: String,
    cause: Throwable? = null
) : IllegalStateException(message, cause)

class CloudMonographRepository(
    private val db: FirebaseFirestore,
    private val hostingBaseUrl: String,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        db = FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        ),
        hostingBaseUrl = context.applicationContext
            .getString(R.string.monograph_hosting_base_url)
            .trimEnd('/')
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid ?: throw MonographAuthPermissionException(
            "Sign in with Google to publish or update cloud Monographs."
        )

    fun buildPublicUrl(slug: String): String = "$hostingBaseUrl/monograph/$slug"

    fun currentUserId(): String? = auth.currentUser?.uid

    suspend fun publishOrUpdateMonograph(
        slug: String,
        title: String,
        entryType: String,
        content: String,
        externalUrl: String?,
        tags: List<String>,
        passwordProtectionEnabled: Boolean,
        rawPassword: String?,
        selfDestructMode: MonographSelfDestructMode,
        expiresAtMs: Long?
    ): Result<PublishedMonographResult> {
        val docPath = "$COLLECTION_MONOGRAPHS/$slug"
        return try {
            val uid = requireUserId()
            refreshFirebaseIdToken(auth)
            require(slug.length in 6..64 && SLUG_REGEX.matches(slug)) {
                "Invalid Monograph identifier."
            }

            val cleanTitle = title.trim().ifBlank { "Untitled Monograph" }.take(MAX_TITLE_LENGTH)
            val cleanEntryType = if (entryType in ALLOWED_ENTRY_TYPES) entryType else "NOTE"
            val cleanExternalUrl = externalUrl?.trim()?.takeIf { it.isNotBlank() }?.take(MAX_URL_LENGTH)
            val cleanTags = tags.map { it.trim().removePrefix("#") }
                .filter { it.isNotBlank() }
                .distinctBy { it.lowercase() }
                .take(MAX_TAGS)
            val cleanBody = content.take(MAX_CONTENT_LENGTH)

            val docRef = db.collection(COLLECTION_MONOGRAPHS).document(slug)
            val existingSnapshot = docRef.get().await()
            val existsOnServer = existingSnapshot.exists()
            if (existsOnServer) {
                val existingAuthor = existingSnapshot.getString("authorUid")
                if (!existingAuthor.isNullOrBlank() && existingAuthor != uid) {
                    throw IllegalStateException("This Monograph belongs to a different Google account.")
                }
            }

            val encrypted = if (passwordProtectionEnabled) {
                val pwd = rawPassword?.takeIf { it.isNotBlank() }
                    ?: throw IllegalArgumentException(
                        "Enter the Monograph password to encrypt this cloud snapshot."
                    )
                MonographCryptoHelper.encrypt(
                    password = pwd,
                    content = cleanBody,
                    tags = cleanTags,
                    externalUrl = cleanExternalUrl
                )
            } else {
                null
            }

            val expiresTimestamp = expiresAtMs?.let { Timestamp(Date(it)) }

            if (!existsOnServer) {
                val createPayload = mutableMapOf<String, Any>(
                    "authorUid" to uid,
                    "title" to cleanTitle,
                    "entryType" to cleanEntryType,
                    "content" to if (encrypted == null) cleanBody else "",
                    "tags" to if (encrypted == null) cleanTags else emptyList<String>(),
                    "passwordProtected" to (encrypted != null),
                    "selfDestructMode" to selfDestructMode.name,
                    "published" to true,
                    "viewConsumed" to false,
                    "publishedAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (encrypted == null && cleanExternalUrl != null) {
                    createPayload["externalUrl"] = cleanExternalUrl
                }
                if (encrypted != null) {
                    createPayload["encryptedPayload"] = encrypted.ciphertextBase64
                    createPayload["encryptionSalt"] = encrypted.saltBase64
                    createPayload["encryptionIv"] = encrypted.ivBase64
                }
                if (expiresTimestamp != null) {
                    createPayload["expiresAt"] = expiresTimestamp
                }
                docRef.set(createPayload).await()
            } else {
                val updatePayload = mutableMapOf<String, Any>(
                    "title" to cleanTitle,
                    "entryType" to cleanEntryType,
                    "content" to if (encrypted == null) cleanBody else "",
                    "tags" to if (encrypted == null) cleanTags else emptyList<String>(),
                    "passwordProtected" to (encrypted != null),
                    "selfDestructMode" to selfDestructMode.name,
                    "published" to true,
                    "viewConsumed" to false,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (encrypted == null && cleanExternalUrl != null) {
                    updatePayload["externalUrl"] = cleanExternalUrl
                } else {
                    updatePayload["externalUrl"] = FieldValue.delete()
                }
                if (encrypted != null) {
                    updatePayload["encryptedPayload"] = encrypted.ciphertextBase64
                    updatePayload["encryptionSalt"] = encrypted.saltBase64
                    updatePayload["encryptionIv"] = encrypted.ivBase64
                } else {
                    updatePayload["encryptedPayload"] = FieldValue.delete()
                    updatePayload["encryptionSalt"] = FieldValue.delete()
                    updatePayload["encryptionIv"] = FieldValue.delete()
                }
                if (expiresTimestamp != null) {
                    updatePayload["expiresAt"] = expiresTimestamp
                } else {
                    updatePayload["expiresAt"] = FieldValue.delete()
                }
                docRef.update(updatePayload).await()
            }

            Result.success(
                PublishedMonographResult(
                    slug = slug,
                    publicUrl = buildPublicUrl(slug),
                    expiresAtMs = expiresAtMs
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: FirebaseFirestoreException) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            if (e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED ||
                e.code == FirebaseFirestoreException.Code.UNAUTHENTICATED
            ) {
                Result.failure(
                    MonographAuthPermissionException(
                        "Permission denied for MonoGraph sync. Sign in or switch to the author Google account.",
                        e
                    )
                )
            } else {
                Result.failure(e)
            }
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteMonograph(slug: String): Result<Unit> {
        val docPath = "$COLLECTION_MONOGRAPHS/$slug"
        return try {
            val uid = requireUserId()
            refreshFirebaseIdToken(auth)
            val docRef = db.collection(COLLECTION_MONOGRAPHS).document(slug)
            val snap = docRef.get().await()
            if (!snap.exists()) {
                return Result.success(Unit)
            }
            val owner = snap.getString("authorUid")
            if (!owner.isNullOrBlank() && owner != uid) {
                throw MonographAuthPermissionException("Sign in with the original publisher account to unpublish.")
            }
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: FirebaseFirestoreException) {
            if (e.code == FirebaseFirestoreException.Code.NOT_FOUND) {
                Result.success(Unit)
            } else {
                handleFirestoreError(e, OperationType.DELETE, docPath)
                if (e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED ||
                    e.code == FirebaseFirestoreException.Code.UNAUTHENTICATED
                ) {
                    Result.failure(
                        MonographAuthPermissionException(
                            "Permission denied while unpublishing Monograph. Sign in with the publisher Google account.",
                            e
                        )
                    )
                } else {
                    Result.failure(e)
                }
            }
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun fetchRemoteMonograph(slug: String): Result<CloudMonograph?> {
        val docPath = "$COLLECTION_MONOGRAPHS/$slug"
        return try {
            if (slug.length !in 6..64 || !SLUG_REGEX.matches(slug)) {
                return Result.success(null)
            }
            val snap = db.collection(COLLECTION_MONOGRAPHS).document(slug).get().await()
            if (!snap.exists()) {
                return Result.success(null)
            }
            val model = snap.toObject(
                CloudMonograph::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            ) ?: return Result.success(null)
            val isExpired = model.expiresAt != null && model.expiresAt.toDate().time <= System.currentTimeMillis()
            if (!model.published || model.viewConsumed || isExpired) {
                Result.success(null)
            } else {
                Result.success(model)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: FirebaseFirestoreException) {
            if (e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED ||
                e.code == FirebaseFirestoreException.Code.NOT_FOUND
            ) {
                Result.success(null)
            } else {
                handleFirestoreError(e, OperationType.GET, docPath)
                Result.failure(e)
            }
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, docPath)
            Result.failure(e)
        }
    }

    suspend fun markAfterViewConsumed(slug: String): Result<Unit> {
        val docPath = "$COLLECTION_MONOGRAPHS/$slug"
        return try {
            db.collection(COLLECTION_MONOGRAPHS).document(slug)
                .update(
                    mapOf(
                        "viewConsumed" to true,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    companion object {
        const val COLLECTION_MONOGRAPHS = "monographs"
        private const val MAX_TITLE_LENGTH = 300
        private const val MAX_CONTENT_LENGTH = 250_000
        private const val MAX_URL_LENGTH = 2048
        private const val MAX_TAGS = 20
        private val SLUG_REGEX = Regex("^[a-zA-Z0-9_\\-]+$")
        private val ALLOWED_ENTRY_TYPES = setOf(
            "NOTE", "AI_CHAT", "PROMPT", "LINK", "IMAGE", "PDF", "MARKDOWN", "DOCUMENT"
        )
    }
}
