package com.example.util

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.example.data.local.SessionFullDetail
import com.example.data.local.TransferEntity
import com.example.data.repository.calculateEffectiveSalary
import com.example.ui.viewmodel.ReconciliationStatus
import com.example.ui.viewmodel.formatMoney
import com.example.ui.viewmodel.formatQtyForDisplay
import java.io.OutputStream
import kotlin.math.abs

object PdfReportGenerator {

    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842
    private const val MARGIN_X = 36f
    private const val MARGIN_TOP = 40f
    private const val MARGIN_BOTTOM = 40f
    private const val CONTENT_WIDTH = PAGE_WIDTH - (MARGIN_X * 2)

    fun writeSessionsPdf(
        details: List<SessionFullDetail>,
        outputStream: OutputStream,
        language: String = "es"
    ) {
        val isEn = language == "en"
        val document = PdfDocument()
        try {
            val writer = PdfPageWriter(document, isEn)
            if (details.isEmpty()) {
                writer.drawTitle(
                    "BLACK BOX",
                    if (isEn) "No shifts recorded" else "Sin jornadas registradas"
                )
                writer.finishPage()
            } else {
                details.forEachIndexed { idx, detail ->
                    if (idx > 0) {
                        writer.startNewPage()
                    }
                    renderSession(writer, detail, isEn)
                }
                writer.finishPage()
            }
            document.writeTo(outputStream)
        } finally {
            document.close()
        }
    }

