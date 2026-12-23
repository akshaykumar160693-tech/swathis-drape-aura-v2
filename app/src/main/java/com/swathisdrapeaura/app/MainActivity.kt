package com.swathisdrapeaura.app

import android.app.Activity
import android.os.Bundle
import android.content.Intent
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.core.view.WindowCompat
import androidx.activity.compose.setContent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.animation.core.tween
import androidx.compose.animation.togetherWith
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.unit.*
import kotlinx.coroutines.delay
import java.text.NumberFormat
import java.util.Locale

import com.swathisdrapeaura.app.ui.theme.AuraPalette
import com.swathisdrapeaura.app.domain.model.MediaCollection
import com.swathisdrapeaura.app.ui.media.PublishedMediaImage
import com.swathisdrapeaura.app.ui.media.MediaManagementScreen
import com.swathisdrapeaura.app.ui.media.rememberPublishedMediaAssets
import coil.compose.AsyncImage
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import com.swathisdrapeaura.app.data.remote.*

private val PrimaryText = AuraPalette.TextPrimary
private val AccentRose = AuraPalette.AccentRose
private val Champagne = AuraPalette.Champagne
private val Canvas = AuraPalette.Background
private val BorderSubtle = AuraPalette.Border
private val SecondaryText = AuraPalette.TextSecondary
private val SelectedSurface = AuraPalette.SurfaceSelected
private val SurfaceCard = AuraPalette.Surface
private val SurfaceRaised = AuraPalette.SurfaceRaised
private val SurfaceHeader = AuraPalette.Header
private val SurfaceOverlay = AuraPalette.ImageOverlay
private val AccentPanel = AuraPalette.AccentPanel
private val OnChampagne = AuraPalette.OnChampagne
private val QrInk = AuraPalette.QrInk
private val Success = AuraPalette.Success
private val Warning = AuraPalette.Warning

private fun money(value: Int): String = "₹" + NumberFormat.getIntegerInstance(Locale("en", "IN")).format(value)
private val bookingDateParser = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)
private fun toIsoBookingDate(value: String): String = LocalDate.parse(value.trim(), bookingDateParser).toString()

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = android.graphics.Color.rgb(18, 14, 20)
        window.navigationBarColor = android.graphics.Color.rgb(18, 14, 20)
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }
        // A new Activity task is a fresh app launch. Clear a stale Admin login
        // before the Compose startup session check can route into Admin again.
        setContent {
            AuraDemoApp(clearAdminSessionOnStartup = savedInstanceState == null)
        }
    }
}

private enum class Workspace { CUSTOMER, ADMIN }
private enum class Page {
    SPLASH, ONBOARDING, LOGIN, MEMBER_CHOICE, MEMBER_LOGIN, MEMBER_REGISTER, HOME, SERVICES, SERVICE_DETAIL, STYLE_DISCOVERY, GALLERY, OFFERS, FAQ,
    WISHLIST, PROFILE, ADDRESSES, BOOKING_CART, BOOKING_SCHEDULE, BOOKING_LOCATION, BOOKING_SUMMARY,
    REQUEST_SUBMITTED, BOOKINGS, BOOKING_DETAIL, RECEIPT, UPI_PAYMENT, UTR_SUBMISSION, CANCELLATION_POLICY,
    CANCELLATION_REQUEST, CANCELLATION_REVIEW, REFUND_MANAGEMENT, RESCHEDULE_REQUEST, RESCHEDULE_REVIEW, FEEDBACK,
    ADMIN_DASHBOARD, ADMIN_BOOKINGS, ADMIN_BOOKING_DETAIL, CALENDAR, STAFF_ASSIGNMENT, PAYMENTS,
    PAYMENT_LEDGER, EXPENSES, CUSTOMERS, CUSTOMER_DETAIL, SERVICE_ADMIN, OFFERS_ADMIN, CONTENT_ADMIN,
    STAFF_ADMIN, REPORTS, BI, SETTINGS, AUDIT, ADMIN_MORE, MEDIA_MANAGEMENT
}

