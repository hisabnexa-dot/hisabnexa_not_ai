package com.example.ui.screens.finance

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.R
import com.example.core.export.ExportShareHelper
import com.example.core.model.BusinessDto
import com.example.core.model.CustomerDto
import com.example.core.model.InvoiceDto
import com.example.core.util.CurrencyFormatter
import com.example.core.util.DateUtils
import com.example.core.util.L10n
import com.example.ui.components.StatusPillBadge
import com.example.ui.components.hisabBlueChipColors
import com.example.ui.theme.*
import kotlinx.coroutines.launch

@Composable
fun FullScreenInvoiceDialog(
    invoice: InvoiceDto,
    languageCode: String = "bn",
    fallbackLogoUrl: String? = null,
    onReturnClick: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val t = L10n.of(languageCode)
    var thermalPreview by remember { mutableStateOf(false) }

    val effectiveLogoUrl = remember(invoice.businessLogoUrl, fallbackLogoUrl) {
        invoice.businessLogoUrl?.takeIf { it.isNotBlank() } ?: fallbackLogoUrl?.takeIf { it.isNotBlank() }
    }

    val shareText = "${t.shopInvoiceTitle} ${invoice.invoiceNumber}\n${invoice.businessName}\n${t.grandTotalLabel}: ${CurrencyFormatter.bdt(invoice.grandTotal)}\n${t.paid}: ${CurrencyFormatter.bdt(invoice.paidAmount)} | ${t.due}: ${CurrencyFormatter.bdt(invoice.dueAmount)}"

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = Color(0xFFDCE5F0),
            topBar = {
                Surface(color = DeepNavy, contentColor = Color.White, shadowElevation = 4.dp) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            IconButton(
                                onClick = onDismiss,
                                modifier = Modifier.testTag("close_fullscreen_invoice")
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = t.close, tint = Color.White)
                            }
                            Column {
                                Text(
                                    invoice.invoiceNumber,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                                Text(
                                    t.cashMemoTitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = CyanAccent
                                )
                            }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilterChip(
                                selected = thermalPreview,
                                onClick = { thermalPreview = !thermalPreview },
                                label = {
                                    Text(
                                        if (thermalPreview) t.thermal80mm else t.a4Invoice,
                                        fontWeight = FontWeight.Bold
                                    )
                                },
                                colors = hisabBlueChipColors()
                            )
                            if (onReturnClick != null) {
                                IconButton(onClick = onReturnClick) {
                                    Icon(
                                        Icons.Rounded.AssignmentReturn,
                                        contentDescription = if (languageCode == "bn") "রিটার্ন" else "Return",
                                        tint = WarningAmber
                                    )
                                }
                            }
                        }
                    }
                }
            },
            bottomBar = {
                Surface(color = Color.White, shadowElevation = 10.dp) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    scope.launch {
                                        val logoBmp = ExportShareHelper.loadLogoBitmap(context, effectiveLogoUrl)
                                        val file = ExportShareHelper.generateInvoicePdf(context, invoice, thermalPreview, logoBmp)
                                        ExportShareHelper.shareToWhatsApp(context, shareText, file)
                                    }
                                },
                                modifier = Modifier.weight(1f).height(48.dp)
                            ) {
                                Icon(Icons.Rounded.Chat, contentDescription = t.whatsapp, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(t.whatsapp, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(
                                onClick = {
                                    scope.launch {
                                        val logoBmp = ExportShareHelper.loadLogoBitmap(context, effectiveLogoUrl)
                                        val file = ExportShareHelper.generateInvoicePdf(context, invoice, thermalPreview, logoBmp)
                                        ExportShareHelper.shareFile(
                                            context,
                                            file,
                                            "application/pdf",
                                            "${t.shopInvoiceTitle} ${invoice.invoiceNumber}"
                                        )
                                    }
                                },
                                modifier = Modifier.weight(1f).height(48.dp).testTag("share_invoice_pdf_btn")
                            ) {
                                Icon(Icons.Rounded.PictureAsPdf, contentDescription = t.share, modifier = Modifier.size(18.dp), tint = PrimaryBlue)
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    if (languageCode == "bn") "PDF শেয়ার" else "Share PDF",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    fontWeight = FontWeight.Bold,
                                    color = PrimaryBlue
                                )
                            }
                            Button(
                                onClick = {
                                    scope.launch {
                                        val logoBmp = ExportShareHelper.loadLogoBitmap(context, effectiveLogoUrl)
                                        val file = ExportShareHelper.generateInvoicePdf(context, invoice, thermalPreview, logoBmp)
                                        ExportShareHelper.printPdf(context, file, invoice.invoiceNumber)
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue, contentColor = Color.White),
                                modifier = Modifier.weight(1f).height(48.dp).testTag("print_invoice_pdf_btn")
                            ) {
                                Icon(Icons.Rounded.Print, contentDescription = t.print, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(t.print, maxLines = 1, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        ) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Khata / Ledger Cash-Memo Paper Sheet with realistic layered paper shadow
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = if (thermalPreview) 360.dp else 640.dp)
                ) {
                    // Subtle offset paper shadow layer underneath
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .offset(x = 4.dp, y = 5.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color(0xFF9EB0C7).copy(alpha = 0.55f))
                    )
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(6.dp),
                        color = Color(0xFFFFFEFA),
                        border = BorderStroke(1.2.dp, Color(0xFF94A3B8)),
                        shadowElevation = 10.dp
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            // Company Top Strip (HisabNexa + Cash Memo badge)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(PrimaryBlue)
                                    .padding(horizontal = 14.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Image(
                                        painter = painterResource(id = R.drawable.img_hisabnexa_logo),
                                        contentDescription = "HisabNexa",
                                        modifier = Modifier
                                            .size(22.dp)
                                            .clip(RoundedCornerShape(5.dp))
                                            .background(Color.White)
                                            .padding(2.dp),
                                        contentScale = ContentScale.Fit
                                    )
                                    Text(
                                        "HisabNexa",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color.White
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(4.dp),
                                    color = Color.White.copy(alpha = 0.16f)
                                ) {
                                    Text(
                                        t.cashMemoTitle,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                        color = CyanAccent,
                                        fontWeight = FontWeight.ExtraBold,
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                            }

                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                // Shop Header with Uploaded Shop Logo + Shop Name + Phone + Address
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(54.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(Color.White)
                                            .border(1.dp, Color(0xFFCBD5E1), RoundedCornerShape(8.dp)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (effectiveLogoUrl != null) {
                                            AsyncImage(
                                                model = effectiveLogoUrl,
                                                contentDescription = invoice.businessName,
                                                modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(8.dp)),
                                                contentScale = ContentScale.Crop
                                            )
                                        } else {
                                            Image(
                                                painter = painterResource(id = R.drawable.img_hisabnexa_logo),
                                                contentDescription = invoice.businessName,
                                                modifier = Modifier.fillMaxSize().padding(4.dp),
                                                contentScale = ContentScale.Fit
                                            )
                                        }
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            invoice.businessName.ifBlank { t.brandShort },
                                            style = MaterialTheme.typography.titleLarge,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = DeepNavy
                                        )
                                        if (invoice.businessPhone.isNotBlank()) {
                                            Text(
                                                invoice.businessPhone,
                                                style = MaterialTheme.typography.bodySmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = PrimaryBlue
                                            )
                                        }
                                        if (invoice.businessAddress.isNotBlank()) {
                                            Text(
                                                invoice.businessAddress,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = SecondaryTextSlate
                                            )
                                        }
                                    }
                                }

                                HorizontalDivider(thickness = 2.dp, color = PrimaryBlue)

                                // Bordered Khata Customer & Auto Date Grid
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(IntrinsicSize.Min)
                                        .border(1.dp, Color(0xFF94A3B8), RoundedCornerShape(4.dp))
                                        .background(Color(0xFFF8FAFC))
                                ) {
                                    Column(
                                        modifier = Modifier.weight(1.15f).padding(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Text(
                                            t.customers,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = SecondaryTextSlate
                                        )
                                        Text(
                                            invoice.customerName,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = DeepNavy
                                        )
                                        Text(
                                            invoice.customerPhone.ifBlank { t.walkInCustomer },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = PrimaryBlue,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                    VerticalDivider(thickness = 1.dp, color = Color(0xFF94A3B8))
                                    Column(
                                        modifier = Modifier.weight(0.85f).padding(10.dp),
                                        horizontalAlignment = Alignment.End,
                                        verticalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Text(
                                            invoice.invoiceNumber,
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = PrimaryBlue
                                        )
                                        Text(
                                            "${t.date}: ${DateUtils.shortDate(invoice.issuedAt)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = DeepNavy
                                        )
                                        StatusPillBadge(
                                            label = invoice.paymentMethod.uppercase(),
                                            color = PrimaryBlue
                                        )
                                    }
                                }

                                // Bordered Khata Ledger Table (নং | পণ্যের নাম | পিস | দর | মোট)
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .border(1.dp, Color(0xFF94A3B8), RoundedCornerShape(4.dp))
                                ) {
                                    // Header Row
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(IntrinsicSize.Min)
                                            .background(Color(0xFFE8F1FF)),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        KhataCellText(t.slNoLabel, weight = 0.42f, bold = true, color = PrimaryBlue, align = TextAlign.Center)
                                        VerticalDivider(color = Color(0xFF94A3B8))
                                        KhataCellText(if (languageCode == "bn") "পণ্যের নাম" else "Item", weight = 1.75f, bold = true, color = PrimaryBlue)
                                        VerticalDivider(color = Color(0xFF94A3B8))
                                        KhataCellText(t.qtyColLabel, weight = 0.72f, bold = true, color = PrimaryBlue, align = TextAlign.Center)
                                        VerticalDivider(color = Color(0xFF94A3B8))
                                        KhataCellText(t.unitPriceColLabel, weight = 0.85f, bold = true, color = PrimaryBlue, align = TextAlign.End)
                                        VerticalDivider(color = Color(0xFF94A3B8))
                                        KhataCellText(if (languageCode == "bn") "মোট" else "Total", weight = 1.0f, bold = true, color = PrimaryBlue, align = TextAlign.End)
                                    }
                                    HorizontalDivider(color = Color(0xFF94A3B8))

                                    invoice.itemsSnapshot.forEachIndexed { idx, line ->
                                        val qtyTxt = if (line.quantity % 1.0 == 0.0) "${line.quantity.toInt()}" else "${line.quantity}"
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(IntrinsicSize.Min)
                                                .background(if (idx % 2 == 1) Color(0xFFF5F9FF) else Color(0xFFFFFEFA)),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            KhataCellText("${idx + 1}", weight = 0.42f, color = SecondaryTextSlate, align = TextAlign.Center)
                                            VerticalDivider(color = Color(0xFFCBD5E1))
                                            KhataCellText(line.productName, weight = 1.75f, bold = true, color = DeepNavy)
                                            VerticalDivider(color = Color(0xFFCBD5E1))
                                            KhataCellText("$qtyTxt ${line.unit}", weight = 0.72f, color = DeepNavy, align = TextAlign.Center)
                                            VerticalDivider(color = Color(0xFFCBD5E1))
                                            KhataCellText(CurrencyFormatter.bdt(line.unitPrice), weight = 0.85f, color = SecondaryTextSlate, align = TextAlign.End)
                                            VerticalDivider(color = Color(0xFFCBD5E1))
                                            KhataCellText(CurrencyFormatter.bdt(line.lineTotal), weight = 1.0f, bold = true, color = DeepNavy, align = TextAlign.End)
                                        }
                                        if (idx < invoice.itemsSnapshot.lastIndex) {
                                            HorizontalDivider(color = Color(0xFFCBD5E1))
                                        }
                                    }
                                }

                                // Totals Summary Khata Box
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .border(1.dp, Color(0xFF94A3B8), RoundedCornerShape(4.dp))
                                        .background(Color(0xFFF8FAFC))
                                        .padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    PdfTotalRow(t.subtotalLabel, CurrencyFormatter.bdt(invoice.subtotal), DeepNavy)
                                    if (invoice.discountTotal > 0) {
                                        PdfTotalRow(t.discountLabel, "-${CurrencyFormatter.bdt(invoice.discountTotal)}", ErrorRed)
                                    }
                                    if (invoice.vatAmount > 0) {
                                        PdfTotalRow(t.vatLabel, CurrencyFormatter.bdt(invoice.vatAmount), DeepNavy)
                                    }
                                    HorizontalDivider(color = PrimaryBlue.copy(alpha = 0.45f), thickness = 1.2.dp)
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            t.grandTotalLabel,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = DeepNavy
                                        )
                                        Text(
                                            CurrencyFormatter.bdt(invoice.grandTotal),
                                            style = MaterialTheme.typography.titleLarge,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = PrimaryBlue
                                        )
                                    }
                                    PdfTotalRow(t.paid, CurrencyFormatter.bdt(invoice.paidAmount), SuccessGreen, bold = true)
                                    PdfTotalRow(
                                        t.due,
                                        CurrencyFormatter.bdt(invoice.dueAmount),
                                        if (invoice.dueAmount > 0) ErrorRed else SuccessGreen,
                                        bold = true
                                    )
                                }

                                // Bottom Khata Signature Row (Customer Signature | Seller Signature)
                                Spacer(modifier = Modifier.height(14.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        modifier = Modifier.width(120.dp)
                                    ) {
                                        HorizontalDivider(color = Color(0xFF64748B), thickness = 1.dp)
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            t.customerSigLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = SecondaryTextSlate
                                        )
                                    }
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        modifier = Modifier.width(120.dp)
                                    ) {
                                        HorizontalDivider(color = Color(0xFF64748B), thickness = 1.dp)
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            t.sellerSigLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = SecondaryTextSlate
                                        )
                                    }
                                }

                                Text(
                                    "${t.appName} • ${t.tagline}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SecondaryTextSlate,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RowScope.KhataCellText(
    text: String,
    weight: Float,
    color: Color,
    bold: Boolean = false,
    align: TextAlign = TextAlign.Start
) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        fontWeight = if (bold) FontWeight.Bold else FontWeight.SemiBold,
        color = color,
        textAlign = align,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .weight(weight)
            .padding(horizontal = 6.dp, vertical = 7.dp)
    )
}

