package com.example.core.util

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit

object CurrencyFormatter {
    private val formatter = DecimalFormat("#,##0.##", DecimalFormatSymbols(Locale.US))

    fun bdt(amount: Double?): String {
        if (amount == null) return "৳0"
        val rounded = BigDecimal.valueOf(amount).setScale(2, RoundingMode.HALF_UP).toDouble()
        return "৳${formatter.format(rounded)}"
    }

    fun round2(value: Double): Double {
        return BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP).toDouble()
    }

    fun parseAmount(raw: String): Double? {
        val normalized = buildString {
            raw.trim().forEach { ch ->
                when (ch) {
                    '০' -> append('0')
                    '১' -> append('1')
                    '২' -> append('2')
                    '৩' -> append('3')
                    '৪' -> append('4')
                    '৫' -> append('5')
                    '৬' -> append('6')
                    '৭' -> append('7')
                    '৮' -> append('8')
                    '৯' -> append('9')
                    ',', '৳', ' ' -> Unit
                    else -> append(ch)
                }
            }
        }
        if (normalized.isBlank()) return null
        return normalized.toDoubleOrNull()
    }
}

object DateUtils {
    fun todayKey(): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        return sdf.format(Date())
    }

    fun formatMillisToDateKey(millis: Long): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        return sdf.format(Date(millis))
    }

    fun dateKeyToMillis(dateKey: String): Long {
        return try {
            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            sdf.parse(dateKey)?.time ?: System.currentTimeMillis()
        } catch (_: Exception) {
            System.currentTimeMillis()
        }
    }

    fun displayDate(dateKey: String, lang: String): String {
        if (dateKey.isBlank()) return "-"
        val today = todayKey()
        if (dateKey == today) {
            return if (lang == "bn") "আজ ($dateKey)" else "Today ($dateKey)"
        }
        return try {
            val parser = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            val date = parser.parse(dateKey) ?: return dateKey
            val out = SimpleDateFormat("dd MMM yyyy", Locale.US)
            out.format(date)
        } catch (_: Exception) {
            dateKey
        }
    }

    fun shiftDate(dateKey: String, deltaDays: Int): String {
        return try {
            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            val parsed = sdf.parse(dateKey) ?: Date()
            val cal = Calendar.getInstance().apply {
                time = parsed
                add(Calendar.DAY_OF_YEAR, deltaDays)
            }
            sdf.format(cal.time)
        } catch (_: Exception) {
            todayKey()
        }
    }

    /**
     * Converts a UTC ISO-8601 timestamp from Supabase into the device's local YYYY-MM-DD key
     * so Bangladesh local-midnight sales match the right business day.
     */
    fun localDateKey(iso: String?): String {
        if (iso.isNullOrBlank()) return ""
        return try {
            val clean = iso.take(19)
            val parser = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }
            val parsed = parser.parse(clean) ?: return iso.take(10)
            val localOut = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
                timeZone = TimeZone.getDefault()
            }
            localOut.format(parsed)
        } catch (_: Exception) {
            iso.take(10)
        }
    }

    fun isSameLocalDate(iso: String?, targetDateKey: String): Boolean {
        if (iso.isNullOrBlank() || targetDateKey.isBlank()) return false
        return localDateKey(iso) == targetDateKey
    }

    fun isSameLocalMonth(isoOrDate: String?, targetDateKey: String): Boolean {
        if (isoOrDate.isNullOrBlank() || targetDateKey.length < 7) return false
        val key = if (isoOrDate.length > 10) localDateKey(isoOrDate) else isoOrDate
        return key.take(7) == targetDateKey.take(7)
    }

    fun isSameLocalYear(isoOrDate: String?, targetDateKey: String): Boolean {
        if (isoOrDate.isNullOrBlank() || targetDateKey.length < 4) return false
        val key = if (isoOrDate.length > 10) localDateKey(isoOrDate) else isoOrDate
        return key.take(4) == targetDateKey.take(4)
    }

    /**
     * Builds a UTC ISO timestamp anchored to noon on the given local YYYY-MM-DD business date
     * (or null when dateKey == todayKey() so server NOW() can be used).
     */
    fun toSaleTimestampOrNullIfToday(dateKey: String): String? {
        if (dateKey.isBlank() || dateKey == todayKey()) return null
        return try {
            val parts = dateKey.split("-")
            if (parts.size != 3) return null
            val cal = Calendar.getInstance().apply {
                set(parts[0].toInt(), parts[1].toInt() - 1, parts[2].toInt(), 12, 0, 0)
                set(Calendar.MILLISECOND, 0)
            }
            val out = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }
            out.format(cal.time)
        } catch (_: Exception) {
            null
        }
    }

    fun remainingDays(expiryIso: String?): Long? {
        if (expiryIso.isNullOrBlank()) return null
        return try {
            val clean = expiryIso.take(19)
            val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }
            val expiryMs = sdf.parse(clean)?.time ?: return null
            val diff = expiryMs - System.currentTimeMillis()
            TimeUnit.MILLISECONDS.toDays(diff).coerceAtLeast(0L)
        } catch (_: Exception) {
            null
        }
    }

    fun shortDate(iso: String?): String {
        if (iso.isNullOrBlank()) return "-"
        val local = localDateKey(iso)
        return local.ifBlank { iso.take(10) }
    }
}

object PhoneUtils {
    fun normalize(raw: String): String {
        val cleaned = raw.trim().replace(Regex("[\\s\\-()]"), "")
        if (cleaned.isBlank()) return ""
        val digits = cleaned.filter { it.isDigit() }
        return when {
            cleaned.startsWith("+") && digits.length >= 10 -> "+$digits"
            digits.startsWith("00") && digits.length > 10 -> "+${digits.drop(2)}"
            digits.startsWith("880") && digits.length == 13 -> "+$digits"
            digits.startsWith("01") && digits.length == 11 -> "+88$digits"
            digits.length >= 10 -> "+$digits"
            else -> cleaned
        }
    }

    fun isValid(raw: String): Boolean {
        val norm = normalize(raw)
        val digits = norm.filter { it.isDigit() }
        return norm.startsWith("+") && digits.length in 10..15
    }

    fun syntheticAuthIdentifier(normalizedPhone: String): String {
        val digits = normalizedPhone.filter { it.isDigit() }
        return "p$digits@phone.hisabnexa.local"
    }
}

