package com.example.ui.viewmodel

import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.config.PreferencesManager
import com.example.core.config.SupabaseConfig
import com.example.core.config.UserPreferences
import com.example.core.model.*
import com.example.core.network.SupabaseClient
import com.example.core.util.CurrencyFormatter
import com.example.core.util.DateUtils
import com.example.core.util.L10n
import com.example.data.offline.HisabSyncEngine
import com.example.data.offline.OfflineAccountSnapshot
import com.example.data.offline.OfflineBusinessSnapshot
import com.example.data.offline.OfflineSyncStore
import com.example.data.offline.PendingPurchaseItemPayload
import com.example.data.offline.PendingSaleItemPayload
import com.example.data.offline.PendingSyncOp
import com.example.data.repository.HisabNexaRepository
import com.example.ui.theme.AccentPreset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID

enum class AuthGateState {
    LOADING,
    UNAUTHENTICATED,
    NEEDS_BUSINESS_SETUP,
    SUBSCRIPTION_GATE,
    READY
}

data class RoleCapabilities(
    val roleId: String = "sales_staff",
    val canViewPurchasePrice: Boolean = false,
    val canViewProfit: Boolean = false,
    val canEditSalePrice: Boolean = false,
    val canManagePurchases: Boolean = false,
    val canManageInventory: Boolean = false,
    val canViewFinancialReports: Boolean = false,
    val canManageSettings: Boolean = false,
    val canManageStaff: Boolean = false
)

data class HisabNexaUiState(
    val gateState: AuthGateState = AuthGateState.LOADING,
    val isSupabaseConfigured: Boolean = SupabaseConfig.isConfigured,
    val isBusy: Boolean = false,
    val showAdminPortal: Boolean = false,
    val isAdminInitialized: Boolean? = null,
    val isCheckingAdminStatus: Boolean = false,
    val message: String? = null,
    val error: String? = null,
    val profile: ProfileDto? = null,
    val businesses: List<BusinessDto> = emptyList(),
    val activeBusiness: BusinessDto? = null,
    val appSettings: AppSettingsDto = AppSettingsDto(),
    val capabilities: RoleCapabilities = RoleCapabilities(),
    val dashboard: DashboardSummaryDto = DashboardSummaryDto(),
    val customers: List<CustomerDto> = emptyList(),
    val suppliers: List<SupplierDto> = emptyList(),
    val products: List<ProductDto> = emptyList(),
    val stockMovements: List<StockMovementDto> = emptyList(),
    val sales: List<SaleDto> = emptyList(),
    val purchases: List<PurchaseDto> = emptyList(),
    val invoices: List<InvoiceDto> = emptyList(),
    val salesReturns: List<SaleReturnDto> = emptyList(),
    val expenses: List<ExpenseDto> = emptyList(),
    val incomeList: List<IncomeDto> = emptyList(),
    val payments: List<PaymentDto> = emptyList(),
    val notifications: List<NotificationDto> = emptyList(),
    val members: List<BusinessMemberDto> = emptyList(),
    // Shared Date Filter & Navigation Triggers
    val selectedDateKey: String = DateUtils.todayKey(),
    val openAddProductTrigger: Int = 0,
    val lastCompletedInvoice: InvoiceDto? = null,
    // POS Cart
    val posCart: List<PosCartItem> = emptyList(),
    val selectedCustomer: CustomerDto? = null,
    // Purchase Cart
    val purchaseCart: List<PurchaseCartItem> = emptyList(),
    val selectedSupplier: SupplierDto? = null,
    // Subscription & Super Admin
    val subscriptionRequests: List<SubscriptionRequestDto> = emptyList(),
    val subscriptionHistory: List<SubscriptionHistoryDto> = emptyList(),
    val adminProfiles: List<ProfileDto> = emptyList(),
    val adminBusinesses: List<BusinessDto> = emptyList(),
    val adminAuditLogs: List<AdminAuditLogDto> = emptyList()
)

class HisabNexaViewModel(application: Application) : AndroidViewModel(application) {
    val prefs = PreferencesManager(application)
    private val client = SupabaseClient(prefs)
    val repo = HisabNexaRepository(client, prefs)
    private val offlineStore = OfflineSyncStore(application)
    private val syncEngine = HisabSyncEngine(repo, offlineStore)