@Composable
private fun AuraDemoApp(clearAdminSessionOnStartup: Boolean = false) {
    val context = LocalContext.current
    val authScope = rememberCoroutineScope()
    var csvPayload by remember { mutableStateOf("") }
    val csvExportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(csvPayload) }
            }.onSuccess { /* file saved by document provider */ }
             .onFailure { /* surfaced through the preview message below */ }
        }
    }
    var workspace by remember { mutableStateOf(Workspace.CUSTOMER) }
    var page by remember { mutableStateOf(Page.SPLASH) }
    var previousPage by remember { mutableStateOf(Page.HOME) }
    var selectedService by remember { mutableStateOf(BoutiqueService(0, "", "", 0, "")) }
    var selectedBookingId by remember { mutableStateOf("") }
    var bannerIndex by remember { mutableIntStateOf(0) }
    val carouselTitles = remember { mutableStateListOf("Celebrate every occasion in style", "Grace in every fold", "Your special day, beautifully draped", "Traditional elegance, modern finish", "Make every moment memorable", "Beautifully styled for every celebration", "Elegance in every detail", "The art of graceful draping") }
    var promoHeadline by remember { mutableStateOf("DECEMBER DRAPING OFFERS") }
    var promoCaption by remember { mutableStateOf("Book 2+ sarees and explore seasonal offers.") }
    val galleryContent = remember { mutableStateListOf("Bridal Draping", "Traditional Madisar", "Bridesmaid Styling", "Pre-pleated Sarees", "Pressed Pleats", "Fluffy Pleats") }
    val testimonials = remember { mutableStateListOf(ContentTestimonial("Priya R", "Beautiful pleats and a graceful finish."), ContentTestimonial("Meena S", "Very patient, professional and punctual."), ContentTestimonial("Kavitha M", "Loved the traditional draping style.")) }
    val faqItems = remember { mutableStateListOf(
        ContentFaq("When is my booking confirmed?", "Only after admin approval and manual verification of the 20% advance payment."),
        ContentFaq("Can I book multiple sarees?", "Yes. Add each saree separately and choose its service."),
        ContentFaq("Are home service charges applicable?", "Travel charges may apply and are confirmed by the admin."),
        ContentFaq("How do I pay the balance?", "The remaining balance is paid directly to Swathi in cash or UPI."),
        ContentFaq("How will I receive updates?", "Customer updates are sent through WhatsApp after the provider is configured.")
    ) }
    var menuExpanded by remember { mutableStateOf(false) }
    var showExitDialog by remember { mutableStateOf(false) }
    var selectedOffer by remember { mutableStateOf("No offer") }
    var search by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("All") }
    var savedSearch by remember { mutableStateOf("") }
    var savedCategory by remember { mutableStateOf("All") }
    val services = remember { mutableStateListOf<BoutiqueService>() }
    val bookings: SnapshotStateList<PreviewBooking> = remember { mutableStateListOf() }
    val payments = remember { mutableStateListOf<RemotePayment>() }
    val expenses = remember { mutableStateListOf<PreviewExpense>() }
    val staff = remember { mutableStateListOf<PreviewStaff>() }
    val offers = remember { mutableStateListOf<PreviewOffer>() }
    val businessDataSource = remember { SupabaseBusinessDataSource() }
    var businessDataLoading by remember { mutableStateOf(false) }
    var businessDataLoaded by remember { mutableStateOf(false) }
    var businessMutationInProgress by remember { mutableStateOf(false) }
    var profileSaveInProgress by remember { mutableStateOf(false) }
    var signOutInProgress by remember { mutableStateOf(false) }
    var serviceLoadError by remember { mutableStateOf("") }
    var serviceLoading by remember { mutableStateOf(false) }
    var isSubmittingBooking by remember { mutableStateOf(false) }
    val cart = remember { mutableStateListOf<CartLine>() }
    val wishlist = remember { mutableStateListOf<Int>() }
    val addresses = remember { mutableStateListOf<String>() }
    val audit = remember { mutableStateListOf("App opened") }

    var customerName by remember { mutableStateOf("Guest Customer") }
    var phone by remember { mutableStateOf("") }
    var isCustomerMember by remember { mutableStateOf(false) }
    var customerAgeYears by remember { mutableStateOf<Int?>(null) }
    var customerSex by remember { mutableStateOf("") }
    var customerHeightCm by remember { mutableStateOf<Double?>(null) }
    var memberAuthBusy by remember { mutableStateOf(false) }
    var memberAuthError by remember { mutableStateOf("") }
    var sareeLabel by remember { mutableStateOf("Bride") }
    var eventDate by remember { mutableStateOf("21 Dec 2026") }
    var timeSlot by remember { mutableStateOf("10:00 AM") }
    var serviceLocation by remember { mutableStateOf("Home service") }
    var address by remember { mutableStateOf("") }
    var instructions by remember { mutableStateOf("") }
    var cancellationAccepted by remember { mutableStateOf(true) }
    var utr by remember { mutableStateOf("") }
    var cancellationReason by remember { mutableStateOf("Change of plans") }
    var feedbackText by remember { mutableStateOf("") }
    var feedbackRating by remember { mutableIntStateOf(5) }
    var refundAmountInput by remember { mutableStateOf("") }
    var newServiceName by remember { mutableStateOf("") }
    var newServicePrice by remember { mutableStateOf("") }
    var newOfferName by remember { mutableStateOf("") }
    var newOfferDetail by remember { mutableStateOf("") }
    var newOfferType by remember { mutableStateOf("Percentage") }
    var newOfferValue by remember { mutableStateOf("10") }
    var newOfferMinimum by remember { mutableStateOf("2") }
    var newStaffName by remember { mutableStateOf("") }
    var settingUpi by remember { mutableStateOf("UPI details to be confirmed") }
    var balancePaymentMethod by remember { mutableStateOf("UPI") }
    var supportPhone by remember { mutableStateOf("+91 98765 43210") }
    var slotCapacity by remember { mutableIntStateOf(4) }
    var travelCharge by remember { mutableIntStateOf(150) }
    var selectedFilter by remember { mutableStateOf("All") }
    var myBookingsFilter by remember { mutableStateOf("All") }
    var selectedCustomer by remember { mutableStateOf("Priya R") }
    var toast by remember { mutableStateOf("") }
    var paymentScreenshotUri by remember { mutableStateOf("") }
    val referencePhotoUris = remember { mutableStateListOf<String>() }
    var activeBiTab by remember { mutableStateOf("Overview") }
    var activeDateRange by remember { mutableStateOf("This Month") }
    var adminSessionResolved by remember { mutableStateOf(false) }

    fun notify(message: String) { toast = message }
    fun booking(id: String): PreviewBooking? = bookings.firstOrNull { it.id == id }

    suspend fun refreshBusinessData() {
        businessDataLoading = true
        serviceLoading = true
        try {
            // Load the catalogue first so unrelated Admin data cannot hide "Our Services".
            val serviceLoad = runCatching { businessDataSource.loadServices() }
            val preloadedServices = serviceLoad.getOrNull()
            if (preloadedServices != null) {
                val independentlyMapped = preloadedServices.mapIndexed { index, service -> service.toPreviewService(index) }
                services.clear()
                services.addAll(independentlyMapped)
                serviceLoadError = ""
                serviceLoading = false
                if (selectedService.backendId !in independentlyMapped.filter { it.active }.map { it.backendId }) {
                    independentlyMapped.firstOrNull { it.active }?.let { selectedService = it }
                }
            } else {
                services.clear()
                serviceLoadError = serviceLoad.exceptionOrNull()?.message
                    ?: "Unable to load services from Supabase."
                serviceLoading = false
            }

            val snapshot = businessDataSource.loadSnapshot(preloadedServices)
            val mappedServices = snapshot.services.mapIndexed { index, service -> service.toPreviewService(index) }
            val serviceMap = mappedServices.mapNotNull { service -> service.backendId?.let { it to service } }.toMap()
            services.clear()
            services.addAll(mappedServices)
            serviceLoadError = ""
            serviceLoading = false
            if (selectedService.backendId !in mappedServices.filter { it.active }.map { it.backendId }) {
                mappedServices.firstOrNull { it.active }?.let { selectedService = it }
            }
            offers.clear()
            offers.addAll(snapshot.offers.map { it.toPreviewOffer() })
            staff.clear()
            staff.addAll(snapshot.staff.map { it.toPreviewStaff() })
            expenses.clear()
            expenses.addAll(snapshot.expenses.map { it.toPreviewExpense() })
            bookings.clear()
            bookings.addAll(snapshot.bookings.map { it.toPreviewBooking(serviceMap) })
            payments.clear()
            payments.addAll(snapshot.payments)
            if (selectedBookingId.isBlank() || bookings.none { it.id == selectedBookingId }) {
                selectedBookingId = bookings.firstOrNull()?.id.orEmpty()
            }
            slotCapacity = snapshot.slotCapacity
            travelCharge = snapshot.travelChargeRupees
            isCustomerMember = snapshot.customerIsMember
            if (isCustomerMember) {
                // Do not leak a previous guest's locally held display name into a
                // different member account when the server profile name is still blank.
                customerName = snapshot.customerName
                phone = snapshot.customerPhone
            } else {
                if (snapshot.customerName.isNotBlank()) customerName = snapshot.customerName
                if (snapshot.customerPhone.isNotBlank()) phone = snapshot.customerPhone
            }
            customerAgeYears = snapshot.customerAgeYears
            customerSex = snapshot.customerSex
            customerHeightCm = snapshot.customerHeightCm
            addresses.clear()
            addresses.addAll(snapshot.customerAddresses)
            if (address.isBlank() && addresses.isNotEmpty()) address = addresses.first()
            settingUpi = snapshot.upiId
            supportPhone = snapshot.supportPhone
            val publishedContent = snapshot.contentItems.filter { it.published }.groupBy { it.section }
            publishedContent["carousel"]?.let { rows ->
                carouselTitles.clear(); carouselTitles.addAll(rows.sortedBy { it.sortOrder }.map { it.title })
            }
            publishedContent["banner"]?.firstOrNull()?.let { promoHeadline = it.title; promoCaption = it.body }
            publishedContent["gallery"]?.let { rows ->
                galleryContent.clear(); galleryContent.addAll(rows.sortedBy { it.sortOrder }.map { it.title })
            }
            publishedContent["testimonial"]?.let { rows ->
                testimonials.clear()
                testimonials.addAll(rows.sortedBy { it.sortOrder }.map { ContentTestimonial(it.title, it.body) })
            }
            publishedContent["faq"]?.let { rows ->
                faqItems.clear()
                faqItems.addAll(rows.sortedBy { it.sortOrder }.map { ContentFaq(it.title, it.body) })
            }
            audit.clear()
            audit.addAll(snapshot.auditEvents)
            businessDataLoaded = true
        } catch (error: Throwable) {
            if (services.isEmpty() && serviceLoadError.isBlank()) {
                serviceLoadError = error.message ?: "Unable to load services from Supabase."
            }
            notify(error.message ?: "Unable to load live business data from Supabase.")
        } finally {
            serviceLoading = false
            businessDataLoading = false
        }
    }

    fun updateBooking(updated: PreviewBooking, onSaved: (() -> Unit)? = null) {
        val original = booking(updated.id)
        val index = bookings.indexOfFirst { it.id == updated.id }
        val backendId = original?.backendId
        if (original == null || backendId.isNullOrBlank()) {
            notify("This booking is not linked to a Supabase record. Refresh the booking list and try again.")
            return
        }
        if (index >= 0) bookings[index] = updated
        authScope.launch {
            runCatching {
                when {
                    updated.status == "Approved – Awaiting Advance" &&
                        original.status == "UTR Submitted – Awaiting Verification" ->
                        businessDataSource.rejectAdvance(backendId, "Advance UTR was not accepted. Please resubmit.")
                    updated.status == "Approved – Awaiting Advance" ->
                        businessDataSource.reviewBooking(backendId, "APPROVE")
                    updated.status == "Rejected" ->
                        businessDataSource.reviewBooking(backendId, "REJECT")
                    updated.status == "UTR Submitted – Awaiting Verification" ->
                        businessDataSource.submitUtr(backendId, updated.utr)
                    updated.status == "Advance Verified – Confirmed" ->
                        businessDataSource.verifyAdvance(backendId, original.advance.toLong() * 100L, balancePaymentMethod)
                    updated.status == "Assigned" -> {
                        val assigned = staff.firstOrNull { it.name == updated.staff && !it.backendId.isNullOrBlank() }
                            ?: error("Choose an active team member from the live staff directory.")
                        businessDataSource.assignStaff(backendId, requireNotNull(assigned.backendId))
                    }
                    updated.status == "In Progress" ->
                        businessDataSource.startService(backendId)
                    updated.status == "Completed – Awaiting Balance" ->
                        businessDataSource.completeService(backendId)
                    updated.status == "Completed – Balance Settled" ->
                        businessDataSource.settleBalance(backendId, original.balance.toLong() * 100L, updated.balanceMethod.ifBlank { balancePaymentMethod })
                    updated.status == "Cancellation Requested" ->
                        businessDataSource.requestCancellation(backendId, cancellationReason)
                    updated.status == "Reschedule Requested" ->
                        businessDataSource.requestReschedule(backendId, toIsoBookingDate(updated.date), updated.slot)
                    updated.status == "Refund Pending" || updated.status == "Cancelled" ->
                        businessDataSource.reviewCancellation(backendId, updated.refund.toLong() * 100L)
                    updated.status == "Cancelled – Refund Processed" ->
                        businessDataSource.processRefund(backendId)
                    updated.feedback != original.feedback ->
                        businessDataSource.submitFeedback(backendId, updated.feedback, feedbackText)
                    else -> error("This change is not connected to a Supabase workflow yet.")
                }
            }.onSuccess {
                refreshBusinessData()
                notify("${updated.id}: ${updated.status} saved.")
                onSaved?.invoke()
            }.onFailure { error ->
                refreshBusinessData()
                notify(error.message ?: "Unable to save this booking update.")
            }
        }
    }

    fun persistBusinessChange(message: String, onSaved: (() -> Unit)? = null, action: suspend () -> Unit) {
        if (businessMutationInProgress) {
            notify("Another change is still being saved. Please wait.")
            return
        }
        businessMutationInProgress = true
        authScope.launch {
            try {
                action()
                refreshBusinessData()
                notify(message)
                onSaved?.invoke()
            } catch (error: Throwable) {
                if (error is kotlinx.coroutines.CancellationException) throw error
                refreshBusinessData()
                notify(error.message ?: "Unable to save changes to Supabase.")
            } finally {
                businessMutationInProgress = false
            }
        }
    }

    fun saveExpense(item: PreviewExpense) {
        val existing = expenses.firstOrNull { it.id == item.id }
        val request = ExpenseRequest(
            title = item.title,
            category = item.category,
            amountPaise = item.amount.toLong() * 100L,
            expenseDate = runCatching { toIsoBookingDate(item.date) }.getOrElse {
                notify("Enter a valid expense date.")
                return
            },
            status = if (item.status.equals("Pending", true)) "PENDING" else "PAID",
            vendor = item.vendor,
            paymentMethod = item.method,
            recurring = item.recurring,
            // A picked local URI is not a Storage object path; upload support is
            // kept separate so we never persist an unusable device-only URI.
            receiptPath = existing?.receiptUri?.takeIf { it.startsWith("sda-media/") }
        )
        persistBusinessChange(if (existing?.backendId == null) "Expense recorded." else "Expense updated.") {
            val backendId = existing?.backendId
            if (backendId.isNullOrBlank()) businessDataSource.createExpense(request)
            else businessDataSource.updateExpense(request, backendId)
        }
    }

    fun saveServiceRecord(
        service: BoutiqueService,
        message: String = "Service updated.",
        onSaved: (() -> Unit)? = null
    ) {
        persistBusinessChange(message, onSaved = onSaved) {
            businessDataSource.saveService(
                RemoteService(
                    id = service.backendId.orEmpty(),
                    name = service.name,
                    category = service.category,
                    description = service.description,
                    priceRupees = service.price,
                    active = service.active,
                    sortOrder = if (service.backendId.isNullOrBlank()) {
                        (services.maxOfOrNull { it.sortOrder } ?: -1) + 1
                    } else service.sortOrder
                )
            )
        }
    }

    fun moveServiceRecord(serviceId: Int, direction: Int) {
        if (businessMutationInProgress) {
            notify("Another change is still being saved. Please wait.")
            return
        }
        val currentOrder = services.toList()
        val from = currentOrder.indexOfFirst { it.id == serviceId }
        val to = from + direction
        if (from < 0 || to !in currentOrder.indices) return
        val reordered = currentOrder.toMutableList().apply {
            add(to, removeAt(from))
        }
        val orderedBackendIds = reordered.mapNotNull { it.backendId }
        if (orderedBackendIds.size != reordered.size || orderedBackendIds.distinct().size != orderedBackendIds.size) {
            notify("The service list is not fully linked to Supabase. Refresh the catalogue and try again.")
            return
        }
        persistBusinessChange("Service display order updated.") {
            businessDataSource.reorderServices(orderedBackendIds)
        }
    }

    fun saveOfferRecord(offer: PreviewOffer, message: String = "Offer updated.") {
        persistBusinessChange(message) {
            businessDataSource.saveOffer(
                RemoteOffer(
                    id = offer.backendId.orEmpty(),
                    name = offer.name,
                    description = offer.detail,
                    discountType = if (offer.discountPercent > 0) "PERCENTAGE" else "FLAT",
                    discountValue = if (offer.discountPercent > 0) offer.discountPercent else offer.flatDiscount,
                    minimumSarees = offer.minSarees.coerceAtLeast(1),
                    active = offer.active
                )
            )
        }
    }

    fun saveStaffRecord(member: PreviewStaff, message: String = "Team member updated.") {
        persistBusinessChange(message) {
            businessDataSource.saveStaff(
                RemoteStaff(
                    id = member.backendId.orEmpty(),
                    name = member.name,
                    title = member.title,
                    phone = member.phone,
                    active = member.active,
                    availabilityStatus = when (member.leave) {
                        "On Leave" -> "ON_LEAVE"
                        "Unavailable" -> "UNAVAILABLE"
                        else -> "AVAILABLE"
                    }
                )
            )
        }
    }

    fun saveBusinessSettings() {
        persistBusinessChange("Business settings saved.") {
            businessDataSource.saveBusinessSettings(slotCapacity, travelCharge, settingUpi, supportPhone)
        }
    }

    fun saveHomepageContent() {
        persistBusinessChange("Homepage content saved.") {
            businessDataSource.replaceContentSection("carousel", carouselTitles.mapIndexed { index, title ->
                RemoteContent("carousel", "slide_${index + 1}", title, "", index + 1, true)
            })
            businessDataSource.replaceContentSection("banner", listOf(
                RemoteContent("banner", "home_promo", promoHeadline, promoCaption, 1, true)
            ))
            businessDataSource.replaceContentSection("gallery", galleryContent.mapIndexed { index, title ->
                RemoteContent("gallery", "work_${index + 1}", title, "", index + 1, true)
            })
            businessDataSource.replaceContentSection("testimonial", testimonials.mapIndexed { index, entry ->
                RemoteContent("testimonial", "review_${index + 1}", entry.author, entry.quote, index + 1, true)
            })
            businessDataSource.replaceContentSection("faq", faqItems.mapIndexed { index, entry ->
                RemoteContent("faq", "question_${index + 1}", entry.question, entry.answer, index + 1, true)
            })
        }
    }

    fun reviewReschedule(booking: PreviewBooking, approved: Boolean, onSaved: (() -> Unit)? = null) {
        val backendId = booking.backendId
        if (backendId.isNullOrBlank()) {
            notify("This booking is not connected to Supabase.")
            return
        }
        persistBusinessChange(
            if (approved) "Reschedule approved." else "Reschedule rejected.",
            onSaved = onSaved
        ) {
            businessDataSource.reviewReschedule(backendId, approved, if (approved) toIsoBookingDate(eventDate) else null, if (approved) timeSlot else null)
        }
    }

    LaunchedEffect(clearAdminSessionOnStartup) {
        if (clearAdminSessionOnStartup) {
            runCatching { SupabaseAdminAuth.clearAdminSessionForAppExit() }
        }
        val isAdmin = runCatching { SupabaseAdminAuth.isAdminSession() }.getOrDefault(false)
        // Resolve/restore the customer identity before exposing the Home screen.
        // Registration and booking also re-check the session at their action boundary.
        if (!isAdmin) {
            runCatching { SupabaseAdminAuth.ensureCustomerSession() }
                .onFailure { notify(it.message ?: "Guest session is unavailable. Booking will need a secure session.") }
        }
        if (isAdmin) {
            workspace = Workspace.ADMIN
            page = Page.ADMIN_DASHBOARD
        } else if (page == Page.SPLASH) {
            workspace = Workspace.CUSTOMER
            page = Page.HOME
        }
        adminSessionResolved = true
        refreshBusinessData()
    }
    fun exportBookingCsv() {
        fun cell(value: String) = "\"${value.replace("\"", "\"\"")}\""
        val rows = buildString {
            appendLine(listOf("Booking ID", "Customer", "Phone", "Event Date", "Slot", "Location", "Services", "Booking Value INR", "Advance INR", "Balance Due INR", "Advance UTR", "Status", "Staff", "Cash Collected INR", "Refund INR").joinToString(","))
            bookings.forEach { b ->
                val values = listOf(b.id, b.customer, b.phone, b.date, b.slot, b.location, b.lines.joinToString("; ") { "${it.saree}: ${it.service.name}" }, b.total.toString(), b.advance.toString(), b.balance.toString(), b.utr, b.status, b.staff, b.balanceCollected.toString(), b.refund.toString())
                appendLine(values.joinToString(",") { cell(it) })
            }
        }
        csvPayload = rows
        csvExportLauncher.launch("Swathis_Drape_Aura_Bookings.csv")
        notify("Choose a location to save the booking CSV")
    }
    fun openBooking(b: PreviewBooking, destination: Page = Page.BOOKING_DETAIL) {
        selectedBookingId = b.id; utr = b.utr; page = destination
    }
    fun addCartLine(service: BoutiqueService) {
        cart.add(CartLine((System.currentTimeMillis() % 1000000).toInt(), sareeLabel.ifBlank { "Saree ${cart.size + 1}" }, service))
        notify("${service.name} added to booking")
    }
    fun goBack() {
        page = when (page) {
            Page.SERVICE_DETAIL -> Page.SERVICES
            Page.STYLE_DISCOVERY, Page.GALLERY, Page.OFFERS, Page.FAQ -> Page.HOME
            Page.ADDRESSES -> Page.PROFILE
            Page.BOOKING_CART -> Page.SERVICES
            Page.BOOKING_SCHEDULE -> Page.BOOKING_CART
            Page.BOOKING_LOCATION -> Page.BOOKING_SCHEDULE
            Page.BOOKING_SUMMARY -> Page.BOOKING_LOCATION
            Page.REQUEST_SUBMITTED -> Page.HOME
            Page.LOGIN -> Page.PROFILE
            Page.MEMBER_CHOICE -> Page.PROFILE
            Page.MEMBER_LOGIN, Page.MEMBER_REGISTER -> Page.MEMBER_CHOICE
            Page.BOOKING_DETAIL -> if (workspace == Workspace.ADMIN) Page.ADMIN_BOOKINGS else Page.BOOKINGS
            Page.RECEIPT -> Page.BOOKING_DETAIL
            Page.UPI_PAYMENT -> Page.BOOKING_DETAIL
            Page.UTR_SUBMISSION -> Page.UPI_PAYMENT
            Page.CANCELLATION_POLICY -> previousPage
            Page.CANCELLATION_REQUEST, Page.RESCHEDULE_REQUEST, Page.FEEDBACK -> Page.BOOKING_DETAIL
            Page.CANCELLATION_REVIEW, Page.RESCHEDULE_REVIEW -> Page.ADMIN_BOOKING_DETAIL
            Page.REFUND_MANAGEMENT, Page.EXPENSES, Page.CUSTOMERS, Page.SERVICE_ADMIN, Page.OFFERS_ADMIN,
            Page.CONTENT_ADMIN, Page.STAFF_ADMIN, Page.REPORTS, Page.SETTINGS, Page.AUDIT,
            Page.PAYMENT_LEDGER, Page.PAYMENTS, Page.MEDIA_MANAGEMENT -> Page.ADMIN_MORE
            Page.ADMIN_BOOKING_DETAIL -> Page.ADMIN_BOOKINGS
            Page.STAFF_ASSIGNMENT -> Page.ADMIN_BOOKING_DETAIL
            Page.CUSTOMER_DETAIL -> Page.CUSTOMERS
            else -> if (workspace == Workspace.ADMIN) Page.ADMIN_DASHBOARD else Page.HOME
        }
    }
    BackHandler {
        val isCustomerHome = page == Page.HOME && workspace == Workspace.CUSTOMER
        val isAdminRoot = workspace == Workspace.ADMIN && page in setOf(
            Page.ADMIN_DASHBOARD, Page.ADMIN_BOOKINGS, Page.CALENDAR, Page.BI, Page.ADMIN_MORE
        )
        if (isCustomerHome || isAdminRoot) {
            showExitDialog = true
        } else {
            goBack()
        }
    }

    val rootPages = setOf(Page.HOME, Page.SERVICES, Page.BOOKINGS, Page.WISHLIST, Page.PROFILE, Page.ADMIN_DASHBOARD, Page.ADMIN_BOOKINGS, Page.CALENDAR, Page.BI, Page.ADMIN_MORE)
    val cartSubtotal = cart.sumOf { it.service.price }
    val appliedDiscount = offers.firstOrNull { it.name == selectedOffer && it.active }?.let { offer ->
        if (cart.size < offer.minSarees) 0
        else if (offer.discountPercent > 0) cartSubtotal * offer.discountPercent / 100
        else offer.flatDiscount.coerceAtMost(cartSubtotal)
    } ?: 0
    fun submitBooking() {
        if (isSubmittingBooking) return
        if (cart.isEmpty()) { notify("Add at least one saree and service first"); page = Page.SERVICES; return }
        if (!cancellationAccepted) { notify("Please accept the cancellation and refund policy"); return }
        if (customerName.trim().length < 3 || customerName.trim().equals("Guest Customer", ignoreCase = true) ||
            phone.filter { it.isDigit() }.takeLast(10).length != 10) {
            notify("Add your real name and 10-digit mobile number in My Account before booking.")
            page = Page.PROFILE
            return
        }
        if (eventDate.isBlank() || (serviceLocation == "Home service" && address.isBlank())) { notify("Complete event date and service address"); return }
        if (cart.any { it.service.backendId.isNullOrBlank() }) {
            notify("The service catalogue is still loading. Refresh and try again.")
            return
        }
        val requestItems = cart.map { line ->
            BookingItemRequest(serviceId = requireNotNull(line.service.backendId), sareeLabel = line.saree)
        }
        val isoDate = runCatching { toIsoBookingDate(eventDate) }.getOrElse {
            notify("Choose a valid event date before submitting.")
            return
        }
        isSubmittingBooking = true
        authScope.launch {
            runCatching {
                businessDataSource.submitBooking(
                    BookingRequest(
                        customerName = customerName.trim(),
                        customerPhone = phone.trim(),
                        eventDate = isoDate,
                        timeSlot = timeSlot,
                        locationType = if (serviceLocation == "Studio visit") "STUDIO_VISIT" else "HOME_SERVICE",
                        address = if (serviceLocation == "Studio visit") "Swathi’s Studio, Chennai" else address,
                        instructions = instructions,
                        source = "DIRECT",
                        discountPaise = appliedDiscount.toLong() * 100L,
                        items = requestItems
                    )
                )
            }.onSuccess { result ->
                val created = PreviewBooking(
                    id = result.bookingCode,
                    customer = customerName,
                    phone = phone,
                    date = eventDate,
                    slot = timeSlot,
                    location = serviceLocation,
                    address = if (serviceLocation == "Studio visit") "Swathi’s Studio, Chennai" else address,
                    lines = cart.toList(),
                    status = "Request Submitted",
                    travel = (result.travelFeePaise / 100L).toInt(),
                    discount = (result.discountPaise / 100L).toInt(),
                    instructions = instructions,
                    source = "Direct",
                    referencePhotos = referencePhotoUris.toList(),
                    backendId = result.bookingId
                )
                bookings.add(0, created)
                selectedBookingId = result.bookingCode
                cart.clear()
                referencePhotoUris.clear()
                selectedOffer = "No offer"
                page = Page.REQUEST_SUBMITTED
                notify("Booking request ${result.bookingCode} submitted. Payment is not due until Admin approval.")
                refreshBusinessData()
            }.onFailure { error ->
                notify(error.message ?: "Unable to submit the booking. Please try again.")
            }
            isSubmittingBooking = false
        }
    }

    val currentBooking = booking(selectedBookingId)
    val revenue = bookings.filter { it.status.startsWith("Completed") }.sumOf { it.total }
    val collected = payments.sumOf { payment ->
        val amount = payment.amountPaise / 100L
        if (payment.paymentType == "REFUND") -amount else amount
    }.toInt()
    val outstandingStatuses = listOf("Approved – Awaiting Advance", "UTR Submitted – Awaiting Verification", "Advance Verified – Confirmed", "Assigned", "In Progress", "Completed – Awaiting Balance")
    val outstanding = bookings.filter { it.status in outstandingStatuses && !it.balanceSettled }.sumOf { it.balance }
    val expenseTotal = expenses.filter { it.status == "Paid" }.sumOf { it.amount }
    val profit = revenue - expenseTotal

    val baseTypography = Typography()
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Champagne,
            onPrimary = OnChampagne,
            secondary = AccentRose,
            onSecondary = Color(0xFF281821),
            tertiary = Champagne,
            onTertiary = OnChampagne,
            background = Canvas,
            onBackground = PrimaryText,
            surface = SurfaceCard,
            onSurface = PrimaryText,
            surfaceVariant = SelectedSurface,
            onSurfaceVariant = SecondaryText,
            outline = BorderSubtle,
            outlineVariant = BorderSubtle.copy(alpha = 0.65f),
            error = AuraPalette.Error,
            onError = Color(0xFF351015)
        ),
        typography = Typography(
            displayLarge = baseTypography.displayLarge.copy(fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold),
            displayMedium = baseTypography.displayMedium.copy(fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold),
            headlineLarge = baseTypography.headlineLarge.copy(fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold),
            headlineMedium = baseTypography.headlineMedium.copy(fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold),
            headlineSmall = baseTypography.headlineSmall.copy(fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold),
            titleLarge = baseTypography.titleLarge.copy(fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold),
            titleMedium = baseTypography.titleMedium.copy(fontFamily = FontFamily.Serif, fontWeight = FontWeight.SemiBold),
            bodyLarge = baseTypography.bodyLarge.copy(fontFamily = FontFamily.SansSerif),
            bodyMedium = baseTypography.bodyMedium.copy(fontFamily = FontFamily.SansSerif),
            bodySmall = baseTypography.bodySmall.copy(fontFamily = FontFamily.SansSerif),
            labelLarge = baseTypography.labelLarge.copy(fontFamily = FontFamily.SansSerif),
            labelMedium = baseTypography.labelMedium.copy(fontFamily = FontFamily.SansSerif),
            labelSmall = baseTypography.labelSmall.copy(fontFamily = FontFamily.SansSerif)
        )
    ) {
        if (showExitDialog) {
            AlertDialog(
                onDismissRequest = { showExitDialog = false },
                shape = RoundedCornerShape(28.dp),
                containerColor = SurfaceCard,
                title = {
                    Text(
                        "You’re Leaving?",
                        color = PrimaryText,
                        fontFamily = FontFamily.Serif,
                        fontWeight = FontWeight.Bold
                    )
                },
                text = {
                    Text(
                        "You’ll return to the landing page the next time you open the app. Your Admin sign-in will need to be entered again; guest booking access on this device is preserved.",
                        color = SecondaryText.copy(alpha = 0.78f),
                        lineHeight = 22.sp
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            authScope.launch {
                                runCatching { SupabaseAdminAuth.clearAdminSessionForAppExit() }
                                showExitDialog = false
                                (context as? Activity)?.finish()
                            }
                        },
                        colors = ButtonDefaults.textButtonColors(contentColor = PrimaryText)
                    ) {
                        Text("Yes, Agree", fontWeight = FontWeight.SemiBold)
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = { showExitDialog = false },
                        colors = ButtonDefaults.textButtonColors(contentColor = AccentRose)
                    ) {
                        Text("No, Stay Back", fontWeight = FontWeight.SemiBold)
                    }
                }
            )
        }
        Scaffold(
            containerColor = Canvas,
            topBar = {
                if (page !in listOf(Page.SPLASH, Page.ONBOARDING, Page.LOGIN)) {
                    Column(
                        Modifier.fillMaxWidth().background(SurfaceHeader).statusBarsPadding()
                    ) {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 15.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (page != Page.HOME) {
                                    IconButton(onClick = { goBack() }) {
                                        Icon(Icons.Default.ArrowBack, "Back to previous screen", tint = Color.White)
                                    }
                                }
                                if (page in rootPages) {
                                    Box {
                                        IconButton(onClick = { menuExpanded = true }) {
                                            Icon(Icons.Default.Menu, "Open navigation menu", tint = Color.White)
                                        }
                                        val menuItems = when (workspace) {
                                            Workspace.CUSTOMER -> listOf(
                                                "Offers" to Page.OFFERS,
                                                "Style Discovery" to Page.STYLE_DISCOVERY,
                                                "Work Gallery" to Page.GALLERY,
                                                "Help & FAQs" to Page.FAQ
                                            )
                                            Workspace.ADMIN -> listOf(
                                                "Dashboard" to Page.ADMIN_DASHBOARD, "Bookings" to Page.ADMIN_BOOKINGS,
                                                "Calendar" to Page.CALENDAR, "Customers" to Page.CUSTOMERS,
                                                "Services & Pricing" to Page.SERVICE_ADMIN, "Payment Verification" to Page.PAYMENTS,
                                                "Payment Ledger" to Page.PAYMENT_LEDGER, "Expenses" to Page.EXPENSES,
                                                "Offers & Campaigns" to Page.OFFERS_ADMIN, "Homepage Content" to Page.CONTENT_ADMIN,
                                                "Staff Management" to Page.STAFF_ADMIN, "Business Intelligence" to Page.BI,
                                                "Reports & Exports" to Page.REPORTS, "Settings" to Page.SETTINGS, "Audit History" to Page.AUDIT
                                            )
                                        }
                                        DropdownMenu(
                                            expanded = menuExpanded,
                                            onDismissRequest = { menuExpanded = false },
                                            modifier = Modifier.width(280.dp).heightIn(max = 560.dp),
                                            shape = RoundedCornerShape(20.dp),
                                            containerColor = SurfaceRaised,
                                            tonalElevation = 4.dp,
                                            shadowElevation = 10.dp
                                        ) {
                                            Column(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp)) {
                                                Text(
                                                    when (workspace) {
                                                        Workspace.CUSTOMER -> "EXPLORE"
                                                        Workspace.ADMIN -> "OWNER / ADMIN"
                                                    },
                                                    color = AccentRose, fontSize = 10.sp, fontWeight = FontWeight.Bold,
                                                    letterSpacing = 1.1.sp, modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                                                )
                                                menuItems.forEach { (label, target) ->
                                                    DrawerMenuItem(
                                                        title = label,
                                                        selected = page == target,
                                                        onClick = {
                                                            menuExpanded = false
                                                            if (page != target) page = target
                                                        },
                                                        icon = when (target) {
                                                            Page.OFFERS, Page.OFFERS_ADMIN -> Icons.Default.Favorite
                                                            Page.STYLE_DISCOVERY, Page.SERVICES, Page.SERVICE_ADMIN -> Icons.Default.Style
                                                            Page.GALLERY, Page.CONTENT_ADMIN -> Icons.Default.Dashboard
                                                            Page.FAQ, Page.SETTINGS, Page.AUDIT -> Icons.Default.Info
                                                            Page.PROFILE -> Icons.Default.Person
                                                            Page.CALENDAR -> Icons.Default.DateRange
                                                            Page.BOOKINGS, Page.ADMIN_BOOKINGS, Page.PAYMENTS, Page.PAYMENT_LEDGER -> Icons.Default.CalendarMonth
                                                            Page.BI, Page.REPORTS -> Icons.Default.Insights
                                                            else -> Icons.Default.Dashboard
                                                        }
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            PublishedMediaImage(collection = MediaCollection.BRANDING, assetId = "swathi_drape_aura_logo", contentDescription = "Swathi’s Drape Aura", contentScale = androidx.compose.ui.layout.ContentScale.Fit, modifier = Modifier.size(38.dp))
                            Spacer(Modifier.width(8.dp))
                            Column(Modifier.weight(1f)) {
                                Text("Swathi’s Drape Aura", color = Champagne, fontFamily = FontFamily.Serif, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                                Text(if (workspace == Workspace.ADMIN) { if (page == Page.BI) "Business Intelligence" else "Admin Workspace" } else "Customer Experience", color = Color.White.copy(.92f), fontSize = 10.sp)
                            }
                            IconButton(onClick = { page = Page.PROFILE }) { Icon(Icons.Default.AccountCircle, "Profile", tint = Color.White) }
                        }
                        if (workspace != Workspace.CUSTOMER) {
                            Row(Modifier.fillMaxWidth().background(AccentPanel).padding(horizontal = 14.dp, vertical = 5.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("OWNER / ADMIN", color = Color.White, fontSize = 9.sp, letterSpacing = 1.sp)
                                Text(if (businessDataLoaded) "LIVE DATA" else "CONNECTING", color = Champagne, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            },
            bottomBar = {
                if (page !in listOf(Page.SPLASH, Page.ONBOARDING, Page.LOGIN, Page.MEMBER_CHOICE, Page.MEMBER_LOGIN, Page.MEMBER_REGISTER, Page.REQUEST_SUBMITTED, Page.UPI_PAYMENT, Page.UTR_SUBMISSION, Page.FEEDBACK)) {
                    NavigationBar(containerColor = SurfaceHeader, contentColor = Color.White) {
                        val nav = when (workspace) {
                            Workspace.CUSTOMER -> listOf(Page.HOME to "Home", Page.SERVICES to "Services", Page.BOOKINGS to "Bookings", Page.WISHLIST to "Saved", Page.PROFILE to "Profile")
                            Workspace.ADMIN -> listOf(Page.ADMIN_DASHBOARD to "Dashboard", Page.ADMIN_BOOKINGS to "Bookings", Page.CALENDAR to "Calendar", Page.BI to "BI", Page.ADMIN_MORE to "More")
                        }
                        nav.forEach { (target, label) ->
                            val icon = when (target) {
                                Page.HOME -> Icons.Default.Home
                                Page.SERVICES -> Icons.Default.Style
                                Page.BOOKINGS, Page.ADMIN_BOOKINGS -> Icons.Default.CalendarMonth
                                Page.WISHLIST -> Icons.Default.Favorite
                                Page.PROFILE, Page.ADMIN_MORE -> Icons.Default.Person
                                Page.CALENDAR -> Icons.Default.DateRange
                                Page.BI -> Icons.Default.Insights
                                else -> Icons.Default.Dashboard
                            }
                            NavigationBarItem(
                                selected = page == target, onClick = { page = target },
                                icon = { Icon(icon, null) }, label = { Text(label, fontSize = 10.sp) },
                                colors = NavigationBarItemDefaults.colors(selectedIconColor = Champagne, selectedTextColor = Color.White, unselectedIconColor = Color.White.copy(.62f), unselectedTextColor = Color.White.copy(.62f))
                            )
                        }
                    }
                }
            },
            snackbarHost = {
                SnackbarHost(hostState = remember { SnackbarHostState() })
            }
        ) { padding ->
            AnimatedContent(
                targetState = page,
                transitionSpec = {
                    (slideInHorizontally(
                        animationSpec = tween(360),
                        initialOffsetX = { fullWidth -> fullWidth / 7 }
                    ) + fadeIn(animationSpec = tween(260))) togetherWith
                        (slideOutHorizontally(
                            animationSpec = tween(280),
                            targetOffsetX = { fullWidth -> -fullWidth / 10 }
                        ) + fadeOut(animationSpec = tween(220)))
                },
                label = "auraPageTransitions"
            ) { targetPage ->
            Column(Modifier.fillMaxSize().padding(padding)) {
                when (targetPage) {
                    Page.SPLASH -> SplashScreen({ page = Page.ONBOARDING }, { if (adminSessionResolved && workspace == Workspace.CUSTOMER) { page = Page.HOME } })
                    Page.ONBOARDING -> OnboardingScreen({ workspace = Workspace.CUSTOMER; page = Page.HOME }, { workspace = Workspace.CUSTOMER; page = Page.HOME })
                    Page.LOGIN -> LoginScreen(onAdmin = { workspace = Workspace.ADMIN; page = Page.ADMIN_DASHBOARD })
                    Page.MEMBER_CHOICE -> MemberChoiceScreen(
                        back = { page = Page.PROFILE },
                        login = { memberAuthError = ""; page = Page.MEMBER_LOGIN },
                        register = { memberAuthError = ""; page = Page.MEMBER_REGISTER }
                    )
                    Page.MEMBER_LOGIN -> MemberLoginScreen(
                        loading = memberAuthBusy,
                        error = memberAuthError,
                        onErrorCleared = { memberAuthError = "" },
                        back = { page = Page.MEMBER_CHOICE },
                        onSubmit = { mobile, password ->
                            val e164 = AdminPhoneAuthRules.toIndianE164(mobile)
                            if (e164 == null) memberAuthError = "Enter a valid 10-digit Indian mobile number."
                            else authScope.launch {
                                memberAuthBusy = true
                                memberAuthError = ""
                                runCatching {
                                    SupabaseAdminAuth.signInCustomerMember(e164, password)
                                    workspace = Workspace.CUSTOMER
                                    isCustomerMember = true
                                    refreshBusinessData()
                                }.onSuccess {
                                    page = Page.PROFILE
                                    notify("Welcome back to Swathi’s Drape Aura.")
                                }.onFailure {
                                    memberAuthError = it.message ?: "Unable to sign in. Please try again."
                                }
                                memberAuthBusy = false
                            }
                        }
                    )
                    Page.MEMBER_REGISTER -> MemberRegisterScreen(
                        loading = memberAuthBusy,
                        error = memberAuthError,
                        onErrorCleared = { memberAuthError = "" },
                        back = { page = Page.MEMBER_CHOICE },
                        onSubmit = { mobile, password, fullName, ageYears, sex, heightCm ->
                            val e164 = AdminPhoneAuthRules.toIndianE164(mobile)
                            if (e164 == null) memberAuthError = "Enter a valid 10-digit Indian mobile number."
                            else authScope.launch {
                                memberAuthBusy = true
                                memberAuthError = ""
                                runCatching {
                                    SupabaseAdminAuth.registerCustomerMember(e164, password, fullName, ageYears, sex, heightCm)
                                    workspace = Workspace.CUSTOMER
                                    isCustomerMember = true
                                    refreshBusinessData()
                                }.onSuccess {
                                    page = Page.PROFILE
                                    notify("Your membership has been created securely.")
                                }.onFailure {
                                    memberAuthError = it.message ?: "Unable to register. Please try again."
                                }
                                memberAuthBusy = false
                            }
                        }
                    )
                    Page.HOME -> HomeScreen(if (isCustomerMember) phone.ifBlank { customerName } else customerName, bannerIndex, carouselTitles, promoHeadline, promoCaption, testimonials.toList(), services.filter { it.active }, wishlist.toSet(), { id -> if (wishlist.contains(id)) wishlist.remove(id) else wishlist.add(id) }, { target -> bannerIndex = target }, { target -> bannerIndex = target }, { page = Page.SERVICES }, { page = Page.BOOKING_CART }, { page = Page.OFFERS }, { page = Page.GALLERY }, { page = Page.STYLE_DISCOVERY })
                    Page.SERVICES -> ServicesScreen(services.filter { it.active }, search, { search = it }, category, { category = it }, { selectedService = it; page = Page.SERVICE_DETAIL }, { id -> if (wishlist.contains(id)) wishlist.remove(id) else wishlist.add(id) }, wishlist.toSet(), loading = serviceLoading, loadError = serviceLoadError, retry = { authScope.launch { refreshBusinessData() } })
                    Page.SERVICE_DETAIL -> ServiceDetailScreen(selectedService, wishlist.contains(selectedService.id), { if (wishlist.contains(selectedService.id)) wishlist.remove(selectedService.id) else wishlist.add(selectedService.id) }, { addCartLine(selectedService); page = Page.BOOKING_CART }, { page = Page.GALLERY })
                    Page.STYLE_DISCOVERY -> StyleDiscoveryScreen(services.filter { it.active }, { selectedService = it; page = Page.SERVICE_DETAIL }, { page = Page.GALLERY })
                    Page.GALLERY -> GalleryScreen(galleryContent, { page = Page.SERVICES })
                    Page.OFFERS -> OffersScreen(offers.filter { it.active }) { offer -> selectedOffer = offer.name; page = Page.SERVICES }
                    Page.FAQ -> FaqScreen(faqItems, { page = Page.PROFILE })
                    Page.WISHLIST -> ServicesScreen(
                        services.filter { it.id in wishlist && it.active },
                        savedSearch, { savedSearch = it },
                        savedCategory, { savedCategory = it },
                        { selectedService = it; page = Page.SERVICE_DETAIL },
                        { id -> wishlist.remove(id) }, wishlist.toSet(),
                        title = "Saved services", loading = serviceLoading, loadError = serviceLoadError,
                        retry = { authScope.launch { refreshBusinessData() } }
                    )
                    Page.PROFILE -> CustomerAccountScreen(
                        name = customerName,
                        phone = phone,
                        isMember = isCustomerMember,
                        isAdmin = workspace == Workspace.ADMIN,
                        ageYears = customerAgeYears,
                        sex = customerSex,
                        heightCm = customerHeightCm,
                        bookings = bookings.toList(),
                        payments = payments.toList(),
                        onJoin = { memberAuthError = ""; page = Page.MEMBER_CHOICE },
                        saving = profileSaveInProgress,
                        onSaveProfile = { updatedName, age, updatedSex, height, onSaved ->
                            if (!profileSaveInProgress) {
                                profileSaveInProgress = true
                                authScope.launch {
                                    try {
                                        businessDataSource.saveCustomerProfile(updatedName, phone, age, updatedSex, height)
                                        customerName = updatedName
                                        customerAgeYears = age
                                        customerSex = updatedSex.orEmpty()
                                        customerHeightCm = height
                                        onSaved()
                                        notify("Your profile details were updated in Supabase.")
                                    } catch (error: Throwable) {
                                        if (error is kotlinx.coroutines.CancellationException) throw error
                                        notify(error.message ?: "Unable to update your profile.")
                                    } finally {
                                        profileSaveInProgress = false
                                    }
                                }
                            }
                        },
                        openBookings = { page = Page.BOOKINGS },
                        openBooking = { openBooking(it) },
                        addresses = { page = Page.ADDRESSES },
                        help = { page = Page.FAQ },
                        policy = { previousPage = Page.PROFILE; page = Page.CANCELLATION_POLICY },
                        loginAdmin = { page = Page.LOGIN },
                        logout = {
                            if (!signOutInProgress) {
                                signOutInProgress = true
                                // Clear private, account-scoped data and navigate immediately.
                                // Network sign-out and guest-session restoration happen afterwards.
                                isCustomerMember = false
                                customerAgeYears = null
                                customerSex = ""
                                customerHeightCm = null
                                customerName = "Guest Customer"
                                phone = ""
                                addresses.clear()
                                bookings.clear()
                                payments.clear()
                                cart.clear()
                                workspace = Workspace.CUSTOMER
                                page = Page.HOME
                                notify("Signing out…")
                                authScope.launch {
                                    try {
                                        SupabaseAdminAuth.signOut()
                                        SupabaseAdminAuth.ensureCustomerSession()
                                        refreshBusinessData()
                                        notify("You have been signed out.")
                                    } catch (error: Throwable) {
                                        if (error is kotlinx.coroutines.CancellationException) throw error
                                        notify("Signed out of this screen, but guest access could not be restored. Check your connection and reopen the app.")
                                    } finally {
                                        signOutInProgress = false
                                    }
                                }
                            }
                        }
                    )
                    Page.ADDRESSES -> AddressesScreen(addresses, address, { address = it }, {
                        persistBusinessChange("Address saved.") {
                            businessDataSource.saveCustomerAddress(address, customerName, phone)
                        }
                    }, { page = Page.BOOKING_LOCATION })
                    Page.BOOKING_CART -> BookingCartScreen(cart, services.filter { it.active }, sareeLabel, { sareeLabel = it }, { addCartLine(it) }, { id -> cart.removeAll { it.id == id } }, { cart.clear(); page = Page.SERVICES }, { page = Page.BOOKING_SCHEDULE })
                    Page.BOOKING_SCHEDULE -> ScheduleScreen(eventDate, { eventDate = it }, timeSlot, { timeSlot = it }, { page = Page.BOOKING_LOCATION })
                    Page.BOOKING_LOCATION -> LocationScreen(serviceLocation, { serviceLocation = it }, address, { address = it }, instructions, { instructions = it }, addresses, referencePhotoUris.size,{ uris ->
                        referencePhotoUris.clear()
                        referencePhotoUris.addAll(uris.map { it.toString() })
                    } , travelCharge, { page = Page.BOOKING_SUMMARY })
                    Page.BOOKING_SUMMARY -> BookingSummaryScreen(cart, eventDate, timeSlot, serviceLocation, address, instructions, if (serviceLocation == "Home service") travelCharge else 0, offers.filter { it.active }, selectedOffer, { selectedOffer = it }, appliedDiscount, cancellationAccepted, { cancellationAccepted = it }, { previousPage = Page.BOOKING_SUMMARY; page = Page.CANCELLATION_POLICY }, { submitBooking() })
                    Page.REQUEST_SUBMITTED -> RequestSubmittedScreen(selectedBookingId, { page = Page.BOOKING_DETAIL }, { page = Page.HOME })
                    Page.BOOKINGS -> BookingHistoryScreen(bookings.toList(), myBookingsFilter, { myBookingsFilter = it }, { openBooking(it) })
                    Page.BOOKING_DETAIL -> currentBooking?.let { b -> BookingDetailScreen(
                        booking = b, workspace = workspace,
                        onPay = { page = Page.UPI_PAYMENT }, onCancel = { page = Page.CANCELLATION_REQUEST }, onReschedule = { page = Page.RESCHEDULE_REQUEST },
                        onSubmitFeedback = { page = Page.FEEDBACK }, onReceipt = { page = Page.RECEIPT }, onTrack = { notify("Booking timeline is shown below") },
                        onAdminApprove = { updateBooking(b.copy(status = "Approved – Awaiting Advance")) },
                        onAdminReject = { updateBooking(b.copy(status = "Rejected")) },
                        onStaffAssign = { page = Page.STAFF_ASSIGNMENT }, onUTR = { page = Page.PAYMENTS }
                    ) } ?: EmptyScreen("Choose a booking to view its details")
                    Page.RECEIPT -> currentBooking?.let { ReceiptScreen(it) } ?: EmptyScreen("No booking selected")
                    Page.UPI_PAYMENT -> currentBooking?.let { UpiPaymentScreen(it, settingUpi) { page = Page.UTR_SUBMISSION } } ?: EmptyScreen("No booking selected")
                    Page.UTR_SUBMISSION -> currentBooking?.let { b -> UtrScreen(utr, { utr = it }, paymentScreenshotUri.isNotBlank(), { uri -> paymentScreenshotUri = uri.toString() }, { updateBooking(b.copy(utr = utr, status = "UTR Submitted – Awaiting Verification")) { page = Page.BOOKING_DETAIL } }) } ?: EmptyScreen("No booking selected")
                    Page.CANCELLATION_POLICY -> CancellationPolicyScreen({ page = previousPage })
                    Page.CANCELLATION_REQUEST -> currentBooking?.let { b -> CancellationRequestScreen(cancellationReason, { cancellationReason = it }, { updateBooking(b.copy(status = "Cancellation Requested", instructions = "Cancellation reason: $cancellationReason")) { page = Page.BOOKING_DETAIL } }) } ?: EmptyScreen("No booking selected")
                    Page.CANCELLATION_REVIEW -> currentBooking?.let { b -> CancellationReviewScreen(refundAmountInput, { refundAmountInput = it }, { val amount = (refundAmountInput.toIntOrNull() ?: 0).coerceIn(0, b.total); updateBooking(b.copy(status = if (amount > 0) "Refund Pending" else "Cancelled", refund = amount)) { refundAmountInput = ""; page = Page.REFUND_MANAGEMENT } }) } ?: EmptyScreen("No booking selected")
                    Page.REFUND_MANAGEMENT -> RefundManagementScreen(bookings, { b -> updateBooking(b.copy(status = "Cancelled – Refund Processed")) { notify("Refund marked as processed for ${b.id}") } })
                    Page.RESCHEDULE_REVIEW -> currentBooking?.let { b -> AdminRescheduleReviewScreen(
                        b, eventDate, { eventDate = it }, timeSlot, { timeSlot = it },
                        { reviewReschedule(b, true) { page = Page.ADMIN_BOOKINGS } },
                        { reviewReschedule(b, false) { page = Page.ADMIN_BOOKINGS } }
                    ) } ?: EmptyScreen("No booking selected")
                    Page.RESCHEDULE_REQUEST -> currentBooking?.let { b -> RescheduleScreen(eventDate, { eventDate = it }, timeSlot, { timeSlot = it }, { updateBooking(b.copy(status = "Reschedule Requested", rescheduleFromStatus = b.status)); page = Page.BOOKING_DETAIL }) } ?: EmptyScreen("No booking selected")
                    Page.FEEDBACK -> currentBooking?.let { b -> FeedbackScreen(feedbackRating, { feedbackRating = it }, feedbackText, { feedbackText = it }, { updateBooking(b.copy(feedback = feedbackRating)) { page = Page.BOOKING_DETAIL } }) } ?: EmptyScreen("No booking selected")

                    Page.ADMIN_DASHBOARD -> AdminDashboard(bookings, revenue, collected, outstanding, expenseTotal, profit, { page = it }, { openBooking(it, Page.ADMIN_BOOKING_DETAIL) })
                    Page.ADMIN_BOOKINGS -> AdminBookingsScreen(bookings, selectedFilter, { selectedFilter = it }, { openBooking(it, Page.ADMIN_BOOKING_DETAIL) }, { b, status -> updateBooking(b.copy(status = status)) })
                    Page.ADMIN_BOOKING_DETAIL -> currentBooking?.let { b -> AdminBookingDetailScreen(
                        b,
                        staff.filter { it.active }.map { it.name },
                        { updateBooking(b.copy(status = "Approved – Awaiting Advance")) { page = Page.ADMIN_BOOKINGS } },
                        { updateBooking(b.copy(status = "Rejected")) { page = Page.ADMIN_BOOKINGS } },
                        { page = Page.STAFF_ASSIGNMENT },
                        { page = Page.CANCELLATION_REVIEW },
                        { eventDate = b.date; timeSlot = b.slot; page = Page.RESCHEDULE_REVIEW },
                        { page = Page.PAYMENTS },
                        { updateBooking(b.copy(status = "In Progress")) },
                        { updateBooking(b.copy(status = "Completed – Awaiting Balance")) }
                    ) } ?: EmptyScreen("Select a booking")
                    Page.CALENDAR -> CalendarAvailabilityScreen(bookings, slotCapacity, { slotCapacity = it }, { openBooking(it, Page.ADMIN_BOOKING_DETAIL) })
                    Page.STAFF_ASSIGNMENT -> currentBooking?.let { b -> StaffAssignmentScreen(b, staff.filter { it.active }, { name -> updateBooking(b.copy(staff = name, status = "Assigned")) { page = Page.ADMIN_BOOKINGS } }, { page = Page.ADMIN_BOOKINGS }) } ?: EmptyScreen("Select a booking before assigning staff")
                    Page.PAYMENTS -> PaymentVerificationScreen(bookings, { openBooking(it, Page.ADMIN_BOOKING_DETAIL) }, { b -> updateBooking(b.copy(status = "Advance Verified – Confirmed")) { page = Page.PAYMENT_LEDGER } }, { b -> updateBooking(b.copy(status = "Approved – Awaiting Advance", utr = "")) })
                    Page.PAYMENT_LEDGER -> PaymentLedgerScreen(bookings, payments, balancePaymentMethod, { balancePaymentMethod = it }, { b, method -> updateBooking(b.copy(status = "Completed – Balance Settled", balanceSettled = true, balanceCollected = b.balance, balanceMethod = method)) { page = Page.PAYMENT_LEDGER } })
                    Page.EXPENSES -> ExpensesManagementScreen(
                        expenses,
                        save = { item -> saveExpense(item) },
                        toggle = { id ->
                            val item = expenses.firstOrNull { it.id == id }
                            if (item == null || item.backendId.isNullOrBlank()) notify("Refresh expenses and try again.")
                            else persistBusinessChange("Expense status updated.") {
                                businessDataSource.updateExpenseStatus(item.backendId, if (item.status == "Paid") "PENDING" else "PAID")
                            }
                        },
                        delete = { id ->
                            val item = expenses.firstOrNull { it.id == id }
                            if (item == null || item.backendId.isNullOrBlank()) notify("Refresh expenses and try again.")
                            else persistBusinessChange("Expense deleted.") { businessDataSource.deleteExpense(item.backendId) }
                        }
                    )
                    Page.CUSTOMERS -> CustomersScreen(bookings, { selectedCustomer = it; page = Page.CUSTOMER_DETAIL })
                    Page.CUSTOMER_DETAIL -> CustomerDetailScreen(selectedCustomer, bookings.filter { it.customer == selectedCustomer }, { b -> openBooking(b, Page.ADMIN_BOOKING_DETAIL) })
                    Page.SERVICE_ADMIN -> ServiceAdminScreen(
                        services = services,
                        newName = newServiceName,
                        onName = { newServiceName = it },
                        newPrice = newServicePrice,
                        onPrice = { newServicePrice = it },
                        add = {
                            val price = newServicePrice.toIntOrNull()
                            if (newServiceName.isNotBlank() && price != null && price >= 0) {
                                saveServiceRecord(
                                    BoutiqueService(
                                        id = (services.maxOfOrNull { it.id } ?: 0) + 1,
                                        name = newServiceName.trim(),
                                        category = "Custom",
                                        price = price,
                                        description = "Admin-configured service"
                                    ),
                                    "Service added.",
                                    onSaved = {
                                        newServiceName = ""
                                        newServicePrice = ""
                                    }
                                )
                            } else notify("Enter a service name and valid non-negative price")
                        },
                        toggle = { id ->
                            services.firstOrNull { it.id == id }?.let {
                                saveServiceRecord(it.copy(active = !it.active), if (it.active) "Service hidden from the customer catalogue." else "Service published to the customer catalogue.")
                            }
                        },
                        move = { id, direction -> moveServiceRecord(id, direction) },
                        saveChanges = { id, name, price ->
                            services.firstOrNull { it.id == id }?.let {
                                saveServiceRecord(it.copy(name = name.trim(), price = price), "Service details saved.")
                            }
                        },
                        isLoading = businessDataLoading,
                        isSaving = businessMutationInProgress,
                        loadError = serviceLoadError,
                        refresh = { authScope.launch { refreshBusinessData() } }
                    )
                    Page.OFFERS_ADMIN -> OffersAdminScreen(
                        offers, newOfferName, { newOfferName = it }, newOfferDetail, { newOfferDetail = it },
                        newOfferType, { newOfferType = it }, newOfferValue, { newOfferValue = it },
                        newOfferMinimum, { newOfferMinimum = it },
                        {
                            val value = newOfferValue.toIntOrNull() ?: 0
                            val min = (newOfferMinimum.toIntOrNull() ?: 1).coerceAtLeast(1)
                            if (newOfferName.isNotBlank() && value > 0) {
                                saveOfferRecord(
                                    PreviewOffer(
                                        name = newOfferName.trim(),
                                        detail = newOfferDetail.trim(),
                                        discountPercent = if (newOfferType == "Percentage") value.coerceAtMost(100) else 0,
                                        flatDiscount = if (newOfferType == "Flat amount") value else 0,
                                        minSarees = min
                                    ),
                                    "Offer created."
                                )
                                newOfferName = ""; newOfferDetail = ""
                            } else notify("Enter an offer name and valid discount")
                        },
                        { i -> offers.getOrNull(i)?.let { saveOfferRecord(it.copy(active = !it.active), "Offer availability updated.") } }
                    )
                    Page.CONTENT_ADMIN -> ContentAdminScreen(bannerIndex, { bannerIndex = it }, carouselTitles, promoHeadline, { promoHeadline = it }, promoCaption, { promoCaption = it }, galleryContent, testimonials, faqItems, { saveHomepageContent() })
                     Page.MEDIA_MANAGEMENT -> MediaManagementScreen()
                    Page.STAFF_ADMIN -> StaffAdminScreen(
                        staff, newStaffName, { newStaffName = it },
                        {
                            if (newStaffName.isNotBlank()) {
                                saveStaffRecord(PreviewStaff(newStaffName.trim(), "Draper"), "Team member added.")
                                newStaffName = ""
                            }
                        },
                        { i -> staff.getOrNull(i)?.let { saveStaffRecord(it.copy(active = !it.active), "Team member status updated.") } },
                        { i ->
                            staff.getOrNull(i)?.let {
                                saveStaffRecord(it.copy(leave = if (it.leave == "Available") "On Leave" else "Available"), "Team member availability updated.")
                            }
                        },
                        { page = Page.ADMIN_BOOKINGS }
                    )
                    Page.REPORTS -> ReportsScreen(bookings, revenue, collected, outstanding, expenseTotal, profit, { exportBookingCsv() })
                    Page.BI -> BusinessIntelligenceScreen(activeBiTab, { activeBiTab = it }, activeDateRange, { activeDateRange = it }, bookings, revenue, collected, outstanding, expenseTotal, profit)
                    Page.SETTINGS -> SettingsScreen(
                        settingUpi, { settingUpi = it }, supportPhone, { supportPhone = it },
                        slotCapacity, { slotCapacity = it; saveBusinessSettings() },
                        travelCharge, { travelCharge = it; saveBusinessSettings() },
                        { saveBusinessSettings() },
                        { previousPage = Page.SETTINGS; page = Page.CANCELLATION_POLICY }
                    )
                    Page.AUDIT -> AuditScreen(audit)
                    Page.ADMIN_MORE -> AdminMoreScreen { page = it }

                }
                if (toast.isNotBlank() && page !in listOf(Page.SPLASH, Page.ONBOARDING, Page.LOGIN)) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 5.dp).clip(RoundedCornerShape(12.dp)).background(SurfaceRaised).clickable { toast = "" }.padding(11.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Info, null, tint = Champagne, modifier = Modifier.size(17.dp)); Spacer(Modifier.width(8.dp)); Text(toast, color = Color.White, fontSize = 11.sp, modifier = Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis); IconButton(onClick = { toast = "" }) { Icon(Icons.Default.Close, null, tint = Color.White) }
                    }
                }
            }
            }
        }
    }
}

@Composable private fun ScreenTitle(title: String, subtitle: String? = null, tag: String? = null) {
    Column(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) { Text(title, fontSize = 25.sp, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, color = PrimaryText, modifier = Modifier.weight(1f)); if (tag != null) DemoTag(tag) }
        if (subtitle != null) Text(subtitle, color = SecondaryText.copy(.62f), fontSize = 12.sp)
    }
}
@Composable private fun DemoTag(text: String = "DEMO") { Surface(color = SelectedSurface, shape = RoundedCornerShape(20.dp)) { Text(text, color = AccentRose, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = .7.sp, modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)) } }
@Composable private fun AuraCard(title: String, subtitle: String? = null, content: @Composable ColumnScope.() -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = SurfaceCard), shape = RoundedCornerShape(18.dp), border = androidx.compose.foundation.BorderStroke(1.dp, BorderSubtle), elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Text(title, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, color = PrimaryText, fontSize = 17.sp)
            if (subtitle != null) Text(subtitle, fontSize = 11.sp, color = SecondaryText.copy(.58f))
            content()
        }
    }
}
@Composable private fun DrawerMenuItem(
    title: String,
    selected: Boolean,
    onClick: () -> Unit,
    icon: androidx.compose.ui.graphics.vector.ImageVector
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) .975f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = Spring.DampingRatioNoBouncy),
        label = "drawerItemPress"
    )
    val surfaceColor by androidx.compose.animation.animateColorAsState(
        targetValue = if (selected) SelectedSurface else SurfaceCard,
        animationSpec = tween(durationMillis = 180),
        label = "drawerItemSelection"
    )
    Row(
        modifier = Modifier.fillMaxWidth()
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(RoundedCornerShape(13.dp))
            .background(surfaceColor)
            .clickable(interactionSource = interaction, indication = androidx.compose.foundation.LocalIndication.current, onClick = onClick)
            .padding(horizontal = 13.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(13.dp)
    ) {
        Icon(icon, contentDescription = null, tint = AccentRose, modifier = Modifier.size(20.dp))
        Text(
            title, modifier = Modifier.weight(1f), color = PrimaryText,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium, fontSize = 13.sp
        )
        if (selected) {
            Box(Modifier.size(6.dp).clip(CircleShape).background(Color(0xFFD5B17D)))
        } else {
            Icon(Icons.Default.ChevronRight, contentDescription = null, tint = AccentRose.copy(alpha = .65f), modifier = Modifier.size(17.dp))
        }
    }
}
@Composable private fun PrimaryAction(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) .965f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = Spring.DampingRatioNoBouncy),
        label = "primaryButtonPress"
    )
    val containerColor by androidx.compose.animation.animateColorAsState(
        targetValue = if (pressed && enabled) Champagne.copy(alpha = .82f) else Champagne,
        animationSpec = tween(100),
        label = "primaryButtonPressColor"
    )
    Button(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().graphicsLayer { scaleX = scale; scaleY = scale },
        enabled = enabled,
        interactionSource = interaction,
        shape = RoundedCornerShape(16.dp),
        elevation = ButtonDefaults.buttonElevation(defaultElevation = 2.dp, pressedElevation = 1.dp, focusedElevation = 3.dp, hoveredElevation = 3.dp),
        colors = ButtonDefaults.buttonColors(containerColor = containerColor, contentColor = OnChampagne),
        contentPadding = PaddingValues(vertical = 13.dp)
    ) {
        Text(text, fontWeight = FontWeight.SemiBold)
    }
}
@Composable private fun SecondaryAction(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) .965f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = Spring.DampingRatioNoBouncy),
        label = "secondaryButtonPress"
    )
    val pressedSurface by androidx.compose.animation.animateColorAsState(
        targetValue = if (pressed && enabled) AccentRose.copy(alpha = .12f) else Color.Transparent,
        animationSpec = tween(100),
        label = "secondaryButtonPressColor"
    )
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().graphicsLayer { scaleX = scale; scaleY = scale },
        enabled = enabled,
        interactionSource = interaction,
        shape = RoundedCornerShape(16.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, AccentRose),
        colors = ButtonDefaults.outlinedButtonColors(containerColor = pressedSurface, contentColor = AccentRose),
        contentPadding = PaddingValues(vertical = 12.dp)
    ) {
        Text(text, color = AccentRose)
    }
}
@Composable private fun MetricCard(label: String, value: String, modifier: Modifier = Modifier, trend: String? = null) {
    Card(modifier, colors = CardDefaults.cardColors(containerColor = SurfaceCard), shape = RoundedCornerShape(15.dp), border = androidx.compose.foundation.BorderStroke(1.dp, BorderSubtle)) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(label, color = SecondaryText.copy(.62f), fontSize = 10.sp, minLines = 2)
            Text(value, color = PrimaryText, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            if (trend != null) Text(trend, color = Success, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}
@Composable private fun FormField(value: String, onValue: (String) -> Unit, label: String, modifier: Modifier = Modifier, multiline: Boolean = false, numeric: Boolean = false) {
    OutlinedTextField(value, onValue, modifier.fillMaxWidth(), label = { Text(label) }, singleLine = !multiline,
        minLines = if (multiline) 3 else 1, keyboardOptions = KeyboardOptions(keyboardType = if (numeric) KeyboardType.Number else KeyboardType.Text),
        shape = RoundedCornerShape(12.dp), colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Champagne, focusedLabelColor = Champagne, unfocusedBorderColor = BorderSubtle, unfocusedLabelColor = SecondaryText, cursorColor = Champagne, focusedTextColor = PrimaryText, unfocusedTextColor = PrimaryText, focusedContainerColor = SurfaceRaised, unfocusedContainerColor = SurfaceRaised))
}
@Composable private fun MenuRow(title: String, subtitle: String? = null, onClick: () -> Unit, trailing: String? = null) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(13.dp)).background(SurfaceCard).border(1.dp, BorderSubtle, RoundedCornerShape(13.dp)).clickable(onClick = onClick).padding(13.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { Text(title, color = PrimaryText, fontWeight = FontWeight.SemiBold, fontSize = 13.sp); if (subtitle != null) Text(subtitle, color = SecondaryText.copy(.6f), fontSize = 10.sp) }
        if (trailing != null) Text(trailing, color = AccentRose, fontWeight = FontWeight.Bold, fontSize = 12.sp)
        else Icon(Icons.Default.ChevronRight, null, tint = AccentRose)
    }
}
@Composable private fun StatusPill(status: String) {
    val color = when { status.contains("Completed") || status.contains("Verified") || status == "Assigned" -> Success; status.contains("Reject") || status.contains("Cancel") -> AccentRose; status.contains("Awaiting") || status.contains("Submitted") || status.contains("Request") -> Warning; else -> PrimaryText }
    Surface(color = color.copy(.10f), shape = RoundedCornerShape(30.dp)) { Text(status, color = color, fontWeight = FontWeight.SemiBold, fontSize = 10.sp, modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp)) }
}
private fun serviceArtworkId(service: BoutiqueService): String {
    val name = service.name.lowercase().replace("–", "-")
    return when {
        "bridal" in name -> "bridal_draping"
        "madisar" in name -> "madisar_draping"
        "bridesmaid" in name -> "bridesmaid_draping"
        "prepleated" in name || "pre-pleated" in name -> "prepleated_saree"
        "pressed pleats" in name -> "lpressed_pleats"
        "fluffy pleats" in name -> "fluffy_pleats"
        else -> "bridal_draping"
    }
}
private fun galleryAssetId(index: Int): String = listOf(
    "bridal_draping", "madisar_draping", "bridesmaid_draping",
    "prepleated_saree", "lpressed_pleats", "fluffy_pleats"
).getOrElse(index) { "bridal_draping" }

