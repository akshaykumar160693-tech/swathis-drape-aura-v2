package com.swathisdrapeaura.app

import com.swathisdrapeaura.app.data.remote.RemoteBooking
import com.swathisdrapeaura.app.data.remote.RemoteExpense
import com.swathisdrapeaura.app.data.remote.RemoteOffer
import com.swathisdrapeaura.app.data.remote.RemoteService
import com.swathisdrapeaura.app.data.remote.RemoteStaff
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val bookingDateFormatter = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)

internal fun RemoteService.toPreviewService(index: Int) = BoutiqueService(
    id = 7 + ((id.ifBlank { "service-$index" }).hashCode() and 0x3fffffff),
    name = name,
    category = category,
    price = priceRupees,
    description = description,
    active = active,
    backendId = id,
    sortOrder = sortOrder
)

internal fun RemoteOffer.toPreviewOffer() = PreviewOffer(
    name = name,
    detail = description,
    active = active,
    discountPercent = if (discountType == "PERCENTAGE") discountValue else 0,
    flatDiscount = if (discountType == "FLAT") discountValue else 0,
    minSarees = minimumSarees,
    backendId = id
)

internal fun RemoteStaff.toPreviewStaff() = PreviewStaff(
    name = name,
    title = title,
    active = active,
    leave = when (availabilityStatus) {
        "ON_LEAVE" -> "On Leave"
        "UNAVAILABLE" -> "Unavailable"
        else -> "Available"
    },
    backendId = id,
    phone = phone
)

internal fun RemoteExpense.toPreviewExpense() = PreviewExpense(
    id = id,
    title = title,
    category = category,
    date = runCatching { LocalDate.parse(expenseDate).format(bookingDateFormatter) }.getOrDefault(expenseDate),
    amount = amountRupees,
    status = if (status == "PENDING") "Pending" else "Paid",
    vendor = vendor,
    method = paymentMethod,
    recurring = recurring,
    receiptUri = receiptPath,
    backendId = id
)

internal fun RemoteBooking.toPreviewBooking(services: Map<String, BoutiqueService>): PreviewBooking {
    val lines = buildList {
        var sequence = 0
        items.forEach { item ->
            val service = services[item.service.id] ?: item.service.toPreviewService(sequence)
            repeat(item.quantity.coerceAtLeast(1)) {
                add(CartLine(++sequence, item.sareeLabel.ifBlank { "Saree $sequence" }, service))
            }
        }
    }
    val uiStatus = when (status) {
        "REQUESTED" -> "Request Submitted"
        "APPROVED_AWAITING_ADVANCE" -> "Approved – Awaiting Advance"
        "REJECTED" -> "Rejected"
        "UTR_SUBMITTED" -> "UTR Submitted – Awaiting Verification"
        "ADVANCE_VERIFIED_CONFIRMED" -> "Advance Verified – Confirmed"
        "ASSIGNED" -> "Assigned"
        "IN_PROGRESS" -> "In Progress"
        "COMPLETED", "COMPLETED_AWAITING_BALANCE" ->
            if (balanceDueRupees > 0) "Completed – Awaiting Balance" else "Completed – Balance Settled"
        "CANCELLED" -> "Cancelled"
        "REFUND_PENDING" -> "Refund Pending"
        "REFUNDED" -> "Cancelled – Refund Processed"
        "CANCELLATION_REQUESTED" -> "Cancellation Requested"
        "RESCHEDULE_REQUESTED" -> "Reschedule Requested"
        else -> status
    }
    val displayDate = if (status == "RESCHEDULE_REQUESTED") {
        rescheduleRequestedEventDate?.let { runCatching { LocalDate.parse(it).format(bookingDateFormatter) }.getOrDefault(it) }
    } else null
    val displaySlot = if (status == "RESCHEDULE_REQUESTED") rescheduleRequestedTimeSlot else null

    return PreviewBooking(
        id = bookingCode,
        customer = customerName,
        phone = customerPhone,
        date = displayDate ?: runCatching { LocalDate.parse(eventDate).format(bookingDateFormatter) }.getOrDefault(eventDate),
        slot = displaySlot ?: timeSlot,
        location = if (locationType == "STUDIO_VISIT") "Studio visit" else "Home service",
        address = address,
        lines = lines,
        status = uiStatus,
        utr = utr,
        staff = staffName,
        travel = travelRupees,
        discount = discountRupees,
        balanceSettled = balanceDueRupees == 0 && advancePaidRupees > 0 && status in setOf("COMPLETED", "COMPLETED_AWAITING_BALANCE"),
        advanceCollected = advancePaidRupees,
        balanceCollected = balancePaidRupees,
        balanceDueOverride = balanceDueRupees,
        refund = refundRupees,
        source = source,
        instructions = instructions,
        balanceMethod = balanceMethod,
        rescheduleFromStatus = statusBeforeRequest.takeIf { status == "RESCHEDULE_REQUESTED" },
        backendId = id
    )
}