    val userPrefs: StateFlow<UserPreferences> = prefs.preferencesFlow.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        UserPreferences()
    )

    private val _uiState = MutableStateFlow(HisabNexaUiState())
    val uiState: StateFlow<HisabNexaUiState> = _uiState.asStateFlow()

    private var connectivityManager: ConnectivityManager? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null

    init {
        registerSilentNetworkSync()
        bootstrapSession()
    }

    private fun registerSilentNetworkSync() {
        runCatching {
            val cm = getApplication<Application>().getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return
            val callback = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    if (_uiState.value.gateState == AuthGateState.READY) {
                        triggerSilentBackgroundSync()
                    }
                }

                override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
                    if (capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                        _uiState.value.gateState == AuthGateState.READY
                    ) {
                        triggerSilentBackgroundSync()
                    }
                }
            }
            val request = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
            cm.registerNetworkCallback(request, callback)
            connectivityManager = cm
            networkCallback = callback
        }
    }

    override fun onCleared() {
        super.onCleared()
        runCatching {
            val cb = networkCallback
            if (cb != null) connectivityManager?.unregisterNetworkCallback(cb)
        }
    }

    fun onAppForegrounded() {
        if (_uiState.value.gateState == AuthGateState.READY) {
            triggerSilentBackgroundSync()
        }
    }

    private fun strings() = L10n.of(userPrefs.value.languageCode)

    private fun nowUtcIso(): String {
        return SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }.format(Date())
    }

    fun clearFeedback() {
        _uiState.update { it.copy(message = null, error = null) }
    }

    fun setSelectedDateKey(dateKey: String) {
        _uiState.update { it.copy(selectedDateKey = dateKey) }
    }

    fun triggerOpenAddProduct() {
        _uiState.update { it.copy(openAddProductTrigger = it.openAddProductTrigger + 1) }
    }

    fun clearLastCompletedInvoice() {
        _uiState.update { it.copy(lastCompletedInvoice = null) }
    }

    fun showMessage(msg: String) {
        _uiState.update { it.copy(message = msg, error = null) }
    }

    fun showError(err: String) {
        _uiState.update { it.copy(error = err, message = null) }
    }

    fun bootstrapSession() {
        viewModelScope.launch {
            val startedAt = System.currentTimeMillis()
            if (!SupabaseConfig.isConfigured) {
                val elapsed = System.currentTimeMillis() - startedAt
                if (elapsed < 1400L) kotlinx.coroutines.delay(1400L - elapsed)
                _uiState.update {
                    it.copy(
                        isSupabaseConfigured = false,
                        gateState = AuthGateState.UNAUTHENTICATED,
                        isBusy = false
                    )
                }
                return@launch
            }
            val currentPrefs = prefs.current()
            val hasStoredSession = currentPrefs.userId.isNotBlank() &&
                (currentPrefs.accessToken.isNotBlank() || currentPrefs.refreshToken.isNotBlank())
            if (!hasStoredSession) {
                val elapsed = System.currentTimeMillis() - startedAt
                if (elapsed < 1400L) kotlinx.coroutines.delay(1400L - elapsed)
                _uiState.update { it.copy(gateState = AuthGateState.UNAUTHENTICATED, isBusy = false) }
                return@launch
            }
            loadAccountContext()
        }
    }

    fun signIn(phone: String, password: String) {
        if (phone.isBlank() || password.isBlank()) {
            showError("Phone number and password are required.")
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, error = null) }
            repo.signInWithPhone(phone, password)
                .onSuccess { loadAccountContext() }
                .onFailure { e ->
                    _uiState.update { it.copy(isBusy = false, error = e.message ?: "Login failed") }
                }
        }
    }

    fun signUp(fullName: String, phone: String, password: String) {
        if (fullName.isBlank() || phone.isBlank() || password.length < 6) {
            showError("Full Name, Phone Number, and Password (6+ chars) are all required.")
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, error = null) }
            repo.signUpWithPhone(fullName, phone, password)
                .onSuccess { loadAccountContext() }
                .onFailure { e ->
                    _uiState.update { it.copy(isBusy = false, error = e.message ?: "Registration failed") }
                }
        }
    }

    fun registerBusiness(name: String, phone: String, address: String) {
        if (name.isBlank() || phone.isBlank()) {
            showError("Business name and phone number are required.")
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            repo.registerBusiness(name, phone, address)
                .onSuccess { loadAccountContext() }
                .onFailure { e -> _uiState.update { it.copy(isBusy = false, error = e.message) } }
        }
    }

    fun openAdminPortal() {
        _uiState.update {
            it.copy(
                showAdminPortal = true,
                isCheckingAdminStatus = true,
                error = null
            )
        }
        refreshAdminInitializationStatus()
    }

    fun closeAdminPortal() {
        _uiState.update { it.copy(showAdminPortal = false, error = null) }
    }

    fun refreshAdminInitializationStatus() {
        viewModelScope.launch {
            _uiState.update { it.copy(isCheckingAdminStatus = true, error = null) }
            repo.isSuperAdminInitialized()
                .onSuccess { initialized ->
                    _uiState.update {
                        it.copy(
                            isAdminInitialized = initialized,
                            isCheckingAdminStatus = false
                        )
                    }
                }
                .onFailure { e ->
                    _uiState.update {
                        it.copy(
                            isCheckingAdminStatus = false,
                            error = e.message ?: "Unable to verify admin setup status."
                        )
                    }
                }
        }
    }

    fun adminFirstTimeSetup(email: String, password: String, confirmPassword: String) {
        if (email.isBlank() || password.isBlank()) {
            showError("Admin email address and password are required.")
            return
        }
        if (password.length < 8) {
            showError("Admin password must be at least 8 characters.")
            return
        }
        if (password != confirmPassword) {
            showError("Passwords do not match.")
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, error = null) }
            repo.adminFirstTimeSetup(email, password)
                .onSuccess {
                    _uiState.update {
                        it.copy(
                            showAdminPortal = false,
                            isAdminInitialized = true,
                            message = "Admin account created securely."
                        )
                    }
                    loadAccountContext()
                }
                .onFailure { e ->
                    val initializedNow = repo.isSuperAdminInitialized().getOrNull()
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            isAdminInitialized = initializedNow ?: it.isAdminInitialized,
                            error = e.message ?: "Admin setup failed"
                        )
                    }
                }
        }
    }

    fun adminSignIn(email: String, password: String) {
        if (email.isBlank() || password.isBlank()) {
            showError("Email address and password are required.")
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, error = null) }
            repo.adminSignIn(email, password)
                .onSuccess {
                    _uiState.update {
                        it.copy(
                            showAdminPortal = false,
                            isAdminInitialized = true
                        )
                    }
                    loadAccountContext()
                }
                .onFailure { e ->
                    _uiState.update { it.copy(isBusy = false, error = e.message ?: "Admin sign in failed") }
                }
        }
    }

    fun logout() {
        viewModelScope.launch {
            repo.logout()
            offlineStore.clearAll()
            _uiState.value = HisabNexaUiState(
                gateState = AuthGateState.UNAUTHENTICATED,
                isSupabaseConfigured = SupabaseConfig.isConfigured
            )
        }
    }

    fun loadAccountContext() {
        viewModelScope.launch {
            val currentPrefs = prefs.current()
            val uid = currentPrefs.userId
            if (uid.isBlank() || (currentPrefs.accessToken.isBlank() && currentPrefs.refreshToken.isBlank())) {
                _uiState.update { it.copy(isBusy = false, gateState = AuthGateState.UNAUTHENTICATED) }
                return@launch
            }

            // 1. Restore cached offline account + business data IMMEDIATELY so user never waits or gets logged out offline
            val cachedAccount = withContext(Dispatchers.IO) { offlineStore.loadAccountSnapshot(uid) }
            if (cachedAccount != null) {
                val isSuperAdmin = cachedAccount.profile.systemRole == "super_admin"
                val scopedBusinesses = if (isSuperAdmin) emptyList() else cachedAccount.businesses
                val activeBiz = scopedBusinesses.firstOrNull { it.id == currentPrefs.activeBusinessId }
                    ?: scopedBusinesses.firstOrNull()
                if (activeBiz != null) prefs.saveActiveBusiness(activeBiz.id)

                val cachedGate = when {
                    isSuperAdmin -> AuthGateState.READY
                    activeBiz == null -> AuthGateState.NEEDS_BUSINESS_SETUP
                    activeBiz.subscriptionStatus != "active" -> AuthGateState.SUBSCRIPTION_GATE
                    else -> AuthGateState.READY
                }
                val isOwner = activeBiz?.ownerId == cachedAccount.profile.id
                val cachedMember = activeBiz?.let { biz ->
                    cachedAccount.membersByBusiness[biz.id]?.firstOrNull { it.userId == cachedAccount.profile.id }
                }
                val cachedCaps = resolveCapabilities(cachedMember, isSuperAdmin || isOwner)
                val cachedBizData = if (activeBiz != null) {
                    withContext(Dispatchers.IO) { offlineStore.loadBusinessSnapshot(activeBiz.id) }
                } else null

                _uiState.update { cur ->
                    val base = cur.copy(
                        isBusy = false,
                        showAdminPortal = false,
                        profile = cachedAccount.profile,
                        businesses = scopedBusinesses,
                        activeBusiness = activeBiz,
                        appSettings = cachedAccount.appSettings,
                        capabilities = cachedCaps,
                        gateState = cachedGate
                    )
                    if (cachedBizData != null) {
                        base.copy(
                            dashboard = cachedBizData.dashboard,
                            customers = cachedBizData.customers,
                            suppliers = cachedBizData.suppliers,
                            products = cachedBizData.products,
                            stockMovements = cachedBizData.stockMovements,
                            sales = cachedBizData.sales,
                            purchases = cachedBizData.purchases,
                            invoices = cachedBizData.invoices,
                            salesReturns = cachedBizData.salesReturns,
                            expenses = cachedBizData.expenses,
                            incomeList = cachedBizData.incomeList,
                            payments = cachedBizData.payments,
                            members = cachedBizData.members
                        )
                    } else base
                }
            } else {
                _uiState.update { it.copy(isBusy = true) }
            }

            // 2. Silently refresh token + sync account context from Supabase in background
            withContext(Dispatchers.IO) { repo.ensureValidSession() }
            repo.ensureProfileAndBusinessContext()
                .onSuccess { (profile, businesses, appSettings) ->
                    val isSuperAdmin = profile.systemRole == "super_admin"
                    if (profile.isSuspended) {
                        repo.logout()
                        offlineStore.clearAll()
                        _uiState.update {
                            it.copy(
                                isBusy = false,
                                gateState = AuthGateState.UNAUTHENTICATED,
                                error = "This account has been suspended."
                            )
                        }
                        return@onSuccess
                    }

                    val scopedBusinesses = if (isSuperAdmin) emptyList() else businesses
                    val savedBizId = prefs.current().activeBusinessId
                    val activeBiz = scopedBusinesses.firstOrNull { it.id == savedBizId } ?: scopedBusinesses.firstOrNull()
                    if (activeBiz != null) prefs.saveActiveBusiness(activeBiz.id)

                    val gate = when {
                        isSuperAdmin -> AuthGateState.READY
                        activeBiz == null -> AuthGateState.NEEDS_BUSINESS_SETUP
                        activeBiz.subscriptionStatus != "active" -> AuthGateState.SUBSCRIPTION_GATE
                        else -> AuthGateState.READY
                    }

                    val membersList = if (activeBiz != null) {
                        runCatching { repo.getBusinessMembers(activeBiz.id) }.getOrNull()
                            ?: cachedAccount?.membersByBusiness?.get(activeBiz.id)
                            ?: emptyList()
                    } else emptyList()
                    val member = membersList.firstOrNull { it.userId == profile.id }
                    val isOwner = activeBiz?.ownerId == profile.id
                    val caps = resolveCapabilities(member, isSuperAdmin || isOwner)

                    val membersMap = (cachedAccount?.membersByBusiness ?: emptyMap()).toMutableMap()
                    if (activeBiz != null) {
                        membersMap[activeBiz.id] = membersList
                    }

                    // Keep any local unsynced activeBusiness profile changes if outbox still has UPDATE_BUSINESS_PROFILE
                    val mergedActiveBiz = if (activeBiz != null &&
                        offlineStore.getOutbox(activeBiz.id).any { it.opType == "UPDATE_BUSINESS_PROFILE" }
                    ) {
                        _uiState.value.activeBusiness ?: activeBiz
                    } else activeBiz

                    withContext(Dispatchers.IO) {
                        offlineStore.saveAccountSnapshot(
                            OfflineAccountSnapshot(
                                userId = profile.id,
                                profile = profile,
                                businesses = scopedBusinesses,
                                appSettings = appSettings,
                                membersByBusiness = membersMap
                            )
                        )
                    }

                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            showAdminPortal = false,
                            profile = profile,
                            businesses = scopedBusinesses,
                            activeBusiness = mergedActiveBiz,
                            appSettings = appSettings,
                            capabilities = caps,
                            gateState = gate
                        )
                    }

                    if (gate == AuthGateState.SUBSCRIPTION_GATE) {
                        refreshSubscriptionData()
                    } else if (gate == AuthGateState.READY) {
                        refreshAllBusinessData()
                    }
                }
                .onFailure { e ->
                    if (cachedAccount != null) {
                        // Stay logged in seamlessly offline! Do not show error or clear session.
                        _uiState.update { it.copy(isBusy = false) }
                    } else {
                        // Even on first login without snapshot, stay logged in unless session was strictly absent
                        val fallbackProfile = ProfileDto(
                            id = uid,
                            fullName = currentPrefs.phone.ifBlank { "HisabNexa User" },
                            mobileNumber = currentPrefs.phone
                        )
                        val fallbackGate = if (currentPrefs.activeBusinessId.isNotBlank()) {
                            AuthGateState.READY
                        } else {
                            AuthGateState.NEEDS_BUSINESS_SETUP
                        }
                        _uiState.update {
                            it.copy(
                                isBusy = false,
                                profile = fallbackProfile,
                                gateState = fallbackGate
                            )
                        }
                    }
                }
        }
    }

    private fun resolveCapabilities(member: BusinessMemberDto?, isSuperAdmin: Boolean): RoleCapabilities {
        if (isSuperAdmin || member?.roleId == "business_owner") {
            return RoleCapabilities(
                roleId = if (isSuperAdmin) "super_admin" else "business_owner",
                canViewPurchasePrice = true,
                canViewProfit = true,
                canEditSalePrice = true,
                canManagePurchases = true,
                canManageInventory = true,
                canViewFinancialReports = true,
                canManageSettings = true,
                canManageStaff = true
            )
        }
        val role = member?.roleId ?: "sales_staff"
        val custom = member?.customPermissions ?: emptyMap()
        fun has(key: String, default: Boolean): Boolean = custom[key] ?: default

        return when (role) {
            "manager" -> RoleCapabilities(
                roleId = role,
                canViewPurchasePrice = has("view_purchase_price", true),
                canViewProfit = has("view_profit", true),
                canEditSalePrice = has("edit_sale_price", true),
                canManagePurchases = has("manage_purchases", true),
                canManageInventory = has("manage_inventory", true),
                canViewFinancialReports = has("view_financial_reports", true),
                canManageSettings = has("manage_business_settings", false),
                canManageStaff = has("manage_staff", false)
            )
            "accountant" -> RoleCapabilities(
                roleId = role,
                canViewPurchasePrice = has("view_purchase_price", true),
                canViewProfit = has("view_profit", true),
                canEditSalePrice = has("edit_sale_price", false),
                canManagePurchases = has("manage_purchases", false),
                canManageInventory = has("manage_inventory", false),
                canViewFinancialReports = has("view_financial_reports", true),
                canManageSettings = false,
                canManageStaff = false
            )
            else -> RoleCapabilities(
                roleId = "sales_staff",
                canViewPurchasePrice = has("view_purchase_price", false),
                canViewProfit = has("view_profit", false),
                canEditSalePrice = has("edit_sale_price", true),
                canManagePurchases = has("manage_purchases", false),
                canManageInventory = has("manage_inventory", false),
                canViewFinancialReports = has("view_financial_reports", false),
                canManageSettings = false,
                canManageStaff = false
            )
        }
    }

    private fun recomputeAndPersistSnapshot(transform: (HisabNexaUiState) -> HisabNexaUiState) {
        lateinit var updatedState: HisabNexaUiState
        _uiState.update { current ->
            val next = transform(current)
            val newDash = OfflineSyncStore.recomputeDashboardSummary(
                sales = next.sales,
                purchases = next.purchases,
                expenses = next.expenses,
                incomeList = next.incomeList,
                customers = next.customers,
                suppliers = next.suppliers,
                products = next.products,
                canViewProfit = next.capabilities.canViewProfit
            )
            updatedState = next.copy(dashboard = newDash)
            updatedState
        }
        val bizId = updatedState.activeBusiness?.id ?: return
        viewModelScope.launch(Dispatchers.IO) {
            offlineStore.saveBusinessSnapshot(
                OfflineBusinessSnapshot(
                    businessId = bizId,
                    dashboard = updatedState.dashboard,
                    customers = updatedState.customers,
                    suppliers = updatedState.suppliers,
                    products = updatedState.products,
                    stockMovements = updatedState.stockMovements,
                    sales = updatedState.sales,
                    purchases = updatedState.purchases,
                    invoices = updatedState.invoices,
                    salesReturns = updatedState.salesReturns,
                    expenses = updatedState.expenses,
                    incomeList = updatedState.incomeList,
                    payments = updatedState.payments,
                    members = updatedState.members
                )
            )
        }
    }

    private fun triggerSilentBackgroundSync() {
        val bizId = _uiState.value.activeBusiness?.id ?: return
        viewModelScope.launch(Dispatchers.IO) {
            val hadPending = offlineStore.hasPendingOps(bizId)
            val outboxEmpty = syncEngine.flushOutboxSilently(bizId)
            if (outboxEmpty && hadPending) {
                pullAndCacheBusinessDataSilently(bizId)
            }
        }
    }

    private suspend fun pullAndCacheBusinessDataSilently(bizId: String) {
        // Double check no new offline ops were queued before overwriting local lists
        if (offlineStore.hasPendingOps(bizId)) return

        val cur = _uiState.value
        val summary = repo.getDashboardSummary(bizId).getOrNull()
        val customers = runCatching { repo.getCustomers(bizId) }.getOrNull()
        val suppliers = runCatching { repo.getSuppliers(bizId) }.getOrNull()
        val products = runCatching { repo.getProductsSecure(bizId) }.getOrNull()
        val movements = runCatching { repo.getStockMovements(bizId) }.getOrNull()
        val sales = runCatching { repo.getSales(bizId) }.getOrNull()
        val purchases = if (cur.capabilities.canManagePurchases) {
            runCatching { repo.getPurchases(bizId) }.getOrNull()
        } else null
        val invoices = runCatching { repo.getInvoices(bizId) }.getOrNull()
        val returns = runCatching { repo.getSalesReturns(bizId) }.getOrNull()
        val expenses = runCatching { repo.getExpenses(bizId) }.getOrNull()
        val income = runCatching { repo.getIncome(bizId) }.getOrNull()
        val payments = runCatching { repo.getPayments(bizId) }.getOrNull()
        val notifications = runCatching { repo.getNotifications() }.getOrNull()
        val members = runCatching { repo.getBusinessMembers(bizId) }.getOrNull()

        // Guard again right before applying so a concurrent offline mutation is never overwritten
        if (offlineStore.hasPendingOps(bizId)) return

        // Only replace fields that succeeded from network; preserve existing cache for any failed call
        var snapshotToSave: OfflineBusinessSnapshot? = null
        _uiState.update { s ->
            val updated = s.copy(
                dashboard = summary ?: s.dashboard,
                customers = customers ?: s.customers,
                suppliers = suppliers ?: s.suppliers,
                products = products ?: s.products,
                stockMovements = movements ?: s.stockMovements,
                sales = sales ?: s.sales,
                purchases = purchases ?: s.purchases,
                invoices = invoices ?: s.invoices,
                salesReturns = returns ?: s.salesReturns,
                expenses = expenses ?: s.expenses,
                incomeList = income ?: s.incomeList,
                payments = payments ?: s.payments,
                notifications = notifications ?: s.notifications,
                members = members ?: s.members
            )
            snapshotToSave = OfflineBusinessSnapshot(
                businessId = bizId,
                dashboard = updated.dashboard,
                customers = updated.customers,
                suppliers = updated.suppliers,
                products = updated.products,
                stockMovements = updated.stockMovements,
                sales = updated.sales,
                purchases = updated.purchases,
                invoices = updated.invoices,
                salesReturns = updated.salesReturns,
                expenses = updated.expenses,
                incomeList = updated.incomeList,
                payments = updated.payments,
                members = updated.members
            )
            updated
        }
        snapshotToSave?.let { offlineStore.saveBusinessSnapshot(it) }
    }

    fun refreshAllBusinessData() {
        val bizId = _uiState.value.activeBusiness?.id
        val isSuperAdmin = _uiState.value.profile?.systemRole == "super_admin"
        viewModelScope.launch(Dispatchers.IO) {
            if (bizId != null) {
                repo.ensureValidSession()
                val outboxEmpty = syncEngine.flushOutboxSilently(bizId)
                if (outboxEmpty) {
                    pullAndCacheBusinessDataSilently(bizId)
                }
            }
            refreshSubscriptionData()
            if (isSuperAdmin) {
                refreshSuperAdminData()
            }
        }
    }

    fun refreshSubscriptionData() {
        viewModelScope.launch {
            val reqs = runCatching { repo.getSubscriptionRequests() }.getOrDefault(emptyList())
            val hist = runCatching { repo.getSubscriptionHistory() }.getOrDefault(emptyList())
            _uiState.update { it.copy(subscriptionRequests = reqs, subscriptionHistory = hist) }
        }
    }

    fun refreshSuperAdminData() {
        viewModelScope.launch {
            val reqs = runCatching { repo.getSubscriptionRequests() }.getOrDefault(emptyList())
            val profiles = runCatching { repo.getAllProfiles() }.getOrDefault(emptyList())
            val businesses = runCatching { repo.getAllBusinesses() }.getOrDefault(emptyList())
            val logs = runCatching { repo.getAuditLogs() }.getOrDefault(emptyList())
            _uiState.update {
                it.copy(
                    subscriptionRequests = reqs,
                    adminProfiles = profiles,
                    adminBusinesses = businesses,
                    adminAuditLogs = logs
                )
            }
        }
    }

    // Theme & Language Preferences
    fun toggleDarkMode(enabled: Boolean) = viewModelScope.launch { prefs.setDarkMode(enabled) }
    fun setAccentPreset(preset: AccentPreset) = viewModelScope.launch { prefs.setAccentPreset(preset) }
    fun setLanguage(code: String) = viewModelScope.launch { prefs.setLanguage(code) }

    suspend fun loadCustomerLedgers(businessId: String, customer: CustomerDto): List<LedgerEntryDto> {
        val resolvedId = offlineStore.resolveAlias(businessId, customer.id) ?: customer.id
        if (!resolvedId.startsWith("local-")) {
            val remote = runCatching { repo.getCustomerLedgers(businessId, resolvedId) }.getOrNull()
            if (remote != null) return remote
        }
        // Offline local ledger fallback constructed from local sales & payments
        val state = _uiState.value
        val saleEntries = state.sales
            .filter { it.customerId == customer.id || it.customerId == resolvedId }
            .map { sale ->
                LedgerEntryDto(
                    id = "led-${sale.id}",
                    businessId = businessId,
                    customerId = customer.id,
                    entryType = "sale",
                    referenceNo = sale.invoiceNumber,
                    debitAmount = sale.grandTotal,
                    creditAmount = sale.paidAmount,
                    balanceAfter = sale.dueAmount,
                    note = "Sale Invoice ${sale.invoiceNumber}",
                    createdAt = sale.createdAt
                )
            }
        val payEntries = state.payments
            .filter { it.partyType == "customer" && (it.customerId == customer.id || it.customerId == resolvedId) }
            .map { pay ->
                LedgerEntryDto(
                    id = "led-${pay.id}",
                    businessId = businessId,
                    customerId = customer.id,
                    entryType = "payment",
                    referenceNo = pay.receiptNumber,
                    debitAmount = 0.0,
                    creditAmount = pay.amount,
                    balanceAfter = customer.currentDue,
                    note = pay.referenceNote.ifBlank { "Due collection" },
                    createdAt = pay.createdAt
                )
            }
        return (saleEntries + payEntries).sortedByDescending { it.createdAt.orEmpty() }
    }

    // Customer & Supplier CRUD (Offline-First + Silent Background Sync)
    fun addCustomer(name: String, phone: String, address: String, openingDue: Double) {
        val bizId = _uiState.value.activeBusiness?.id ?: return
        val trimmedName = name.trim()
        if (trimmedName.isBlank()) return
        val localId = "local-cust-${UUID.randomUUID()}"
        val newCustomer = CustomerDto(
            id = localId,
            businessId = bizId,
            name = trimmedName,
            phone = phone.trim(),
            address = address.trim(),
            openingBalance = openingDue,
            currentDue = openingDue,
            createdAt = nowUtcIso()
        )
        recomputeAndPersistSnapshot { s ->
            s.copy(
                customers = (s.customers + newCustomer).sortedBy { it.name.lowercase() },
                message = strings().msgCustomerSaved
            )
        }
        viewModelScope.launch(Dispatchers.IO) {
            offlineStore.enqueueOp(
                PendingSyncOp(
                    businessId = bizId,
                    opType = "CREATE_CUSTOMER",
                    localId = localId,
                    name = trimmedName,
                    phone = phone.trim(),
                    address = address.trim(),
                    amount = openingDue
                )
            )
            triggerSilentBackgroundSync()
        }
    }

    fun addManualCustomerDue(
        existingCustomer: CustomerDto?,
        newName: String,
        newPhone: String,
        newAddress: String,
        dueAmount: Double,
        note: String
    ) {
        if (dueAmount <= 0.0) return
        val bizId = _uiState.value.activeBusiness?.id ?: return
        if (existingCustomer == null) {
            if (newName.isBlank()) {
                showError(strings().customerNameRequired)
                return
            }
            addCustomer(newName, newPhone, newAddress, dueAmount)
            return
        }
        val resolvedId = offlineStore.resolveAlias(bizId, existingCustomer.id) ?: existingCustomer.id
        val cleanNote = note.trim()
        recomputeAndPersistSnapshot { s ->
            val updatedCustomers = s.customers.map { c ->
                if (c.id == existingCustomer.id || c.id == resolvedId) {
                    val combinedNote = if (cleanNote.isBlank()) c.notes else if (c.notes.isBlank()) cleanNote else "${c.notes}\n$cleanNote"
                    c.copy(currentDue = c.currentDue + dueAmount, notes = combinedNote)
                } else c
            }
            s.copy(
                customers = updatedCustomers,
                message = strings().msgDueAdded
            )
        }
        viewModelScope.launch(Dispatchers.IO) {
            offlineStore.enqueueOp(
                PendingSyncOp(
                    businessId = bizId,
                    opType = "ADD_CUSTOMER_DUE",
                    targetId = resolvedId,
                    amount = dueAmount,
                    note = cleanNote
                )
            )
            triggerSilentBackgroundSync()
        }
    }

    fun addManualSale(
        saleAmount: Double,
        paidAmount: Double,
        customer: CustomerDto?,
        newCustomerName: String,
        newCustomerPhone: String,
        paymentMethod: String,
        note: String,
        saleDateKey: String = _uiState.value.selectedDateKey
    ) {
        val state = _uiState.value
        val activeBiz = state.activeBusiness ?: return
        val bizId = activeBiz.id
        val grandTotal = saleAmount.coerceAtLeast(0.0)
        if (grandTotal <= 0.0) return

        val safePaid = paidAmount.coerceIn(0.0, grandTotal)
        val dueAmount = (grandTotal - safePaid).coerceAtLeast(0.0)
        val saleDateIso = DateUtils.toSaleTimestampOrNullIfToday(saleDateKey) ?: nowUtcIso()

        val trimmedNewName = newCustomerName.trim()
        val trimmedNewPhone = newCustomerPhone.trim()
        val shouldCreateNewCustomer = customer == null && trimmedNewName.isNotBlank() && dueAmount > 0.0
        val newLocalCustId = if (shouldCreateNewCustomer) "local-cust-${UUID.randomUUID()}" else null

        val resolvedCustId = customer?.id?.let { offlineStore.resolveAlias(bizId, it) ?: it } ?: newLocalCustId
        val resolvedName = customer?.name ?: trimmedNewName.ifBlank { strings().walkInCustomer }
        val resolvedPhone = customer?.phone ?: trimmedNewPhone

        val localSaleId = "local-sale-${UUID.randomUUID()}"
        val localInvoiceId = "local-inv-${UUID.randomUUID()}"
        val dateStamp = SimpleDateFormat("yyMMdd", Locale.US).format(Date())
        val invSuffix = UUID.randomUUID().toString().replace("-", "").take(5).uppercase()
        val invNo = "HN-$dateStamp-$invSuffix"
        val lineLabel = note.trim().ifBlank { strings().manualSaleDefaultItem }

        val localSale = SaleDto(
            id = localSaleId,
            businessId = bizId,
            customerId = resolvedCustId,
            customerName = resolvedName,
            customerPhone = resolvedPhone,
            invoiceNumber = invNo,
            subtotal = grandTotal,
            overallDiscount = 0.0,
            vatAmount = 0.0,
            grandTotal = grandTotal,
            paidAmount = safePaid,
            dueAmount = dueAmount,
            costOfGoodsSold = if (state.capabilities.canViewProfit) 0.0 else null,
            totalProfit = if (state.capabilities.canViewProfit) grandTotal else null,
            paymentMethod = paymentMethod,
            status = "completed",
            createdAt = saleDateIso
        )

        val localInvoice = InvoiceDto(
            id = localInvoiceId,
            businessId = bizId,
            saleId = localSaleId,
            invoiceNumber = invNo,
            businessName = activeBiz.name,
            businessAddress = activeBiz.address,
            businessPhone = activeBiz.phone,
            businessLogoUrl = activeBiz.logoUrl,
            customerName = resolvedName,
            customerPhone = resolvedPhone,
            itemsSnapshot = listOf(
                InvoiceLineItemDto(
                    productName = lineLabel,
                    quantity = 1.0,
                    unit = "Pcs",
                    unitPrice = grandTotal,
                    discount = 0.0,
                    lineTotal = grandTotal
                )
            ),
            subtotal = grandTotal,
            discountTotal = 0.0,
            vatAmount = 0.0,
            grandTotal = grandTotal,
            paidAmount = safePaid,
            dueAmount = dueAmount,
            paymentMethod = paymentMethod,
            issuedAt = saleDateIso
        )

        recomputeAndPersistSnapshot { s ->
            val updatedCustomers = when {
                shouldCreateNewCustomer && newLocalCustId != null -> {
                    val createdCust = CustomerDto(
                        id = newLocalCustId,
                        businessId = bizId,
                        name = trimmedNewName,
                        phone = trimmedNewPhone,
                        address = "",
                        openingBalance = 0.0,
                        currentDue = dueAmount,
                        createdAt = saleDateIso
                    )
                    (s.customers + createdCust).sortedBy { it.name.lowercase() }
                }
                resolvedCustId != null && dueAmount > 0.0 -> {
                    s.customers.map { c ->
                        if (c.id == customer?.id || c.id == resolvedCustId) {
                            c.copy(currentDue = c.currentDue + dueAmount)
                        } else c
                    }
                }
                else -> s.customers
            }

            val newPayments = if (safePaid > 0.0) {
                listOf(
                    PaymentDto(
                        id = "local-pay-${UUID.randomUUID()}",
                        businessId = bizId,
                        partyType = "customer",
                        customerId = resolvedCustId,
                        partyName = resolvedName,
                        direction = "in",
                        amount = safePaid,
                        paymentMethod = paymentMethod,
                        receiptNumber = "RCP-$invNo",
                        referenceNote = lineLabel,
                        createdAt = saleDateIso
                    )
                ) + s.payments
            } else s.payments

            s.copy(
                customers = updatedCustomers,
                sales = listOf(localSale) + s.sales,
                invoices = listOf(localInvoice) + s.invoices,
                payments = newPayments,
                message = strings().msgManualSaleSaved
            )
        }

        viewModelScope.launch(Dispatchers.IO) {
            if (shouldCreateNewCustomer && newLocalCustId != null) {
                offlineStore.enqueueOp(
                    PendingSyncOp(
                        businessId = bizId,
                        opType = "CREATE_CUSTOMER",
                        localId = newLocalCustId,
                        name = trimmedNewName,
                        phone = trimmedNewPhone,
                        address = "",
                        amount = 0.0
                    )
                )
            }
            offlineStore.enqueueOp(
                PendingSyncOp(
                    businessId = bizId,
                    opType = "CREATE_MANUAL_SALE",
                    localId = localSaleId,
                    secondaryLocalId = localInvoiceId,
                    referenceNo = invNo,
                    customerId = resolvedCustId,
                    partyName = resolvedName,
                    partyPhone = resolvedPhone,
                    amount = grandTotal,
                    discount = 0.0,
                    paidAmount = safePaid,
                    paymentMethod = paymentMethod,
                    note = lineLabel,
                    saleDateIso = saleDateIso
                )
            )
            triggerSilentBackgroundSync()
        }
    }

    fun deleteCustomer(id: String) {
        val bizId = _uiState.value.activeBusiness?.id ?: return
        val resolvedId = offlineStore.resolveAlias(bizId, id) ?: id
        recomputeAndPersistSnapshot { s ->
            s.copy(
                customers = s.customers.filterNot { it.id == id || it.id == resolvedId },
                message = if (userPrefs.value.languageCode == "bn") "কাস্টমার মুছে ফেলা হয়েছে" else "Customer deleted"
            )
        }
        viewModelScope.launch(Dispatchers.IO) {
            offlineStore.enqueueOp(
                PendingSyncOp(
                    businessId = bizId,
                    opType = "DELETE_CUSTOMER",
                    targetId = resolvedId
                )
            )
            triggerSilentBackgroundSync()
        }
    }

    fun addSupplier(name: String, phone: String, company: String, address: String, openingDue: Double) {
        val bizId = _uiState.value.activeBusiness?.id ?: return
        val trimmedName = name.trim()
        if (trimmedName.isBlank()) return
        val localId = "local-sup-${UUID.randomUUID()}"
        val newSupplier = SupplierDto(
            id = localId,
            businessId = bizId,
            name = trimmedName,
            phone = phone.trim(),
            companyName = company.trim(),
            address = address.trim(),
            openingBalance = openingDue,
            currentDue = openingDue,
            createdAt = nowUtcIso()
        )
        recomputeAndPersistSnapshot { s ->
            s.copy(
                suppliers = (s.suppliers + newSupplier).sortedBy { it.name.lowercase() },
                message = strings().msgSupplierSaved
            )
        }
        viewModelScope.launch(Dispatchers.IO) {
            offlineStore.enqueueOp(
                PendingSyncOp(
                    businessId = bizId,
                    opType = "CREATE_SUPPLIER",
                    localId = localId,
                    name = trimmedName,
                    phone = phone.trim(),
                    company = company.trim(),
                    address = address.trim(),
                    amount = openingDue
                )
            )
            triggerSilentBackgroundSync()
        }
    }

    fun deleteSupplier(id: String) {
        val bizId = _uiState.value.activeBusiness?.id ?: return
        val resolvedId = offlineStore.resolveAlias(bizId, id) ?: id
        recomputeAndPersistSnapshot { s ->
            s.copy(
                suppliers = s.suppliers.filterNot { it.id == id || it.id == resolvedId },
                message = if (userPrefs.value.languageCode == "bn") "সাপ্লায়ার মুছে ফেলা হয়েছে" else "Supplier deleted"
            )
        }
        viewModelScope.launch(Dispatchers.IO) {
            offlineStore.enqueueOp(
                PendingSyncOp(
                    businessId = bizId,
                    opType = "DELETE_SUPPLIER",
                    targetId = resolvedId
                )
            )
            triggerSilentBackgroundSync()
        }
    }

    // Products & Inventory (Offline-First + Silent Background Sync)
    fun saveProduct(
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
        description: String,
        imageUri: Uri?
    ) {
        val bizId = _uiState.value.activeBusiness?.id ?: return
        viewModelScope.launch {
            val localFilePath = if (imageUri != null) {
                withContext(Dispatchers.IO) { offlineStore.copyUriToOfflineMedia(imageUri) }
            } else null
            val localImageUrl = localFilePath?.let { Uri.fromFile(File(it)).toString() }

            val localId = "local-prod-${UUID.randomUUID()}"
            val finalSku = sku.ifBlank { "SKU-${System.currentTimeMillis().toString().takeLast(6)}" }
            val finalBarcode = barcode.ifBlank { System.currentTimeMillis().toString() }
            val finalQr = qrCode.ifBlank { "HN-${UUID.randomUUID().toString().take(8).uppercase()}" }
            val finalCat = category.ifBlank { "General" }
            val finalUnit = unit.ifBlank { "Pcs" }

            val newProd = ProductDto(
                id = localId,
                businessId = bizId,
                categoryName = finalCat,
                name = name.trim(),
                description = description,
                imageUrl = localImageUrl,
                sku = finalSku,
                barcode = finalBarcode,
                qrCode = finalQr,
                purchasePrice = if (_uiState.value.capabilities.canViewPurchasePrice) purchasePrice else null,
                sellingPrice = sellingPrice,
                stockQuantity = stockQuantity,
                unit = finalUnit,
                minStock = minStock,
                status = "active",
                canViewPurchasePrice = _uiState.value.capabilities.canViewPurchasePrice,
                createdAt = nowUtcIso()
            )

            recomputeAndPersistSnapshot { s ->
                s.copy(
                    products = listOf(newProd) + s.products,
                    message = strings().msgProductSaved
                )
            }

            withContext(Dispatchers.IO) {
                offlineStore.enqueueOp(
                    PendingSyncOp(
                        businessId = bizId,
                        opType = "CREATE_PRODUCT",
                        localId = localId,
                        name = name.trim(),
                        category = finalCat,
                        sku = finalSku,
                        barcode = finalBarcode,
                        qrCode = finalQr,
                        purchasePrice = purchasePrice,
                        sellingPrice = sellingPrice,
                        quantity = stockQuantity,
                        unit = finalUnit,
                        minStock = minStock,
                        localFilePath = localFilePath,
                        description = description
                    )
                )
                triggerSilentBackgroundSync()
            }
        }
    }

    fun deleteProduct(productId: String) {
        val bizId = _uiState.value.activeBusiness?.id ?: return
        val resolvedId = offlineStore.resolveAlias(bizId, productId) ?: productId
        recomputeAndPersistSnapshot { s ->
            s.copy(
                products = s.products.filterNot { it.id == productId || it.id == resolvedId },
                posCart = s.posCart.filterNot { it.product.id == productId || it.product.id == resolvedId },
                purchaseCart = s.purchaseCart.filterNot { it.product.id == productId || it.product.id == resolvedId },
                message = if (userPrefs.value.languageCode == "bn") "পণ্য মুছে ফেলা হয়েছে" else "Product deleted"
            )
        }
        viewModelScope.launch(Dispatchers.IO) {
            offlineStore.enqueueOp(
                PendingSyncOp(
                    businessId = bizId,
                    opType = "DELETE_PRODUCT",
                    targetId = resolvedId
                )
            )
            triggerSilentBackgroundSync()
        }
    }

    fun adjustStock(productId: String, type: String, delta: Double, note: String) {
        val bizId = _uiState.value.activeBusiness?.id ?: return
        val resolvedProdId = offlineStore.resolveAlias(bizId, productId) ?: productId
        val nowIso = nowUtcIso()
        recomputeAndPersistSnapshot { s ->
            var stockAfter = 0.0
            val updatedProducts = s.products.map { p ->
                if (p.id == productId || p.id == resolvedProdId) {
                    val ns = (p.stockQuantity + delta).coerceAtLeast(0.0)
                    stockAfter = ns
                    p.copy(stockQuantity = ns)
                } else p
            }
            val mv = StockMovementDto(
                id = "local-mv-${UUID.randomUUID()}",
                businessId = bizId,
                productId = resolvedProdId,
                movementType = type,
                quantityDelta = delta,
                stockAfter = stockAfter,
                note = note,
                createdAt = nowIso
            )
            s.copy(
                products = updatedProducts,
                stockMovements = listOf(mv) + s.stockMovements,
                message = strings().msgStockUpdated
            )
        }
        viewModelScope.launch(Dispatchers.IO) {
            offlineStore.enqueueOp(
                PendingSyncOp(
                    businessId = bizId,
                    opType = "ADJUST_STOCK",
                    targetId = resolvedProdId,
                    movementType = type,
                    quantity = delta,
                    note = note
                )
            )
            triggerSilentBackgroundSync()
        }
    }

    // POS Cart Operations
    fun addToPosCart(product: ProductDto) {
        _uiState.update { state ->
            val existing = state.posCart.indexOfFirst { it.product.id == product.id }
            val updated = if (existing >= 0) {
                state.posCart.toMutableList().apply {
                    val cur = this[existing]
                    this[existing] = cur.copy(quantity = cur.quantity + 1)
                }
            } else {
                state.posCart + PosCartItem(product = product, quantity = 1.0, unitPrice = product.sellingPrice)
            }
            state.copy(posCart = updated)
        }
    }

    fun updatePosCartItem(
        productId: String,
        quantity: Double,
        unitPrice: Double,
        discount: Double,
        customName: String? = null
    ) {
        _uiState.update { state ->
            val updated = if (quantity <= 0) {
                state.posCart.filterNot { it.product.id == productId }
            } else {
                state.posCart.map {
                    if (it.product.id == productId) {
                        val allowedPrice = if (state.capabilities.canEditSalePrice) unitPrice else it.product.sellingPrice
                        it.copy(
                            quantity = quantity,
                            unitPrice = allowedPrice,
                            discountAmount = discount,
                            customName = customName ?: it.customName
                        )
                    } else it
                }
            }
            state.copy(posCart = updated)
        }
    }

    fun selectPosCustomer(customer: CustomerDto?) {
        _uiState.update { it.copy(selectedCustomer = customer) }
    }

    fun completePosSale(
        walkInName: String,
        walkInPhone: String,
        overallDiscount: Double,
        vatPercent: Double,
        paidAmount: Double,
        paymentMethod: String,
        notes: String,
        saleDateKey: String = _uiState.value.selectedDateKey,
        onInvoiceReady: (InvoiceDto?) -> Unit
    ) {
        val state = _uiState.value
        val activeBiz = state.activeBusiness
        if (activeBiz == null) {
            showError("No active business profile loaded.")
            return
        }
        val bizId = activeBiz.id
        if (state.posCart.isEmpty()) {
            showError(strings().emptyCartHint)
            return
        }

        val cartSnapshot = state.posCart
        val cust = state.selectedCustomer
        val resolvedCustId = cust?.id?.let { offlineStore.resolveAlias(bizId, it) ?: it }
        val resolvedName = cust?.name ?: walkInName.trim().ifBlank { "Walk-in Customer" }
        val resolvedPhone = cust?.phone ?: walkInPhone.trim()
        val saleDateIso = DateUtils.toSaleTimestampOrNullIfToday(saleDateKey) ?: nowUtcIso()

        val subtotal = cartSnapshot.sumOf { it.quantity * it.unitPrice }
        val itemDiscTotal = cartSnapshot.sumOf { it.discountAmount }
        val netBeforeVat = (subtotal - itemDiscTotal - overallDiscount).coerceAtLeast(0.0)
        val vatAmount = CurrencyFormatter.round2(netBeforeVat * (vatPercent / 100.0))
        val grandTotal = (netBeforeVat + vatAmount).coerceAtLeast(0.0)
        val dueAmount = (grandTotal - paidAmount).coerceAtLeast(0.0)
        val cogs = cartSnapshot.sumOf { it.quantity * (it.product.purchasePrice ?: 0.0) }
        val totalProfit = (grandTotal - vatAmount) - cogs

        val localSaleId = "local-sale-${UUID.randomUUID()}"
        val localInvoiceId = "local-inv-${UUID.randomUUID()}"
        val dateStamp = SimpleDateFormat("yyMMdd", Locale.US).format(Date())
        val invSuffix = UUID.randomUUID().toString().replace("-", "").take(5).uppercase()
        val invNo = "HN-$dateStamp-$invSuffix"

        val localSale = SaleDto(
            id = localSaleId,
            businessId = bizId,
            customerId = resolvedCustId,
            customerName = resolvedName,
            customerPhone = resolvedPhone,
            invoiceNumber = invNo,
            subtotal = subtotal,
            overallDiscount = overallDiscount,
            vatAmount = vatAmount,
            grandTotal = grandTotal,
            paidAmount = paidAmount,
            dueAmount = dueAmount,
            costOfGoodsSold = if (state.capabilities.canViewProfit) cogs else null,
            totalProfit = if (state.capabilities.canViewProfit) totalProfit else null,
            paymentMethod = paymentMethod,
            status = "completed",
            createdAt = saleDateIso
        )

        val localInvoice = InvoiceDto(
            id = localInvoiceId,
            businessId = bizId,
            saleId = localSaleId,
            invoiceNumber = invNo,
            businessName = activeBiz.name,
            businessAddress = activeBiz.address,
            businessPhone = activeBiz.phone,
            businessLogoUrl = activeBiz.logoUrl,
            customerName = resolvedName,
            customerPhone = resolvedPhone,
            itemsSnapshot = cartSnapshot.map {
                InvoiceLineItemDto(
                    productName = it.customName.ifBlank { it.product.name },
                    quantity = it.quantity,
                    unit = it.product.unit,
                    unitPrice = it.unitPrice,
                    discount = it.discountAmount,
                    lineTotal = it.lineTotal
                )
            },
            subtotal = subtotal,
            discountTotal = itemDiscTotal + overallDiscount,
            vatAmount = vatAmount,
            grandTotal = grandTotal,
            paidAmount = paidAmount,
            dueAmount = dueAmount,
            paymentMethod = paymentMethod,
            issuedAt = saleDateIso
        )

        val qtyDeductedByProdId = mutableMapOf<String, Double>()
        cartSnapshot.forEach { item ->
            val pid = offlineStore.resolveAlias(bizId, item.product.id) ?: item.product.id
            qtyDeductedByProdId[pid] = (qtyDeductedByProdId[pid] ?: 0.0) + item.quantity
        }

        recomputeAndPersistSnapshot { s ->
            val newMovements = mutableListOf<StockMovementDto>()
            val updatedProducts = s.products.map { p ->
                val resolvedP = offlineStore.resolveAlias(bizId, p.id) ?: p.id
                val ded = qtyDeductedByProdId[resolvedP] ?: qtyDeductedByProdId[p.id] ?: 0.0
                if (ded > 0.0) {
                    val after = (p.stockQuantity - ded).coerceAtLeast(0.0)
                    newMovements.add(
                        StockMovementDto(
                            id = "local-mv-${UUID.randomUUID()}",
                            businessId = bizId,
                            productId = resolvedP,
                            movementType = "sale",
                            quantityDelta = -ded,
                            stockAfter = after,
                            note = "Invoice $invNo",
                            createdAt = saleDateIso
                        )
                    )
                    p.copy(stockQuantity = after)
                } else p
            }

            val updatedCustomers = if (resolvedCustId != null && dueAmount > 0.0) {
                s.customers.map { c ->
                    if (c.id == cust.id || c.id == resolvedCustId) {
                        c.copy(currentDue = c.currentDue + dueAmount)
                    } else c
                }
            } else s.customers

            val newPayments = if (paidAmount > 0.0) {
                listOf(
                    PaymentDto(
                        id = "local-pay-${UUID.randomUUID()}",
                        businessId = bizId,
                        partyType = "customer",
                        customerId = resolvedCustId,
                        partyName = resolvedName,
                        direction = "in",
                        amount = paidAmount,
                        paymentMethod = paymentMethod,
                        receiptNumber = "RCP-$invNo",
                        referenceNote = "Sale payment",
                        createdAt = saleDateIso
                    )
                ) + s.payments
            } else s.payments

            s.copy(
                isBusy = false,
                posCart = emptyList(),
                selectedCustomer = null,
                products = updatedProducts,
                customers = updatedCustomers,
                sales = listOf(localSale) + s.sales,
                invoices = listOf(localInvoice) + s.invoices,
                stockMovements = newMovements + s.stockMovements,
                payments = newPayments,
                lastCompletedInvoice = localInvoice,
                message = strings().saleCompletedSuccess
            )
        }

        onInvoiceReady(localInvoice)

        viewModelScope.launch(Dispatchers.IO) {
            offlineStore.enqueueOp(
                PendingSyncOp(
                    businessId = bizId,
                    opType = "CREATE_SALE",
                    localId = localSaleId,
                    secondaryLocalId = localInvoiceId,
                    referenceNo = invNo,
                    customerId = resolvedCustId,
                    partyName = resolvedName,
                    partyPhone = resolvedPhone,
                    saleItems = cartSnapshot.map { item ->
                        val pid = offlineStore.resolveAlias(bizId, item.product.id) ?: item.product.id
                        PendingSaleItemPayload(
                            productId = pid,
                            customName = item.customName.trim(),
                            quantity = item.quantity,
                            unitPrice = item.unitPrice,
                            discountAmount = item.discountAmount
                        )
                    },
                    discount = overallDiscount,
                    vatPercent = vatPercent,
                    paidAmount = paidAmount,
                    paymentMethod = paymentMethod,
                    note = notes,
                    saleDateIso = saleDateIso
                )
            )
            triggerSilentBackgroundSync()
        }
    }

    // Purchase Cart Operations
    fun addToPurchaseCart(product: ProductDto) {
        _uiState.update { state ->
            val idx = state.purchaseCart.indexOfFirst { it.product.id == product.id }
            val updated = if (idx >= 0) {
                state.purchaseCart.toMutableList().apply {
                    this[idx] = this[idx].copy(quantity = this[idx].quantity + 1)
                }
            } else {
                state.purchaseCart + PurchaseCartItem(product = product, quantity = 1.0, purchasePrice = product.purchasePrice ?: 0.0)
            }
            state.copy(purchaseCart = updated)
        }
    }

    fun updatePurchaseCartItem(productId: String, qty: Double, cost: Double) {
        _uiState.update { state ->
            val updated = if (qty <= 0) {
                state.purchaseCart.filterNot { it.product.id == productId }
            } else {
                state.purchaseCart.map {
                    if (it.product.id == productId) it.copy(quantity = qty, purchasePrice = cost) else it
                }
            }
            state.copy(purchaseCart = updated)
        }
    }

    fun completePurchase(supplier: SupplierDto?, discount: Double, paid: Double, method: String, notes: String) {
        val state = _uiState.value
        val bizId = state.activeBusiness?.id ?: return
        if (state.purchaseCart.isEmpty()) {
            showError("Add products to purchase.")
            return
        }
        val cartSnapshot = state.purchaseCart
        val resolvedSupId = supplier?.id?.let { offlineStore.resolveAlias(bizId, it) ?: it }
        val supName = supplier?.name ?: "General Supplier"
        val supPhone = supplier?.phone.orEmpty()
        val nowIso = nowUtcIso()

        val subtotal = cartSnapshot.sumOf { it.quantity * it.purchasePrice }
        val grandTotal = (subtotal - discount).coerceAtLeast(0.0)
        val dueAmount = (grandTotal - paid).coerceAtLeast(0.0)
        val localPurId = "local-pur-${UUID.randomUUID()}"
        val purNo = "PUR-${SimpleDateFormat("yyMMdd", Locale.US).format(Date())}-${UUID.randomUUID().toString().take(5).uppercase()}"

        val localPurchase = PurchaseDto(
            id = localPurId,
            businessId = bizId,
            supplierId = resolvedSupId,
            supplierName = supName,
            supplierPhone = supPhone,
            purchaseNumber = purNo,
            subtotal = subtotal,
            discountAmount = discount,
            grandTotal = grandTotal,
            paidAmount = paid,
            dueAmount = dueAmount,
            paymentMethod = method,
            status = "completed",
            createdAt = nowIso
        )

        val addByProdId = mutableMapOf<String, Pair<Double, Double>>()
        cartSnapshot.forEach { item ->
            val pid = offlineStore.resolveAlias(bizId, item.product.id) ?: item.product.id
            val prevQty = addByProdId[pid]?.first ?: 0.0
            addByProdId[pid] = (prevQty + item.quantity) to item.purchasePrice
        }

        recomputeAndPersistSnapshot { s ->
            val newMovements = mutableListOf<StockMovementDto>()
            val updatedProducts = s.products.map { p ->
                val resolvedP = offlineStore.resolveAlias(bizId, p.id) ?: p.id
                val entry = addByProdId[resolvedP] ?: addByProdId[p.id]
                if (entry != null) {
                    val after = p.stockQuantity + entry.first
                    newMovements.add(
                        StockMovementDto(
                            id = "local-mv-${UUID.randomUUID()}",
                            businessId = bizId,
                            productId = resolvedP,
                            movementType = "purchase",
                            quantityDelta = entry.first,
                            stockAfter = after,
                            note = "Purchase $purNo",
                            createdAt = nowIso
                        )
                    )
                    p.copy(stockQuantity = after, purchasePrice = entry.second)
                } else p
            }

            val updatedSuppliers = if (resolvedSupId != null && dueAmount > 0.0) {
                s.suppliers.map { sup ->
                    if (sup.id == supplier.id || sup.id == resolvedSupId) {
                        sup.copy(currentDue = sup.currentDue + dueAmount)
                    } else sup
                }
            } else s.suppliers

            val newPayments = if (paid > 0.0) {
                listOf(
                    PaymentDto(
                        id = "local-pay-${UUID.randomUUID()}",
                        businessId = bizId,
                        partyType = "supplier",
                        supplierId = resolvedSupId,
                        partyName = supName,
                        direction = "out",
                        amount = paid,
                        paymentMethod = method,
                        receiptNumber = "PAY-$purNo",
                        referenceNote = "Supplier purchase payment",
                        createdAt = nowIso
                    )
                ) + s.payments
            } else s.payments

            s.copy(
                isBusy = false,
                purchaseCart = emptyList(),
                products = updatedProducts,
                suppliers = updatedSuppliers,
                purchases = listOf(localPurchase) + s.purchases,
                stockMovements = newMovements + s.stockMovements,
                payments = newPayments,
                message = strings().msgPurchaseSaved
            )
        }

        viewModelScope.launch(Dispatchers.IO) {
            offlineStore.enqueueOp(
                PendingSyncOp(
                    businessId = bizId,
                    opType = "CREATE_PURCHASE",
                    localId = localPurId,
                    referenceNo = purNo,
                    supplierId = resolvedSupId,
                    partyName = supName,
                    partyPhone = supPhone,
                    purchaseItems = cartSnapshot.map { item ->
                        val pid = offlineStore.resolveAlias(bizId, item.product.id) ?: item.product.id
                        PendingPurchaseItemPayload(
                            productId = pid,
                            quantity = item.quantity,
                            purchasePrice = item.purchasePrice
                        )
                    },
                    discount = discount,
                    paidAmount = paid,
                    paymentMethod = method,
                    note = notes
                )
            )
            triggerSilentBackgroundSync()
        }
    }

    fun processSaleReturn(saleId: String, productId: String, qty: Double, refund: Double, reason: String) {
        val bizId = _uiState.value.activeBusiness?.id ?: return
        val resolvedSaleId = offlineStore.resolveAlias(bizId, saleId) ?: saleId
        val resolvedProdId = offlineStore.resolveAlias(bizId, productId) ?: productId
        val nowIso = nowUtcIso()
        val retNo = "SR-${UUID.randomUUID().toString().take(5).uppercase()}"

        recomputeAndPersistSnapshot { s ->
            val targetSale = s.sales.firstOrNull { it.id == saleId || it.id == resolvedSaleId }
            val updatedProducts = s.products.map { p ->
                if (p.id == productId || p.id == resolvedProdId) {
                    p.copy(stockQuantity = p.stockQuantity + qty)
                } else p
            }
            val updatedCustomers = if (targetSale?.customerId != null && refund > 0.0) {
                s.customers.map { c ->
                    if (c.id == targetSale.customerId) {
                        c.copy(currentDue = (c.currentDue - refund).coerceAtLeast(0.0))
                    } else c
                }
            } else s.customers

            val newRet = SaleReturnDto(
                id = "local-ret-${UUID.randomUUID()}",
                saleId = resolvedSaleId,
                productId = resolvedProdId,
                returnNumber = retNo,
                quantity = qty,
                refundAmount = refund,
                reason = reason,
                createdAt = nowIso
            )
            s.copy(
                products = updatedProducts,
                customers = updatedCustomers,
                salesReturns = listOf(newRet) + s.salesReturns,
                message = "Return processed & stock restored"
            )
        }
        viewModelScope.launch(Dispatchers.IO) {
            offlineStore.enqueueOp(
                PendingSyncOp(
                    businessId = bizId,
                    opType = "SALE_RETURN",
                    saleId = resolvedSaleId,
                    targetId = resolvedProdId,
                    quantity = qty,
                    amount = refund,
                    note = reason
                )
            )
            triggerSilentBackgroundSync()
        }
    }

    fun addExpense(category: String, amount: Double, date: String, method: String, desc: String) {
        val bizId = _uiState.value.activeBusiness?.id ?: return
        val localId = "local-exp-${UUID.randomUUID()}"
        val newExp = ExpenseDto(
            id = localId,
            businessId = bizId,
            category = category,
            amount = amount,
            expenseDate = date,
            paymentMethod = method,
            description = desc,
            createdAt = nowUtcIso()
        )
        recomputeAndPersistSnapshot { s ->
            s.copy(
                expenses = listOf(newExp) + s.expenses,
                message = strings().msgExpenseSaved
            )
        }
        viewModelScope.launch(Dispatchers.IO) {
            offlineStore.enqueueOp(
                PendingSyncOp(
                    businessId = bizId,
                    opType = "CREATE_EXPENSE",
                    localId = localId,
                    category = category,
                    amount = amount,
                    dateStr = date,
                    paymentMethod = method,
                    note = desc
                )
            )
            triggerSilentBackgroundSync()
        }
    }

    fun addIncome(category: String, amount: Double, date: String, method: String, desc: String) {
        val bizId = _uiState.value.activeBusiness?.id ?: return
        val localId = "local-inc-${UUID.randomUUID()}"
        val newInc = IncomeDto(
            id = localId,
            businessId = bizId,
            category = category,
            amount = amount,
            incomeDate = date,
            paymentMethod = method,
            description = desc,
            createdAt = nowUtcIso()
        )
        recomputeAndPersistSnapshot { s ->
            s.copy(
                incomeList = listOf(newInc) + s.incomeList,
                message = strings().msgIncomeSaved
            )
        }
        viewModelScope.launch(Dispatchers.IO) {
            offlineStore.enqueueOp(
                PendingSyncOp(
                    businessId = bizId,
                    opType = "CREATE_INCOME",
                    localId = localId,
                    category = category,
                    amount = amount,
                    dateStr = date,
                    paymentMethod = method,
                    note = desc
                )
            )
            triggerSilentBackgroundSync()
        }
    }

    fun recordPayment(partyType: String, partyId: String, amount: Double, method: String, note: String) {
        val bizId = _uiState.value.activeBusiness?.id ?: return
        val resolvedPartyId = offlineStore.resolveAlias(bizId, partyId) ?: partyId
        val localId = "local-pay-${UUID.randomUUID()}"
        val rcp = "PMT-${UUID.randomUUID().toString().take(6).uppercase()}"
        val nowIso = nowUtcIso()

        recomputeAndPersistSnapshot { s ->
            val partyName = if (partyType == "customer") {
                s.customers.firstOrNull { it.id == partyId || it.id == resolvedPartyId }?.name.orEmpty()
            } else {
                s.suppliers.firstOrNull { it.id == partyId || it.id == resolvedPartyId }?.name.orEmpty()
            }
            val updatedCustomers = if (partyType == "customer") {
                s.customers.map { c ->
                    if (c.id == partyId || c.id == resolvedPartyId) {
                        c.copy(currentDue = (c.currentDue - amount).coerceAtLeast(0.0))
                    } else c
                }
            } else s.customers

            val updatedSuppliers = if (partyType == "supplier") {
                s.suppliers.map { sup ->
                    if (sup.id == partyId || sup.id == resolvedPartyId) {
                        sup.copy(currentDue = (sup.currentDue - amount).coerceAtLeast(0.0))
                    } else sup
                }
            } else s.suppliers

            val newPayment = PaymentDto(
                id = localId,
                businessId = bizId,
                partyType = partyType,
                customerId = if (partyType == "customer") resolvedPartyId else null,
                supplierId = if (partyType == "supplier") resolvedPartyId else null,
                partyName = partyName,
                direction = if (partyType == "customer") "in" else "out",
                amount = amount,
                paymentMethod = method,
                receiptNumber = rcp,
                referenceNote = note,
                createdAt = nowIso
            )

            s.copy(
                customers = updatedCustomers,
                suppliers = updatedSuppliers,
                payments = listOf(newPayment) + s.payments,
                message = strings().msgPaymentSaved
            )
        }

        viewModelScope.launch(Dispatchers.IO) {
            offlineStore.enqueueOp(
                PendingSyncOp(
                    businessId = bizId,
                    opType = "RECORD_PAYMENT",
                    localId = localId,
                    partyType = partyType,
                    targetId = resolvedPartyId,
                    amount = amount,
                    paymentMethod = method,
                    note = note
                )
            )
            triggerSilentBackgroundSync()
        }
    }

    fun markNotificationRead(id: String) {
        viewModelScope.launch {
            repo.markNotificationRead(id)
            _uiState.update { state ->
                state.copy(notifications = state.notifications.map { if (it.id == id) it.copy(isRead = true) else it })
            }
        }
    }

    fun submitSubscriptionPayment(method: String, senderNumber: String, trxId: String, requestType: String = "new") {
        val bizId = _uiState.value.activeBusiness?.id ?: return
        if (senderNumber.isBlank() || trxId.isBlank()) {
            showError("Enter both Sender Number and Transaction ID.")
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            repo.submitSubscriptionPayment(bizId, method, senderNumber, trxId, requestType)
                .onSuccess {
                    _uiState.update { it.copy(isBusy = false, message = "Payment submitted for Super Admin review.") }
                    loadAccountContext()
                }
                .onFailure { e -> _uiState.update { it.copy(isBusy = false, error = e.message) } }
        }
    }

    fun adminReviewSubscription(requestId: String, action: String, reason: String = "") {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            repo.adminReviewSubscription(requestId, action, reason)
                .onSuccess {
                    _uiState.update { it.copy(isBusy = false, message = "Subscription $action completed.") }
                    refreshSuperAdminData()
                }
                .onFailure { e -> _uiState.update { it.copy(isBusy = false, error = e.message) } }
        }
    }

    fun adminSaveAppSettings(
        bkash: String,
        nagad: String,
        rocket: String,
        price: Double,
        durationMonths: Int,
        instructions: String
    ) {
        viewModelScope.launch {
            repo.adminUpdateAppSettings(
                mapOf(
                    "bkash_number" to bkash.trim(),
                    "nagad_number" to nagad.trim(),
                    "rocket_number" to rocket.trim(),
                    "subscription_price" to price,
                    "subscription_duration_months" to durationMonths,
                    "payment_instructions" to instructions.trim()
                )
            ).onSuccess {
                showMessage("Platform payment settings updated")
                loadAccountContext()
            }.onFailure { showError(it.message ?: "Update failed") }
        }
    }

    fun updateBusinessProfile(name: String, phone: String, address: String, logoUri: Uri? = null) {
        val activeBiz = _uiState.value.activeBusiness ?: return
        val bizId = activeBiz.id
        viewModelScope.launch {
            val localLogoPath = if (logoUri != null) {
                withContext(Dispatchers.IO) { offlineStore.copyUriToOfflineMedia(logoUri) }
            } else null
            val localLogoUrl = localLogoPath?.let { Uri.fromFile(File(it)).toString() } ?: activeBiz.logoUrl

            val updatedBiz = activeBiz.copy(
                name = name.trim(),
                phone = phone.trim(),
                address = address.trim(),
                logoUrl = localLogoUrl
            )
            _uiState.update { s ->
                val updatedBusinesses = s.businesses.map { if (it.id == bizId) updatedBiz else it }
                s.copy(
                    activeBusiness = updatedBiz,
                    businesses = updatedBusinesses,
                    message = "Business profile updated"
                )
            }
            withContext(Dispatchers.IO) {
                val uid = _uiState.value.profile?.id
                if (!uid.isNullOrBlank()) {
                    offlineStore.loadAccountSnapshot(uid)?.let { snap ->
                        offlineStore.saveAccountSnapshot(
                            snap.copy(businesses = snap.businesses.map { if (it.id == bizId) updatedBiz else it })
                        )
                    }
                }
                offlineStore.enqueueOp(
                    PendingSyncOp(
                        businessId = bizId,
                        opType = "UPDATE_BUSINESS_PROFILE",
                        name = name.trim(),
                        phone = phone.trim(),
                        address = address.trim(),
                        localFilePath = localLogoPath
                    )
                )
                triggerSilentBackgroundSync()
            }
        }
    }

    fun updateMemberPermissions(memberId: String, roleId: String, perms: Map<String, Boolean>) {
        viewModelScope.launch {
            repo.updateMemberRoleAndPermissions(memberId, roleId, perms)
                .onSuccess { showMessage("Staff permissions updated"); refreshAllBusinessData() }
                .onFailure { showError(it.message ?: "Failed") }
        }
    }

    fun createSalesmanAccount(fullName: String, phone: String, password: String, onSuccess: () -> Unit = {}) {
        val bizId = _uiState.value.activeBusiness?.id ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, error = null) }
            repo.createSalesmanAccount(bizId, fullName, phone, password)
                .onSuccess {
                    _uiState.update { it.copy(isBusy = false, message = strings().salesmanCreatedMsg) }
                    refreshAllBusinessData()
                    onSuccess()
                }
                .onFailure { e ->
                    _uiState.update { it.copy(isBusy = false, error = e.message ?: "Failed to create salesman") }
                }
        }
    }

    fun removeSalesmanMember(memberId: String) {
        val bizId = _uiState.value.activeBusiness?.id ?: return
        viewModelScope.launch {
            repo.removeSalesmanMember(bizId, memberId)
                .onSuccess {
                    showMessage(if (userPrefs.value.languageCode == "bn") "সেলসম্যান সরানো হয়েছে" else "Salesman removed")
                    refreshAllBusinessData()
                }
                .onFailure { showError(it.message ?: "Failed") }
        }
    }
}
