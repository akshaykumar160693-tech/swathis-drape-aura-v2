package com.swathisdrapeaura.app.domain.model

/** All money is represented in paise. Never use floating point for payment calculations. */
@JvmInline
value class Money(val paise: Long) {
    init { require(paise >= 0L) { "Money cannot be negative" } }
    operator fun plus(other: Money) = Money(Math.addExact(paise, other.paise))
    operator fun minus(other: Money): Money {
        require(paise >= other.paise) { "Money result cannot be negative" }
        return Money(paise - other.paise)
    }
    companion object { val ZERO = Money(0); fun rupees(value: Long) = Money(Math.multiplyExact(value, 100L)) }
}

enum class ServiceCategory { DRAPING, PRE_PLEATING }

data class BoutiqueService(
    val id: String,
    val name: String,
    val description: String,
    val price: Money,
    val category: ServiceCategory,
    val active: Boolean = true,
    val imageUrl: String? = null,
    val displayOrder: Int = 0,
) {
    init { require(id.isNotBlank()); require(name.isNotBlank()) }
}

data class SareeServiceItem(
    val id: String,
    val sareeLabel: String,
    val serviceId: String,
    val serviceNameSnapshot: String,
    val unitPriceSnapshot: Money,
    val quantity: Int = 1,
) {
    init { require(id.isNotBlank()); require(sareeLabel.isNotBlank()); require(quantity in 1..12) }
    val lineTotal: Money get() = Money(Math.multiplyExact(unitPriceSnapshot.paise, quantity.toLong()))
}

enum class ServiceLocation { HOME, STUDIO }

data class BookingDraft(
    val items: List<SareeServiceItem>,
    val eventDateIso: String,
    val slotId: String,
    val location: ServiceLocation,
    val address: String,
    val instructions: String = "",
    val referenceImagePaths: List<String> = emptyList(),
    val policyVersionAccepted: String,
) {
    init {
        require(items.isNotEmpty()) { "At least one saree/service is required" }
        require(items.size <= 12) { "A booking can contain at most 12 saree items" }
        require(eventDateIso.isNotBlank() && slotId.isNotBlank())
        require(address.isNotBlank())
        require(policyVersionAccepted.isNotBlank())
        require(referenceImagePaths.size <= 10)
    }
    val serviceSubtotal: Money get() = items.fold(Money.ZERO) { total, item -> total + item.lineTotal }
}

enum class BookingStatus {
    REQUESTED,
    APPROVED_AWAITING_ADVANCE,
    REJECTED,
    UTR_SUBMITTED,
    ADVANCE_VERIFIED_CONFIRMED,
    ASSIGNED,
    ACCEPTED,
    TRAVELLING,
    ARRIVED,
    IN_PROGRESS,
    COMPLETED,
    CANCELLATION_REQUESTED,
    CANCELLED,
    REFUND_PENDING,
    PARTIALLY_REFUNDED,
    REFUNDED,
    RESCHEDULE_REQUESTED,
    EXPIRED,
}

data class BookingFinancials(
    val bookingValue: Money,
    val travelCharge: Money = Money.ZERO,
    val discount: Money = Money.ZERO,
    val advanceDue: Money,
    val advanceCollected: Money = Money.ZERO,
    val balanceDue: Money,
    val balanceCollected: Money = Money.ZERO,
    val refunded: Money = Money.ZERO,
) {
    val payableTotal: Money get() = bookingValue + travelCharge - discount
}

data class BookingRecord(
    val id: String,
    val customerUid: String,
    val draft: BookingDraft,
    val status: BookingStatus,
    val financials: BookingFinancials,
    val assignedStaffUid: String? = null,
    val utr: String? = null,
    val policyVersion: String = draft.policyVersionAccepted,
) {
    init { require(id.isNotBlank()); require(customerUid.isNotBlank()) }
}

/** Required advance is 20%; round up to the next paise to avoid under-collection. */
fun calculateAdvance(total: Money): Money = Money((Math.multiplyExact(total.paise, 20L) + 99L) / 100L)