@Composable private fun ServiceTile(service: BoutiqueService, onOpen: () -> Unit, onSave: () -> Unit, saved: Boolean) {
    Card(Modifier.fillMaxWidth().clickable(onClick = onOpen), colors = CardDefaults.cardColors(containerColor = SurfaceCard), shape = RoundedCornerShape(17.dp), border = androidx.compose.foundation.BorderStroke(1.dp, BorderSubtle)) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            PublishedMediaImage(
                collection = MediaCollection.SERVICES,
                assetId = serviceArtworkId(service),
                contentDescription = service.name,
                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                modifier = Modifier.size(76.dp).clip(RoundedCornerShape(13.dp))
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(service.name, color = PrimaryText, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Text(service.category, color = AccentRose, fontSize = 10.sp)
                Text(service.description, color = SecondaryText.copy(.62f), fontSize = 10.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(money(service.price), color = PrimaryText, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            }
            IconButton(onClick = onSave) { Icon(if (saved) Icons.Default.Favorite else Icons.Default.FavoriteBorder, null, tint = AccentRose) }
        }
    }
}

@Composable private fun SplashScreen(start: () -> Unit, guest: () -> Unit) {
    var reveal by remember { mutableStateOf(false) }
    val logoAlpha by animateFloatAsState(
        targetValue = if (reveal) 1f else 0f,
        animationSpec = tween(durationMillis = 650),
        label = "splashLogoFade"
    )
    val logoScale by animateFloatAsState(
        targetValue = if (reveal) 1f else .88f,
        animationSpec = tween(durationMillis = 750),
        label = "splashLogoScale"
    )
    LaunchedEffect(Unit) {
        reveal = true
        delay(1550)
        guest()
    }
    Box(Modifier.fillMaxSize().background(SurfaceHeader), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(15.dp)) {
            // Keep the startup brand mark bundled locally so it is visible immediately,
            // without waiting for the Supabase manifest or image download.
            Image(
                painter = androidx.compose.ui.res.painterResource(R.drawable.swathi_drape_aura_logo),
                contentDescription = "Swathi’s Drape Aura",
                contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                modifier = Modifier.size(174.dp)
            )
            Text("THE ART OF A BEAUTIFUL DRAPE", color = Champagne.copy(alpha = logoAlpha), fontSize = 10.sp, letterSpacing = 2.sp, fontWeight = FontWeight.SemiBold)
            Text("Saree Draping · Pre-pleating · Styling", color = Color.White.copy(alpha = .78f * logoAlpha), fontSize = 11.sp)
        }
    }
}
@Composable private fun OnboardingScreen(next: () -> Unit, skip: () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(22.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Box(Modifier.fillMaxWidth().height(250.dp).clip(RoundedCornerShape(25.dp))) {
            PublishedMediaImage(collection = MediaCollection.EDITORIAL, assetId = "photo_hero", contentDescription = "Saree styling inspiration", contentScale = androidx.compose.ui.layout.ContentScale.Crop, modifier = Modifier.fillMaxSize())
            Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().background(SurfaceOverlay.copy(alpha = .92f)).padding(16.dp), horizontalAlignment = Alignment.Start) {
                Text("SWATHI’S DRAPE AURA", color = Champagne, fontSize = 9.sp, letterSpacing = 1.5.sp, fontWeight = FontWeight.Bold)
                Text("The art of a beautiful drape", color = Color.White, fontFamily = FontFamily.Serif, fontSize = 23.sp, lineHeight = 26.sp)
            }
        }
        Spacer(Modifier.height(24.dp)); ScreenTitle("Professional Saree Draping & Styling", "Look elegant and feel confident for every special occasion.")
        listOf("Personalised saree draping", "Pre-pleating and fluffy pleats", "Easy booking with admin confirmation").forEach { Text("•  $it", color = SecondaryText, fontSize = 12.sp, modifier = Modifier.fillMaxWidth().padding(8.dp)) }
        Spacer(Modifier.height(18.dp)); PrimaryAction("Next", next); TextButton(onClick = skip) { Text("Continue as guest", color = AccentRose) }
    }
}
@Composable private fun LoginScreen(onAdmin: () -> Unit) {
    var mobile by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var otp by remember { mutableStateOf("") }
    var otpRequested by remember { mutableStateOf(false) }
    var otpSecondsRemaining by remember { mutableIntStateOf(0) }
    var otpGeneration by remember { mutableIntStateOf(0) }
    var useOtp by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var success by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val phoneE164 = AdminPhoneAuthRules.toIndianE164(mobile)
    LaunchedEffect(otpGeneration, otpRequested) {
        if (otpRequested) {
            otpSecondsRemaining = 300
            while (otpSecondsRemaining > 0) {
                delay(1_000)
                otpSecondsRemaining -= 1
            }
        }
    }
    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = Champagne,
        focusedLabelColor = Champagne,
        unfocusedBorderColor = BorderSubtle,
        unfocusedLabelColor = SecondaryText,
        cursorColor = Champagne,
        focusedTextColor = PrimaryText,
        unfocusedTextColor = PrimaryText,
        focusedContainerColor = SurfaceRaised,
        unfocusedContainerColor = SurfaceRaised
    )

    fun signInWithPassword() {
        val e164 = phoneE164
        if (e164 == null) {
            error = "Enter a valid 10-digit Indian Admin mobile number."
            return
        }
        if (password.isBlank()) {
            error = "Enter your Admin password."
            return
        }
        scope.launch {
            loading = true
            error = ""
            success = ""
            runCatching { SupabaseAdminAuth.signInWithPassword(e164, password) }
                .onSuccess {
                    password = ""
                    onAdmin()
                }
                .onFailure { e ->
                    error = e.message
                        ?: "Unable to sign in. Check the registered Admin mobile number and password."
                }
            loading = false
        }
    }

    fun requestAdminOtp() {
        val e164 = phoneE164
        if (e164 == null) {
            error = "Enter a valid 10-digit Indian Admin mobile number."
            return
        }
        scope.launch {
            loading = true
            error = ""
            success = ""
            runCatching { SupabaseAdminAuth.requestPhoneOtp(e164) }
                .onSuccess {
                    otp = ""
                    otpRequested = true
                    otpGeneration += 1
                    success = "A one-time code has been sent by SMS."
                }
                .onFailure { failure ->
                    error = failure.message ?: "Unable to send the SMS code. Please try again."
                }
            loading = false
        }
    }

    fun verifyAdminOtp() {
        val e164 = phoneE164
        if (e164 == null || !AdminPhoneAuthRules.canVerifyOtp(mobile, otp)) {
            error = "Enter a valid mobile number and six-digit OTP."
            return
        }
        if (otpSecondsRemaining <= 0) {
            error = "The five-minute OTP window has expired. Request a new code."
            return
        }
        scope.launch {
            loading = true
            error = ""
            success = ""
            runCatching { SupabaseAdminAuth.verifyPhoneOtp(e164, otp) }
                .onSuccess {
                    otp = ""
                    password = ""
                    onAdmin()
                }
                .onFailure { failure ->
                    error = failure.message ?: "OTP verification failed. Request a new code and try again."
                }
            loading = false
        }
    }

    Column(
        Modifier.fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Surface(
                color = AccentPanel,
                contentColor = Champagne,
                shape = RoundedCornerShape(50)
            ) {
                Row(
                    Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Default.Shield, contentDescription = null, modifier = Modifier.size(14.dp))
                    Text("OWNER ACCESS", fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
                }
            }
            Text(
                "Welcome back",
                color = PrimaryText,
                fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.Bold,
                fontSize = 28.sp
            )
            Text(
                "Sign in securely to manage Swathi’s Drape Aura.",
                color = SecondaryText.copy(.72f),
                fontSize = 12.sp,
                lineHeight = 18.sp
            )
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = SurfaceCard),
            shape = RoundedCornerShape(24.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, BorderSubtle),
            elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
        ) {
            Column(
                Modifier.fillMaxWidth().padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(13.dp)
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(11.dp)
                ) {
                    Box(
                        Modifier.size(43.dp).clip(RoundedCornerShape(14.dp)).background(AccentPanel),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.AdminPanelSettings, contentDescription = null, tint = Champagne, modifier = Modifier.size(23.dp))
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("Admin credentials", color = PrimaryText, fontSize = 18.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Serif)
                        Text("Use your registered Admin account details.", color = SecondaryText.copy(.62f), fontSize = 10.sp)
                    }
                }

                Text("MOBILE NUMBER", color = SecondaryText.copy(.78f), fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.1.sp)
                OutlinedTextField(
                    value = mobile,
                    onValueChange = { value ->
                        mobile = value.filter { it in '0'..'9' }.take(10)
                        otp = ""
                        otpRequested = false
                        otpSecondsRemaining = 0
                        error = ""
                        success = ""
                    },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("10-digit mobile number") },
                    leadingIcon = { Icon(Icons.Default.PhoneAndroid, contentDescription = null, tint = SecondaryText.copy(.75f)) },
                    prefix = { Text("+91", color = SecondaryText, fontWeight = FontWeight.Medium) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    shape = RoundedCornerShape(15.dp),
                    colors = fieldColors
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (phoneE164 != null) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Success, modifier = Modifier.size(13.dp))
                        Text("Mobile number format is valid.", color = Success, fontSize = 10.sp)
                    } else {
                        Icon(Icons.Default.Info, contentDescription = null, tint = SecondaryText.copy(.6f), modifier = Modifier.size(13.dp))
                        Text("Enter your registered 10-digit Indian mobile number.", color = SecondaryText.copy(.68f), fontSize = 10.sp)
                    }
                }

                if (!useOtp) {
                    Spacer(Modifier.height(2.dp))
                    Text("PASSWORD", color = SecondaryText.copy(.78f), fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.1.sp)
                    OutlinedTextField(
                        value = password,
                        onValueChange = {
                            password = it
                            error = ""
                            success = ""
                        },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Admin password") },
                        leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null, tint = SecondaryText.copy(.75f)) },
                        singleLine = true,
                        visualTransformation = if (passwordVisible) androidx.compose.ui.text.input.VisualTransformation.None else androidx.compose.ui.text.input.PasswordVisualTransformation(),
                        trailingIcon = {
                            TextButton(onClick = { passwordVisible = !passwordVisible }) {
                                Text(if (passwordVisible) "Hide" else "Show", color = AccentRose, fontSize = 12.sp)
                            }
                        },
                        shape = RoundedCornerShape(15.dp),
                        colors = fieldColors
                    )
                    PrimaryAction(
                        "Login as Admin",
                        { signInWithPassword() },
                        enabled = AdminPhoneAuthRules.canSubmitLogin(mobile, password) && !loading
                    )
                    TextButton(
                        onClick = {
                            useOtp = true
                            otp = ""
                            otpRequested = false
                            error = ""
                            success = ""
                        },
                        enabled = !loading && phoneE164 != null,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Use SMS OTP instead", color = AccentRose)
                    }
                } else {
                    Spacer(Modifier.height(2.dp))
                    Text("SMS OTP VERIFICATION", color = SecondaryText.copy(.78f), fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.1.sp)
                    if (!otpRequested) {
                        Text("We will send a six-digit code to your registered Admin mobile number.", color = SecondaryText.copy(.72f), fontSize = 11.sp, lineHeight = 16.sp)
                        PrimaryAction(
                            "Send SMS OTP",
                            { requestAdminOtp() },
                            enabled = AdminPhoneAuthRules.canRequestOtp(mobile) && !loading
                        )
                    } else {
                        val minutes = otpSecondsRemaining / 60
                        val seconds = otpSecondsRemaining % 60
                        Text(
                            if (otpSecondsRemaining > 0) "OTP expires in ${minutes}:${seconds.toString().padStart(2, '0')}"
                            else "The five-minute OTP window has expired.",
                            color = if (otpSecondsRemaining > 0) SecondaryText else Warning,
                            fontSize = 11.sp
                        )
                        OutlinedTextField(
                            value = otp,
                            onValueChange = { value ->
                                otp = value.filter { it in '0'..'9' }.take(6)
                                error = ""
                                success = ""
                            },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("Enter 6-digit OTP") },
                            leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null, tint = SecondaryText.copy(.75f)) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                            shape = RoundedCornerShape(15.dp),
                            colors = fieldColors
                        )
                        PrimaryAction(
                            "Verify OTP and continue",
                            { verifyAdminOtp() },
                            enabled = AdminPhoneAuthRules.canVerifyOtp(mobile, otp) && otpSecondsRemaining > 0 && !loading
                        )
                        TextButton(
                            onClick = {
                                otpRequested = false
                                requestAdminOtp()
                            },
                            enabled = !loading && AdminPhoneAuthRules.canRequestOtp(mobile),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Resend SMS OTP", color = AccentRose)
                        }
                    }
                    TextButton(
                        onClick = {
                            useOtp = false
                            otp = ""
                            otpRequested = false
                            error = ""
                            success = ""
                        },
                        enabled = !loading,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Use password instead", color = AccentRose)
                    }
                }

                if (loading) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(color = Champagne, modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text("Authenticating securely…", color = SecondaryText, fontSize = 11.sp)
                    }
                }
                if (error.isNotBlank()) {
                    Text(error, color = AccentRose, fontSize = 11.sp, lineHeight = 16.sp)
                }
                if (success.isNotBlank()) {
                    Text(success, color = Success, fontSize = 11.sp, lineHeight = 16.sp)
                }
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = Champagne.copy(.8f), modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Secure sign-in · Your password is never displayed", color = SecondaryText.copy(.58f), fontSize = 9.sp)
                }
            }
        }
    }
}

