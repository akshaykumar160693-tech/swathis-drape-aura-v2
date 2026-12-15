package com.swathisdrapeaura.app.demo

/**
 * Deterministic preview fixtures for design/flow validation.
 * All figures and people in this file are illustrative, not business records.
 * Replace this repository with Firebase-backed repositories after UI acceptance.
 */
object DemoFixtures {
    data class Service(val id: String, val name: String, val category: String, val priceRupees: Int, val description: String)
    data class Customer(val id: String, val name: String, val phone: String, val bookings: Int, val lifetimeValue: Int)
    data class Staff(val id: String, val name: String, val role: String, val assigned: Int, val completed: Int, val utilization: Double, val rating: Double)
    data class Booking(val id: String, val customer: String, val date: String, val slot: String, val service: String, val total: Int, val advance: Int, val balance: Int, val status: String, val staff: String, val source: String)
    data class Expense(val id: String, val title: String, val category: String, val date: String, val amount: Int, val status: String, val paymentMethod: String)
    data class Offer(val id: String, val title: String, val description: String, val usage: Int, val conversionPercent: Double, val active: Boolean)

    val services = listOf(
        Service("bridal", "Bridal Draping", "Draping", 1200, "Elegant bridal draping with secure pleats and finishing."),
        Service("madisar", "Madisar Draping", "Draping", 1500, "Traditional Madisar draping with careful styling."),
        Service("bridesmaid", "Bridesmaid Draping", "Draping", 600, "Neat, coordinated draping for bridesmaids and family."),
        Service("prepleated", "Pre-pleated Saree Draping", "Draping", 500, "Quick and polished draping for a pre-pleated saree."),
        Service("pressed", "Pressed Pleats", "Pre-pleating", 500, "Crisp pressed pleats, ready to wear."),
        Service("fluffy", "Fluffy Pleats", "Pre-pleating", 800, "Soft, voluminous pleats with a graceful finish.")
    )

    val customers = listOf(
        Customer("C001", "Priya R", "+91 98765 43210", 5, 9820),
        Customer("C002", "Meena S", "+91 98400 11223", 3, 4600),
        Customer("C003", "Kavitha M", "+91 98840 22334", 2, 3200),
        Customer("C004", "Anitha K", "+91 97910 33445", 1, 1200),
        Customer("C005", "Divya P", "+91 90030 44556", 4, 6100)
    )

    val staff = listOf(
        Staff("S001", "Priya", "Senior Draper", 72, 70, 97.2, 4.9),
        Staff("S002", "Meena", "Draper", 62, 58, 93.5, 4.8),
        Staff("S003", "Kavitha", "Assistant", 52, 50, 96.2, 4.8)
    )

    val bookings = listOf(
        Booking("SDA-2026-0847", "Priya R", "20 Dec 2026", "09:00 AM", "Bridal Draping", 1200, 240, 960, "Confirmed", "Priya", "Instagram"),
        Booking("SDA-2026-0846", "Meena S", "20 Dec 2026", "11:00 AM", "Madisar Draping", 1500, 300, 1200, "Approved – Awaiting Advance", "Unassigned", "WhatsApp"),
        Booking("SDA-2026-0845", "Kavitha M", "21 Dec 2026", "10:00 AM", "Bridesmaid Draping", 600, 0, 600, "Request Submitted", "Unassigned", "Referral"),
        Booking("SDA-2026-0844", "Anitha K", "22 Dec 2026", "08:00 AM", "Fluffy Pleats", 800, 160, 640, "Advance Verified – Confirmed", "Meena", "Direct"),
        Booking("SDA-2026-0843", "Divya P", "18 Dec 2026", "02:00 PM", "Pressed Pleats", 500, 100, 400, "Completed – Balance Settled", "Kavitha", "Instagram"),
        Booking("SDA-2026-0842", "Priya R", "17 Dec 2026", "04:00 PM", "Pre-pleated Saree Draping", 500, 100, 400, "Cancelled", "Unassigned", "WhatsApp")
    )

    val expenses = listOf(
        Expense("E001", "Local travel", "Travel & Logistics", "20 Dec 2026", 1800, "Paid", "UPI"),
        Expense("E002", "Pleating materials", "Materials & Supplies", "19 Dec 2026", 2400, "Paid", "Cash"),
        Expense("E003", "Instagram promotion", "Marketing & Ads", "18 Dec 2026", 3000, "Paid", "UPI"),
        Expense("E004", "Equipment maintenance", "Equipment", "17 Dec 2026", 1200, "Pending", "Bank transfer"),
        Expense("E005", "Staff payout", "Staff Payments", "16 Dec 2026", 6200, "Paid", "UPI")
    )

    val offers = listOf(
        Offer("O001", "December Delight", "20% off on 2+ sarees", 48, 42.9, true),
        Offer("O002", "Bridal Special", "Flat ₹500 off", 32, 38.6, true),
        Offer("O003", "Festive Combo", "Book 3+ services", 28, 31.5, true),
        Offer("O004", "Referral Reward", "₹300 for both", 18, 25.7, true)
    )

    // Illustrative BI board values. Kept separate from operational ledger totals.
    val bi = mapOf(
        "totalRevenue" to 648000,
        "totalExpenses" to 227500,
        "netOperatingProfit" to 420500,
        "outstandingBalance" to 82000,
        "advanceReceived" to 129600,
        "balanceReceived" to 518400,
        "actualCashCollected" to 572400,
        "refundTotal" to 12000,
        "totalCustomers" to 612,
        "newCustomers" to 148,
        "repeatCustomers" to 464,
        "totalBookings" to 186,
        "completedJobs" to 178
    )
}
