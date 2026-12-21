package com.example.cloud

import android.util.Log
import com.google.firebase.auth.FirebaseAuth
import org.json.JSONArray
import org.json.JSONObject

enum class OperationType {
    CREATE,
    UPDATE,
    DELETE,
    LIST,
    GET,
    WRITE
}

object FirestoreErrorHandler {
    fun handleFirestoreError(
        error: Throwable,
        operationType: OperationType,
        path: String?,
        auth: FirebaseAuth
    ): RuntimeException {
        val currentUser = auth.currentUser
        val payload = runCatching {
            val providers = JSONArray().apply {
                currentUser?.providerData?.forEach { info ->
                    put(
                        JSONObject().apply {
                            put("providerId", info.providerId)
                            put("displayName", info.displayName ?: JSONObject.NULL)
                            put("email", info.email ?: JSONObject.NULL)
                        }
                    )
                }
            }
            val authJson = JSONObject().apply {
                put("userId", currentUser?.uid ?: JSONObject.NULL)
                put("email", currentUser?.email ?: JSONObject.NULL)
                put("emailVerified", currentUser?.isEmailVerified ?: false)
                put("isAnonymous", currentUser?.isAnonymous ?: false)
                put("providerInfo", providers)
            }
            JSONObject().apply {
                put("error", error.message ?: error.toString())
                put("operationType", operationType.name)
                put("path", path ?: JSONObject.NULL)
                put("authInfo", authJson)
            }.toString()
        }.getOrElse { error.message ?: error.toString() }

        Log.e("FirestoreError", "Firestore Operation Failed: $payload", error)
        return RuntimeException("Firestore error [$operationType at $path]: ${error.message}", error)
    }
}
