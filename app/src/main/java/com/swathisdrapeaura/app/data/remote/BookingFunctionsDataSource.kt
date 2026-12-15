package com.swathisdrapeaura.app.data.remote

import com.google.firebase.functions.FirebaseFunctions
import com.google.firebase.functions.FirebaseFunctionsException
import kotlinx.coroutines.tasks.await

/** Thin callable-functions boundary. Business state is never written directly by the Android client. */
class BookingFunctionsDataSource(
    private val functions: FirebaseFunctions = FirebaseFunctions.getInstance("asia-south1"),
) {
    suspend fun submitBooking(payload: Map<String, Any?>): BookingSubmissionResult {
        val result = call("submitBooking", payload)
        return BookingSubmissionResult(
            bookingId = result["bookingId"] as? String ?: error("Missing booking reference from server"),
            status = result["status"] as? String ?: "REQUESTED",
            totalPaise = (result["totalPaise"] as? Number)?.toLong() ?: 0L,
            advanceDuePaise = (result["advanceDuePaise"] as? Number)?.toLong() ?: 0L,
        )
    }

    suspend fun submitUtr(bookingId: String, utr: String): String =
        call("submitUtr", mapOf("bookingId" to bookingId, "utr" to utr.trim()))["status"] as? String ?: "UTR_SUBMITTED"

    private suspend fun call(name: String, payload: Map<String, Any?>): Map<String, Any?> = try {
        @Suppress("UNCHECKED_CAST")
        FirebaseFunctions.getInstance("asia-south1").getHttpsCallable(name).call(payload).await().data as? Map<String, Any?>
            ?: error("Unexpected response from $name")
    } catch (e: FirebaseFunctionsException) {
        throw BookingRemoteException(e.code.name, e.message ?: "Booking request failed", e)
    }
}

data class BookingSubmissionResult(val bookingId: String, val status: String, val totalPaise: Long, val advanceDuePaise: Long)
class BookingRemoteException(val serverCode: String, message: String, cause: Throwable? = null) : Exception(message, cause)
