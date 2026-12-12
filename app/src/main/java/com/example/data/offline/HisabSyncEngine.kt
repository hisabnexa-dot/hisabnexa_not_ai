package com.example.data.offline

import com.example.core.model.PosCartItem
import com.example.core.model.ProductDto
import com.example.core.model.PurchaseCartItem
import com.example.data.repository.HisabNexaRepository
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class HisabSyncEngine(
    private val repo: HisabNexaRepository,
    private val store: OfflineSyncStore
) {
    private val syncMutex = Mutex()

    /**
     * Silently flushes all queued offline operations for [businessId] in strict FIFO order.
     * Returns true if the outbox is completely empty after flushing (safe to refresh from server).
     * Never throws; transient/offline errors pause syncing cleanly without data loss.
     */
    suspend fun flushOutboxSilently(businessId: String): Boolean {
        if (businessId.isBlank()) return false
        return syncMutex.withLock {
            val initialOps = store.getOutbox(businessId)
            if (initialOps.isEmpty()) return@withLock true

            // Silently ensure JWT is valid before replaying queued mutations
            repo.ensureValidSession()

            for (rawOp in initialOps) {
                // Re-read latest version of this op in case an earlier op remapped its IDs
                val op = store.getOutbox(businessId).firstOrNull { it.opId == rawOp.opId } ?: continue
                val result = executeOp(businessId, op)
                if (result.isSuccess) {
                    store.removeOp(businessId, op.opId)
                } else {
                    val err = result.exceptionOrNull() ?: IllegalStateException("Sync failed")
                    if (repo.isTransientSyncFailure(err)) {
                        // Offline or temporary network/server issue — pause silently and retry later
                        return@withLock false
                    } else {
                        // Permanent server validation rejection — retry up to 3 times, then drop poisoned op so queue doesn't stall
                        if (op.attempts >= 2) {
                            store.removeOp(businessId, op.opId)
                        } else {
                            store.incrementAttempt(businessId, op.opId)
                            return@withLock false
                        }
                    }
                }
            }
            store.getOutbox(businessId).isEmpty()
        }
    }

    private suspend fun executeOp(businessId: String, op: PendingSyncOp): Result<Unit> = runCatching {
        when (op.opType) {
            "CREATE_CUSTOMER" -> {
                val created = repo.createCustomer(
                    businessId = businessId,
                    name = op.name,
                    phone = op.phone,
                    address = op.address,
                    openingDue = op.amount
                ).getOrThrow()
                store.remapEntityId(businessId, "customer", op.localId, created.id)
            }

            "DELETE_CUSTOMER" -> {
                val targetId = store.resolveAlias(businessId, op.targetId) ?: op.targetId
                if (!targetId.startsWith("local-")) {
                    repo.deleteCustomer(targetId).getOrThrow()
                }
            }

            "CREATE_SUPPLIER" -> {
                val created = repo.createSupplier(
                    businessId = businessId,
                    name = op.name,
                    phone = op.phone,
                    company = op.company,
                    address = op.address,
                    openingDue = op.amount
                ).getOrThrow()
                store.remapEntityId(businessId, "supplier", op.localId, created.id)
            }

            "DELETE_SUPPLIER" -> {
                val targetId = store.resolveAlias(businessId, op.targetId) ?: op.targetId
                if (!targetId.startsWith("local-")) {
                    repo.deleteSupplier(targetId).getOrThrow()
                }
            }

            "CREATE_PRODUCT" -> {
                var uploadedUrl: String? = null
                val localPath = op.localFilePath
                if (!localPath.isNullOrBlank()) {
                    val localFile = java.io.File(localPath)
                    if (localFile.exists()) {
                        val upRes = repo.uploadFileToStorage("product-images", localPath)
                        if (upRes.isFailure) {
                            val upErr = upRes.exceptionOrNull()!!
                            if (repo.isTransientSyncFailure(upErr)) throw upErr
                        } else {
                            uploadedUrl = upRes.getOrNull()
                        }
                    }
                }
                val created = repo.createProduct(
                    businessId = businessId,
                    name = op.name,
                    category = op.category,
                    sku = op.sku,
                    barcode = op.barcode,
                    qrCode = op.qrCode,
                    purchasePrice = op.purchasePrice,
                    sellingPrice = op.sellingPrice,
                    stockQuantity = op.quantity,
                    unit = op.unit,
                    minStock = op.minStock,
                    imageUrl = uploadedUrl,
                    description = op.description
                ).getOrThrow()
                store.remapEntityId(businessId, "product", op.localId, created.id)
                store.deleteOfflineMediaFile(localPath)
            }

            "DELETE_PRODUCT" -> {
                val targetId = store.resolveAlias(businessId, op.targetId) ?: op.targetId
                if (!targetId.startsWith("local-")) {
                    repo.deleteProduct(targetId).getOrThrow()
                }
            }

            "ADJUST_STOCK" -> {
                val productId = store.resolveAlias(businessId, op.targetId) ?: op.targetId
                repo.adjustStock(
                    businessId = businessId,
                    productId = productId,
                    movementType = op.movementType,
                    delta = op.quantity,
                    note = op.note
                ).getOrThrow()
            }

            "CREATE_SALE" -> {
                val resolvedCustId = op.customerId?.let { store.resolveAlias(businessId, it) ?: it }
                    ?.takeIf { !it.startsWith("local-") }
                val cartItems = op.saleItems.map { item ->
                    val resolvedProdId = store.resolveAlias(businessId, item.productId) ?: item.productId
                    PosCartItem(
                        product = ProductDto(id = resolvedProdId, name = item.customName, sellingPrice = item.unitPrice),
                        quantity = item.quantity,
                        unitPrice = item.unitPrice,
                        discountAmount = item.discountAmount,
                        customName = item.customName
                    )
                }
                val res = repo.createSaleAtomic(
                    businessId = businessId,
                    customerId = resolvedCustId,
                    customerName = op.partyName,
                    customerPhone = op.partyPhone,
                    items = cartItems,
                    overallDiscount = op.discount,
                    vatPercent = op.vatPercent,
                    paidAmount = op.paidAmount,
                    paymentMethod = op.paymentMethod,
                    notes = op.note,
                    saleDateIso = op.saleDateIso
                ).getOrThrow()
                val serverSaleId = res["sale_id"]?.toString().orEmpty()
                if (serverSaleId.isNotBlank() && op.localId.isNotBlank()) {
                    store.remapEntityId(businessId, "sale", op.localId, serverSaleId)
                }
            }

            "CREATE_PURCHASE" -> {
                val resolvedSupId = op.supplierId?.let { store.resolveAlias(businessId, it) ?: it }
                    ?.takeIf { !it.startsWith("local-") }
                val cartItems = op.purchaseItems.map { item ->
                    val resolvedProdId = store.resolveAlias(businessId, item.productId) ?: item.productId
                    PurchaseCartItem(
                        product = ProductDto(id = resolvedProdId, purchasePrice = item.purchasePrice),
                        quantity = item.quantity,
                        purchasePrice = item.purchasePrice
                    )
                }
                repo.createPurchaseAtomic(
                    businessId = businessId,
                    supplierId = resolvedSupId,
                    supplierName = op.partyName,
                    supplierPhone = op.partyPhone,
                    items = cartItems,
                    discountAmount = op.discount,
                    paidAmount = op.paidAmount,
                    paymentMethod = op.paymentMethod,
                    notes = op.note
                ).getOrThrow()
            }

            "SALE_RETURN" -> {
                val resolvedSaleId = store.resolveAlias(businessId, op.saleId) ?: op.saleId
                val resolvedProdId = store.resolveAlias(businessId, op.targetId) ?: op.targetId
                repo.processSaleReturn(
                    businessId = businessId,
                    saleId = resolvedSaleId,
                    productId = resolvedProdId,
                    quantity = op.quantity,
                    refundAmount = op.amount,
                    reason = op.note
                ).getOrThrow()
            }

            "CREATE_EXPENSE" -> {
                repo.createExpense(
                    businessId = businessId,
                    category = op.category,
                    amount = op.amount,
                    date = op.dateStr,
                    method = op.paymentMethod,
                    desc = op.note
                ).getOrThrow()
            }

            "CREATE_INCOME" -> {
                repo.createIncome(
                    businessId = businessId,
                    category = op.category,
                    amount = op.amount,
                    date = op.dateStr,
                    method = op.paymentMethod,
                    desc = op.note
                ).getOrThrow()
            }

            "RECORD_PAYMENT" -> {
                val resolvedPartyId = store.resolveAlias(businessId, op.targetId) ?: op.targetId
                repo.recordPayment(
                    businessId = businessId,
                    partyType = op.partyType,
                    partyId = resolvedPartyId,
                    amount = op.amount,
                    method = op.paymentMethod,
                    note = op.note
                ).getOrThrow()
            }

            "UPDATE_BUSINESS_PROFILE" -> {
                var uploadedLogoUrl: String? = null
                val localPath = op.localFilePath
                if (!localPath.isNullOrBlank()) {
                    val localFile = java.io.File(localPath)
                    if (localFile.exists()) {
                        val upRes = repo.uploadFileToStorage("product-images", localPath)
                        if (upRes.isFailure) {
                            val upErr = upRes.exceptionOrNull()!!
                            if (repo.isTransientSyncFailure(upErr)) throw upErr
                        } else {
                            uploadedLogoUrl = upRes.getOrNull()
                        }
                    }
                }
                repo.updateBusinessProfile(
                    businessId = businessId,
                    name = op.name,
                    phone = op.phone,
                    address = op.address,
                    logoUrl = uploadedLogoUrl
                ).getOrThrow()
                store.deleteOfflineMediaFile(localPath)
            }

            "ADD_CUSTOMER_DUE" -> {
                val targetId = store.resolveAlias(businessId, op.targetId) ?: op.targetId
                if (!targetId.startsWith("local-")) {
                    repo.addCustomerDueAmount(
                        businessId = businessId,
                        customerId = targetId,
                        addedAmount = op.amount,
                        note = op.note
                    ).getOrThrow()
                }
            }

            "CREATE_MANUAL_SALE" -> {
                val resolvedCustId = op.customerId?.let { store.resolveAlias(businessId, it) ?: it }
                    ?.takeIf { !it.startsWith("local-") }
                val allProducts = repo.getProductsSecureRaw(businessId)
                var utilityProduct = allProducts.firstOrNull { it.sku == HisabNexaRepository.SYSTEM_MANUAL_SALE_SKU }
                if (utilityProduct == null) {
                    utilityProduct = repo.createProduct(
                        businessId = businessId,
                        name = "Manual Sale Entry",
                        category = "General",
                        sku = HisabNexaRepository.SYSTEM_MANUAL_SALE_SKU,
                        barcode = "HN-MS-000",
                        qrCode = "HN-MS-000",
                        purchasePrice = 0.0,
                        sellingPrice = op.amount,
                        stockQuantity = 1000.0,
                        unit = "Pcs",
                        minStock = 0.0,
                        imageUrl = null,
                        description = "System manual sale carrier"
                    ).getOrThrow()
                }
                repo.updateProduct(
                    utilityProduct.id,
                    mapOf(
                        "stock_quantity" to 1000.0,
                        "selling_price" to op.amount,
                        "purchase_price" to 0.0,
                        "status" to "inactive"
                    )
                ).getOrThrow()

                val itemName = op.note.trim().ifBlank { "Manual Sale" }
                val cartItems = listOf(
                    PosCartItem(
                        product = utilityProduct.copy(sellingPrice = op.amount),
                        quantity = 1.0,
                        unitPrice = op.amount,
                        discountAmount = 0.0,
                        customName = itemName
                    )
                )
                val res = repo.createSaleAtomic(
                    businessId = businessId,
                    customerId = resolvedCustId,
                    customerName = op.partyName,
                    customerPhone = op.partyPhone,
                    items = cartItems,
                    overallDiscount = op.discount,
                    vatPercent = 0.0,
                    paidAmount = op.paidAmount,
                    paymentMethod = op.paymentMethod,
                    notes = op.note,
                    saleDateIso = op.saleDateIso
                ).getOrThrow()
                val serverSaleId = res["sale_id"]?.toString().orEmpty()
                if (serverSaleId.isNotBlank() && op.localId.isNotBlank()) {
                    store.remapEntityId(businessId, "sale", op.localId, serverSaleId)
                }
                runCatching {
                    repo.updateProduct(
                        utilityProduct.id,
                        mapOf(
                            "stock_quantity" to 0.0,
                            "selling_price" to 0.0,
                            "status" to "inactive"
                        )
                    )
                }
            }
        }
    }
}
