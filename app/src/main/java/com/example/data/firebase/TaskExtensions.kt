package com.example.data.firebase

import com.google.android.gms.tasks.Task
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Lightweight coroutine bridge for Google Play Services / Firebase [Task] without requiring
 * an extra kotlinx-coroutines-play-services artifact.
 */
suspend fun <T> Task<T>.awaitResult(): T = suspendCancellableCoroutine { cont ->
    addOnCompleteListener { task ->
        if (!cont.isActive) return@addOnCompleteListener
        val exception = task.exception
        when {
            task.isCanceled -> cont.cancel()
            exception != null -> cont.resumeWithException(exception)
            else -> cont.resume(task.result)
        }
    }
}
