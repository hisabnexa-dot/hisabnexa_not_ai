package com.example.core.model

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class AuthSignUpRequest(
    val email: String,
    val password: String,
    val data: Map<String, String> = emptyMap()
)

@JsonClass(generateAdapter = true)
data class AuthSignInRequest(
    val email: String,
    val password: String
)

@JsonClass(generateAdapter = true)
data class AuthPhoneSignInRequest(
    val phone: String,
    val password: String
)

@JsonClass(generateAdapter = true)
data class AuthRefreshRequest(
    @Json(name = "refresh_token") val refreshToken: String
)

@JsonClass(generateAdapter = true)
data class AuthUserDto(
    val id: String = "",
    val phone: String? = null,
    val email: String? = null
)

@JsonClass(generateAdapter = true)
data class AuthResponseDto(
    @Json(name = "access_token") val accessToken: String? = null,
    @Json(name = "refresh_token") val refreshToken: String? = null,
    val user: AuthUserDto? = null,
    @Json(name = "error_description") val errorDescription: String? = null,
    val msg: String? = null
)

@JsonClass(generateAdapter = true)
data class ProfileDto(
    val id: String = "",
    @Json(name = "full_name") val fullName: String = "",
    val email: String? = null,
    @Json(name = "mobile_number") val mobileNumber: String? = null,
    @Json(name = "avatar_url") val avatarUrl: String? = null,
    @Json(name = "system_role") val systemRole: String = "business_owner",
    @Json(name = "is_suspended") val isSuspended: Boolean = false,
    @Json(name = "preferred_language") val preferredLanguage: String = "bn",
    @Json(name = "theme_mode") val themeMode: String = "light",
    @Json(name = "accent_color") val accentColor: String = "deep_blue",
    @Json(name = "created_at") val createdAt: String? = null
)

@JsonClass(generateAdapter = true)
data class BusinessDto(
    val id: String = "",
    @Json(name = "owner_id") val ownerId: String = "",
    val name: String = "",
    val phone: String = "",
    val address: String = "",
    @Json(name = "logo_url") val logoUrl: String? = null,
    @Json(name = "subscription_status") val subscriptionStatus: String = "pending",
    @Json(name = "subscription_start_at") val subscriptionStartAt: String? = null,
    @Json(name = "subscription_expires_at") val subscriptionExpiresAt: String? = null,
    @Json(name = "created_at") val createdAt: String? = null
)

@JsonClass(generateAdapter = true)
data class BusinessMemberDto(
    val id: String = "",
    @Json(name = "business_id") val businessId: String = "",
    @Json(name = "user_id") val userId: String = "",
    @Json(name = "role_id") val roleId: String = "sales_staff",
    @Json(name = "staff_name") val staffName: String = "",
    @Json(name = "staff_phone") val staffPhone: String = "",
    @Json(name = "custom_permissions") val customPermissions: Map<String, Boolean> = emptyMap(),
    @Json(name = "is_active") val isActive: Boolean = true
)

@JsonClass(generateAdapter = true)
data class BusinessSettingsDto(
    @Json(name = "business_id") val businessId: String = "",
    @Json(name = "default_vat_percent") val defaultVatPercent: Double = 0.0,
    @Json(name = "invoice_prefix") val invoicePrefix: String = "INV",
    @Json(name = "purchase_prefix") val purchasePrefix: String = "PUR",
    @Json(name = "invoice_footer_note") val invoiceFooterNote: String = "Thank you for doing business with us!",
    @Json(name = "allow_negative_stock") val allowNegativeStock: Boolean = false,
    @Json(name = "thermal_paper_width_mm") val thermalPaperWidthMm: Int = 80
)

@JsonClass(generateAdapter = true)
data class AppSettingsDto(
    val id: Int = 1,
    @Json(name = "app_name") val appName: String = "HisabNexa",
    @Json(name = "app_tagline") val appTagline: String = "Smart Business Manager",
    @Json(name = "app_logo_url") val appLogoUrl: String? = null,
    @Json(name = "app_theme") val appTheme: String = "deep_blue",
    @Json(name = "subscription_price") val subscriptionPrice: Double = 1000.0,
    @Json(name = "subscription_duration_months") val subscriptionDurationMonths: Int = 12,
    @Json(name = "bkash_number") val bkashNumber: String = "",
    @Json(name = "nagad_number") val nagadNumber: String = "",
    @Json(name = "rocket_number") val rocketNumber: String = "",
    @Json(name = "payment_instructions") val paymentInstructions: String = "",
    @Json(name = "notifications_enabled") val notificationsEnabled: Boolean = true
)

