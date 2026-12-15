package com.swathisdrapeaura.app.domain.workflow

import com.swathisdrapeaura.app.domain.model.BookingStatus

/** The single source of truth for allowed lifecycle transitions in the client. Server functions enforce them again. */
object BookingWorkflow {
    private val transitions = mapOf(
        BookingStatus.REQUESTED to setOf(BookingStatus.APPROVED_AWAITING_ADVANCE, BookingStatus.REJECTED),
        BookingStatus.APPROVED_AWAITING_ADVANCE to setOf(BookingStatus.UTR_SUBMITTED, BookingStatus.EXPIRED, BookingStatus.CANCELLATION_REQUESTED),
        BookingStatus.UTR_SUBMITTED to setOf(BookingStatus.ADVANCE_VERIFIED_CONFIRMED, BookingStatus.APPROVED_AWAITING_ADVANCE),
        BookingStatus.ADVANCE_VERIFIED_CONFIRMED to setOf(BookingStatus.ASSIGNED, BookingStatus.CANCELLATION_REQUESTED),
        BookingStatus.ASSIGNED to setOf(BookingStatus.ACCEPTED, BookingStatus.CANCELLATION_REQUESTED),
        BookingStatus.ACCEPTED to setOf(BookingStatus.TRAVELLING, BookingStatus.CANCELLATION_REQUESTED),
        BookingStatus.TRAVELLING to setOf(BookingStatus.ARRIVED),
        BookingStatus.ARRIVED to setOf(BookingStatus.IN_PROGRESS),
        BookingStatus.IN_PROGRESS to setOf(BookingStatus.COMPLETED),
        BookingStatus.COMPLETED to setOf(BookingStatus.REFUND_PENDING),
        BookingStatus.CANCELLATION_REQUESTED to setOf(BookingStatus.CANCELLED, BookingStatus.REQUESTED, BookingStatus.REFUND_PENDING),
        BookingStatus.REFUND_PENDING to setOf(BookingStatus.PARTIALLY_REFUNDED, BookingStatus.REFUNDED),
        BookingStatus.PARTIALLY_REFUNDED to setOf(BookingStatus.REFUNDED),
        BookingStatus.RESCHEDULE_REQUESTED to setOf(BookingStatus.REQUESTED, BookingStatus.CANCELLED),
    )

    fun allowedNext(current: BookingStatus): Set<BookingStatus> = transitions[current].orEmpty()

    fun canTransition(current: BookingStatus, next: BookingStatus): Boolean = next in allowedNext(current)

    fun requireTransition(current: BookingStatus, next: BookingStatus) {
        require(canTransition(current, next)) { "Invalid booking transition: $current -> $next" }
    }
}
