package com.swathisdrapeaura.app.data.remote

import com.swathisdrapeaura.app.SupabaseAdminAuth
import io.github.jan.supabase.postgrest.postgrest
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/** Typed Android boundary for the trusted Supabase Postgres RPC workflows. */
class SupabaseBusinessDataSource(
    private val client: io.github.jan.supabase.SupabaseClient = SupabaseAdminAuth.client
) {
    suspend fun submitBooking(request: BookingRequest): BookingSubmissionResult {
        val params = buildJsonObject {
            put("p_customer_name", request.customerName)
            put("p_customer_phone", request.customerPhone)
            put("p_event_date", request.eventDate)
            put("p_time_slot", request.timeSlot)
            put("p_location_type", request.locationType)
            put("p_address", request.address)
            put("p_instructions", request.instructions)
            put("p_source", request.source)
            put("p_travel_fee_paise", request.travelFeePaise)
            put("p_discount_paise", request.discountPaise)
            put("p_items", JsonArray(request.items.map { item ->
                buildJsonObject {
                    put("service_id", item.serviceId)
                    put("saree_label", item.sareeLabel)
                    put("quantity", item.quantity)
                }
            }))
        }
        val response = client.postgrest.rpc("create_booking_request", params).decodeAs<JsonObject>()
        return BookingSubmissionResult(
            bookingId = response.requiredText("bookingId"),
            bookingCode = response.requiredText("bookingCode"),
            status = response.requiredText("status"),
            totalPaise = response["totalPaise"]?.jsonPrimitive?.content?.toLongOrNull() ?: 0L,
            advanceDuePaise = response["advanceDuePaise"]?.jsonPrimitive?.content?.toLongOrNull() ?: 0L
        )
    }

    suspend fun submitUtr(bookingId: String, utr: String): String {
        val response = client.postgrest.rpc(
            "customer_submit_utr",
            buildJsonObject {
                put("p_booking_id", bookingId)
                put("p_utr", utr.trim())
            }
        ).decodeAs<JsonObject>()
        return response.requiredText("status")
    }

    suspend fun reviewBooking(bookingId: String, decision: String, reason: String = "", holdUntil: String? = null) {
        client.postgrest.rpc(
            "admin_review_booking",
            buildJsonObject {
                put("p_booking_id", bookingId)
                put("p_decision", decision)
                put("p_reason", reason)
                if (holdUntil != null) put("p_hold_until", holdUntil)
            }
        )
    }

    suspend fun verifyAdvance(bookingId: String, amountPaise: Long, method: String = "UPI") {
        client.postgrest.rpc(
            "admin_verify_advance",
            buildJsonObject {
                put("p_booking_id", bookingId)
                put("p_amount_paise", amountPaise)
                put("p_payment_method", method)
            }
        )
    }

    suspend fun assignStaff(bookingId: String, staffId: String) {
        client.postgrest.rpc(
            "admin_assign_staff",
            buildJsonObject {
                put("p_booking_id", bookingId)
                put("p_staff_id", staffId)
            }
        )
    }

    suspend fun settleBalance(bookingId: String, amountPaise: Long, method: String) {
        client.postgrest.rpc(
            "admin_record_balance_settlement",
            buildJsonObject {
                put("p_booking_id", bookingId)
                put("p_amount_paise", amountPaise)
                put("p_method", method)
            }
        )
    }

    suspend fun createExpense(expense: ExpenseRequest): String {
        return client.postgrest.rpc(
            "admin_create_expense",
            buildJsonObject {
                put("p_title", expense.title)
                put("p_category", expense.category)
                put("p_amount_paise", expense.amountPaise)
                put("p_expense_date", expense.expenseDate)
                put("p_status", expense.status)
                put("p_vendor", expense.vendor)
                put("p_payment_method", expense.paymentMethod)
                put("p_recurring", expense.recurring)
                put("p_receipt_path", expense.receiptPath?.let { kotlinx.serialization.json.JsonPrimitive(it) } ?: JsonNull)
                put("p_notes", expense.notes?.let { kotlinx.serialization.json.JsonPrimitive(it) } ?: JsonNull)
            }
        ).decodeAs<String>()
    }
}

data class BookingRequest(
    val customerName: String,
    val customerPhone: String,
    val eventDate: String,
    val timeSlot: String,
    val locationType: String,
    val address: String = "",
    val instructions: String = "",
    val source: String = "DIRECT",
    val travelFeePaise: Long = 0,
    val discountPaise: Long = 0,
    val items: List<BookingItemRequest>
)

data class BookingItemRequest(
    val serviceId: String,
    val sareeLabel: String = "Saree",
    val quantity: Int = 1
)

data class ExpenseRequest(
    val title: String,
    val category: String,
    val amountPaise: Long,
    val expenseDate: String,
    val status: String = "PAID",
    val vendor: String = "",
    val paymentMethod: String = "UPI",
    val recurring: Boolean = false,
    val receiptPath: String? = null,
    val notes: String? = null
)

data class BookingSubmissionResult(
    val bookingId: String,
    val bookingCode: String,
    val status: String,
    val totalPaise: Long,
    val advanceDuePaise: Long
)

private fun JsonObject.requiredText(key: String): String =
    this[key]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }
        ?: error("Missing '$key' in Supabase RPC response.")
