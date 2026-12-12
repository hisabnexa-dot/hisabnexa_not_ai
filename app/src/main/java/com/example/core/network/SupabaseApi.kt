package com.example.core.network

import com.example.core.model.*
import okhttp3.RequestBody
import retrofit2.Response
import retrofit2.http.*

interface SupabaseAuthApi {
    @POST("auth/v1/signup")
    suspend fun signUp(@Body body: AuthSignUpRequest): Response<AuthResponseDto>

    @POST("auth/v1/token?grant_type=password")
    suspend fun signIn(@Body body: AuthSignInRequest): Response<AuthResponseDto>

    @POST("auth/v1/token?grant_type=password")
    suspend fun signInWithPhone(@Body body: AuthPhoneSignInRequest): Response<AuthResponseDto>

    @POST("auth/v1/token?grant_type=refresh_token")
    suspend fun refreshToken(@Body body: AuthRefreshRequest): Response<AuthResponseDto>

    @POST("auth/v1/logout")
    suspend fun logout(): Response<Unit>
}

interface SupabaseRestApi {
    // Profiles
    @GET("rest/v1/profiles")
    suspend fun getProfiles(
        @Query("id") idFilter: String? = null,
        @Query("select") select: String = "*"
    ): List<ProfileDto>

    @GET("rest/v1/profiles")
    suspend fun getAllProfiles(
        @Query("order") order: String = "created_at.desc"
    ): List<ProfileDto>

    @POST("rest/v1/profiles")
    @Headers("Prefer: resolution=merge-duplicates,return=representation")
    suspend fun upsertProfile(@Body profile: Map<String, @JvmSuppressWildcards Any?>): List<ProfileDto>

    @PATCH("rest/v1/profiles")
    suspend fun updateProfile(
        @Query("id") idFilter: String,
        @Body patch: Map<String, @JvmSuppressWildcards Any?>
    ): Response<Unit>

    // App Settings
    @GET("rest/v1/app_settings")
    suspend fun getAppSettings(@Query("id") idFilter: String = "eq.1"): List<AppSettingsDto>

    @PATCH("rest/v1/app_settings")
    suspend fun updateAppSettings(
        @Query("id") idFilter: String = "eq.1",
        @Body patch: Map<String, @JvmSuppressWildcards Any?>
    ): Response<Unit>

    // Businesses & Members
    @GET("rest/v1/businesses")
    suspend fun getBusinesses(
        @Query("order") order: String = "created_at.desc"
    ): List<BusinessDto>

    @PATCH("rest/v1/businesses")
    suspend fun updateBusiness(
        @Query("id") idFilter: String,
        @Body patch: Map<String, @JvmSuppressWildcards Any?>
    ): Response<Unit>

    @GET("rest/v1/business_members")
    suspend fun getBusinessMembers(
        @Query("business_id") businessFilter: String
    ): List<BusinessMemberDto>

    @GET("rest/v1/business_members")
    suspend fun getMyMemberships(
        @Query("user_id") userFilter: String
    ): List<BusinessMemberDto>

    @POST("rest/v1/business_members")
    @Headers("Prefer: return=representation")
    suspend fun addBusinessMember(@Body body: Map<String, @JvmSuppressWildcards Any?>): List<BusinessMemberDto>

    @PATCH("rest/v1/business_members")
    suspend fun updateBusinessMember(
        @Query("id") idFilter: String,
        @Body patch: Map<String, @JvmSuppressWildcards Any?>
    ): Response<Unit>

    @DELETE("rest/v1/business_members")
    suspend fun deleteBusinessMember(@Query("id") idFilter: String): Response<Unit>

    @GET("rest/v1/business_settings")
    suspend fun getBusinessSettings(@Query("business_id") businessFilter: String): List<BusinessSettingsDto>

    @PATCH("rest/v1/business_settings")
    suspend fun updateBusinessSettings(
        @Query("business_id") businessFilter: String,
        @Body patch: Map<String, @JvmSuppressWildcards Any?>
    ): Response<Unit>

    // Customers & Suppliers
    @GET("rest/v1/customers")
    suspend fun getCustomers(
        @Query("business_id") businessFilter: String,
        @Query("order") order: String = "name.asc"
    ): List<CustomerDto>

    @POST("rest/v1/customers")
    @Headers("Prefer: return=representation")
    suspend fun createCustomer(@Body body: Map<String, @JvmSuppressWildcards Any?>): List<CustomerDto>