interface AppStrings {
    val appName: String
    val brandShort: String
    val tagline: String
    val taglineMarket: String
    // Navigation & Sections
    val dashboard: String
    val sell: String
    val hisabKhata: String
    val customers: String
    val suppliers: String
    val products: String
    val salesPos: String
    val purchases: String
    val inventory: String
    val expensesIncome: String
    val payments: String
    val invoices: String
    val reports: String
    val notifications: String
    val subscription: String
    val settings: String
    val superAdmin: String
    val logout: String
    // Common
    val save: String
    val cancel: String
    val close: String
    val done: String
    val next: String
    val back: String
    val search: String
    val date: String
    val today: String
    val daily: String
    val monthly: String
    val yearly: String
    val all: String
    val paid: String
    val due: String
    val optional: String
    val print: String
    val share: String
    val whatsapp: String
    val messenger: String
    val call: String
    val delete: String
    val retry: String
    val pleaseWait: String
    // Auth & Onboarding
    val login: String
    val signUp: String
    val fullNameRequired: String
    val phoneLabel: String
    val passwordLabel: String
    val signInBtn: String
    val createAccountBtn: String
    val annualPlanFooter: String
    val adminTitle: String
    val adminSubtitle: String
    val firstTimeAdminSetup: String
    val firstTimeAdminDesc: String
    val adminEmailRequired: String
    val adminPasswordRequired: String
    val confirmPasswordRequired: String
    val createAdminBtn: String
    val adminSignIn: String
    val adminSignInDesc: String
    val signInAdminBtn: String
    val welcomeUser: String
    val createBusinessTitle: String
    val createBusinessDesc: String
    val businessNameReq: String
    val businessPhoneReq: String
    val businessAddress: String
    val createBusinessBtn: String
    val annualSubscription: String
    val officialPaymentNumbers: String
    val submitPaymentRef: String
    val senderMobile: String
    val trxId: String
    val submitForReview: String
    val submittedRequests: String
    val pendingSubscriptionNotice: String
    // Dashboard
    val todaySales: String
    val selectedDateSales: String
    val thisMonthSales: String
    val thisYearSales: String
    val totalSales: String
    val totalPurchases: String
    val totalProfit: String
    val totalRevenue: String
    val totalExpenses: String
    val dailyShopExpense: String
    val totalIncome: String
    val customerDue: String
    val supplierDue: String
    val totalReceived: String
    val totalCustomers: String
    val totalSuppliers: String
    val totalProducts: String
    val lowStock: String
    val quickActions: String
    val addSale: String
    val addPurchase: String
    val addProduct: String
    val addCustomer: String
    val addSupplier: String
    val addExpense: String
    val addDailyExpense: String
    val collectPayment: String
    val dailySummaryReport: String
    val productCosting: String
    val totalCosting: String
    val netProfitToday: String
    val salesAnalytics: String
    val recentSales: String
    val allInvoices: String
    val noTransactionsYet: String
    val noTransactionsSub: String
    val tapToViewSales: String
    val tapToViewPurchases: String
    val recordDailyExpenseTitle: String
    val expenseCategoryHint: String
    val expenseAmountHint: String
    val expenseDescHint: String
    // Products & Add Product
    val searchProductsHint: String
    val scanBarcodeOrQr: String
    val noProductsYet: String
    val noProductsSub: String
    val addNewProductTitle: String
    val productTypeLabel: String
    val selectCompanyLabel: String
    val selectCompanyPopupTitle: String
    val searchOrTypeCompany: String
    val useCustomCompany: String
    val selectModelLabel: String
    val selectModelPopupTitle: String
    val searchOrTypeModel: String
    val useCustomModel: String
    val productNameRequired: String
    val purchasePriceLabel: String
    val sellingPriceRequired: String
    val stockQtyLabel: String
    val unitLabel: String
    val minStockLabel: String
    val skuLabel: String
    val barcodeLabel: String
    val qrCodeLabel: String
    val optionalPhotoBtn: String
    val photoSelectedLabel: String
    val saveProductBtn: String
    val viewCodes: String
    val stockLabel: String
    val costLabel: String
    val sellPriceLabel: String
    // POS Sell Screen
    val sellScreenTitle: String
    val searchSellHint: String
    val searchModePopupTitle: String
    val manualSearchOption: String
    val manualSearchDesc: String
    val barcodeSearchOption: String
    val barcodeSearchDesc: String
    val qrSearchOption: String
    val qrSearchDesc: String
    val cartItemsTitle: String
    val emptyCartHint: String
    val customSellingPrice: String
    val itemDiscount: String
    val subtotalLabel: String
    val discountLabel: String
    val vatLabel: String
    val grandTotalLabel: String
    val dueAmountLabel: String
    val paidAmountLabel: String
    val paymentMethodLabel: String
    val checkoutTitle: String
    val customerOptionalTitle: String
    val selectSavedCustomer: String
    val walkInCustomer: String
    val customerNameOptional: String
    val customerPhoneOptional: String
    val overallDiscountLabel: String
    val completeSaleBtn: String
    val processingSale: String
    val shopInvoiceTitle: String
    val saleCompletedSuccess: String
    val thermal80mm: String
    val a4Invoice: String
    // Customers & Suppliers & Khata
    val searchCustomerHint: String
    val noCustomersFound: String
    val noCustomersSub: String
    val collectDueBtn: String
    val callCustomerDesc: String
    val noPhoneWarning: String
    val customerNameRequired: String
    val mobileNumberLabel: String
    val addressLabel: String
    val previousDueLabel: String
    val customerLedgerTitle: String
    val searchSupplierHint: String
    val noSuppliersFound: String
    val noSuppliersSub: String
    val payDueBtn: String
    val supplierNameRequired: String
    val companyNameLabel: String
    // Scanner
    val scannerTitleBarcode: String
    val scannerTitleQr: String
    val scannerTitleBoth: String
    val cameraPermissionHint: String
    val grantCameraPermission: String
    val manualCodeLabel: String
    val useCodeBtn: String
    // Settings & Theme
    val settingsTitle: String
    val themeAndLanguage: String
    val darkModeLabel: String
    val languageLabel: String
    val accentColorLabel: String
    val businessProfileLabel: String
    val saveBusinessInfo: String
    val staffPermissionsLabel: String
    // Camera Visual Search, Stock & Salesman
    val cameraSearchOption: String
    val cameraSearchDesc: String
    val capturePhotoToSearch: String
    val matchingProductsFound: String
    val noVisualMatchFound: String
    val analyzingPhoto: String
    val takePhotoBtn: String
    val pickFromGalleryBtn: String
    val addSalesman: String
    val salesmanListTitle: String
    val salesmanNameReq: String
    val salesmanPhoneReq: String
    val salesmanPassReq: String
    val createSalesmanBtn: String
    val salesmanCreatedMsg: String
    val noSalesmenYet: String
    val removeSalesman: String
    val profitLabel: String
    val lossLabel: String
    val profitOrLossTitle: String
    val totalStockTitle: String
    val totalStockValueTitle: String
    val shopStockValuationTitle: String
    val costStockValueLabel: String
    val sellingStockValueLabel: String
    val totalStockQtyLabel: String
    val tapForStockValuation: String
    val tapToViewStock: String
    val availableStockList: String
    val allBrands: String
    val categoryStockSummary: String
    val purchasePriceHiddenHint: String
    val editItemNameLabel: String
    // Shop Logo & Khata Invoice
    val shopLogoLabel: String
    val uploadShopLogoBtn: String
    val changeShopLogoBtn: String
    val cashMemoTitle: String
    val customerSigLabel: String
    val sellerSigLabel: String
    val slNoLabel: String
    val unitPriceColLabel: String
    val qtyColLabel: String
    // Messages
    val msgProductSaved: String
    val msgCustomerSaved: String
    val msgSupplierSaved: String
    val msgExpenseSaved: String
    val msgIncomeSaved: String
    val msgPaymentSaved: String
    val msgStockUpdated: String
    val msgPurchaseSaved: String
    // Manual Entry & Monthly Div Subtitles
    val addManualSaleBtn: String
    val addNewDueBtn: String
    val manualSaleDialogTitle: String
    val manualSaleAmountHint: String
    val manualSaleNoteHint: String
    val manualSaleDefaultItem: String
    val addNewDueDialogTitle: String
    val newDueAmountHint: String
    val existingCustomerLabel: String
    val newCustomerLabel: String
    val msgManualSaleSaved: String
    val msgDueAdded: String
    val thisMonthProductEntryLabel: String
    val thisMonthTotalPrefix: String
    val dailyStatementTitle: String
    val homeOverviewTitle: String
    val dailyExpenseSectionTitle: String
}