@Composable private fun HomeScreen(customerName: String, index: Int, carouselTitles: List<String>, promoHeadline: String, promoCaption: String, testimonials: List<ContentTestimonial>, availableServices: List<BoutiqueService>, saved: Set<Int>, onSave: (Int) -> Unit, next: (Int) -> Unit, previous: (Int) -> Unit, services: () -> Unit, book: () -> Unit, offers: () -> Unit, gallery: () -> Unit, styles: () -> Unit) {
    var slideDirection by remember { mutableStateOf(1) }
    val remoteBanners = rememberPublishedMediaAssets(MediaCollection.BANNERS)
    val publishedServiceAssets = rememberPublishedMediaAssets(MediaCollection.SERVICES)
    // The carousel count follows the currently published remote banner records.
    val slideCount = remoteBanners.size.coerceAtLeast(1)
    val currentIndex = index.coerceIn(0, slideCount - 1)
    val moveNext = { slideDirection = 1; next((currentIndex + 1) % slideCount) }
    val movePrevious = { slideDirection = -1; previous((currentIndex - 1 + slideCount) % slideCount) }
    LaunchedEffect(currentIndex, slideCount, remoteBanners.size) {
        if (remoteBanners.isNotEmpty()) {
            delay(2000)
            moveNext()
        }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(15.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Column { Text("Hi, ${customerName.trim().takeIf { it.isNotBlank() && !it.equals("Guest Customer", ignoreCase = true) } ?: "Guest"}!", color = PrimaryText, fontFamily = FontFamily.Serif, fontSize = 24.sp, fontWeight = FontWeight.Bold); Text("Discover our services", color = SecondaryText.copy(.6f), fontSize = 12.sp) }
        if (remoteBanners.isNotEmpty()) {
        Card(
            modifier = Modifier.pointerInput(currentIndex, slideCount) {
                var dragDistance = 0f
                detectHorizontalDragGestures(
                    onHorizontalDrag = { change, dragAmount -> change.consume(); dragDistance += dragAmount },
                    onDragEnd = {
                        if (dragDistance < -48f) moveNext()
                        else if (dragDistance > 48f) movePrevious()
                        dragDistance = 0f
                    },
                    onDragCancel = { dragDistance = 0f }
                )
            }.clickable { book() },

            colors = CardDefaults.cardColors(
                containerColor = Canvas,
                contentColor = PrimaryText
            ),
            shape = RoundedCornerShape(22.dp),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
            border = null
        ) {
            AnimatedContent(
                targetState = currentIndex,
                transitionSpec = {
                    if (slideDirection > 0) {
                        (slideInHorizontally(tween(450)) { it } + fadeIn(tween(350))) togetherWith
                            (slideOutHorizontally(tween(450)) { -it } + fadeOut(tween(350)))
                    } else {
                        (slideInHorizontally(tween(450)) { -it } + fadeIn(tween(350))) togetherWith
                            (slideOutHorizontally(tween(450)) { it } + fadeOut(tween(350)))
                    }
                },
                label = "homeBannerCarousel"
            ) { slideIndex ->
            Box(
                Modifier.fillMaxWidth()
                    .height(184.dp)
                    .clip(RoundedCornerShape(22.dp))
            ) {
                val remoteBanner = remoteBanners.getOrNull(slideIndex)
                val imageModifier = Modifier.fillMaxSize().graphicsLayer {
                    // Preserve the original edge trim for the final three banner compositions.
                    val edgeTrim = if (slideIndex in 4..6) 1.025f else 1f
                    scaleX = edgeTrim
                    scaleY = edgeTrim
                }
                if (remoteBanner == null) {
                    Box(imageModifier.background(SurfaceHeader))
                } else {
                    AsyncImage(
                        model = remoteBanner.downloadUrl,
                        contentDescription = remoteBanner.title,
                        contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                        modifier = imageModifier
                    )
                }
            }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            (0 until slideCount).forEach { slide -> Box(Modifier.padding(horizontal = 3.dp).size(if (slide == currentIndex) 19.dp else 6.dp, 6.dp).clip(CircleShape).background(if (slide == currentIndex) AccentRose else BorderSubtle)) }
        }
        }
        Row(verticalAlignment = Alignment.CenterVertically) { Text("Our services", color = PrimaryText, fontSize = 20.sp, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f)); TextButton(onClick = services) { Text("View all") } }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            listOf(Triple("Draping", "draping", services), Triple("Pre-pleating", "prepleating", services), Triple("Bridal looks", "bridal_looks", styles), Triple("Our work", "our_work", gallery))
                .filter { item -> publishedServiceAssets.any { asset -> asset.id == item.second } }
                .forEach { item ->
                Column(Modifier.weight(1f).clickable { when (item.first) { "Bridal looks" -> styles(); "Our work" -> gallery(); else -> services() } }.padding(horizontal = 2.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Box(Modifier.size(64.dp).clip(CircleShape)) {
                        PublishedMediaImage(
                            collection = MediaCollection.SERVICES,
                            assetId = item.second,
                            contentDescription = item.first,
                            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                            modifier = Modifier.fillMaxSize().graphicsLayer {
                                // Preserve the existing circular image crop and stable sizing.
                                val imageScale = if (item.first == "Draping") 1.52f else 1.22f
                                scaleX = imageScale
                                scaleY = imageScale
                            }
                        )
                    }
                    Text(item.first, color = PrimaryText, fontSize = 9.sp, textAlign = TextAlign.Center, maxLines = 1)
                }
            }
        }
        Text("Popular services", color = PrimaryText, fontSize = 18.sp, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold)
        availableServices.take(3).forEach { service -> ServiceTile(service, services, { onSave(service.id) }, service.id in saved) }
        AuraCard("Explore Swathi’s work", "Discover draping styles and customer favourites") { Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { OutlinedButton(onClick = styles, Modifier.weight(1f)) { Text("Style discovery", fontSize = 10.sp) }; OutlinedButton(onClick = gallery, Modifier.weight(1f)) { Text("Work gallery", fontSize = 10.sp) } } }
        AuraCard("Offers & promotions", "Special packages and seasonal deals") { PrimaryAction("Explore offers", offers) }
        AuraCard("Loved by our customers", "Illustrative testimonials for the design preview") {
            testimonials.forEach { item ->
                Text("“${item.quote}”", color = PrimaryText, fontFamily = FontFamily.Serif, fontSize = 13.sp)
                Text("— ${item.author} · Demo review", color = SecondaryText.copy(.55f), fontSize = 9.sp)
            }
        }
        Text("Beautifully draped. Confidently celebrated.", color = AccentRose, fontFamily = FontFamily.Serif, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(14.dp))
    }
}
@Composable private fun ServicesScreen(services: List<BoutiqueService>, search: String, onSearch: (String) -> Unit, category: String, onCategory: (String) -> Unit, open: (BoutiqueService) -> Unit, save: (Int) -> Unit, saved: Set<Int>, title: String = "Our Services", loading: Boolean = false, loadError: String = "", retry: () -> Unit = {}) {
    val filterOptions = listOf("All", "Draping", "Prepleating")
    fun categoryKey(value: String): String = value.lowercase().filter { it.isLetterOrDigit() }
        .let { key -> if (key == "prepleating" || key == "prepleated") "prepleating" else key }
    val selectedCategory = categoryKey(category)
    val filtered = services.filter { service ->
        val serviceCategory = categoryKey(service.category)
        val matchesCategory = selectedCategory.isBlank() || selectedCategory == "all" ||
            (selectedCategory == "prepleating" && serviceCategory == "prepleating") ||
            (selectedCategory == "draping" && serviceCategory == "draping")
        val matchesSearch = search.isBlank() || service.name.contains(search.trim(), ignoreCase = true)
        matchesCategory && matchesSearch
    }
    Column(Modifier.fillMaxSize().padding(15.dp)) {
        ScreenTitle(title, "Choose the service that suits your saree and occasion.")
        FormField(search, onSearch, "Search services")
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            filterOptions.forEach { option ->
                val key = categoryKey(option)
                FilterChip(
                    selected = selectedCategory == key || (key == "all" && selectedCategory.isBlank()),
                    onClick = { onCategory(option) },
                    label = { Text(option, fontSize = 11.sp) }
                )
            }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            filtered.forEach { service -> ServiceTile(service, { open(service) }, { save(service.id) }, service.id in saved) }
            if (filtered.isEmpty()) {
                when {
                    loading -> Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(color = AccentRose)
                        Text("Loading services from Supabase…", color = SecondaryText)
                    }
                    loadError.isNotBlank() -> Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Unable to load services. Please check your connection and try again.", color = SecondaryText, textAlign = TextAlign.Center)
                        OutlinedButton(onClick = retry) { Text("Retry") }
                    }
                    title == "Saved services" -> EmptyScreen("No saved services in this category.")
                    else -> EmptyScreen("No services are currently available.")
                }
            }
        }
    }
}
@Composable private fun ServiceDetailScreen(service: BoutiqueService, saved: Boolean, toggleSave: () -> Unit, add: () -> Unit, gallery: () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(17.dp), verticalArrangement = Arrangement.spacedBy(13.dp)) {
        Box(Modifier.fillMaxWidth().height(235.dp).clip(RoundedCornerShape(22.dp))) {
            PublishedMediaImage(
                collection = MediaCollection.SERVICES,
                assetId = serviceArtworkId(service),
                contentDescription = service.name,
                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Surface(Modifier.align(Alignment.BottomStart).padding(12.dp), color = SurfaceOverlay.copy(alpha = .92f), shape = RoundedCornerShape(10.dp)) { Text("SWATHI’S SIGNATURE WORK", color = Champagne, fontSize = 9.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)) }
        }
        Text(service.category.uppercase(), color = AccentRose, letterSpacing = 1.4.sp, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        Text(service.name, fontSize = 27.sp, color = PrimaryText, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold)
        Text(service.description, color = SecondaryText.copy(.72f), fontSize = 13.sp)
        Text(money(service.price), color = PrimaryText, fontSize = 25.sp, fontWeight = FontWeight.Bold)
        AuraCard("Service details", "What is included") { listOf("Personalised draping consultation", "Careful pleat setting and secure finishing", "Final styling check before completion").forEach { Text("•  $it", fontSize = 12.sp, color = SecondaryText) } }
        SecondaryAction(if (saved) "Remove from wishlist" else "Save to wishlist", toggleSave)
        SecondaryAction("View style gallery", gallery)
        PrimaryAction("Add to booking", add)
    }
}
@Composable private fun StyleDiscoveryScreen(services: List<BoutiqueService>, open: (BoutiqueService) -> Unit, gallery: () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ScreenTitle("Style Discovery", "Explore the services currently offered.")
        services.forEach { service -> MenuRow(service.name, service.description, { open(service) }) }
        if (services.isEmpty()) EmptyScreen("Services will appear here when the catalogue is available.")
        PrimaryAction("Explore all work", gallery)
    }
}
@Composable private fun GalleryScreen(galleryTitles: List<String>, openServices: () -> Unit) {
    // The gallery must be driven by the published Supabase media manifest.
    // A hidden/deleted image must remove its card, not leave an empty placeholder.
    val publishedGalleryAssets = rememberPublishedMediaAssets(MediaCollection.GALLERY)
    var selectedArtworkId by remember { mutableStateOf<String?>(null) }
    val selectedArtwork = publishedGalleryAssets.firstOrNull { it.id == selectedArtworkId }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ScreenTitle("Work Gallery", "A showcase of draping, pleating and styling inspiration.")
        publishedGalleryAssets.forEach { asset ->
            // Keep Admin-managed gallery captions attached to their matching artwork IDs,
            // even when an earlier artwork is hidden or the image priority is reordered.
            val titleIndex = (0 until 6).firstOrNull { galleryAssetId(it) == asset.id } ?: -1
            val label = galleryTitles.getOrNull(titleIndex)?.takeIf { it.isNotBlank() } ?: asset.title
            Card(
                Modifier.fillMaxWidth().height(190.dp).clickable { selectedArtworkId = asset.id },
                shape = RoundedCornerShape(16.dp)
            ) {
                Box(Modifier.fillMaxSize()) {
                    PublishedMediaImage(
                        collection = MediaCollection.GALLERY,
                        assetId = asset.id,
                        contentDescription = label,
                        contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().background(SurfaceOverlay.copy(alpha = .92f)).padding(9.dp)) {
                        Text(label, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                        Text("Tap to view full image", color = Champagne, fontSize = 9.sp)
                    }
                }
            }
        }
        if (publishedGalleryAssets.isEmpty()) EmptyScreen("The work gallery is being updated.")
        PrimaryAction("Browse services", openServices)
    }
    selectedArtwork?.let { asset ->
        Dialog(onDismissRequest = { selectedArtworkId = null }, properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)) {
            Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
                PublishedMediaImage(
                    collection = MediaCollection.GALLERY,
                    assetId = asset.id,
                    contentDescription = asset.title,
                    contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
                IconButton(
                    onClick = { selectedArtworkId = null },
                    modifier = Modifier.align(Alignment.TopEnd).padding(16.dp).size(46.dp).background(SurfaceHeader, CircleShape)
                ) {
                    Icon(Icons.Default.Close, contentDescription = "Close full-screen image", tint = Color.White)
                }
            }
        }
    }
}
@Composable private fun OffersScreen(offers: List<PreviewOffer>, choose: (PreviewOffer) -> Unit) {
    val offerBanners = rememberPublishedMediaAssets(MediaCollection.OFFERS)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(11.dp)) {
        ScreenTitle("Offers & Promotions", "Current promotional offers configured by the business.")
        if (offerBanners.isNotEmpty()) {
            Text("Latest promotions", color = PrimaryText, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            offerBanners.forEach { banner ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = SurfaceCard)
                ) {
                    Column {
                        AsyncImage(
                            model = banner.downloadUrl,
                            contentDescription = banner.title,
                            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                            modifier = Modifier.fillMaxWidth().height(170.dp)
                        )
                        Text(banner.title, color = PrimaryText, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, modifier = Modifier.padding(10.dp))
                    }
                }
            }
        }
        offers.forEach { offer -> AuraCard(offer.name, offer.detail) { StatusPill("Active offer"); PrimaryAction("Book with this offer", { choose(offer) }) } }
        if (offers.isEmpty() && offerBanners.isEmpty()) EmptyScreen("No active offers are available right now.")
    }
}
@Composable private fun FaqScreen(items: List<ContentFaq>, back: () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        ScreenTitle("Help & FAQs", "Quick answers about bookings and services.")
        items.forEach { item -> AuraCard(item.question) { Text(item.answer, fontSize = 12.sp, color = SecondaryText.copy(.72f)) } }
        if (items.isEmpty()) EmptyScreen("FAQs will be added soon.")
        PrimaryAction("Back to profile", back)
    }
}
@Composable private fun MemberChoiceScreen(back: () -> Unit, login: () -> Unit, register: () -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(13.dp)
    ) {
        ScreenTitle("Your Membership", "Sign in to continue or create your free member account.")
        AuraCard("Welcome back", "Already have a Swathi’s Drape Aura membership?") {
            PrimaryAction("Already a Member", login)
        }
        AuraCard("Join our community", "Create an account to keep your bookings, profile and payment history together.") {
            SecondaryAction("Register as Member", register)
        }
        Text("Your account details and records are securely maintained in our backend.", color = SecondaryText.copy(.65f), fontSize = 10.sp)
        SecondaryAction("Back to profile", back)
    }
}