    @PATCH("rest/v1/customers")
    suspend fun updateCustomer(
        @Query("id") idFilter: String,
        @Body patch: Map<String, @JvmSuppressWildcards Any?>
    ): Response<Unit>

    @DELETE("rest/v1/customers")
    suspend fun deleteCustomer(@Query("id") idFilter: String): Response<Unit>

    @GET("rest/v1/customer_ledgers")
    suspend fun getCustomerLedgers(
        @Query("business_id") businessFilter: String,
        @Query("customer_id") customerFilter: String,
        @Query("order") order: String = "created_at.desc"
    ): List<LedgerEntryDto>

    @GET("rest/v1/suppliers")
    suspend fun getSuppliers(
        @Query("business_id") businessFilter: String,
        @Query("order") order: String = "name.asc"
    ): List<SupplierDto>

    @POST("rest/v1/suppliers")
    @Headers("Prefer: return=representation")
    suspend fun createSupplier(@Body body: Map<String, @JvmSuppressWildcards Any?>): List<SupplierDto>

    @PATCH("rest/v1/suppliers")
    suspend fun updateSupplier(
        @Query("id") idFilter: String,
        @Body patch: Map<String, @JvmSuppressWildcards Any?>
    ): Response<Unit>

    @DELETE("rest/v1/suppliers")
    suspend fun deleteSupplier(@Query("id") idFilter: String): Response<Unit>

    @GET("rest/v1/supplier_ledgers")
    suspend fun getSupplierLedgers(
        @Query("business_id") businessFilter: String,
        @Query("supplier_id") supplierFilter: String,
        @Query("order") order: String = "created_at.desc"
    ): List<LedgerEntryDto>

    // Products & Stock
    @POST("rest/v1/products")
    @Headers("Prefer: return=representation")
    suspend fun createProduct(@Body body: Map<String, @JvmSuppressWildcards Any?>): List<ProductDto>

    @PATCH("rest/v1/products")
    suspend fun updateProduct(
        @Query("id") idFilter: String,
        @Body patch: Map<String, @JvmSuppressWildcards Any?>
    ): Response<Unit>

    @DELETE("rest/v1/products")
    suspend fun deleteProduct(@Query("id") idFilter: String): Response<Unit>

    @GET("rest/v1/stock_movements")
    suspend fun getStockMovements(
        @Query("business_id") businessFilter: String,
        @Query("order") order: String = "created_at.desc",
        @Query("limit") limit: Int = 100
    ): List<StockMovementDto>

    // Sales, Purchases, Invoices, Returns
    @GET("rest/v1/sales")
    suspend fun getSales(
        @Query("business_id") businessFilter: String,
        @Query("order") order: String = "created_at.desc"
    ): List<SaleDto>

    @GET("rest/v1/purchases")
    suspend fun getPurchases(
        @Query("business_id") businessFilter: String,
        @Query("order") order: String = "created_at.desc"
    ): List<PurchaseDto>

    @GET("rest/v1/invoices")
    suspend fun getInvoices(
        @Query("business_id") businessFilter: String,
        @Query("order") order: String = "issued_at.desc"
    ): List<InvoiceDto>

    @GET("rest/v1/sales_returns")
    suspend fun getSalesReturns(
        @Query("business_id") businessFilter: String,
        @Query("order") order: String = "created_at.desc"
    ): List<SaleReturnDto>

    // Expenses, Income, Payments
    @GET("rest/v1/expenses")
    suspend fun getExpenses(
        @Query("business_id") businessFilter: String,
        @Query("order") order: String = "expense_date.desc"
    ): List<ExpenseDto>

    @POST("rest/v1/expenses")
    @Headers("Prefer: return=representation")
    suspend fun createExpense(@Body body: Map<String, @JvmSuppressWildcards Any?>): List<ExpenseDto>

    @GET("rest/v1/income")
    suspend fun getIncome(
        @Query("business_id") businessFilter: String,
        @Query("order") order: String = "income_date.desc"
    ): List<IncomeDto>

    @POST("rest/v1/income")
    @Headers("Prefer: return=representation")
    suspend fun createIncome(@Body body: Map<String, @JvmSuppressWildcards Any?>): List<IncomeDto>

    @GET("rest/v1/payments")
    suspend fun getPayments(
        @Query("business_id") businessFilter: String,
        @Query("order") order: String = "created_at.desc"
    ): List<PaymentDto>