object L10n {
    val en: AppStrings = object : AppStrings {
        override val appName = "HisabNexa"
        override val brandShort = "HisabNexa"
        override val tagline = "Smart Business Manager"
        override val taglineMarket = "Smart Business Manager • Bangladesh"
        override val dashboard = "Dashboard"
        override val sell = "Sell"
        override val hisabKhata = "Hisab Khata"
        override val customers = "Customers"
        override val suppliers = "Suppliers"
        override val products = "Products"
        override val salesPos = "Sell & POS"
        override val purchases = "Purchases"
        override val inventory = "Inventory"
        override val expensesIncome = "Expenses & Income"
        override val payments = "Payments & Due"
        override val invoices = "Invoices"
        override val reports = "Reports"
        override val notifications = "Notifications"
        override val subscription = "Subscription"
        override val settings = "Settings"
        override val superAdmin = "Super Admin"
        override val logout = "Logout"
        override val save = "Save"
        override val cancel = "Cancel"
        override val close = "Close"
        override val done = "Done"
        override val next = "Next"
        override val back = "Back"
        override val search = "Search"
        override val date = "Date"
        override val today = "Today"
        override val daily = "Daily"
        override val monthly = "Monthly"
        override val yearly = "Yearly"
        override val all = "All"
        override val paid = "Paid"
        override val due = "Due"
        override val optional = "Optional"
        override val print = "Print"
        override val share = "Share"
        override val whatsapp = "WhatsApp"
        override val messenger = "Messenger"
        override val call = "Call"
        override val delete = "Delete"
        override val retry = "Retry"
        override val pleaseWait = "Please wait..."
        override val login = "Login"
        override val signUp = "Sign Up"
        override val fullNameRequired = "Full Name *"
        override val phoneLabel = "Phone Number (01XXXXXXXXX)"
        override val passwordLabel = "Password (6+ chars)"
        override val signInBtn = "Sign In to HisabNexa"
        override val createAccountBtn = "Create Account"
        override val annualPlanFooter = "Annual Plan: ৳1,000 / 12 Months • Phone & Password"
        override val adminTitle = "HisabNexa Admin"
        override val adminSubtitle = "Private Super Admin Access"
        override val firstTimeAdminSetup = "First-Time Admin Setup"
        override val firstTimeAdminDesc = "Create the sole Super Admin email and password. Once created, admin registration locks permanently."
        override val adminEmailRequired = "Admin Email Address *"
        override val adminPasswordRequired = "Password (8+ chars) *"
        override val confirmPasswordRequired = "Confirm Password *"
        override val createAdminBtn = "Create Admin Account"
        override val adminSignIn = "Admin Sign In"
        override val adminSignInDesc = "Authorized Super Admin access only."
        override val signInAdminBtn = "Sign In to Admin Panel"
        override val welcomeUser = "Welcome"
        override val createBusinessTitle = "Create Your Business Profile"
        override val createBusinessDesc = "Each business keeps isolated accounting, inventory, POS, and customer khata records."
        override val businessNameReq = "Business / Shop Name *"
        override val businessPhoneReq = "Business Phone Number *"
        override val businessAddress = "Business Address"
        override val createBusinessBtn = "Create Business & Continue"
        override val annualSubscription = "Annual Subscription"
        override val officialPaymentNumbers = "Official Payment Numbers"
        override val submitPaymentRef = "Submit Payment Reference"
        override val senderMobile = "Sender Mobile Number"
        override val trxId = "Transaction ID (TrxID)"
        override val submitForReview = "Submit Payment for Admin Review"
        override val submittedRequests = "Submitted Payment Requests"
        override val pendingSubscriptionNotice = "Your HisabNexa business account is currently Pending.\n\n12-Month Subscription Fee: ৳1,000.\n\nSend payment to any official number below and submit your Transaction ID to activate."
        override val todaySales = "Today's Sales"
        override val selectedDateSales = "Selected Date Sales"
        override val thisMonthSales = "This Month's Sales"
        override val thisYearSales = "This Year's Sales"
        override val totalSales = "Total Sales"
        override val totalPurchases = "Total Purchases"
        override val totalProfit = "Net Profit"
        override val totalRevenue = "Total Revenue"
        override val totalExpenses = "Total Expenses"
        override val dailyShopExpense = "Daily Expense"
        override val totalIncome = "Total Income"
        override val customerDue = "Customer Due"
        override val supplierDue = "Supplier Due"
        override val totalReceived = "Total Received"
        override val totalCustomers = "Customers"
        override val totalSuppliers = "Suppliers"
        override val totalProducts = "Products"
        override val lowStock = "Low Stock"
        override val quickActions = "Quick Actions"
        override val addSale = "New Sale"
        override val addPurchase = "New Purchase"
        override val addProduct = "Add Product"
        override val addCustomer = "Add Customer"
        override val addSupplier = "Add Supplier"
        override val addExpense = "Add Expense"
        override val addDailyExpense = "Daily Expense"
        override val collectPayment = "Collect Due"
        override val dailySummaryReport = "Daily Summary Report"
        override val productCosting = "Product Costing"
        override val totalCosting = "Total Costing"
        override val netProfitToday = "Net Profit"
        override val salesAnalytics = "Sales Analytics"
        override val recentSales = "Recent Sales"
        override val allInvoices = "All Invoices"
        override val noTransactionsYet = "No Sales on This Date"
        override val noTransactionsSub = "Create a new sale or pick another date above to view transactions."
        override val tapToViewSales = "Tap to open Sell / POS"
        override val tapToViewPurchases = "Tap to view Purchases"
        override val recordDailyExpenseTitle = "Record Daily Shop Expense"
        override val expenseCategoryHint = "Expense Category (e.g. Tea/Snacks, Rent, Electricity)"
        override val expenseAmountHint = "Expense Amount (৳)"
        override val expenseDescHint = "Note / Details (Optional)"
        override val searchProductsHint = "Search product name, SKU, barcode, QR..."
        override val scanBarcodeOrQr = "Scan Barcode / QR"
        override val noProductsYet = "No Products Yet"
        override val noProductsSub = "Tap Add Product to add mobile, laptop, accessories with barcode & QR."
        override val addNewProductTitle = "Add New Product"
        override val productTypeLabel = "Product Category"
        override val selectCompanyLabel = "Company / Brand *"
        override val selectCompanyPopupTitle = "Select Company / Brand"
        override val searchOrTypeCompany = "Search or type company name..."
        override val useCustomCompany = "Use"
        override val selectModelLabel = "Product Model *"
        override val selectModelPopupTitle = "Select Model"
        override val searchOrTypeModel = "Search or type model..."
        override val useCustomModel = "Use Model"
        override val productNameRequired = "Product Name *"
        override val purchasePriceLabel = "Purchase Price (৳)"
        override val sellingPriceRequired = "Selling Price (৳) *"
        override val stockQtyLabel = "Stock Qty"
        override val unitLabel = "Unit"
        override val minStockLabel = "Min Stock Alert"
        override val skuLabel = "SKU"
        override val barcodeLabel = "Barcode"
        override val qrCodeLabel = "QR Code"
        override val optionalPhotoBtn = "Add Photo (Optional)"
        override val photoSelectedLabel = "Photo Selected ✓"
        override val saveProductBtn = "Save Product"
        override val viewCodes = "View Barcode & QR"
        override val stockLabel = "Stock"
        override val costLabel = "Cost"
        override val sellPriceLabel = "Sell"
        override val sellScreenTitle = "Sell Products (POS)"
        override val searchSellHint = "Search or tap scanner icon..."
        override val searchModePopupTitle = "Choose Search Method"
        override val manualSearchOption = "Manual Search"
        override val manualSearchDesc = "Browse & search products by name, brand, or model"
        override val barcodeSearchOption = "Barcode Search"
        override val barcodeSearchDesc = "Scan product barcode with camera"
        override val qrSearchOption = "QR Code Search"
        override val qrSearchDesc = "Scan product QR code with camera"
        override val cartItemsTitle = "Selected Items"
        override val emptyCartHint = "Search or tap products above to add items to this sale."
        override val customSellingPrice = "Selling Price (৳)"
        override val itemDiscount = "Discount (৳)"
        override val subtotalLabel = "Subtotal"
        override val discountLabel = "Discount"
        override val vatLabel = "VAT"
        override val grandTotalLabel = "Grand Total"
        override val dueAmountLabel = "Due Amount"
        override val paidAmountLabel = "Paid Amount (Blank = Full)"
        override val paymentMethodLabel = "Payment Method"
        override val checkoutTitle = "Complete Sale"
        override val customerOptionalTitle = "Customer Details (Optional)"
        override val selectSavedCustomer = "Select Saved"
        override val walkInCustomer = "Walk-in Customer"
        override val customerNameOptional = "Customer Name (Optional)"
        override val customerPhoneOptional = "Phone Number (Optional)"
        override val overallDiscountLabel = "Overall Discount (৳)"
        override val completeSaleBtn = "Complete Sale & Create Invoice"
        override val processingSale = "Completing Sale..."
        override val shopInvoiceTitle = "Shop Invoice"
        override val saleCompletedSuccess = "Sale completed! Stock updated."
        override val thermal80mm = "Thermal 80mm"
        override val a4Invoice = "A4 Invoice"
        override val searchCustomerHint = "Search customer name or phone..."
        override val noCustomersFound = "No Customers Found"
        override val noCustomersSub = "Add customers to track dues, ledger, and one-tap calling."
        override val collectDueBtn = "Collect Due"
        override val callCustomerDesc = "Call Customer"
        override val noPhoneWarning = "No phone number saved for this customer."
        override val customerNameRequired = "Customer Name *"
        override val mobileNumberLabel = "Mobile Number"
        override val addressLabel = "Address"
        override val previousDueLabel = "Previous Due (৳)"
        override val customerLedgerTitle = "Customer Ledger"
        override val searchSupplierHint = "Search supplier or company..."
        override val noSuppliersFound = "No Suppliers Found"
        override val noSuppliersSub = "Add suppliers to manage purchases and dues."
        override val payDueBtn = "Pay Due"
        override val supplierNameRequired = "Supplier Name *"
        override val companyNameLabel = "Company Name"
        override val scannerTitleBarcode = "Scan Barcode"
        override val scannerTitleQr = "Scan QR Code"
        override val scannerTitleBoth = "Scan Barcode / QR Code"
        override val cameraPermissionHint = "Camera permission is needed to scan codes. Grant permission or enter manually below."
        override val grantCameraPermission = "Grant Camera Permission"
        override val manualCodeLabel = "Manual Barcode / QR / SKU"
        override val useCodeBtn = "Use Code"
        override val settingsTitle = "Settings & Customization"
        override val themeAndLanguage = "Theme & Language"
        override val darkModeLabel = "Dark Mode (Deep Navy)"
        override val languageLabel = "Language"
        override val accentColorLabel = "Theme Color"
        override val businessProfileLabel = "Business Profile"
        override val saveBusinessInfo = "Save Business Info"
        override val staffPermissionsLabel = "Staff & Salesman Management"
        override val cameraSearchOption = "Camera Photo Search"
        override val cameraSearchDesc = "Take or choose a product photo to find matching stock"
        override val capturePhotoToSearch = "Capture Photo & Search"
        override val matchingProductsFound = "Matching Products in Shop"
        override val noVisualMatchFound = "No matching product photo found in database. Try another angle or type name."
        override val analyzingPhoto = "Matching photo with shop products..."
        override val takePhotoBtn = "Take Photo (Camera)"
        override val pickFromGalleryBtn = "Choose Photo"
        override val addSalesman = "Add Salesman"
        override val salesmanListTitle = "Shop Salesmen & Staff"
        override val salesmanNameReq = "Salesman Full Name *"
        override val salesmanPhoneReq = "Salesman Phone Number *"
        override val salesmanPassReq = "Create Password (6+ chars) *"
        override val createSalesmanBtn = "Create Salesman Account"
        override val salesmanCreatedMsg = "Salesman added! They can now sign in with Phone & Password."
        override val noSalesmenYet = "No salesmen added yet"
        override val removeSalesman = "Remove"
        override val profitLabel = "Profit"
        override val lossLabel = "Loss"
        override val profitOrLossTitle = "Net Profit / Loss"
        override val totalStockTitle = "Current Stock"
        override val totalStockValueTitle = "Total Stock Value"
        override val shopStockValuationTitle = "Current Shop Stock Value"
        override val costStockValueLabel = "Cost Value"
        override val sellingStockValueLabel = "Selling Value"
        override val totalStockQtyLabel = "Total Qty"
        override val tapForStockValuation = "Tap to view product-wise stock value"
        override val tapToViewStock = "Tap to view all stock items"
        override val availableStockList = "Available Shop Stock"
        override val allBrands = "All Brands"
        override val categoryStockSummary = "Stock in category"
        override val purchasePriceHiddenHint = "Purchase price hidden"
        override val editItemNameLabel = "Item Name (Editable)"
        override val shopLogoLabel = "Shop / Brand Logo"
        override val uploadShopLogoBtn = "Upload Shop Logo"
        override val changeShopLogoBtn = "Change Shop Logo"
        override val cashMemoTitle = "CASH MEMO / INVOICE"
        override val customerSigLabel = "Customer Signature"
        override val sellerSigLabel = "Seller Signature"
        override val slNoLabel = "SL"
        override val unitPriceColLabel = "Rate"
        override val qtyColLabel = "Qty"
        override val msgProductSaved = "Product saved successfully"
        override val msgCustomerSaved = "Customer saved successfully"
        override val msgSupplierSaved = "Supplier saved successfully"
        override val msgExpenseSaved = "Expense recorded successfully"
        override val msgIncomeSaved = "Income recorded successfully"
        override val msgPaymentSaved = "Payment recorded successfully"
        override val msgStockUpdated = "Stock updated successfully"
        override val msgPurchaseSaved = "Purchase saved & stock updated"
        override val addManualSaleBtn = "Manual Sale"
        override val addNewDueBtn = "Add Due"
        override val manualSaleDialogTitle = "Add Manual Sale"
        override val manualSaleAmountHint = "Sale Amount (৳) *"
        override val manualSaleNoteHint = "Item / Details (Optional)"
        override val manualSaleDefaultItem = "Manual Cash Sale"
        override val addNewDueDialogTitle = "Add Customer Due"
        override val newDueAmountHint = "New Due Amount (৳) *"
        override val existingCustomerLabel = "Saved Customer"
        override val newCustomerLabel = "New Customer"
        override val msgManualSaleSaved = "Manual sale saved successfully"
        override val msgDueAdded = "Customer due added successfully"
        override val thisMonthProductEntryLabel = "This Month Product Entry"
        override val thisMonthTotalPrefix = "This Month"
        override val dailyStatementTitle = "Daily Statement & Report"
        override val homeOverviewTitle = "Daily Business Overview"
        override val dailyExpenseSectionTitle = "Daily Expense & Statement"
    }

