package com.swathisdrapeaura.app.data.remote

import com.swathisdrapeaura.app.SupabaseAdminAuth
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.auth.auth
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import java.util.UUID

/** Typed Android boundary for the trusted Supabase Postgres RPC workflows and live data reads. */
class SupabaseBusinessDataSource(
    private val client: io.github.jan.supabase.SupabaseClient = SupabaseAdminAuth.client
) {
    /** Loads the catalogue independently so a failure in another Admin dataset cannot hide services. */
    suspend fun loadServices(): List<RemoteService> =
        client.postgrest.from("service_catalog").select().decodeList<JsonObject>()
            .map { it.toRemoteService() }
            .sortedWith(compareBy<RemoteService> { it.sortOrder }.thenBy { it.id })

    suspend fun loadSnapshot(preloadedServices: List<RemoteService>? = null): BusinessSnapshot {
        val services = preloadedServices ?: loadServices()
        val offerRows = client.postgrest.from("offers").select().decodeList<JsonObject>()
        val currentUserId = client.auth.currentSessionOrNull()?.user?.id
        val profileRows = runCatching {
            if (currentUserId == null) emptyList()
            else client.postgrest.from("app_profiles").select {
                filter { eq("user_id", currentUserId) }
            }.decodeList<JsonObject>()
        }.getOrDefault(emptyList())
        val addressRows = runCatching {
            if (currentUserId == null) emptyList()
            else client.postgrest.from("customer_addresses").select {
                filter { eq("customer_id", currentUserId) }
            }.decodeList<JsonObject>()
        }.getOrDefault(emptyList())
        val bookingRows = runCatching {
            client.postgrest.from("bookings").select().decodeList<JsonObject>()
        }.getOrDefault(emptyList())
        val itemRows = runCatching {
            client.postgrest.from("booking_items").select().decodeList<JsonObject>()
        }.getOrDefault(emptyList())

        // Assignment and staff data are Admin-only. Customer sessions correctly receive
        // an empty list under RLS rather than being granted staff-directory access.
        val staffRows = runCatching {
            client.postgrest.from("staff_members").select().decodeList<JsonObject>()
        }.getOrDefault(emptyList())
        val assignmentRows = runCatching {
            client.postgrest.from("booking_assignments").select().decodeList<JsonObject>()
        }.getOrDefault(emptyList())
        val expenseRows = runCatching {
            client.postgrest.from("expenses").select().decodeList<JsonObject>()
        }.getOrDefault(emptyList())
        val settingRows = runCatching {
            client.postgrest.from("business_settings").select().decodeList<JsonObject>()
        }.getOrDefault(emptyList())
        val publicSettings = runCatching {
            client.postgrest.rpc("get_customer_business_settings").decodeAs<JsonObject>()
        }.getOrDefault(JsonObject(emptyMap()))
        val auditRows = runCatching {
            client.postgrest.from("audit_events").select().decodeList<JsonObject>()
        }.getOrDefault(emptyList())
        val contentRows = runCatching {
            client.postgrest.from("content_items").select().decodeList<JsonObject>()
        }.getOrDefault(emptyList())
        val paymentRows = runCatching {
            client.postgrest.from("payments").select().decodeList<JsonObject>()
        }.getOrDefault(emptyList())

        val staff = staffRows.map { it.toRemoteStaff() }
        val activeStaffById = staff.associateBy { it.id }
        val assignedStaffByBooking = assignmentRows
            .filter { it.boolean("active", true) }
            .associate { row -> row.text("booking_id") to (activeStaffById[row.text("staff_id")]?.name ?: "Unassigned") }
        val itemsByBooking = itemRows.groupBy { it.text("booking_id") }

        val serviceById = services.associateBy { it.id }
        val bookings = bookingRows.map { row ->
            val id = row.text("id")
            val lines = itemsByBooking[id].orEmpty().mapIndexed { index, item ->
                val serviceId = item.text("service_id")
                val service = serviceById[serviceId] ?: RemoteService(
                    id = serviceId,
                    name = item.text("service_name", "Service"),
                    category = "Other",
                    description = "",
                    priceRupees = (item.number("unit_price_paise") / 100L).toInt(),
                    active = true,
                    sortOrder = index
                )
                RemoteBookingItem(
                    service = service,
                    sareeLabel = item.text("saree_label", "Saree"),
                    quantity = item.number("quantity").toInt().coerceAtLeast(1)
                )
            }
            RemoteBooking(
                id = id,
                bookingCode = row.text("booking_code", id),
                customerId = row.text("customer_id"),
                customerName = row.text("customer_name"),
                customerPhone = row.text("customer_phone"),
                eventDate = row.text("event_date"),
                timeSlot = row.text("time_slot"),
                rescheduleRequestedEventDate = row.text("reschedule_requested_event_date").takeIf { it.isNotBlank() },
                rescheduleRequestedTimeSlot = row.text("reschedule_requested_time_slot").takeIf { it.isNotBlank() },
                locationType = row.text("location_type"),
                address = row.text("address"),
                instructions = row.text("instructions"),
                source = row.text("source", "DIRECT"),
                status = row.text("status", "REQUESTED"),
                subtotalRupees = (row.number("subtotal_paise") / 100L).toInt(),
                travelRupees = (row.number("travel_fee_paise") / 100L).toInt(),
                discountRupees = (row.number("discount_paise") / 100L).toInt(),
                totalRupees = (row.number("total_paise") / 100L).toInt(),
                advanceDueRupees = (row.number("advance_due_paise") / 100L).toInt(),
                advancePaidRupees = maxOf(
                    row.number("advance_paid_paise"),
                    paymentRows.filter { it.text("booking_id") == id && it.text("payment_type") == "ADVANCE" }.sumOf { it.number("amount_paise") }
                ).div(100L).toInt(),
                balancePaidRupees = paymentRows.filter { it.text("booking_id") == id && it.text("payment_type") == "BALANCE" }.sumOf { it.number("amount_paise") }.div(100L).toInt(),
                balanceDueRupees = (row.number("balance_due_paise") / 100L).toInt(),
                refundRupees = (row.number("refund_amount_paise") / 100L).toInt(),
                feedbackRating = row.number("feedback_rating").toInt(),
                feedbackText = row.text("feedback_text"),
                balanceMethod = row.text("balance_method"),
                statusBeforeRequest = row.text("status_before_request"),
                utr = row.text("utr"),
                staffName = assignedStaffByBooking[id] ?: "Unassigned",
                items = lines
            )
        }

        val settings = settingRows.associate { it.text("setting_key") to it["setting_value"] }
        val slotCapacity = settings["booking_slot_capacity"]?.jsonObject?.get("capacity")
            ?.jsonPrimitive?.contentOrNull?.toIntOrNull() ?: 4
        val travelFeePaise = settings["travel_charge_paise"]?.jsonObject?.get("amountPaise")
            ?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: 15000L
        val upiId = publicSettings["payment_upi"]?.jsonObject?.get("value")?.jsonPrimitive?.contentOrNull
            ?: "UPI details to be confirmed"
        val supportPhone = publicSettings["support_phone"]?.jsonObject?.get("value")?.jsonPrimitive?.contentOrNull
            ?: "+91 98765 43210"

        return BusinessSnapshot(
            services = services.sortedBy { it.sortOrder },
            offers = offerRows.map { it.toRemoteOffer() },
            bookings = bookings.sortedByDescending { it.eventDate + it.timeSlot },
            staff = staff,
            expenses = expenseRows.map { it.toRemoteExpense() }.sortedByDescending { it.expenseDate },
            slotCapacity = slotCapacity,
            travelChargeRupees = (travelFeePaise / 100L).toInt(),
            upiId = upiId,
            supportPhone = supportPhone,
            customerName = profileRows.firstOrNull()?.text("full_name").orEmpty(),
            customerPhone = profileRows.firstOrNull()?.text("phone").orEmpty(),
            customerAgeYears = profileRows.firstOrNull()?.get("age_years")?.jsonPrimitive?.contentOrNull?.toIntOrNull(),
            customerSex = profileRows.firstOrNull()?.text("sex").orEmpty(),
            customerHeightCm = profileRows.firstOrNull()?.get("height_cm")?.jsonPrimitive?.contentOrNull?.toDoubleOrNull(),
            customerIsMember = !profileRows.firstOrNull()?.text("member_since").isNullOrBlank(),
            customerAddresses = addressRows.sortedByDescending { it.boolean("is_default") }.map { it.text("address_line") }.filter { it.isNotBlank() },
            payments = paymentRows.map { it.toRemotePayment() }.sortedByDescending { it.createdAt },
            contentItems = contentRows.map { it.toRemoteContent() }.sortedWith(compareBy<RemoteContent> { it.section }.thenBy { it.sortOrder }),
            auditEvents = auditRows.sortedByDescending { it.text("created_at") }.map { row ->
                "${row.text("created_at")} · ${row.text("action")} · ${row.text("entity_type")} ${row.text("entity_id")}".trim()
            }
        )
    }

    suspend fun submitBooking(request: BookingRequest): BookingSubmissionResult {
        SupabaseAdminAuth.ensureCustomerSession()
        val params = buildJsonObject {
            put("p_customer_name", request.customerName)
            put("p_customer_phone", request.customerPhone)
            put("p_event_date", request.eventDate)
            put("p_time_slot", request.timeSlot)
            put("p_location_type", request.locationType)
            put("p_address", request.address)
            put("p_instructions", request.instructions)
            put("p_source", request.source)
            // The database derives travel charges from business_settings and validates
            // discounts against active offers. These client values are not authoritative.
            put("p_travel_fee_paise", 0)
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
            subtotalPaise = response.number("subtotalPaise"),
            travelFeePaise = response.number("travelFeePaise"),
            discountPaise = response.number("discountPaise"),
            totalPaise = response.number("totalPaise"),
            advanceDuePaise = response.number("advanceDuePaise")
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

    suspend fun startService(bookingId: String) {
        client.postgrest.rpc("admin_start_service", buildJsonObject {
            put("p_booking_id", bookingId)
        })
    }

    suspend fun completeService(bookingId: String) {
        client.postgrest.rpc("admin_complete_service", buildJsonObject {
            put("p_booking_id", bookingId)
        })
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

    suspend fun rejectAdvance(bookingId: String, reason: String = "") {
        client.postgrest.rpc(
            "admin_reject_advance",
            buildJsonObject {
                put("p_booking_id", bookingId)
                put("p_reason", reason)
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

    suspend fun requestCancellation(bookingId: String, reason: String) {
        client.postgrest.rpc("customer_request_cancellation", buildJsonObject {
            put("p_booking_id", bookingId)
            put("p_reason", reason)
        })
    }

    suspend fun reviewCancellation(bookingId: String, refundAmountPaise: Long) {
        client.postgrest.rpc("admin_review_cancellation", buildJsonObject {
            put("p_booking_id", bookingId)
            put("p_refund_amount_paise", refundAmountPaise)
        })
    }

    suspend fun processRefund(bookingId: String, method: String = "MANUAL") {
        client.postgrest.rpc("admin_process_refund", buildJsonObject {
            put("p_booking_id", bookingId)
            put("p_method", method)
        })
    }

    suspend fun requestReschedule(bookingId: String, eventDate: String, timeSlot: String) {
        client.postgrest.rpc("customer_request_reschedule", buildJsonObject {
            put("p_booking_id", bookingId)
            put("p_event_date", eventDate)
            put("p_time_slot", timeSlot)
        })
    }

    suspend fun reviewReschedule(bookingId: String, approved: Boolean, eventDate: String? = null, timeSlot: String? = null) {
        client.postgrest.rpc("admin_review_reschedule", buildJsonObject {
            put("p_booking_id", bookingId)
            put("p_approved", approved)
            if (approved && eventDate != null) put("p_event_date", eventDate)
            if (approved && timeSlot != null) put("p_time_slot", timeSlot)
        })
    }

    suspend fun submitFeedback(bookingId: String, rating: Int, feedbackText: String) {
        client.postgrest.rpc("customer_submit_feedback", buildJsonObject {
            put("p_booking_id", bookingId)
            put("p_rating", rating)
            put("p_feedback_text", feedbackText)
        })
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

    suspend fun saveService(service: RemoteService): String {
        require(service.name.isNotBlank()) { "Enter a service name." }
        require(service.priceRupees >= 0) { "Service price cannot be negative." }
        val id = service.id.ifBlank { UUID.randomUUID().toString() }
        val payload = buildJsonObject {
            put("id", id)
            put("name", service.name.trim())
            put("category", service.category)
            put("description", service.description)
            put("price_paise", service.priceRupees * 100L)
            put("active", service.active)
            put("sort_order", service.sortOrder)
        }
        if (service.id.isBlank()) client.postgrest.from("service_catalog").insert(payload)
        else client.postgrest.from("service_catalog").update({
            set("name", service.name.trim())
            set("category", service.category)
            set("description", service.description)
            set("price_paise", service.priceRupees * 100L)
            set("active", service.active)
            set("sort_order", service.sortOrder)
        }) { filter { eq("id", id) } }

        // PostgREST can return a successful empty response when an update matches
        // no rows under RLS. Read back the exact row before telling the Admin it saved.
        val saved = loadServices().firstOrNull { it.id == id }
            ?: error("Supabase did not confirm this service. Refresh the catalogue and try again.")
        check(
            saved.name == service.name.trim() &&
                saved.category == service.category &&
                saved.description == service.description &&
                saved.priceRupees == service.priceRupees &&
                saved.active == service.active &&
                saved.sortOrder == service.sortOrder
        ) {
            "Supabase did not persist all service changes. Refresh the catalogue and try again."
        }
        return id
    }

    suspend fun reorderServices(orderedServiceIds: List<String>) {
        require(orderedServiceIds.distinct().size == orderedServiceIds.size) {
            "The service order contains duplicate IDs. Refresh and try again."
        }
        require(orderedServiceIds.all { it.isNotBlank() }) {
            "The service list contains an invalid ID. Refresh and try again."
        }
        val updatedRows = client.postgrest.rpc(
            "admin_reorder_service_catalog",
            buildJsonObject {
                put("p_ordered_service_ids", JsonArray(orderedServiceIds.map { JsonPrimitive(it) }))
            }
        ).decodeAs<Int>()
        check(updatedRows == orderedServiceIds.size) {
            "Supabase did not update every service priority. Refresh the catalogue and try again."
        }
        val savedOrder = loadServices().map { it.id }
        check(savedOrder == orderedServiceIds) {
            "Supabase did not return the requested service order. Refresh and try again."
        }
    }

    suspend fun saveOffer(offer: RemoteOffer): String {
        val id = offer.id.ifBlank { UUID.randomUUID().toString() }
        val payload = buildJsonObject {
            put("id", id)
            put("name", offer.name)
            put("description", offer.description)
            put("discount_type", offer.discountType)
            put("discount_value", offer.discountValue)
            put("minimum_sarees", offer.minimumSarees)
            put("active", offer.active)
        }
        if (offer.id.isBlank()) client.postgrest.from("offers").insert(payload)
        else client.postgrest.from("offers").update({
            set("name", offer.name)
            set("description", offer.description)
            set("discount_type", offer.discountType)
            set("discount_value", offer.discountValue)
            set("minimum_sarees", offer.minimumSarees)
            set("active", offer.active)
        }) { filter { eq("id", id) } }

        val saved = client.postgrest.from("offers").select {
            filter { eq("id", id) }
        }.decodeList<JsonObject>().firstOrNull()
            ?: error("Supabase did not confirm this offer. Refresh the offers list and try again.")
        check(
            saved.text("name") == offer.name &&
                saved.text("description") == offer.description &&
                saved.text("discount_type") == offer.discountType &&
                saved.number("discount_value").toInt() == offer.discountValue &&
                saved.number("minimum_sarees").toInt() == offer.minimumSarees &&
                saved.boolean("active") == offer.active
        ) {
            "Supabase did not persist all offer changes. Refresh the offers list and try again."
        }
        return id
    }

    suspend fun saveStaff(staff: RemoteStaff): String {
        val id = staff.id.ifBlank { UUID.randomUUID().toString() }
        val payload = buildJsonObject {
            put("id", id)
            put("full_name", staff.name)
            put("role_title", staff.title)
            put("phone", staff.phone)
            put("active", staff.active)
            put("availability_status", staff.availabilityStatus)
        }
        if (staff.id.isBlank()) client.postgrest.from("staff_members").insert(payload)
        else client.postgrest.from("staff_members").update({
            set("full_name", staff.name)
            set("role_title", staff.title)
            set("phone", staff.phone)
            set("active", staff.active)
            set("availability_status", staff.availabilityStatus)
        }) { filter { eq("id", id) } }
        return id
    }

    suspend fun saveCustomerProfile(
        name: String,
        phone: String,
        ageYears: Int?,
        sex: String?,
        heightCm: Double?
    ) {
        val userId = client.auth.currentSessionOrNull()?.user?.id
            ?: error("Customer session is not ready. Please try again.")
        val normalizedName = name.trim()
        val normalizedPhone = phone.trim()
        val normalizedSex = sex?.takeIf { it.isNotBlank() }
        require(normalizedName.length in 3..60) { "Name must contain at least 3 characters and no more than 60." }
        require(normalizedPhone.isNotBlank()) { "Your member mobile number is missing. Sign in again and retry." }
        require(ageYears == null || ageYears in 1..120) { "Enter an age from 1 to 120, or leave it blank." }
        require(normalizedSex == null || normalizedSex in setOf("Male", "Female", "Other", "Prefer not to say")) {
            "Choose a valid sex option or leave it blank."
        }
        require(heightCm == null || heightCm in 50.0..250.0) {
            "Enter a height between 50 and 250 cm, or leave it blank."
        }

        client.postgrest.from("app_profiles").upsert(buildJsonObject {
            put("user_id", userId)
            put("full_name", normalizedName)
            put("phone", normalizedPhone)
            put("age_years", ageYears?.let { JsonPrimitive(it) } ?: JsonNull)
            put("sex", normalizedSex?.let { JsonPrimitive(it) } ?: JsonNull)
            put("height_cm", heightCm?.let { JsonPrimitive(it) } ?: JsonNull)
        })

        val saved = client.postgrest.from("app_profiles")
            .select { filter { eq("user_id", userId) } }
            .decodeList<JsonObject>()
            .firstOrNull()
            ?: error("Supabase did not confirm the profile update. Check your connection and try again.")
        val savedAge = saved["age_years"]?.jsonPrimitive?.contentOrNull?.toIntOrNull()
        val savedSex = saved["sex"]?.jsonPrimitive?.contentOrNull
        val savedHeight = saved["height_cm"]?.jsonPrimitive?.contentOrNull?.toDoubleOrNull()
        check(
            saved["full_name"]?.jsonPrimitive?.contentOrNull == normalizedName &&
                saved["phone"]?.jsonPrimitive?.contentOrNull == normalizedPhone &&
                savedAge == ageYears &&
                savedSex == normalizedSex &&
                ((savedHeight == null && heightCm == null) ||
                    (savedHeight != null && heightCm != null && kotlin.math.abs(savedHeight - heightCm) < 0.01))
        ) {
            "Supabase did not persist the profile fields. Refresh your account and try again."
        }
    }

    suspend fun saveCustomerAddress(address: String, recipientName: String, phone: String) {
        val userId = client.auth.currentSessionOrNull()?.user?.id
            ?: error("Customer session is not ready. Please try again.")
        require(address.trim().length >= 8) { "Enter a complete service address." }
        client.postgrest.from("customer_addresses").insert(buildJsonObject {
            put("customer_id", userId)
            put("label", "Home")
            put("recipient_name", recipientName.trim())
            put("phone", phone.trim())
            put("address_line", address.trim())
            put("city", "Chennai")
            put("state", "Tamil Nadu")
        })
    }

    suspend fun replaceContentSection(section: String, items: List<RemoteContent>) {
        val payload = JsonArray(items.map { item ->
            buildJsonObject {
                put("content_key", item.key)
                put("title", item.title)
                put("body", item.body)
                put("sort_order", item.sortOrder)
                put("published", item.published)
            }
        })
        client.postgrest.rpc("admin_replace_content_section", buildJsonObject {
            put("p_section", section)
            put("p_items", payload)
        })
    }

    suspend fun saveBusinessSettings(slotCapacity: Int, travelChargeRupees: Int, upiId: String, supportPhone: String) {
        client.postgrest.from("business_settings").upsert(buildJsonObject {
            put("setting_key", "booking_slot_capacity")
            put("setting_value", buildJsonObject { put("capacity", slotCapacity.coerceIn(1, 50)) })
        })
        client.postgrest.from("business_settings").upsert(buildJsonObject {
            put("setting_key", "travel_charge_paise")
            put("setting_value", buildJsonObject { put("amountPaise", travelChargeRupees.coerceAtLeast(0) * 100) })
        })
        client.postgrest.from("business_settings").upsert(buildJsonObject {
            put("setting_key", "payment_upi")
            put("setting_value", buildJsonObject { put("value", upiId.trim()) })
        })
        client.postgrest.from("business_settings").upsert(buildJsonObject {
            put("setting_key", "support_phone")
            put("setting_value", buildJsonObject { put("value", supportPhone.trim()) })
        })
    }

    suspend fun updateExpense(expense: ExpenseRequest, id: String) {
        client.postgrest.from("expenses").update({
            set("title", expense.title)
            set("category", expense.category)
            set("expense_date", expense.expenseDate)
            set("amount_paise", expense.amountPaise)
            set("status", expense.status)
            set("vendor", expense.vendor)
            set("payment_method", expense.paymentMethod)
            set("recurring", expense.recurring)
            set("receipt_path", expense.receiptPath)
            set("notes", expense.notes)
        }) { filter { eq("id", id) } }
    }

    suspend fun updateExpenseStatus(id: String, status: String) {
        client.postgrest.from("expenses").update({ set("status", status) }) {
            filter { eq("id", id) }
        }
    }

    suspend fun deleteExpense(id: String) {
        client.postgrest.from("expenses").delete { filter { eq("id", id) } }
    }
}

data class BusinessSnapshot(
    val services: List<RemoteService>,
    val offers: List<RemoteOffer>,
    val bookings: List<RemoteBooking>,
    val staff: List<RemoteStaff>,
    val expenses: List<RemoteExpense>,
    val slotCapacity: Int,
    val travelChargeRupees: Int,
    val upiId: String,
    val supportPhone: String,
    val contentItems: List<RemoteContent>,
    val auditEvents: List<String>,
    val customerName: String,
    val customerPhone: String,
    val customerAgeYears: Int?,
    val customerSex: String,
    val customerHeightCm: Double?,
    val customerIsMember: Boolean,
    val customerAddresses: List<String>,
    val payments: List<RemotePayment>
)

data class RemotePayment(
    val id: String,
    val bookingId: String,
    val amountPaise: Long,
    val paymentType: String,
    val method: String,
    val reference: String,
    val createdAt: String
)

data class RemoteContent(
    val section: String,
    val key: String,
    val title: String,
    val body: String,
    val sortOrder: Int,
    val published: Boolean
)

data class RemoteService(
    val id: String,
    val name: String,
    val category: String,
    val description: String,
    val priceRupees: Int,
    val active: Boolean,
    val sortOrder: Int
)

data class RemoteOffer(
    val id: String,
    val name: String,
    val description: String,
    val discountType: String,
    val discountValue: Int,
    val minimumSarees: Int,
    val active: Boolean
)

data class RemoteStaff(
    val id: String,
    val name: String,
    val title: String,
    val phone: String,
    val active: Boolean,
    val availabilityStatus: String
)

data class RemoteExpense(
    val id: String,
    val title: String,
    val category: String,
    val expenseDate: String,
    val amountRupees: Int,
    val status: String,
    val vendor: String,
    val paymentMethod: String,
    val recurring: Boolean,
    val receiptPath: String
)

data class RemoteBooking(
    val id: String,
    val bookingCode: String,
    val customerId: String,
    val customerName: String,
    val customerPhone: String,
    val eventDate: String,
    val timeSlot: String,
    val rescheduleRequestedEventDate: String? = null,
    val rescheduleRequestedTimeSlot: String? = null,
    val locationType: String,
    val address: String,
    val instructions: String,
    val source: String,
    val status: String,
    val subtotalRupees: Int,
    val travelRupees: Int,
    val discountRupees: Int,
    val totalRupees: Int,
    val advanceDueRupees: Int,
    val advancePaidRupees: Int,
    val balancePaidRupees: Int = 0,
    val balanceDueRupees: Int,
    val refundRupees: Int = 0,
    val feedbackRating: Int = 0,
    val feedbackText: String = "",
    val balanceMethod: String = "",
    val statusBeforeRequest: String = "",
    val utr: String,
    val staffName: String,
    val items: List<RemoteBookingItem>
)

data class RemoteBookingItem(val service: RemoteService, val sareeLabel: String, val quantity: Int)

data class BookingRequest(
    val customerName: String,
    val customerPhone: String,
    val eventDate: String,
    val timeSlot: String,
    val locationType: String,
    val address: String = "",
    val instructions: String = "",
    val source: String = "DIRECT",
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
    val subtotalPaise: Long,
    val travelFeePaise: Long,
    val discountPaise: Long,
    val totalPaise: Long,
    val advanceDuePaise: Long
)

private fun JsonObject.requiredText(key: String): String =
    text(key).takeIf { it.isNotBlank() } ?: error("Missing '$key' in Supabase response.")

private fun JsonObject.text(key: String, default: String = ""): String =
    this[key]?.jsonPrimitive?.contentOrNull ?: default

private fun JsonObject.number(key: String, default: Long = 0L): Long =
    text(key).toLongOrNull() ?: default

private fun JsonObject.boolean(key: String, default: Boolean = false): Boolean =
    text(key).toBooleanStrictOrNull() ?: default

private fun JsonObject.toRemotePayment() = RemotePayment(
    id = text("id"),
    bookingId = text("booking_id"),
    amountPaise = number("amount_paise"),
    paymentType = text("payment_type"),
    method = text("method"),
    reference = text("reference"),
    createdAt = text("created_at")
)

private fun JsonObject.toRemoteContent() = RemoteContent(
    section = text("section"),
    key = text("content_key"),
    title = text("title"),
    body = text("body"),
    sortOrder = number("sort_order").toInt(),
    published = boolean("published")
)

private fun JsonObject.toRemoteService() = RemoteService(
    id = text("id"),
    name = text("name"),
    category = text("category"),
    description = text("description"),
    priceRupees = (number("price_paise") / 100L).toInt(),
    active = boolean("active"),
    sortOrder = number("sort_order").toInt()
)

private fun JsonObject.toRemoteOffer() = RemoteOffer(
    id = text("id"),
    name = text("name"),
    description = text("description"),
    discountType = text("discount_type", "PERCENTAGE"),
    discountValue = number("discount_value").toInt(),
    minimumSarees = number("minimum_sarees", 1).toInt(),
    active = boolean("active")
)

private fun JsonObject.toRemoteStaff() = RemoteStaff(
    id = text("id"),
    name = text("full_name"),
    title = text("role_title", "Draper"),
    phone = text("phone"),
    active = boolean("active"),
    availabilityStatus = text("availability_status", "AVAILABLE")
)

private fun JsonObject.toRemoteExpense() = RemoteExpense(
    id = text("id"),
    title = text("title"),
    category = text("category"),
    expenseDate = text("expense_date"),
    amountRupees = (number("amount_paise") / 100L).toInt(),
    status = text("status", "PAID"),
    vendor = text("vendor"),
    paymentMethod = text("payment_method", "UPI"),
    recurring = boolean("recurring"),
    receiptPath = text("receipt_path")
)
