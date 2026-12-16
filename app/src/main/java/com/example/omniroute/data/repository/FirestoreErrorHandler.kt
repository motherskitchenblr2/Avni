package com.example.omniroute.data.repository

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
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
    path: String
) {
    val user = Firebase.auth.currentUser
    val code = (error as? FirebaseFirestoreException)?.code?.name ?: error.javaClass.simpleName
    val details = buildString {
        append("FirestoreError[")
        append("op=").append(operationType.name)
        append(", path=").append(path)
        append(", code=").append(code)
        append(", uid=").append(user?.uid ?: "unauthenticated")
        append(", msg=").append(error.localizedMessage ?: "unknown")
        append("]")
    }
    Log.e("OmniRouteFirestore", details, error)
}