    val bn: AppStrings = object : AppStrings {
        override val appName = "হিসাবনেক্সা (HisabNexa)"
        override val brandShort = "হিসাবনেক্সা"
        override val tagline = "স্মার্ট বিজনেস ম্যানেজার"
        override val taglineMarket = "স্মার্ট বিজনেস ম্যানেজার • বাংলাদেশ"
        override val dashboard = "ড্যাশবোর্ড"
        override val sell = "বিক্রি"
        override val hisabKhata = "হিসাব খাতা"
        override val customers = "কাস্টমার"
        override val suppliers = "সাপ্লায়ার"
        override val products = "পণ্য"
        override val salesPos = "বিক্রি ও POS"
        override val purchases = "ক্রয় তালিকা"
        override val inventory = "ইনভেন্টরি"
        override val expensesIncome = "আয় ও ব্যয়"
        override val payments = "পেমেন্ট ও বাকি"
        override val invoices = "ইনভয়েস"
        override val reports = "রিপোর্ট"
        override val notifications = "নোটিফিকেশন"
        override val subscription = "সাবস্ক্রিপশন"
        override val settings = "সেটিংস"
        override val superAdmin = "সুপার অ্যাডমিন"
        override val logout = "লগআউট"
        override val save = "সেভ করুন"
        override val cancel = "বাতিল"
        override val close = "বন্ধ করুন"
        override val done = "সম্পন্ন"
        override val next = "পরবর্তী"
        override val back = "পিছনে"
        override val search = "সার্চ করুন"
        override val date = "তারিখ"
        override val today = "আজকের দিন"
        override val daily = "দৈনিক"
        override val monthly = "মাসিক"
        override val yearly = "বাৎসরিক"
        override val all = "সবগুলো"
        override val paid = "পরিশোধিত"
        override val due = "বাকি"
        override val optional = "ঐচ্ছিক"
        override val print = "প্রিন্ট"
        override val share = "শেয়ার"
        override val whatsapp = "হোয়াটসঅ্যাপ"
        override val messenger = "মেসেঞ্জার"
        override val call = "কল করুন"
        override val delete = "মুছুন"
        override val retry = "আবার চেষ্টা করুন"
        override val pleaseWait = "অপেক্ষা করুন..."
        override val login = "লগইন"
        override val signUp = "রেজিস্টার"
        override val fullNameRequired = "পূর্ণ নাম *"
        override val phoneLabel = "মোবাইল নম্বর (01XXXXXXXXX)"
        override val passwordLabel = "পাসওয়ার্ড (৬+ অক্ষর)"
        override val signInBtn = "লগইন করুন"
        override val createAccountBtn = "অ্যাকাউন্ট তৈরি করুন"
        override val annualPlanFooter = "বাৎসরিক প্ল্যান: ৳১,০০০ / ১২ মাস • মোবাইল নম্বর ও পাসওয়ার্ড"
        override val adminTitle = "হিসাবনেক্সা অ্যাডমিন"
        override val adminSubtitle = "সুরক্ষিত সুপার অ্যাডমিন প্যানেল"
        override val firstTimeAdminSetup = "প্রথম অ্যাডমিন সেটআপ"
        override val firstTimeAdminDesc = "একমাত্র সুপার অ্যাডমিনের ইমেইল ও পাসওয়ার্ড তৈরি করুন। একবার তৈরি হলে নতুন অ্যাডমিন তৈরি বন্ধ হয়ে যাবে।"
        override val adminEmailRequired = "অ্যাডমিন ইমেইল *"
        override val adminPasswordRequired = "পাসওয়ার্ড (৮+ অক্ষর) *"
        override val confirmPasswordRequired = "পাসওয়ার্ড নিশ্চিত করুন *"
        override val createAdminBtn = "অ্যাডমিন অ্যাকাউন্ট তৈরি করুন"
        override val adminSignIn = "অ্যাডমিন লগইন"
        override val adminSignInDesc = "শুধুমাত্র অনুমোদিত অ্যাডমিনের জন্য।"
        override val signInAdminBtn = "অ্যাডমিন প্যানেলে প্রবেশ করুন"
        override val welcomeUser = "স্বাগতম"
        override val createBusinessTitle = "আপনার দোকানের প্রোফাইল তৈরি করুন"
        override val createBusinessDesc = "প্রতিটি দোকানের হিসাব, স্টক, বিক্রি ও কাস্টমার খাতা আলাদা ও সুরক্ষিত থাকবে।"
        override val businessNameReq = "দোকান / ব্যবসার নাম *"
        override val businessPhoneReq = "দোকানের মোবাইল নম্বর *"
        override val businessAddress = "দোকানের ঠিকানা"
        override val createBusinessBtn = "ব্যবসা তৈরি করে এগিয়ে যান"
        override val annualSubscription = "বাৎসরিক সাবস্ক্রিপশন"
        override val officialPaymentNumbers = "অফিশিয়াল পেমেন্ট নম্বর"
        override val submitPaymentRef = "পেমেন্ট তথ্য জমা দিন"
        override val senderMobile = "প্রেরকের মোবাইল নম্বর"
        override val trxId = "ট্রানজেকশন আইডি (TrxID)"
        override val submitForReview = "অ্যাডমিন অনুমোদনের জন্য জমা দিন"
        override val submittedRequests = "জমাকৃত পেমেন্ট তালিকা"
        override val pendingSubscriptionNotice = "আপনার HisabNexa অ্যাকাউন্টটি বর্তমানে Pending অবস্থায় রয়েছে।\n\n১২ মাসের সাবস্ক্রিপশন মূল্য: ১,০০০ টাকা।\n\nঅ্যাকাউন্ট Active করতে নির্ধারিত নম্বরে পেমেন্ট করে Transaction ID জমা দিন। অ্যাডমিন অনুমোদনের পর আপনার অ্যাকাউন্ট চালু হবে।"
        override val todaySales = "আজকের মোট বিক্রি"
        override val selectedDateSales = "নির্বাচিত দিনের বিক্রি"
        override val thisMonthSales = "এই মাসের বিক্রি"
        override val thisYearSales = "এই বছরের বিক্রি"
        override val totalSales = "মোট বিক্রি"
        override val totalPurchases = "মোট ক্রয় (পারচেস)"
        override val totalProfit = "নিট প্রফিট"
        override val totalRevenue = "মোট রেভিনিউ"
        override val totalExpenses = "মোট খরচ"
        override val dailyShopExpense = "দৈনিক খরচ"
        override val totalIncome = "মোট আয়"
        override val customerDue = "কাস্টমার বাকি"
        override val supplierDue = "সাপ্লায়ার বাকি"
        override val totalReceived = "মোট নগদ আদায়"
        override val totalCustomers = "মোট কাস্টমার"
        override val totalSuppliers = "মোট সাপ্লায়ার"
        override val totalProducts = "মোট পণ্য"
        override val lowStock = "কম স্টক"
        override val quickActions = "দ্রুত কাজ"
        override val addSale = "নতুন বিক্রি"
        override val addPurchase = "নতুন ক্রয়"
        override val addProduct = "পণ্য যোগ"
        override val addCustomer = "কাস্টমার যোগ"
        override val addSupplier = "সাপ্লায়ার যোগ"
        override val addExpense = "খরচ যোগ"
        override val addDailyExpense = "দৈনিক খরচ"
        override val collectPayment = "বাকি আদায়"
        override val dailySummaryReport = "দৈনিক সামারি রিপোর্ট"
        override val productCosting = "পণ্যের কস্টিং"
        override val totalCosting = "মোট কস্টিং"
        override val netProfitToday = "আজকের নিট লাভ"
        override val salesAnalytics = "বিক্রি বিশ্লেষণ"
        override val recentSales = "সাম্প্রতিক বিক্রি"
        override val allInvoices = "সব ইনভয়েস"
        override val noTransactionsYet = "এই তারিখে কোনো বিক্রি নেই"
        override val noTransactionsSub = "নতুন বিক্রি যোগ করুন অথবা উপরে তারিখ পরিবর্তন করে দেখুন।"
        override val tapToViewSales = "বিক্রি করতে ট্যাপ করুন"
        override val tapToViewPurchases = "ক্রয় তালিকা দেখতে ট্যাপ করুন"
        override val recordDailyExpenseTitle = "আজকের দোকান খরচ যোগ করুন"
        override val expenseCategoryHint = "খরচের খাত (যেমন: চা-নাস্তা, ভাড়া, বিদ্যুৎ)"
        override val expenseAmountHint = "খরচের পরিমাণ (৳)"
        override val expenseDescHint = "বিবরণ (ঐচ্ছিক)"
        override val searchProductsHint = "পণ্যের নাম, SKU, বারকোড বা QR খুঁজুন..."
        override val scanBarcodeOrQr = "বারকোড / QR স্ক্যান"
        override val noProductsYet = "কোনো পণ্য যোগ করা হয়নি"
        override val noProductsSub = "পণ্য যোগ করতে '+' বাটনে চাপ দিন এবং মোবাইল, ল্যাপটপ বা এক্সেসরিজ যোগ করুন।"
        override val addNewProductTitle = "নতুন পণ্য যোগ করুন"
        override val productTypeLabel = "পণ্যের ধরন"
        override val selectCompanyLabel = "কোম্পানির নাম সিলেক্ট করুন *"
        override val selectCompanyPopupTitle = "কোম্পানি / ব্র্যান্ড নির্বাচন করুন"
        override val searchOrTypeCompany = "কোম্পানির নাম লিখুন বা সার্চ করুন..."
        override val useCustomCompany = "ব্যবহার করুন"
        override val selectModelLabel = "মডেল সিলেক্ট করুন *"
        override val selectModelPopupTitle = "মডেল নির্বাচন করুন"
        override val searchOrTypeModel = "মডেলের নাম লিখুন বা সার্চ করুন..."
        override val useCustomModel = "মডেল ব্যবহার করুন"
        override val productNameRequired = "পণ্যের পূর্ণ নাম *"
        override val purchasePriceLabel = "ক্রয় মূল্য (৳)"
        override val sellingPriceRequired = "বিক্রয় মূল্য (৳) *"
        override val stockQtyLabel = "স্টক সংখ্যা"
        override val unitLabel = "একক"
        override val minStockLabel = "সতর্কতা স্টক"
        override val skuLabel = "SKU কোড"
        override val barcodeLabel = "বারকোড"
        override val qrCodeLabel = "QR কোড"
        override val optionalPhotoBtn = "পণ্যের ছবি দিন (ঐচ্ছিক)"
        override val photoSelectedLabel = "ছবি যুক্ত হয়েছে ✓"
        override val saveProductBtn = "পণ্য সেভ করুন"
        override val viewCodes = "বারকোড ও QR দেখুন"
        override val stockLabel = "স্টক"
        override val costLabel = "ক্রয়"
        override val sellPriceLabel = "বিক্রয়"
        override val sellScreenTitle = "পণ্য বিক্রি করুন"
        override val searchSellHint = "পণ্য খুঁজুন বা স্ক্যান আইকনে চাপ দিন..."
        override val searchModePopupTitle = "সার্চের মাধ্যম বেছে নিন"
        override val manualSearchOption = "ম্যানুয়াল সার্চ"
        override val manualSearchDesc = "নাম, কোম্পানি বা মডেল লিখে খুঁজে নিন"
        override val barcodeSearchOption = "বারকোড সার্চ"
        override val barcodeSearchDesc = "ক্যামেরা দিয়ে পণ্যের বারকোড স্ক্যান করুন"
        override val qrSearchOption = "QR কোড সার্চ"
        override val qrSearchDesc = "ক্যামেরা দিয়ে QR কোড স্ক্যান করুন"
        override val cartItemsTitle = "নির্বাচিত পণ্যসমূহ"
        override val emptyCartHint = "উপরের তালিকা থেকে পণ্য ট্যাপ করুন অথবা বারকোড/QR স্ক্যান করে যোগ করুন।"
        override val customSellingPrice = "বিক্রয় মূল্য (৳)"
        override val itemDiscount = "ছাড় (৳)"
        override val subtotalLabel = "মোট মূল্য"
        override val discountLabel = "ছাড়"
        override val vatLabel = "ভ্যাট"
        override val grandTotalLabel = "সর্বমোট বিল"
        override val dueAmountLabel = "বাকি টাকা"
        override val paidAmountLabel = "জমা টাকা (খালি রাখলে পুরো বিল)"
        override val paymentMethodLabel = "পেমেন্ট মাধ্যম"
        override val checkoutTitle = "বিক্রি সম্পন্ন করুন"
        override val customerOptionalTitle = "কাস্টমারের তথ্য (ঐচ্ছিক - না দিলেও চলবে)"
        override val selectSavedCustomer = "তালিকা থেকে বাছুন"
        override val walkInCustomer = "সাধারণ কাস্টমার"
        override val customerNameOptional = "কাস্টমারের নাম (ঐচ্ছিক)"
        override val customerPhoneOptional = "ফোন নম্বর (ঐচ্ছিক)"
        override val overallDiscountLabel = "মোট ছাড় (৳)"
        override val completeSaleBtn = "বিক্রি সম্পন্ন ও ইনভয়েস তৈরি"
        override val processingSale = "বিক্রি সম্পন্ন হচ্ছে..."
        override val shopInvoiceTitle = "দোকানের ইনভয়েস (বিল)"
        override val saleCompletedSuccess = "বিক্রি সম্পন্ন হয়েছে! স্টক ও আজকের বিক্রি আপডেট হয়েছে।"
        override val thermal80mm = "থার্মাল ৮০মিমি"
        override val a4Invoice = "A4 ইনভয়েস"
        override val searchCustomerHint = "কাস্টমারের নাম বা ফোন খুঁজুন..."
        override val noCustomersFound = "কোনো কাস্টমার পাওয়া যায়নি"
        override val noCustomersSub = "বাকি ও খাতা হিসাব রাখতে কাস্টমার যোগ করুন।"
        override val collectDueBtn = "বাকি আদায়"
        override val callCustomerDesc = "কাস্টমারকে কল করুন"
        override val noPhoneWarning = "এই কাস্টমারের মোবাইল নম্বর দেওয়া নেই।"
        override val customerNameRequired = "কাস্টমারের নাম *"
        override val mobileNumberLabel = "মোবাইল নম্বর"
        override val addressLabel = "ঠিকানা"
        override val previousDueLabel = "পূর্বের বাকি (৳)"
        override val customerLedgerTitle = "কাস্টমার খাতা"
        override val searchSupplierHint = "সাপ্লায়ার বা কোম্পানি খুঁজুন..."
        override val noSuppliersFound = "কোনো সাপ্লায়ার নেই"
        override val noSuppliersSub = "ক্রয় ও বাকি হিসাব রাখতে সাপ্লায়ার যোগ করুন।"
        override val payDueBtn = "বাকি পরিশোধ"
        override val supplierNameRequired = "সাপ্লায়ারের নাম *"
        override val companyNameLabel = "কোম্পানির নাম"
        override val scannerTitleBarcode = "বারকোড স্ক্যান করুন"
        override val scannerTitleQr = "QR কোড স্ক্যান করুন"
        override val scannerTitleBoth = "বারকোড / QR কোড স্ক্যান"
        override val cameraPermissionHint = "স্ক্যান করতে ক্যামেরা পারমিশন দিন অথবা নিচে কোড লিখুন।"
        override val grantCameraPermission = "ক্যামেরা পারমিশন দিন"
        override val manualCodeLabel = "ম্যানুয়াল বারকোড / QR / SKU"
        override val useCodeBtn = "কোড ব্যবহার করুন"
        override val settingsTitle = "সেটিংস ও কাস্টমাইজেশন"
        override val themeAndLanguage = "থিম ও ভাষা"
        override val darkModeLabel = "ডার্ক মোড (ডিপ নেভি)"
        override val languageLabel = "ভাষা (Language)"
        override val accentColorLabel = "থিমের রঙ"
        override val businessProfileLabel = "দোকানের প্রোফাইল"
        override val saveBusinessInfo = "দোকানের তথ্য সেভ করুন"
        override val staffPermissionsLabel = "সেলসম্যান ও স্টাফ ম্যানেজমেন্ট"
        override val cameraSearchOption = "ক্যামেরা ছবি সার্চ"
        override val cameraSearchDesc = "পণ্যের ছবি তুলে ডাটাবেজের পণ্য খুঁজে বের করুন"
        override val capturePhotoToSearch = "ছবি তুলে খুঁজুন"
        override val matchingProductsFound = "ডাটাবেজে পাওয়া সম্ভাব্য পণ্য"
        override val noVisualMatchFound = "ডাটাবেজের ছবির সাথে মিল পাওয়া যায়নি। আবার ছবি তুলুন বা নাম লিখুন।"
        override val analyzingPhoto = "ডাটাবেজের ছবির সাথে মেলানো হচ্ছে..."
        override val takePhotoBtn = "ক্যামেরায় ছবি তুলুন"
        override val pickFromGalleryBtn = "গ্যালারি থেকে ছবি দিন"
        override val addSalesman = "সেলসম্যান যোগ"
        override val salesmanListTitle = "দোকানের সেলসম্যান তালিকা"
        override val salesmanNameReq = "সেলসম্যানের নাম *"
        override val salesmanPhoneReq = "সেলসম্যানের মোবাইল নম্বর *"
        override val salesmanPassReq = "নতুন পাসওয়ার্ড দিন (৬+ অক্ষর) *"
        override val createSalesmanBtn = "সেলসম্যান অ্যাকাউন্ট তৈরি করুন"
        override val salesmanCreatedMsg = "সেলসম্যান যুক্ত হয়েছে! এখন মোবাইল নম্বর ও পাসওয়ার্ড দিয়ে লগইন করতে পারবে।"
        override val noSalesmenYet = "এখনো কোনো সেলসম্যান যোগ করা হয়নি"
        override val removeSalesman = "সরান"
        override val profitLabel = "মোট লাভ"
        override val lossLabel = "মোট লস"
        override val profitOrLossTitle = "লাভ / লস হিসাব"
        override val totalStockTitle = "বর্তমান স্টক"
        override val totalStockValueTitle = "মোট স্টক মূল্য"
        override val shopStockValuationTitle = "দোকানে বর্তমান স্টক (টাকা)"
        override val costStockValueLabel = "ক্রয়মূল্যে স্টক"
        override val sellingStockValueLabel = "বিক্রয়মূল্যে স্টক"
        override val totalStockQtyLabel = "মোট পিস"
        override val tapForStockValuation = "পণ্যভিত্তিক স্টক মূল্য দেখতে ট্যাপ করুন"
        override val tapToViewStock = "সব পণ্য ও স্টক দেখতে ট্যাপ করুন"
        override val availableStockList = "দোকানে বর্তমান স্টক পণ্য"
        override val allBrands = "সব ব্র্যান্ড"
        override val categoryStockSummary = "এই ক্যাটাগরির মোট স্টক"
        override val purchasePriceHiddenHint = "ক্রয়মূল্য গোপন আছে"
        override val editItemNameLabel = "পণ্যের নাম (এডিটযোগ্য)"
        override val shopLogoLabel = "দোকানের লোগো"
        override val uploadShopLogoBtn = "দোকানের লোগো দিন"
        override val changeShopLogoBtn = "লোগো পরিবর্তন করুন"
        override val cashMemoTitle = "ক্যাশ মেমো / ইনভয়েস"
        override val customerSigLabel = "ক্রেতার স্বাক্ষর"
        override val sellerSigLabel = "বিক্রেতার স্বাক্ষর"
        override val slNoLabel = "নং"
        override val unitPriceColLabel = "দর"
        override val qtyColLabel = "পিস"
        override val msgProductSaved = "পণ্য সফলভাবে সেভ হয়েছে"
        override val msgCustomerSaved = "কাস্টমার সফলভাবে যুক্ত হয়েছে"
        override val msgSupplierSaved = "সাপ্লায়ার সফলভাবে যুক্ত হয়েছে"
        override val msgExpenseSaved = "দৈনিক খরচ সেভ হয়েছে"
        override val msgIncomeSaved = "আয় সেভ হয়েছে"
        override val msgPaymentSaved = "পেমেন্ট সেভ হয়েছে"
        override val msgStockUpdated = "স্টক আপডেট হয়েছে"
        override val msgPurchaseSaved = "ক্রয় সম্পন্ন ও স্টক যুক্ত হয়েছে"
        override val addManualSaleBtn = "হাতে বিক্রি যোগ"
        override val addNewDueBtn = "নতুন বাকি যোগ"
        override val manualSaleDialogTitle = "হাতে বিক্রি যোগ করুন (ম্যানুয়াল)"
        override val manualSaleAmountHint = "বিক্রির পরিমাণ (৳) *"
        override val manualSaleNoteHint = "বিক্রির বিবরণ / নোট (ঐচ্ছিক)"
        override val manualSaleDefaultItem = "ম্যানুয়াল বিক্রি"
        override val addNewDueDialogTitle = "নতুন বাকি যোগ করুন"
        override val newDueAmountHint = "বাকির পরিমাণ (৳) *"
        override val existingCustomerLabel = "পুরোনো কাস্টমার"
        override val newCustomerLabel = "নতুন কাস্টমার"
        override val msgManualSaleSaved = "ম্যানুয়াল বিক্রি সফলভাবে যুক্ত হয়েছে"
        override val msgDueAdded = "নতুন বাকি হিসাব সফলভাবে যুক্ত হয়েছে"
        override val thisMonthProductEntryLabel = "এই মাসে প্রোডাক্ট এন্ট্রি"
        override val thisMonthTotalPrefix = "এই মাসে মোট"
        override val dailyStatementTitle = "দৈনিক স্টেটমেন্ট ও রিপোর্ট"
        override val homeOverviewTitle = "দৈনিক ব্যবসার হিসাব"
        override val dailyExpenseSectionTitle = "দৈনিক খরচ ও স্টেটমেন্ট"
    }

    fun of(languageCode: String): AppStrings = if (languageCode == "bn") bn else en
}