@JsonClass(generateAdapter = true)
data class DashboardSummaryDto(
    @Json(name = "total_sales") val totalSales: Double = 0.0,
    @Json(name = "total_received") val totalReceived: Double = 0.0,
    @Json(name = "total_purchases") val totalPurchases: Double = 0.0,
    @Json(name = "total_expenses") val totalExpenses: Double = 0.0,
    @Json(name = "total_income") val totalIncome: Double = 0.0,
    @Json(name = "total_profit") val totalProfit: Double? = null,
    @Json(name = "can_view_profit") val canViewProfit: Boolean = false,
    @Json(name = "total_customer_due") val totalCustomerDue: Double = 0.0,
    @Json(name = "total_supplier_due") val totalSupplierDue: Double = 0.0,
    @Json(name = "total_customers") val totalCustomers: Int = 0,
    @Json(name = "total_suppliers") val totalSuppliers: Int = 0,
    @Json(name = "total_products") val totalProducts: Int = 0,
    @Json(name = "low_stock_products") val lowStockProducts: Int = 0
)

@JsonClass(generateAdapter = true)
data class CustomerDto(
    val id: String = "",
    @Json(name = "business_id") val businessId: String = "",
    val name: String = "",
    val phone: String = "",
    val email: String = "",
    val address: String = "",
    @Json(name = "opening_balance") val openingBalance: Double = 0.0,
    @Json(name = "current_due") val currentDue: Double = 0.0,
    val notes: String = "",
    @Json(name = "created_at") val createdAt: String? = null
)

@JsonClass(generateAdapter = true)
data class SupplierDto(
    val id: String = "",
    @Json(name = "business_id") val businessId: String = "",
    val name: String = "",
    val phone: String = "",
    val email: String = "",
    val address: String = "",
    @Json(name = "company_name") val companyName: String = "",
    @Json(name = "opening_balance") val openingBalance: Double = 0.0,
    @Json(name = "current_due") val currentDue: Double = 0.0,
    val notes: String = "",
    @Json(name = "created_at") val createdAt: String? = null
)

@JsonClass(generateAdapter = true)
data class LedgerEntryDto(
    val id: String = "",
    @Json(name = "business_id") val businessId: String = "",
    @Json(name = "customer_id") val customerId: String? = null,
    @Json(name = "supplier_id") val supplierId: String? = null,
    @Json(name = "entry_type") val entryType: String = "",
    @Json(name = "reference_no") val referenceNo: String? = null,
    @Json(name = "debit_amount") val debitAmount: Double = 0.0,
    @Json(name = "credit_amount") val creditAmount: Double = 0.0,
    @Json(name = "balance_after") val balanceAfter: Double = 0.0,
    val note: String = "",
    @Json(name = "created_at") val createdAt: String? = null
)

@JsonClass(generateAdapter = true)
data class ProductDto(
    val id: String = "",
    @Json(name = "business_id") val businessId: String = "",
    @Json(name = "category_name") val categoryName: String = "General",
    val name: String = "",
    val description: String = "",
    @Json(name = "image_url") val imageUrl: String? = null,
    val sku: String = "",
    val barcode: String = "",
    @Json(name = "qr_code") val qrCode: String = "",
    @Json(name = "purchase_price") val purchasePrice: Double? = null,
    @Json(name = "selling_price") val sellingPrice: Double = 0.0,
    @Json(name = "stock_quantity") val stockQuantity: Double = 0.0,
    val unit: String = "Pcs",
    @Json(name = "min_stock") val minStock: Double = 5.0,
    val status: String = "active",
    @Json(name = "can_view_purchase_price") val canViewPurchasePrice: Boolean = false,
    @Json(name = "created_at") val createdAt: String? = null
)

@JsonClass(generateAdapter = true)
data class StockMovementDto(
    val id: String = "",
    @Json(name = "business_id") val businessId: String = "",
    @Json(name = "product_id") val productId: String = "",
    @Json(name = "movement_type") val movementType: String = "",
    @Json(name = "quantity_delta") val quantityDelta: Double = 0.0,
    @Json(name = "stock_after") val stockAfter: Double = 0.0,
    val note: String = "",
    @Json(name = "created_at") val createdAt: String? = null
)