@Composable
fun FullScreenCustomerAllInvoicesDialog(
    business: BusinessDto?,
    customer: CustomerDto,
    customerInvoices: List<InvoiceDto>,
    languageCode: String = "bn",
    onOpenSingleInvoice: (InvoiceDto) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val t = L10n.of(languageCode)

    // Aggregate all purchased products across all customer invoices
    val aggregatedProducts = remember(customerInvoices) {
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

    val totalBilled = remember(customerInvoices) { customerInvoices.sumOf { it.grandTotal } }
    val totalPaid = remember(customerInvoices) { customerInvoices.sumOf { it.paidAmount } }
    val shareMsg = "${customer.name} — ${t.invoices} (${customerInvoices.size})\n${t.grandTotalLabel}: ${CurrencyFormatter.bdt(totalBilled)} | ${t.due}: ${CurrencyFormatter.bdt(customer.currentDue)}"

    fun buildCombinedPdf() = ExportShareHelper.generateCustomerAllInvoicesPdf(
        context = context,
        businessName = business?.name.orEmpty().ifBlank { t.brandShort },
        businessPhone = business?.phone.orEmpty(),
        businessAddress = business?.address.orEmpty(),
        customer = customer,
        invoices = customerInvoices
    )

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = Color(0xFFEAF0F7),
            topBar = {
                Surface(color = DeepNavy, contentColor = Color.White, shadowElevation = 4.dp) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("close_customer_all_invoices_pdf")
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = t.close, tint = Color.White)
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "${customer.name} — ${t.invoices} (${customerInvoices.size})",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                if (languageCode == "bn") "সকল ইনভয়েস ও পণ্যের ফুল-স্ক্রিন PDF" else "All Customer Invoices & Products PDF",
                                style = MaterialTheme.typography.labelSmall,
                                color = CyanAccent
                            )
                        }
                    }
                }
            },
            bottomBar = {
                Surface(color = Color.White, shadowElevation = 10.dp) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                val pdf = buildCombinedPdf()
                                ExportShareHelper.shareToWhatsApp(context, shareMsg, pdf)
                            },
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) {
                            Icon(Icons.Rounded.Chat, contentDescription = t.whatsapp, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(t.whatsapp, maxLines = 1, fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = {
                                val pdf = buildCombinedPdf()
                                ExportShareHelper.shareFile(context, pdf, "application/pdf", "${customer.name} Invoices PDF")
                            },
                            modifier = Modifier.weight(1f).height(48.dp).testTag("share_customer_all_pdf_btn")
                        ) {
                            Icon(Icons.Rounded.PictureAsPdf, contentDescription = t.share, modifier = Modifier.size(18.dp), tint = PrimaryBlue)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                if (languageCode == "bn") "PDF শেয়ার" else "Share PDF",
                                maxLines = 1,
                                fontWeight = FontWeight.Bold,
                                color = PrimaryBlue
                            )
                        }
                        Button(
                            onClick = {
                                val pdf = buildCombinedPdf()
                                ExportShareHelper.printPdf(context, pdf, "Invoices_${customer.name}")
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue, contentColor = Color.White),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("print_customer_all_pdf_btn")
                        ) {
                            Icon(Icons.Rounded.Print, contentDescription = t.print, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(t.print, maxLines = 1, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        ) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .verticalScroll(rememberScrollState())
                    .padding(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Surface(
                    modifier = Modifier.fillMaxWidth().widthIn(max = 640.dp),
                    shape = RoundedCornerShape(14.dp),
                    color = Color.White,
                    shadowElevation = 6.dp
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        // Top Business Header
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(PrimaryBlue)
                                .padding(18.dp)
                        ) {
                            Column {
                                Text(
                                    business?.name?.ifBlank { t.brandShort } ?: t.brandShort,
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color.White
                                )
                                Text(
                                    if (languageCode == "bn") "কাস্টমারের সব ইনভয়েস ও ক্রয়কৃত পণ্যের তালিকা" else "Customer Complete Invoices & Products Report",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = CyanAccent,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }

                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            // Customer Summary Box
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color(0xFFF8FAFC))
                                    .border(1.dp, Color(0xFFE2E8F0), RoundedCornerShape(10.dp))
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(customer.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold, color = DeepNavy)
                                if (customer.phone.isNotBlank()) {
                                    Text("${t.mobileNumberLabel}: ${customer.phone}", style = MaterialTheme.typography.bodySmall, color = PrimaryBlue)
                                }
                                if (customer.address.isNotBlank()) {
                                    Text(customer.address, style = MaterialTheme.typography.bodySmall, color = SecondaryTextSlate)
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("${t.invoices}: ${customerInvoices.size}", fontWeight = FontWeight.Bold, color = DeepNavy)
                                    Text("${t.grandTotalLabel}: ${CurrencyFormatter.bdt(totalBilled)}", fontWeight = FontWeight.Bold, color = PrimaryBlue)
                                }
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("${t.paid}: ${CurrencyFormatter.bdt(totalPaid)}", fontWeight = FontWeight.Bold, color = SuccessGreen)
                                    Text("${t.due}: ${CurrencyFormatter.bdt(customer.currentDue)}", fontWeight = FontWeight.Bold, color = if (customer.currentDue > 0) ErrorRed else SuccessGreen)
                                }
                            }

                            // Purchased Products Summary
                            Text(
                                if (languageCode == "bn") "মোট কেনা পণ্যসমূহ (${aggregatedProducts.size})" else "All Purchased Products (${aggregatedProducts.size})",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = PrimaryBlue
                            )
                            if (aggregatedProducts.isEmpty()) {
                                Text(
                                    if (languageCode == "bn") "এখনো কোনো পণ্যের ইনভয়েস নেই।" else "No product invoices recorded yet.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = SecondaryTextSlate
                                )
                            } else {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .border(1.dp, Color(0xFFE2E8F0), RoundedCornerShape(10.dp))
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(Color(0xFFEFF6FF))
                                            .padding(horizontal = 10.dp, vertical = 8.dp)
                                    ) {
                                        Text(if (languageCode == "bn") "পণ্য" else "Product", fontWeight = FontWeight.Bold, color = PrimaryBlue, modifier = Modifier.weight(1.5f))
                                        Text(if (languageCode == "bn") "সংখ্যা" else "Qty", fontWeight = FontWeight.Bold, color = PrimaryBlue, textAlign = TextAlign.Center, modifier = Modifier.weight(0.8f))
                                        Text(if (languageCode == "bn") "মোট" else "Total", fontWeight = FontWeight.Bold, color = PrimaryBlue, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
                                    }
                                    aggregatedProducts.forEachIndexed { idx, (prodName, qtyStr, totalVal) ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text("${idx + 1}. $prodName", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = DeepNavy, modifier = Modifier.weight(1.5f))
                                            Text(qtyStr, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = PrimaryBlue, textAlign = TextAlign.Center, modifier = Modifier.weight(0.8f))
                                            Text(CurrencyFormatter.bdt(totalVal), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = DeepNavy, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
                                        }
                                        HorizontalDivider(color = Color(0xFFF1F5F9))
                                    }
                                }
                            }

                            // Every Invoice Detailed Breakdown
                            Text(
                                if (languageCode == "bn") "সবগুলো ইনভয়েস (${customerInvoices.size})" else "All Invoices (${customerInvoices.size})",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = PrimaryBlue
                            )
                            customerInvoices.forEach { inv ->
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .border(1.dp, Color(0xFFCBD5E1), RoundedCornerShape(10.dp))
                                        .clickable { onOpenSingleInvoice(inv) }
                                        .padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Column {
                                            Text(inv.invoiceNumber, fontWeight = FontWeight.ExtraBold, color = PrimaryBlue)
                                            Text("${DateUtils.shortDate(inv.issuedAt)} • ${inv.paymentMethod.uppercase()}", style = MaterialTheme.typography.labelSmall, color = SecondaryTextSlate)
                                        }
                                        Column(horizontalAlignment = Alignment.End) {
                                            Text(CurrencyFormatter.bdt(inv.grandTotal), fontWeight = FontWeight.Bold, color = DeepNavy)
                                            Text(
                                                "${t.paid}: ${CurrencyFormatter.bdt(inv.paidAmount)} | ${t.due}: ${CurrencyFormatter.bdt(inv.dueAmount)}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (inv.dueAmount > 0) ErrorRed else SuccessGreen,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                    HorizontalDivider(color = Color(0xFFE2E8F0))
                                    inv.itemsSnapshot.forEach { item ->
                                        val qTxt = if (item.quantity % 1.0 == 0.0) item.quantity.toInt().toString() else item.quantity.toString()
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Text("• ${item.productName} ($qTxt ${item.unit} x ${CurrencyFormatter.bdt(item.unitPrice)})", style = MaterialTheme.typography.bodySmall, color = DeepNavy, modifier = Modifier.weight(1f))
                                            Text(CurrencyFormatter.bdt(item.lineTotal), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, color = DeepNavy)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PdfTotalRow(label: String, value: String, valueColor: Color, bold: Boolean = false) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyMedium, fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium, color = DeepNavy)
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = valueColor)
    }
}
