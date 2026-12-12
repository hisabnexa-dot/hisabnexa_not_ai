package com.example.ui.screens.finance

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.core.export.ExportShareHelper
import com.example.core.model.InvoiceDto
import com.example.core.util.CurrencyFormatter
import com.example.core.util.DateUtils
import com.example.core.util.L10n
import com.example.ui.components.*
import com.example.ui.theme.*
import com.example.ui.viewmodel.HisabNexaUiState
import com.example.ui.viewmodel.HisabNexaViewModel
import kotlinx.coroutines.launch

@Composable
fun InvoicesScreen(
    vm: HisabNexaViewModel,
    state: HisabNexaUiState,
    languageCode: String = "bn"
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val t = L10n.of(languageCode)
    var query by remember { mutableStateOf("") }
    var filterByDate by remember { mutableStateOf(false) }
    var filterDateKey by remember { mutableStateOf(state.selectedDateKey) }
    var showDatePicker by remember { mutableStateOf(false) }
    var previewInvoice by remember { mutableStateOf<InvoiceDto?>(null) }
    var returnSaleInvoice by remember { mutableStateOf<InvoiceDto?>(null) }

    val filtered = remember(state.invoices, query, filterByDate, filterDateKey) {
        state.invoices.filter { inv ->
            val matchesDate = !filterByDate || DateUtils.isSameLocalDate(inv.issuedAt, filterDateKey)
            val matchesQuery = query.isBlank() ||
                inv.invoiceNumber.contains(query, true) ||
                inv.customerName.contains(query, true) ||
                inv.customerPhone.contains(query, true) ||
                inv.itemsSnapshot.any { it.productName.contains(query, true) }
            matchesDate && matchesQuery
        }
    }

    val filteredTotal = remember(filtered) { filtered.sumOf { it.grandTotal } }
    val filteredDue = remember(filtered) { filtered.sumOf { it.dueAmount } }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "${t.invoices} (${filtered.size}/${state.invoices.size})",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
            Text(
                CurrencyFormatter.bdt(filteredTotal),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                color = PrimaryBlue
            )
        }
        Spacer(modifier = Modifier.height(10.dp))

        // Date-Wise Filter Bar (All Dates / By Date + < Date Picker >)
        HisabNexaCard(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = !filterByDate,
                    onClick = { filterByDate = false },
                    label = {
                        Text(
                            if (languageCode == "bn") "সব ইনভয়েস" else "All Dates",
                            fontWeight = FontWeight.Bold
                        )
                    },
                    colors = hisabBlueChipColors(),
                    modifier = Modifier.testTag("invoices_all_dates_chip")
                )
                FilterChip(
                    selected = filterByDate,
                    onClick = { filterByDate = true },
                    label = {
                        Text(
                            if (languageCode == "bn") "তারিখ অনুযায়ী" else "By Date",
                            fontWeight = FontWeight.Bold
                        )
                    },
                    colors = hisabBlueChipColors(),
                    modifier = Modifier.testTag("invoices_by_date_chip")
                )
                Spacer(modifier = Modifier.weight(1f))
                if (filterByDate && filterDateKey != DateUtils.todayKey()) {
                    TextButton(onClick = { filterDateKey = DateUtils.todayKey() }) {
                        Text(t.today, fontWeight = FontWeight.Bold, color = PrimaryBlue)
                    }
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = {
                    filterDateKey = DateUtils.shiftDate(filterDateKey, -1)
                    filterByDate = true
                }) {
                    Icon(Icons.Rounded.ChevronLeft, contentDescription = t.back, tint = PrimaryBlue)
                }
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { showDatePicker = true }
                        .padding(vertical = 6.dp, horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(Icons.Rounded.CalendarMonth, contentDescription = t.date, tint = PrimaryBlue, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        if (filterByDate) DateUtils.displayDate(filterDateKey, languageCode)
                        else (if (languageCode == "bn") "তারিখ বেছে নিতে ট্যাপ করুন (${DateUtils.displayDate(filterDateKey, languageCode)})"
                        else "Tap to filter by date (${DateUtils.displayDate(filterDateKey, languageCode)})"),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = PrimaryBlue,
                        maxLines = 1
                    )
                }
                IconButton(onClick = {
                    filterDateKey = DateUtils.shiftDate(filterDateKey, 1)
                    filterByDate = true
                }) {
                    Icon(Icons.Rounded.ChevronRight, contentDescription = t.next, tint = PrimaryBlue)
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = {
                Text(
                    if (languageCode == "bn") "ইনভয়েস নং, কাস্টমার, ফোন বা পণ্য খুঁজুন..."
                    else "Search invoice #, customer, phone, or item..."
                )
            },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            trailingIcon = {
                if (query.isNotBlank()) {
                    IconButton(onClick = { query = "" }) {
                        Icon(Icons.Rounded.Clear, contentDescription = t.close)
                    }
                }
            },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("invoices_search_input")
        )
        Spacer(modifier = Modifier.height(10.dp))

        if (filtered.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(PrimaryBlue.copy(alpha = 0.08f))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    "${if (languageCode == "bn") "মোট বিল" else "Total"}: ${CurrencyFormatter.bdt(filteredTotal)}",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = PrimaryBlue
                )
                Text(
                    "${t.due}: ${CurrencyFormatter.bdt(filteredDue)}",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = if (filteredDue > 0) ErrorRed else SuccessGreen
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
        }

        if (filtered.isEmpty()) {
            EmptyStateView(
                t.invoices,
                if (filterByDate) {
                    if (languageCode == "bn") "এই তারিখে কোনো ইনভয়েস পাওয়া যায়নি। অন্য তারিখ দেখুন অথবা 'সব ইনভয়েস' চাপুন।"
                    else "No invoices found on this date. Try another date or tap 'All Dates'."
                } else {
                    if (languageCode == "bn") "নতুন বিক্রি সম্পন্ন করলে অটোমেটিক ইনভয়েস তৈরি হবে।"
                    else "Complete a sale to automatically generate A4 and Thermal invoices."
                }
            )
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(filtered) { inv ->
                    HisabNexaCard(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { previewInvoice = inv }
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(inv.invoiceNumber, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = PrimaryBlue)
                                Text(
                                    "${inv.customerName}${if (inv.customerPhone.isNotBlank()) " (${inv.customerPhone})" else ""} • ${DateUtils.shortDate(inv.issuedAt)}",
                                    style = MaterialTheme.typography.bodySmall
                                )
                                Text(
                                    "${inv.itemsSnapshot.size} items • ${inv.paymentMethod.uppercase()}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(CurrencyFormatter.bdt(inv.grandTotal), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
                                if (inv.dueAmount > 0) {
                                    Text("${t.due}: ${CurrencyFormatter.bdt(inv.dueAmount)}", style = MaterialTheme.typography.labelSmall, color = ErrorRed, fontWeight = FontWeight.Bold)
                                } else {
                                    Text(t.paid, style = MaterialTheme.typography.labelSmall, color = SuccessGreen, fontWeight = FontWeight.Bold)
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                    IconButton(
                                        onClick = {
                                            scope.launch {
                                                val logoBmp = ExportShareHelper.loadLogoBitmap(context, inv.businessLogoUrl ?: state.activeBusiness?.logoUrl)
                                                val pdf = ExportShareHelper.generateInvoicePdf(context, inv, false, logoBmp)
                                                ExportShareHelper.shareFile(context, pdf, "application/pdf", "${t.shopInvoiceTitle} ${inv.invoiceNumber}")
                                            }
                                        },
                                        modifier = Modifier.size(34.dp)
                                    ) {
                                        Icon(Icons.Rounded.Share, contentDescription = t.share, tint = PrimaryBlue, modifier = Modifier.size(18.dp))
                                    }
                                    IconButton(
                                        onClick = {
                                            scope.launch {
                                                val logoBmp = ExportShareHelper.loadLogoBitmap(context, inv.businessLogoUrl ?: state.activeBusiness?.logoUrl)
                                                val pdf = ExportShareHelper.generateInvoicePdf(context, inv, false, logoBmp)
                                                ExportShareHelper.printPdf(context, pdf, inv.invoiceNumber)
                                            }
                                        },
                                        modifier = Modifier.size(34.dp)
                                    ) {
                                        Icon(Icons.Rounded.Print, contentDescription = t.print, tint = RoyalBlue, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDatePicker) {
        BusinessDatePickerDialog(
            initialDateKey = filterDateKey,
            confirmLabel = t.done,
            cancelLabel = t.cancel,
            onDateSelected = {
                filterDateKey = it
                filterByDate = true
            },
            onDismiss = { showDatePicker = false }
        )
    }

    previewInvoice?.let { inv ->
        FullScreenInvoiceDialog(
            invoice = inv,
            languageCode = languageCode,
            fallbackLogoUrl = state.activeBusiness?.logoUrl,
            onReturnClick = {
                returnSaleInvoice = inv
                previewInvoice = null
            },
            onDismiss = { previewInvoice = null }
        )
    }

    returnSaleInvoice?.let { inv ->
        var selectedProdId by remember { mutableStateOf(state.products.firstOrNull()?.id.orEmpty()) }
        var qtyText by remember { mutableStateOf("1") }
        var refundText by remember { mutableStateOf("0") }
        var reason by remember { mutableStateOf("Customer return") }
        AlertDialog(
            onDismissRequest = { returnSaleInvoice = null },
            title = { Text("${inv.invoiceNumber} — ${if (languageCode == "bn") "বিক্রয় রিটার্ন" else "Sales Return"}") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()).imePadding(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        state.products.take(10).forEach { p ->
                            FilterChip(selected = selectedProdId == p.id, onClick = { selectedProdId = p.id }, label = { Text(p.name) }, colors = hisabBlueChipColors())
                        }
                    }
                    OutlinedTextField(value = qtyText, onValueChange = { qtyText = it }, label = { Text(t.stockQtyLabel) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                    OutlinedTextField(value = refundText, onValueChange = { refundText = it }, label = { Text(t.paidAmountLabel) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                    OutlinedTextField(value = reason, onValueChange = { reason = it }, label = { Text(t.expenseDescHint) })
                }
            },
            confirmButton = {
                Button(onClick = {
                    val q = CurrencyFormatter.parseAmount(qtyText) ?: 0.0
                    val ref = CurrencyFormatter.parseAmount(refundText) ?: 0.0
                    if (selectedProdId.isNotBlank() && q > 0) {
                        vm.processSaleReturn(inv.saleId, selectedProdId, q, ref, reason)
                        returnSaleInvoice = null
                    }
                }) { Text(t.save) }
            },
            dismissButton = { TextButton(onClick = { returnSaleInvoice = null }) { Text(t.cancel) } }
        )
    }
}

@Composable
fun ExpensesIncomeScreen(
    vm: HisabNexaViewModel,
    state: HisabNexaUiState,
    languageCode: String = "bn"
) {
    val t = L10n.of(languageCode)
    var tabIndex by remember { mutableIntStateOf(0) }
    var showAddDialog by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(t.expensesIncome, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            GradientPrimaryButton(
                text = if (tabIndex == 0) t.addExpense else (if (languageCode == "bn") "আয় যোগ" else "Add Income"),
                onClick = { showAddDialog = true },
                icon = Icons.Rounded.Add
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
        TabRow(selectedTabIndex = tabIndex) {
            Tab(selected = tabIndex == 0, onClick = { tabIndex = 0 }, text = { Text("${t.totalExpenses} (${CurrencyFormatter.bdt(state.expenses.sumOf { it.amount })})") })
            Tab(selected = tabIndex == 1, onClick = { tabIndex = 1 }, text = { Text("${t.totalIncome} (${CurrencyFormatter.bdt(state.incomeList.sumOf { it.amount })})") })
        }
        Spacer(modifier = Modifier.height(12.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (tabIndex == 0) {
                items(state.expenses) { e ->
                    HisabNexaCard(modifier = Modifier.fillMaxWidth()) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column {
                                Text(e.category, fontWeight = FontWeight.Bold)
                                Text("${e.expenseDate} • ${e.paymentMethod.uppercase()} • ${e.description}", style = MaterialTheme.typography.bodySmall)
                            }
                            Text("-${CurrencyFormatter.bdt(e.amount)}", color = ErrorRed, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            } else {
                items(state.incomeList) { inc ->
                    HisabNexaCard(modifier = Modifier.fillMaxWidth()) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column {
                                Text(inc.category, fontWeight = FontWeight.Bold)
                                Text("${inc.incomeDate} • ${inc.paymentMethod.uppercase()} • ${inc.description}", style = MaterialTheme.typography.bodySmall)
                            }
                            Text("+${CurrencyFormatter.bdt(inc.amount)}", color = SuccessGreen, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        var category by remember { mutableStateOf(if (tabIndex == 0) (if (languageCode == "bn") "দোকান ভাড়া" else "Shop Rent") else (if (languageCode == "bn") "সার্ভিস চার্জ" else "Service Charge")) }
        var amount by remember { mutableStateOf("") }
        var date by remember { mutableStateOf(state.selectedDateKey) }
        var method by remember { mutableStateOf("cash") }
        var desc by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text(if (tabIndex == 0) t.addExpense else (if (languageCode == "bn") "নতুন আয়" else "Record Income")) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()).imePadding(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(value = category, onValueChange = { category = it }, label = { Text(t.expenseCategoryHint) })
                    OutlinedTextField(value = amount, onValueChange = { amount = it }, label = { Text(t.expenseAmountHint) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                    OutlinedTextField(value = date, onValueChange = { date = it }, label = { Text("${t.date} (YYYY-MM-DD)") })
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("cash", "bank", "bkash", "nagad").forEach { m ->
                            FilterChip(selected = method == m, onClick = { method = m }, label = { Text(m.uppercase()) })
                        }
                    }
                    OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text(t.expenseDescHint) })
                }
            },
            confirmButton = {
                Button(onClick = {
                    val amt = CurrencyFormatter.parseAmount(amount) ?: 0.0
                    if (category.isNotBlank() && amt > 0) {
                        if (tabIndex == 0) vm.addExpense(category, amt, date, method, desc)
                        else vm.addIncome(category, amt, date, method, desc)
                        showAddDialog = false
                    }
                }) { Text(t.save) }
            },
            dismissButton = { TextButton(onClick = { showAddDialog = false }) { Text(t.cancel) } }
        )
    }
}

@Composable
fun PaymentsScreen(
    vm: HisabNexaViewModel,
    state: HisabNexaUiState,
    languageCode: String = "bn"
) {
    val t = L10n.of(languageCode)
    var showNewPayment by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(t.payments, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            GradientPrimaryButton(t.collectPayment, onClick = { showNewPayment = true }, icon = Icons.Rounded.Payments)
        }
        Spacer(modifier = Modifier.height(12.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(state.payments) { p ->
                HisabNexaCard(modifier = Modifier.fillMaxWidth()) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column {
                            Text("${p.partyName} (${p.partyType.uppercase()})", fontWeight = FontWeight.Bold)
                            Text("${p.receiptNumber} • ${p.paymentMethod.uppercase()} • ${DateUtils.shortDate(p.createdAt)}", style = MaterialTheme.typography.bodySmall)
                            if (p.referenceNote.isNotBlank()) Text(p.referenceNote, style = MaterialTheme.typography.labelSmall)
                        }
                        Text(
                            "${if (p.direction == "in") "+" else "-"}${CurrencyFormatter.bdt(p.amount)}",
                            color = if (p.direction == "in") SuccessGreen else ErrorRed,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }

    if (showNewPayment) {
        var partyType by remember { mutableStateOf("customer") }
        var selectedPartyId by remember { mutableStateOf(state.customers.firstOrNull()?.id.orEmpty()) }
        var amount by remember { mutableStateOf("") }
        var method by remember { mutableStateOf("cash") }
        var note by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showNewPayment = false },
            title = { Text(t.collectPayment) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()).imePadding(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = partyType == "customer", onClick = {
                            partyType = "customer"
                            selectedPartyId = state.customers.firstOrNull()?.id.orEmpty()
                        }, label = { Text(t.customerDue) })
                        FilterChip(selected = partyType == "supplier", onClick = {
                            partyType = "supplier"
                            selectedPartyId = state.suppliers.firstOrNull()?.id.orEmpty()
                        }, label = { Text(t.supplierDue) })
                    }
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (partyType == "customer") {
                            state.customers.forEach { c ->
                                FilterChip(selected = selectedPartyId == c.id, onClick = { selectedPartyId = c.id }, label = { Text("${c.name} (${CurrencyFormatter.bdt(c.currentDue)})") })
                            }
                        } else {
                            state.suppliers.forEach { s ->
                                FilterChip(selected = selectedPartyId == s.id, onClick = { selectedPartyId = s.id }, label = { Text("${s.name} (${CurrencyFormatter.bdt(s.currentDue)})") })
                            }
                        }
                    }
                    OutlinedTextField(value = amount, onValueChange = { amount = it }, label = { Text(t.paidAmountLabel) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("cash", "bank", "bkash", "nagad", "rocket").forEach { m ->
                            FilterChip(selected = method == m, onClick = { method = m }, label = { Text(m.uppercase()) })
                        }
                    }
                    OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text(t.expenseDescHint) })
                }
            },
            confirmButton = {
                Button(onClick = {
                    val amt = CurrencyFormatter.parseAmount(amount) ?: 0.0
                    if (selectedPartyId.isNotBlank() && amt > 0) {
                        vm.recordPayment(partyType, selectedPartyId, amt, method, note)
                        showNewPayment = false
                    }
                }) { Text(t.save) }
            },
            dismissButton = { TextButton(onClick = { showNewPayment = false }) { Text(t.cancel) } }
        )
    }
}