    private fun renderSession(writer: PdfPageWriter, detail: SessionFullDetail, isEn: Boolean) {
        val s = detail.session
        val shiftText = if (s.shift == "NOCHE") {
            if (isEn) "NIGHT" else "NOCHE"
        } else {
            if (isEn) "DAY" else "DÍA"
        }
        val workerPart = s.workerName.trim().let {
            if (it.isNotEmpty()) {
                if (isEn) "  |  Worker: $it" else "  |  Dependiente: $it"
            } else ""
        }
        writer.drawTitle(
            title = "BLACK BOX",
            subtitle = if (isEn) {
                "Shift Report  |  Date: ${s.date}  |  Shift: $shiftText$workerPart"
            } else {
                "Reporte de Jornada  |  Fecha: ${s.date}  |  Turno: $shiftText$workerPart"
            }
        )

        val effectiveSales = if (s.manualSales > 0.0) {
            s.manualSales
        } else {
            detail.sales.sumOf { it.sale.total }
        }
        val usdTotal = s.usdAmount * s.usdRate
        val transfersList = if (detail.transfers.isNotEmpty()) {
            detail.transfers.filter { it.baseAmount > 0.0 }
        } else if (s.transferBase > 0.0) {
            listOf(TransferEntity(sessionId = s.id, baseAmount = s.transferBase, pct = s.transferPct))
        } else {
            emptyList()
        }
        val totalTransferBase = transfersList.sumOf { it.baseAmount }
        val activeExtras = detail.extraDeductions.filter { it.amount > 0.0 || it.concept.isNotBlank() }
        val totalExtras = activeExtras.sumOf { it.amount }
        val effectiveSalary = calculateEffectiveSalary(
            manualSales = effectiveSales,
            salaryBase = s.salary,
            salaryPct = s.salaryPct,
            salaryPctMode = s.salaryPctMode
        )
        val totalExpenses = effectiveSalary + usdTotal + totalTransferBase + s.adminAmount + s.rebateAmount + totalExtras
        val netExpected = effectiveSales - totalExpenses
        val totalCounted = detail.denominations.sumOf { it.value * it.count }
        val diff = totalCounted - netExpected
        val status = when {
            abs(diff) < 0.01 -> ReconciliationStatus.BALANCED
            diff > 0 -> ReconciliationStatus.SURPLUS
            else -> ReconciliationStatus.DEFICIT
        }

        // 1. Resumen de Caja
        writer.drawSectionHeader(if (isEn) "1. CASH SUMMARY" else "1. RESUMEN DE CAJA")
        writer.drawKeyValueRow(if (isEn) "Total Sales" else "Venta Total", "$${formatMoney(effectiveSales)}", bold = true)

        val salaryLabel = if (s.salaryPct > 0.0) {
            val pctStr = formatQtyForDisplay(s.salaryPct)
            val prefix = if (isEn) "Salary" else "Salario"
            val baseWord = if (isEn) "Base" else "Fijo"
            val salesWord = if (isEn) "% sales" else "% venta"
            val sep = if (s.salaryPctMode == "BASE") {
                if (isEn) " or " else " o "
            } else {
                " + "
            }
            "$prefix ($baseWord $${formatMoney(s.salary)}$sep$pctStr$salesWord)"
        } else {
            if (isEn) "Salary" else "Salario"
        }
        writer.drawKeyValueRow(salaryLabel, "-$${formatMoney(effectiveSalary)}")
        writer.drawKeyValueRow(
            if (isEn) {
                "USD (${formatQtyForDisplay(s.usdAmount)} × ${formatQtyForDisplay(s.usdRate)})"
            } else {
                "Dólares (${formatQtyForDisplay(s.usdAmount)} × ${formatQtyForDisplay(s.usdRate)})"
            },
            "-$${formatMoney(usdTotal)}"
        )
        if (transfersList.isEmpty()) {
            writer.drawKeyValueRow(if (isEn) "Transfers" else "Transferencias", "-$0.00")
        } else {
            transfersList.forEachIndexed { idx, t ->
                val defaultName = if (isEn) "Transfer #${idx + 1}" else "Transferencia #${idx + 1}"
                val title = t.label.trim().ifEmpty { defaultName }
                val label = if (t.pct > 0.0) {
                    val withPct = t.baseAmount + (t.baseAmount * (t.pct / 100.0))
                    "$title (+${formatQtyForDisplay(t.pct)}% = $${formatMoney(withPct)})"
                } else {
                    title
                }
                writer.drawKeyValueRow(label, "-$${formatMoney(t.baseAmount)}")
            }
        }
        if (s.adminAmount > 0.0 || s.adminNote.isNotBlank()) {
            val note = s.adminNote.trim().let { if (it.isNotEmpty()) " ($it)" else "" }
            val adminName = if (isEn) "Admin" else "Administrador"
            writer.drawKeyValueRow("$adminName$note", "-$${formatMoney(s.adminAmount)}")
        }
        if (s.rebateAmount > 0.0 || s.rebateNote.isNotBlank()) {
            val note = s.rebateNote.trim().let { if (it.isNotEmpty()) " ($it)" else "" }
            val rebateName = if (isEn) "Rebate" else "Rebajar"
            writer.drawKeyValueRow("$rebateName$note", "-$${formatMoney(s.rebateAmount)}")
        }
        activeExtras.forEachIndexed { idx, extra ->
            val defaultConcept = if (isEn) "Other #${idx + 1}" else "Otro gasto #${idx + 1}"
            val concept = extra.concept.trim().ifEmpty { defaultConcept }
            writer.drawKeyValueRow(concept, "-$${formatMoney(extra.amount)}")
        }
        writer.drawDivider()
        writer.drawKeyValueRow(
            if (isEn) "Total Deductions" else "Total Descuentos",
            "-$${formatMoney(totalExpenses)}",
            bold = true
        )
        writer.drawKeyValueRow(
            if (isEn) "Expected Cash" else "Efectivo Esperado",
            "$${formatMoney(netExpected)}",
            bold = true
        )
        writer.drawKeyValueRow(
            if (isEn) "Counted Cash" else "Efectivo Contado",
            "$${formatMoney(totalCounted)}",
            bold = true
        )
        val statusText = when (status) {
            ReconciliationStatus.BALANCED -> if (isEn) "BALANCED ($0.00)" else "CAJA CUADRADA ($0.00)"
            ReconciliationStatus.SURPLUS -> if (isEn) "SURPLUS (+$${formatMoney(diff)})" else "SOBRANTE (+$${formatMoney(diff)})"
            ReconciliationStatus.DEFICIT -> if (isEn) "SHORTAGE (-$${formatMoney(abs(diff))})" else "FALTANTE (-$${formatMoney(abs(diff))})"
        }
        writer.drawHighlightStatus(statusText, status)

        // 2. Conteo de Billetes
        writer.drawSectionHeader(if (isEn) "2. BILL COUNT" else "2. CONTEO DE BILLETES")
        val countedDenoms = detail.denominations.filter { it.count > 0 && it.value > 0.0 }
        if (countedDenoms.isEmpty()) {
            writer.drawMutedLine(if (isEn) "No bills recorded." else "Sin billetes registrados.")
        } else {
            writer.drawTableRow(
                columns = if (isEn) listOf("Value", "Qty", "Subtotal") else listOf("Denominación", "Cantidad", "Subtotal"),
                weights = floatArrayOf(0.4f, 0.25f, 0.35f),
                alignRightFrom = 1,
                isHeader = true
            )
            countedDenoms.forEach { d ->
                writer.drawTableRow(
                    columns = listOf(
                        "$${formatQtyForDisplay(d.value)}",
                        d.count.toString(),
                        "$${formatMoney(d.value * d.count)}"
                    ),
                    weights = floatArrayOf(0.4f, 0.25f, 0.35f),
                    alignRightFrom = 1
                )
            }
        }

        // 3. Productos (Inicio | Final | Vendido | Total)
        data class ProdAcc(var qty: Double = 0.0, var lastPrice: Double = 0.0)
        val prodMap = mutableMapOf<String, ProdAcc>()
        detail.sales.forEach { sale ->
            sale.items.forEach { item ->
                val acc = prodMap.getOrPut(item.name) { ProdAcc() }
                acc.qty += item.qty
                acc.lastPrice = item.price
            }
        }
        val stateMap = detail.productStates.associateBy { it.productName }
        stateMap.keys.forEach { name ->
            if (stateMap[name]?.initialQty != null && !prodMap.containsKey(name)) {
                prodMap[name] = ProdAcc()
            }
        }

        writer.drawSectionHeader(
            if (isEn) "3. PRODUCTS (${prodMap.size})  [Start · End · Sold]"
            else "3. PRODUCTOS (${prodMap.size})  [Inicio · Final · Vendido]"
        )
        if (prodMap.isEmpty()) {
            writer.drawMutedLine(if (isEn) "No products sold." else "Sin productos vendidos.")
        } else {
            val weights = floatArrayOf(0.36f, 0.14f, 0.14f, 0.14f, 0.22f)
            writer.drawTableRow(
                columns = if (isEn) {
                    listOf("Product", "Start", "End", "Sold", "Total")
                } else {
                    listOf("Producto", "Inicio", "Final", "Vendido", "Total")
                },
                weights = weights,
                alignRightFrom = 1,
                isHeader = true
            )
            prodMap.keys.sorted().forEach { name ->
                val acc = prodMap.getValue(name)
                val initial = stateMap[name]?.initialQty
                val iniStr = initial?.let { formatQtyForDisplay(it) } ?: "--"
                val finStr = initial?.let { formatQtyForDisplay(it - acc.qty) } ?: "--"
                val soldStr = formatQtyForDisplay(acc.qty)
                val totalStr = "$${formatMoney(acc.qty * acc.lastPrice)}"
                writer.drawTableRow(
                    columns = listOf(name, iniStr, finStr, soldStr, totalStr),
                    weights = weights,
                    alignRightFrom = 1
                )
            }
        }

        // 4. Ventas Realizadas
        writer.drawSectionHeader(
            if (isEn) "4. COMPLETED SALES (${detail.sales.size})"
            else "4. VENTAS REALIZADAS (${detail.sales.size})"
        )
        if (detail.sales.isEmpty()) {
            writer.drawMutedLine(if (isEn) "No sales recorded." else "Sin ventas registradas.")
        } else {
            detail.sales.forEachIndexed { idx, saleWithItems ->
                writer.drawKeyValueRow(
                    label = "#${idx + 1} [${saleWithItems.sale.timestamp}]",
                    value = "$${formatMoney(saleWithItems.sale.total)}",
                    bold = true
                )
                saleWithItems.items.forEach { item ->
                    writer.drawIndentedLine(
                        "• ${item.name}  (${formatQtyForDisplay(item.qty)} × $${formatMoney(item.price)}) = $${formatMoney(item.total)}"
                    )
                }
            }
        }
    }

