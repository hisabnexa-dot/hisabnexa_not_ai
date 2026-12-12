package com.example.data.repository

import android.content.Context
import android.net.Uri
import com.example.core.config.PreferencesManager
import com.example.core.config.SupabaseConfig
import com.example.core.model.*
import com.example.core.network.SupabaseClient
import com.example.core.util.PhoneUtils
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import retrofit2.HttpException
import java.util.UUID

class HisabNexaRepository(
    private val client: SupabaseClient,
    private val prefs: PreferencesManager
) {
    private val auth get() = client.authApi
    private val rest get() = client.restApi
    private val jsonMediaType = "application/json; charset=utf-8".toMediaTypeOrNull()

    private fun JSONObject.toJsonRequestBody(): okhttp3.RequestBody =
        toString().toRequestBody(jsonMediaType)

    private fun parseError(e: Throwable): String {
        if (!SupabaseConfig.isConfigured) {
            return "Supabase credentials missing. Add SUPABASE_URL and SUPABASE_ANON_KEY in AI Studio Secrets."
        }
        if (e is HttpException) {
            val raw = e.response()?.errorBody()?.string().orEmpty()
            return try {
                val obj = JSONObject(raw)
                val msg = obj.optString("message").ifBlank {
                    obj.optString("error_description").ifBlank {
                        obj.optString("msg").ifBlank { obj.optString("hint", "Request failed (${e.code()})") }
                    }
                }
                val details = obj.optString("details").takeIf { it.isNotBlank() && it != "null" }
                val code = obj.optString("code").takeIf { it.isNotBlank() && it != "null" }
                listOfNotNull(msg, details, code?.let { "[$it]" }).joinToString(" ")
            } catch (_: Exception) {
                raw.ifBlank { "Server error (${e.code()})" }
            }
        }
        return e.localizedMessage ?: "Network error"
    }

    suspend fun ensureValidSession(): Boolean = client.ensureValidAccessToken()

    fun isTransientSyncFailure(t: Throwable): Boolean {
        var cur: Throwable? = t
        while (cur != null) {
            if (cur is java.io.IOException) return true
            if (cur is HttpException && cur.code() in listOf(401, 408, 425, 429, 500, 502, 503, 504)) {
                return true
            }
            cur = cur.cause
        }
        val msg = t.message.orEmpty().lowercase()
        return msg.contains("unable to resolve host") ||
            msg.contains("failed to connect") ||
            msg.contains("timeout") ||
            msg.contains("timed out") ||
            msg.contains("network") ||
            msg.contains("connection") ||
            msg.contains("jwt") ||
            msg.contains("socket") ||
            msg.contains("ssl")
    }

    suspend fun signUpWithPhone(fullName: String, rawPhone: String, password: String): Result<AuthResponseDto> = runCatching {
        val trimmedName = fullName.trim()
        if (trimmedName.isBlank()) {
            throw IllegalStateException("Full name is required.")
        }
        val phone = PhoneUtils.normalize(rawPhone)
        if (!PhoneUtils.isValid(phone)) {
            throw IllegalStateException("Enter a valid phone number (e.g. 017XXXXXXXX).")
        }

        // Enforce unique phone number before signup
        val available = runCatching { rest.checkPhoneAvailable(mapOf("p_phone" to phone)) }.getOrDefault(true)
        if (!available) {
            throw IllegalStateException("An account with this phone number already exists.")
        }

        val authIdentifier = PhoneUtils.syntheticAuthIdentifier(phone)
        val resp = auth.signUp(
            AuthSignUpRequest(
                email = authIdentifier,
                password = password,
                data = mapOf("full_name" to trimmedName, "mobile_number" to phone)
            )
        )
        if (!resp.isSuccessful) {
            val errRaw = resp.errorBody()?.string().orEmpty()
            if (errRaw.contains("already registered", ignoreCase = true) || errRaw.contains("already exists", ignoreCase = true)) {
                throw IllegalStateException("An account with this phone number already exists.")
            }
            throw IllegalStateException(errRaw.ifBlank { "Registration failed" })
        }

        var body = resp.body() ?: throw IllegalStateException("Empty auth response")
        if (body.accessToken.isNullOrBlank()) {
            // Auto-confirm trigger enables immediate sign-in with zero OTP/verification
            val loginResp = auth.signIn(AuthSignInRequest(email = authIdentifier, password = password))
            if (loginResp.isSuccessful && loginResp.body()?.accessToken != null) {
                body = loginResp.body()!!
            }
        }

        val token = body.accessToken ?: throw IllegalStateException("Account created, but auto-login failed. Ensure supabase/schema.sql triggers are applied and Email Confirmations are off.")
        val uid = body.user?.id ?: throw IllegalStateException("No user ID returned")
        prefs.saveSession(token, body.refreshToken.orEmpty(), uid, phone)
        runCatching {
            rest.upsertProfile(
                mapOf(
                    "id" to uid,
                    "full_name" to trimmedName,
                    "mobile_number" to phone
                )
            )
        }
        body
    }.recoverCatching { throw IllegalStateException(parseError(it)) }

    suspend fun signInWithPhone(rawPhone: String, password: String): Result<AuthResponseDto> = runCatching {
        val phone = PhoneUtils.normalize(rawPhone)
        if (!PhoneUtils.isValid(phone)) {
            throw IllegalStateException("Enter a valid phone number.")
        }

        val syntheticId = PhoneUtils.syntheticAuthIdentifier(phone)
        var resp = auth.signIn(AuthSignInRequest(email = syntheticId, password = password))
        if (!resp.isSuccessful) {
            // Backwards compatibility for existing accounts whose phone was backfilled on auth.users.phone
            val phoneResp = runCatching { auth.signInWithPhone(AuthPhoneSignInRequest(phone = phone, password = password)) }.getOrNull()
            if (phoneResp != null && phoneResp.isSuccessful) {
                resp = phoneResp
            }
        }

        if (!resp.isSuccessful) {
            throw IllegalStateException("Invalid phone number or password.")
        }
        val body = resp.body() ?: throw IllegalStateException("Invalid login response")
        val token = body.accessToken ?: throw IllegalStateException("No session token returned")
        val uid = body.user?.id ?: throw IllegalStateException("No user ID returned")
        prefs.saveSession(token, body.refreshToken.orEmpty(), uid, phone)
        body
    }.recoverCatching { throw IllegalStateException(parseError(it)) }

    suspend fun logout() {
        runCatching { auth.logout() }
        prefs.clearSession()
    }

    suspend fun isSuperAdminInitialized(): Result<Boolean> = runCatching {
        rest.isSuperAdminInitialized()
    }.recoverCatching { throw IllegalStateException(parseError(it)) }

    suspend fun adminFirstTimeSetup(email: String, password: String): Result<AuthResponseDto> = runCatching {
        val trimmedEmail = email.trim().lowercase()
        if (!android.util.Patterns.EMAIL_ADDRESS.matcher(trimmedEmail).matches() ||
            trimmedEmail.endsWith("@phone.hisabnexa.local")
        ) {
            throw IllegalStateException("Enter a valid admin email address.")
        }
        if (password.length < 8) {
            throw IllegalStateException("Admin password must be at least 8 characters.")
        }

        val alreadyInitialized = rest.isSuperAdminInitialized()
        if (alreadyInitialized) {
            throw IllegalStateException("Super Admin is already set up. Please sign in with your admin email and password.")
        }

        val resp = auth.signUp(
            AuthSignUpRequest(
                email = trimmedEmail,
                password = password,
                data = mapOf("full_name" to "Super Admin", "admin_setup" to "true")
            )
        )
        if (!resp.isSuccessful) {
            val errRaw = resp.errorBody()?.string().orEmpty()
            val msg = runCatching { JSONObject(errRaw).optString("msg").ifBlank { JSONObject(errRaw).optString("message") } }.getOrNull()
            throw IllegalStateException(msg?.takeIf { it.isNotBlank() } ?: errRaw.ifBlank { "Admin setup failed" })
        }

        var body = resp.body() ?: throw IllegalStateException("Empty auth response")
        if (body.accessToken.isNullOrBlank()) {
            val loginResp = auth.signIn(AuthSignInRequest(email = trimmedEmail, password = password))
            if (loginResp.isSuccessful && loginResp.body()?.accessToken != null) {
                body = loginResp.body()!!
            }
        }

        val token = body.accessToken
            ?: throw IllegalStateException("Admin account created, but sign-in token was not returned. Ensure supabase/schema.sql is applied.")
        val uid = body.user?.id ?: throw IllegalStateException("No admin user ID returned")
        prefs.saveSession(token, body.refreshToken.orEmpty(), uid, "")

        val bootstrapResult = runCatching {
            rest.bootstrapSuperAdmin(mapOf("p_full_name" to "Super Admin", "p_mobile" to ""))
        }
        if (bootstrapResult.isFailure) {
            logout()
            throw bootstrapResult.exceptionOrNull()!!
        }

        val profile = rest.getProfiles(idFilter = "eq.$uid").firstOrNull()
        if (profile == null || profile.systemRole != "super_admin") {
            logout()
            throw IllegalStateException("Unauthorized: Admin account verification failed.")
        }
        body
    }.recoverCatching { throw IllegalStateException(parseError(it)) }

    suspend fun adminSignIn(email: String, password: String): Result<ProfileDto> = runCatching {
        val trimmedEmail = email.trim().lowercase()
        if (!android.util.Patterns.EMAIL_ADDRESS.matcher(trimmedEmail).matches()) {
            throw IllegalStateException("Enter a valid admin email address.")
        }
        if (password.isBlank()) {
            throw IllegalStateException("Enter your admin password.")
        }

        val resp = auth.signIn(AuthSignInRequest(email = trimmedEmail, password = password))
        if (!resp.isSuccessful) {
            throw IllegalStateException("Invalid admin email or password.")
        }
        val body = resp.body() ?: throw IllegalStateException("Invalid login response")
        val token = body.accessToken ?: throw IllegalStateException("No session token returned")
        val uid = body.user?.id ?: throw IllegalStateException("No user ID returned")
        prefs.saveSession(token, body.refreshToken.orEmpty(), uid, "")

        val profileResult = runCatching { rest.getProfiles(idFilter = "eq.$uid").firstOrNull() }
        if (profileResult.isFailure) {
            logout()
            throw profileResult.exceptionOrNull()!!
        }
        val profile = profileResult.getOrNull()
        if (profile == null || profile.systemRole != "super_admin" || profile.isSuspended) {
            logout()
            throw IllegalStateException("Access denied: authorized Super Admin account required.")
        }
        profile
    }.recoverCatching { throw IllegalStateException(parseError(it)) }

    suspend fun ensureProfileAndBusinessContext(): Result<Triple<ProfileDto, List<BusinessDto>, AppSettingsDto>> = runCatching {
        val session = prefs.current()
        val uid = session.userId
        val phone = session.phone
        if (session.accessToken.isBlank() || uid.isBlank()) {
            throw IllegalStateException("Session expired. Please sign in.")
        }
        var profiles = rest.getProfiles(idFilter = "eq.$uid")
        if (profiles.isEmpty()) {
            profiles = rest.upsertProfile(
                mapOf(
                    "id" to uid,
                    "full_name" to phone.ifBlank { "HisabNexa User" },
                    "mobile_number" to phone.ifBlank { null }
                )
            )
        }
        val profile = profiles.first()
        val businesses = rest.getBusinesses()
        val settings = rest.getAppSettings().firstOrNull() ?: AppSettingsDto()
        Triple(profile, businesses, settings)
    }.recoverCatching { throw IllegalStateException(parseError(it), it) }

    suspend fun registerBusiness(name: String, phone: String, address: String): Result<String> = runCatching {
        val res = rest.registerBusiness(mapOf("p_business_name" to name.trim(), "p_phone" to phone.trim(), "p_address" to address.trim()))
        val bizId = res["business_id"]?.toString().orEmpty()
        if (bizId.isNotBlank()) prefs.saveActiveBusiness(bizId)
        bizId
    }.recoverCatching { throw IllegalStateException(parseError(it), it) }

    suspend fun bootstrapSuperAdmin(fullName: String, mobile: String): Result<Unit> = runCatching {
        rest.bootstrapSuperAdmin(mapOf("p_full_name" to fullName.trim(), "p_mobile" to mobile.trim()))
        Unit
    }.recoverCatching { throw IllegalStateException(parseError(it), it) }

    suspend fun getMyMembership(businessId: String, userId: String): BusinessMemberDto? = runCatching {
        rest.getBusinessMembers("eq.$businessId").firstOrNull { it.userId == userId }
    }.getOrNull()

    suspend fun getDashboardSummary(businessId: String): Result<DashboardSummaryDto> = runCatching {
        rest.getDashboardSummary(mapOf("p_business_id" to businessId))
    }.recoverCatching { throw IllegalStateException(parseError(it), it) }

    suspend fun getCustomers(businessId: String): List<CustomerDto> =
        rest.getCustomers("eq.$businessId")

    suspend fun createCustomer(businessId: String, name: String, phone: String, address: String, openingDue: Double): Result<CustomerDto> = runCatching {
        rest.createCustomer(
            mapOf(
                "business_id" to businessId,
                "name" to name.trim(),
                "phone" to phone.trim(),
                "address" to address.trim(),
                "opening_balance" to openingDue,
                "current_due" to openingDue
            )
        ).first()
    }.recoverCatching { throw IllegalStateException(parseError(it), it) }

    suspend fun updateCustomer(id: String, name: String, phone: String, address: String): Result<Unit> = runCatching {
        rest.updateCustomer("eq.$id", mapOf("name" to name.trim(), "phone" to phone.trim(), "address" to address.trim()))
        Unit
    }.recoverCatching { throw IllegalStateException(parseError(it), it) }

    suspend fun deleteCustomer(id: String): Result<Unit> = runCatching {
        rest.deleteCustomer("eq.$id")
        Unit
    }.recoverCatching { throw IllegalStateException(parseError(it), it) }

    suspend fun addCustomerDueAmount(
        businessId: String,
        customerId: String,
        addedAmount: Double,
        note: String = ""
    ): Result<Unit> = runCatching {
        val current = rest.getCustomers("eq.$businessId").firstOrNull { it.id == customerId }
            ?: throw IllegalStateException("Customer not found")
        val updatedDue = (current.currentDue + addedAmount).coerceAtLeast(0.0)
        val patch = mutableMapOf<String, Any?>("current_due" to updatedDue)
        if (note.isNotBlank()) {
            patch["notes"] = if (current.notes.isBlank()) note.trim() else "${current.notes}\n${note.trim()}"
        }
        rest.updateCustomer("eq.$customerId", patch)
        Unit
    }.recoverCatching { throw IllegalStateException(parseError(it), it) }

    suspend fun getCustomerLedgers(businessId: String, customerId: String): List<LedgerEntryDto> =
        rest.getCustomerLedgers("eq.$businessId", "eq.$customerId")

    suspend fun getSuppliers(businessId: String): List<SupplierDto> =
        rest.getSuppliers("eq.$businessId")

    suspend fun createSupplier(businessId: String, name: String, phone: String, company: String, address: String, openingDue: Double): Result<SupplierDto> = runCatching {
        rest.createSupplier(
            mapOf(
                "business_id" to businessId,
                "name" to name.trim(),
                "phone" to phone.trim(),
                "company_name" to company.trim(),
                "address" to address.trim(),
                "opening_balance" to openingDue,
                "current_due" to openingDue
            )
        ).first()
    }.recoverCatching { throw IllegalStateException(parseError(it), it) }

    suspend fun updateSupplier(id: String, name: String, phone: String, company: String, address: String): Result<Unit> = runCatching {
        rest.updateSupplier("eq.$id", mapOf("name" to name.trim(), "phone" to phone.trim(), "company_name" to company.trim(), "address" to address.trim()))
        Unit
    }.recoverCatching { throw IllegalStateException(parseError(it), it) }

    suspend fun deleteSupplier(id: String): Result<Unit> = runCatching {
        rest.deleteSupplier("eq.$id")
        Unit
    }.recoverCatching { throw IllegalStateException(parseError(it), it) }

    suspend fun getSupplierLedgers(businessId: String, supplierId: String): List<LedgerEntryDto> =
        rest.getSupplierLedgers("eq.$businessId", "eq.$supplierId")

    suspend fun getProductsSecure(businessId: String): List<ProductDto> =
        rest.getProductsSecure(mapOf("p_business_id" to businessId))
            .filterNot { it.sku == SYSTEM_MANUAL_SALE_SKU || it.status.equals("inactive", ignoreCase = true) }

    suspend fun getProductsSecureRaw(businessId: String): List<ProductDto> =
        rest.getProductsSecure(mapOf("p_business_id" to businessId))

    suspend fun createProduct(
        businessId: String,
        name: String,
        category: String,
        sku: String,
        barcode: String,
        qrCode: String,
        purchasePrice: Double,
        sellingPrice: Double,
        stockQuantity: Double,
        unit: String,
        minStock: Double,
        imageUrl: String?,
        description: String
    ): Result<ProductDto> = runCatching {
        rest.createProduct(
            mapOf(
                "business_id" to businessId,
                "name" to name.trim(),
                "category_name" to category.ifBlank { "General" },
                "sku" to sku.ifBlank { "SKU-${System.currentTimeMillis().toString().takeLast(6)}" },
                "barcode" to barcode.ifBlank { System.currentTimeMillis().toString() },
                "qr_code" to qrCode.ifBlank { "HN-${UUID.randomUUID().toString().take(8).uppercase()}" },
                "purchase_price" to purchasePrice,
                "selling_price" to sellingPrice,
                "stock_quantity" to stockQuantity,
                "unit" to unit.ifBlank { "Pcs" },
                "min_stock" to minStock,
                "image_url" to imageUrl,
                "description" to description
            )
        ).first()
    }.recoverCatching { throw IllegalStateException(parseError(it), it) }

    suspend fun updateProduct(id: String, patch: Map<String, Any?>): Result<Unit> = runCatching {
        rest.updateProduct("eq.$id", patch)
        Unit
    }.recoverCatching { throw IllegalStateException(parseError(it), it) }

    suspend fun deleteProduct(id: String): Result<Unit> = runCatching {
        try {
            rest.deleteProduct("eq.$id")
        } catch (t: Throwable) {
            val msg = parseError(t).lowercase()
            if (msg.contains("foreign key") || msg.contains("23503") || msg.contains("restrict") || msg.contains("violates") || msg.contains("referenced")) {
                rest.updateProduct("eq.$id", mapOf("status" to "inactive", "stock_quantity" to 0.0))
            } else {
                throw t
            }
        }
        Unit
    }.recoverCatching { throw IllegalStateException(parseError(it), it) }

    suspend fun adjustStock(businessId: String, productId: String, movementType: String, delta: Double, note: String): Result<Unit> = runCatching {
        rest.adjustStockAtomic(
            mapOf(
                "p_business_id" to businessId,
                "p_product_id" to productId,
                "p_movement_type" to movementType,
                "p_quantity_delta" to delta,
                "p_note" to note
            )
        )
        Unit
    }.recoverCatching { throw IllegalStateException(parseError(it), it) }

    suspend fun getStockMovements(businessId: String): List<StockMovementDto> =
        rest.getStockMovements("eq.$businessId")

    suspend fun createSaleAtomic(
        businessId: String,
        customerId: String?,
        customerName: String,
        customerPhone: String,
        items: List<PosCartItem>,
        overallDiscount: Double,
        vatPercent: Double,
        paidAmount: Double,
        paymentMethod: String,
        notes: String,
        saleDateIso: String? = null
    ): Result<Map<String, Any?>> = runCatching {
        val itemsArray = JSONArray().apply {
            items.forEach { item ->
                put(
                    JSONObject().apply {
                        put("product_id", item.product.id)
                        put("custom_name", item.customName.trim())
                        put("quantity", item.quantity)
                        put("unit_price", item.unitPrice)
                        put("discount_amount", item.discountAmount)
                    }
                )
            }
        }

        fun buildArgs(includeSaleDate: Boolean): JSONObject = JSONObject().apply {
            put("p_business_id", businessId)
            put("p_customer_id", customerId?.takeIf { it.isNotBlank() } ?: JSONObject.NULL)
            put("p_customer_name", customerName)
            put("p_customer_phone", customerPhone)
            put("p_items", itemsArray)
            put("p_overall_discount", overallDiscount)
            put("p_vat_percent", vatPercent)
            put("p_paid_amount", paidAmount)
            put("p_payment_method", paymentMethod)
            put("p_notes", notes)
            if (includeSaleDate && !saleDateIso.isNullOrBlank()) {
                put("p_sale_date", saleDateIso)
            }
        }

        if (!saleDateIso.isNullOrBlank()) {
            try {
                rest.createSaleAtomic(buildArgs(includeSaleDate = true).toJsonRequestBody())
            } catch (e: Exception) {
                val parsed = parseError(e)
                if (parsed.contains("PGRST202", ignoreCase = true) ||
                    parsed.contains("Could not find the function", ignoreCase = true) ||
                    parsed.contains("function", ignoreCase = true)
                ) {
                    rest.createSaleAtomic(buildArgs(includeSaleDate = false).toJsonRequestBody())
                } else {
                    throw e
                }
            }
        } else {
            rest.createSaleAtomic(buildArgs(includeSaleDate = false).toJsonRequestBody())
        }
    }.recoverCatching { throw IllegalStateException(parseError(it), it) }

    suspend fun createPurchaseAtomic(
        businessId: String,
        supplierId: String?,
        supplierName: String,
        supplierPhone: String,
        items: List<PurchaseCartItem>,
        discountAmount: Double,
        paidAmount: Double,
        paymentMethod: String,
        notes: String
    ): Result<Map<String, Any?>> = runCatching {
        val itemsArray = JSONArray().apply {
            items.forEach { item ->
                put(
                    JSONObject().apply {
                        put("product_id", item.product.id)
                        put("quantity", item.quantity)
                        put("purchase_price", item.purchasePrice)
                    }
                )
            }
        }
        val body = JSONObject().apply {
            put("p_business_id", businessId)
            put("p_supplier_id", supplierId?.takeIf { it.isNotBlank() } ?: JSONObject.NULL)
            put("p_supplier_name", supplierName)
            put("p_supplier_phone", supplierPhone)
            put("p_items", itemsArray)
            put("p_discount_amount", discountAmount)
            put("p_paid_amount", paidAmount)
            put("p_payment_method", paymentMethod)
            put("p_notes", notes)
        }
        rest.createPurchaseAtomic(body.toJsonRequestBody())
    }.recoverCatching { throw IllegalStateException(parseError(it), it) }

    suspend fun processSaleReturn(businessId: String, saleId: String, productId: String, quantity: Double, refundAmount: Double, reason: String): Result<Unit> = runCatching {
        val body = JSONObject().apply {
            put("p_business_id", businessId)
            put("p_sale_id", saleId)
            put("p_product_id", productId)
            put("p_quantity", quantity)
            put("p_refund_amount", refundAmount)
            put("p_reason", reason)
        }
        rest.processSaleReturnAtomic(body.toJsonRequestBody())
        Unit
    }.recoverCatching { throw IllegalStateException(parseError(it), it) }

    suspend fun recordPayment(businessId: String, partyType: String, partyId: String, amount: Double, method: String, note: String): Result<Unit> = runCatching {
        val body = JSONObject().apply {
            put("p_business_id", businessId)
            put("p_party_type", partyType)
            put("p_party_id", partyId)
            put("p_amount", amount)
            put("p_payment_method", method)
            put("p_note", note)
        }
        rest.recordPaymentAtomic(body.toJsonRequestBody())
        Unit
    }.recoverCatching { throw IllegalStateException(parseError(it), it) }

    suspend fun getSales(businessId: String): List<SaleDto> = rest.getSales("eq.$businessId")
    suspend fun getPurchases(businessId: String): List<PurchaseDto> = rest.getPurchases("eq.$businessId")
    suspend fun getInvoices(businessId: String): List<InvoiceDto> = rest.getInvoices("eq.$businessId")
    suspend fun getSalesReturns(businessId: String): List<SaleReturnDto> = rest.getSalesReturns("eq.$businessId")
    suspend fun getExpenses(businessId: String): List<ExpenseDto> = rest.getExpenses("eq.$businessId")
    suspend fun getIncome(businessId: String): List<IncomeDto> = rest.getIncome("eq.$businessId")
    suspend fun getPayments(businessId: String): List<PaymentDto> = rest.getPayments("eq.$businessId")
    suspend fun getNotifications(): List<NotificationDto> = rest.getNotifications()

    suspend fun markNotificationRead(id: String) {
        runCatching { rest.markNotificationRead("eq.$id") }
    }

    suspend fun createExpense(businessId: String, category: String, amount: Double, date: String, method: String, desc: String): Result<ExpenseDto> = runCatching {
        rest.createExpense(
            mapOf(
                "business_id" to businessId,
                "category" to category,
                "amount" to amount,
                "expense_date" to date,
                "payment_method" to method,
                "description" to desc
            )
        ).first()
    }.recoverCatching { throw IllegalStateException(parseError(it), it) }

    suspend fun createIncome(businessId: String, category: String, amount: Double, date: String, method: String, desc: String): Result<IncomeDto> = runCatching {
        rest.createIncome(
            mapOf(
                "business_id" to businessId,
                "category" to category,
                "amount" to amount,
                "income_date" to date,
                "payment_method" to method,
                "description" to desc
            )
        ).first()
    }.recoverCatching { throw IllegalStateException(parseError(it), it) }

    suspend fun submitSubscriptionPayment(businessId: String, method: String, senderNumber: String, trxId: String, requestType: String = "new"): Result<Unit> = runCatching {
        rest.submitSubscriptionPayment(
            mapOf(
                "p_business_id" to businessId,
                "p_payment_method" to method,
                "p_sender_number" to senderNumber.trim(),
                "p_transaction_id" to trxId.trim(),
                "p_request_type" to requestType
            )
        )
        Unit
    }.recoverCatching { throw IllegalStateException(parseError(it), it) }

    suspend fun getSubscriptionRequests(): List<SubscriptionRequestDto> = rest.getSubscriptionRequests()
    suspend fun getSubscriptionHistory(): List<SubscriptionHistoryDto> = rest.getSubscriptions()
    suspend fun getAllProfiles(): List<ProfileDto> = rest.getAllProfiles()
    suspend fun getAllBusinesses(): List<BusinessDto> = rest.getBusinesses()
    suspend fun getAuditLogs(): List<AdminAuditLogDto> = rest.getAuditLogs()

    suspend fun adminReviewSubscription(requestId: String, action: String, reason: String = ""): Result<Unit> = runCatching {
        rest.adminReviewSubscription(mapOf("p_request_id" to requestId, "p_action" to action, "p_reason" to reason))
        Unit
    }.recoverCatching { throw IllegalStateException(parseError(it), it) }

    suspend fun adminUpdateAppSettings(patch: Map<String, Any?>): Result<Unit> = runCatching {
        rest.updateAppSettings(patch = patch)
        Unit
    }.recoverCatching { throw IllegalStateException(parseError(it), it) }

    suspend fun updateBusinessProfile(
        businessId: String,
        name: String,
        phone: String,
        address: String,
        logoUrl: String? = null
    ): Result<Unit> = runCatching {
        val patch = mutableMapOf<String, Any?>(
            "name" to name.trim(),
            "phone" to phone.trim(),
            "address" to address.trim()
        )
        if (!logoUrl.isNullOrBlank()) {
            patch["logo_url"] = logoUrl.trim()
        }
        rest.updateBusiness("eq.$businessId", patch)
        Unit
    }.recoverCatching { throw IllegalStateException(parseError(it), it) }

    suspend fun getBusinessMembers(businessId: String): List<BusinessMemberDto> =
        rest.getBusinessMembers("eq.$businessId")

    suspend fun updateMemberRoleAndPermissions(memberId: String, roleId: String, perms: Map<String, Boolean>): Result<Unit> = runCatching {
        rest.updateBusinessMember("eq.$memberId", mapOf("role_id" to roleId, "custom_permissions" to perms))
        Unit
    }.recoverCatching { throw IllegalStateException(parseError(it), it) }

    suspend fun createSalesmanAccount(
        businessId: String,
        fullName: String,
        rawPhone: String,
        password: String
    ): Result<Unit> = runCatching {
        val trimmedName = fullName.trim()
        if (trimmedName.isBlank()) throw IllegalStateException("Salesman name is required.")
        val phone = PhoneUtils.normalize(rawPhone)
        if (!PhoneUtils.isValid(phone)) throw IllegalStateException("Enter a valid phone number (01XXXXXXXXX).")
        if (password.length < 6) throw IllegalStateException("Password must be at least 6 characters.")

        val available = runCatching { rest.checkPhoneAvailable(mapOf("p_phone" to phone)) }.getOrDefault(true)
        if (!available) {
            throw IllegalStateException("An account with this phone number already exists.")
        }

        val syntheticId = PhoneUtils.syntheticAuthIdentifier(phone)
        val resp = client.anonAuthApi.signUp(
            AuthSignUpRequest(
                email = syntheticId,
                password = password,
                data = mapOf("full_name" to trimmedName, "mobile_number" to phone)
            )
        )
        if (!resp.isSuccessful) {
            val errRaw = resp.errorBody()?.string().orEmpty()
            if (errRaw.contains("already registered", ignoreCase = true) || errRaw.contains("already exists", ignoreCase = true)) {
                throw IllegalStateException("An account with this phone number already exists.")
            }
            throw IllegalStateException(errRaw.ifBlank { "Failed to register salesman account" })
        }
        val uid = resp.body()?.user?.id ?: throw IllegalStateException("Could not retrieve new salesman user ID.")

        try {
            rest.addSalesmanMember(
                mapOf(
                    "p_business_id" to businessId,
                    "p_user_id" to uid,
                    "p_full_name" to trimmedName,
                    "p_phone" to phone
                )
            )
        } catch (e: Exception) {
            val parsed = parseError(e)
            if (parsed.contains("PGRST202", ignoreCase = true) || parsed.contains("function", ignoreCase = true)) {
                rest.addBusinessMember(
                    mapOf(
                        "business_id" to businessId,
                        "user_id" to uid,
                        "role_id" to "sales_staff",
                        "custom_permissions" to mapOf(
                            "edit_sale_price" to true,
                            "view_purchase_price" to false,
                            "view_profit" to false,
                            "manage_purchases" to false,
                            "view_financial_reports" to false
                        ),
                        "is_active" to true
                    )
                )
            } else {
                throw e
            }
        }
        Unit
    }.recoverCatching { throw IllegalStateException(parseError(it), it) }

    suspend fun removeSalesmanMember(businessId: String, memberId: String): Result<Unit> = runCatching {
        try {
            rest.removeBusinessMember(mapOf("p_business_id" to businessId, "p_member_id" to memberId))
        } catch (e: Exception) {
            val parsed = parseError(e)
            if (parsed.contains("PGRST202", ignoreCase = true) || parsed.contains("function", ignoreCase = true)) {
                rest.deleteBusinessMember("eq.$memberId")
            } else {
                throw e
            }
        }
        Unit
    }.recoverCatching { throw IllegalStateException(parseError(it), it) }

    suspend fun uploadImageToStorage(context: Context, bucket: String, uri: Uri): Result<String> = runCatching {
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: throw IllegalStateException("Cannot read image file")
        val mime = context.contentResolver.getType(uri) ?: "image/jpeg"
        val ext = if (mime.contains("png")) "png" else "jpg"
        val path = "${prefs.current().userId}/${UUID.randomUUID()}.$ext"
        val body = bytes.toRequestBody(mime.toMediaTypeOrNull())
        val resp = rest.uploadObject(bucket, path, mime, "true", body)
        if (!resp.isSuccessful) throw IllegalStateException("Upload failed (${resp.code()})")
        client.publicStorageUrl(bucket, path)
    }.recoverCatching { throw IllegalStateException(parseError(it), it) }

    suspend fun uploadFileToStorage(bucket: String, filePath: String): Result<String> = runCatching {
        val file = java.io.File(filePath)
        if (!file.exists()) throw IllegalStateException("Local cached file not found")
        val bytes = file.readBytes()
        val mime = if (file.extension.equals("png", ignoreCase = true)) "image/png" else "image/jpeg"
        val ext = if (mime == "image/png") "png" else "jpg"
        val path = "${prefs.current().userId}/${UUID.randomUUID()}.$ext"
        val body = bytes.toRequestBody(mime.toMediaTypeOrNull())
        val resp = rest.uploadObject(bucket, path, mime, "true", body)
        if (!resp.isSuccessful) throw IllegalStateException("Upload failed (${resp.code()})")
        client.publicStorageUrl(bucket, path)
    }.recoverCatching { throw IllegalStateException(parseError(it), it) }

    companion object {
        const val SYSTEM_MANUAL_SALE_SKU = "HN-MANUAL-SALE"
    }
}