@Composable private fun MemberLoginScreen(
    loading: Boolean,
    error: String,
    onErrorCleared: () -> Unit,
    back: () -> Unit,
    onSubmit: (String, String) -> Unit
) {
    var mobile by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = Champagne, focusedLabelColor = Champagne,
        unfocusedBorderColor = BorderSubtle, unfocusedLabelColor = SecondaryText,
        cursorColor = Champagne, focusedTextColor = PrimaryText,
        unfocusedTextColor = PrimaryText, focusedContainerColor = SurfaceRaised,
        unfocusedContainerColor = SurfaceRaised
    )
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        ScreenTitle("Already a Member", "Sign in with your registered mobile number and password.")
        AuraCard("Member sign in") {
            OutlinedTextField(
                value = mobile,
                onValueChange = { mobile = it.filter(Char::isDigit).take(10); onErrorCleared() },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Username (mobile number)") },
                leadingIcon = { Text("+91", color = SecondaryText, modifier = Modifier.padding(start = 8.dp)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                shape = RoundedCornerShape(14.dp),
                colors = fieldColors
            )
            OutlinedTextField(
                value = password,
                onValueChange = { password = it; onErrorCleared() },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Password") },
                singleLine = true,
                visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    TextButton(onClick = { passwordVisible = !passwordVisible }) {
                        Text(if (passwordVisible) "Hide" else "Show", color = AccentRose, fontSize = 11.sp)
                    }
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                shape = RoundedCornerShape(14.dp),
                colors = fieldColors
            )
            if (error.isNotBlank()) Text(error, color = AccentRose, fontSize = 11.sp, lineHeight = 16.sp)
            PrimaryAction(
                if (loading) "Signing in…" else "Login",
                { onSubmit(mobile, password) },
                enabled = !loading && mobile.length == 10 && password.isNotBlank()
            )
        }
        SecondaryAction("Back", back)
    }
}

@Composable private fun MemberRegisterScreen(
    loading: Boolean,
    error: String,
    onErrorCleared: () -> Unit,
    back: () -> Unit,
    onSubmit: (String, String, String, Int?, String?, Double?) -> Unit
) {
    var fullName by remember { mutableStateOf("") }
    var mobile by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var age by remember { mutableStateOf("") }
    var height by remember { mutableStateOf("") }
    var sex by remember { mutableStateOf("") }
    var sexMenuExpanded by remember { mutableStateOf(false) }
    val ageValue = age.trim().takeIf { it.isNotEmpty() }?.toIntOrNull()
    val heightValue = height.trim().takeIf { it.isNotEmpty() }?.toDoubleOrNull()
    val ageValid = age.isBlank() || (ageValue != null && ageValue in 1..120)
    val heightValid = height.isBlank() || (heightValue != null && heightValue in 50.0..250.0)
    val normalizedName = fullName.trim()
    val nameValid = normalizedName.length in 3..60
    val canSubmit = nameValid && mobile.length == 10 && password.length >= 8 && ageValid && heightValid && !loading
    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = Champagne, focusedLabelColor = Champagne,
        unfocusedBorderColor = BorderSubtle, unfocusedLabelColor = SecondaryText,
        cursorColor = Champagne, focusedTextColor = PrimaryText,
        unfocusedTextColor = PrimaryText, focusedContainerColor = SurfaceRaised,
        unfocusedContainerColor = SurfaceRaised
    )
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        ScreenTitle("Register as Member", "Name and login credentials are required. Age, sex and height are optional.")
        AuraCard("Create your membership") {
            FormField(fullName, { fullName = it.take(60); onErrorCleared() }, "Name (required)")
            if (fullName.isNotBlank() && !nameValid) {
                Text("Enter a name with at least 3 characters.", color = AccentRose, fontSize = 10.sp)
            }
            OutlinedTextField(
                value = mobile,
                onValueChange = { mobile = it.filter(Char::isDigit).take(10); onErrorCleared() },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Username (mobile number)") },
                leadingIcon = { Text("+91", color = SecondaryText, modifier = Modifier.padding(start = 8.dp)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                shape = RoundedCornerShape(14.dp),
                colors = fieldColors
            )
            OutlinedTextField(
                value = password,
                onValueChange = { password = it; onErrorCleared() },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Create password (minimum 8 characters)") },
                singleLine = true,
                visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    TextButton(onClick = { passwordVisible = !passwordVisible }) {
                        Text(if (passwordVisible) "Hide" else "Show", color = AccentRose, fontSize = 11.sp)
                    }
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                shape = RoundedCornerShape(14.dp),
                colors = fieldColors
            )
            Divider(color = BorderSubtle)
            Text("Basic details · Optional", color = PrimaryText, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
            FormField(age, { age = it.filter(Char::isDigit).take(3); onErrorCleared() }, "Age in years (optional)", numeric = true)
            if (!ageValid) Text("Enter an age from 1 to 120, or leave this blank.", color = AccentRose, fontSize = 10.sp)
            FormField(height, { height = it.filter { ch -> ch.isDigit() || ch == '.' }.take(5); onErrorCleared() }, "Height in cm (optional)", numeric = true)
            if (!heightValid) Text("Enter a height between 50 and 250 cm, or leave this blank.", color = AccentRose, fontSize = 10.sp)
            Box {
                OutlinedTextField(
                    value = sex.ifBlank { "Not specified" },
                    onValueChange = {},
                    modifier = Modifier.fillMaxWidth().clickable { sexMenuExpanded = true },
                    label = { Text("Sex (optional)") },
                    readOnly = true,
                    trailingIcon = { IconButton(onClick = { sexMenuExpanded = true }) { Icon(Icons.Default.ArrowDropDown, "Choose sex", tint = AccentRose) } },
                    shape = RoundedCornerShape(14.dp),
                    colors = fieldColors
                )
                DropdownMenu(expanded = sexMenuExpanded, onDismissRequest = { sexMenuExpanded = false }) {
                    listOf("Not specified", "Male", "Female", "Other", "Prefer not to say").forEach { option ->
                        DropdownMenuItem(
                            text = { Text(option) },
                            onClick = { sex = if (option == "Not specified") "" else option; sexMenuExpanded = false; onErrorCleared() }
                        )
                    }
                }
            }
            Text("You can add or update these details later from My Account.", color = SecondaryText.copy(.62f), fontSize = 10.sp)
            if (error.isNotBlank()) Text(error, color = AccentRose, fontSize = 11.sp, lineHeight = 16.sp)
            PrimaryAction(
                if (loading) "Creating account…" else "Create Membership",
                { onSubmit(mobile, password, normalizedName, ageValue, sex.ifBlank { null }, heightValue) },
                enabled = canSubmit
            )
        }
        SecondaryAction("Back", back)
    }
}

@Composable private fun CustomerAccountScreen(
    name: String,
    phone: String,
    isMember: Boolean,
    isAdmin: Boolean,
    ageYears: Int?,
    sex: String,
    heightCm: Double?,
    bookings: List<PreviewBooking>,
    payments: List<RemotePayment>,
    saving: Boolean,
    onJoin: () -> Unit,
    onSaveProfile: (String, Int?, String?, Double?, () -> Unit) -> Unit,
    openBookings: () -> Unit,
    openBooking: (PreviewBooking) -> Unit,
    addresses: () -> Unit,
    help: () -> Unit,
    policy: () -> Unit,
    loginAdmin: () -> Unit,
    logout: () -> Unit
) {
    var editedName by remember(name) { mutableStateOf(name.takeUnless { it == "Guest Customer" }.orEmpty()) }
    var editedAge by remember(ageYears) { mutableStateOf(ageYears?.toString().orEmpty()) }
    var editedSex by remember(sex) { mutableStateOf(sex) }
    var editedHeight by remember(heightCm) { mutableStateOf(heightCm?.let { if (it % 1.0 == 0.0) it.toInt().toString() else it.toString() }.orEmpty()) }
    var sexMenuExpanded by remember { mutableStateOf(false) }
    var showUpdateDetails by remember { mutableStateOf(false) }
    val accountScrollState = rememberScrollState()
    val accountScope = rememberCoroutineScope()
    val ageValue = editedAge.trim().takeIf { it.isNotEmpty() }?.toIntOrNull()
    val heightValue = editedHeight.trim().takeIf { it.isNotEmpty() }?.toDoubleOrNull()
    val ageValid = editedAge.isBlank() || (ageValue != null && ageValue in 1..120)
    val heightValid = editedHeight.isBlank() || (heightValue != null && heightValue in 50.0..250.0)
    val canSave = editedName.trim().length in 3..60 && ageValid && heightValid
    Column(
        Modifier.fillMaxSize().verticalScroll(accountScrollState).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(11.dp)
    ) {
        if (isMember) {
            val displayName = name.trim().takeUnless { it.isBlank() || it == "Guest Customer" } ?: "Customer"
            ScreenTitle("Hi, $displayName!", "Welcome back to Swathi’s Drape Aura.")
            PrimaryAction(
                if (showUpdateDetails) "Close Update Details" else "Update Details",
                { showUpdateDetails = !showUpdateDetails },
                enabled = !saving
            )
            SecondaryAction("Logout", logout, enabled = !saving)
            if (showUpdateDetails) {
                AuraCard("Update Details", "Your account information is stored securely in Supabase.") {
                Text("Username / Mobile number", color = SecondaryText.copy(.65f), fontSize = 10.sp)
                Text(phone.ifBlank { "Not available" }, color = PrimaryText, fontWeight = FontWeight.SemiBold)
                FormField(editedName, { editedName = it.take(60) }, "Name")
                if (editedName.trim().length < 3) Text("Enter a name with at least 3 characters.", color = AccentRose, fontSize = 10.sp)
                FormField(editedAge, { editedAge = it.filter(Char::isDigit).take(3) }, "Age (optional)", numeric = true)
                if (!ageValid) Text("Enter an age from 1 to 120, or leave this blank.", color = AccentRose, fontSize = 10.sp)
                FormField(editedHeight, { editedHeight = it.filter { ch -> ch.isDigit() || ch == '.' }.take(5) }, "Height in cm (optional)", numeric = true)
                if (!heightValid) Text("Enter a height between 50 and 250 cm, or leave this blank.", color = AccentRose, fontSize = 10.sp)
                Box {
                    OutlinedTextField(
                        value = editedSex.ifBlank { "Not specified" },
                        onValueChange = {},
                        modifier = Modifier.fillMaxWidth().clickable { sexMenuExpanded = true },
                        label = { Text("Sex (optional)") },
                        readOnly = true,
                        trailingIcon = { IconButton(onClick = { sexMenuExpanded = true }) { Icon(Icons.Default.ArrowDropDown, "Choose sex", tint = AccentRose) } },
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Champagne, focusedLabelColor = Champagne,
                            unfocusedBorderColor = BorderSubtle, unfocusedLabelColor = SecondaryText,
                            cursorColor = Champagne, focusedTextColor = PrimaryText,
                            unfocusedTextColor = PrimaryText, focusedContainerColor = SurfaceRaised,
                            unfocusedContainerColor = SurfaceRaised
                        )
                    )
                    DropdownMenu(expanded = sexMenuExpanded, onDismissRequest = { sexMenuExpanded = false }) {
                        listOf("Not specified", "Male", "Female", "Other", "Prefer not to say").forEach { option ->
                            DropdownMenuItem(
                                text = { Text(option) },
                                onClick = { editedSex = if (option == "Not specified") "" else option; sexMenuExpanded = false }
                            )
                        }
                    }
                }
                PrimaryAction(
                    if (saving) "Saving changes…" else "Save changes",
                    {
                        onSaveProfile(editedName.trim(), ageValue, editedSex.ifBlank { null }, heightValue) {
                            showUpdateDetails = false
                            accountScope.launch { accountScrollState.animateScrollTo(0) }
                        }
                    },
                    enabled = canSave && !saving
                )
                }
            }

            if (bookings.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    Text("Your Account Activity", color = PrimaryText, fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
                AuraCard("Order history", "Your latest bookings") {
                    val recentBookings = bookings.take(3)
                    if (recentBookings.isEmpty()) {
                        Text("Your bookings will appear here once you place an order.", color = SecondaryText.copy(.65f), fontSize = 11.sp)
                    } else {
                        recentBookings.forEach { booking ->
                            Column(Modifier.fillMaxWidth().clickable { openBooking(booking) }.padding(vertical = 5.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(booking.id, modifier = Modifier.weight(1f), color = PrimaryText, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                                    StatusPill(booking.status)
                                }
                                Text("${booking.date} · ${booking.lines.joinToString { it.service.name }}", color = SecondaryText.copy(.65f), fontSize = 10.sp)
                                Text(
                                    "Total ${money(booking.total)} · Advance paid ${money(booking.advanceCollected)} · Balance paid ${money(booking.balanceCollected)} · Due ${money(booking.balance)}",
                                    color = PrimaryText,
                                    fontSize = 10.sp
                                )
                                if (booking.refund > 0) Text("Refund recorded: ${money(booking.refund)}", color = Success, fontSize = 10.sp)
                                if (booking.utr.isNotBlank()) Text("Payment reference: ${booking.utr}", color = SecondaryText.copy(.62f), fontSize = 9.sp)
                            }
                            if (booking != recentBookings.last()) Divider(color = BorderSubtle)
                        }
                        SecondaryAction("View all orders", openBookings)
                    }
                }
    
                AuraCard("Payment history", "Payments recorded against your bookings") {
                    val recentPayments = payments.sortedByDescending { it.createdAt }
                    if (recentPayments.isEmpty()) {
                        Text("Your verified advances, balances and refunds will appear here.", color = SecondaryText.copy(.65f), fontSize = 11.sp)
                    } else {
                        recentPayments.forEach { payment ->
                            val related = bookings.firstOrNull { it.backendId == payment.bookingId }
                            Column(Modifier.fillMaxWidth().clickable(enabled = related != null) { related?.let(openBooking) }.padding(vertical = 6.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(related?.id ?: "Booking payment", color = PrimaryText, fontWeight = FontWeight.SemiBold, fontSize = 11.sp, modifier = Modifier.weight(1f))
                                    Text(money((payment.amountPaise / 100L).toInt()), color = AccentRose, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                }
                                Text("${payment.paymentType} · ${payment.method} · ${payment.createdAt.take(10)}", color = SecondaryText.copy(.65f), fontSize = 10.sp)
                                if (payment.reference.isNotBlank()) Text("Reference: ${payment.reference}", color = SecondaryText.copy(.55f), fontSize = 9.sp)
                            }
                            if (payment != recentPayments.last()) Divider(color = BorderSubtle)
                        }
                    }
                }
                }
            }
        } else {
            ScreenTitle("My Profile", "Account details and preferences.")
            AuraCard("Welcome to Swathi’s Drape Aura", "Create your free membership to keep your bookings and payment history together.") {
                Text("Sign in or register to access your account from another device.", color = SecondaryText.copy(.68f), fontSize = 12.sp)
                PrimaryAction("Login to avail special benefits", onJoin)
            }
        }

        MenuRow("Saved addresses", "Manage home and studio locations", addresses)
        MenuRow("Help & FAQs", onClick = help)
        MenuRow("Cancellation & refund policy", onClick = policy)
        AuraCard("Business access", "For the Swathi’s Drape Aura team") {
            if (isAdmin) SecondaryAction("Sign out from Admin", logout, enabled = !saving)
            else SecondaryAction("Login as Admin", loginAdmin)
        }
        Text("Your personal information and customer records are managed by Supabase.", color = SecondaryText.copy(.55f), fontSize = 10.sp)
    }
}

@Composable private fun AddressesScreen(addresses: List<String>, current: String, onCurrent: (String) -> Unit, save: () -> Unit, continueToLocation: () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        ScreenTitle("Saved Addresses", "Choose or update a service location.")
        addresses.forEach { MenuRow(it, "Saved address", { onCurrent(it) }, if (current == it) "SELECTED" else null) }
        FormField(current, onCurrent, "New / selected address", multiline = true)
        PrimaryAction("Save address", save)
        SecondaryAction("Continue booking", continueToLocation)
    }
}

@Composable private fun BookingCartScreen(cart: List<CartLine>, services: List<BoutiqueService>, label: String, onLabel: (String) -> Unit, add: (BoutiqueService) -> Unit, remove: (Int) -> Unit, browse: () -> Unit, schedule: () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        ScreenTitle("Your Booking", "Add one service per saree. Different sarees can have different services.")
        AuraCard("Add saree item") {
            FormField(label, onLabel, "Saree / wearer label")
            services.forEach { service ->
                val quantity = cart.count { it.service.id == service.id }
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(service.name, color = PrimaryText, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        Text(money(service.price), color = SecondaryText.copy(.62f), fontSize = 11.sp)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(13.dp)) {
                        Box(
                            Modifier.size(36.dp).clip(CircleShape)
                                .background(if (quantity > 0) SelectedSurface else Color.Transparent)
                                .border(1.5.dp, if (quantity > 0) AccentRose else SecondaryText.copy(.28f), CircleShape)
                                .clickable(enabled = quantity > 0) {
                                    cart.lastOrNull { it.service.id == service.id }?.let { remove(it.id) }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text("−", color = if (quantity > 0) AccentRose else SecondaryText.copy(.3f), fontSize = 22.sp, fontWeight = FontWeight.Medium)
                        }
                        Text(quantity.toString(), color = PrimaryText, fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.widthIn(min = 18.dp), textAlign = TextAlign.Center)
                        Box(
                            Modifier.size(36.dp).clip(CircleShape)
                                .background(Champagne)
                                .clickable { add(service) },
                            contentAlignment = Alignment.Center
                        ) {
                            Text("+", color = OnChampagne, fontSize = 22.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                }
                if (service != services.lastOrNull()) Divider(color = BorderSubtle.copy(alpha = .7f), thickness = 1.dp)
            }
        }
        val groupedCart = cart.groupBy { it.service.id }
        AuraCard("Selected items (${cart.size})") {
            if (cart.isEmpty()) EmptyScreen("No sarees added yet")
            groupedCart.values.forEachIndexed { index, matchingLines ->
                val firstLine = matchingLines.first()
                val quantity = matchingLines.size
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text("${firstLine.service.name} (×$quantity)", color = PrimaryText, fontWeight = FontWeight.SemiBold)
                        Text(matchingLines.map { it.saree }.distinct().joinToString(", "), color = SecondaryText.copy(.62f), fontSize = 11.sp)
                    }
                    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(money(firstLine.service.price * quantity), color = PrimaryText, fontWeight = FontWeight.Bold)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                            IconButton(
                                onClick = { remove(matchingLines.last().id) },
                                modifier = Modifier.size(30.dp)
                            ) { Text("−", color = AccentRose, fontSize = 20.sp, fontWeight = FontWeight.Medium) }
                            Text(quantity.toString(), color = PrimaryText, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            IconButton(
                                onClick = { add(firstLine.service) },
                                modifier = Modifier.size(30.dp)
                            ) { Text("+", color = AccentRose, fontSize = 20.sp, fontWeight = FontWeight.Medium) }
                            IconButton(
                                onClick = { matchingLines.forEach { remove(it.id) } },
                                modifier = Modifier.size(30.dp)
                            ) { Icon(Icons.Default.Delete, null, tint = AccentRose, modifier = Modifier.size(18.dp)) }
                        }
                    }
                }
                if (index < groupedCart.size - 1) Divider(color = BorderSubtle.copy(alpha = .7f), thickness = 1.dp)
            }
            Divider()
            Row {
                Text("Subtotal", Modifier.weight(1f), color = SecondaryText)
                Text(money(cart.sumOf { it.service.price }), color = PrimaryText, fontWeight = FontWeight.Bold)
            }
        }
        SecondaryAction("Browse all services", browse)
        PrimaryAction("Proceed to schedule", schedule, enabled = cart.isNotEmpty())
    }
}
@Composable private fun ScheduleScreen(date: String, onDate: (String) -> Unit, slot: String, onSlot: (String) -> Unit, next: () -> Unit) {
    val selectedDay = date.substringBefore(" ").toIntOrNull() ?: 21
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ScreenTitle("Select Date & Slot", "Choose your event date and preferred appointment time.")
        AuraCard("December 2026", "Demo availability calendar · subject to admin confirmation") {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Text("‹", color = AccentRose, fontSize = 20.sp); Text("December 2026", color = PrimaryText, fontWeight = FontWeight.Bold); Text("›", color = AccentRose, fontSize = 20.sp) }
            Row(Modifier.fillMaxWidth()) { listOf("S", "M", "T", "W", "T", "F", "S").forEach { Text(it, modifier = Modifier.weight(1f), textAlign = TextAlign.Center, fontWeight = FontWeight.Bold, color = AccentRose, fontSize = 10.sp) } }
            for (week in 0..4) {
                Row(Modifier.fillMaxWidth()) {
                    for (column in 0..6) {
                        val day = week * 7 + column - 1
                        if (day !in 1..31) Spacer(Modifier.weight(1f).height(38.dp))
                        else Box(Modifier.weight(1f).height(38.dp).padding(2.dp).clip(CircleShape).background(if (day == selectedDay) Champagne else Color.Transparent).clickable { onDate("$day Dec 2026") }, contentAlignment = Alignment.Center) {
                            Text(day.toString(), color = if (day == selectedDay) OnChampagne else SecondaryText, fontSize = 11.sp, fontWeight = if (day == selectedDay) FontWeight.Bold else FontWeight.Normal)
                        }
                    }
                }
            }
            Text("Selected date: $date", color = AccentRose, fontWeight = FontWeight.SemiBold, fontSize = 11.sp)
        }
        AuraCard("Available Slots", "Final capacity is revalidated by Admin.") {
            listOf("08:00 AM", "09:30 AM", "11:00 AM", "02:00 PM", "04:00 PM", "06:00 PM").chunked(2).forEach { row -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { row.forEach { s -> FilterChip(selected = slot == s, onClick = { onSlot(s) }, label = { Text(s, fontSize = 11.sp) }, modifier = Modifier.weight(1f)) } } }
        }
        PrimaryAction("Continue to location", next)
    }
}
@Composable private fun LocationScreen(location: String, onLocation: (String) -> Unit, address: String, onAddress: (String) -> Unit, instructions: String, onInstructions: (String) -> Unit, addresses: List<String>, referenceCount: Int, onReferencePhotos: (List<Uri>) -> Unit, travelCharge: Int, next: () -> Unit) {
    val referencePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris -> onReferencePhotos(uris) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(11.dp)) {
        ScreenTitle("Service Location", "Choose studio visit or home service.")
        listOf("At Swathi’s Studio" to "Studio visit", "Home Service" to "Home service").forEach { (title, value) ->
            Card(Modifier.fillMaxWidth().clickable { onLocation(value) }, colors = CardDefaults.cardColors(containerColor = if (location == value) SelectedSurface else SurfaceCard), shape = RoundedCornerShape(14.dp), border = androidx.compose.foundation.BorderStroke(1.dp, BorderSubtle)) { Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) { RadioButton(selected = location == value, onClick = { onLocation(value) }); Column { Text(title, color = PrimaryText, fontWeight = FontWeight.Bold); Text(if (value == "Home service") "Travel charges may apply" else "Studio appointment", color = SecondaryText.copy(.6f), fontSize = 11.sp) } } }
        }
        if (location == "Home service") {
            AuraCard("Home address") { FormField(address, onAddress, "Door number, street, area and PIN code", multiline = true); addresses.forEach { TextButton(onClick = { onAddress(it) }) { Text("Use $it", color = AccentRose, fontSize = 10.sp) } }; Text("Illustrative travel charge: ${money(travelCharge)}. Admin confirms the final amount.", color = AccentRose, fontSize = 11.sp) }
        } else AuraCard("Studio location") { Text("Swathi’s Studio, Chennai", color = PrimaryText, fontWeight = FontWeight.Bold); Text("Full appointment details will be shared after approval.", fontSize = 11.sp, color = SecondaryText.copy(.6f)) }
        FormField(instructions, onInstructions, "Special instructions (optional)", multiline = true)
        AuraCard("Reference photos (optional)") { SecondaryAction("Add saree / style reference photos", { referencePicker.launch("image/*") }); Text(if (referenceCount > 0) "$referenceCount photo(s) selected for this demo booking." else "No reference photos selected.", color = SecondaryText.copy(.6f), fontSize = 10.sp); Text("Selected photos remain local to this preview; cloud upload is not connected.", color = AccentRose, fontSize = 10.sp) }
        PrimaryAction("Continue to booking summary", next)
    }
}
@Composable private fun BookingSummaryScreen(cart: List<CartLine>, date: String, slot: String, location: String, address: String, instructions: String, travel: Int, offers: List<PreviewOffer>, selectedOffer: String, onOffer: (String) -> Unit, discount: Int, accepted: Boolean, onAccepted: (Boolean) -> Unit, policy: () -> Unit, submit: () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(11.dp)) {
        ScreenTitle("Booking Summary", "Review your services and appointment before submitting.")
        AuraCard("Appointment") { Text("$date · $slot", color = PrimaryText, fontWeight = FontWeight.Bold); Text(location, color = SecondaryText); Text(address, color = SecondaryText.copy(.65f), fontSize = 11.sp); if (instructions.isNotBlank()) Text("Note: $instructions", fontSize = 11.sp) }
        AuraCard("${cart.size} Saree(s) · ${cart.size} Service(s)") {
            cart.forEach { Row { Column(Modifier.weight(1f)) { Text(it.saree, color = PrimaryText, fontWeight = FontWeight.Bold, fontSize = 12.sp); Text(it.service.name, color = SecondaryText.copy(.62f), fontSize = 10.sp) }; Text(money(it.service.price), color = PrimaryText, fontWeight = FontWeight.Bold) } }
        }
        val subtotal = cart.sumOf { it.service.price }
        AuraCard("Offers & discounts") {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(selected = selectedOffer == "No offer", onClick = { onOffer("No offer") }, label = { Text("No offer", fontSize = 10.sp) })
                offers.forEach { offer -> FilterChip(selected = selectedOffer == offer.name, onClick = { onOffer(offer.name) }, label = { Text(offer.name, fontSize = 10.sp) }) }
            }
            val selected = offers.firstOrNull { it.name == selectedOffer }
            Text(when {
                selected == null -> "Choose an active offer or continue without a discount."
                cart.size < selected.minSarees -> "Add at least ${selected.minSarees} saree(s) to qualify."
                selected.discountPercent > 0 -> "${selected.discountPercent}% discount applied."
                selected.flatDiscount > 0 -> "${money(selected.flatDiscount.coerceAtMost(subtotal))} flat discount applied."
                else -> selected.detail
            }, color = AccentRose, fontSize = 10.sp)
        }
        val payable = (subtotal + travel - discount).coerceAtLeast(0)
        AuraCard("Price breakdown") { PriceRow("Subtotal", money(subtotal)); PriceRow("Travel charges", money(travel)); if (discount > 0) PriceRow("Offer discount", "−${money(discount)}"); PriceRow("Total amount", money(payable), true); PriceRow("20% advance after approval", money((payable + 4) / 5)); Text("Remaining balance is paid directly to Swathi in cash or UPI after service.", color = SecondaryText.copy(.6f), fontSize = 10.sp) }
        AuraCard("Cancellation & refund policy") { Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(accepted, onAccepted); Text("I have read and agree to the cancellation and refund policy.", fontSize = 11.sp, color = SecondaryText) }; TextButton(onClick = policy) { Text("Read full policy", color = AccentRose) } }
        Text("No payment is due now. Admin approval is required before advance payment.", color = AccentRose, fontWeight = FontWeight.SemiBold, fontSize = 11.sp)
        PrimaryAction("Submit Booking Request", submit, enabled = accepted && cart.isNotEmpty())
    }
}
@Composable private fun PriceRow(label: String, value: String, strong: Boolean = false) { Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) { Text(label, Modifier.weight(1f), color = if (strong) PrimaryText else SecondaryText.copy(.7f), fontWeight = if (strong) FontWeight.Bold else FontWeight.Normal, fontSize = 12.sp); Text(value, color = PrimaryText, fontWeight = if (strong) FontWeight.Bold else FontWeight.SemiBold, fontSize = 12.sp) } }
@Composable private fun RequestSubmittedScreen(id: String, track: () -> Unit, home: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(22.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Icon(Icons.Default.CheckCircle, null, tint = Success, modifier = Modifier.size(72.dp)); Text("Request Submitted", color = PrimaryText, fontSize = 27.sp, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold); Text("Your booking request has been sent for admin review.", color = SecondaryText.copy(.65f), textAlign = TextAlign.Center); DemoTag("APPROVAL PENDING"); Text(id, color = AccentRose, fontWeight = FontWeight.Bold); Text("You will receive an update through WhatsApp. Payment is requested only after approval.", textAlign = TextAlign.Center, fontSize = 12.sp); PrimaryAction("Track booking", track); SecondaryAction("Back to home", home)
    }
}
@Composable private fun BookingHistoryScreen(bookings: List<PreviewBooking>, filter: String, onFilter: (String) -> Unit, open: (PreviewBooking) -> Unit) {
    val filters = listOf("All", "Upcoming", "Completed", "Cancelled")
    val counts = filters.associateWith { option ->
        bookings.count { booking ->
            when (option) {
                "Upcoming" -> booking.status !in listOf("Completed – Balance Settled", "Cancelled", "Rejected") && !booking.status.startsWith("Completed")
                "Completed" -> booking.status.startsWith("Completed")
                "Cancelled" -> booking.status.contains("Cancel", ignoreCase = true) || booking.status == "Rejected"
                else -> true
            }
        }
    }
    val visible = bookings.filter { booking ->
        when (filter) {
            "Upcoming" -> booking.status !in listOf("Completed – Balance Settled", "Cancelled", "Rejected") && !booking.status.startsWith("Completed")
            "Completed" -> booking.status.startsWith("Completed")
            "Cancelled" -> booking.status.contains("Cancel", ignoreCase = true) || booking.status == "Rejected"
            else -> true
        }
    }.sortedByDescending { it.date }
    Column(Modifier.fillMaxSize().padding(14.dp)) {
        ScreenTitle("My Bookings", "Track requests, confirmations and completed appointments.")
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            filters.forEach { option ->
                FilterChip(
                    selected = filter == option,
                    onClick = { if (filter != option) onFilter(option) },
                    enabled = true,
                    label = { Text("${option} (${counts[option] ?: 0})", fontSize = 10.sp) }
                )
            }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            visible.forEach { booking -> BookingCard(booking) { open(booking) } }
            if (visible.isEmpty()) EmptyScreen(if (filter == "All") "No bookings yet." else "No $filter bookings found.")
        }
    }
}
@Composable private fun BookingCard(b: PreviewBooking, open: () -> Unit) {
    Card(Modifier.fillMaxWidth().clickable(onClick = open), colors = CardDefaults.cardColors(containerColor = SurfaceCard), shape = RoundedCornerShape(15.dp), border = androidx.compose.foundation.BorderStroke(1.dp, BorderSubtle)) {
        Column(Modifier.padding(13.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) { Text(b.id, color = PrimaryText, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f), fontSize = 12.sp); StatusPill(b.status) }
            Text("${b.date} · ${b.slot} · ${b.lines.size} item(s)", color = SecondaryText.copy(.68f), fontSize = 11.sp)
            Text(b.lines.joinToString { it.service.name }, color = SecondaryText, fontSize = 12.sp)
            Text(money(b.total), color = PrimaryText, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable private fun BookingDetailScreen(
    booking: PreviewBooking, workspace: Workspace, onPay: () -> Unit, onCancel: () -> Unit, onReschedule: () -> Unit,
    onSubmitFeedback: () -> Unit, onReceipt: () -> Unit, onTrack: () -> Unit, onAdminApprove: () -> Unit, onAdminReject: () -> Unit,
    onStaffAssign: () -> Unit, onUTR: () -> Unit
) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(15.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        ScreenTitle("Booking Details", booking.id)
        AuraCard("Booking status") { StatusPill(booking.status); Text("${booking.date} · ${booking.slot}", color = PrimaryText, fontWeight = FontWeight.Bold); Text("${booking.location} · ${booking.address}", fontSize = 11.sp, color = SecondaryText.copy(.7f)); Text("Customer: ${booking.customer} · ${booking.phone}", fontSize = 11.sp) }
        AuraCard("Service items") { booking.lines.forEach { PriceRow("${it.saree} · ${it.service.name}", money(it.service.price)) }; Divider(); PriceRow("Subtotal", money(booking.subtotal)); PriceRow("Travel", money(booking.travel)); PriceRow("Discount", "−${money(booking.discount)}"); PriceRow("Total", money(booking.total), true); PriceRow("Advance (20%)", money(booking.advance)); PriceRow("Balance", money(booking.balance)) }
        AuraCard("Booking timeline", "Request → approval → advance verification → service → balance") {
            val steps = listOf("Request submitted", "Admin approved", "Advance verified", "Staff assigned", "Service completed", "Balance settled")
            steps.forEachIndexed { i, step -> Row(verticalAlignment = Alignment.CenterVertically) { Icon(if (i <= timelinePosition(booking)) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked, null, tint = if (i <= timelinePosition(booking)) Success else BorderSubtle, modifier = Modifier.size(17.dp)); Spacer(Modifier.width(8.dp)); Text(step, color = if (i <= timelinePosition(booking)) PrimaryText else SecondaryText.copy(.45f), fontSize = 11.sp) } }
        }
        if (workspace == Workspace.CUSTOMER) {
            if (booking.status == "Approved – Awaiting Advance") PrimaryAction("Pay 20% Advance", onPay)
            if (booking.status == "Completed – Balance Settled") { PrimaryAction("View receipt", onReceipt); if (booking.feedback == 0) SecondaryAction("Give feedback", onSubmitFeedback) }
            if (booking.status !in listOf("Completed – Awaiting Balance", "Completed – Balance Settled", "Cancelled", "Cancelled – Refund Processed", "Rejected", "Refund Pending", "Cancellation Requested")) { SecondaryAction("Request reschedule", onReschedule); SecondaryAction("Request cancellation", onCancel) }
        }
        if (workspace == Workspace.ADMIN) {
            if (booking.status == "Request Submitted") { PrimaryAction("Approve booking", onAdminApprove); SecondaryAction("Reject booking", onAdminReject) }
            if (booking.status == "UTR Submitted – Awaiting Verification") SecondaryAction("Open payment verification", onUTR)
            if (booking.status == "Advance Verified – Confirmed") PrimaryAction("Assign staff", onStaffAssign)
            if (booking.status == "Completed – Awaiting Balance") Text("Record remaining balance in Payment Ledger.", color = AccentRose, fontSize = 11.sp)
        }
        TextButton(onClick = onTrack) { Text("Refresh timeline", color = AccentRose) }
    }
}
private fun timelinePosition(b: PreviewBooking): Int = when {
    b.status == "Request Submitted" -> 0
    b.status == "Approved – Awaiting Advance" || b.status == "UTR Submitted – Awaiting Verification" -> 1
    b.status.contains("Advance Verified") -> 2
    b.status in listOf("Assigned", "Accepted", "Travelling", "Arrived", "In Progress") -> 3
    b.status == "Completed – Awaiting Balance" -> 4
    b.status == "Completed – Balance Settled" -> 5
    else -> 0
}
@Composable private fun ReceiptScreen(b: PreviewBooking) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp), verticalArrangement = Arrangement.spacedBy(11.dp)) {
        ScreenTitle("Payment Summary", b.id, "NON-TAX SUMMARY")
        AuraCard("Swathi’s Drape Aura") { Text("Service receipt · ${b.date}", color = SecondaryText.copy(.65f), fontSize = 11.sp); Text("Customer: ${b.customer}", color = PrimaryText, fontWeight = FontWeight.Bold); Text("Appointment: ${b.slot} · ${b.location}", color = SecondaryText, fontSize = 11.sp) }
        AuraCard("Itemised services") { b.lines.forEach { PriceRow("${it.saree} · ${it.service.name}", money(it.service.price)) }; PriceRow("Subtotal", money(b.subtotal)); PriceRow("Travel charges", money(b.travel)); if (b.discount > 0) PriceRow("Discount", "−${money(b.discount)}"); PriceRow("Total booking value", money(b.total), true) }
        AuraCard("Payment record") { PriceRow("Advance verified", money(b.advanceCollected)); PriceRow("Balance received", money(b.balanceCollected)); PriceRow("Balance method", b.balanceMethod.ifBlank { "Not recorded" }); PriceRow("Refund recorded", money(b.refund)); PriceRow("Booking status", b.status, true) }
        Text("Payment summary from recorded Supabase transactions. This is not a GST/tax invoice.", color = SecondaryText.copy(.7f), fontSize = 10.sp)
    }
}