@JsonClass(generateAdapter = true)
data class SaleDto(
    val id: String = "",
    @Json(name = "business_id") val businessId: String = "",
    @Json(name = "customer_id") val customerId: String? = null,
    @Json(name = "customer_name") val customerName: String = "",
    @Json(name = "customer_phone") val customerPhone: String = "",
    @Json(name = "invoice_number") val invoiceNumber: String = "",
    val subtotal: Double = 0.0,
    @Json(name = "overall_discount") val overallDiscount: Double = 0.0,
    @Json(name = "vat_amount") val vatAmount: Double = 0.0,
    @Json(name = "grand_total") val grandTotal: Double = 0.0,
    @Json(name = "paid_amount") val paidAmount: Double = 0.0,
    @Json(name = "due_amount") val dueAmount: Double = 0.0,
    @Json(name = "cost_of_goods_sold") val costOfGoodsSold: Double? = null,
    @Json(name = "total_profit") val totalProfit: Double? = null,
    @Json(name = "payment_method") val paymentMethod: String = "cash",
    val status: String = "completed",
    @Json(name = "created_at") val createdAt: String? = null
)

@JsonClass(generateAdapter = true)
data class PurchaseDto(
    val id: String = "",
    @Json(name = "business_id") val businessId: String = "",
    @Json(name = "supplier_id") val supplierId: String? = null,
    @Json(name = "supplier_name") val supplierName: String = "",
    @Json(name = "supplier_phone") val supplierPhone: String = "",
    @Json(name = "purchase_number") val purchaseNumber: String = "",
    val subtotal: Double = 0.0,
    @Json(name = "discount_amount") val discountAmount: Double = 0.0,
    @Json(name = "grand_total") val grandTotal: Double = 0.0,
    @Json(name = "paid_amount") val paidAmount: Double = 0.0,
    @Json(name = "due_amount") val dueAmount: Double = 0.0,
    @Json(name = "payment_method") val paymentMethod: String = "cash",
    val status: String = "completed",
    @Json(name = "created_at") val createdAt: String? = null
)

@JsonClass(generateAdapter = true)
data class InvoiceLineItemDto(
    @Json(name = "product_name") val productName: String = "",
    val quantity: Double = 0.0,
    val unit: String = "Pcs",
    @Json(name = "unit_price") val unitPrice: Double = 0.0,
    val discount: Double = 0.0,
    @Json(name = "line_total") val lineTotal: Double = 0.0
)

@JsonClass(generateAdapter = true)
data class InvoiceDto(
    val id: String = "",
    @Json(name = "business_id") val businessId: String = "",
    @Json(name = "sale_id") val saleId: String = "",
    @Json(name = "invoice_number") val invoiceNumber: String = "",
    @Json(name = "business_name") val businessName: String = "",
    @Json(name = "business_address") val businessAddress: String = "",
    @Json(name = "business_phone") val businessPhone: String = "",
    @Json(name = "business_logo_url") val businessLogoUrl: String? = null,
    @Json(name = "customer_name") val customerName: String = "",
    @Json(name = "customer_phone") val customerPhone: String = "",
    @Json(name = "items_snapshot") val itemsSnapshot: List<InvoiceLineItemDto> = emptyList(),
    val subtotal: Double = 0.0,
    @Json(name = "discount_total") val discountTotal: Double = 0.0,
    @Json(name = "vat_amount") val vatAmount: Double = 0.0,
    @Json(name = "grand_total") val grandTotal: Double = 0.0,
    @Json(name = "paid_amount") val paidAmount: Double = 0.0,
    @Json(name = "due_amount") val dueAmount: Double = 0.0,
    @Json(name = "payment_method") val paymentMethod: String = "cash",
    @Json(name = "issued_at") val issuedAt: String? = null
)

@JsonClass(generateAdapter = true)
data class ExpenseDto(
    val id: String = "",
    @Json(name = "business_id") val businessId: String = "",
    val category: String = "",
    val amount: Double = 0.0,
    @Json(name = "expense_date") val expenseDate: String = "",
    @Json(name = "payment_method") val paymentMethod: String = "cash",
    val description: String = "",
    @Json(name = "created_at") val createdAt: String? = null
)

