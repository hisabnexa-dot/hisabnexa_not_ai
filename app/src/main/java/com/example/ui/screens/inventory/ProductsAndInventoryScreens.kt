package com.example.ui.screens.inventory

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.core.export.ExportShareHelper
import com.example.core.model.ProductDto
import com.example.core.util.BarcodeQrGenerator
import com.example.core.util.CurrencyFormatter
import com.example.core.util.DateUtils
import com.example.core.util.ElectronicsCatalog
import com.example.core.util.L10n
import com.example.ui.components.*
import com.example.ui.theme.*
import com.example.ui.viewmodel.HisabNexaUiState
import com.example.ui.viewmodel.HisabNexaViewModel
import java.util.UUID

@Composable
fun ProductsScreen(
    vm: HisabNexaViewModel,
    state: HisabNexaUiState,
    languageCode: String = "bn"
) {
    val context = LocalContext.current
    val t = L10n.of(languageCode)
    var query by remember { mutableStateOf("") }
    var selectedCategoryFilter by remember { mutableStateOf("All") }
    var selectedBrandFilter by remember { mutableStateOf("All") }
    var showAddDialog by remember { mutableStateOf(false) }
    var showSearchPickerPopup by remember { mutableStateOf(false) }
    var showPhotoSearchDialog by remember { mutableStateOf(false) }
    var showCodeSearchScanner by remember { mutableStateOf(false) }
    var inspectCodesProduct by remember { mutableStateOf<ProductDto?>(null) }
    var deleteTarget by remember { mutableStateOf<ProductDto?>(null) }
    var lastHandledTrigger by remember { mutableIntStateOf(state.openAddProductTrigger) }

    LaunchedEffect(state.openAddProductTrigger) {
        if (state.openAddProductTrigger > lastHandledTrigger) {
            lastHandledTrigger = state.openAddProductTrigger
            showAddDialog = true
        }
    }

    val categoryFiltered = remember(state.products, selectedCategoryFilter) {
        if (selectedCategoryFilter == "All") {
            state.products
        } else {
            state.products.filter {
                it.categoryName.equals(selectedCategoryFilter, ignoreCase = true)
            }
        }
    }

    val availableBrandsInCat = remember(categoryFiltered) {
        categoryFiltered
            .mapNotNull { prod ->
                ElectronicsCatalog.inferBrandFromProductName(prod.name, prod.description).takeIf { it.isNotBlank() }
            }
            .distinct()
            .sorted()
    }

    LaunchedEffect(selectedCategoryFilter) {
        if (selectedBrandFilter != "All" && selectedBrandFilter !in availableBrandsInCat) {
            selectedBrandFilter = "All"
        }
    }

    val filtered = remember(categoryFiltered, selectedBrandFilter, query) {
        categoryFiltered.filter { prod ->
            val brandOk = selectedBrandFilter == "All" ||
                ElectronicsCatalog.inferBrandFromProductName(prod.name, prod.description).equals(selectedBrandFilter, true) ||
                prod.name.contains(selectedBrandFilter, true)
            val queryOk = query.isBlank() ||
                prod.name.contains(query, true) ||
                prod.sku.contains(query, true) ||
                prod.barcode.contains(query, true) ||
                prod.qrCode.contains(query, true) ||
                prod.categoryName.contains(query, true) ||
                prod.description.contains(query, true)
            brandOk && queryOk
        }
    }

    val totalUnitsInView = remember(filtered) { filtered.sumOf { it.stockQuantity.coerceAtLeast(0.0) } }
    val totalStockValueInView = remember(filtered, state.capabilities.canViewPurchasePrice) {
        filtered.sumOf { prod ->
            val unitVal = if (state.capabilities.canViewPurchasePrice) {
                prod.purchasePrice?.takeIf { it > 0.0 } ?: prod.sellingPrice
            } else {
                prod.sellingPrice
            }
            (prod.stockQuantity.coerceAtLeast(0.0) * unitVal).coerceAtLeast(0.0)
        }
    }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "${t.products} (${state.products.size})",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(
                    onClick = {
                        val csv = ExportShareHelper.generateCsvFile(
                            context,
                            "hisabnexa_products.csv",
                            "Name,Category,SKU,Barcode,SellingPrice,Stock,Unit",
                            state.products.map { "${it.name},${it.categoryName},${it.sku},${it.barcode},${it.sellingPrice},${it.stockQuantity},${it.unit}" }
                        )
                        ExportShareHelper.shareFile(context, csv, "text/csv", "Export Products CSV")
                    },
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Icon(Icons.Rounded.Download, contentDescription = "CSV", modifier = Modifier.size(18.dp))
                }
                GradientPrimaryButton(
                    text = t.addProduct,
                    onClick = { showAddDialog = true },
                    icon = Icons.Rounded.Add,
                    testTag = "add_product_btn"
                )
            }
        }
        Spacer(modifier = Modifier.height(10.dp))

        // Search Bar with Camera icon right beside it
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text(t.searchProductsHint) },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) {
                            Icon(Icons.Rounded.Clear, contentDescription = t.close)
                        }
                    }
                },
                singleLine = true,
                modifier = Modifier.weight(1f).testTag("products_search_input")
            )
            FilledTonalIconButton(
                onClick = { showSearchPickerPopup = true },
                modifier = Modifier.size(54.dp).testTag("products_camera_scan_btn")
            ) {
                Icon(
                    Icons.Rounded.PhotoCamera,
                    contentDescription = t.cameraSearchOption,
                    tint = PrimaryBlue
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Horizontal Sliding Category Filter Tabs (Mobile, Laptop, Monitor, TV, Fridge, AC, Washing Machine, Headphone, etc.)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = selectedCategoryFilter == "All",
                onClick = { selectedCategoryFilter = "All" },
                label = { Text("${t.all} (${state.products.size})", fontWeight = FontWeight.Bold) },
                colors = hisabBlueChipColors()
            )
            ElectronicsCatalog.categories.forEach { cat ->
                val count = state.products.count { it.categoryName.equals(cat.key, true) }
                FilterChip(
                    selected = selectedCategoryFilter.equals(cat.key, true),
                    onClick = { selectedCategoryFilter = cat.key },
                    label = {
                        Text(
                            if (count > 0) "${cat.label(languageCode)} ($count)" else cat.label(languageCode),
                            fontWeight = FontWeight.SemiBold
                        )
                    },
                    colors = hisabBlueChipColors()
                )
            }
        }

        // Dynamic Brand Filter Row inside selected category
        if (availableBrandsInCat.isNotEmpty()) {
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilterChip(
                    selected = selectedBrandFilter == "All",
                    onClick = { selectedBrandFilter = "All" },
                    label = { Text(t.allBrands, fontWeight = FontWeight.SemiBold) },
                    colors = hisabBlueChipColors()
                )
                availableBrandsInCat.forEach { brandName ->
                    val bCount = categoryFiltered.count {
                        ElectronicsCatalog.inferBrandFromProductName(it.name, it.description).equals(brandName, true) ||
                            it.name.contains(brandName, true)
                    }
                    FilterChip(
                        selected = selectedBrandFilter.equals(brandName, true),
                        onClick = { selectedBrandFilter = brandName },
                        label = { Text("$brandName ($bCount)", fontWeight = FontWeight.SemiBold) },
                        colors = hisabBlueChipColors()
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Category/Brand Stock Summary Strip (with Total Taka Value)
        Surface(
            modifier = Modifier.fillMaxWidth().testTag("products_stock_summary_strip"),
            shape = RoundedCornerShape(12.dp),
            color = PrimaryBlue.copy(alpha = 0.08f)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "${t.categoryStockSummary}: ${filtered.size} ${t.products} • ${totalUnitsInView.toInt()} ${t.unitLabel}",
                    style = MaterialTheme.typography.labelLarge,
                    color = PrimaryBlue,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    CurrencyFormatter.bdt(totalStockValueInView),
                    style = MaterialTheme.typography.titleSmall,
                    color = PrimaryBlue,
                    fontWeight = FontWeight.ExtraBold
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        if (filtered.isEmpty()) {
            EmptyStateView(
                title = t.noProductsYet,
                subtitle = t.noProductsSub,
                actionLabel = t.addProduct,
                onAction = { showAddDialog = true }
            )
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(filtered) { p ->
                    val isLow = p.stockQuantity <= p.minStock
                    val qtyText = if (p.stockQuantity % 1.0 == 0.0) p.stockQuantity.toInt().toString() else p.stockQuantity.toString()
                    HisabNexaCard(
                        modifier = Modifier.fillMaxWidth(),
                        containerColor = if (isLow) Color(0xFFFFF8F8) else Color(0xFFF7FAFF),
                        borderColor = if (isLow) ErrorRed.copy(alpha = 0.28f) else Color(0xFFD5E4FF)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (!p.imageUrl.isNullOrBlank()) {
                                AsyncImage(
                                    model = p.imageUrl,
                                    contentDescription = p.name,
                                    modifier = Modifier.size(64.dp).clip(RoundedCornerShape(14.dp)),
                                    contentScale = ContentScale.Crop
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(64.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(PrimaryBlue.copy(alpha = 0.1f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Rounded.DevicesOther, contentDescription = null, tint = PrimaryBlue, modifier = Modifier.size(28.dp))
                                }
                            }
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(
                                    text = p.name,
                                    fontWeight = FontWeight.ExtraBold,
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${p.categoryName} • ${p.sku}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                StatusPillBadge(
                                    label = "$qtyText ${p.unit}",
                                    color = if (isLow) ErrorRed else SuccessGreen
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                        Spacer(modifier = Modifier.height(8.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "${t.sellPriceLabel}: ${CurrencyFormatter.bdt(p.sellingPrice)}",
                                    color = PrimaryBlue,
                                    fontWeight = FontWeight.ExtraBold,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (p.canViewPurchasePrice && state.capabilities.canViewPurchasePrice && p.purchasePrice != null) {
                                    Text(
                                        text = "${t.costLabel}: ${CurrencyFormatter.bdt(p.purchasePrice)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = SecondaryTextSlate,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(onClick = { inspectCodesProduct = p }) {
                                    Icon(Icons.Rounded.QrCode2, contentDescription = t.viewCodes, tint = RoyalBlue)
                                }
                                IconButton(
                                    onClick = { deleteTarget = p },
                                    modifier = Modifier.testTag("delete_product_${p.id}")
                                ) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = t.delete, tint = ErrorRed)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    deleteTarget?.let { prod ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = {
                Text(
                    if (languageCode == "bn") "পণ্য মুছে ফেলবেন?" else "Delete Product?",
                    fontWeight = FontWeight.ExtraBold
                )
            },
            text = {
                Text(
                    if (languageCode == "bn")
                        "\"${prod.name}\" তালিকা থেকে স্থায়ীভাবে মুছে ফেলা হবে।"
                    else
                        "\"${prod.name}\" will be removed from your products list.",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        vm.deleteProduct(prod.id)
                        deleteTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ErrorRed, contentColor = Color.White)
                ) {
                    Text(t.delete, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) {
                    Text(t.cancel, fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    if (showSearchPickerPopup) {
        AlertDialog(
            onDismissRequest = { showSearchPickerPopup = false },
            title = { Text(t.searchModePopupTitle, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(
                        onClick = {
                            showSearchPickerPopup = false
                            showPhotoSearchDialog = true
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.PhotoCamera, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(t.cameraSearchOption, fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = {
                            showSearchPickerPopup = false
                            showCodeSearchScanner = true
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.QrCodeScanner, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(t.scanBarcodeOrQr, fontWeight = FontWeight.Bold)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSearchPickerPopup = false }) { Text(t.close) }
            }
        )
    }

    if (showPhotoSearchDialog) {
        CameraPhotoSearchDialog(
            products = state.products,
            languageCode = languageCode,
            onProductSelected = { matched ->
                query = matched.name
            },
            onDismiss = { showPhotoSearchDialog = false }
        )
    }

    if (showCodeSearchScanner) {
        BarcodeScannerDialog(
            languageCode = languageCode,
            scanMode = "all",
            onCodeScanned = { code ->
                query = code
                showCodeSearchScanner = false
            },
            onDismiss = { showCodeSearchScanner = false }
        )
    }

    inspectCodesProduct?.let { prod ->
        val qrBitmap = remember(prod.qrCode) { BarcodeQrGenerator.generateQrBitmap(prod.qrCode.ifBlank { prod.sku }) }
        val barBitmap = remember(prod.barcode) { BarcodeQrGenerator.generateBarcodeBitmap(prod.barcode.ifBlank { prod.sku }) }
        AlertDialog(
            onDismissRequest = { inspectCodesProduct = null },
            title = { Text(prod.name, fontWeight = FontWeight.Bold) },
            text = {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                    if (barBitmap != null) {
                        Text("${t.barcodeLabel}: ${prod.barcode}", style = MaterialTheme.typography.labelMedium)
                        Image(bitmap = barBitmap.asImageBitmap(), contentDescription = t.barcodeLabel, modifier = Modifier.fillMaxWidth().height(90.dp))
                    }
                    if (qrBitmap != null) {
                        Text("${t.qrCodeLabel}: ${prod.qrCode}", style = MaterialTheme.typography.labelMedium)
                        Image(bitmap = qrBitmap.asImageBitmap(), contentDescription = t.qrCodeLabel, modifier = Modifier.size(160.dp))
                    }
                }
            },
            confirmButton = { TextButton(onClick = { inspectCodesProduct = null }) { Text(t.done) } }
        )
    }

    if (showAddDialog) {
        AddProductDialog(
            languageCode = languageCode,
            canViewPurchasePrice = state.capabilities.canViewPurchasePrice,
            defaultDateKey = state.selectedDateKey,
            onSave = { name, category, sku, barcode, qrCode, purchasePrice, sellPrice, stockQty, unit, minStock, desc, uri ->
                vm.saveProduct(name, category, sku, barcode, qrCode, purchasePrice, sellPrice, stockQty, unit, minStock, desc, uri)
                showAddDialog = false
            },
            onDismiss = { showAddDialog = false }
        )
    }
}

@Composable
fun AddProductDialog(
    languageCode: String,
    canViewPurchasePrice: Boolean,
    defaultDateKey: String,
    onSave: (
        name: String,
        category: String,
        sku: String,
        barcode: String,
        qrCode: String,
        purchasePrice: Double,
        sellingPrice: Double,
        stockQty: Double,
        unit: String,
        minStock: Double,
        description: String,
        pickedUri: Uri?
    ) -> Unit,
    onDismiss: () -> Unit
) {
    val t = L10n.of(languageCode)
    var selectedCategoryKey by remember { mutableStateOf("Mobile") }
    var selectedCompany by remember { mutableStateOf("") }
    var selectedModel by remember { mutableStateOf("") }
    var productName by remember { mutableStateOf("") }
    var purchasePrice by remember { mutableStateOf("") }
    var sellingPrice by remember { mutableStateOf("") }
    var stockQty by remember { mutableStateOf("10") }
    var unit by remember { mutableStateOf("Pcs") }
    var minStock by remember { mutableStateOf("5") }
    var sku by remember { mutableStateOf("SKU-${System.currentTimeMillis().toString().takeLast(5)}") }
    var barcode by remember { mutableStateOf(System.currentTimeMillis().toString().takeLast(12)) }
    var qrCode by remember { mutableStateOf("HN-${UUID.randomUUID().toString().take(8).uppercase()}") }
    var entryDateKey by remember { mutableStateOf(defaultDateKey) }
    var pickedUri by remember { mutableStateOf<Uri?>(null) }

    var showCompanyPicker by remember { mutableStateOf(false) }
    var showModelPicker by remember { mutableStateOf(false) }
    var showBarcodeScanner by remember { mutableStateOf(false) }
    var showQrScanner by remember { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showCameraPhotoCapture by remember { mutableStateOf(false) }

    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) pickedUri = uri
    }

    fun syncProductName(company: String, model: String) {
        val combined = listOf(company.trim(), model.trim()).filter { it.isNotBlank() }.joinToString(" ")
        if (combined.isNotBlank()) productName = combined
    }

    // Large near-fullscreen dialog with top-right X button and bottom Cancel + Save
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.92f)
                .imePadding(),
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp
        ) {
            Column(modifier = Modifier.fillMaxSize().padding(18.dp)) {
                // Header with Title & Top-Right 'X' Close Icon
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        t.addNewProductTitle,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = PrimaryBlue
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = t.close)
                    }
                }
                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // 1. Product Category (Mobile, Laptop, Monitor, TV, Fridge, AC, Washing Machine, Headphone, etc.)
                    Text(t.productTypeLabel, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ElectronicsCatalog.categories.forEach { cat ->
                            FilterChip(
                                selected = selectedCategoryKey == cat.key,
                                onClick = { selectedCategoryKey = cat.key },
                                label = { Text(cat.label(languageCode), fontWeight = FontWeight.SemiBold) },
                                colors = hisabBlueChipColors()
                            )
                        }
                    }

                    // 2. Company / Brand Selector (Opens large searchable popup)
                    Box(modifier = Modifier.fillMaxWidth().clickable { showCompanyPicker = true }) {
                        OutlinedTextField(
                            value = selectedCompany,
                            onValueChange = {
                                selectedCompany = it
                                syncProductName(it, selectedModel)
                            },
                            label = { Text(t.selectCompanyLabel) },
                            trailingIcon = {
                                IconButton(onClick = { showCompanyPicker = true }) {
                                    Icon(Icons.Rounded.ArrowDropDownCircle, contentDescription = t.selectCompanyPopupTitle, tint = PrimaryBlue)
                                }
                            },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("product_company_input")
                        )
                    }

                    // 3. Model Selector (Opens large searchable popup with Bangladesh models!)
                    Box(modifier = Modifier.fillMaxWidth().clickable { showModelPicker = true }) {
                        OutlinedTextField(
                            value = selectedModel,
                            onValueChange = {
                                selectedModel = it
                                syncProductName(selectedCompany, it)
                            },
                            label = { Text(t.selectModelLabel) },
                            trailingIcon = {
                                IconButton(onClick = { showModelPicker = true }) {
                                    Icon(Icons.Rounded.Devices, contentDescription = t.selectModelPopupTitle, tint = RoyalBlue)
                                }
                            },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("product_model_input")
                        )
                    }

                    // Combined Product Name
                    OutlinedTextField(
                        value = productName,
                        onValueChange = { productName = it },
                        label = { Text(t.productNameRequired) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("product_name_input")
                    )

                    // 4. Purchase Price & Selling Price
                    if (canViewPurchasePrice) {
                        OutlinedTextField(
                            value = purchasePrice,
                            onValueChange = { purchasePrice = it },
                            label = { Text(t.purchasePriceLabel) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("product_purchase_price_input")
                        )
                    }
                    OutlinedTextField(
                        value = sellingPrice,
                        onValueChange = { sellingPrice = it },
                        label = { Text(t.sellingPriceRequired) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("product_selling_price_input")
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = stockQty,
                            onValueChange = { stockQty = it },
                            label = { Text(t.stockQtyLabel) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = unit,
                            onValueChange = { unit = it },
                            label = { Text(t.unitLabel) },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    // 5. Optional Product Photo (Take Photo via Camera OR Pick from Gallery)
                    Text(t.optionalPhotoBtn, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { showCameraPhotoCapture = true },
                            colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.PhotoCamera, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(t.takePhotoBtn, maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = { photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(t.pickFromGalleryBtn, maxLines = 1)
                        }
                    }
                    if (pickedUri != null) {
                        AsyncImage(
                            model = pickedUri,
                            contentDescription = null,
                            modifier = Modifier.fillMaxWidth().height(130.dp).clip(RoundedCornerShape(12.dp)),
                            contentScale = ContentScale.Crop
                        )
                    }

                    // 6. Barcode & QR Scanner Inputs
                    OutlinedTextField(
                        value = barcode,
                        onValueChange = { barcode = it },
                        label = { Text(t.barcodeLabel) },
                        trailingIcon = {
                            IconButton(onClick = { showBarcodeScanner = true }) {
                                Icon(Icons.Rounded.QrCodeScanner, contentDescription = t.scannerTitleBarcode, tint = PrimaryBlue)
                            }
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = qrCode,
                        onValueChange = { qrCode = it },
                        label = { Text(t.qrCodeLabel) },
                        trailingIcon = {
                            IconButton(onClick = { showQrScanner = true }) {
                                Icon(Icons.Rounded.QrCode2, contentDescription = t.scannerTitleQr, tint = RoyalBlue)
                            }
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    // 7. Entry Date + Min Stock
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedButton(
                            onClick = { showDatePicker = true },
                            modifier = Modifier.weight(1.3f)
                        ) {
                            Icon(Icons.Rounded.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(DateUtils.displayDate(entryDateKey, languageCode), maxLines = 1)
                        }
                        OutlinedTextField(
                            value = minStock,
                            onValueChange = { minStock = it },
                            label = { Text(t.minStockLabel) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Text(t.cancel, fontWeight = FontWeight.Bold)
                    }
                    Button(
                        onClick = {
                            val sell = CurrencyFormatter.parseAmount(sellingPrice) ?: -1.0
                            val finalName = productName.trim().ifBlank {
                                listOf(selectedCompany.trim(), selectedModel.trim()).filter { it.isNotBlank() }.joinToString(" ")
                            }
                            if (finalName.isNotBlank() && sell >= 0) {
                                val catObj = ElectronicsCatalog.categories.firstOrNull { it.key == selectedCategoryKey }
                                val catLabel = catObj?.key ?: selectedCategoryKey
                                val desc = buildString {
                                    if (selectedCompany.isNotBlank()) append("Brand: ${selectedCompany.trim()} ")
                                    if (selectedModel.isNotBlank()) append("Model: ${selectedModel.trim()} ")
                                    append("Date: $entryDateKey")
                                }
                                onSave(
                                    finalName,
                                    catLabel,
                                    sku,
                                    barcode,
                                    qrCode,
                                    CurrencyFormatter.parseAmount(purchasePrice) ?: 0.0,
                                    sell,
                                    CurrencyFormatter.parseAmount(stockQty) ?: 0.0,
                                    unit,
                                    CurrencyFormatter.parseAmount(minStock) ?: 5.0,
                                    desc.trim(),
                                    pickedUri
                                )
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue),
                        modifier = Modifier.weight(1.4f).height(48.dp).testTag("save_product_confirm_btn")
                    ) {
                        Text(t.saveProductBtn, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }

    // Large Searchable Company Picker Popup
    if (showCompanyPicker) {
        var searchCompany by remember { mutableStateOf(selectedCompany) }
        val companies = remember(selectedCategoryKey, searchCompany) {
            ElectronicsCatalog.brandsForCategory(selectedCategoryKey)
                .map { it.company }
                .filter { searchCompany.isBlank() || it.contains(searchCompany, true) }
        }
        Dialog(
            onDismissRequest = { showCompanyPicker = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth(0.95f).fillMaxHeight(0.86f),
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surface
            ) {
                Column(modifier = Modifier.fillMaxSize().padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(t.selectCompanyPopupTitle, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = PrimaryBlue)
                        IconButton(onClick = { showCompanyPicker = false }) {
                            Icon(Icons.Rounded.Close, contentDescription = t.close)
                        }
                    }
                    OutlinedTextField(
                        value = searchCompany,
                        onValueChange = { searchCompany = it },
                        placeholder = { Text(t.searchOrTypeCompany) },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (searchCompany.isNotBlank() && companies.none { it.equals(searchCompany.trim(), true) }) {
                        Button(
                            onClick = {
                                selectedCompany = searchCompany.trim()
                                selectedModel = ""
                                syncProductName(selectedCompany, selectedModel)
                                showCompanyPicker = false
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("${t.useCustomCompany}: \"${searchCompany.trim()}\"", fontWeight = FontWeight.Bold)
                        }
                    }
                    LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(companies) { comp ->
                            val selected = comp.equals(selectedCompany, true)
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        selectedCompany = comp
                                        selectedModel = ""
                                        syncProductName(comp, "")
                                        showCompanyPicker = false
                                    },
                                color = if (selected) PrimaryBlue else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                            ) {
                                Text(
                                    comp,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        OutlinedButton(onClick = { showCompanyPicker = false }) { Text(t.cancel, fontWeight = FontWeight.Bold) }
                    }
                }
            }
        }
    }

    // Large Searchable Model Picker Popup
    if (showModelPicker) {
        var searchModel by remember { mutableStateOf(selectedModel) }
        val models = remember(selectedCompany, selectedCategoryKey, searchModel) {
            ElectronicsCatalog.modelsForCompany(selectedCompany, selectedCategoryKey)
                .filter { searchModel.isBlank() || it.contains(searchModel, true) }
        }
        Dialog(
            onDismissRequest = { showModelPicker = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth(0.95f).fillMaxHeight(0.86f),
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surface
            ) {
                Column(modifier = Modifier.fillMaxSize().padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            if (selectedCompany.isNotBlank()) "$selectedCompany — ${t.selectModelPopupTitle}" else t.selectModelPopupTitle,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = PrimaryBlue,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { showModelPicker = false }) {
                            Icon(Icons.Rounded.Close, contentDescription = t.close)
                        }
                    }
                    OutlinedTextField(
                        value = searchModel,
                        onValueChange = { searchModel = it },
                        placeholder = { Text(t.searchOrTypeModel) },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (searchModel.isNotBlank() && models.none { it.equals(searchModel.trim(), true) }) {
                        Button(
                            onClick = {
                                selectedModel = searchModel.trim()
                                syncProductName(selectedCompany, selectedModel)
                                showModelPicker = false
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("${t.useCustomModel}: \"${searchModel.trim()}\"", fontWeight = FontWeight.Bold)
                        }
                    }
                    LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(models) { model ->
                            val selected = model.equals(selectedModel, true)
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        selectedModel = model
                                        syncProductName(selectedCompany, model)
                                        showModelPicker = false
                                    },
                                color = if (selected) PrimaryBlue else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                            ) {
                                Text(
                                    model,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        OutlinedButton(onClick = { showModelPicker = false }) { Text(t.cancel, fontWeight = FontWeight.Bold) }
                    }
                }
            }
        }
    }

    if (showCameraPhotoCapture) {
        CameraPhotoCaptureDialog(
            languageCode = languageCode,
            onPhotoCaptured = { uri ->
                pickedUri = uri
                showCameraPhotoCapture = false
            },
            onDismiss = { showCameraPhotoCapture = false }
        )
    }

    if (showBarcodeScanner) {
        BarcodeScannerDialog(
            languageCode = languageCode,
            scanMode = "barcode",
            onCodeScanned = { code ->
                barcode = code
                showBarcodeScanner = false
            },
            onDismiss = { showBarcodeScanner = false }
        )
    }

    if (showQrScanner) {
        BarcodeScannerDialog(
            languageCode = languageCode,
            scanMode = "qr",
            onCodeScanned = { code ->
                qrCode = code
                showQrScanner = false
            },
            onDismiss = { showQrScanner = false }
        )
    }

    if (showDatePicker) {
        BusinessDatePickerDialog(
            initialDateKey = entryDateKey,
            confirmLabel = t.done,
            cancelLabel = t.cancel,
            onDateSelected = { entryDateKey = it },
            onDismiss = { showDatePicker = false }
        )
    }
}

@Composable
fun InventoryScreen(
    vm: HisabNexaViewModel,
    state: HisabNexaUiState,
    languageCode: String = "bn"
) {
    val t = L10n.of(languageCode)
    var adjustTarget by remember { mutableStateOf<ProductDto?>(null) }
    var deleteTarget by remember { mutableStateOf<ProductDto?>(null) }
    val lowStockList = state.products.filter { it.stockQuantity <= it.minStock }
    val totalPieces = state.products.sumOf { it.stockQuantity.coerceAtLeast(0.0) }
    val costValuation = state.products.sumOf {
        val unitCost = it.purchasePrice?.takeIf { p -> p > 0.0 } ?: it.sellingPrice
        (it.stockQuantity.coerceAtLeast(0.0) * unitCost).coerceAtLeast(0.0)
    }
    val retailValuation = state.products.sumOf {
        (it.stockQuantity.coerceAtLeast(0.0) * it.sellingPrice).coerceAtLeast(0.0)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(t.inventory, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (state.capabilities.canViewPurchasePrice) {
                        KpiStatCard(
                            title = t.costStockValueLabel,
                            value = CurrencyFormatter.bdt(costValuation),
                            icon = Icons.Rounded.AccountBalanceWallet,
                            accentColor = PrimaryBlue,
                            subtitle = "${totalPieces.toInt()} ${if (languageCode == "bn") "পিস" else "pcs"}",
                            modifier = Modifier.weight(1f)
                        )
                    }
                    KpiStatCard(
                        title = t.sellingStockValueLabel,
                        value = CurrencyFormatter.bdt(retailValuation),
                        icon = Icons.Rounded.Inventory,
                        accentColor = SuccessGreen,
                        subtitle = "${state.products.size} ${t.products}",
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    KpiStatCard(
                        title = t.totalStockQtyLabel,
                        value = "${totalPieces.toInt()} ${if (languageCode == "bn") "পিস" else "pcs"}",
                        icon = Icons.Rounded.Inventory2,
                        accentColor = RoyalBlue,
                        modifier = Modifier.weight(1f)
                    )
                    KpiStatCard(
                        title = t.lowStock,
                        value = "${lowStockList.size}",
                        icon = Icons.Rounded.WarningAmber,
                        accentColor = ErrorRed,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
        if (lowStockList.isNotEmpty()) {
            item {
                HisabNexaCard(modifier = Modifier.fillMaxWidth()) {
                    Text(t.lowStock, fontWeight = FontWeight.Bold, color = ErrorRed)
                    Spacer(modifier = Modifier.height(6.dp))
                    lowStockList.forEach { p ->
                        Text("• ${p.name}: ${p.stockQuantity} ${p.unit} (Min: ${p.minStock})", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
        item {
            SectionHeader(if (languageCode == "bn") "বর্তমান স্টক তালিকা" else "Current Stock Levels")
        }
        items(state.products) { p ->
            val unitVal = if (state.capabilities.canViewPurchasePrice) {
                p.purchasePrice?.takeIf { it > 0.0 } ?: p.sellingPrice
            } else {
                p.sellingPrice
            }
            val stockVal = (p.stockQuantity.coerceAtLeast(0.0) * unitVal).coerceAtLeast(0.0)
            HisabNexaCard(
                modifier = Modifier.fillMaxWidth(),
                containerColor = Color(0xFFF7FAFF),
                borderColor = Color(0xFFD5E4FF)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = p.name,
                            fontWeight = FontWeight.ExtraBold,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${p.sku} • ${t.stockLabel}: ${p.stockQuantity.toInt()} ${p.unit}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${t.totalStockValueTitle}: ${CurrencyFormatter.bdt(stockVal)}",
                            style = MaterialTheme.typography.labelLarge,
                            color = PrimaryBlue,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (state.capabilities.canManageInventory) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            OutlinedButton(
                                onClick = { adjustTarget = p },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Text(if (languageCode == "bn") "সমন্বয়" else "Adjust", fontWeight = FontWeight.Bold, maxLines = 1)
                            }
                            IconButton(
                                onClick = { deleteTarget = p },
                                modifier = Modifier.testTag("inventory_delete_product_${p.id}")
                            ) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = t.delete, tint = ErrorRed)
                            }
                        }
                    }
                }
            }
        }
        item {
            SectionHeader(if (languageCode == "bn") "সাম্প্রতিক স্টক পরিবর্তন" else "Recent Stock Movements")
        }
        items(state.stockMovements.take(20)) { m ->
            HisabNexaCard(modifier = Modifier.fillMaxWidth()) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column {
                        Text(m.movementType.replace("_", " ").uppercase(), fontWeight = FontWeight.SemiBold)
                        Text("${DateUtils.shortDate(m.createdAt)} • ${m.note}", style = MaterialTheme.typography.bodySmall)
                    }
                    Text(
                        "${if (m.quantityDelta >= 0) "+" else ""}${m.quantityDelta} (${m.stockAfter})",
                        color = if (m.quantityDelta >= 0) SuccessGreen else ErrorRed,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }

    adjustTarget?.let { prod ->
        var type by remember { mutableStateOf("stock_in") }
        var qty by remember { mutableStateOf("1") }
        var note by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { adjustTarget = null },
            title = { Text("${prod.name} — ${t.inventory}") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()).imePadding(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(
                            "stock_in" to (if (languageCode == "bn") "স্টক ইন" else "Stock In"),
                            "stock_out" to (if (languageCode == "bn") "স্টক আউট" else "Stock Out"),
                            "damaged" to (if (languageCode == "bn") "নষ্ট/ক্ষতি" else "Damaged")
                        ).forEach { (k, l) ->
                            FilterChip(
                                selected = type == k,
                                onClick = { type = k },
                                label = { Text(l) },
                                colors = hisabBlueChipColors()
                            )
                        }
                    }
                    OutlinedTextField(value = qty, onValueChange = { qty = it }, label = { Text(t.stockQtyLabel) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                    OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text(if (languageCode == "bn") "কারণ / নোট" else "Reason / Note") })
                }
            },
            confirmButton = {
                Button(onClick = {
                    val q = CurrencyFormatter.parseAmount(qty) ?: 0.0
                    if (q > 0) {
                        val delta = if (type == "stock_in") q else -q
                        vm.adjustStock(prod.id, type, delta, note)
                        adjustTarget = null
                    }
                }) { Text(t.save) }
            },
            dismissButton = { TextButton(onClick = { adjustTarget = null }) { Text(t.cancel) } }
        )
    }

    deleteTarget?.let { prod ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = {
                Text(
                    if (languageCode == "bn") "পণ্য মুছে ফেলবেন?" else "Delete Product?",
                    fontWeight = FontWeight.ExtraBold
                )
            },
            text = {
                Text(
                    if (languageCode == "bn")
                        "\"${prod.name}\" স্টক ও পণ্য তালিকা থেকে মুছে ফেলা হবে।"
                    else
                        "\"${prod.name}\" will be removed from your products and stock list.",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        vm.deleteProduct(prod.id)
                        deleteTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ErrorRed, contentColor = Color.White)
                ) {
                    Text(t.delete, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) {
                    Text(t.cancel, fontWeight = FontWeight.Bold)
                }
            }
        )
    }
}