@Composable private fun UpiPaymentScreen(b: PreviewBooking, upiId: String, submitUtr: () -> Unit) {
    val hasConfiguredUpi = upiId.isNotBlank() && !upiId.equals("UPI details to be confirmed", ignoreCase = true)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(11.dp)) {
        ScreenTitle("Pay Advance", "Booking ${b.id}")
        AuraCard("20% advance payment") {
            Text(money(b.advance), fontSize = 30.sp, color = PrimaryText, fontWeight = FontWeight.Bold)
            Text("Total booking value: ${money(b.total)}", color = SecondaryText.copy(.65f), fontSize = 11.sp)
        }
        AuraCard("UPI payment details") {
            if (hasConfiguredUpi) {
                Text("UPI ID", color = SecondaryText, fontSize = 10.sp)
                Text(upiId, color = PrimaryText, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Text("Open your preferred UPI app, pay the advance amount shown above, then enter the transaction reference on the next screen.", color = SecondaryText.copy(.72f), fontSize = 11.sp)
            } else {
                Text("UPI payment is not configured yet. Please contact Swathi before transferring any money.", color = AccentRose, fontSize = 11.sp)
            }
        }
        Text("Payment is not automatically collected or verified by this app. Your UTR will be reviewed by Admin.", color = SecondaryText.copy(.7f), fontSize = 10.sp, textAlign = TextAlign.Center)
        PrimaryAction("I have paid — submit UTR", submitUtr, enabled = hasConfiguredUpi)
    }
}
@Composable private fun UtrScreen(utr: String, onUtr: (String) -> Unit, photoAttached: Boolean, onPhoto: (Uri) -> Unit, submit: () -> Unit) {
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri -> if (uri != null) onPhoto(uri) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ScreenTitle("Submit UTR", "Enter the UPI transaction reference for manual verification.")
        FormField(utr, onUtr, "UTR / Transaction ID")
        SecondaryAction("Upload payment screenshot (optional)", { picker.launch("image/*") })
        if (photoAttached) StatusPill("Payment screenshot selected")
        Text("Submitting a UTR is only a payment claim. Admin verification is required before confirmation.", color = AccentRose, fontSize = 11.sp)
        PrimaryAction("Submit for verification", submit, enabled = utr.isNotBlank())
    }
}
@Composable private fun CancellationPolicyScreen(back: () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(17.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        ScreenTitle("Cancellation & Refund Policy", "Preview policy. Final windows and refund amounts remain admin-configurable.")
        listOf("Before admin approval" to "The customer may submit a cancellation request for owner review.", "After approval" to "The owner reviews the request against the policy accepted with the booking.", "After advance verification" to "The owner determines any authorised refund and records the amount.", "After staff assignment" to "Cancellation and rescheduling are reviewed against service capacity and the accepted policy.", "Rescheduling" to "A new date and slot are subject to staff and slot availability.", "Refund processing" to "Admin records the authorised refund amount and payment method after review.").forEach { (a, b) -> AuraCard(a) { Text(b, color = SecondaryText.copy(.7f), fontSize = 12.sp) } }
        Text("Exact cancellation time windows and refund percentages are not configured in this demo and must be set by the owner before launch.", color = AccentRose, fontSize = 11.sp)
        PrimaryAction("Back", back)
    }
}
@Composable private fun CancellationRequestScreen(reason: String, onReason: (String) -> Unit, submit: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { ScreenTitle("Request Cancellation", "Your request will be reviewed by the admin."); listOf("Change of plans", "Event postponed", "Duplicate booking", "Other reason").forEach { FilterChip(selected = reason == it, onClick = { onReason(it) }, label = { Text(it) }) }; PrimaryAction("Submit cancellation request", submit) }
}
@Composable private fun RescheduleScreen(date: String, onDate: (String) -> Unit, slot: String, onSlot: (String) -> Unit, submit: () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp), verticalArrangement = Arrangement.spacedBy(11.dp)) { ScreenTitle("Request Reschedule", "Choose a preferred new appointment date and time."); listOf("22 Dec 2026", "23 Dec 2026", "24 Dec 2026", "26 Dec 2026").forEach { FilterChip(selected = date == it, onClick = { onDate(it) }, label = { Text(it) }) }; listOf("09:30 AM", "11:00 AM", "02:00 PM", "04:00 PM").forEach { FilterChip(selected = slot == it, onClick = { onSlot(it) }, label = { Text(it) }) }; PrimaryAction("Submit reschedule request", submit) }
}
@Composable private fun FeedbackScreen(rating: Int, onRating: (Int) -> Unit, text: String, onText: (String) -> Unit, submit: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(18.dp), verticalArrangement = Arrangement.spacedBy(13.dp)) { ScreenTitle("Give Feedback", "Share your experience with Swathi’s Drape Aura."); Row(horizontalArrangement = Arrangement.Center, modifier = Modifier.fillMaxWidth()) { (1..5).forEach { i -> IconButton(onClick = { onRating(i) }) { Icon(Icons.Default.Star, null, tint = if (i <= rating) Champagne else BorderSubtle, modifier = Modifier.size(32.dp)) } } }; FormField(text, onText, "Your comments (optional)", multiline = true); PrimaryAction("Submit feedback", submit) }
}

