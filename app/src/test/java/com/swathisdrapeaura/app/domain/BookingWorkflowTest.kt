package com.swathisdrapeaura.app.domain

import com.swathisdrapeaura.app.domain.model.Money
import com.swathisdrapeaura.app.domain.model.calculateAdvance
import com.swathisdrapeaura.app.domain.model.BookingStatus
import com.swathisdrapeaura.app.domain.workflow.BookingWorkflow
import org.junit.Assert.*
import org.junit.Test

class BookingWorkflowTest {
    @Test fun advanceIsExactlyTwentyPercentRoundedUpToPaise() {
        assertEquals(20_000L, calculateAdvance(Money(100_000)).paise)
        assertEquals(1L, calculateAdvance(Money(1)).paise)
        assertEquals(21L, calculateAdvance(Money(101)).paise)
    }
    @Test fun adminMustApproveBeforeUtrCanBeSubmitted() {
        assertFalse(BookingWorkflow.canTransition(BookingStatus.REQUESTED, BookingStatus.UTR_SUBMITTED))
        assertTrue(BookingWorkflow.canTransition(BookingStatus.REQUESTED, BookingStatus.APPROVED_AWAITING_ADVANCE))
        assertTrue(BookingWorkflow.canTransition(BookingStatus.APPROVED_AWAITING_ADVANCE, BookingStatus.UTR_SUBMITTED))
    }
    @Test fun staffCannotSkipOperationalSteps() {
        assertFalse(BookingWorkflow.canTransition(BookingStatus.ASSIGNED, BookingStatus.COMPLETED))
        assertTrue(BookingWorkflow.canTransition(BookingStatus.ASSIGNED, BookingStatus.ACCEPTED))
        assertTrue(BookingWorkflow.canTransition(BookingStatus.IN_PROGRESS, BookingStatus.COMPLETED))
    }
}
