package com.example.core.export

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import androidx.core.content.FileProvider
import com.example.R
import com.example.core.model.CustomerDto
import com.example.core.model.InvoiceDto
import com.example.core.model.LedgerEntryDto
import com.example.core.util.CurrencyFormatter
import com.example.core.util.DateUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

object ExportShareHelper {

    suspend fun loadLogoBitmap(context: Context, logoUrl: String?): Bitmap? = withContext(Dispatchers.IO) {
        if (!logoUrl.isNullOrBlank()) {
            val remote = runCatching {
                val conn = (URL(logoUrl).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 5000
                    readTimeout = 5000
                    instanceFollowRedirects = true
                }
                conn.inputStream.use { BitmapFactory.decodeStream(it) }
            }.getOrNull()
            if (remote != null) return@withContext remote
        }
        runCatching {
            BitmapFactory.decodeResource(context.resources, R.drawable.img_hisabnexa_logo)
        }.getOrNull()
    }

    fun generateInvoicePdf(
        context: Context,
        invoice: InvoiceDto,
        thermalMode: Boolean = false,
        shopLogoBitmap: Bitmap? = null
    ): File {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val safeNum = invoice.invoiceNumber.replace(Regex("[^A-Za-z0-9_-]"), "_")
        val file = File(dir, "${safeNum}${if (thermalMode) "_thermal" else "_a4"}.pdf")

        val logoBmp = shopLogoBitmap ?: runCatching {
            BitmapFactory.decodeResource(context.resources, R.drawable.img_hisabnexa_logo)
        }.getOrNull()
        val appBmp = runCatching {
            BitmapFactory.decodeResource(context.resources, R.drawable.img_hisabnexa_logo)
        }.getOrNull()

        val width = if (thermalMode) 300 else 595
        val height = if (thermalMode) (440 + invoice.itemsSnapshot.size * 24).coerceAtLeast(520) else 842

        val doc = PdfDocument()
        var pageNum = 1
        var page = doc.startPage(PdfDocument.PageInfo.Builder(width, height, pageNum).create())
        var canvas = page.canvas

        val sheetOuterMargin = if (thermalMode) 8f else 20f
        val innerPad = if (thermalMode) 16f else 32f

        val backdropPaint = Paint().apply {
            color = Color.parseColor("#DCE5F0")
            style = Paint.Style.FILL
        }
        val shadowPaint = Paint().apply {
            color = Color.parseColor("#B6C4D6")
            style = Paint.Style.FILL
        }
        val paperPaint = Paint().apply {
            color = Color.parseColor("#FFFFFA")
            style = Paint.Style.FILL
        }
        val paperBorderPaint = Paint().apply {
            color = Color.parseColor("#94A3B8")
            style = Paint.Style.STROKE
            strokeWidth = 1.2f
        }
        val topBrandBgPaint = Paint().apply {
            color = Color.parseColor("#0B3D91")
            style = Paint.Style.FILL
        }
        val topBrandPaint = Paint().apply {
            color = Color.WHITE
            textSize = if (thermalMode) 9f else 11f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val memoBadgePaint = Paint().apply {
            color = Color.parseColor("#00E5FF")
            textSize = if (thermalMode) 8.5f else 10.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val shopNamePaint = Paint().apply {
            color = Color.parseColor("#071B4A")
            textSize = if (thermalMode) 12.5f else 17f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val navyBoldPaint = Paint().apply {
            color = Color.parseColor("#071B4A")
            textSize = if (thermalMode) 9.5f else 11.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val bodyPaint = Paint().apply {
            color = Color.parseColor("#172554")
            textSize = if (thermalMode) 8.5f else 10f
        }
        val mutedPaint = Paint().apply {
            color = Color.parseColor("#64748B")
            textSize = if (thermalMode) 7.5f else 9f
        }
        val blueBoldPaint = Paint().apply {
            color = Color.parseColor("#0B3D91")
            textSize = if (thermalMode) 8.5f else 10f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val gridLinePaint = Paint().apply {
            color = Color.parseColor("#94A3B8")
            style = Paint.Style.STROKE
            strokeWidth = 0.9f
        }
        val accentRulePaint = Paint().apply {
            color = Color.parseColor("#0B3D91")
            strokeWidth = 1.6f
        }
        val altRowPaint = Paint().apply {
            color = Color.parseColor("#F5F9FF")
            style = Paint.Style.FILL
        }
        val tableHeaderBgPaint = Paint().apply {
            color = Color.parseColor("#E8F1FF")
            style = Paint.Style.FILL
        }
        val infoBoxBgPaint = Paint().apply {
            color = Color.parseColor("#F8FAFC")
            style = Paint.Style.FILL
        }
        val duePaint = Paint().apply {
            color = if (invoice.dueAmount > 0) Color.parseColor("#DC2626") else Color.parseColor("#16A34A")
            textSize = if (thermalMode) 9.5f else 11.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }

        fun drawPaperBackdrop() {
            if (!thermalMode) {
                canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), backdropPaint)
                canvas.drawRoundRect(
                    RectF(sheetOuterMargin + 4f, sheetOuterMargin + 5f, width - sheetOuterMargin + 4f, height - sheetOuterMargin + 5f),
                    6f, 6f, shadowPaint
                )
            }
            val paperRect = RectF(sheetOuterMargin, sheetOuterMargin, width - sheetOuterMargin, height - sheetOuterMargin)
            canvas.drawRoundRect(paperRect, 6f, 6f, paperPaint)
            canvas.drawRoundRect(paperRect, 6f, 6f, paperBorderPaint)
        }

        val colSl = innerPad
        val colItem = innerPad + (if (thermalMode) 22f else 32f)
        val colQty = if (thermalMode) width * 0.52f else width * 0.52f
        val colRate = if (thermalMode) width * 0.67f else width * 0.66f
        val colTotal = if (thermalMode) width * 0.82f else width * 0.81f
        val tableRight = width - innerPad

        fun drawTableHeader(yTop: Float): Float {
            val h = if (thermalMode) 20f else 24f
            canvas.drawRect(colSl, yTop, tableRight, yTop + h, tableHeaderBgPaint)
            canvas.drawRect(colSl, yTop, tableRight, yTop + h, gridLinePaint)
            canvas.drawLine(colItem, yTop, colItem, yTop + h, gridLinePaint)
            canvas.drawLine(colQty, yTop, colQty, yTop + h, gridLinePaint)
            canvas.drawLine(colRate, yTop, colRate, yTop + h, gridLinePaint)
            canvas.drawLine(colTotal, yTop, colTotal, yTop + h, gridLinePaint)
            val ty = yTop + (if (thermalMode) 13.5f else 16f)
            canvas.drawText("SL", colSl + 5f, ty, blueBoldPaint)
            canvas.drawText("Item", colItem + 5f, ty, blueBoldPaint)
            canvas.drawText("Qty", colQty + 4f, ty, blueBoldPaint)
            canvas.drawText("Rate", colRate + 4f, ty, blueBoldPaint)
            canvas.drawText("Total", colTotal + 4f, ty, blueBoldPaint)
            return yTop + h
        }

        drawPaperBackdrop()

        // Top Company Bar (HisabNexa + CASH MEMO / INVOICE)
        val brandBarTop = sheetOuterMargin
        val brandBarBottom = brandBarTop + (if (thermalMode) 24f else 30f)
        canvas.drawRect(sheetOuterMargin, brandBarTop, width - sheetOuterMargin, brandBarBottom, topBrandBgPaint)
        if (appBmp != null) {
            val logoSz = if (thermalMode) 14f else 18f
            val lTop = brandBarTop + (if (thermalMode) 5f else 6f)
            canvas.drawBitmap(appBmp, null, RectF(innerPad, lTop, innerPad + logoSz, lTop + logoSz), null)
            canvas.drawText("HisabNexa", innerPad + logoSz + 6f, brandBarTop + (if (thermalMode) 15f else 19f), topBrandPaint)
        } else {
            canvas.drawText("HisabNexa", innerPad, brandBarTop + (if (thermalMode) 15f else 19f), topBrandPaint)
        }
        val memoTxt = "CASH MEMO / INVOICE"
        canvas.drawText(
            memoTxt,
            tableRight - memoBadgePaint.measureText(memoTxt),
            brandBarTop + (if (thermalMode) 15f else 19f),
            memoBadgePaint
        )

        // Shop Header (Shop Logo + Shop Name + Phone + Address)
        var y = brandBarBottom + (if (thermalMode) 12f else 16f)
        val shopLogoSize = if (thermalMode) 28f else 42f
        val textStartX = if (logoBmp != null) {
            val dest = RectF(innerPad, y, innerPad + shopLogoSize, y + shopLogoSize)
            canvas.drawBitmap(logoBmp, Rect(0, 0, logoBmp.width, logoBmp.height), dest, null)
            canvas.drawRect(dest, gridLinePaint)
            innerPad + shopLogoSize + (if (thermalMode) 8f else 12f)
        } else {
            innerPad
        }

        canvas.drawText(
            invoice.businessName.ifBlank { "HisabNexa Store" }.take(if (thermalMode) 24 else 36),
            textStartX,
            y + (if (thermalMode) 12f else 16f),
            shopNamePaint
        )
        val contactLine = listOfNotNull(
            invoice.businessPhone.takeIf { it.isNotBlank() }?.let { "Ph: $it" },
            invoice.businessAddress.takeIf { it.isNotBlank() }?.take(38)
        ).joinToString("  |  ")
        if (contactLine.isNotBlank()) {
            canvas.drawText(contactLine, textStartX, y + (if (thermalMode) 24f else 32f), mutedPaint)
        }

        y += shopLogoSize + (if (thermalMode) 8f else 12f)
        canvas.drawLine(innerPad, y, tableRight, y, accentRulePaint)
        y += (if (thermalMode) 8f else 12f)

        // Bordered Customer & Invoice Info Box
        val infoH = if (thermalMode) 44f else 48f
        canvas.drawRect(innerPad, y, tableRight, y + infoH, infoBoxBgPaint)
        canvas.drawRect(innerPad, y, tableRight, y + infoH, gridLinePaint)
        val midX = innerPad + (tableRight - innerPad) * 0.54f
        canvas.drawLine(midX, y, midX, y + infoH, gridLinePaint)

        canvas.drawText(
            "Customer: ${invoice.customerName.take(if (thermalMode) 16 else 24)}",
            innerPad + 6f,
            y + 16f,
            navyBoldPaint
        )
        canvas.drawText(
            "Phone: ${invoice.customerPhone.ifBlank { "Walk-in" }.take(20)}",
            innerPad + 6f,
            y + 33f,
            mutedPaint
        )
        canvas.drawText(
            "No: ${invoice.invoiceNumber}",
            midX + 6f,
            y + 16f,
            blueBoldPaint
        )
        canvas.drawText(
            "Date: ${DateUtils.shortDate(invoice.issuedAt)} (${invoice.paymentMethod.uppercase()})",
            midX + 6f,
            y + 33f,
            mutedPaint
        )
        y += infoH + (if (thermalMode) 10f else 14f)

        // Bordered Khata Ledger Table
        y = drawTableHeader(y)
        val rowStep = if (thermalMode) 19f else 23f
        invoice.itemsSnapshot.forEachIndexed { idx, item ->
            if (!thermalMode && y > height - 155f) {
                doc.finishPage(page)
                pageNum += 1
                page = doc.startPage(PdfDocument.PageInfo.Builder(width, height, pageNum).create())
                canvas = page.canvas
                drawPaperBackdrop()
                y = sheetOuterMargin + 24f
                canvas.drawText("${invoice.invoiceNumber} (Page $pageNum)", innerPad, y, blueBoldPaint)
                y += 12f
                y = drawTableHeader(y)
            }

            if (idx % 2 == 1) {
                canvas.drawRect(colSl, y, tableRight, y + rowStep, altRowPaint)
            }
            canvas.drawRect(colSl, y, tableRight, y + rowStep, gridLinePaint)
            canvas.drawLine(colItem, y, colItem, y + rowStep, gridLinePaint)
            canvas.drawLine(colQty, y, colQty, y + rowStep, gridLinePaint)
            canvas.drawLine(colRate, y, colRate, y + rowStep, gridLinePaint)
            canvas.drawLine(colTotal, y, colTotal, y + rowStep, gridLinePaint)

            val baseline = y + (if (thermalMode) 13f else 15.5f)
            canvas.drawText("${idx + 1}", colSl + 5f, baseline, mutedPaint)
            canvas.drawText(
                item.productName.take(if (thermalMode) 15 else 28),
                colItem + 5f,
                baseline,
                bodyPaint
            )
            val qtyStr = "${if (item.quantity % 1.0 == 0.0) item.quantity.toInt() else item.quantity} ${item.unit}"
            canvas.drawText(qtyStr.take(9), colQty + 4f, baseline, bodyPaint)
            canvas.drawText(CurrencyFormatter.bdt(item.unitPrice), colRate + 4f, baseline, mutedPaint)
            canvas.drawText(CurrencyFormatter.bdt(item.lineTotal), colTotal + 4f, baseline, navyBoldPaint)
            y += rowStep
        }

        y += 12f
        // Bordered Totals Box
        val boxLeft = if (thermalMode) innerPad else width * 0.52f
        val totalsRows = buildList {
            add("Subtotal" to CurrencyFormatter.bdt(invoice.subtotal))
            if (invoice.discountTotal > 0) add("Discount" to "-${CurrencyFormatter.bdt(invoice.discountTotal)}")
            if (invoice.vatAmount > 0) add("VAT" to CurrencyFormatter.bdt(invoice.vatAmount))
        }
        val boxH = (totalsRows.size * 16f) + 56f
        canvas.drawRect(boxLeft, y, tableRight, y + boxH, infoBoxBgPaint)
        canvas.drawRect(boxLeft, y, tableRight, y + boxH, gridLinePaint)

        var ty = y + 16f
        totalsRows.forEach { (k, v) ->
            canvas.drawText(k, boxLeft + 8f, ty, mutedPaint)
            canvas.drawText(v, tableRight - 8f - bodyPaint.measureText(v), ty, bodyPaint)
            ty += 16f
        }
        canvas.drawLine(boxLeft, ty - 6f, tableRight, ty - 6f, accentRulePaint)
        ty += 8f
        canvas.drawText("Grand Total", boxLeft + 8f, ty, navyBoldPaint)
        val gtStr = CurrencyFormatter.bdt(invoice.grandTotal)
        canvas.drawText(gtStr, tableRight - 8f - blueBoldPaint.measureText(gtStr), ty, blueBoldPaint)
        ty += 17f
        val paidDueTxt = "Paid: ${CurrencyFormatter.bdt(invoice.paidAmount)} | Due: ${CurrencyFormatter.bdt(invoice.dueAmount)}"
        canvas.drawText(paidDueTxt, boxLeft + 8f, ty, duePaint)

        // Signature Row
        val sigY = (y + boxH + (if (thermalMode) 36f else 48f)).coerceAtMost(height - sheetOuterMargin - 28f)
        val sigWidth = if (thermalMode) 90f else 150f
        canvas.drawLine(innerPad, sigY, innerPad + sigWidth, sigY, gridLinePaint)
        canvas.drawText("Customer Signature", innerPad + 6f, sigY + 12f, mutedPaint)

        canvas.drawLine(tableRight - sigWidth, sigY, tableRight, sigY, gridLinePaint)
        canvas.drawText("Seller Signature", tableRight - sigWidth + 12f, sigY + 12f, mutedPaint)

        val footerY = height - sheetOuterMargin - 8f
        val footerText = "Powered by HisabNexa"
        canvas.drawText(footerText, (width - mutedPaint.measureText(footerText)) / 2f, footerY, mutedPaint)

        doc.finishPage(page)
        FileOutputStream(file).use { doc.writeTo(it) }
        doc.close()
        return file
    }

    fun generateCustomerAllInvoicesPdf(
        context: Context,
        businessName: String,
        businessPhone: String,
        businessAddress: String,
        customer: CustomerDto,
        invoices: List<InvoiceDto>
    ): File {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val safeCust = customer.name.replace(Regex("[^A-Za-z0-9_-]"), "_").ifBlank { "customer" }
        val file = File(dir, "invoices_${safeCust}.pdf")

        val width = 595
        val height = 842
        val pad = 32f
        val doc = PdfDocument()
        var pageNum = 1
        var page = doc.startPage(PdfDocument.PageInfo.Builder(width, height, pageNum).create())
        var canvas: Canvas = page.canvas

        val headerBgPaint = Paint().apply { color = Color.parseColor("#0B3D91"); style = Paint.Style.FILL }
        val headerWhitePaint = Paint().apply {
            color = Color.WHITE; textSize = 18f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val headerSubPaint = Paint().apply { color = Color.parseColor("#DCEBFF"); textSize = 10f }
        val sectionPaint = Paint().apply {
            color = Color.parseColor("#0B3D91"); textSize = 13f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val bodyPaint = Paint().apply { color = Color.parseColor("#172554"); textSize = 10.5f }
        val boldBodyPaint = Paint().apply {
            color = Color.parseColor("#071B4A"); textSize = 10.5f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val mutedPaint = Paint().apply { color = Color.parseColor("#64748B"); textSize = 9.5f }
        val boxBgPaint = Paint().apply { color = Color.parseColor("#F1F5F9"); style = Paint.Style.FILL }
        val linePaint = Paint().apply { color = Color.parseColor("#CBD5E1"); strokeWidth = 1f }

        fun ensureSpace(needed: Float, yCurrent: Float): Float {
            if (yCurrent + needed <= height - 42f) return yCurrent
            doc.finishPage(page)
            pageNum += 1
            page = doc.startPage(PdfDocument.PageInfo.Builder(width, height, pageNum).create())
            canvas = page.canvas
            canvas.drawText("${customer.name} — Invoices & Products (Page $pageNum)", pad, 36f, mutedPaint)
            return 56f
        }

        // Top Banner
        canvas.drawRect(0f, 0f, width.toFloat(), 76f, headerBgPaint)
        canvas.drawText(businessName.ifBlank { "HisabNexa Store" }, pad, 32f, headerWhitePaint)
        val bizSub = listOfNotNull(
            businessPhone.takeIf { it.isNotBlank() },
            businessAddress.takeIf { it.isNotBlank() }?.take(42)
        ).joinToString(" • ")
        canvas.drawText(bizSub.ifBlank { "Customer Invoices & Products Report" }, pad, 52f, headerSubPaint)

        var y = 96f
        val totalBilled = invoices.sumOf { it.grandTotal }
        val totalPaid = invoices.sumOf { it.paidAmount }

        // Customer Summary Box
        canvas.drawRoundRect(RectF(pad, y, width - pad, y + 66f), 8f, 8f, boxBgPaint)
        canvas.drawText("Customer: ${customer.name} (${customer.phone.ifBlank { "N/A" }})", pad + 12f, y + 20f, boldBodyPaint)
        if (customer.address.isNotBlank()) {
            canvas.drawText("Address: ${customer.address.take(56)}", pad + 12f, y + 36f, mutedPaint)
        }
        canvas.drawText(
            "Invoices: ${invoices.size}   |   Total Billed: ${CurrencyFormatter.bdt(totalBilled)}   |   Paid: ${CurrencyFormatter.bdt(totalPaid)}   |   Due: ${CurrencyFormatter.bdt(customer.currentDue)}",
            pad + 12f,
            y + 54f,
            boldBodyPaint
        )
        y += 86f

        // Aggregated Products Purchased
        data class ProductAgg(val name: String, val unit: String, var qty: Double = 0.0, var total: Double = 0.0)
        val aggMap = linkedMapOf<String, ProductAgg>()
        invoices.forEach { inv ->
            inv.itemsSnapshot.forEach { item ->
                val key = "${item.productName.trim().lowercase()}|${item.unit}"
                val existing = aggMap.getOrPut(key) { ProductAgg(item.productName, item.unit) }
                existing.qty += item.quantity
                existing.total += item.lineTotal
            }
        }

        if (aggMap.isNotEmpty()) {
            y = ensureSpace(46f, y)
            canvas.drawText("All Purchased Products (${aggMap.size})", pad, y, sectionPaint)
            y += 18f
            aggMap.values.forEachIndexed { idx, p ->
                y = ensureSpace(18f, y)
                val qtyTxt = if (p.qty % 1.0 == 0.0) p.qty.toInt().toString() else p.qty.toString()
                canvas.drawText("${idx + 1}. ${p.name.take(34)}", pad + 6f, y, bodyPaint)
                canvas.drawText("$qtyTxt ${p.unit}", width * 0.62f, y, boldBodyPaint)
                canvas.drawText(CurrencyFormatter.bdt(p.total), width - pad - 65f, y, boldBodyPaint)
                y += 17f
            }
            y += 8f
            canvas.drawLine(pad, y, width - pad, y, linePaint)
            y += 22f
        }

        // Detailed Invoices List
        y = ensureSpace(40f, y)
        canvas.drawText("Detailed Invoices (${invoices.size})", pad, y, sectionPaint)
        y += 20f

        invoices.forEach { inv ->
            y = ensureSpace(44f, y)
            canvas.drawText(
                "${inv.invoiceNumber}  •  ${DateUtils.shortDate(inv.issuedAt)}  •  ${inv.paymentMethod.uppercase()}",
                pad,
                y,
                boldBodyPaint
            )
            canvas.drawText(
                "Total: ${CurrencyFormatter.bdt(inv.grandTotal)} | Paid: ${CurrencyFormatter.bdt(inv.paidAmount)} | Due: ${CurrencyFormatter.bdt(inv.dueAmount)}",
                width - pad - 240f,
                y,
                mutedPaint
            )
            y += 15f
            inv.itemsSnapshot.forEach { line ->
                y = ensureSpace(16f, y)
                val qStr = if (line.quantity % 1.0 == 0.0) line.quantity.toInt().toString() else line.quantity.toString()
                canvas.drawText("  - ${line.productName.take(36)} ($qStr ${line.unit} x ${CurrencyFormatter.bdt(line.unitPrice)})", pad + 8f, y, mutedPaint)
                canvas.drawText(CurrencyFormatter.bdt(line.lineTotal), width - pad - 60f, y, bodyPaint)
                y += 14f
            }
            y += 6f
            canvas.drawLine(pad, y, width - pad, y, linePaint)
            y += 16f
        }

        doc.finishPage(page)
        FileOutputStream(file).use { doc.writeTo(it) }
        doc.close()
        return file
    }

    fun generateTextReportPdf(context: Context, title: String, lines: List<String>, fileName: String): File {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val file = File(dir, fileName)
        val doc = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create()
        val page = doc.startPage(pageInfo)
        val canvas = page.canvas

        val titlePaint = Paint().apply {
            color = Color.parseColor("#071B4A")
            textSize = 18f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val bodyPaint = Paint().apply {
            color = Color.parseColor("#172554")
            textSize = 11f
        }

        var y = 48f
        canvas.drawText("HisabNexa — $title", 36f, y, titlePaint)
        y += 28f
        lines.take(36).forEach { line ->
            canvas.drawText(line.take(86), 36f, y, bodyPaint)
            y += 18f
        }

        doc.finishPage(page)
        FileOutputStream(file).use { doc.writeTo(it) }
        doc.close()
        return file
    }

    fun generateCsvFile(context: Context, fileName: String, header: String, rows: List<String>): File {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val file = File(dir, fileName)
        file.writeText(buildString {
            appendLine(header)
            rows.forEach { appendLine(it) }
        })
        return file
    }

    fun generateCustomerStatementPdf(
        context: Context,
        businessName: String,
        customerName: String,
        customerPhone: String,
        currentDue: Double,
        entries: List<LedgerEntryDto>
    ): File {
        val lines = buildList {
            add("Business: $businessName")
            add("Customer: $customerName ($customerPhone)")
            add("Current Due: ${CurrencyFormatter.bdt(currentDue)}")
            add("------------------------------------------------------------")
            entries.forEach { e ->
                add("${DateUtils.shortDate(e.createdAt)} | ${e.entryType.uppercase()} | Dr: ${CurrencyFormatter.bdt(e.debitAmount)} | Cr: ${CurrencyFormatter.bdt(e.creditAmount)} | Bal: ${CurrencyFormatter.bdt(e.balanceAfter)}")
            }
        }
        return generateTextReportPdf(context, "Customer Statement", lines, "statement_${customerName.replace(" ", "_")}.pdf")
    }

    fun shareFile(context: Context, file: File, mimeType: String, title: String) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, title))
    }

    fun shareToWhatsApp(context: Context, message: String, pdfFile: File? = null) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            if (pdfFile != null) {
                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", pdfFile)
                type = "application/pdf"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } else {
                type = "text/plain"
            }
            putExtra(Intent.EXTRA_TEXT, message)
            setPackage("com.whatsapp")
        }
        try {
            context.startActivity(intent)
        } catch (_: Exception) {
            intent.setPackage(null)
            context.startActivity(Intent.createChooser(intent, "Share via WhatsApp"))
        }
    }

    fun shareToMessenger(context: Context, message: String, pdfFile: File? = null) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            if (pdfFile != null) {
                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", pdfFile)
                type = "application/pdf"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } else {
                type = "text/plain"
            }
            putExtra(Intent.EXTRA_TEXT, message)
            setPackage("com.facebook.orca")
        }
        try {
            context.startActivity(intent)
        } catch (_: Exception) {
            intent.setPackage(null)
            context.startActivity(Intent.createChooser(intent, "Share via Messenger"))
        }
    }

