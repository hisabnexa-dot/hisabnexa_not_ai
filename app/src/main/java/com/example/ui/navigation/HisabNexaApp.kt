package com.example.ui.navigation

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.R
import com.example.core.util.L10n
import com.example.ui.screens.auth.*
import com.example.ui.screens.dashboard.DashboardScreen
import com.example.ui.screens.finance.*
import com.example.ui.screens.inventory.*
import com.example.ui.screens.khata.*
import com.example.ui.screens.pos.*
import com.example.ui.screens.reports.ReportsScreen
import com.example.ui.screens.settings.*
import com.example.ui.theme.*
import com.example.ui.viewmodel.AuthGateState
import com.example.ui.viewmodel.HisabNexaUiState
import com.example.ui.viewmodel.HisabNexaViewModel
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

@Serializable sealed interface HisabRoute {
    @Serializable data object Dashboard : HisabRoute
    @Serializable data object Khata : HisabRoute
    @Serializable data object Customers : HisabRoute
    @Serializable data object Suppliers : HisabRoute
    @Serializable data object Products : HisabRoute
    @Serializable data object Sales : HisabRoute
    @Serializable data object Purchases : HisabRoute
    @Serializable data object Inventory : HisabRoute
    @Serializable data object Expenses : HisabRoute
    @Serializable data object Payments : HisabRoute
    @Serializable data object Invoices : HisabRoute
    @Serializable data object Reports : HisabRoute
    @Serializable data object Notifications : HisabRoute
    @Serializable data object Subscription : HisabRoute
    @Serializable data object Settings : HisabRoute
    @Serializable data object SuperAdmin : HisabRoute
}

private data class NavMenuItem(
    val key: String,
    val label: String,
    val icon: ImageVector,
    val route: HisabRoute,
    val badgeCount: Int = 0
)

