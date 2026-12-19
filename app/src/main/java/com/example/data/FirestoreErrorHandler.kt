package com.example.data

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import org.json.JSONArray
import org.json.JSONObject

enum class OperationType(val value: String) {
    CREATE("create"),
    UPDATE("update"),
    DELETE("delete"),
    LIST("list"),
    GET("get"),
    WRITE("write")
}

fun handleFirestoreError(
    error: Throwable,
    operationType: OperationType,
    path: String?
) {
    val currentUser = runCatching { Firebase.auth.currentUser }.getOrNull()
    val providerIds = JSONArray().apply {
        currentUser?.providerData?.forEach { info ->
            if (info.providerId.isNotBlank()) put(info.providerId)
        }
    }
    val authInfo = JSONObject().apply {
        put("userId", currentUser?.uid ?: JSONObject.NULL)
        put("email", currentUser?.email ?: JSONObject.NULL)
        put("displayName", currentUser?.displayName ?: JSONObject.NULL)
        put("isEmailVerified", currentUser?.isEmailVerified ?: false)
        put("providerIds", providerIds)
    }
    val errInfo = JSONObject().apply {
        put("error", error.message ?: error.toString())
        put("operationType", operationType.value)
        put("path", path ?: JSONObject.NULL)
        put("authInfo", authInfo)
    }
    Log.e("FirestoreError", "Firestore Error: $errInfo", error)
}
