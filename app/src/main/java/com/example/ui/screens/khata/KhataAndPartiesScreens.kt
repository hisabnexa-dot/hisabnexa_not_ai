package com.example.ui.screens.khata

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.core.export.ExportShareHelper
import com.example.core.model.CustomerDto
import com.example.core.model.InvoiceDto
import com.example.core.model.LedgerEntryDto
import com.example.core.model.SupplierDto
import com.example.core.util.CurrencyFormatter
import com.example.core.util.DateUtils
import com.example.core.util.L10n
import com.example.ui.components.*
import com.example.ui.screens.dashboard.AddManualDueDialog
import com.example.ui.screens.finance.FullScreenCustomerAllInvoicesDialog
import com.example.ui.screens.finance.FullScreenInvoiceDialog
import com.example.ui.theme.*
import com.example.ui.viewmodel.HisabNexaUiState
import com.example.ui.viewmodel.HisabNexaViewModel
import kotlinx.coroutines.launch

@Composable
fun KhataCashbookScreen(state: HisabNexaUiState, languageCode: String = "bn") {
    val t = L10n.of(languageCode)
    var filterMode by remember { mutableStateOf("all") }
    val cashIn = state.payments.filter { it.direction == "in" }.sumOf { it.amount } + state.incomeList.sumOf { it.amount }
    val cashOut = state.payments.filter { it.direction == "out" }.sumOf { it.amount } + state.expenses.sumOf { it.amount }
    val cashBalance = cashIn - cashOut

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(t.hisabKhata, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        }
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                KpiStatCard(
                    if (languageCode == "bn") "নগদ জমা" else "Cash In",
                    CurrencyFormatter.bdt(cashIn),
                    Icons.Rounded.ArrowDownward,
                    SuccessGreen,
                    modifier = Modifier.weight(1f)
                )
                KpiStatCard(
                    if (languageCode == "bn") "নগদ খরচ" else "Cash Out",
                    CurrencyFormatter.bdt(cashOut),
                    Icons.Rounded.ArrowUpward,
                    ErrorRed,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                KpiStatCard(
                    if (languageCode == "bn") "ক্যাশ ব্যালেন্স" else "Cash Balance",
                    CurrencyFormatter.bdt(cashBalance),
                    Icons.Rounded.AccountBalanceWallet,
                    PrimaryBlue,
                    modifier = Modifier.weight(1f)
                )
                KpiStatCard(
                    t.customerDue,
                    CurrencyFormatter.bdt(state.dashboard.totalCustomerDue),
                    Icons.Rounded.People,
                    WarningAmber,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    "all" to t.all,
                    "in" to (if (languageCode == "bn") "জমা" else "Cash In"),
                    "out" to (if (languageCode == "bn") "প্রদান" else "Cash Out"),
                    "expenses" to t.totalExpenses,
                    "income" to t.totalIncome
                ).forEach { (key, label) ->
                    FilterChip(
                        selected = filterMode == key,
                        onClick = { filterMode = key },
                        label = { Text(label, fontWeight = FontWeight.SemiBold) },
                        colors = hisabBlueChipColors()
                    )
                }
            }
        }
        if (filterMode == "all" || filterMode == "in" || filterMode == "out") {
            val filtered = state.payments.filter {
                filterMode == "all" || (filterMode == "in" && it.direction == "in") || (filterMode == "out" && it.direction == "out")
            }
            items(filtered) { p ->
                HisabNexaCard(modifier = Modifier.fillMaxWidth()) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column {
                            Text(p.partyName, fontWeight = FontWeight.Bold)
                            Text("${p.receiptNumber} • ${p.paymentMethod.uppercase()} • ${DateUtils.shortDate(p.createdAt)}", style = MaterialTheme.typography.bodySmall)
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
        if (filterMode == "all" || filterMode == "expenses") {
            items(state.expenses) { e ->
                HisabNexaCard(modifier = Modifier.fillMaxWidth()) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column {
                            Text(e.category, fontWeight = FontWeight.SemiBold)
                            Text("${e.expenseDate} • ${e.description}", style = MaterialTheme.typography.bodySmall)
                        }
                        Text("-${CurrencyFormatter.bdt(e.amount)}", color = ErrorRed, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        if (filterMode == "all" || filterMode == "income") {
            items(state.incomeList) { inc ->
                HisabNexaCard(modifier = Modifier.fillMaxWidth()) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column {
                            Text(inc.category, fontWeight = FontWeight.SemiBold)
                            Text("${inc.incomeDate} • ${inc.description}", style = MaterialTheme.typography.bodySmall)
                        }
                        Text("+${CurrencyFormatter.bdt(inc.amount)}", color = SuccessGreen, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
fun CustomersScreen(
    vm: HisabNexaViewModel,
    state: HisabNexaUiState,
    languageCode: String = "bn"
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val t = L10n.of(languageCode)

    var query by remember { mutableStateOf("") }
    var showAddDialog by remember { mutableStateOf(false) }
    var showAddDueDialog by remember { mutableStateOf(false) }
    var preselectedDueCustomer by remember { mutableStateOf<CustomerDto?>(null) }
    var selectedCustomer by remember { mutableStateOf<CustomerDto?>(null) }
    var ledgerEntries by remember { mutableStateOf<List<LedgerEntryDto>>(emptyList()) }
    var showCollectDialog by remember { mutableStateOf<CustomerDto?>(null) }
    var previewSingleInvoice by remember { mutableStateOf<InvoiceDto?>(null) }
    var showAllInvoicesFullScreenFor by remember { mutableStateOf<CustomerDto?>(null) }

    val filtered = remember(state.customers, query) {
        state.customers.filter { it.name.contains(query, true) || it.phone.contains(query, true) }
    }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Text("${t.customers} (${state.customers.size})", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold)
        Spacer(modifier = Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GradientPrimaryButton(
                text = t.addCustomer,
                onClick = { showAddDialog = true },
                icon = Icons.Rounded.PersonAdd,
                modifier = Modifier.weight(1f),
                testTag = "add_customer_btn"
            )
            OutlinedButton(
                onClick = {
                    preselectedDueCustomer = null
                    showAddDueDialog = true
                },
                modifier = Modifier.weight(1f).height(48.dp).testTag("customers_add_due_btn"),
                shape = RoundedCornerShape(14.dp),
                border = androidx.compose.foundation.BorderStroke(1.4.dp, PrimaryBlue)
            ) {
                Icon(Icons.Rounded.PostAdd, contentDescription = t.addNewDueBtn, tint = PrimaryBlue, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(t.addNewDueBtn, color = PrimaryBlue, fontWeight = FontWeight.ExtraBold, maxLines = 1)
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text(t.searchCustomerHint) },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(12.dp))

        if (filtered.isEmpty()) {
            EmptyStateView(t.noCustomersFound, t.noCustomersSub, t.addCustomer, { showAddDialog = true })
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(filtered) { cust ->
                    HisabNexaCard(
                        modifier = Modifier.fillMaxWidth(),
                        containerColor = if (cust.currentDue > 0) Color(0xFFFFF8F8) else Color(0xFFF4FAFF),
                        borderColor = if (cust.currentDue > 0) ErrorRed.copy(alpha = 0.25f) else PrimaryBlue.copy(alpha = 0.22f),
                        onClick = {
                            selectedCustomer = cust
                            scope.launch {
                                val bizId = state.activeBusiness?.id ?: return@launch
                                ledgerEntries = vm.loadCustomerLedgers(bizId, cust)
                            }
                        }
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = cust.name,
                                    fontWeight = FontWeight.ExtraBold,
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = cust.phone.ifBlank { "-" },
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = PrimaryBlue,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (cust.address.isNotBlank()) {
                                    Text(
                                        text = cust.address,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = (if (cust.currentDue > 0) ErrorRed else SuccessGreen).copy(alpha = 0.12f)
                            ) {
                                Text(
                                    text = "${t.due}: ${CurrencyFormatter.bdt(cust.currentDue)}",
                                    color = if (cust.currentDue > 0) ErrorRed else SuccessGreen,
                                    fontWeight = FontWeight.ExtraBold,
                                    style = MaterialTheme.typography.labelLarge,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                        Spacer(modifier = Modifier.height(6.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    preselectedDueCustomer = cust
                                    showAddDueDialog = true
                                },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                shape = RoundedCornerShape(10.dp),
                                border = androidx.compose.foundation.BorderStroke(1.dp, ErrorRed.copy(alpha = 0.5f))
                            ) {
                                Text(
                                    if (languageCode == "bn") "+ বাকি" else "+ Due",
                                    color = ErrorRed,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1
                                )
                            }
                            FilledTonalButton(
                                onClick = { showCollectDialog = cust },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = PrimaryBlue.copy(alpha = 0.12f),
                                    contentColor = PrimaryBlue
                                )
                            ) {
                                Text(
                                    t.collectDueBtn,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1
                                )
                            }
                            IconButton(onClick = { vm.deleteCustomer(cust.id) }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = t.delete, tint = ErrorRed)
                            }
                            Spacer(modifier = Modifier.weight(1f))
                            // Direct Phone Call Icon Button placed cleanly at the end
                            FilledTonalIconButton(
                                onClick = {
                                    val phone = cust.phone.trim()
                                    if (phone.isNotBlank()) {
                                        runCatching {
                                            val dialIntent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$phone"))
                                            context.startActivity(dialIntent)
                                        }
                                    } else {
                                        vm.showError(t.noPhoneWarning)
                                    }
                                },
                                colors = IconButtonDefaults.filledTonalIconButtonColors(
                                    containerColor = SuccessGreen.copy(alpha = 0.14f),
                                    contentColor = SuccessGreen
                                ),
                                modifier = Modifier.testTag("call_customer_${cust.id}")
                            ) {
                                Icon(
                                    Icons.Rounded.Call,
                                    contentDescription = t.callCustomerDesc,
                                    tint = SuccessGreen
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        var name by remember { mutableStateOf("") }
        var phone by remember { mutableStateOf("") }
        var address by remember { mutableStateOf("") }
        var opening by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text(t.addCustomer, fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()).imePadding(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text(t.customerNameRequired) })
                    OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text(t.mobileNumberLabel) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone))
                    OutlinedTextField(value = address, onValueChange = { address = it }, label = { Text(t.addressLabel) })
                    OutlinedTextField(value = opening, onValueChange = { opening = it }, label = { Text(t.previousDueLabel) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (name.isNotBlank()) {
                        vm.addCustomer(name, phone, address, CurrencyFormatter.parseAmount(opening) ?: 0.0)
                        showAddDialog = false
                    }
                }) { Text(t.save) }
            },
            dismissButton = { TextButton(onClick = { showAddDialog = false }) { Text(t.cancel) } }
        )
    }

    if (showAddDueDialog) {
        AddManualDueDialog(
            customers = state.customers,
            preselectedCustomer = preselectedDueCustomer,
            languageCode = languageCode,
            onSave = { existingCust, newName, newPhone, newAddress, amount, note ->
                vm.addManualCustomerDue(existingCust, newName, newPhone, newAddress, amount, note)
                showAddDueDialog = false
                preselectedDueCustomer = null
            },
            onDismiss = {
                showAddDueDialog = false
                preselectedDueCustomer = null
            }
        )
    }

    showCollectDialog?.let { cust ->
        var amount by remember { mutableStateOf(cust.currentDue.toString()) }
        var method by remember { mutableStateOf("cash") }
        var note by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCollectDialog = null },
            title = { Text("${t.collectDueBtn} — ${cust.name}") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()).imePadding(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("${t.due}: ${CurrencyFormatter.bdt(cust.currentDue)}", fontWeight = FontWeight.Bold, color = ErrorRed)
                    OutlinedTextField(value = amount, onValueChange = { amount = it }, label = { Text(t.paidAmountLabel) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("cash", "bkash", "nagad", "bank").forEach { m ->
                            FilterChip(
                                selected = method == m,
                                onClick = { method = m },
                                label = { Text(m.uppercase(), fontWeight = FontWeight.SemiBold) },
                                colors = hisabBlueChipColors()
                            )
                        }
                    }
                    OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text(t.expenseDescHint) })
                }
            },
            confirmButton = {
                Button(onClick = {
                    val amt = CurrencyFormatter.parseAmount(amount) ?: 0.0
                    if (amt > 0) {
                        vm.recordPayment("customer", cust.id, amt, method, note)
                        showCollectDialog = null
                    }
                }) { Text(t.save) }
            },
            dismissButton = { TextButton(onClick = { showCollectDialog = null }) { Text(t.cancel) } }
        )
    }

    selectedCustomer?.let { rawCust ->
        val cust = state.customers.find { it.id == rawCust.id } ?: rawCust
        val customerSaleIds = remember(state.sales, cust.id) {
            state.sales.filter { it.customerId == cust.id }.map { it.id }.toSet()
        }
        val customerInvoices = remember(state.invoices, customerSaleIds, cust) {
            state.invoices.filter { inv ->
                inv.saleId in customerSaleIds ||
                    (cust.phone.isNotBlank() && inv.customerPhone.trim() == cust.phone.trim()) ||
                    inv.customerName.equals(cust.name.trim(), ignoreCase = true)
            }
        }

        // Aggregated purchased products for this customer
        val purchasedProducts = remember(customerInvoices) {
            data class ProdAgg(val name: String, val unit: String, var qty: Double = 0.0, var total: Double = 0.0)
            val map = linkedMapOf<String, ProdAgg>()
            customerInvoices.forEach { inv ->
                inv.itemsSnapshot.forEach { line ->
                    val key = "${line.productName.trim().lowercase()}|${line.unit}"
                    val entry = map.getOrPut(key) { ProdAgg(line.productName, line.unit) }
                    entry.qty += line.quantity
                    entry.total += line.lineTotal
                }
            }
            map.values.map { Triple(it.name, "${if (it.qty % 1.0 == 0.0) it.qty.toInt() else it.qty} ${it.unit}", it.total) }
        }

        Dialog(
            onDismissRequest = { selectedCustomer = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth(0.95f)
                    .fillMaxHeight(0.90f),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 10.dp
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    // Header Bar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(PrimaryBlue)
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                cust.name,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White
                            )
                            Text(
                                "${cust.phone.ifBlank { "-" }} • ${t.due}: ${CurrencyFormatter.bdt(cust.currentDue)}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = CyanAccent,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        IconButton(onClick = { selectedCustomer = null }) {
                            Icon(Icons.Rounded.Close, contentDescription = t.close, tint = Color.White)
                        }
                    }

                    LazyColumn(
                        modifier = Modifier.weight(1f).padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // Primary Full-Screen All-Invoices PDF Action + Collect Due
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = { showAllInvoicesFullScreenFor = cust },
                                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue, contentColor = Color.White),
                                    modifier = Modifier.fillMaxWidth().height(50.dp).testTag("customer_all_invoices_pdf_btn")
                                ) {
                                    Icon(Icons.Rounded.PictureAsPdf, contentDescription = null)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        if (languageCode == "bn")
                                            "সব ইনভয়েস ও পণ্য (ফুল-স্ক্রিন PDF • শেয়ার / প্রিন্ট)"
                                        else
                                            "All Invoices & Products (Full-Screen PDF • Share / Print)",
                                        fontWeight = FontWeight.Bold
                                    )
                                }

                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(
                                        onClick = {
                                            val pdf = ExportShareHelper.generateCustomerStatementPdf(
                                                context,
                                                state.activeBusiness?.name.orEmpty(),
                                                cust.name,
                                                cust.phone,
                                                cust.currentDue,
                                                ledgerEntries
                                            )
                                            ExportShareHelper.printPdf(context, pdf, "Statement_${cust.name}")
                                        },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Rounded.Print, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(t.print, fontWeight = FontWeight.Bold)
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            val pdf = ExportShareHelper.generateCustomerStatementPdf(
                                                context,
                                                state.activeBusiness?.name.orEmpty(),
                                                cust.name,
                                                cust.phone,
                                                cust.currentDue,
                                                ledgerEntries
                                            )
                                            ExportShareHelper.shareToWhatsApp(
                                                context,
                                                "Statement ${cust.name}: ${t.due} ${CurrencyFormatter.bdt(cust.currentDue)}",
                                                pdf
                                            )
                                        },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Rounded.Chat, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(t.whatsapp, fontWeight = FontWeight.Bold)
                                    }
                                }

                                OutlinedButton(
                                    onClick = {
                                        preselectedDueCustomer = cust
                                        showAddDueDialog = true
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                    border = androidx.compose.foundation.BorderStroke(1.2.dp, PrimaryBlue)
                                ) {
                                    Icon(Icons.Rounded.PostAdd, contentDescription = t.addNewDueBtn, tint = PrimaryBlue, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(t.addNewDueBtn, color = PrimaryBlue, fontWeight = FontWeight.ExtraBold)
                                }
                            }
                        }

                        // Purchased Products Breakdown
                        item {
                            Text(
                                if (languageCode == "bn")
                                    "কাস্টমারের কেনা পণ্যসমূহ (${purchasedProducts.size} ধরনের)"
                                else
                                    "Purchased Products (${purchasedProducts.size})",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = PrimaryBlue
                            )
                        }
                        if (purchasedProducts.isEmpty()) {
                            item {
                                Text(
                                    if (languageCode == "bn") "এই কাস্টমারের এখনো কোনো পণ্যের ইনভয়েস নেই।"
                                    else "No purchased products recorded for this customer yet.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        } else {
                            items(purchasedProducts) { (pName, qtyStr, totalAmount) ->
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = PrimaryBlue.copy(alpha = 0.06f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(pName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                                        StatusPillBadge(label = qtyStr, color = PrimaryBlue)
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(CurrencyFormatter.bdt(totalAmount), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }

                        // Customer Invoices List (tap to open full-screen PDF!)
                        item {
                            Text(
                                "${t.invoices} (${customerInvoices.size})",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = PrimaryBlue
                            )
                        }
                        items(customerInvoices) { inv ->
                            HisabNexaCard(
                                modifier = Modifier.fillMaxWidth(),
                                onClick = { previewSingleInvoice = inv }
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(inv.invoiceNumber, fontWeight = FontWeight.Bold, color = PrimaryBlue)
                                        Text("${DateUtils.shortDate(inv.issuedAt)} • ${inv.itemsSnapshot.size} items", style = MaterialTheme.typography.bodySmall)
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text(CurrencyFormatter.bdt(inv.grandTotal), fontWeight = FontWeight.Bold)
                                        Text(
                                            if (inv.dueAmount > 0) "${t.due}: ${CurrencyFormatter.bdt(inv.dueAmount)}" else t.paid,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (inv.dueAmount > 0) ErrorRed else SuccessGreen,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }

                        // Ledger Entries
                        if (ledgerEntries.isNotEmpty()) {
                            item {
                                Text(t.customerLedgerTitle, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = PrimaryBlue)
                            }
                            items(ledgerEntries) { entry ->
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("${DateUtils.shortDate(entry.createdAt)} • ${entry.entryType}", style = MaterialTheme.typography.bodySmall)
                                    Text("Dr ${CurrencyFormatter.bdt(entry.debitAmount)} / Cr ${CurrencyFormatter.bdt(entry.creditAmount)}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                                }
                                HorizontalDivider()
                            }
                        }
                    }

                    // Bottom Close Bar
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        horizontalArrangement = Arrangement.End
                    ) {
                        OutlinedButton(onClick = { selectedCustomer = null }) {
                            Text(t.close, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }

    showAllInvoicesFullScreenFor?.let { cust ->
        val customerSaleIds = remember(state.sales, cust.id) {
            state.sales.filter { it.customerId == cust.id }.map { it.id }.toSet()
        }
        val customerInvoices = remember(state.invoices, customerSaleIds, cust) {
            state.invoices.filter { inv ->
                inv.saleId in customerSaleIds ||
                    (cust.phone.isNotBlank() && inv.customerPhone.trim() == cust.phone.trim()) ||
                    inv.customerName.equals(cust.name.trim(), ignoreCase = true)
            }
        }
        FullScreenCustomerAllInvoicesDialog(
            business = state.activeBusiness,
            customer = cust,
            customerInvoices = customerInvoices,
            languageCode = languageCode,
            onOpenSingleInvoice = { inv -> previewSingleInvoice = inv },
            onDismiss = { showAllInvoicesFullScreenFor = null }
        )
    }

    previewSingleInvoice?.let { inv ->
        FullScreenInvoiceDialog(
            invoice = inv,
            languageCode = languageCode,
            fallbackLogoUrl = state.activeBusiness?.logoUrl,
            onDismiss = { previewSingleInvoice = null }
        )
    }
}

@Composable
fun SuppliersScreen(
    vm: HisabNexaViewModel,
    state: HisabNexaUiState,
    languageCode: String = "bn"
) {
    val t = L10n.of(languageCode)
    var query by remember { mutableStateOf("") }
    var showAddDialog by remember { mutableStateOf(false) }
    var paySupplier by remember { mutableStateOf<SupplierDto?>(null) }

    val filtered = remember(state.suppliers, query) {
        state.suppliers.filter { it.name.contains(query, true) || it.phone.contains(query, true) || it.companyName.contains(query, true) }
    }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("${t.suppliers} (${state.suppliers.size})", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            GradientPrimaryButton(t.addSupplier, onClick = { showAddDialog = true }, icon = Icons.Rounded.AddBusiness, testTag = "add_supplier_btn")
        }
        Spacer(modifier = Modifier.height(10.dp))
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text(t.searchSupplierHint) },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(12.dp))
        if (filtered.isEmpty()) {
            EmptyStateView(t.noSuppliersFound, t.noSuppliersSub, t.addSupplier, { showAddDialog = true })
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(filtered) { sup ->
                    HisabNexaCard(modifier = Modifier.fillMaxWidth()) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(sup.name, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                                Text("${sup.companyName.ifBlank { t.suppliers }} • ${sup.phone}", style = MaterialTheme.typography.bodySmall)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text("${t.due}: ${CurrencyFormatter.bdt(sup.currentDue)}", color = if (sup.currentDue > 0) ErrorRed else SuccessGreen, fontWeight = FontWeight.Bold)
                                Row {
                                    TextButton(onClick = { paySupplier = sup }) { Text(t.payDueBtn, color = RoyalBlue) }
                                    IconButton(onClick = { vm.deleteSupplier(sup.id) }) {
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = t.delete, tint = ErrorRed)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        var name by remember { mutableStateOf("") }
        var company by remember { mutableStateOf("") }
        var phone by remember { mutableStateOf("") }
        var address by remember { mutableStateOf("") }
        var opening by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text(t.addSupplier, fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()).imePadding(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text(t.supplierNameRequired) })
                    OutlinedTextField(value = company, onValueChange = { company = it }, label = { Text(t.companyNameLabel) })
                    OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text(t.mobileNumberLabel) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone))
                    OutlinedTextField(value = address, onValueChange = { address = it }, label = { Text(t.addressLabel) })
                    OutlinedTextField(value = opening, onValueChange = { opening = it }, label = { Text(t.previousDueLabel) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (name.isNotBlank()) {
                        vm.addSupplier(name, phone, company, address, CurrencyFormatter.parseAmount(opening) ?: 0.0)
                        showAddDialog = false
                    }
                }) { Text(t.save) }
            },
            dismissButton = { TextButton(onClick = { showAddDialog = false }) { Text(t.cancel) } }
        )
    }

    paySupplier?.let { sup ->
        var amount by remember { mutableStateOf(sup.currentDue.toString()) }
        var method by remember { mutableStateOf("cash") }
        AlertDialog(
            onDismissRequest = { paySupplier = null },
            title = { Text("${t.payDueBtn} — ${sup.name}") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()).imePadding(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(value = amount, onValueChange = { amount = it }, label = { Text(t.paidAmountLabel) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("cash", "bank", "bkash", "nagad").forEach { m ->
                            FilterChip(
                                selected = method == m,
                                onClick = { method = m },
                                label = { Text(m.uppercase(), fontWeight = FontWeight.SemiBold) },
                                colors = hisabBlueChipColors()
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val amt = CurrencyFormatter.parseAmount(amount) ?: 0.0
                    if (amt > 0) {
                        vm.recordPayment("supplier", sup.id, amt, method, "Supplier payment")
                        paySupplier = null
                    }
                }) { Text(t.save) }
            },
            dismissButton = { TextButton(onClick = { paySupplier = null }) { Text(t.cancel) } }
        )
    }
}