    fun printPdf(context: Context, file: File, jobName: String) {
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return
        val adapter = object : PrintDocumentAdapter() {
            override fun onLayout(
                oldAttributes: PrintAttributes?,
                newAttributes: PrintAttributes?,
                cancellationSignal: CancellationSignal?,
                callback: LayoutResultCallback?,
                extras: Bundle?
            ) {
                if (cancellationSignal?.isCanceled == true) {
                    callback?.onLayoutCancelled()
                    return
                }
                val info = PrintDocumentInfo.Builder(file.name)
                    .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                    .setPageCount(PrintDocumentInfo.PAGE_COUNT_UNKNOWN)
                    .build()
                callback?.onLayoutFinished(info, true)
            }

            override fun onWrite(
                pages: Array<out PageRange>?,
                destination: ParcelFileDescriptor?,
                cancellationSignal: CancellationSignal?,
                callback: WriteResultCallback?
            ) {
                try {
                    FileInputStream(file).use { input ->
                        FileOutputStream(destination?.fileDescriptor).use { output ->
                            input.copyTo(output)
                        }
                    }
                    callback?.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                } catch (e: Exception) {
                    callback?.onWriteFailed(e.message)
                }
            }
        }
        printManager.print(jobName, adapter, PrintAttributes.Builder().build())
    }
}