    // Notifications, Subscriptions & Audit Logs
    @GET("rest/v1/notifications")
    suspend fun getNotifications(
        @Query("order") order: String = "created_at.desc",
        @Query("limit") limit: Int = 50
    ): List<NotificationDto>

    @PATCH("rest/v1/notifications")
    suspend fun markNotificationRead(
        @Query("id") idFilter: String,
        @Body patch: Map<String, @JvmSuppressWildcards Any?> = mapOf("is_read" to true)
    ): Response<Unit>

    @GET("rest/v1/subscription_requests")
    suspend fun getSubscriptionRequests(
        @Query("order") order: String = "created_at.desc"
    ): List<SubscriptionRequestDto>

    @GET("rest/v1/subscriptions")
    suspend fun getSubscriptions(
        @Query("order") order: String = "created_at.desc"
    ): List<SubscriptionHistoryDto>

    @GET("rest/v1/admin_audit_logs")
    suspend fun getAuditLogs(
        @Query("order") order: String = "created_at.desc",
        @Query("limit") limit: Int = 100
    ): List<AdminAuditLogDto>

    // RPCs
    @POST("rest/v1/rpc/check_phone_available")
    suspend fun checkPhoneAvailable(@Body body: Map<String, @JvmSuppressWildcards Any?>): Boolean

    @POST("rest/v1/rpc/is_super_admin_initialized")
    suspend fun isSuperAdminInitialized(@Body body: Map<String, @JvmSuppressWildcards Any?> = emptyMap()): Boolean

    @POST("rest/v1/rpc/bootstrap_super_admin")
    suspend fun bootstrapSuperAdmin(@Body body: Map<String, @JvmSuppressWildcards Any?>): Map<String, Any?>

    @POST("rest/v1/rpc/register_business_with_owner")
    suspend fun registerBusiness(@Body body: Map<String, @JvmSuppressWildcards Any?>): Map<String, Any?>

    @POST("rest/v1/rpc/get_dashboard_summary")
    suspend fun getDashboardSummary(@Body body: Map<String, @JvmSuppressWildcards Any?>): DashboardSummaryDto

    @POST("rest/v1/rpc/get_products_secure")
    suspend fun getProductsSecure(@Body body: Map<String, @JvmSuppressWildcards Any?>): List<ProductDto>

    @POST("rest/v1/rpc/create_sale_atomic")
    suspend fun createSaleAtomic(@Body body: RequestBody): Map<String, Any?>

    @POST("rest/v1/rpc/create_purchase_atomic")
    suspend fun createPurchaseAtomic(@Body body: RequestBody): Map<String, Any?>

    @POST("rest/v1/rpc/adjust_stock_atomic")
    suspend fun adjustStockAtomic(@Body body: Map<String, @JvmSuppressWildcards Any?>): Map<String, Any?>

    @POST("rest/v1/rpc/process_sale_return_atomic")
    suspend fun processSaleReturnAtomic(@Body body: RequestBody): Map<String, Any?>

    @POST("rest/v1/rpc/record_payment_atomic")
    suspend fun recordPaymentAtomic(@Body body: RequestBody): Map<String, Any?>

    @POST("rest/v1/rpc/submit_subscription_payment")
    suspend fun submitSubscriptionPayment(@Body body: Map<String, @JvmSuppressWildcards Any?>): Map<String, Any?>

    @POST("rest/v1/rpc/admin_review_subscription")
    suspend fun adminReviewSubscription(@Body body: Map<String, @JvmSuppressWildcards Any?>): Map<String, Any?>

    @POST("rest/v1/rpc/add_salesman_member")
    suspend fun addSalesmanMember(@Body body: Map<String, @JvmSuppressWildcards Any?>): Map<String, Any?>

    @POST("rest/v1/rpc/remove_business_member")
    suspend fun removeBusinessMember(@Body body: Map<String, @JvmSuppressWildcards Any?>): Map<String, Any?>

    // Storage Upload
    @POST("storage/v1/object/{bucket}/{path}")
    suspend fun uploadObject(
        @Path("bucket") bucket: String,
        @Path("path", encoded = true) path: String,
        @Header("Content-Type") contentType: String,
        @Header("x-upsert") upsert: String = "true",
        @Body body: RequestBody
    ): Response<Map<String, Any?>>
}
