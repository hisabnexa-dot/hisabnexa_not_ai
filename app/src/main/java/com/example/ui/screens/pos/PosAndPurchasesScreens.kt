package com.example.ui.screens.pos

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.core.export.ExportShareHelper
import com.example.core.model.InvoiceDto
import com.example.core.util.CurrencyFormatter
import com.example.core.util.DateUtils
import com.example.core.util.L10n
import com.example.ui.components.*
import com.example.ui.screens.finance.FullScreenInvoiceDialog
import com.example.ui.screens.inventory.BarcodeScannerDialog
import com.example.ui.screens.inventory.CameraPhotoSearchDialog
import com.example.ui.theme.*
import com.example.ui.viewmodel.HisabNexaUiState
import com.example.ui.viewmodel.HisabNexaViewModel

@Composable
fun PosSalesScreen(
    vm: HisabNexaViewModel,
    state: HisabNexaUiState,
    languageCode: String = "bn",
    onNavigateToInvoices: () -> Unit
) {
    val context = LocalContext.current
    val t = L10n.of(languageCode)

    var searchQuery by remember { mutableStateOf("") }
    var showSearchModePopup by remember { mutableStateOf(false) }
    var showCameraPhotoSearch by remember { mutableStateOf(false) }
    var activeScannerMode by remember { mutableStateOf<String?>(null) } // "barcode" or "qr"

    var isCheckoutStep by remember { mutableStateOf(false) }
    var showCustomerPicker by remember { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }
    var saleDateKey by remember(state.selectedDateKey) { mutableStateOf(state.selectedDateKey) }

    // Optional Customer fields (NOT mandatory)
    var walkInName by remember { mutableStateOf("") }
    var walkInPhone by remember { mutableStateOf("") }
    var overallDiscountText by remember { mutableStateOf("0") }
    var vatPercentText by remember { mutableStateOf("0") }
    var paidAmountText by remember { mutableStateOf("") }
    var paymentMethod by remember { mutableStateOf("cash") }

    var generatedInvoiceDialog by remember { mutableStateOf<InvoiceDto?>(null) }

    val matchingProducts = remember(state.products, searchQuery) {
        state.products.filter {
            searchQuery.isBlank() ||
                it.name.contains(searchQuery, true) ||
                it.sku.contains(searchQuery, true) ||
                it.barcode.contains(searchQuery, true) ||
                it.qrCode.contains(searchQuery, true) ||
                it.categoryName.contains(searchQuery, true)
        }
    }

    val subtotal = state.posCart.sumOf { it.quantity * it.unitPrice }
    val itemDiscountTotal = state.posCart.sumOf { it.discountAmount }
    val overallDiscount = CurrencyFormatter.parseAmount(overallDiscountText) ?: 0.0
    val vatPercent = CurrencyFormatter.parseAmount(vatPercentText) ?: 0.0
    val taxable = (subtotal - itemDiscountTotal - overallDiscount).coerceAtLeast(0.0)
    val vatAmount = CurrencyFormatter.round2(taxable * (vatPercent / 100.0))
    val grandTotal = CurrencyFormatter.round2(taxable + vatAmount)
    val paidAmount = if (paidAmountText.isBlank()) grandTotal else (CurrencyFormatter.parseAmount(paidAmountText) ?: grandTotal)
    val dueAmount = (grandTotal - paidAmount).coerceAtLeast(0.0)

    if (isCheckoutStep) {
        BackHandler { isCheckoutStep = false }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { isCheckoutStep = false }) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = t.back)
                    }
                    Text(t.checkoutTitle, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                }
                TextButton(onClick = { showDatePicker = true }) {
                    Icon(Icons.Rounded.CalendarMonth, contentDescription = t.date, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(DateUtils.displayDate(saleDateKey, languageCode))
                }
            }

            // Optional Customer Details Card
            HisabNexaCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(t.customerOptionalTitle, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = PrimaryBlue)
                        Text(
                            state.selectedCustomer?.name ?: t.walkInCustomer,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    OutlinedButton(onClick = { showCustomerPicker = true }) {
                        Text(t.selectSavedCustomer)
                    }
                }
                if (state.selectedCustomer == null) {
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = walkInName,
                        onValueChange = { walkInName = it },
                        label = { Text(t.customerNameOptional) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("pos_customer_name_optional")
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = walkInPhone,
                        onValueChange = { walkInPhone = it },
                        label = { Text(t.customerPhoneOptional) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("pos_customer_phone_optional")
                    )
                }
            }

            // Order Summary, Discount, Payment Method
            HisabNexaCard(modifier = Modifier.fillMaxWidth()) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = overallDiscountText,
                        onValueChange = { overallDiscountText = it },
                        label = { Text(t.overallDiscountLabel) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = vatPercentText,
                        onValueChange = { vatPercentText = it },
                        label = { Text("${t.vatLabel} %") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Text(t.paymentMethodLabel, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                Spacer(modifier = Modifier.height(6.dp))
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("cash", "bkash", "nagad", "rocket", "bank").forEach { m ->
                        FilterChip(
                            selected = paymentMethod == m,
                            onClick = { paymentMethod = m },
                            label = { Text(m.uppercase(), fontWeight = FontWeight.SemiBold) },
                            colors = hisabBlueChipColors()
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = paidAmountText,
                    onValueChange = { paidAmountText = it },
                    label = { Text("${t.paidAmountLabel} (${CurrencyFormatter.bdt(grandTotal)})") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(12.dp))
                HorizontalDivider()
                Spacer(modifier = Modifier.height(10.dp))
                SummaryRow(t.subtotalLabel, CurrencyFormatter.bdt(subtotal))
                SummaryRow(t.discountLabel, "-${CurrencyFormatter.bdt(itemDiscountTotal + overallDiscount)}")
                if (vatAmount > 0) SummaryRow("${t.vatLabel} ($vatPercent%)", CurrencyFormatter.bdt(vatAmount))
                SummaryRow(t.grandTotalLabel, CurrencyFormatter.bdt(grandTotal), bold = true)
                SummaryRow(t.dueAmountLabel, CurrencyFormatter.bdt(dueAmount), bold = true)
                Spacer(modifier = Modifier.height(16.dp))
                GradientPrimaryButton(
                    text = if (state.isBusy) t.processingSale else t.completeSaleBtn,
                    onClick = {
                        vm.completePosSale(
                            walkInName = walkInName,
                            walkInPhone = walkInPhone,
                            overallDiscount = overallDiscount,
                            vatPercent = vatPercent,
                            paidAmount = paidAmount,
                            paymentMethod = paymentMethod,
                            notes = "",
                            saleDateKey = saleDateKey
                        ) { invoice ->
                            isCheckoutStep = false
                            walkInName = ""
                            walkInPhone = ""
                            paidAmountText = ""
                            overallDiscountText = "0"
                            if (invoice != null) {
                                generatedInvoiceDialog = invoice
                            } else {
                                onNavigateToInvoices()
                            }
                        }
                    },
                    enabled = !state.isBusy && state.posCart.isNotEmpty(),
                    icon = Icons.Rounded.ReceiptLong,
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "complete_sale_button"
                )
            }
        }
    } else {
        // Step 1: Search Bar (+ 3-Mode Search/Scan Popup), Product Selection, Editable Price Cart, Next Button
        Column(modifier = Modifier.fillMaxSize().imePadding()) {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(t.sellScreenTitle, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                        OutlinedButton(onClick = { showDatePicker = true }) {
                            Icon(Icons.Rounded.CalendarMonth, contentDescription = t.date, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(DateUtils.displayDate(saleDateKey, languageCode), maxLines = 1)
                        }
                    }
                }

                // Search Bar + Search/Scanner Icon Button (opens 3-option popup)
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text(t.searchSellHint) },
                            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                            trailingIcon = {
                                if (searchQuery.isNotEmpty()) {
                                    IconButton(onClick = { searchQuery = "" }) {
                                        Icon(Icons.Rounded.Clear, contentDescription = t.close)
                                    }
                                }
                            },
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("pos_search_input")
                        )
                        FilledTonalIconButton(
                            onClick = { showSearchModePopup = true },
                            modifier = Modifier.size(54.dp).testTag("pos_search_mode_popup_btn")
                        ) {
                            Icon(
                                Icons.Rounded.PhotoCamera,
                                contentDescription = t.searchModePopupTitle,
                                tint = PrimaryBlue
                            )
                        }
                    }
                }

                // Vertical Stock Product List with Photos & Direct +/- Controls
                item {
                    SectionHeader(
                        if (languageCode == "bn")
                            "স্টকের পণ্যসমূহ (${matchingProducts.size})"
                        else
                            "Stock Products (${matchingProducts.size})"
                    )
                }

                if (matchingProducts.isEmpty()) {
                    item {
                        HisabNexaCard(modifier = Modifier.fillMaxWidth()) {
                            Text(t.noProductsYet, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                } else {
                    items(matchingProducts, key = { "stock_${it.id}" }) { prod ->
                        val cartItem = state.posCart.firstOrNull { it.product.id == prod.id }
                        StockProductSellRowCard(
                            product = prod,
                            cartQuantity = cartItem?.quantity ?: 0.0,
                            stockLabelText = t.stockLabel,
                            languageCode = languageCode,
                            onIncrement = { vm.addToPosCart(prod) },
                            onDecrement = {
                                if (cartItem != null) {
                                    vm.updatePosCartItem(
                                        prod.id,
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

                // Cart Header
                item {
                    SectionHeader("${t.cartItemsTitle} (${state.posCart.size})")
                }

                if (state.posCart.isEmpty()) {
                    item {
                        HisabNexaCard(modifier = Modifier.fillMaxWidth()) {
                            Text(t.emptyCartHint, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                } else {
                    items(state.posCart, key = { it.product.id }) { item ->
                        var editingName by remember(item.product.id) { mutableStateOf(item.customName) }
                        var editingPrice by remember(item.product.id) { mutableStateOf(item.unitPrice.toString()) }
                        var editingDisc by remember(item.product.id) { mutableStateOf(item.discountAmount.toString()) }
                        var showCostEye by remember(item.product.id) { mutableStateOf(false) }

                        HisabNexaCard(
                            modifier = Modifier.fillMaxWidth(),
                            containerColor = Color(0xFFF3F8FF),
                            borderColor = PrimaryBlue.copy(alpha = 0.25f)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (!item.product.imageUrl.isNullOrBlank()) {
                                    AsyncImage(
                                        model = item.product.imageUrl,
                                        contentDescription = item.product.name,
                                        modifier = Modifier.size(48.dp).clip(RoundedCornerShape(10.dp)),
                                        contentScale = ContentScale.Crop
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        item.customName.ifBlank { item.product.name },
                                        fontWeight = FontWeight.Bold,
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    Text(
                                        "${t.sellPriceLabel}: ${CurrencyFormatter.bdt(item.product.sellingPrice)} / ${item.product.unit}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    // Purchase price hidden behind Eye icon for authorized users only
                                    if (state.capabilities.canViewPurchasePrice && item.product.purchasePrice != null) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                            modifier = Modifier
                                                .padding(top = 2.dp)
                                                .clickable { showCostEye = !showCostEye }
                                        ) {
                                            Text(
                                                text = if (showCostEye) {
                                                    "${t.costLabel}: ${CurrencyFormatter.bdt(item.product.purchasePrice)}"
                                                } else {
                                                    "${t.costLabel}: •••••"
                                                },
                                                style = MaterialTheme.typography.labelMedium,
                                                color = if (showCostEye) PrimaryBlue else SecondaryTextSlate,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            Icon(
                                                imageVector = if (showCostEye) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                                contentDescription = t.purchasePriceHiddenHint,
                                                tint = PrimaryBlue,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(onClick = { vm.updatePosCartItem(item.product.id, item.quantity - 1, item.unitPrice, item.discountAmount, editingName) }) {
                                        Icon(Icons.Rounded.RemoveCircleOutline, contentDescription = null)
                                    }
                                    Text("${item.quantity}", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                                    IconButton(onClick = { vm.updatePosCartItem(item.product.id, item.quantity + 1, item.unitPrice, item.discountAmount, editingName) }) {
                                        Icon(Icons.Rounded.AddCircleOutline, contentDescription = null)
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedTextField(
                                value = editingName,
                                onValueChange = {
                                    editingName = it
                                    vm.updatePosCartItem(item.product.id, item.quantity, item.unitPrice, item.discountAmount, it)
                                },
                                label = { Text(t.editItemNameLabel) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("cart_edit_name_${item.product.id}")
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                if (state.capabilities.canEditSalePrice) {
                                    OutlinedTextField(
                                        value = editingPrice,
                                        onValueChange = {
                                            editingPrice = it
                                            val p = CurrencyFormatter.parseAmount(it)
                                            if (p != null && p >= 0) {
                                                vm.updatePosCartItem(item.product.id, item.quantity, p, item.discountAmount, editingName)
                                            }
                                        },
                                        label = { Text(t.customSellingPrice) },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        singleLine = true,
                                        modifier = Modifier.weight(1f).testTag("cart_edit_price_${item.product.id}")
                                    )
                                } else {
                                    Text(CurrencyFormatter.bdt(item.unitPrice), modifier = Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                                }
                                OutlinedTextField(
                                    value = editingDisc,
                                    onValueChange = {
                                        editingDisc = it
                                        val d = CurrencyFormatter.parseAmount(it) ?: 0.0
                                        vm.updatePosCartItem(item.product.id, item.quantity, item.unitPrice, d, editingName)
                                    },
                                    label = { Text(t.itemDiscount) },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    singleLine = true,
                                    modifier = Modifier.weight(0.9f)
                                )
                                Text(
                                    CurrencyFormatter.bdt(item.lineTotal),
                                    fontWeight = FontWeight.ExtraBold,
                                    color = PrimaryBlue,
                                    style = MaterialTheme.typography.titleMedium
                                )
                            }
                        }
                    }
                }
            }

            // Bottom Pinned Total + Next Button
            Surface(
                tonalElevation = 4.dp,
                shadowElevation = 6.dp,
                color = MaterialTheme.colorScheme.surface
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(t.grandTotalLabel, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            CurrencyFormatter.bdt(grandTotal),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = PrimaryBlue
                        )
                    }
                    GradientPrimaryButton(
                        text = t.next,
                        onClick = { isCheckoutStep = true },
                        enabled = state.posCart.isNotEmpty(),
                        icon = Icons.Rounded.ArrowForward,
                        testTag = "pos_next_button"
                    )
                }
            }
        }
    }

    // 3-Option Search Mode Popup (Camera Photo Search, Barcode Search, QR Code Search)
    if (showSearchModePopup) {
        AlertDialog(
            onDismissRequest = { showSearchModePopup = false },
            title = { Text(t.searchModePopupTitle, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SearchModeOptionCard(
                        title = t.cameraSearchOption,
                        subtitle = t.cameraSearchDesc,
                        icon = Icons.Rounded.PhotoCamera,
                        accent = RoyalBlue,
                        onClick = {
                            showSearchModePopup = false
                            showCameraPhotoSearch = true
                        },
                        testTag = "search_mode_camera_photo"
                    )
                    SearchModeOptionCard(
                        title = t.barcodeSearchOption,
                        subtitle = t.barcodeSearchDesc,
                        icon = Icons.Rounded.QrCodeScanner,
                        accent = PrimaryBlue,
                        onClick = {
                            showSearchModePopup = false
                            activeScannerMode = "barcode"
                        },
                        testTag = "search_mode_barcode"
                    )
                    SearchModeOptionCard(
                        title = t.qrSearchOption,
                        subtitle = t.qrSearchDesc,
                        icon = Icons.Rounded.QrCode2,
                        accent = PurpleAccent,
                        onClick = {
                            showSearchModePopup = false
                            activeScannerMode = "qr"
                        },
                        testTag = "search_mode_qr"
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showSearchModePopup = false }) { Text(t.close) }
            }
        )
    }

    // Visual Camera Photo Search against Database Products
    if (showCameraPhotoSearch) {
        CameraPhotoSearchDialog(
            products = state.products,
            languageCode = languageCode,
            onProductSelected = { matched ->
                vm.addToPosCart(matched)
            },
            onDismiss = { showCameraPhotoSearch = false }
        )
    }

    // Barcode or QR Camera Scanner
    activeScannerMode?.let { mode ->
        BarcodeScannerDialog(
            languageCode = languageCode,
            scanMode = mode,
            onCodeScanned = { code ->
                val hit = state.products.firstOrNull {
                    it.barcode.equals(code, true) || it.qrCode.equals(code, true) || it.sku.equals(code, true)
                }
                if (hit != null) {
                    vm.addToPosCart(hit)
                } else {
                    searchQuery = code
                }
                activeScannerMode = null
            },
            onDismiss = { activeScannerMode = null }
        )
    }

    // Saved Customer Picker
    if (showCustomerPicker) {
        AlertDialog(
            onDismissRequest = { showCustomerPicker = false },
            title = { Text(t.customers, fontWeight = FontWeight.Bold) },
            text = {
                LazyColumn(modifier = Modifier.heightIn(max = 320.dp)) {
                    item {
                        TextButton(onClick = {
                            vm.selectPosCustomer(null)
                            showCustomerPicker = false
                        }) { Text(t.walkInCustomer) }
                    }
                    items(state.customers) { c ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    vm.selectPosCustomer(c)
                                    showCustomerPicker = false
                                }
                                .padding(vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(c.name, fontWeight = FontWeight.SemiBold)
                            Text(c.phone, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showCustomerPicker = false }) { Text(t.close) } }
        )
    }

    if (showDatePicker) {
        BusinessDatePickerDialog(
            initialDateKey = saleDateKey,
            confirmLabel = t.done,
            cancelLabel = t.cancel,
            onDateSelected = { saleDateKey = it },
            onDismiss = { showDatePicker = false }
        )
    }

    // Immediate Full-Screen Branded Shop Invoice PDF Modal after Sale Completion (WhatsApp, Share PDF, Print)
    generatedInvoiceDialog?.let { inv ->
        FullScreenInvoiceDialog(
            invoice = inv,
            languageCode = languageCode,
            fallbackLogoUrl = state.activeBusiness?.logoUrl,
            onDismiss = { generatedInvoiceDialog = null }
        )
    }
}

@Composable
private fun SearchModeOptionCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .testTag(testTag),
        shape = RoundedCornerShape(12.dp),
        color = accent.copy(alpha = 0.08f)
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = title, tint = accent)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = accent)
        }
    }
}

@Composable
private fun SummaryRow(label: String, value: String, bold: Boolean = false) {
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, fontWeight = if (bold) FontWeight.Bold else FontWeight.SemiBold)
        Text(value, fontWeight = if (bold) FontWeight.Bold else FontWeight.SemiBold, color = if (bold) PrimaryBlue else MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
fun PurchasesScreen(
    vm: HisabNexaViewModel,
    state: HisabNexaUiState,
    languageCode: String = "bn"
) {
    val t = L10n.of(languageCode)
    if (!state.capabilities.canManagePurchases) {
        Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            HisabNexaCard {
                Text(
                    if (languageCode == "bn") "অনুমতি সীমাবদ্ধ" else "Restricted Access",
                    fontWeight = FontWeight.Bold,
                    color = ErrorRed
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    if (languageCode == "bn") "ক্রয় মূল্য দেখা বা নতুন ক্রয় করার অনুমতি আপনার রোলের জন্য নির্ধারিত নেই।"
                    else "Your role does not have permission to view purchase prices or create supplier purchases."
                )
            }
        }
        return
    }

    var selectedSupplier by remember { mutableStateOf(state.suppliers.firstOrNull()) }
    var showSupPicker by remember { mutableStateOf(false) }
    var discountText by remember { mutableStateOf("0") }
    var paidText by remember { mutableStateOf("") }
    var method by remember { mutableStateOf("cash") }

    val subtotal = state.purchaseCart.sumOf { it.lineTotal }
    val disc = discountText.toDoubleOrNull() ?: 0.0
    val grandTotal = (subtotal - disc).coerceAtLeast(0.0)
    val paid = paidText.toDoubleOrNull() ?: grandTotal

    LazyColumn(
        modifier = Modifier.fillMaxSize().imePadding(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(t.purchases, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        }
        item {
            HisabNexaCard(modifier = Modifier.fillMaxWidth()) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column {
                        Text(t.suppliers, style = MaterialTheme.typography.labelMedium)
                        Text(selectedSupplier?.name ?: t.suppliers, fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(onClick = { showSupPicker = true }) { Text(t.selectSavedCustomer) }
                }
            }
        }
        item {
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                state.products.take(15).forEach { prod ->
                    HisabNexaCard(modifier = Modifier.width(160.dp), onClick = { vm.addToPurchaseCart(prod) }) {
                        Text(prod.name, fontWeight = FontWeight.Bold, maxLines = 1)
                        Text("${t.costLabel}: ${CurrencyFormatter.bdt(prod.purchasePrice ?: 0.0)}", color = PrimaryBlue)
                    }
                }
            }
        }
        items(state.purchaseCart, key = { it.product.id }) { item ->
            var qtyText by remember(item.product.id) { mutableStateOf(item.quantity.toString()) }
            var costText by remember(item.product.id) { mutableStateOf(item.purchasePrice.toString()) }
            HisabNexaCard(modifier = Modifier.fillMaxWidth()) {
                Text(item.product.name, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = qtyText,
                        onValueChange = {
                            qtyText = it
                            val q = it.toDoubleOrNull() ?: 0.0
                            vm.updatePurchaseCartItem(item.product.id, q, item.purchasePrice)
                        },
                        label = { Text(t.stockQtyLabel) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = costText,
                        onValueChange = {
                            costText = it
                            val c = it.toDoubleOrNull() ?: 0.0
                            vm.updatePurchaseCartItem(item.product.id, item.quantity, c)
                        },
                        label = { Text(t.purchasePriceLabel) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                    Text(CurrencyFormatter.bdt(item.lineTotal), fontWeight = FontWeight.Bold)
                }
            }
        }
        item {
            HisabNexaCard(modifier = Modifier.fillMaxWidth()) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = discountText, onValueChange = { discountText = it }, label = { Text(t.discountLabel) }, modifier = Modifier.weight(1f), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                    OutlinedTextField(value = paidText, onValueChange = { paidText = it }, label = { Text("${t.paid} (${CurrencyFormatter.bdt(grandTotal)})") }, modifier = Modifier.weight(1f), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("cash", "bank", "bkash", "nagad").forEach { m ->
                        FilterChip(
                            selected = method == m,
                            onClick = { method = m },
                            label = { Text(m.uppercase()) },
                            colors = hisabBlueChipColors()
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                GradientPrimaryButton(
                    text = t.addPurchase,
                    onClick = { vm.completePurchase(selectedSupplier, disc, paid, method, "") },
                    enabled = state.purchaseCart.isNotEmpty() && !state.isBusy,
                    icon = Icons.Rounded.LocalShipping,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
        item {
            SectionHeader("${t.purchases} (${state.purchases.size})")
        }
        items(state.purchases) { pur ->
            HisabNexaCard(modifier = Modifier.fillMaxWidth()) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column {
                        Text(pur.purchaseNumber, fontWeight = FontWeight.Bold)
                        Text("${pur.supplierName} • ${DateUtils.shortDate(pur.createdAt)}", style = MaterialTheme.typography.bodySmall)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(CurrencyFormatter.bdt(pur.grandTotal), fontWeight = FontWeight.Bold, color = PrimaryBlue)
                        Text("${t.due}: ${CurrencyFormatter.bdt(pur.dueAmount)}", style = MaterialTheme.typography.bodySmall, color = if (pur.dueAmount > 0) ErrorRed else SuccessGreen)
                    }
                }
            }
        }
    }

    if (showSupPicker) {
        AlertDialog(
            onDismissRequest = { showSupPicker = false },
            title = { Text(t.suppliers) },
            text = {
                LazyColumn(modifier = Modifier.heightIn(max = 300.dp)) {
                    items(state.suppliers) { sup ->
                        TextButton(onClick = { selectedSupplier = sup; showSupPicker = false }) {
                            Text("${sup.name} (${sup.phone})")
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showSupPicker = false }) { Text(t.close) } }
        )
    }
}
