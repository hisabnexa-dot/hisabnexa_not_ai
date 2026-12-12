package com.example.ui.screens.dashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.model.CustomerDto
import com.example.core.model.SaleDto
import com.example.core.util.CurrencyFormatter
import com.example.core.util.DateUtils
import com.example.core.util.L10n
import com.example.ui.components.*
import com.example.ui.screens.settings.AddSalesmanDialog
import com.example.ui.theme.*
import com.example.ui.viewmodel.HisabNexaUiState
import com.example.ui.viewmodel.HisabNexaViewModel

@Composable
fun DashboardScreen(
    vm: HisabNexaViewModel,
    state: HisabNexaUiState,
    languageCode: String,
    onNavigate: (String) -> Unit,
    onAddProductClick: () -> Unit,
    onRefresh: () -> Unit
) {
    val t = L10n.of(languageCode)
    val dash = state.dashboard
    val selectedDateKey = state.selectedDateKey
    val todayKey = DateUtils.todayKey()
    val isViewingToday = selectedDateKey == todayKey
    val isSalesman = state.capabilities.roleId == "sales_staff"

    var periodTab by remember { mutableStateOf("daily") } // "daily", "monthly", "yearly"
    var showDatePicker by remember { mutableStateOf(false) }
    var showDailyExpenseDialog by remember { mutableStateOf(false) }
    var showManualSaleDialog by remember { mutableStateOf(false) }
    var showAddDueDialog by remember { mutableStateOf(false) }
    var showAddSalesmanDialog by remember { mutableStateOf(false) }

    // Real stock totals from product catalog
    val totalStockQty = remember(state.products) {
        state.products.sumOf { it.stockQuantity.coerceAtLeast(0.0) }
    }
    val totalStockCostValue = remember(state.products) {
        state.products.sumOf { prod ->
            val unitCost = prod.purchasePrice?.takeIf { it > 0.0 } ?: prod.sellingPrice
            (prod.stockQuantity.coerceAtLeast(0.0) * unitCost).coerceAtLeast(0.0)
        }
    }
    val totalStockSellingValue = remember(state.products) {
        state.products.sumOf { prod ->
            (prod.stockQuantity.coerceAtLeast(0.0) * prod.sellingPrice).coerceAtLeast(0.0)
        }
    }
    val totalStockValue = if (state.capabilities.canViewPurchasePrice) totalStockCostValue else totalStockSellingValue

    // Compute accurate daily, monthly, yearly & monthly-product-entry totals
    val dateStats = remember(
        state.sales,
        state.purchases,
        state.expenses,
        state.incomeList,
        state.payments,
        state.invoices,
        state.products,
        state.stockMovements,
        selectedDateKey,
        periodTab
    ) {
        val dateSales = state.sales.filter { DateUtils.isSameLocalDate(it.createdAt, selectedDateKey) }
        val monthSales = state.sales.filter { DateUtils.isSameLocalMonth(it.createdAt, selectedDateKey) }
        val yearSales = state.sales.filter { DateUtils.isSameLocalYear(it.createdAt, selectedDateKey) }

        val dateExpenses = state.expenses.filter { it.expenseDate == selectedDateKey }
        val monthExpenses = state.expenses.filter { DateUtils.isSameLocalMonth(it.expenseDate, selectedDateKey) }
        val yearExpenses = state.expenses.filter { DateUtils.isSameLocalYear(it.expenseDate, selectedDateKey) }

        val dateIncome = state.incomeList.filter { it.incomeDate == selectedDateKey }
        val monthIncome = state.incomeList.filter { DateUtils.isSameLocalMonth(it.incomeDate, selectedDateKey) }
        val yearIncome = state.incomeList.filter { DateUtils.isSameLocalYear(it.incomeDate, selectedDateKey) }

        val datePurchases = state.purchases.filter { DateUtils.isSameLocalDate(it.createdAt, selectedDateKey) }
        val monthPurchases = state.purchases.filter { DateUtils.isSameLocalMonth(it.createdAt, selectedDateKey) }
        val yearPurchases = state.purchases.filter { DateUtils.isSameLocalYear(it.createdAt, selectedDateKey) }

        val daySalesTotal = dateSales.sumOf { it.grandTotal }
        val monthSalesTotal = monthSales.sumOf { it.grandTotal }
        val yearSalesTotal = yearSales.sumOf { it.grandTotal }

        val dayPurchasesTotal = datePurchases.sumOf { it.grandTotal }
        val monthPurchasesTotal = monthPurchases.sumOf { it.grandTotal }

        val dayCogs = dateSales.sumOf { sale ->
            sale.costOfGoodsSold ?: ((sale.grandTotal - sale.vatAmount) - (sale.totalProfit ?: 0.0)).coerceAtLeast(0.0)
        }
        val dayExpenseTotal = dateExpenses.sumOf { it.amount }
        val monthExpenseTotal = monthExpenses.sumOf { it.amount }
        val yearExpenseTotal = yearExpenses.sumOf { it.amount }

        val dayIncomeTotal = dateIncome.sumOf { it.amount }
        val monthIncomeTotal = monthIncome.sumOf { it.amount }
        val yearIncomeTotal = yearIncome.sumOf { it.amount }

        val dayGrossProfit = dateSales.sumOf { it.totalProfit ?: 0.0 }
        val dayNetProfit = dayGrossProfit + dayIncomeTotal - dayExpenseTotal
        val monthNetProfit = monthSales.sumOf { it.totalProfit ?: 0.0 } + monthIncomeTotal - monthExpenseTotal
        val yearNetProfit = yearSales.sumOf { it.totalProfit ?: 0.0 } + yearIncomeTotal - yearExpenseTotal

        val dayRevenue = daySalesTotal + dayIncomeTotal
        val monthRevenue = monthSalesTotal + monthIncomeTotal

        val monthNewDue = monthSales.sumOf { it.dueAmount }
        val monthDueCollected = state.payments
            .filter {
                it.partyType == "customer" &&
                    it.direction == "in" &&
                    DateUtils.isSameLocalMonth(it.createdAt, selectedDateKey)
            }
            .sumOf { it.amount }

        val dayInvoiceCount = state.invoices.count { DateUtils.isSameLocalDate(it.issuedAt, selectedDateKey) }
        val monthInvoiceCount = state.invoices.count { DateUtils.isSameLocalMonth(it.issuedAt, selectedDateKey) }

        // Product entry value this month: newly created products' initial stock + stock_in / purchase movements in month
        val prodById = state.products.associateBy { it.id }
        val movementNetByProd = state.stockMovements.groupBy { it.productId }
            .mapValues { (_, mvs) -> mvs.sumOf { it.quantityDelta } }

        var monthEntryQty = 0.0
        var monthEntryValue = 0.0
        state.products.forEach { prod ->
            if (DateUtils.isSameLocalMonth(prod.createdAt, selectedDateKey)) {
                val netAfter = movementNetByProd[prod.id] ?: 0.0
                val initialQty = (prod.stockQuantity - netAfter).coerceAtLeast(0.0)
                val unitVal = if (state.capabilities.canViewPurchasePrice) {
                    prod.purchasePrice?.takeIf { it > 0.0 } ?: prod.sellingPrice
                } else {
                    prod.sellingPrice
                }
                monthEntryQty += initialQty
                monthEntryValue += initialQty * unitVal
            }
        }
        state.stockMovements.forEach { mv ->
            if ((mv.movementType == "stock_in" || mv.movementType == "purchase") &&
                mv.quantityDelta > 0.0 &&
                DateUtils.isSameLocalMonth(mv.createdAt, selectedDateKey)
            ) {
                val prod = prodById[mv.productId]
                val unitVal = if (state.capabilities.canViewPurchasePrice) {
                    prod?.purchasePrice?.takeIf { it > 0.0 } ?: prod?.sellingPrice ?: 0.0
                } else {
                    prod?.sellingPrice ?: 0.0
                }
                monthEntryQty += mv.quantityDelta
                monthEntryValue += mv.quantityDelta * unitVal
            }
        }

        val periodSales = when (periodTab) {
            "monthly" -> monthSalesTotal
            "yearly" -> yearSalesTotal
            else -> daySalesTotal
        }
        val periodPurchases = when (periodTab) {
            "monthly" -> monthPurchasesTotal
            "yearly" -> yearPurchases.sumOf { it.grandTotal }
            else -> dayPurchasesTotal
        }
        val periodRevenue = when (periodTab) {
            "monthly" -> monthRevenue
            "yearly" -> yearSalesTotal + yearIncomeTotal
            else -> dayRevenue
        }
        val periodProfit = when (periodTab) {
            "monthly" -> monthNetProfit
            "yearly" -> yearNetProfit
            else -> dayNetProfit
        }

        DashboardComputedStats(
            selectedDateSales = daySalesTotal,
            selectedMonthSales = monthSalesTotal,
            selectedYearSales = yearSalesTotal,
            selectedDateCogs = dayCogs,
            selectedDateExpense = dayExpenseTotal,
            selectedMonthExpense = monthExpenseTotal,
            selectedDateTotalCosting = dayCogs + dayExpenseTotal,
            selectedDateNetProfit = dayNetProfit,
            selectedMonthNetProfit = monthNetProfit,
            selectedDatePurchases = dayPurchasesTotal,
            selectedMonthPurchases = monthPurchasesTotal,
            selectedDateRevenue = dayRevenue,
            selectedMonthRevenue = monthRevenue,
            selectedMonthNewDue = monthNewDue,
            selectedMonthDueCollected = monthDueCollected,
            selectedDateInvoiceCount = dayInvoiceCount,
            selectedMonthInvoiceCount = monthInvoiceCount,
            selectedMonthProductEntryQty = monthEntryQty,
            selectedMonthProductEntryValue = monthEntryValue,
            periodSales = periodSales,
            periodRevenue = periodRevenue,
            periodPurchases = periodPurchases,
            periodProfit = periodProfit,
            selectedDateSalesList = dateSales
        )
    }

    val pagerPageCount = if (isSalesman) 2 else 3
    val heroPagerState = rememberPagerState(pageCount = { pagerPageCount })
    val pcsUnit = if (languageCode == "bn") "পিস" else "pcs"

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. TOPMOST SLIDABLE HERO PAGER (Today's Total Sales -> Customer Due -> Current Shop Stock Value)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                HorizontalPager(
                    state = heroPagerState,
                    pageSpacing = 12.dp,
                    modifier = Modifier.fillMaxWidth()
                ) { page ->
                    when (page) {
                        0 -> {
                            // Slide 1: Today's Total Sales + This Month Sales + Quick Manual Sale
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(22.dp))
                                    .background(Brush.linearGradient(listOf(DeepNavy, PrimaryBlue, RoyalBlue)))
                                    .clickable { onNavigate("sales") }
                                    .padding(20.dp)
                            ) {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = if (isViewingToday) t.todaySales else "${t.selectedDateSales} ($selectedDateKey)",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = CyanAccent,
                                            fontWeight = FontWeight.ExtraBold
                                        )
                                        Surface(
                                            shape = RoundedCornerShape(50),
                                            color = Color.White.copy(alpha = 0.18f),
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(50))
                                                .clickable { showManualSaleDialog = true }
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Icon(
                                                    Icons.Rounded.AddCircle,
                                                    contentDescription = t.addManualSaleBtn,
                                                    tint = Color.White,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                Text(
                                                    text = t.addManualSaleBtn,
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = Color.White,
                                                    fontWeight = FontWeight.ExtraBold
                                                )
                                            }
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = CurrencyFormatter.bdt(dateStats.selectedDateSales),
                                        style = MaterialTheme.typography.displaySmall,
                                        color = Color.White,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                    Spacer(modifier = Modifier.height(12.dp))
                                    HorizontalDivider(color = Color.White.copy(alpha = 0.22f))
                                    Spacer(modifier = Modifier.height(10.dp))
                                    if (isSalesman) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                "${t.thisMonthSales}: ${CurrencyFormatter.bdt(dateStats.selectedMonthSales)}",
                                                style = MaterialTheme.typography.labelLarge,
                                                color = Color.White,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                t.tapToViewSales,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = CyanAccent,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    } else {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column {
                                                Text(
                                                    t.thisMonthSales,
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = Color.White.copy(alpha = 0.85f),
                                                    fontWeight = FontWeight.Bold
                                                )
                                                Text(
                                                    CurrencyFormatter.bdt(dateStats.selectedMonthSales),
                                                    style = MaterialTheme.typography.titleLarge,
                                                    color = Color.White,
                                                    fontWeight = FontWeight.ExtraBold
                                                )
                                            }
                                            Column(horizontalAlignment = Alignment.End) {
                                                Text(
                                                    t.totalSales,
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = Color.White.copy(alpha = 0.85f),
                                                    fontWeight = FontWeight.Bold
                                                )
                                                Text(
                                                    CurrencyFormatter.bdt(dash.totalSales),
                                                    style = MaterialTheme.typography.titleMedium,
                                                    color = CyanAccent,
                                                    fontWeight = FontWeight.ExtraBold
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        1 -> {
                            if (isSalesman) {
                                // Salesman Slide 2: Customer Due (view/add due)
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(22.dp))
                                        .background(Brush.linearGradient(listOf(Color(0xFF0F2C59), PrimaryBlue)))
                                        .clickable { onNavigate("customers") }
                                        .padding(20.dp)
                                ) {
                                    Column(modifier = Modifier.fillMaxWidth()) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                t.customerDue,
                                                style = MaterialTheme.typography.titleMedium,
                                                color = CyanAccent,
                                                fontWeight = FontWeight.ExtraBold
                                            )
                                            Icon(Icons.Rounded.CreditScore, contentDescription = t.customerDue, tint = Color.White)
                                        }
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(
                                            CurrencyFormatter.bdt(dash.totalCustomerDue),
                                            style = MaterialTheme.typography.displaySmall,
                                            color = Color.White,
                                            fontWeight = FontWeight.ExtraBold
                                        )
                                        Spacer(modifier = Modifier.height(12.dp))
                                        HorizontalDivider(color = Color.White.copy(alpha = 0.22f))
                                        Spacer(modifier = Modifier.height(10.dp))
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                "${t.thisMonthTotalPrefix} ${t.due}: ${CurrencyFormatter.bdt(dateStats.selectedMonthNewDue)}",
                                                style = MaterialTheme.typography.labelLarge,
                                                color = Color.White,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                "+ ${t.addNewDueBtn}",
                                                style = MaterialTheme.typography.labelLarge,
                                                color = CyanAccent,
                                                fontWeight = FontWeight.ExtraBold,
                                                modifier = Modifier.clickable { showAddDueDialog = true }
                                            )
                                        }
                                    }
                                }
                            } else {
                                // Owner Slide 2: Customer Due
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(22.dp))
                                        .background(Brush.linearGradient(listOf(Color(0xFF102A52), PrimaryBlue)))
                                        .clickable { onNavigate("customers") }
                                        .padding(20.dp)
                                ) {
                                    Column(modifier = Modifier.fillMaxWidth()) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                t.customerDue,
                                                style = MaterialTheme.typography.titleMedium,
                                                color = CyanAccent,
                                                fontWeight = FontWeight.ExtraBold
                                            )
                                            Surface(
                                                shape = RoundedCornerShape(50),
                                                color = Color.White.copy(alpha = 0.18f),
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(50))
                                                    .clickable { showAddDueDialog = true }
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    Icon(
                                                        Icons.Rounded.PersonAdd,
                                                        contentDescription = t.addNewDueBtn,
                                                        tint = Color.White,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                    Text(
                                                        text = t.addNewDueBtn,
                                                        style = MaterialTheme.typography.labelMedium,
                                                        color = Color.White,
                                                        fontWeight = FontWeight.ExtraBold
                                                    )
                                                }
                                            }
                                        }
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(
                                            CurrencyFormatter.bdt(dash.totalCustomerDue),
                                            style = MaterialTheme.typography.displaySmall,
                                            color = Color.White,
                                            fontWeight = FontWeight.ExtraBold
                                        )
                                        Spacer(modifier = Modifier.height(12.dp))
                                        HorizontalDivider(color = Color.White.copy(alpha = 0.22f))
                                        Spacer(modifier = Modifier.height(10.dp))
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column {
                                                Text(
                                                    if (languageCode == "bn")
                                                        "এই মাসে বাকি বিক্রি: ${CurrencyFormatter.bdt(dateStats.selectedMonthNewDue)}"
                                                    else
                                                        "This Month New Due: ${CurrencyFormatter.bdt(dateStats.selectedMonthNewDue)}",
                                                    style = MaterialTheme.typography.labelLarge,
                                                    color = Color.White,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                Text(
                                                    "${dash.totalCustomers} ${t.totalCustomers}",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = Color.White.copy(alpha = 0.85f),
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                            Text(
                                                t.collectDueBtn,
                                                style = MaterialTheme.typography.labelLarge,
                                                color = CyanAccent,
                                                fontWeight = FontWeight.ExtraBold
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        else -> {
                            // Owner Slide 3: Total Stock Value (BDT) & Monthly Product Entry
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(22.dp))
                                    .background(Brush.linearGradient(listOf(DeepNavy, Color(0xFF0A4DA2))))
                                    .clickable { onNavigate("inventory") }
                                    .padding(20.dp)
                            ) {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            t.shopStockValuationTitle,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = CyanAccent,
                                            fontWeight = FontWeight.ExtraBold
                                        )
                                        Icon(Icons.Rounded.Inventory2, contentDescription = t.shopStockValuationTitle, tint = Color.White)
                                    }
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        CurrencyFormatter.bdt(totalStockValue),
                                        style = MaterialTheme.typography.displaySmall,
                                        color = Color.White,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                    Spacer(modifier = Modifier.height(12.dp))
                                    HorizontalDivider(color = Color.White.copy(alpha = 0.22f))
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                "${t.thisMonthProductEntryLabel}: ${CurrencyFormatter.bdt(dateStats.selectedMonthProductEntryValue)}",
                                                style = MaterialTheme.typography.labelLarge,
                                                color = Color.White,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                "${totalStockQty.toInt()} $pcsUnit • ${state.products.size} ${t.products}",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = CyanAccent,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Pager dot indicator
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    repeat(pagerPageCount) { index ->
                        val active = heroPagerState.currentPage == index
                        Box(
                            modifier = Modifier
                                .padding(horizontal = 4.dp)
                                .height(8.dp)
                                .width(if (active) 26.dp else 8.dp)
                                .clip(CircleShape)
                                .background(if (active) PrimaryBlue else PrimaryBlue.copy(alpha = 0.26f))
                        )
                    }
                }
            }
        }

        // 2. DATE NAVIGATION BAR (Directly below Hero Slider — Daily / Monthly / Yearly)
        item {
            HisabNexaCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { vm.setSelectedDateKey(DateUtils.shiftDate(selectedDateKey, -1)) },
                        modifier = Modifier.testTag("date_prev_btn")
                    ) {
                        Icon(Icons.Rounded.ChevronLeft, contentDescription = t.back, tint = PrimaryBlue)
                    }

                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(PrimaryBlue.copy(alpha = 0.08f))
                            .clickable { showDatePicker = true }
                            .padding(vertical = 8.dp, horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(Icons.Rounded.CalendarMonth, contentDescription = t.date, tint = PrimaryBlue, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            DateUtils.displayDate(selectedDateKey, languageCode),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = PrimaryBlue,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    IconButton(
                        onClick = { vm.setSelectedDateKey(DateUtils.shiftDate(selectedDateKey, 1)) },
                        modifier = Modifier.testTag("date_next_btn")
                    ) {
                        Icon(Icons.Rounded.ChevronRight, contentDescription = t.next, tint = PrimaryBlue)
                    }

                    if (!isViewingToday) {
                        TextButton(onClick = { vm.setSelectedDateKey(todayKey) }) {
                            Text(t.today, fontWeight = FontWeight.ExtraBold, color = PrimaryBlue)
                        }
                    }

                    IconButton(onClick = onRefresh) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Refresh", tint = PrimaryBlue)
                    }
                }

                if (!isSalesman) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(
                            "daily" to t.daily,
                            "monthly" to t.monthly,
                            "yearly" to t.yearly
                        ).forEach { (key, label) ->
                            FilterChip(
                                selected = periodTab == key,
                                onClick = { periodTab = key },
                                label = {
                                    Text(
                                        label,
                                        fontWeight = FontWeight.ExtraBold,
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                },
                                colors = hisabBlueChipColors(),
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }

        if (isSalesman) {
            // SALESMAN-ONLY VIEW: Invoices + Daily Expense + Manual Sale/Due + Vertical Stock List with +/- controls
            item {
                BoldDashboardKpiCard(
                    title = t.invoices,
                    value = "${dateStats.selectedDateInvoiceCount} ${if (languageCode == "bn") "টি আজকে" else "Today"}",
                    monthlyFooter = if (languageCode == "bn")
                        "এই মাসে মোট ইনভয়েস: ${dateStats.selectedMonthInvoiceCount} টি (সর্বমোট: ${state.invoices.size} টি)"
                    else
                        "This Month: ${dateStats.selectedMonthInvoiceCount} Invoices (All: ${state.invoices.size})",
                    icon = Icons.Rounded.Description,
                    accentColor = PrimaryBlue,
                    containerColor = Color(0xFFEFF6FF),
                    borderColor = Color(0xFFBFDBFE),
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { onNavigate("invoices") }
                )
            }

            item {
                SectionHeader(title = t.dailyExpenseSectionTitle)
            }
            item {
                BoldDashboardKpiCard(
                    title = t.dailyShopExpense,
                    value = CurrencyFormatter.bdt(dateStats.selectedDateExpense),
                    monthlyFooter = if (languageCode == "bn")
                        "এই মাসে মোট খরচ: ${CurrencyFormatter.bdt(dateStats.selectedMonthExpense)} • + খরচ যোগ করতে ট্যাপ করুন"
                    else
                        "This Month Expense: ${CurrencyFormatter.bdt(dateStats.selectedMonthExpense)} • Tap to add",
                    icon = Icons.Rounded.ReceiptLong,
                    accentColor = ErrorRed,
                    containerColor = Color(0xFFFFF1F2),
                    borderColor = Color(0xFFFECDD3),
                    modifier = Modifier.fillMaxWidth().testTag("dash_daily_expense_btn"),
                    onClick = { showDailyExpenseDialog = true }
                )
            }

            // Manual Sale & Add New Due right below Daily Expense
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    HomeQuickBlueWhiteButton(
                        label = t.addManualSaleBtn,
                        icon = Icons.Rounded.EditNote,
                        accentColor = PrimaryBlue,
                        filledBlue = true,
                        onClick = { showManualSaleDialog = true },
                        modifier = Modifier.weight(1f),
                        testTag = "dash_manual_sale_btn"
                    )
                    HomeQuickBlueWhiteButton(
                        label = t.addNewDueBtn,
                        icon = Icons.Rounded.PersonAdd,
                        accentColor = RoyalBlue,
                        filledBlue = false,
                        onClick = { showAddDueDialog = true },
                        modifier = Modifier.weight(1f),
                        testTag = "dash_add_due_btn"
                    )
                }
            }

            // Vertical Stock Products with + / - Quick Sell Controls
            item {
                SectionHeader(
                    title = "${t.availableStockList} (${state.products.size})",
                    actionText = t.sell
                ) { onNavigate("sales") }
            }

            if (state.posCart.isNotEmpty()) {
                item {
                    val cartTotal = state.posCart.sumOf { it.lineTotal }
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onNavigate("sales") },
                        shape = RoundedCornerShape(14.dp),
                        color = PrimaryBlue
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (languageCode == "bn")
                                    "কার্টে ${state.posCart.size}টি পণ্য • ${CurrencyFormatter.bdt(cartTotal)}"
                                else
                                    "${state.posCart.size} in Cart • ${CurrencyFormatter.bdt(cartTotal)}",
                                color = Color.White,
                                fontWeight = FontWeight.ExtraBold,
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = if (languageCode == "bn") "বিক্রি সম্পন্ন >" else "Checkout >",
                                color = CyanAccent,
                                fontWeight = FontWeight.ExtraBold,
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                }
            }

            if (state.products.isEmpty()) {
                item {
                    EmptyStateView(
                        title = t.noProductsYet,
                        subtitle = t.noProductsSub,
                        actionLabel = t.addProduct,
                        onAction = onAddProductClick
                    )
                }
            } else {
                items(state.products, key = { "salesman_stock_${it.id}" }) { product ->
                    val cartItem = state.posCart.firstOrNull { it.product.id == product.id }
                    StockProductSellRowCard(
                        product = product,
                        cartQuantity = cartItem?.quantity ?: 0.0,
                        stockLabelText = t.stockLabel,
                        languageCode = languageCode,
                        onIncrement = { vm.addToPosCart(product) },
                        onDecrement = {
                            if (cartItem != null) {
                                vm.updatePosCartItem(
                                    product.id,
                                    cartItem.quantity - 1,
                                    cartItem.unitPrice,
                                    cartItem.discountAmount,
                                    cartItem.customName
                                )
                            }
                        }
                    )
                }
            }
        } else {
            // OWNER / MANAGER VIEW
            // 3. CORE KPI CARDS RIGHT UNDER DATE BAR (Each card styled with its own soft pastel color)
            // Order: Total Sales & Total Purchases -> Customer Due & Total Revenue -> Invoices & Profit/Loss -> Current Stock -> Big Shop Stock Value
            item {
                val periodLabel = when (periodTab) {
                    "monthly" -> t.monthly
                    "yearly" -> t.yearly
                    else -> t.daily
                }

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    // Row 1: Total Sales & Total Purchases (Right under Date Bar!)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        val shownSales = if (periodTab == "daily") dateStats.selectedDateSales else dateStats.periodSales
                        BoldDashboardKpiCard(
                            title = "${t.totalSales} ($periodLabel)",
                            value = CurrencyFormatter.bdt(shownSales),
                            monthlyFooter = if (languageCode == "bn")
                                "এই মাসে মোট বিক্রি: ${CurrencyFormatter.bdt(dateStats.selectedMonthSales)}"
                            else
                                "This Month Sales: ${CurrencyFormatter.bdt(dateStats.selectedMonthSales)}",
                            icon = Icons.Rounded.PointOfSale,
                            accentColor = RoyalBlue,
                            containerColor = Color(0xFFEFF6FF),
                            borderColor = Color(0xFFBFDBFE),
                            modifier = Modifier.weight(1f),
                            onClick = { onNavigate("sales") }
                        )
                        if (state.capabilities.canManagePurchases) {
                            val shownPurchase = if (periodTab == "daily") dateStats.selectedDatePurchases else dateStats.periodPurchases
                            BoldDashboardKpiCard(
                                title = "${t.totalPurchases} ($periodLabel)",
                                value = CurrencyFormatter.bdt(shownPurchase),
                                monthlyFooter = if (languageCode == "bn")
                                    "এই মাসে মোট ক্রয়: ${CurrencyFormatter.bdt(dateStats.selectedMonthPurchases)}"
                                else
                                    "This Month Purchases: ${CurrencyFormatter.bdt(dateStats.selectedMonthPurchases)}",
                                icon = Icons.Rounded.ShoppingCart,
                                accentColor = Color(0xFF4F46E5),
                                containerColor = Color(0xFFEEF2FF),
                                borderColor = Color(0xFFC7D2FE),
                                modifier = Modifier.weight(1f),
                                onClick = { onNavigate("purchases") }
                            )
                        }
                    }

                    // Row 2: Total Customer Due & Total Revenue
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        BoldDashboardKpiCard(
                            title = t.customerDue,
                            value = CurrencyFormatter.bdt(dash.totalCustomerDue),
                            monthlyFooter = if (languageCode == "bn")
                                "এই মাসে বাকি: ${CurrencyFormatter.bdt(dateStats.selectedMonthNewDue)} • আদায়: ${CurrencyFormatter.bdt(dateStats.selectedMonthDueCollected)}"
                            else
                                "Month Due: ${CurrencyFormatter.bdt(dateStats.selectedMonthNewDue)} • Paid: ${CurrencyFormatter.bdt(dateStats.selectedMonthDueCollected)}",
                            icon = Icons.Rounded.CreditScore,
                            accentColor = Color(0xFFD97706),
                            containerColor = Color(0xFFFFFBEB),
                            borderColor = Color(0xFFFDE68A),
                            modifier = Modifier.weight(1f),
                            onClick = { onNavigate("customers") }
                        )
                        val shownRevenue = if (periodTab == "daily") dateStats.selectedDateRevenue else dateStats.periodRevenue
                        BoldDashboardKpiCard(
                            title = "${t.totalRevenue} ($periodLabel)",
                            value = CurrencyFormatter.bdt(shownRevenue),
                            monthlyFooter = if (languageCode == "bn")
                                "এই মাসে রেভিনিউ: ${CurrencyFormatter.bdt(dateStats.selectedMonthRevenue)}"
                            else
                                "This Month Revenue: ${CurrencyFormatter.bdt(dateStats.selectedMonthRevenue)}",
                            icon = Icons.Rounded.AutoGraph,
                            accentColor = Color(0xFF0891B2),
                            containerColor = Color(0xFFECFEFF),
                            borderColor = Color(0xFFA5F3FC),
                            modifier = Modifier.weight(1f),
                            onClick = { onNavigate("reports") }
                        )
                    }

                    // Row 3: Invoices & Profit / Loss
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        BoldDashboardKpiCard(
                            title = t.invoices,
                            value = if (languageCode == "bn") "${dateStats.selectedDateInvoiceCount} টি" else "${dateStats.selectedDateInvoiceCount}",
                            monthlyFooter = if (languageCode == "bn")
                                "এই মাসে: ${dateStats.selectedMonthInvoiceCount} টি (মোট: ${state.invoices.size} টি)"
                            else
                                "This Month: ${dateStats.selectedMonthInvoiceCount} (All: ${state.invoices.size})",
                            icon = Icons.Rounded.ReceiptLong,
                            accentColor = PrimaryBlue,
                            containerColor = Color(0xFFF0F4FF),
                            borderColor = Color(0xFFBACDFF),
                            modifier = Modifier.weight(1f).testTag("dash_invoices_kpi_card"),
                            onClick = { onNavigate("invoices") }
                        )
                        if (dash.canViewProfit && state.capabilities.canViewProfit) {
                            val shownProfit = if (periodTab == "daily") dateStats.selectedDateNetProfit else dateStats.periodProfit
                            val shownPositive = shownProfit >= 0
                            BoldDashboardKpiCard(
                                title = "${t.profitOrLossTitle} ($periodLabel)",
                                value = CurrencyFormatter.bdt(kotlin.math.abs(shownProfit)),
                                monthlyFooter = if (languageCode == "bn")
                                    "এই মাসে ${if (dateStats.selectedMonthNetProfit >= 0) "লাভ" else "লস"}: ${CurrencyFormatter.bdt(kotlin.math.abs(dateStats.selectedMonthNetProfit))}"
                                else
                                    "This Month ${if (dateStats.selectedMonthNetProfit >= 0) "Profit" else "Loss"}: ${CurrencyFormatter.bdt(kotlin.math.abs(dateStats.selectedMonthNetProfit))}",
                                icon = if (shownPositive) Icons.Rounded.TrendingUp else Icons.Rounded.TrendingDown,
                                accentColor = if (shownPositive) SuccessGreen else ErrorRed,
                                containerColor = if (shownPositive) Color(0xFFECFDF5) else Color(0xFFFEF2F2),
                                borderColor = if (shownPositive) Color(0xFFA7F3D0) else Color(0xFFFECACA),
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    // Row 4: Current Stock Summary Card
                    BoldDashboardKpiCard(
                        title = t.totalStockTitle,
                        value = "${totalStockQty.toInt()} $pcsUnit (${state.products.size} ${t.products})",
                        monthlyFooter = if (languageCode == "bn")
                            "এই মাসে প্রোডাক্ট এন্ট্রি: ${CurrencyFormatter.bdt(dateStats.selectedMonthProductEntryValue)} (${dateStats.selectedMonthProductEntryQty.toInt()} পিস)"
                        else
                            "Month Product Entry: ${CurrencyFormatter.bdt(dateStats.selectedMonthProductEntryValue)} (${dateStats.selectedMonthProductEntryQty.toInt()} pcs)",
                        icon = Icons.Rounded.Inventory2,
                        accentColor = PurpleAccent,
                        containerColor = Color(0xFFF5F3FF),
                        borderColor = Color(0xFFDDD6FE),
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { onNavigate("products") }
                    )

                    // Big Highlight Card: Total Shop Stock Value (BDT)
                    ShopStockValueHighlightCard(
                        title = t.shopStockValuationTitle,
                        primaryValue = CurrencyFormatter.bdt(totalStockValue),
                        costLabel = t.costStockValueLabel,
                        costValue = CurrencyFormatter.bdt(totalStockCostValue),
                        sellingLabel = t.sellingStockValueLabel,
                        sellingValue = CurrencyFormatter.bdt(totalStockSellingValue),
                        qtyLabel = t.totalStockQtyLabel,
                        qtyValue = "${totalStockQty.toInt()} $pcsUnit (${state.products.size})",
                        monthlyEntryText = if (languageCode == "bn")
                            "এই মাসে প্রোডাক্ট এন্ট্রি হয়েছে: ${CurrencyFormatter.bdt(dateStats.selectedMonthProductEntryValue)} (${dateStats.selectedMonthProductEntryQty.toInt()} পিস)"
                        else
                            "This Month Product Entry: ${CurrencyFormatter.bdt(dateStats.selectedMonthProductEntryValue)} (${dateStats.selectedMonthProductEntryQty.toInt()} pcs)",
                        showCostBreakdown = state.capabilities.canViewPurchasePrice,
                        footerHint = t.tapForStockValuation,
                        onClick = { onNavigate("inventory") }
                    )
                }
            }

            // 4. DAILY EXPENSE & STATEMENT SECTION
            item {
                SectionHeader(title = t.dailyExpenseSectionTitle)
            }

            // 4a. Daily Expense Card + Direct "+ Daily Expense" Action (Soft Rose Pastel)
            item {
                HisabNexaCard(
                    modifier = Modifier.fillMaxWidth().testTag("dash_daily_expense_btn"),
                    containerColor = Color(0xFFFFF1F2),
                    borderColor = Color(0xFFFECDD3),
                    onClick = { showDailyExpenseDialog = true }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = t.dailyShopExpense,
                                style = MaterialTheme.typography.titleMedium,
                                color = ErrorRed,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = CurrencyFormatter.bdt(dateStats.selectedDateExpense),
                                style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                        Button(
                            onClick = { showDailyExpenseDialog = true },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue, contentColor = Color.White),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(t.addExpense, fontWeight = FontWeight.ExtraBold)
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        color = ErrorRed.copy(alpha = 0.09f)
                    ) {
                        Text(
                            text = if (languageCode == "bn")
                                "এই মাসে মোট খরচ: ${CurrencyFormatter.bdt(dateStats.selectedMonthExpense)} • সর্বমোট: ${CurrencyFormatter.bdt(dash.totalExpenses)}"
                            else
                                "This Month Expense: ${CurrencyFormatter.bdt(dateStats.selectedMonthExpense)} • Total: ${CurrencyFormatter.bdt(dash.totalExpenses)}",
                            style = MaterialTheme.typography.labelLarge,
                            color = ErrorRed,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                        )
                    }
                }
            }

            // 5. MANUAL SALE & ADD NEW DUE RIGHT BELOW DAILY EXPENSE
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    HomeQuickBlueWhiteButton(
                        label = t.addManualSaleBtn,
                        icon = Icons.Rounded.EditNote,
                        accentColor = PrimaryBlue,
                        filledBlue = true,
                        onClick = { showManualSaleDialog = true },
                        modifier = Modifier.weight(1f),
                        testTag = "dash_manual_sale_btn"
                    )
                    HomeQuickBlueWhiteButton(
                        label = t.addNewDueBtn,
                        icon = Icons.Rounded.PersonAdd,
                        accentColor = RoyalBlue,
                        filledBlue = false,
                        onClick = { showAddDueDialog = true },
                        modifier = Modifier.weight(1f),
                        testTag = "dash_add_due_btn"
                    )
                }
            }

            // 6. VERTICAL STOCK PRODUCTS LIST WITH PHOTOS & DIRECT +/- QUICK SELL CONTROLS
            item {
                SectionHeader(
                    title = if (languageCode == "bn")
                        "স্টকের পণ্যসমূহ (${state.products.size})"
                    else
                        "Stock Products (${state.products.size})",
                    actionText = t.sell
                ) { onNavigate("sales") }
            }

            if (state.posCart.isNotEmpty()) {
                item {
                    val cartTotal = state.posCart.sumOf { it.lineTotal }
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onNavigate("sales") }
                            .testTag("dash_cart_checkout_banner"),
                        shape = RoundedCornerShape(14.dp),
                        color = PrimaryBlue
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (languageCode == "bn")
                                    "কার্টে ${state.posCart.size}টি পণ্য • মোট ${CurrencyFormatter.bdt(cartTotal)}"
                                else
                                    "${state.posCart.size} in Cart • Total ${CurrencyFormatter.bdt(cartTotal)}",
                                color = Color.White,
                                fontWeight = FontWeight.ExtraBold,
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = if (languageCode == "bn") "বিক্রি সম্পন্ন >" else "Checkout >",
                                color = CyanAccent,
                                fontWeight = FontWeight.ExtraBold,
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                }
            }

            if (state.products.isEmpty()) {
                item {
                    EmptyStateView(
                        title = t.noProductsYet,
                        subtitle = t.noProductsSub,
                        actionLabel = t.addProduct,
                        onAction = onAddProductClick
                    )
                }
            } else {
                items(state.products, key = { "dash_stock_${it.id}" }) { product ->
                    val cartItem = state.posCart.firstOrNull { it.product.id == product.id }
                    StockProductSellRowCard(
                        product = product,
                        cartQuantity = cartItem?.quantity ?: 0.0,
                        stockLabelText = t.stockLabel,
                        languageCode = languageCode,
                        containerColor = Color(0xFFF8FAFF),
                        borderColor = Color(0xFFD5E4FF),
                        onIncrement = { vm.addToPosCart(product) },
                        onDecrement = {
                            if (cartItem != null) {
                                vm.updatePosCartItem(
                                    product.id,
                                    cartItem.quantity - 1,
                                    cartItem.unitPrice,
                                    cartItem.discountAmount,
                                    cartItem.customName
                                )
                            }
                        }
                    )
                }
            }

            // 7. DAILY STATEMENT, ANALYTICS & RECENT SALES AT BOTTOM
            item {
                HisabNexaCard(
                    modifier = Modifier.fillMaxWidth(),
                    containerColor = Color(0xFFF0FDF9),
                    borderColor = Color(0xFF99F6E4)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.Assessment, contentDescription = null, tint = Color(0xFF0F766E))
                            Text(
                                "${t.dailyStatementTitle} (${DateUtils.displayDate(selectedDateKey, languageCode)})",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color(0xFF0F766E)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    SummaryMetricRow(
                        label = if (isViewingToday) t.todaySales else t.selectedDateSales,
                        value = CurrencyFormatter.bdt(dateStats.selectedDateSales),
                        valueColor = RoyalBlue,
                        bold = true
                    )
                    if (state.capabilities.canViewProfit) {
                        SummaryMetricRow(
                            label = t.productCosting,
                            value = CurrencyFormatter.bdt(dateStats.selectedDateCogs),
                            valueColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    SummaryMetricRow(
                        label = t.dailyShopExpense,
                        value = CurrencyFormatter.bdt(dateStats.selectedDateExpense),
                        valueColor = ErrorRed
                    )
                    if (state.capabilities.canViewProfit) {
                        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                        SummaryMetricRow(
                            label = t.totalCosting,
                            value = CurrencyFormatter.bdt(dateStats.selectedDateTotalCosting),
                            valueColor = MaterialTheme.colorScheme.onSurface,
                            bold = true
                        )
                        SummaryMetricRow(
                            label = if (dateStats.selectedDateNetProfit >= 0) t.profitLabel else t.lossLabel,
                            value = CurrencyFormatter.bdt(kotlin.math.abs(dateStats.selectedDateNetProfit)),
                            valueColor = if (dateStats.selectedDateNetProfit >= 0) SuccessGreen else ErrorRed,
                            bold = true
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFF0F766E).copy(alpha = 0.09f)
                    ) {
                        Text(
                            text = if (languageCode == "bn")
                                "এই মাসে বিক্রি: ${CurrencyFormatter.bdt(dateStats.selectedMonthSales)} | ক্রয়: ${CurrencyFormatter.bdt(dateStats.selectedMonthPurchases)} | খরচ: ${CurrencyFormatter.bdt(dateStats.selectedMonthExpense)}"
                            else
                                "This Month — Sales: ${CurrencyFormatter.bdt(dateStats.selectedMonthSales)} | Purchases: ${CurrencyFormatter.bdt(dateStats.selectedMonthPurchases)} | Expenses: ${CurrencyFormatter.bdt(dateStats.selectedMonthExpense)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color(0xFF0F766E),
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                        )
                    }
                }
            }

            // Sales Analytics Chart Card (Soft Azure Pastel)
            item {
                HisabNexaCard(
                    modifier = Modifier.fillMaxWidth(),
                    containerColor = Color(0xFFF0F9FF),
                    borderColor = Color(0xFFBAE6FD)
                ) {
                    Text(t.salesAnalytics, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold, color = PrimaryBlue)
                    Spacer(modifier = Modifier.height(8.dp))
                    val chartPoints = remember(state.sales, periodTab) {
                        val grouped = state.sales.groupBy {
                            val local = DateUtils.localDateKey(it.createdAt).ifBlank { DateUtils.todayKey() }
                            when (periodTab) {
                                "monthly" -> local.take(7)
                                "yearly" -> local.take(4)
                                else -> local.takeLast(5)
                            }
                        }
                        if (grouped.isEmpty()) {
                            listOf("-" to 0.0)
                        } else {
                            grouped.entries.take(6).map { it.key to it.value.sumOf { s -> s.grandTotal } }.reversed()
                        }
                    }
                    RevenueLineChart(
                        labels = chartPoints.map { it.first },
                        values = chartPoints.map { it.second },
                        lineColor = PrimaryBlue
                    )
                }
            }

            // Recent Sales Statement List
            item {
                SectionHeader(title = t.recentSales, actionText = t.allInvoices) { onNavigate("invoices") }
            }
            val displayedSales = dateStats.selectedDateSalesList.ifEmpty { state.sales.take(5) }
            if (displayedSales.isEmpty()) {
                item {
                    EmptyStateView(
                        title = t.noTransactionsYet,
                        subtitle = t.noTransactionsSub,
                        actionLabel = t.addManualSaleBtn,
                        onAction = { showManualSaleDialog = true }
                    )
                }
            } else {
                items(displayedSales.take(6)) { sale ->
                    HisabNexaCard(
                        modifier = Modifier.fillMaxWidth(),
                        containerColor = Color(0xFFF8FAFC),
                        borderColor = Color(0xFFE2E8F0),
                        onClick = { onNavigate("invoices") }
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(sale.invoiceNumber, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold)
                                Text(
                                    "${sale.customerName} • ${DateUtils.shortDate(sale.createdAt)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    CurrencyFormatter.bdt(sale.grandTotal),
                                    fontWeight = FontWeight.ExtraBold,
                                    color = PrimaryBlue,
                                    style = MaterialTheme.typography.titleMedium
                                )
                                if (sale.dueAmount > 0) {
                                    Text("${t.due}: ${CurrencyFormatter.bdt(sale.dueAmount)}", style = MaterialTheme.typography.labelMedium, color = ErrorRed, fontWeight = FontWeight.Bold)
                                } else {
                                    Text(t.paid, style = MaterialTheme.typography.labelMedium, color = SuccessGreen, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }

            // Staff Management Button at very end (if owner)
            if (state.capabilities.canManageStaff) {
                item {
                    HomeQuickBlueWhiteButton(
                        label = t.addSalesman,
                        icon = Icons.Rounded.PersonAdd,
                        accentColor = PrimaryBlue,
                        filledBlue = false,
                        onClick = { showAddSalesmanDialog = true },
                        modifier = Modifier.fillMaxWidth(),
                        testTag = "dash_add_salesman_btn"
                    )
                }
            }
        }
    }

    if (showDatePicker) {
        BusinessDatePickerDialog(
            initialDateKey = selectedDateKey,
            confirmLabel = t.done,
            cancelLabel = t.cancel,
            onDateSelected = { vm.setSelectedDateKey(it) },
            onDismiss = { showDatePicker = false }
        )
    }

    if (showManualSaleDialog) {
        AddManualSaleDialog(
            customers = state.customers,
            selectedDateKey = selectedDateKey,
            languageCode = languageCode,
            onSave = { amount, paid, customer, newName, newPhone, method, note ->
                vm.addManualSale(amount, paid, customer, newName, newPhone, method, note, selectedDateKey)
                showManualSaleDialog = false
            },
            onDismiss = { showManualSaleDialog = false }
        )
    }

    if (showAddDueDialog) {
        AddManualDueDialog(
            customers = state.customers,
            preselectedCustomer = null,
            languageCode = languageCode,
            onSave = { existingCust, newName, newPhone, newAddress, amount, note ->
                vm.addManualCustomerDue(existingCust, newName, newPhone, newAddress, amount, note)
                showAddDueDialog = false
            },
            onDismiss = { showAddDueDialog = false }
        )
    }

    if (showDailyExpenseDialog) {
        var expCategory by remember { mutableStateOf(if (languageCode == "bn") "চা-নাস্তা" else "Snacks") }
        var expAmount by remember { mutableStateOf("") }
        var expDesc by remember { mutableStateOf("") }
        var expMethod by remember { mutableStateOf("cash") }

        val quickExpenseTags = if (languageCode == "bn") {
            listOf("দোকান ভাড়া", "বিদ্যুৎ বিল", "চা-নাস্তা", "কর্মচারী বিল", "যাতায়াত")
        } else {
            listOf("Shop Rent", "Electricity", "Snacks", "Staff Bill", "Transport")
        }

        AlertDialog(
            onDismissRequest = { showDailyExpenseDialog = false },
            title = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(t.recordDailyExpenseTitle, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
                    IconButton(onClick = { showDailyExpenseDialog = false }) {
                        Icon(Icons.Rounded.Close, contentDescription = t.close)
                    }
                }
            },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()).imePadding(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("${t.date}: ${DateUtils.displayDate(selectedDateKey, languageCode)}", style = MaterialTheme.typography.labelLarge, color = PrimaryBlue, fontWeight = FontWeight.ExtraBold)
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        quickExpenseTags.forEach { tag ->
                            FilterChip(
                                selected = expCategory == tag,
                                onClick = { expCategory = tag },
                                label = { Text(tag, fontWeight = FontWeight.Bold) },
                                colors = hisabBlueChipColors()
                            )
                        }
                    }
                    OutlinedTextField(
                        value = expCategory,
                        onValueChange = { expCategory = it },
                        label = { Text(t.expenseCategoryHint) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = expAmount,
                        onValueChange = { expAmount = it },
                        label = { Text(t.expenseAmountHint) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("cash", "bkash", "nagad", "bank").forEach { m ->
                            FilterChip(
                                selected = expMethod == m,
                                onClick = { expMethod = m },
                                label = { Text(m.uppercase(), fontWeight = FontWeight.Bold) },
                                colors = hisabBlueChipColors()
                            )
                        }
                    }
                    OutlinedTextField(
                        value = expDesc,
                        onValueChange = { expDesc = it },
                        label = { Text(t.expenseDescHint) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val amt = CurrencyFormatter.parseAmount(expAmount) ?: 0.0
                        if (expCategory.isNotBlank() && amt > 0) {
                            vm.addExpense(expCategory.trim(), amt, selectedDateKey, expMethod, expDesc.trim())
                            showDailyExpenseDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue, contentColor = Color.White)
                ) { Text(t.save, fontWeight = FontWeight.ExtraBold) }
            },
            dismissButton = {
                OutlinedButton(onClick = { showDailyExpenseDialog = false }) { Text(t.cancel, fontWeight = FontWeight.Bold) }
            }
        )
    }

    if (showAddSalesmanDialog) {
        AddSalesmanDialog(
            vm = vm,
            state = state,
            languageCode = languageCode,
            onDismiss = { showAddSalesmanDialog = false }
        )
    }
}

@Composable
fun AddManualSaleDialog(
    customers: List<CustomerDto>,
    selectedDateKey: String,
    languageCode: String,
    onSave: (
        saleAmount: Double,
        paidAmount: Double,
        customer: CustomerDto?,
        newCustomerName: String,
        newCustomerPhone: String,
        paymentMethod: String,
        note: String
    ) -> Unit,
    onDismiss: () -> Unit
) {
    val t = L10n.of(languageCode)
    var saleAmountStr by remember { mutableStateOf("") }
    var paidAmountStr by remember { mutableStateOf("") }
    var selectedCustomer by remember { mutableStateOf<CustomerDto?>(null) }
    var newCustomerName by remember { mutableStateOf("") }
    var newCustomerPhone by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var paymentMethod by remember { mutableStateOf("cash") }

    val saleAmount = CurrencyFormatter.parseAmount(saleAmountStr) ?: 0.0
    val paidAmount = if (paidAmountStr.isBlank()) saleAmount else (CurrencyFormatter.parseAmount(paidAmountStr) ?: 0.0)
    val dueAmount = (saleAmount - paidAmount).coerceAtLeast(0.0)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    t.manualSaleDialogTitle,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.ExtraBold,
                    color = PrimaryBlue,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = t.close)
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()).imePadding(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    "${t.date}: ${DateUtils.displayDate(selectedDateKey, languageCode)}",
                    style = MaterialTheme.typography.labelLarge,
                    color = PrimaryBlue,
                    fontWeight = FontWeight.ExtraBold
                )
                OutlinedTextField(
                    value = saleAmountStr,
                    onValueChange = { saleAmountStr = it },
                    label = { Text(t.manualSaleAmountHint) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("manual_sale_amount_input")
                )
                OutlinedTextField(
                    value = paidAmountStr,
                    onValueChange = { paidAmountStr = it },
                    label = { Text(t.paidAmountLabel) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (saleAmount > 0.0) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        color = (if (dueAmount > 0.0) WarningAmber else SuccessGreen).copy(alpha = 0.12f)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(t.dueAmountLabel, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
                            Text(
                                CurrencyFormatter.bdt(dueAmount),
                                fontWeight = FontWeight.ExtraBold,
                                color = if (dueAmount > 0.0) ErrorRed else SuccessGreen,
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text(t.manualSaleNoteHint) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text(t.paymentMethodLabel, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("cash", "bkash", "nagad", "bank").forEach { m ->
                        FilterChip(
                            selected = paymentMethod == m,
                            onClick = { paymentMethod = m },
                            label = { Text(m.uppercase(), fontWeight = FontWeight.Bold) },
                            colors = hisabBlueChipColors()
                        )
                    }
                }

                if (customers.isNotEmpty()) {
                    Text(t.selectSavedCustomer, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = selectedCustomer == null,
                            onClick = { selectedCustomer = null },
                            label = { Text(t.walkInCustomer, fontWeight = FontWeight.Bold) },
                            colors = hisabBlueChipColors()
                        )
                        customers.take(12).forEach { cust ->
                            FilterChip(
                                selected = selectedCustomer?.id == cust.id,
                                onClick = { selectedCustomer = cust },
                                label = { Text(cust.name, fontWeight = FontWeight.Bold) },
                                colors = hisabBlueChipColors()
                            )
                        }
                    }
                }

                if (selectedCustomer == null) {
                    OutlinedTextField(
                        value = newCustomerName,
                        onValueChange = { newCustomerName = it },
                        label = { Text(t.customerNameOptional) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = newCustomerPhone,
                        onValueChange = { newCustomerPhone = it },
                        label = { Text(t.customerPhoneOptional) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (saleAmount > 0.0) {
                        onSave(
                            saleAmount,
                            paidAmount.coerceIn(0.0, saleAmount),
                            selectedCustomer,
                            newCustomerName,
                            newCustomerPhone,
                            paymentMethod,
                            note
                        )
                    }
                },
                enabled = saleAmount > 0.0,
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue, contentColor = Color.White)
            ) {
                Text(t.save, fontWeight = FontWeight.ExtraBold)
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) { Text(t.cancel, fontWeight = FontWeight.Bold) }
        }
    )
}

@Composable
fun AddManualDueDialog(
    customers: List<CustomerDto>,
    preselectedCustomer: CustomerDto?,
    languageCode: String,
    onSave: (
        existingCustomer: CustomerDto?,
        newName: String,
        newPhone: String,
        newAddress: String,
        dueAmount: Double,
        note: String
    ) -> Unit,
    onDismiss: () -> Unit
) {
    val t = L10n.of(languageCode)
    var useExisting by remember(preselectedCustomer, customers) {
        mutableStateOf(preselectedCustomer != null || customers.isNotEmpty())
    }
    var selectedCust by remember(preselectedCustomer, customers) {
        mutableStateOf(preselectedCustomer ?: customers.firstOrNull())
    }
    var searchCust by remember { mutableStateOf("") }
    var newName by remember { mutableStateOf("") }
    var newPhone by remember { mutableStateOf("") }
    var newAddress by remember { mutableStateOf("") }
    var dueAmountStr by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }

    val dueAmount = CurrencyFormatter.parseAmount(dueAmountStr) ?: 0.0
    val filteredCustomers = remember(customers, searchCust) {
        if (searchCust.isBlank()) customers
        else customers.filter { it.name.contains(searchCust, true) || it.phone.contains(searchCust, true) }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    t.addNewDueDialogTitle,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.ExtraBold,
                    color = PrimaryBlue,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = t.close)
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()).imePadding(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (customers.isNotEmpty() && preselectedCustomer == null) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = useExisting,
                            onClick = { useExisting = true },
                            label = { Text(t.existingCustomerLabel, fontWeight = FontWeight.Bold) },
                            colors = hisabBlueChipColors(),
                            modifier = Modifier.weight(1f)
                        )
                        FilterChip(
                            selected = !useExisting,
                            onClick = { useExisting = false },
                            label = { Text(t.newCustomerLabel, fontWeight = FontWeight.Bold) },
                            colors = hisabBlueChipColors(),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                if (useExisting && customers.isNotEmpty()) {
                    if (preselectedCustomer == null && customers.size > 4) {
                        OutlinedTextField(
                            value = searchCust,
                            onValueChange = { searchCust = it },
                            placeholder = { Text(t.searchCustomerHint) },
                            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        filteredCustomers.take(15).forEach { cust ->
                            FilterChip(
                                selected = selectedCust?.id == cust.id,
                                onClick = { selectedCust = cust },
                                label = { Text(cust.name, fontWeight = FontWeight.Bold) },
                                colors = hisabBlueChipColors()
                            )
                        }
                    }
                    selectedCust?.let { cust ->
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            color = PrimaryBlue.copy(alpha = 0.08f)
                        ) {
                            Text(
                                text = "${cust.name} • ${t.due}: ${CurrencyFormatter.bdt(cust.currentDue)}",
                                style = MaterialTheme.typography.labelLarge,
                                color = PrimaryBlue,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                } else {
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it },
                        label = { Text(t.customerNameRequired) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = newPhone,
                        onValueChange = { newPhone = it },
                        label = { Text(t.mobileNumberLabel) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = newAddress,
                        onValueChange = { newAddress = it },
                        label = { Text(t.addressLabel) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                OutlinedTextField(
                    value = dueAmountStr,
                    onValueChange = { dueAmountStr = it },
                    label = { Text(t.newDueAmountHint) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("manual_due_amount_input")
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text(t.expenseDescHint) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            val valid = dueAmount > 0.0 && ((useExisting && selectedCust != null) || (!useExisting && newName.isNotBlank()))
            Button(
                onClick = {
                    if (valid) {
                        onSave(
                            if (useExisting) selectedCust else null,
                            newName,
                            newPhone,
                            newAddress,
                            dueAmount,
                            note
                        )
                    }
                },
                enabled = valid,
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue, contentColor = Color.White)
            ) {
                Text(t.save, fontWeight = FontWeight.ExtraBold)
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) { Text(t.cancel, fontWeight = FontWeight.Bold) }
        }
    )
}

private data class DashboardComputedStats(
    val selectedDateSales: Double,
    val selectedMonthSales: Double,
    val selectedYearSales: Double,
    val selectedDateCogs: Double,
    val selectedDateExpense: Double,
    val selectedMonthExpense: Double,
    val selectedDateTotalCosting: Double,
    val selectedDateNetProfit: Double,
    val selectedMonthNetProfit: Double,
    val selectedDatePurchases: Double,
    val selectedMonthPurchases: Double,
    val selectedDateRevenue: Double,
    val selectedMonthRevenue: Double,
    val selectedMonthNewDue: Double,
    val selectedMonthDueCollected: Double,
    val selectedDateInvoiceCount: Int,
    val selectedMonthInvoiceCount: Int,
    val selectedMonthProductEntryQty: Double,
    val selectedMonthProductEntryValue: Double,
    val periodSales: Double,
    val periodRevenue: Double,
    val periodPurchases: Double,
    val periodProfit: Double,
    val selectedDateSalesList: List<SaleDto>
)

@Composable
private fun HomeQuickBlueWhiteButton(
    label: String,
    icon: ImageVector,
    accentColor: Color,
    filledBlue: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    testTag: String
) {
    val bgColor = if (filledBlue) PrimaryBlue else MaterialTheme.colorScheme.surface
    val textColor = if (filledBlue) Color.White else PrimaryBlue
    val iconContainer = if (filledBlue) Color.White.copy(alpha = 0.2f) else accentColor.copy(alpha = 0.14f)
    val iconTint = if (filledBlue) Color.White else accentColor

    Surface(
        modifier = modifier
            .height(58.dp)
            .border(1.4.dp, if (filledBlue) PrimaryBlue else PrimaryBlue.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag(testTag),
        shape = RoundedCornerShape(16.dp),
        color = bgColor,
        tonalElevation = 2.dp,
        shadowElevation = 2.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(iconContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = label, tint = iconTint, modifier = Modifier.size(20.dp))
            }
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                color = textColor,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun BoldDashboardKpiCard(
    title: String,
    value: String,
    monthlyFooter: String,
    icon: ImageVector,
    accentColor: Color,
    modifier: Modifier = Modifier,
    containerColor: Color? = null,
    borderColor: Color? = null,
    onClick: (() -> Unit)? = null
) {
    HisabNexaCard(
        modifier = modifier,
        containerColor = containerColor,
        borderColor = borderColor,
        onClick = onClick
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = value,
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(accentColor.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = title, tint = accentColor, modifier = Modifier.size(20.dp))
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(8.dp),
            color = accentColor.copy(alpha = 0.09f)
        ) {
            Text(
                text = monthlyFooter,
                style = MaterialTheme.typography.labelSmall,
                color = accentColor,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
            )
        }
    }
}

@Composable
private fun SummaryMetricRow(
    label: String,
    value: String,
    valueColor: Color,
    bold: Boolean = false
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = if (bold) FontWeight.ExtraBold else FontWeight.Bold
        )
        Text(
            value,
            style = if (bold) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.ExtraBold,
            color = valueColor
        )
    }
}

@Composable
private fun ShopStockValueHighlightCard(
    title: String,
    primaryValue: String,
    costLabel: String,
    costValue: String,
    sellingLabel: String,
    sellingValue: String,
    qtyLabel: String,
    qtyValue: String,
    monthlyEntryText: String,
    showCostBreakdown: Boolean,
    footerHint: String,
    onClick: () -> Unit
) {
    HisabNexaCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("dash_stock_value_card"),
        containerColor = Color(0xFFEAF2FF),
        borderColor = Color(0xFF93C5FD),
        onClick = onClick
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = PrimaryBlue,
                    fontWeight = FontWeight.ExtraBold
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = primaryValue,
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(PrimaryBlue.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Rounded.AccountBalanceWallet,
                    contentDescription = title,
                    tint = PrimaryBlue,
                    modifier = Modifier.size(24.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (showCostBreakdown) {
                Surface(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp),
                    color = PrimaryBlue.copy(alpha = 0.08f)
                ) {
                    Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                        Text(
                            text = costLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = costValue,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = PrimaryBlue,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            Surface(
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(10.dp),
                color = SuccessGreen.copy(alpha = 0.10f)
            ) {
                Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                    Text(
                        text = sellingLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = sellingValue,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = SuccessGreen,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Surface(
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(10.dp),
                color = RoyalBlue.copy(alpha = 0.09f)
            ) {
                Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                    Text(
                        text = qtyLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = qtyValue,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = RoyalBlue,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(10.dp),
            color = PrimaryBlue.copy(alpha = 0.09f)
        ) {
            Text(
                text = monthlyEntryText,
                style = MaterialTheme.typography.labelMedium,
                color = PrimaryBlue,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
            )
        }

        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = footerHint,
                style = MaterialTheme.typography.labelMedium,
                color = PrimaryBlue,
                fontWeight = FontWeight.ExtraBold
            )
            Spacer(modifier = Modifier.width(4.dp))
            Icon(
                Icons.AutoMirrored.Rounded.ArrowForward,
                contentDescription = null,
                tint = PrimaryBlue,
                modifier = Modifier.size(15.dp)
            )
        }
    }
}
