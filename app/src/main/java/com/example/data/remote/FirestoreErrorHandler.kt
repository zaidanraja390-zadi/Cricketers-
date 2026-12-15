package com.example.data.remote

import android.util.Log
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestoreException

enum class OperationType {
    CREATE,
    UPDATE,
    DELETE,
    LIST,
    GET,
    WRITE
}

fun handleFirestoreError(
    error: Throwable,
    operationType: OperationType,
    path: String,
    auth: FirebaseAuth = FirebaseAuth.getInstance()
): Nothing {
    val currentUser = auth.currentUser
    val code = (error as? FirebaseFirestoreException)?.code?.name ?: error::class.java.simpleName
    val detail = "Firestore Error [$code] during $operationType on '$path' (uid=${currentUser?.uid ?: "none"}): ${error.message}"
    Log.e("FirestoreError", detail, error)
    val friendlyMessage = when ((error as? FirebaseFirestoreException)?.code) {
        FirebaseFirestoreException.Code.PERMISSION_DENIED ->
            "Permission denied for $operationType on $path. Please verify your account access."
        FirebaseFirestoreException.Code.UNAVAILABLE ->
            "Cloud database temporarily unavailable. Check your connection and try again."
        FirebaseFirestoreException.Code.NOT_FOUND ->
            "Requested record was not found in the cloud database."
        FirebaseFirestoreException.Code.ABORTED,
        FirebaseFirestoreException.Code.FAILED_PRECONDITION ->
            error.localizedMessage ?: "Database state changed. Please retry."
        else -> error.localizedMessage ?: "Cloud database operation failed."
    }
    throw IllegalStateException(friendlyMessage, error)
}
