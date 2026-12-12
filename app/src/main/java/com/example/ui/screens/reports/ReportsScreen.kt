package com.example.ui.screens.reports

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.export.ExportShareHelper
import com.example.core.util.CurrencyFormatter
import com.example.core.util.DateUtils
import com.example.core.util.L10n
import com.example.ui.components.HisabNexaCard
import com.example.ui.theme.*
import com.example.ui.viewmodel.HisabNexaUiState

@Composable
fun ReportsScreen(state: HisabNexaUiState, languageCode: String = "bn") {
    val context = LocalContext.current
    val t = L10n.of(languageCode)

    val availableReports = remember(state.capabilities, languageCode) {
        buildList {
            add("daily_sales" to if (languageCode == "bn") "দৈনিক বিক্রি" else "Daily Sales")
            add("monthly_sales" to if (languageCode == "bn") "মাসিক বিক্রি" else "Monthly Sales")
            add("yearly_sales" to if (languageCode == "bn") "বাৎসরিক বিক্রি" else "Yearly Sales")
            if (state.capabilities.canManagePurchases) {
                add("purchase" to if (languageCode == "bn") "ক্রয় রিপোর্ট" else "Purchase Report")
            }
            if (state.capabilities.canViewProfit && state.capabilities.canViewFinancialReports) {
                add("profit" to if (languageCode == "bn") "প্রফিট রিপোর্ট" else "Profit Report")
            }
            add("expense" to if (languageCode == "bn") "খরচ রিপোর্ট" else "Expense Report")
            add("income" to if (languageCode == "bn") "আয় রিপোর্ট" else "Income Report")
            add("cust_due" to t.customerDue)
            add("sup_due" to t.supplierDue)
            add("stock" to if (languageCode == "bn") "পণ্য স্টক" else "Product Stock")
            if (state.capabilities.canViewPurchasePrice) {
                add("valuation" to if (languageCode == "bn") "স্টক ভ্যালুয়েশন" else "Inventory Valuation")
            }
            add("payments" to t.payments)
        }
    }

    var selectedReportKey by remember { mutableStateOf(availableReports.first().first) }
    val selectedTitle = availableReports.firstOrNull { it.first == selectedReportKey }?.second ?: t.reports

    val reportRows: List<Pair<String, String>> = remember(selectedReportKey, state) {
        when (selectedReportKey) {
            "daily_sales" -> state.sales
                .filter { DateUtils.isSameLocalDate(it.createdAt, state.selectedDateKey) }
                .map { "${it.invoiceNumber} • ${it.customerName} (${DateUtils.shortDate(it.createdAt)})" to CurrencyFormatter.bdt(it.grandTotal) }
            "monthly_sales" -> state.sales
                .filter { DateUtils.isSameLocalMonth(it.createdAt, state.selectedDateKey) }
                .map { "${it.invoiceNumber} • ${it.customerName} (${DateUtils.shortDate(it.createdAt)})" to CurrencyFormatter.bdt(it.grandTotal) }
            "yearly_sales" -> state.sales
                .filter { DateUtils.isSameLocalYear(it.createdAt, state.selectedDateKey) }
                .map { "${it.invoiceNumber} • ${it.customerName} (${DateUtils.shortDate(it.createdAt)})" to CurrencyFormatter.bdt(it.grandTotal) }
            "purchase" -> state.purchases.map { "${it.purchaseNumber} • ${it.supplierName}" to CurrencyFormatter.bdt(it.grandTotal) }
            "profit" -> state.sales.map { "${it.invoiceNumber} • ${DateUtils.shortDate(it.createdAt)}" to CurrencyFormatter.bdt(it.totalProfit ?: 0.0) }
            "expense" -> state.expenses.map { "${it.category} • ${it.expenseDate}" to CurrencyFormatter.bdt(it.amount) }
            "income" -> state.incomeList.map { "${it.category} • ${it.incomeDate}" to CurrencyFormatter.bdt(it.amount) }
            "cust_due" -> state.customers.filter { it.currentDue > 0 }.map { "${it.name} (${it.phone})" to CurrencyFormatter.bdt(it.currentDue) }
            "sup_due" -> state.suppliers.filter { it.currentDue > 0 }.map { "${it.name} (${it.phone})" to CurrencyFormatter.bdt(it.currentDue) }
            "stock" -> state.products.map { "${it.name} (${it.sku})" to "${it.stockQuantity} ${it.unit}" }
            "valuation" -> state.products.map { "${it.name} (${it.stockQuantity} ${it.unit})" to CurrencyFormatter.bdt((it.purchasePrice ?: 0.0) * it.stockQuantity) }
            "payments" -> state.payments.map { "${it.receiptNumber} • ${it.partyName}" to "${if (it.direction == "in") "+" else "-"}${CurrencyFormatter.bdt(it.amount)}" }
            else -> emptyList()
        }
    }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Text(t.reports, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(8.dp))
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            availableReports.forEach { (key, label) ->
                FilterChip(selected = selectedReportKey == key, onClick = { selectedReportKey = key }, label = { Text(label) })
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = {
                val pdf = ExportShareHelper.generateTextReportPdf(
                    context,
                    selectedTitle,
                    reportRows.map { "${it.first}  —  ${it.second}" },
                    "hisabnexa_$selectedReportKey.pdf"
                )
                ExportShareHelper.shareFile(context, pdf, "application/pdf", selectedTitle)
            }) { Text("PDF") }
            OutlinedButton(onClick = {
                val csv = ExportShareHelper.generateCsvFile(
                    context,
                    "hisabnexa_$selectedReportKey.csv",
                    "Item,Value",
                    reportRows.map { "\"${it.first}\",\"${it.second}\"" }
                )
                ExportShareHelper.shareFile(context, csv, "text/csv", selectedTitle)
            }) { Text("CSV") }
            OutlinedButton(onClick = {
                val pdf = ExportShareHelper.generateTextReportPdf(
                    context,
                    selectedTitle,
                    reportRows.map { "${it.first}  —  ${it.second}" },
                    "print_report.pdf"
                )
                ExportShareHelper.printPdf(context, pdf, selectedTitle)
            }) { Text(t.print) }
        }
        Spacer(modifier = Modifier.height(12.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(reportRows) { (label, value) ->
                HisabNexaCard(modifier = Modifier.fillMaxWidth()) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(label, modifier = Modifier.weight(1f), fontWeight = FontWeight.Medium)
                        Text(value, fontWeight = FontWeight.Bold, color = PrimaryBlue)
                    }
                }
            }
        }
    }
}