@Composable private fun AdminDashboard(
    bookings: List<PreviewBooking>, revenue: Int, collected: Int, outstanding: Int, expenses: Int, profit: Int,
    navigate: (Page) -> Unit, open: (PreviewBooking) -> Unit
) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(14.dp), verticalArrangement = Arrangement.spacedBy(11.dp)) {
        ScreenTitle("Admin Dashboard", "Live bookings, payments and business operations", "LIVE DATA")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { MetricCard("Total Revenue", money(revenue), Modifier.weight(1f)); MetricCard("Total Expenses", money(expenses), Modifier.weight(1f)) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { MetricCard("Net Operating Profit", money(profit), Modifier.weight(1f)); MetricCard("Outstanding Balance", money(outstanding), Modifier.weight(1f)) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { MetricCard("Cash Recorded", money(collected), Modifier.weight(1f)); MetricCard("Bookings", bookings.size.toString(), Modifier.weight(1f)) }
        AuraCard("Booking approvals", "Requests that need owner attention") {
            val requests = bookings.filter { it.status == "Request Submitted" }
            Text("${requests.size} booking request(s) pending review", color = PrimaryText, fontWeight = FontWeight.Bold)
            requests.take(3).forEach { BookingCard(it) { open(it) } }
            PrimaryAction("Review all bookings", { navigate(Page.ADMIN_BOOKINGS) })
        }
        AuraCard("Quick management") {
            listOf("Calendar & Availability" to Page.CALENDAR, "Payment Verification" to Page.PAYMENTS, "Image & Media Management" to Page.MEDIA_MANAGEMENT, "Staff Management" to Page.STAFF_ADMIN, "Payment Ledger" to Page.PAYMENT_LEDGER, "Expenses" to Page.EXPENSES, "Business Intelligence" to Page.BI).forEach { (n, p) -> MenuRow(n, onClick = { navigate(p) }) }
        }
    }
}
@Composable private fun AdminBookingsScreen(bookings: List<PreviewBooking>, filter: String, onFilter: (String) -> Unit, open: (PreviewBooking) -> Unit, change: (PreviewBooking, String) -> Unit) {
    Column(Modifier.fillMaxSize().padding(14.dp)) {
        ScreenTitle("Booking Management", "Review, approve, reject and manage all booking requests.")
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) { listOf("All", "Request Submitted", "Approved – Awaiting Advance", "UTR Submitted – Awaiting Verification", "Confirmed").forEach { f -> FilterChip(selected = filter == f, onClick = { onFilter(f) }, label = { Text(if (f == "Request Submitted") "Requests" else if (f == "Approved – Awaiting Advance") "Approved" else if (f == "UTR Submitted – Awaiting Verification") "UTR" else f, fontSize = 9.sp) }) } }
        val filtered = bookings.filter { when (filter) { "Request Submitted", "Approved – Awaiting Advance", "UTR Submitted – Awaiting Verification" -> it.status == filter; "Confirmed" -> it.status.contains("Confirmed") || it.status == "Assigned"; else -> true } }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            filtered.forEach { b ->
                AuraCard(b.id, "${b.customer} · ${b.date} · ${b.slot}") {
                    StatusPill(b.status); Text(b.lines.joinToString { it.service.name }, color = SecondaryText, fontSize = 11.sp); Text("Total ${money(b.total)}", color = PrimaryText, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { OutlinedButton(onClick = { open(b) }, modifier = Modifier.weight(1f)) { Text("Details", fontSize = 10.sp) }; if (b.status == "Request Submitted") Button(onClick = { change(b, "Approved – Awaiting Advance") }, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = Champagne, contentColor = OnChampagne)) { Text("Approve", fontSize = 10.sp) } }
                    if (b.status == "Request Submitted") TextButton(onClick = { change(b, "Rejected") }) { Text("Reject request", color = AccentRose) }
                }
            }
            if (filtered.isEmpty()) EmptyScreen("No bookings in this filter")
        }
    }
}
@Composable private fun AdminBookingDetailScreen(b: PreviewBooking, staff: List<String>, approve: () -> Unit, reject: () -> Unit, assign: () -> Unit, cancellation: () -> Unit, reschedule: () -> Unit, verifyPayment: () -> Unit, startService: () -> Unit, completeService: () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(11.dp)) {
        ScreenTitle("Booking Approval", b.id)
        AuraCard("Customer & appointment") { Text(b.customer, color = PrimaryText, fontWeight = FontWeight.Bold); Text(b.phone, color = SecondaryText.copy(.65f), fontSize = 11.sp); Text("${b.date} · ${b.slot}", color = SecondaryText); Text("${b.location} · ${b.address}", color = SecondaryText.copy(.65f), fontSize = 11.sp); Text("Instructions: ${b.instructions.ifBlank { "None" }}", fontSize = 11.sp) }
        AuraCard("Requested services") { b.lines.forEach { PriceRow("${it.saree} · ${it.service.name}", money(it.service.price)) }; Divider(); PriceRow("Subtotal", money(b.subtotal)); PriceRow("Travel", money(b.travel)); PriceRow("Total", money(b.total), true); PriceRow("Advance due (20%)", money(b.advance)) }
        AuraCard("Team availability") { if (staff.isEmpty()) Text("No team members configured yet.", color = SecondaryText, fontSize = 11.sp) else staff.forEach { Text("•  $it", color = SecondaryText, fontSize = 11.sp) } }
        if (b.status == "Request Submitted") { PrimaryAction("Approve booking", approve); SecondaryAction("Reject booking", reject) }
        if (b.status == "UTR Submitted – Awaiting Verification") PrimaryAction("Verify submitted UTR", verifyPayment)
        if (b.status.contains("Confirmed") || b.status == "Assigned") PrimaryAction("Assign / Reassign staff", assign)
        if (b.status == "Assigned") PrimaryAction("Mark service started", startService)
        if (b.status == "Assigned" || b.status == "In Progress") PrimaryAction("Mark service completed", completeService)
        if (b.status == "Cancellation Requested") PrimaryAction("Review cancellation request", cancellation)
        if (b.status == "Reschedule Requested") PrimaryAction("Review reschedule request", reschedule)
        Text("Approval does not collect payment. Customer must submit UTR and admin must verify it manually.", color = AccentRose, fontSize = 11.sp)
    }
}
@Composable private fun CalendarAvailabilityScreen(bookings: List<PreviewBooking>, capacity: Int, onCapacity: (Int) -> Unit, open: (PreviewBooking) -> Unit) {
    val activeBookings = bookings.filter { it.status !in listOf("Rejected", "Cancelled", "Cancelled – Refund Processed", "Refund Pending") }
    val byDate = activeBookings.groupBy { it.date }.entries.sortedBy { (date, _) ->
        runCatching { toIsoBookingDate(date) }.getOrDefault(date)
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(15.dp), verticalArrangement = Arrangement.spacedBy(11.dp)) {
        ScreenTitle("Calendar & Availability", "Live appointments and server-enforced time-slot capacity.")
        AuraCard("Capacity per time slot") {
            Text("Current capacity: $capacity appointments per slot", color = PrimaryText, fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(onClick = { onCapacity((capacity - 1).coerceAtLeast(1)) }) { Text("−") }
                Text("$capacity", fontSize = 20.sp, color = PrimaryText, fontWeight = FontWeight.Bold)
                OutlinedButton(onClick = { onCapacity((capacity + 1).coerceAtMost(50)) }) { Text("+") }
            }
        }
        AuraCard("Scheduled appointments", "Grouped by the live booking date") {
            if (byDate.isEmpty()) EmptyScreen("No bookings scheduled")
            byDate.forEach { (date, daily) ->
                Text("${date} · ${daily.size} booking(s)", color = PrimaryText, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                daily.sortedBy { it.slot }.forEach { booking ->
                    MenuRow("${booking.slot} · ${booking.customer}", booking.status, { open(booking) }, booking.staff)
                }
                Divider(color = BorderSubtle.copy(.55f))
            }
        }
        Text("The server checks capacity when a customer books or Admin approves a reschedule. Changes made here are saved to Supabase.", color = SecondaryText.copy(.7f), fontSize = 10.sp)
    }
}
@Composable private fun StaffAssignmentScreen(b: PreviewBooking, staff: List<PreviewStaff>, assign: (String) -> Unit, back: () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(11.dp)) {
        ScreenTitle("Staff Assignment", "Select an active staff member for ${b.id}.")
        AuraCard("Appointment") { Text("${b.customer} · ${b.date} · ${b.slot}", color = PrimaryText, fontWeight = FontWeight.Bold); Text("${b.location} · ${b.address}", fontSize = 11.sp); Text(b.lines.joinToString { it.service.name }, fontSize = 11.sp) }
        staff.forEach { member ->
            AuraCard(member.name, member.title) { Row(verticalAlignment = Alignment.CenterVertically) { StatusPill(if (member.active) member.leave else "Inactive"); Spacer(Modifier.weight(1f)); Text(if (b.staff == member.name) "Currently assigned" else "Available", color = AccentRose, fontSize = 10.sp) }; PrimaryAction("Assign ${member.name}", { assign(member.name) }, enabled = member.active && member.leave == "Available") }
        }
        SecondaryAction("Back", back)
    }
}
@Composable private fun PaymentVerificationScreen(bookings: List<PreviewBooking>, open: (PreviewBooking) -> Unit, verify: (PreviewBooking) -> Unit, reject: (PreviewBooking) -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        ScreenTitle("Payment Verification", "UTR is a customer claim. Verify the bank / UPI transaction before confirmation.")
        val pending = bookings.filter { it.status == "UTR Submitted – Awaiting Verification" }
        if (pending.isEmpty()) EmptyScreen("No UTR submissions awaiting review")
        pending.forEach { b -> AuraCard(b.id, "${b.customer} · ${b.date}") { StatusPill(b.status); Text("UTR: ${b.utr}", color = PrimaryText, fontWeight = FontWeight.Bold); PriceRow("Claimed advance", money(b.advance)); Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) { OutlinedButton(onClick = { open(b) }, modifier = Modifier.weight(1f)) { Text("Details", fontSize = 10.sp) }; Button(onClick = { verify(b) }, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = Champagne, contentColor = OnChampagne)) { Text("Verify", fontSize = 10.sp) } }; TextButton(onClick = { reject(b) }) { Text("Reject UTR / request correction", color = AccentRose) } } }
    }
}
@Composable private fun PaymentLedgerScreen(bookings: List<PreviewBooking>, payments: List<RemotePayment>, method: String, onMethod: (String) -> Unit, settle: (PreviewBooking, String) -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        ScreenTitle("Payment Ledger", "Separate booking value, advance, balance, refunds and collected cash.")
        AuraCard("Balance settlement method") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf("Cash", "UPI").forEach { FilterChip(selected = method == it, onClick = { onMethod(it) }, label = { Text(it) }) } }
            Text("The customer pays the remaining balance directly to Swathi. Admin records the received amount here.", color = SecondaryText.copy(.65f), fontSize = 10.sp)
        }
        val verified = bookings.filter { it.status.contains("Advance Verified") || it.status == "Assigned" || it.status in listOf("In Progress", "Completed – Awaiting Balance", "Completed – Balance Settled") }
        verified.forEach { b -> AuraCard(b.id, b.customer) {
            PriceRow("Booking value", money(b.total))
            PriceRow("Advance received", money(b.advance))
            PriceRow("Balance due", money(if (b.balanceSettled) 0 else b.balance))
            if (!b.balanceSettled && b.status == "Completed – Awaiting Balance") PrimaryAction("Record balance settlement", { settle(b, method) })
            else if (b.balanceSettled) { StatusPill("Balance Settled · ${b.balanceMethod}"); PriceRow("Balance received", money(b.balanceCollected), true) }
            else StatusPill("Awaiting service completion")
        } }
        AuraCard("Verified transaction history", "Advance, balance and refund entries recorded by Admin") {
            if (payments.isEmpty()) EmptyScreen("No payment transactions recorded yet")
            payments.take(100).forEach { payment ->
                val booking = bookings.firstOrNull { it.backendId == payment.bookingId }
                PriceRow(
                    "${payment.paymentType} · ${booking?.id ?: payment.bookingId.take(8)}",
                    money((payment.amountPaise / 100L).toInt())
                )
                Text("${payment.method} · ${payment.createdAt}", color = SecondaryText.copy(.6f), fontSize = 9.sp)
                if (payment.reference.isNotBlank()) Text("Reference: ${payment.reference}", color = SecondaryText, fontSize = 10.sp)
                Divider(color = BorderSubtle.copy(.4f))
            }
        }
        Text("Cash / UPI balance settlement is recorded by Admin. Staff cannot view or collect financial information.", color = AccentRose, fontSize = 10.sp)
    }
}
@Composable private fun ExpensesManagementScreen(
    expenses: SnapshotStateList<PreviewExpense>,
    save: (PreviewExpense) -> Unit,
    toggle: (String) -> Unit,
    delete: (String) -> Unit
) {
    var editingId by remember { mutableStateOf<String?>(null) }
    var title by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("Travel & Logistics") }
    var vendor by remember { mutableStateOf("") }
    var date by remember { mutableStateOf("15 Dec 2026") }
    var method by remember { mutableStateOf("UPI") }
    var recurring by remember { mutableStateOf(false) }
    var receiptUri by remember { mutableStateOf("") }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri -> receiptUri = uri?.toString().orEmpty() }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        ScreenTitle("Expenses & Profitability", "Record, edit and reconcile operating expenses.")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MetricCard("Paid expenses", money(expenses.filter { it.status == "Paid" }.sumOf { it.amount }), Modifier.weight(1f))
            MetricCard("Pending", money(expenses.filter { it.status == "Pending" }.sumOf { it.amount }), Modifier.weight(1f))
        }
        AuraCard(if (editingId == null) "Add expense" else "Edit expense · $editingId") {
            FormField(title, { title = it }, "Expense description")
            FormField(amount, { amount = it }, "Amount in ₹", numeric = true)
            FormField(date, { date = it }, "Expense date")
            FormField(vendor, { vendor = it }, "Vendor / payee")
            Text("Category", color = PrimaryText, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            listOf("Travel & Logistics", "Materials & Supplies", "Marketing & Ads", "Staff Payments", "Equipment", "Maintenance", "Utilities & Others", "Miscellaneous").chunked(2).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { row.forEach { item -> FilterChip(selected = category == item, onClick = { category = item }, label = { Text(item, fontSize = 9.sp) }) } }
            }
            Text("Payment method", color = PrimaryText, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { listOf("Cash", "UPI", "Bank transfer").forEach { item -> FilterChip(selected = method == item, onClick = { method = item }, label = { Text(item, fontSize = 10.sp) }) } }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = recurring, onCheckedChange = { recurring = it }, colors = CheckboxDefaults.colors(checkedColor = AccentRose))
                Text("Recurring expense", color = SecondaryText, fontSize = 11.sp)
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { picker.launch("image/*") }) { Text("Attach receipt", color = AccentRose, fontSize = 10.sp) }
            }
            if (receiptUri.isNotBlank()) StatusPill("Receipt selected")
            PrimaryAction(if (editingId == null) "Save expense" else "Update expense", {
                val parsed = amount.toIntOrNull()
                if (title.isBlank() || parsed == null || parsed <= 0) return@PrimaryAction
                save(PreviewExpense(editingId ?: "E${System.currentTimeMillis() % 1000000}", title.trim(), category, date, parsed, if (editingId == null) "Paid" else expenses.firstOrNull { it.id == editingId }?.status ?: "Paid", vendor.ifBlank { "Not specified" }, method, recurring, receiptUri))
                editingId = null; title = ""; amount = ""; vendor = ""; receiptUri = ""; recurring = false
            })
            if (editingId != null) SecondaryAction("Cancel editing", { editingId = null; title = ""; amount = ""; vendor = ""; receiptUri = ""; recurring = false })
        }
        AuraCard("Expense ledger", "Select Edit to update a record; payment status can be changed independently.") {
            expenses.forEach { item ->
                Column(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(item.title, color = PrimaryText, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                            Text("${item.category} · ${item.date} · ${item.vendor}", color = SecondaryText.copy(.62f), fontSize = 9.sp)
                            Text("${item.method}${if (item.recurring) " · Recurring" else ""}", color = SecondaryText.copy(.55f), fontSize = 9.sp)
                        }
                        Column(horizontalAlignment = Alignment.End) { Text(money(item.amount), color = PrimaryText, fontWeight = FontWeight.Bold); StatusPill(item.status) }
                    }
                    Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                        TextButton(onClick = { editingId = item.id; title = item.title; amount = item.amount.toString(); category = item.category; vendor = item.vendor; date = item.date; method = item.method; recurring = item.recurring; receiptUri = item.receiptUri }) { Text("Edit", color = AccentRose, fontSize = 10.sp) }
                        TextButton(onClick = { toggle(item.id) }) { Text(if (item.status == "Paid") "Mark pending" else "Mark paid", color = AccentRose, fontSize = 10.sp) }
                        TextButton(onClick = { delete(item.id); if (editingId == item.id) { editingId = null; title = ""; amount = ""; vendor = "" } }) { Text("Delete", color = AccentRose, fontSize = 10.sp) }
                    }
                    Divider(color = BorderSubtle.copy(.55f))
                }
            }
        }
    }
}
@Composable private fun CustomersScreen(bookings: List<PreviewBooking>, open: (String) -> Unit) {
    val customers = bookings.map { it.customer }.distinct()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(14.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
        ScreenTitle("Customer Directory", "CRM records and booking history.")
        customers.forEach { name -> val list = bookings.filter { it.customer == name }; MenuRow(name, "${list.size} booking(s) · ${list.firstOrNull()?.phone ?: ""}", { open(name) }, money(list.sumOf { it.total })) }
    }
}
@Composable private fun CustomerDetailScreen(name: String, bookings: List<PreviewBooking>, open: (PreviewBooking) -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(15.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        ScreenTitle(name, "Customer CRM profile")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { MetricCard("Bookings", bookings.size.toString(), Modifier.weight(1f)); MetricCard("Lifetime booking value", money(bookings.sumOf { it.total }), Modifier.weight(1f)) }
        AuraCard("Preferences & notes") { Text("Preferred contact: WhatsApp", color = SecondaryText, fontSize = 11.sp); Text("Customer tags and personal preferences are demo fields.", color = SecondaryText.copy(.6f), fontSize = 10.sp) }
        AuraCard("Booking history") { bookings.forEach { BookingCard(it) { open(it) } } }
    }
}
@Composable private fun ServiceAdminScreen(
    services: List<BoutiqueService>, newName: String, onName: (String) -> Unit,
    newPrice: String, onPrice: (String) -> Unit, add: () -> Unit,
    toggle: (Int) -> Unit,
    move: (Int, Int) -> Unit,
    saveChanges: (Int, String, Int) -> Unit,
    isLoading: Boolean, isSaving: Boolean, loadError: String, refresh: () -> Unit
) {
    var pendingDelete by remember { mutableStateOf<BoutiqueService?>(null) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        ScreenTitle("Services & Pricing", "Manage the customer catalogue, display names and service prices.")
        AuraCard("Add service") {
            FormField(newName, onName, "Service name")
            FormField(newPrice, onPrice, "Price in ₹", numeric = true)
            PrimaryAction(
                if (isSaving) "Saving service…" else "Add service",
                add,
                enabled = !isSaving && newName.isNotBlank() && (newPrice.toIntOrNull()?.let { it >= 0 } == true)
            )
        }
        if (loadError.isNotBlank()) {
            AuraCard("Service catalogue unavailable") {
                Text(loadError, color = SecondaryText, fontSize = 11.sp)
                PrimaryAction("Retry loading services", refresh)
            }
        }
        if (isLoading && services.isEmpty()) {
            AuraCard("Loading services") {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = AccentRose)
                    Text("Connecting to the live service catalogue…", color = SecondaryText, fontSize = 11.sp)
                }
            }
        } else if (services.isEmpty() && loadError.isBlank()) {
            AuraCard("No services added yet") {
                Text("Add the first service above. It will appear in the customer-facing Our Services section after saving.", color = SecondaryText, fontSize = 11.sp)
                PrimaryAction("Refresh catalogue", refresh)
            }
        }
        services.forEachIndexed { index, service ->
            var editName by remember(service.id, service.name) { mutableStateOf(service.name) }
            var editPrice by remember(service.id, service.price) { mutableStateOf(service.price.toString()) }
            AuraCard(service.name, service.category) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(money(service.price), color = PrimaryText, fontWeight = FontWeight.Bold)
                        StatusPill(if (service.active) "Published" else "Hidden")
                    }
                    IconButton(onClick = { move(service.id, -1) }, enabled = !isSaving && index > 0) {
                        Icon(Icons.Default.ArrowUpward, "Move service up", tint = if (index > 0) AccentRose else SecondaryText.copy(.3f))
                    }
                    IconButton(onClick = { move(service.id, 1) }, enabled = !isSaving && index < services.lastIndex) {
                        Icon(Icons.Default.ArrowDownward, "Move service down", tint = if (index < services.lastIndex) AccentRose else SecondaryText.copy(.3f))
                    }
                }
                FormField(editName, { editName = it }, "Service display name")
                FormField(editPrice, { editPrice = it }, "Service price in ₹", numeric = true)
                val parsedPrice = editPrice.toIntOrNull()
                val validServiceChanges = editName.isNotBlank() && parsedPrice != null && parsedPrice >= 0
                PrimaryAction(
                    if (isSaving) "Saving service…" else "Save service changes",
                    { parsedPrice?.let { saveChanges(service.id, editName.trim(), it) } },
                    enabled = validServiceChanges && !isSaving
                )
                Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    SecondaryAction(
                        if (service.active) "Hide from customers" else "Publish to customers",
                        onClick = {
                            if (service.active) pendingDelete = service else toggle(service.id)
                        },
                        modifier = Modifier.weight(1f),
                        enabled = !isSaving
                    )
                }
                Text(
                    "Hidden services disappear from customer selection. Existing bookings keep their saved service details.",
                    color = SecondaryText.copy(.58f), fontSize = 9.sp
                )
            }
            if (pendingDelete?.id == service.id) {
                AlertDialog(
                    onDismissRequest = { pendingDelete = null },
                    title = { Text("Hide ${service.name}?") },
                    text = {
                        Text("This service will be hidden from customers. Existing bookings and their prices will remain unchanged.")
                    },
                    confirmButton = {
                        TextButton(
                            onClick = {
                                toggle(service.id)
                                pendingDelete = null
                            },
                            enabled = !isSaving
                        ) { Text("Hide service", color = AccentRose) }
                    },
                    dismissButton = {
                        TextButton(onClick = { pendingDelete = null }) { Text("Cancel") }
                    }
                )
            }
        }
    }
}
@Composable private fun OffersAdminScreen(
    offers: List<PreviewOffer>, name: String, onName: (String) -> Unit,
    detail: String, onDetail: (String) -> Unit,
    discountType: String, onDiscountType: (String) -> Unit,
    discountValue: String, onDiscountValue: (String) -> Unit,
    minimumSarees: String, onMinimumSarees: (String) -> Unit,
    add: () -> Unit, toggle: (Int) -> Unit
) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        ScreenTitle("Offers & Campaigns", "Create configurable promotions and toggle customer visibility.")
        AuraCard("Create offer") {
            FormField(name, onName, "Offer title")
            FormField(detail, onDetail, "Offer details")
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { listOf("Percentage", "Flat amount").forEach { item -> FilterChip(selected = discountType == item, onClick = { onDiscountType(item) }, label = { Text(item, fontSize = 10.sp) }) } }
            FormField(discountValue, onDiscountValue, if (discountType == "Percentage") "Discount percentage" else "Discount amount in ₹", numeric = true)
            FormField(minimumSarees, onMinimumSarees, "Minimum sarees in booking", numeric = true)
            PrimaryAction("Create offer", add)
        }
        offers.forEachIndexed { i, o -> AuraCard(o.name, o.detail) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(if (o.discountPercent > 0) "${o.discountPercent}% discount" else if (o.flatDiscount > 0) "${money(o.flatDiscount)} flat discount" else "Promotion", color = PrimaryText, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    Text("Minimum ${o.minSarees} saree(s)", color = SecondaryText.copy(.6f), fontSize = 10.sp)
                }
                StatusPill(if (o.active) "Active" else "Paused")
            }
            TextButton(onClick = { toggle(i) }) { Text(if (o.active) "Pause offer" else "Activate offer", color = AccentRose) }
        } }
    }
}
@Composable private fun ContentAdminScreen(
    index: Int, setIndex: (Int) -> Unit, carouselTitles: SnapshotStateList<String>,
    promoHeadline: String, onPromoHeadline: (String) -> Unit,
    promoCaption: String, onPromoCaption: (String) -> Unit,
    gallery: SnapshotStateList<String>, testimonials: SnapshotStateList<ContentTestimonial>,
    faqs: SnapshotStateList<ContentFaq>, save: () -> Unit
) {
    var section by remember { mutableStateOf("Carousel") }
    var entryTitle by remember { mutableStateOf("") }
    var entryDetail by remember { mutableStateOf("") }
    var slideTitle by remember { mutableStateOf(carouselTitles.getOrElse(index) { "" }) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        ScreenTitle("Homepage Content", "Manage carousel, banners, gallery, testimonials and FAQs.")
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            listOf("Carousel", "Banners", "Gallery", "Testimonials", "FAQs").forEach { item -> FilterChip(selected = section == item, onClick = { section = item }, label = { Text(item, fontSize = 10.sp) }) }
        }
        when (section) {
            "Carousel" -> AuraCard("Homepage carousel", "Minimum 5 slides · automatic transition every 2 seconds") {
                carouselTitles.forEachIndexed { i, title -> MenuRow("Slide ${i + 1}", title, { setIndex(i); slideTitle = title }, if (index == i) "SELECTED" else null) }
                FormField(slideTitle, { slideTitle = it }, "Selected slide heading")
                PrimaryAction("Save selected carousel slide", { if (slideTitle.isNotBlank() && index in carouselTitles.indices) carouselTitles[index] = slideTitle.trim(); save() })
                Text("At least five slides are retained. The customer home carousel advances every two seconds and loops continuously.", color = SecondaryText.copy(.62f), fontSize = 10.sp)
            }
            "Banners" -> AuraCard("Promotional banner") {
                FormField(promoHeadline, onPromoHeadline, "Banner headline")
                FormField(promoCaption, onPromoCaption, "Banner caption", multiline = true)
                PrimaryAction("Publish banner to customer home", save)
                Text("Published headline and caption are loaded from the Supabase content backend.", color = SecondaryText.copy(.62f), fontSize = 10.sp)
            }
            "Gallery" -> AuraCard("Work gallery & before / after") {
                FormField(entryTitle, { entryTitle = it }, "Gallery item title")
                PrimaryAction("Add gallery item", { if (entryTitle.isNotBlank()) { gallery.add(entryTitle.trim()); entryTitle = ""; save() } })
                gallery.forEachIndexed { i, item -> MenuRow(item, "Customer-facing gallery collection", { gallery.removeAt(i); save() }, "REMOVE") }
                Text("The title list is shared with the customer gallery. Photos remain approved-board preview crops until original assets are uploaded.", color = AccentRose, fontSize = 10.sp)
            }
            "Testimonials" -> AuraCard("Customer testimonials") {
                FormField(entryTitle, { entryTitle = it }, "Customer name")
                FormField(entryDetail, { entryDetail = it }, "Review text", multiline = true)
                PrimaryAction("Add testimonial", { if (entryTitle.isNotBlank() && entryDetail.isNotBlank()) { testimonials.add(ContentTestimonial(entryTitle.trim(), entryDetail.trim())); entryTitle = ""; entryDetail = ""; save() } })
                testimonials.forEachIndexed { i, item -> MenuRow(item.quote, "${item.author} · customer home", { testimonials.removeAt(i); save() }, "REMOVE") }
            }
            "FAQs" -> AuraCard("Frequently asked questions") {
                FormField(entryTitle, { entryTitle = it }, "Question")
                FormField(entryDetail, { entryDetail = it }, "Answer", multiline = true)
                PrimaryAction("Add FAQ", { if (entryTitle.isNotBlank() && entryDetail.isNotBlank()) { faqs.add(ContentFaq(entryTitle.trim(), entryDetail.trim())); entryTitle = ""; entryDetail = ""; save() } })
                faqs.forEachIndexed { i, item -> MenuRow(item.question, item.answer, { faqs.removeAt(i); save() }, "REMOVE") }
            }
        }
        Text("Text content is saved to Supabase. Portfolio photos continue to load from the existing media backend.", color = SecondaryText.copy(.65f), fontSize = 10.sp)
    }
}
@Composable private fun StaffAdminScreen(staff: List<PreviewStaff>, newName: String, onName: (String) -> Unit, add: () -> Unit, toggle: (Int) -> Unit, toggleLeave: (Int) -> Unit, assignment: () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        ScreenTitle("Staff Management", "Create profiles, manage availability and assign appointments.")
        AuraCard("Add staff member") { FormField(newName, onName, "Staff name"); PrimaryAction("Create staff profile", add) }
        staff.forEachIndexed { i, s -> AuraCard(s.name, s.title) {
            Row(verticalAlignment = Alignment.CenterVertically) { StatusPill(if (s.active) "Active" else "Inactive"); Spacer(Modifier.weight(1f)); StatusPill(s.leave) }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(onClick = { toggle(i) }, modifier = Modifier.weight(1f)) { Text(if (s.active) "Deactivate" else "Activate", fontSize = 10.sp) }
                OutlinedButton(onClick = { toggleLeave(i) }, modifier = Modifier.weight(1f)) { Text(if (s.leave == "Available") "Mark on leave" else "Mark available", fontSize = 10.sp) }
            }
        } }
        PrimaryAction("Assign or reassign booking", assignment)
        Text("Team availability and booking assignment are managed here by the Owner Admin. No separate Staff login is enabled.", color = AccentRose, fontSize = 10.sp)
    }
}
@Composable private fun ReportsScreen(bookings: List<PreviewBooking>, revenue: Int, collected: Int, outstanding: Int, expenses: Int, profit: Int, export: () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        ScreenTitle("Reports & Exports", "Operational summaries from the current business records")
        listOf("Total booking value" to money(bookings.sumOf { it.total }), "Completed revenue" to money(revenue), "Advance collected" to money(collected), "Outstanding balance" to money(outstanding), "Operating expenses" to money(expenses), "Operating result" to money(profit)).forEach { (a, b) -> AuraCard(a) { Text(b, color = PrimaryText, fontWeight = FontWeight.Bold, fontSize = 20.sp) } }
        PrimaryAction("Export CSV (demo)", export)
    }
}
@Composable private fun SettingsScreen(upi: String, onUpi: (String) -> Unit, support: String, onSupport: (String) -> Unit, capacity: Int, onCapacity: (Int) -> Unit, travelCharge: Int, onTravelCharge: (Int) -> Unit, saveDetails: () -> Unit, policy: () -> Unit) {
    var travelInput by remember(travelCharge) { mutableStateOf(travelCharge.toString()) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        ScreenTitle("Business Settings", "Configurable business policies and operating preferences.")
        AuraCard("Payment settings") { FormField(upi, onUpi, "UPI ID / payment instructions"); Text("Do not use demo payment details for real transactions.", color = AccentRose, fontSize = 10.sp) }
        AuraCard("Support details") {
            FormField(support, onSupport, "Customer support number")
            PrimaryAction("Save payment & support details", saveDetails)
        }
        AuraCard("Availability") { Text("Default capacity per slot: $capacity", color = PrimaryText, fontWeight = FontWeight.Bold); Row { OutlinedButton(onClick = { onCapacity((capacity - 1).coerceAtLeast(1)) }) { Text("−") }; OutlinedButton(onClick = { onCapacity(capacity + 1) }) { Text("+") } } }
        AuraCard("Travel charges") {
            FormField(travelInput, { travelInput = it }, "Default home-service travel charge in ₹", numeric = true)
            PrimaryAction("Save travel charge", { travelInput.toIntOrNull()?.takeIf { it >= 0 }?.let(onTravelCharge) })
            Text("The server-side travel charge is applied automatically to home-service bookings.", color = SecondaryText.copy(.62f), fontSize = 10.sp)
        }
        MenuRow("Cancellation & refund policy", "Review current preview policy", policy)
        listOf("WhatsApp Business provider configuration", "Language: English / Tamil", "Branch management", "Backup and data export", "Privacy and terms").forEach { Text("•  $it · integration / configuration pending", color = SecondaryText, fontSize = 12.sp, modifier = Modifier.padding(vertical = 4.dp)) }
    }
}
@Composable private fun AuditScreen(events: List<String>) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(14.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
        ScreenTitle("Audit History", "Recent server-recorded business and booking events.")
        events.forEachIndexed { i, e -> AuraCard("${i + 1}. $e", "Recorded by Supabase") { Text("Server audit event", color = SecondaryText.copy(.55f), fontSize = 10.sp) } }
    }
}
@Composable private fun AdminMoreScreen(navigate: (Page) -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ScreenTitle("More", "Owner administration and business operations.")
        listOf("Customers / CRM" to Page.CUSTOMERS, "Services & Pricing" to Page.SERVICE_ADMIN, "Offers & Campaigns" to Page.OFFERS_ADMIN, "Homepage Content & Gallery" to Page.CONTENT_ADMIN, "Image & Media Management" to Page.MEDIA_MANAGEMENT, "Staff Management" to Page.STAFF_ADMIN, "Payment Verification" to Page.PAYMENTS, "Payment Ledger" to Page.PAYMENT_LEDGER, "Refund Management" to Page.REFUND_MANAGEMENT, "Expenses" to Page.EXPENSES, "Reports & Exports" to Page.REPORTS, "Business Intelligence" to Page.BI, "Audit History" to Page.AUDIT, "Settings" to Page.SETTINGS).forEach { (t, p) -> MenuRow(t, onClick = { navigate(p) }) }
    }
}