    private class PdfPageWriter(
        private val document: PdfDocument,
        private val isEn: Boolean
    ) {
        private var pageNumber = 1
        private var currentPage: PdfDocument.Page = startPage(pageNumber)
        private var canvas: Canvas = currentPage.canvas
        private var y = MARGIN_TOP

        private val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A")
            textSize = 15f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        private val subtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#475569")
            textSize = 10f
            typeface = Typeface.DEFAULT
        }
        private val sectionBgPaint = Paint().apply {
            color = Color.parseColor("#E2E8F0")
            style = Paint.Style.FILL
        }
        private val sectionTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A")
            textSize = 10.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        private val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1E293B")
            textSize = 9.5f
            typeface = Typeface.DEFAULT
        }
        private val boldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A")
            textSize = 9.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        private val mutedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#64748B")
            textSize = 9f
            typeface = Typeface.DEFAULT
        }
        private val linePaint = Paint().apply {
            color = Color.parseColor("#CBD5E1")
            strokeWidth = 0.8f
        }

        private fun startPage(number: Int): PdfDocument.Page {
            val info = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, number).create()
            return document.startPage(info)
        }

        fun startNewPage() {
            finishPage()
            pageNumber += 1
            currentPage = startPage(pageNumber)
            canvas = currentPage.canvas
            y = MARGIN_TOP
        }

        fun finishPage() {
            val pageLabel = if (isEn) "Page $pageNumber" else "Página $pageNumber"
            canvas.drawText(
                pageLabel,
                PAGE_WIDTH - MARGIN_X - 45f,
                PAGE_HEIGHT - 16f,
                mutedPaint
            )
            document.finishPage(currentPage)
        }

        private fun ensureSpace(heightNeeded: Float) {
            if (y + heightNeeded > PAGE_HEIGHT - MARGIN_BOTTOM) {
                startNewPage()
            }
        }

        fun drawTitle(title: String, subtitle: String) {
            ensureSpace(44f)
            canvas.drawText(title, MARGIN_X, y + 14f, titlePaint)
            y += 20f
            canvas.drawText(subtitle, MARGIN_X, y + 10f, subtitlePaint)
            y += 18f
            canvas.drawLine(MARGIN_X, y, PAGE_WIDTH - MARGIN_X, y, linePaint)
            y += 10f
        }

        fun drawSectionHeader(title: String) {
            ensureSpace(26f)
            y += 6f
            canvas.drawRect(MARGIN_X, y, PAGE_WIDTH - MARGIN_X, y + 18f, sectionBgPaint)
            canvas.drawText(title, MARGIN_X + 6f, y + 12.5f, sectionTextPaint)
            y += 24f
        }

        fun drawKeyValueRow(label: String, value: String, bold: Boolean = false) {
            ensureSpace(15f)
            val paint = if (bold) boldPaint else bodyPaint
            val clippedLabel = clipText(label, paint, CONTENT_WIDTH * 0.68f)
            canvas.drawText(clippedLabel, MARGIN_X + 4f, y + 10f, paint)
            val valWidth = paint.measureText(value)
            canvas.drawText(value, PAGE_WIDTH - MARGIN_X - 4f - valWidth, y + 10f, paint)
            y += 14f
        }

        fun drawTableRow(
            columns: List<String>,
            weights: FloatArray,
            alignRightFrom: Int,
            isHeader: Boolean = false
        ) {
            ensureSpace(15f)
            val paint = if (isHeader) boldPaint else bodyPaint
            var x = MARGIN_X + 4f
            val usable = CONTENT_WIDTH - 8f
            columns.forEachIndexed { idx, raw ->
                val colW = usable * weights[idx]
                val text = clipText(raw, paint, colW - 6f)
                if (idx >= alignRightFrom) {
                    val tw = paint.measureText(text)
                    canvas.drawText(text, x + colW - tw - 2f, y + 10f, paint)
                } else {
                    canvas.drawText(text, x, y + 10f, paint)
                }
                x += colW
            }
            y += if (isHeader) 15f else 13.5f
            if (isHeader) {
                canvas.drawLine(MARGIN_X, y - 2f, PAGE_WIDTH - MARGIN_X, y - 2f, linePaint)
            }
        }

        fun drawIndentedLine(text: String) {
            ensureSpace(13f)
            val clipped = clipText(text, mutedPaint, CONTENT_WIDTH - 16f)
            canvas.drawText(clipped, MARGIN_X + 12f, y + 9.5f, mutedPaint)
            y += 13f
        }

        fun drawMutedLine(text: String) {
            ensureSpace(14f)
            canvas.drawText(text, MARGIN_X + 4f, y + 10f, mutedPaint)
            y += 14f
        }

        fun drawDivider() {
            ensureSpace(8f)
            y += 2f
            canvas.drawLine(MARGIN_X, y, PAGE_WIDTH - MARGIN_X, y, linePaint)
            y += 6f
        }

        fun drawHighlightStatus(text: String, status: ReconciliationStatus) {
            ensureSpace(22f)
            val color = when (status) {
                ReconciliationStatus.BALANCED -> Color.parseColor("#15803D")
                ReconciliationStatus.SURPLUS -> Color.parseColor("#1D4ED8")
                ReconciliationStatus.DEFICIT -> Color.parseColor("#DC2626")
            }
            val statusPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.color = color
                textSize = 11f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            y += 2f
            canvas.drawText(text, MARGIN_X + 4f, y + 12f, statusPaint)
            y += 20f
        }

        private fun clipText(text: String, paint: Paint, maxWidth: Float): String {
            if (paint.measureText(text) <= maxWidth) return text
            var end = text.length
            while (end > 3 && paint.measureText(text.substring(0, end) + "…") > maxWidth) {
                end--
            }
            return if (end <= 3) text.take(3) else text.substring(0, end) + "…"
        }
    }
}