@Composable
fun HisabNexaRoot(vm: HisabNexaViewModel) {
    val state by vm.uiState.collectAsState()
    val userPrefs by vm.userPrefs.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(state.message, state.error) {
        val msg = state.error ?: state.message
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            vm.clearFeedback()
        }
    }

    HisabNexaTheme(
        darkTheme = userPrefs.isDarkMode,
        accentPreset = userPrefs.accentPreset,
        isBangla = userPrefs.languageCode == "bn"
    ) {
        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            contentWindowInsets = WindowInsets(0, 0, 0, 0)
        ) { innerPadding ->
            Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                when {
                    state.gateState == AuthGateState.LOADING ->
                        SplashLoadingScreen(languageCode = userPrefs.languageCode)
                    state.showAdminPortal -> AdminLoginSetupScreen(
                        state = state,
                        languageCode = userPrefs.languageCode,
                        onAdminSetup = { email, pwd, confirm -> vm.adminFirstTimeSetup(email, pwd, confirm) },
                        onAdminSignIn = { email, pwd -> vm.adminSignIn(email, pwd) },
                        onRetryStatusCheck = { vm.refreshAdminInitializationStatus() },
                        onBack = { vm.closeAdminPortal() }
                    )
                    state.gateState == AuthGateState.UNAUTHENTICATED -> AuthScreen(
                        state = state,
                        languageCode = userPrefs.languageCode,
                        onToggleLanguage = { vm.setLanguage(it) },
                        onSignIn = { phone, p -> vm.signIn(phone, p) },
                        onSignUp = { name, phone, p -> vm.signUp(name, phone, p) },
                        onOpenAdminLogin = { vm.openAdminPortal() }
                    )
                    state.gateState == AuthGateState.NEEDS_BUSINESS_SETUP -> BusinessOnboardingScreen(
                        state = state,
                        languageCode = userPrefs.languageCode,
                        onToggleLanguage = { vm.setLanguage(it) },
                        onCreateBusiness = { n, p, a -> vm.registerBusiness(n, p, a) },
                        onLogout = { vm.logout() }
                    )
                    state.gateState == AuthGateState.SUBSCRIPTION_GATE -> SubscriptionGateScreen(
                        state = state,
                        languageCode = userPrefs.languageCode,
                        onToggleLanguage = { vm.setLanguage(it) },
                        onSubmitPayment = { m, s, t, r -> vm.submitSubscriptionPayment(m, s, t, r) },
                        onRefresh = { vm.loadAccountContext() },
                        onLogout = { vm.logout() }
                    )
                    state.gateState == AuthGateState.READY && state.profile?.systemRole == "super_admin" ->
                        AdminPanelShell(vm = vm, state = state)
                    else -> MainBusinessShell(vm = vm, state = state)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AdminPanelShell(vm: HisabNexaViewModel, state: HisabNexaUiState) {
    val userPrefs by vm.userPrefs.collectAsState()
    val t = L10n.of(userPrefs.languageCode)
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Image(
                            painter = painterResource(id = R.drawable.img_hisabnexa_logo),
                            contentDescription = "HisabNexa",
                            modifier = Modifier.size(28.dp).clip(RoundedCornerShape(6.dp)),
                            contentScale = ContentScale.Crop
                        )
                        Text(t.adminTitle, fontWeight = FontWeight.Bold)
                    }
                },
                actions = {
                    IconButton(onClick = { vm.setLanguage(if (userPrefs.languageCode == "bn") "en" else "bn") }) {
                        Icon(Icons.Rounded.Translate, contentDescription = t.languageLabel)
                    }
                    IconButton(onClick = { vm.toggleDarkMode(!userPrefs.isDarkMode) }) {
                        Icon(
                            if (userPrefs.isDarkMode) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                            contentDescription = t.darkModeLabel
                        )
                    }
                }
            )
        }
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            SuperAdminScreen(
                vm = vm,
                state = state,
                languageCode = userPrefs.languageCode,
                onLogout = { vm.logout() }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MainBusinessShell(vm: HisabNexaViewModel, state: HisabNexaUiState) {
    val userPrefs by vm.userPrefs.collectAsState()
    val t = L10n.of(userPrefs.languageCode)
    val navController = rememberNavController()
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()

    val isSalesman = state.capabilities.roleId == "sales_staff"

    val menuItems = remember(state.capabilities, state.profile, userPrefs.languageCode) {
        buildList {
            add(NavMenuItem("dashboard", t.dashboard, Icons.Rounded.Dashboard, HisabRoute.Dashboard))
            add(NavMenuItem("sales", t.salesPos, Icons.Rounded.ShoppingBag, HisabRoute.Sales))
            add(NavMenuItem("products", t.products, Icons.Rounded.Inventory2, HisabRoute.Products))
            add(NavMenuItem("customers", t.customers, Icons.Rounded.Groups, HisabRoute.Customers))
            add(NavMenuItem("invoices", t.invoices, Icons.Rounded.ReceiptLong, HisabRoute.Invoices))
            if (!isSalesman) {
                add(NavMenuItem("khata", t.hisabKhata, Icons.Rounded.MenuBook, HisabRoute.Khata))
                add(NavMenuItem("suppliers", t.suppliers, Icons.Rounded.LocalShipping, HisabRoute.Suppliers))
                if (state.capabilities.canManagePurchases) {
                    add(NavMenuItem("purchases", t.purchases, Icons.Rounded.ShoppingCart, HisabRoute.Purchases))
                }
                add(NavMenuItem("inventory", t.inventory, Icons.Rounded.Warehouse, HisabRoute.Inventory))
                add(NavMenuItem("expenses", t.expensesIncome, Icons.Rounded.AccountBalanceWallet, HisabRoute.Expenses))
                add(NavMenuItem("payments", t.payments, Icons.Rounded.Payments, HisabRoute.Payments))
                add(NavMenuItem("reports", t.reports, Icons.Rounded.BarChart, HisabRoute.Reports))
                add(NavMenuItem("subscription", t.subscription, Icons.Rounded.VerifiedUser, HisabRoute.Subscription))
            }
            add(NavMenuItem("settings", t.settings, Icons.Rounded.Settings, HisabRoute.Settings))
        }
    }

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRouteName = backStackEntry?.destination?.route.orEmpty()

    fun navigateTo(route: HisabRoute) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    fun navigateByKey(key: String) {
        val match = menuItems.firstOrNull { it.key == key }?.route
            ?: if (key == "invoices") HisabRoute.Invoices else null
            ?: return
        navigateTo(match)
    }

    fun openAddProductFromAnywhere() {
        vm.triggerOpenAddProduct()
        navigateTo(HisabRoute.Products)
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isWideScreen = maxWidth >= 840.dp

        if (isWideScreen) {
            Row(modifier = Modifier.fillMaxSize()) {
                DeepBlueSidebar(
                    brandTitle = t.brandShort,
                    businessName = state.activeBusiness?.name ?: t.brandShort,
                    businessLogoUrl = state.activeBusiness?.logoUrl,
                    items = menuItems,
                    currentRouteName = currentRouteName,
                    onSelect = { navigateTo(it.route) },
                    modifier = Modifier.width(250.dp).fillMaxHeight()
                )
                Scaffold(
                    modifier = Modifier.weight(1f),
                    topBar = {
                        TopAppBar(
                            title = { Text(state.activeBusiness?.name ?: t.brandShort, fontWeight = FontWeight.Bold) },
                            actions = {
                                TextButton(onClick = { vm.setLanguage(if (userPrefs.languageCode == "bn") "en" else "bn") }) {
                                    Text(if (userPrefs.languageCode == "bn") "EN" else "বাংলা", fontWeight = FontWeight.Bold)
                                }
                                IconButton(onClick = { vm.toggleDarkMode(!userPrefs.isDarkMode) }) {
                                    Icon(if (userPrefs.isDarkMode) Icons.Rounded.LightMode else Icons.Rounded.DarkMode, contentDescription = t.darkModeLabel)
                                }
                            }
                        )
                    }
                ) { padding ->
                    AppNavHost(
                        navController = navController,
                        vm = vm,
                        state = state,
                        languageCode = userPrefs.languageCode,
                        onNavigateByKey = ::navigateByKey,
                        onAddProductClick = ::openAddProductFromAnywhere,
                        modifier = Modifier.padding(padding).imePadding()
                    )
                }
            }
        } else {
            ModalNavigationDrawer(
                drawerState = drawerState,
                drawerContent = {
                    ModalDrawerSheet(
                        drawerContainerColor = DeepNavy,
                        drawerContentColor = Color.White,
                        modifier = Modifier.width(280.dp)
                    ) {
                        DeepBlueSidebar(
                            brandTitle = t.brandShort,
                            businessName = state.activeBusiness?.name ?: t.brandShort,
                            businessLogoUrl = state.activeBusiness?.logoUrl,
                            items = menuItems,
                            currentRouteName = currentRouteName,
                            onSelect = {
                                scope.launch { drawerState.close() }
                                navigateTo(it.route)
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            ) {
                Scaffold(
                    topBar = {
                        TopAppBar(
                            title = {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    val shopLogo = state.activeBusiness?.logoUrl
                                    if (!shopLogo.isNullOrBlank()) {
                                        AsyncImage(
                                            model = shopLogo,
                                            contentDescription = state.activeBusiness.name,
                                            modifier = Modifier.size(30.dp).clip(RoundedCornerShape(7.dp)),
                                            contentScale = ContentScale.Crop
                                        )
                                    } else {
                                        Image(
                                            painter = painterResource(id = R.drawable.img_hisabnexa_logo),
                                            contentDescription = "HisabNexa",
                                            modifier = Modifier.size(30.dp).clip(RoundedCornerShape(7.dp)),
                                            contentScale = ContentScale.Crop
                                        )
                                    }
                                    Text(state.activeBusiness?.name ?: t.brandShort, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            },
                            navigationIcon = {
                                IconButton(onClick = { scope.launch { drawerState.open() } }) {
                                    Icon(Icons.Rounded.Menu, contentDescription = "Menu")
                                }
                            },
                            actions = {
                                TextButton(onClick = { vm.setLanguage(if (userPrefs.languageCode == "bn") "en" else "bn") }) {
                                    Icon(Icons.Rounded.Translate, contentDescription = t.languageLabel, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(if (userPrefs.languageCode == "bn") "EN" else "বাংলা", fontWeight = FontWeight.Bold)
                                }
                            }
                        )
                    },
                    bottomBar = {
                        val navColors = NavigationBarItemDefaults.colors(
                            selectedIconColor = Color.White,
                            indicatorColor = PrimaryBlue,
                            selectedTextColor = PrimaryBlue,
                            unselectedIconColor = SecondaryTextSlate,
                            unselectedTextColor = SecondaryTextSlate
                        )
                        NavigationBar(
                            windowInsets = WindowInsets.navigationBars,
                            containerColor = MaterialTheme.colorScheme.surface
                        ) {
                            val dashSelected = currentRouteName.contains("Dashboard")
                            val sellSelected = currentRouteName.contains("Sales")
                            val prodSelected = currentRouteName.contains("Products")
                            val custSelected = currentRouteName.contains("Customers")

                            // 1. Dashboard
                            NavigationBarItem(
                                selected = dashSelected,
                                onClick = { navigateTo(HisabRoute.Dashboard) },
                                colors = navColors,
                                icon = { Icon(Icons.Rounded.Dashboard, contentDescription = t.dashboard) },
                                label = {
                                    Text(
                                        t.dashboard,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        fontWeight = if (dashSelected) FontWeight.Bold else FontWeight.Medium
                                    )
                                }
                            )
                            // 2. Sell / বিক্রি
                            NavigationBarItem(
                                selected = sellSelected,
                                onClick = { navigateTo(HisabRoute.Sales) },
                                colors = navColors,
                                icon = { Icon(Icons.Rounded.ShoppingBag, contentDescription = t.sell) },
                                label = {
                                    Text(
                                        t.sell,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        fontWeight = if (sellSelected) FontWeight.Bold else FontWeight.Medium
                                    )
                                }
                            )
                            // 3. Center '+' Action to quickly Add Product
                            NavigationBarItem(
                                selected = false,
                                onClick = { openAddProductFromAnywhere() },
                                colors = navColors,
                                icon = {
                                    Icon(
                                        Icons.Rounded.AddCircle,
                                        contentDescription = t.addProduct,
                                        tint = PrimaryBlue,
                                        modifier = Modifier.size(32.dp)
                                    )
                                },
                                label = { Text(t.addProduct, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold) }
                            )
                            // 4. Products
                            NavigationBarItem(
                                selected = prodSelected,
                                onClick = { navigateTo(HisabRoute.Products) },
                                colors = navColors,
                                icon = { Icon(Icons.Rounded.Inventory2, contentDescription = t.products) },
                                label = {
                                    Text(
                                        t.products,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        fontWeight = if (prodSelected) FontWeight.Bold else FontWeight.Medium
                                    )
                                }
                            )
                            // 5. Customers
                            NavigationBarItem(
                                selected = custSelected,
                                onClick = { navigateTo(HisabRoute.Customers) },
                                colors = navColors,
                                icon = { Icon(Icons.Rounded.Groups, contentDescription = t.customers) },
                                label = {
                                    Text(
                                        t.customers,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        fontWeight = if (custSelected) FontWeight.Bold else FontWeight.Medium
                                    )
                                }
                            )
                        }
                    }
                ) { padding ->
                    AppNavHost(
                        navController = navController,
                        vm = vm,
                        state = state,
                        languageCode = userPrefs.languageCode,
                        onNavigateByKey = ::navigateByKey,
                        onAddProductClick = ::openAddProductFromAnywhere,
                        modifier = Modifier.padding(padding).imePadding()
                    )
                }
            }
        }
    }
}

@Composable
private fun DeepBlueSidebar(
    brandTitle: String,
    businessName: String,
    businessLogoUrl: String?,
    items: List<NavMenuItem>,
    currentRouteName: String,
    onSelect: (NavMenuItem) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .background(DeepNavy)
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(8.dp)) {
            if (!businessLogoUrl.isNullOrBlank()) {
                AsyncImage(
                    model = businessLogoUrl,
                    contentDescription = businessName,
                    modifier = Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)).background(Color.White).padding(2.dp),
                    contentScale = ContentScale.Crop
                )
            } else {
                Image(
                    painter = painterResource(id = R.drawable.img_hisabnexa_logo),
                    contentDescription = "HisabNexa Logo",
                    modifier = Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)).background(Color.White).padding(3.dp),
                    contentScale = ContentScale.Fit
                )
            }
            Column {
                Text(brandTitle, color = Color.White, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(businessName, color = CyanAccent, style = MaterialTheme.typography.labelSmall, maxLines = 1)
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        HorizontalDivider(color = Color.White.copy(alpha = 0.14f))
        Spacer(modifier = Modifier.height(10.dp))

        items.forEach { item ->
            val selected = currentRouteName.contains(item.route::class.simpleName.orEmpty())
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 2.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (selected) PrimaryBlue else Color.Transparent)
                    .clickable { onSelect(item) }
                    .padding(horizontal = 12.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Icon(item.icon, contentDescription = item.label, tint = if (selected) Color.White else Color.White.copy(alpha = 0.78f), modifier = Modifier.size(20.dp))
                    Text(
                        item.label,
                        color = if (selected) Color.White else Color.White.copy(alpha = 0.85f),
                        style = MaterialTheme.typography.labelLarge
                    )
                }
                if (item.badgeCount > 0) {
                    Badge(containerColor = CyanAccent, contentColor = DeepNavy) {
                        Text("${item.badgeCount}")
                    }
                }
            }
        }
    }
}

@Composable
private fun AppNavHost(
    navController: androidx.navigation.NavHostController,
    vm: HisabNexaViewModel,
    state: HisabNexaUiState,
    languageCode: String,
    onNavigateByKey: (String) -> Unit,
    onAddProductClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val userPrefs by vm.userPrefs.collectAsState()
    NavHost(
        navController = navController,
        startDestination = if (state.activeBusiness == null && state.profile?.systemRole == "super_admin") {
            HisabRoute.SuperAdmin
        } else {
            HisabRoute.Dashboard
        },
        modifier = modifier.fillMaxSize()
    ) {
        composable<HisabRoute.Dashboard> {
            DashboardScreen(
                vm = vm,
                state = state,
                languageCode = languageCode,
                onNavigate = onNavigateByKey,
                onAddProductClick = onAddProductClick,
                onRefresh = { vm.refreshAllBusinessData() }
            )
        }
        composable<HisabRoute.Khata> {
            if (state.capabilities.roleId == "sales_staff") {
                DashboardScreen(vm = vm, state = state, languageCode = languageCode, onNavigate = onNavigateByKey, onAddProductClick = onAddProductClick, onRefresh = { vm.refreshAllBusinessData() })
            } else {
                KhataCashbookScreen(state = state, languageCode = languageCode)
            }
        }
        composable<HisabRoute.Customers> { CustomersScreen(vm = vm, state = state, languageCode = languageCode) }
        composable<HisabRoute.Suppliers> {
            if (state.capabilities.roleId == "sales_staff") {
                DashboardScreen(vm = vm, state = state, languageCode = languageCode, onNavigate = onNavigateByKey, onAddProductClick = onAddProductClick, onRefresh = { vm.refreshAllBusinessData() })
            } else {
                SuppliersScreen(vm = vm, state = state, languageCode = languageCode)
            }
        }
        composable<HisabRoute.Products> { ProductsScreen(vm = vm, state = state, languageCode = languageCode) }
        composable<HisabRoute.Sales> {
            PosSalesScreen(
                vm = vm,
                state = state,
                languageCode = languageCode,
                onNavigateToInvoices = { onNavigateByKey("invoices") }
            )
        }
        composable<HisabRoute.Purchases> {
            if (!state.capabilities.canManagePurchases) {
                DashboardScreen(vm = vm, state = state, languageCode = languageCode, onNavigate = onNavigateByKey, onAddProductClick = onAddProductClick, onRefresh = { vm.refreshAllBusinessData() })
            } else {
                PurchasesScreen(vm = vm, state = state, languageCode = languageCode)
            }
        }
        composable<HisabRoute.Inventory> {
            if (state.capabilities.roleId == "sales_staff") {
                DashboardScreen(vm = vm, state = state, languageCode = languageCode, onNavigate = onNavigateByKey, onAddProductClick = onAddProductClick, onRefresh = { vm.refreshAllBusinessData() })
            } else {
                InventoryScreen(vm = vm, state = state, languageCode = languageCode)
            }
        }
        composable<HisabRoute.Expenses> {
            if (state.capabilities.roleId == "sales_staff") {
                DashboardScreen(vm = vm, state = state, languageCode = languageCode, onNavigate = onNavigateByKey, onAddProductClick = onAddProductClick, onRefresh = { vm.refreshAllBusinessData() })
            } else {
                ExpensesIncomeScreen(vm = vm, state = state, languageCode = languageCode)
            }
        }
        composable<HisabRoute.Payments> {
            if (state.capabilities.roleId == "sales_staff") {
                DashboardScreen(vm = vm, state = state, languageCode = languageCode, onNavigate = onNavigateByKey, onAddProductClick = onAddProductClick, onRefresh = { vm.refreshAllBusinessData() })
            } else {
                PaymentsScreen(vm = vm, state = state, languageCode = languageCode)
            }
        }
        composable<HisabRoute.Invoices> { InvoicesScreen(vm = vm, state = state, languageCode = languageCode) }
        composable<HisabRoute.Reports> {
            if (!state.capabilities.canViewFinancialReports) {
                DashboardScreen(vm = vm, state = state, languageCode = languageCode, onNavigate = onNavigateByKey, onAddProductClick = onAddProductClick, onRefresh = { vm.refreshAllBusinessData() })
            } else {
                ReportsScreen(state = state, languageCode = languageCode)
            }
        }
        composable<HisabRoute.Notifications> { NotificationsScreen(vm = vm, state = state, languageCode = languageCode) }
        composable<HisabRoute.Subscription> {
            if (state.capabilities.roleId == "sales_staff") {
                DashboardScreen(vm = vm, state = state, languageCode = languageCode, onNavigate = onNavigateByKey, onAddProductClick = onAddProductClick, onRefresh = { vm.refreshAllBusinessData() })
            } else {
                SubscriptionScreen(vm = vm, state = state, languageCode = languageCode)
            }
        }
        composable<HisabRoute.Settings> { SettingsScreen(vm = vm, state = state, userPrefs = userPrefs, onLogout = { vm.logout() }) }
        composable<HisabRoute.SuperAdmin> { SuperAdminScreen(vm = vm, state = state, languageCode = languageCode, onLogout = { vm.logout() }) }
    }
}