@Composable private fun BusinessIntelligenceScreen(
    active: String, onActive: (String) -> Unit, dateRange: String, onDateRange: (String) -> Unit,
    bookings: List<PreviewBooking>, revenue: Int, collected: Int, outstanding: Int, expenses: Int, profit: Int
) {
    val tabs = listOf("Overview", "Revenue", "Bookings", "Services", "Customers", "Marketing", "Staff", "Expenses", "Forecast", "Alerts")
    val demoRevenue = 648000
    val demoExpenses = 227500
    val demoProfit = 420500
    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
        ScreenTitle("Business Intelligence", "Performance insights · illustrative December 2026 data", "DEMO")
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) { listOf("This Month", "Last Month", "This Year").forEach { FilterChip(selected = dateRange == it, onClick = { onDateRange(it) }, label = { Text(it, fontSize = 9.sp) }) } }
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(bottom = 9.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) { tabs.forEach { t -> FilterChip(selected = active == t, onClick = { onActive(t) }, label = { Text(t, fontSize = 10.sp) }, colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Champagne, selectedLabelColor = OnChampagne)) } }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            when (active) {
                "Overview" -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) { MetricCard("Total Revenue", money(demoRevenue), Modifier.weight(1f), "+18.4%"); MetricCard("Total Expenses", money(demoExpenses), Modifier.weight(1f), "+12.5%") }
                    Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) { MetricCard("Net Operating Profit", money(demoProfit), Modifier.weight(1f), "64.9% margin"); MetricCard("Outstanding Balance", money(82000), Modifier.weight(1f)) }
                    Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) { MetricCard("Advance Received", money(129600), Modifier.weight(1f)); MetricCard("Balance Received", money(518400), Modifier.weight(1f)) }
                    Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) { MetricCard("Actual Cash Collected", money(572400), Modifier.weight(1f)); MetricCard("Refund Total", money(12000), Modifier.weight(1f)) }
                    AuraCard("Revenue & Profit Trends", "Total revenue and net operating profit · monthly") { LineTrendChart() }
                    AuraCard("Revenue Split", "Advance received 20% · Balance received 80%") { DonutSummary(listOf("Advance received" to "20%", "Balance received" to "80%")) }
                    AuraCard("Payment Collection") { ProgressLine("Actual cash collected", 88.3f); ProgressLine("Outstanding balance", 11.7f) }
                    Text("These BI board values are fixed illustrative reference figures and are separate from the demo booking ledger.", color = AccentRose, fontSize = 10.sp)
                }
                "Revenue" -> {
                    MetricCard("Total Revenue", money(demoRevenue), Modifier.fillMaxWidth(), "+18.4% vs previous period")
                    AuraCard("Revenue & Profit Trends", "Monthly trend") { LineTrendChart() }
                    AuraCard("Revenue Split") { DonutSummary(listOf("Advance received" to "20%", "Balance received" to "80%")) }
                    AuraCard("Collection Breakdown") { PriceRow("Advance received", money(129600)); PriceRow("Balance received", money(518400)); PriceRow("Refunds", "−${money(12000)}"); PriceRow("Net cash collected", money(572400), true) }
                }
                "Bookings" -> {
                    AuraCard("Booking Funnel", "Request → Approved → Confirmed → Completed") { BookingFunnel() }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { MetricCard("Approval Rate", "92.5%", Modifier.weight(1f), "+2.8%"); MetricCard("Completion Rate", "83.2%", Modifier.weight(1f), "+4.6%"); MetricCard("Cancellation", "5.6%", Modifier.weight(1f), "−1.9%") }
                    AuraCard("Bookings Trend", "Completed appointments by week") { ChartBars(listOf(42, 46, 44, 46), listOf("W1", "W2", "W3", "W4")) }
                    AuraCard("Operational records", "Current demo data in this device") { PriceRow("Bookings in demo ledger", bookings.size.toString()); PriceRow("Pending requests", bookings.count { it.status == "Request Submitted" }.toString()); PriceRow("UTR awaiting verification", bookings.count { it.status == "UTR Submitted – Awaiting Verification" }.toString()) }
                }
                "Services" -> {
                    var serviceMeasure by remember { mutableStateOf("By Bookings") }
                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) { listOf("By Bookings", "By Revenue", "By Margin").forEach { t -> FilterChip(selected = serviceMeasure == t, onClick = { serviceMeasure = t }, label = { Text(t, fontSize = 9.sp) }) } }
                    Text("Showing service performance ${serviceMeasure.lowercase()}.", color = SecondaryText.copy(.6f), fontSize = 10.sp)
                    listOf(Triple("Bridal Draping", "56 bookings · 32.6%", "₹2,24,000"), Triple("Madisar Draping", "28 bookings · 16.3%", "₹1,12,000"), Triple("Bridesmaid Draping", "38 bookings · 22.1%", "₹1,14,000"), Triple("Pre-pleated Saree Draping", "34 bookings · 19.8%", "₹1,70,000"), Triple("Pressed Pleats", "22 bookings · 12.8%", "₹1,10,000"), Triple("Fluffy Pleats", "18 bookings · 10.5%", "₹1,08,000")).forEachIndexed { i, row -> BiServiceRow(row.first, row.second, row.third, i) }
                }
                "Customers" -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { MetricCard("Total Customers", "612", Modifier.weight(1f)); MetricCard("New Customers", "148", Modifier.weight(1f)); MetricCard("Repeat", "464", Modifier.weight(1f)) }
                    AuraCard("Customer Intelligence", "Overview · Retention · Lifetime Value · Frequency") { ProgressLine("Repeat customer rate", 75.8f); ProgressLine("New customers", 24.2f); PriceRow("Average Lifetime Value", "₹9,820", true) }
                    AuraCard("Booking Frequency") { ChartBars(listOf(38, 28, 18, 10, 6), listOf("1x", "2x", "3x", "4x", "5+")) }
                    AuraCard("Retention summary") { PriceRow("Repeat customers", "464"); PriceRow("Average bookings per customer", "2.7"); PriceRow("Retention rate", "75.8%", true) }
                }
                "Marketing" -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) { MetricCard("Offer Bookings", "126", Modifier.weight(1f), "+28.6%"); MetricCard("Conversion Rate", "34.8%", Modifier.weight(1f), "+6.2%") }
                    AuraCard("Offer Performance", "Usage and conversion") { listOf("December Delight" to "48 · 42.9%", "Bridal Special" to "32 · 38.6%", "Festive Combo" to "28 · 31.5%", "Referral Reward" to "18 · 25.7%").forEach { PriceRow(it.first, it.second) } }
                    AuraCard("Booking Source") { DonutSummary(listOf("Instagram" to "41.9%", "WhatsApp" to "28.5%", "Referral" to "14.0%", "Direct / Others" to "15.6%")) }
                    AuraCard("Campaigns & Referrals") { PriceRow("Campaign-attributed bookings", "126"); PriceRow("Referral bookings", "26"); PriceRow("Offer conversion", "34.8%", true) }
                }
                "Staff" -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { MetricCard("Active Staff", "3", Modifier.weight(1f)); MetricCard("Appointments", "186", Modifier.weight(1f)); MetricCard("Completed Jobs", "178", Modifier.weight(1f)) }
                    AuraCard("Staff Performance", "Assigned · completed · utilization · rating") { listOf("Priya" to "72 · 70 · 97.2% · ★4.9", "Meena" to "62 · 58 · 93.5% · ★4.8", "Kavitha" to "52 · 50 · 96.2% · ★4.8").forEach { PriceRow(it.first, it.second) } }
                    AuraCard("Workload Distribution") { DonutSummary(listOf("Priya" to "38.7%", "Meena" to "33.3%", "Kavitha" to "28.0%")) }
                }
                "Expenses" -> {
                    MetricCard("Total Expenses", money(demoExpenses), Modifier.fillMaxWidth())
                    AuraCard("Expenses & Profitability", "Financial summary") { PriceRow("Total revenue", money(demoRevenue)); PriceRow("Discounts given", "−₹24,000"); PriceRow("Refund total", "−₹12,000"); PriceRow("Travel charges received", "+₹36,000"); PriceRow("Gross revenue", money(demoRevenue)); PriceRow("Total expenses", "−${money(demoExpenses)}"); PriceRow("Net Operating Profit", money(demoProfit), true); PriceRow("Profit Margin", "64.9%") }
                    AuraCard("Expense Breakdown") { DonutSummary(listOf("Travel & Logistics" to "28.6%", "Staff Payments" to "22.0%", "Materials" to "15.6%", "Marketing & Ads" to "13.1%", "Equipment" to "8.4%", "Utilities & Others" to "12.7%")) }
                }
                "Forecast" -> {
                    AuraCard("Forecast — Estimate", "Next 3 months · projected values") { ChartBars(listOf(70, 78, 88, 96), listOf("Dec", "Jan", "Feb", "Mar")) }
                    AuraCard("Key Forecast Insights") { PriceRow("Estimated revenue", "₹23,31,000"); PriceRow("Estimated bookings", "642"); PriceRow("Expected profit", "₹15,18,000"); PriceRow("Projected growth", "+28.6%", true) }
                    Text("Forecast figures are estimates for design preview, not financial commitments.", fontSize = 10.sp, color = AccentRose)
                }
                "Alerts" -> {
                    BIAlert("Low Conversion Rate", "Approval to confirmation dropped to 86.9% (−4.8%).", "Today")
                    BIAlert("Unusual Cancellations", "Cancellations are 5.6%, above the usual 4.0%.", "Today")
                    BIAlert("Declining Repeat Bookings", "Repeat customers decreased by 5.1% this month.", "Yesterday")
                    BIAlert("Capacity Pressure", "87% of slots are booked for next week. Consider adding slots.", "Yesterday")
                }
            }
            Spacer(Modifier.height(10.dp))
        }
        Text("DEMO DATA · BI board values are illustrative and are not live financial records.", color = AccentRose, fontSize = 9.sp, modifier = Modifier.padding(vertical = 5.dp))
    }
}
@Composable private fun ChartBars(values: List<Int>, labels: List<String>) {
    val max = (values.maxOrNull() ?: 1).toFloat()
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(Modifier.fillMaxWidth().height(128.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.Bottom) {
            values.forEachIndexed { i, v -> Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
                Text(v.toString(), fontSize = 9.sp, color = SecondaryText.copy(.55f))
                Box(Modifier.width(25.dp).fillMaxHeight((v / max).coerceIn(.08f, 1f)).clip(RoundedCornerShape(topStart = 5.dp, topEnd = 5.dp)).background(if (i == values.lastIndex) AccentRose else BorderSubtle))
                Spacer(Modifier.height(5.dp)); Text(labels.getOrElse(i) { "" }, fontSize = 9.sp, color = SecondaryText.copy(.65f))
            } }
        }
    }
}

@Composable private fun LineTrendChart() {
    val revenue = listOf(28f, 39f, 50f, 53f, 68f, 73f)
    val profit = listOf(12f, 19f, 28f, 34f, 42f, 48f)
    val labels = listOf("Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(verticalAlignment = Alignment.CenterVertically) { Box(Modifier.size(8.dp).clip(CircleShape).background(AccentRose)); Spacer(Modifier.width(5.dp)); Text("Total Revenue", fontSize = 9.sp, color = SecondaryText) }
            Row(verticalAlignment = Alignment.CenterVertically) { Box(Modifier.size(8.dp).clip(CircleShape).background(Champagne)); Spacer(Modifier.width(5.dp)); Text("Net Operating Profit", fontSize = 9.sp, color = SecondaryText) }
        }
        Canvas(Modifier.fillMaxWidth().height(142.dp).padding(horizontal = 4.dp, vertical = 5.dp)) {
            val left = 12f; val right = size.width - 10f; val top = 8f; val bottom = size.height - 9f
            repeat(4) { i ->
                val y = top + (bottom - top) * i / 3f
                drawLine(BorderSubtle.copy(alpha = .65f), Offset(left, y), Offset(right, y), strokeWidth = 1f)
            }
            fun pathFor(values: List<Float>): Path {
                val path = Path()
                values.forEachIndexed { i, value ->
                    val x = left + (right - left) * i / (values.size - 1)
                    val y = bottom - (bottom - top) * (value / 80f)
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                return path
            }
            drawPath(pathFor(revenue), AccentRose, style = Stroke(width = 3.2f, cap = StrokeCap.Round))
            drawPath(pathFor(profit), Color(0xFFB88945), style = Stroke(width = 3f, cap = StrokeCap.Round))
            listOf(revenue to AccentRose, profit to Color(0xFFB88945)).forEach { (series, color) -> series.forEachIndexed { i, value ->
                val x = left + (right - left) * i / (series.size - 1); val y = bottom - (bottom - top) * (value / 80f)
                drawCircle(Color.White, radius = 4.5f, center = Offset(x, y)); drawCircle(color, radius = 3.2f, center = Offset(x, y))
            } }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { labels.forEach { Text(it, fontSize = 9.sp, color = SecondaryText.copy(.62f)) } }
    }
}

@Composable private fun DonutSummary(rows: List<Pair<String, String>>) {
    val palette = listOf(AccentRose, Champagne, BorderSubtle, PrimaryText, Color(0xFFB77A91), Color(0xFF9D8069))
    val amounts = rows.map { it.second.filter { ch -> ch.isDigit() || ch == '.' }.toFloatOrNull() ?: 0f }
    val total = amounts.sum().takeIf { it > 0f } ?: rows.size.toFloat().coerceAtLeast(1f)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(116.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val ring = size.minDimension * .18f
                var start = -90f
                rows.forEachIndexed { i, _ ->
                    val amount = amounts.getOrNull(i)?.takeIf { it > 0f } ?: if (amounts.sum() == 0f) 1f else 0f
                    val sweep = 360f * amount / total
                    drawArc(palette[i % palette.size], start, sweep, false, topLeft = Offset(ring / 2, ring / 2), size = Size(size.width - ring, size.height - ring), style = Stroke(width = ring, cap = StrokeCap.Butt))
                    start += sweep
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) { Text(rows.firstOrNull()?.second ?: "", color = PrimaryText, fontWeight = FontWeight.Bold, fontSize = 14.sp); Text("Breakdown", color = SecondaryText.copy(.58f), fontSize = 8.sp) }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            rows.forEachIndexed { i, row -> Row(verticalAlignment = Alignment.CenterVertically) { Box(Modifier.size(8.dp).clip(CircleShape).background(palette[i % palette.size])); Spacer(Modifier.width(6.dp)); Text(row.first, Modifier.weight(1f), color = SecondaryText, fontSize = 9.sp, maxLines = 2, overflow = TextOverflow.Ellipsis); Text(row.second, color = PrimaryText, fontSize = 9.sp, fontWeight = FontWeight.Bold) } }
        }
    }
}

@Composable private fun BookingFunnel() {
    val funnel = listOf(Triple("Requests", 214, "100%"), Triple("Approved", 198, "92.5%"), Triple("Confirmed", 186, "86.9%"), Triple("Completed", 172, "80.4%"))
    val colors = listOf(Color(0xFF3B2638), Color(0xFF593047), Color(0xFF744057), Color(0xFF92546D))
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
        funnel.forEachIndexed { i, row ->
            Box(Modifier.fillMaxWidth((1f - i * .13f).coerceAtLeast(.5f)).height(30.dp).clip(RoundedCornerShape(5.dp)).background(colors[i]), contentAlignment = Alignment.Center) {
                Text("${row.first}   ${row.second}   ·   ${row.third}", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 10.sp)
            }
        }
        Text("Approval 92.5%     Completion 80.4%     Cancellation 5.6%", color = SecondaryText.copy(.65f), fontSize = 9.sp, textAlign = TextAlign.Center)
    }
}

@Composable private fun BiServiceRow(name: String, bookings: String, revenue: String, index: Int) {
    val artworkId = listOf("photo_hero", "photo_bridal", "photo_promo", "photo_saree_detail")[index % 4]
    AuraCard(name) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            PublishedMediaImage(collection = MediaCollection.EDITORIAL, assetId = artworkId, contentDescription = name, contentScale = androidx.compose.ui.layout.ContentScale.Crop, modifier = Modifier.size(48.dp).clip(RoundedCornerShape(9.dp)))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) { Text(bookings, color = SecondaryText.copy(.68f), fontSize = 10.sp); Text(revenue, color = PrimaryText, fontWeight = FontWeight.Bold, fontSize = 13.sp); ProgressLine("Performance index", (92f - index * 8).coerceAtLeast(35f)) }
        }
    }
}

@Composable private fun ProgressLine(label: String, value: Float) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) { Row { Text(label, Modifier.weight(1f), color = SecondaryText, fontSize = 10.sp); Text("${value.toInt()}%", color = PrimaryText, fontWeight = FontWeight.Bold, fontSize = 10.sp) }; LinearProgressIndicator(progress = { (value / 100f).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth().height(7.dp).clip(CircleShape), color = AccentRose, trackColor = BorderSubtle) }
}
@Composable private fun BIAlert(title: String, desc: String, date: String) {
    AuraCard(title, desc) { Row(verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Default.WarningAmber, null, tint = Warning); Spacer(Modifier.weight(1f)); Text(date, color = SecondaryText.copy(.5f), fontSize = 10.sp) } }
}
@Composable private fun EmptyScreen(message: String) {
    Box(Modifier.fillMaxWidth().padding(25.dp), contentAlignment = Alignment.Center) { Text(message, color = SecondaryText.copy(.6f), textAlign = TextAlign.Center, fontSize = 12.sp) }
}

@Composable private fun CancellationReviewScreen(refundAmount: String, onRefundAmount: (String) -> Unit, submit: () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        ScreenTitle("Cancellation Review", "Admin reviews the customer request and determines any refund under the configured policy.")
        AuraCard("Review checklist") { Text("• Confirm requested appointment and current status", color = SecondaryText, fontSize = 11.sp); Text("• Apply the approved policy version for this booking", color = SecondaryText, fontSize = 11.sp); Text("• Enter the refund amount authorised by the owner", color = SecondaryText, fontSize = 11.sp) }
        FormField(refundAmount, onRefundAmount, "Approved refund amount in ₹ (0 if none)", numeric = true)
        Text("No percentage is pre-filled because the final cancellation percentages have not been confirmed.", color = AccentRose, fontSize = 10.sp)
        PrimaryAction("Save cancellation decision", submit)
    }
}
@Composable private fun RefundManagementScreen(bookings: List<PreviewBooking>, processed: (PreviewBooking) -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        ScreenTitle("Refund Management", "Review and mark owner-authorised refunds as processed.")
        val pending = bookings.filter { it.status == "Refund Pending" }
        if (pending.isEmpty()) EmptyScreen("No refunds pending processing")
        pending.forEach { b -> AuraCard(b.id, b.customer) { StatusPill("Refund Pending"); PriceRow("Booking value", money(b.total)); PriceRow("Refund authorised", money(b.refund), true); PrimaryAction("Mark refund processed", { processed(b) }) } }
        val completed = bookings.filter { it.status == "Cancelled – Refund Processed" }
        if (completed.isNotEmpty()) AuraCard("Processed refunds") { completed.forEach { PriceRow(it.id, money(it.refund)) } }
    }
}
@Composable private fun AdminRescheduleReviewScreen(b: PreviewBooking, date: String, onDate: (String) -> Unit, slot: String, onSlot: (String) -> Unit, approve: () -> Unit, reject: () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(11.dp)) {
        ScreenTitle("Reschedule Review", b.id)
        AuraCard("Current appointment") { Text("${b.date} · ${b.slot}", color = PrimaryText, fontWeight = FontWeight.Bold); Text("${b.customer} · ${b.location}", fontSize = 11.sp) }
        AuraCard("Confirm new slot") {
            listOf("22 Dec 2026", "23 Dec 2026", "24 Dec 2026", "26 Dec 2026").forEach { FilterChip(selected = date == it, onClick = { onDate(it) }, label = { Text(it) }) }
            listOf("09:30 AM", "11:00 AM", "02:00 PM", "04:00 PM").forEach { FilterChip(selected = slot == it, onClick = { onSlot(it) }, label = { Text(it) }) }
        }
        PrimaryAction("Approve new appointment slot", approve)
        SecondaryAction("Reject reschedule request", reject)
    }
}
