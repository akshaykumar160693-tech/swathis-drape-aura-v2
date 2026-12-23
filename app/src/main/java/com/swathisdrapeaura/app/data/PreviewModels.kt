package com.swathisdrapeaura.app

// Shared preview models and seed data. Kept separate from UI code for maintainability.
internal data class BoutiqueService(
    val id: Int, val name: String, val category: String, val price: Int,
    val description: String, val active: Boolean = true, val backendId: String? = null,
    val sortOrder: Int = 0
)
internal data class CartLine(val id: Int, val saree: String, val service: BoutiqueService)
internal data class PreviewBooking(
    val id: String, val customer: String, val phone: String, val date: String, val slot: String,
    val location: String, val address: String, val lines: List<CartLine>, val status: String,
    val utr: String = "", val staff: String = "Unassigned",
    val travel: Int = 0, val discount: Int = 0, val balanceSettled: Boolean = false,
    val refund: Int = 0, val feedback: Int = 0, val source: String = "Instagram",
    val instructions: String = "", val policyAccepted: Boolean = true,
    val balanceCollected: Int = 0, val advanceCollected: Int = 0, val balanceDueOverride: Int? = null,
    val rescheduleFromStatus: String? = null, val balanceMethod: String = "",
    val referencePhotos: List<String> = emptyList(), val backendId: String? = null
) {
    val subtotal: Int get() = lines.sumOf { it.service.price }
    val total: Int get() = (subtotal + travel - discount).coerceAtLeast(0)
    val advance: Int get() = (total + 4) / 5
    val balance: Int get() = if (balanceSettled || status in listOf("Rejected", "Cancelled", "Cancelled – Refund Processed", "Refund Pending")) 0 else balanceDueOverride ?: (total - if (status.contains("Advance Verified") || status == "Assigned" || status in listOf("Accepted", "Travelling", "Arrived", "In Progress", "Completed – Awaiting Balance", "Completed – Balance Settled")) advance else 0).coerceAtLeast(0)
}
internal data class PreviewExpense(
    val id: String, val title: String, val category: String, val date: String,
    val amount: Int, val status: String, val vendor: String, val method: String, val recurring: Boolean = false, val receiptUri: String = "", val backendId: String? = null
)
internal data class PreviewStaff(val name: String, val title: String, val active: Boolean = true, val leave: String = "Available", val backendId: String? = null, val phone: String = "")
internal data class PreviewOffer(val name: String, val detail: String, val active: Boolean = true, val discountPercent: Int = 0, val flatDiscount: Int = 0, val minSarees: Int = 1, val backendId: String? = null)
internal data class ContentFaq(val question: String, val answer: String)
internal data class ContentTestimonial(val author: String, val quote: String)