@JsonClass(generateAdapter = true)
data class IncomeDto(
    val id: String = "",
    @Json(name = "business_id") val businessId: String = "",
    val category: String = "",
    val amount: Double = 0.0,
    @Json(name = "income_date") val incomeDate: String = "",
    @Json(name = "payment_method") val paymentMethod: String = "cash",
    val description: String = "",
    @Json(name = "created_at") val createdAt: String? = null
)

@JsonClass(generateAdapter = true)
data class PaymentDto(
    val id: String = "",
    @Json(name = "business_id") val businessId: String = "",
    @Json(name = "party_type") val partyType: String = "customer",
    @Json(name = "customer_id") val customerId: String? = null,
    @Json(name = "supplier_id") val supplierId: String? = null,
    @Json(name = "party_name") val partyName: String = "",
    val direction: String = "in",
    val amount: Double = 0.0,
    @Json(name = "payment_method") val paymentMethod: String = "cash",
    @Json(name = "receipt_number") val receiptNumber: String = "",
    @Json(name = "reference_note") val referenceNote: String = "",
    @Json(name = "created_at") val createdAt: String? = null
)

@JsonClass(generateAdapter = true)
data class SaleReturnDto(
    val id: String = "",
    @Json(name = "sale_id") val saleId: String = "",
    @Json(name = "product_id") val productId: String = "",
    @Json(name = "return_number") val returnNumber: String = "",
    val quantity: Double = 0.0,
    @Json(name = "refund_amount") val refundAmount: Double = 0.0,
    val reason: String = "",
    @Json(name = "created_at") val createdAt: String? = null
)

@JsonClass(generateAdapter = true)
data class NotificationDto(
    val id: String = "",
    @Json(name = "business_id") val businessId: String? = null,
    @Json(name = "user_id") val userId: String? = null,
    val type: String = "",
    val title: String = "",
    val message: String = "",
    @Json(name = "is_read") val isRead: Boolean = false,
    @Json(name = "created_at") val createdAt: String? = null
)

@JsonClass(generateAdapter = true)
data class SubscriptionRequestDto(
    val id: String = "",
    @Json(name = "business_id") val businessId: String = "",
    @Json(name = "user_id") val userId: String = "",
    @Json(name = "request_type") val requestType: String = "new",
    val amount: Double = 1000.0,
    @Json(name = "payment_method") val paymentMethod: String = "bkash",
    @Json(name = "sender_number") val senderNumber: String = "",
    @Json(name = "transaction_id") val transactionId: String = "",
    val status: String = "pending",
    @Json(name = "rejection_reason") val rejectionReason: String = "",
    @Json(name = "created_at") val createdAt: String? = null
)

@JsonClass(generateAdapter = true)
data class SubscriptionHistoryDto(
    val id: String = "",
    @Json(name = "business_id") val businessId: String = "",
    val status: String = "",
    @Json(name = "plan_price") val planPrice: Double = 1000.0,
    @Json(name = "duration_months") val durationMonths: Int = 12,
    @Json(name = "start_date") val startDate: String? = null,
    @Json(name = "expiry_date") val expiryDate: String? = null,
    @Json(name = "created_at") val createdAt: String? = null
)

@JsonClass(generateAdapter = true)
data class AdminAuditLogDto(
    val id: String = "",
    @Json(name = "admin_id") val adminId: String = "",
    val action: String = "",
    @Json(name = "target_business_id") val targetBusinessId: String? = null,
    @Json(name = "created_at") val createdAt: String? = null
)

// Client-side POS Cart Item (supports custom display name and unitPrice editing without mutating product default)
data class PosCartItem(
    val product: ProductDto,
    val quantity: Double = 1.0,
    val unitPrice: Double = product.sellingPrice,
    val discountAmount: Double = 0.0,
    val customName: String = product.name
) {
    val lineTotal: Double
        get() = ((quantity * unitPrice) - discountAmount).coerceAtLeast(0.0)
}

data class PurchaseCartItem(
    val product: ProductDto,
    val quantity: Double = 1.0,
    val purchasePrice: Double = product.purchasePrice ?: 0.0
) {
    val lineTotal: Double
        get() = (quantity * purchasePrice).coerceAtLeast(0.0)
}
