package com.swathisdrapeaura.app

// Shared preview models and seed data. Kept separate from UI code for maintainability.
internal data class BoutiqueService(
    val id: Int, val name: String, val category: String, val price: Int,
    val description: String, val active: Boolean = true, val backendId: String? = null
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

internal val starterServices = listOf(
    BoutiqueService(1, "Bridal Draping", "Draping", 1200, "Traditional and contemporary bridal draping with secure pleats and refined finishing.", backendId = "10000000-0000-4000-8000-000000000001"),
    BoutiqueService(2, "Madisar Draping", "Draping", 1400, "Authentic Madisar styling with careful, comfortable pleating.", backendId = "10000000-0000-4000-8000-000000000002"),
    BoutiqueService(3, "Bridesmaid Draping", "Draping", 600, "Coordinated saree draping for bridesmaids, family and special guests.", backendId = "10000000-0000-4000-8000-000000000003"),
    BoutiqueService(4, "Pre-pleated Saree Draping", "Draping", 500, "A neat and polished drape for pre-pleated sarees.", backendId = "10000000-0000-4000-8000-000000000004"),
    BoutiqueService(5, "Pressed Pleats", "Pre-pleating", 500, "Crisp pressed pleats, prepared for easy wearing.", backendId = "10000000-0000-4000-8000-000000000005"),
    BoutiqueService(6, "Fluffy Pleats", "Pre-pleating", 800, "Soft, voluminous pleats with a graceful finish.", backendId = "10000000-0000-4000-8000-000000000006")
)

internal fun demoBookings(): List<PreviewBooking> {
    fun line(id: Int, saree: String, serviceId: Int) = CartLine(id, saree, starterServices.first { it.id == serviceId })
    return listOf(
        PreviewBooking("SDA-2026-0847", "Priya R", "+91 98765 43210", "20 Dec 2026", "09:00 AM", "Home service", "Anna Nagar, Chennai", listOf(line(1, "Bride", 1)), "Assigned", "DEMO-UTR-0847", "Priya", source = "Instagram"),
        PreviewBooking("SDA-2026-0846", "Meena S", "+91 98400 11223", "20 Dec 2026", "11:00 AM", "Home service", "Mogappair, Chennai", listOf(line(2, "Saree 1", 2)), "Approved – Awaiting Advance", source = "WhatsApp"),
        PreviewBooking("SDA-2026-0845", "Kavitha M", "+91 98840 22334", "21 Dec 2026", "10:00 AM", "Studio visit", "Swathi’s Studio, Chennai", listOf(line(3, "Saree 1", 3)), "Request Submitted", source = "Referral"),
        PreviewBooking("SDA-2026-0844", "Anitha K", "+91 97910 33445", "22 Dec 2026", "08:00 AM", "Home service", "Avadi, Chennai", listOf(line(4, "Saree 1", 6)), "Assigned", "DEMO-UTR-0844", "Meena", source = "Direct"),
        PreviewBooking("SDA-2026-0843", "Divya P", "+91 90030 44556", "18 Dec 2026", "02:00 PM", "Studio visit", "Swathi’s Studio, Chennai", listOf(line(5, "Saree 1", 5)), "Completed – Balance Settled", "DEMO-UTR-0843", "Kavitha", balanceSettled = true, feedback = 5, balanceCollected = 400),
        PreviewBooking("SDA-2026-0842", "Priya R", "+91 98765 43210", "17 Dec 2026", "04:00 PM", "Home service", "Anna Nagar, Chennai", listOf(line(6, "Saree 1", 4)), "Cancelled", source = "WhatsApp"),
        PreviewBooking("SDA-2026-0841", "Priya R", "+91 98765 43210", "23 Dec 2026", "10:00 AM", "Home service", "Anna Nagar, Chennai", listOf(line(7, "Bride", 1), line(8, "Mother", 3)), "UTR Submitted – Awaiting Verification", "DEMO-UTR-9012", source = "Instagram"),
        PreviewBooking("SDA-2026-0848", "Guest Customer", "+91 98765 43210", "24 Dec 2026", "11:00 AM", "Home service", "12, Lake View Street, Anna Nagar, Chennai", listOf(line(9, "Bride", 1)), "Approved – Awaiting Advance", source = "Direct")
    )
}

