package com.example.secureapp.presentation.viewmodel

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.secureapp.data.entity.Expense
import com.example.secureapp.data.entity.Invoice
import com.example.secureapp.data.entity.Purchase
import com.example.secureapp.data.entity.Sale
import com.example.secureapp.data.repository.ExpenseRepository
import com.example.secureapp.data.repository.InvoiceRepository
import com.example.secureapp.data.repository.PurchaseRepository
import com.example.secureapp.data.repository.SaleRepository
import com.example.secureapp.domain.model.InvoiceLine
import com.example.secureapp.domain.model.status
import com.example.secureapp.domain.model.LineCodec
import com.example.secureapp.domain.model.ReportSummary
import com.example.secureapp.domain.usecase.GetReportUseCase
import com.example.secureapp.utils.DateUtils
import com.example.secureapp.utils.EncryptionUtil
import com.example.secureapp.utils.InvoiceHtml
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class ReportViewModel(
    private val getReport: GetReportUseCase,
    private val sales: SaleRepository,
    private val purchases: PurchaseRepository,
    private val expenses: ExpenseRepository,
    private val invoices: InvoiceRepository,
    private val appContext: Context? = null
) : ViewModel() {

    private val _startDate = MutableStateFlow("")
    val startDate: StateFlow<String> = _startDate

    private val _endDate = MutableStateFlow("")
    val endDate: StateFlow<String> = _endDate

    private val _report = MutableStateFlow<ReportSummary?>(null)
    val report: StateFlow<ReportSummary?> = _report

    private val _loading = MutableStateFlow(false)
    val loading: StateFlow<Boolean> = _loading

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message

    fun onStartDateChange(value: String) {
        _report.value = null
        _startDate.value = value
    }

    fun onEndDateChange(value: String) {
        _report.value = null
        _endDate.value = value
    }

    private fun resolveRange(): Pair<String, String>? {
        val start = _startDate.value.trim()
        val end = _endDate.value.trim()

        val startIso: String
        val endIso: String

        if (start.isNotBlank()) {
            val iso = DateUtils.toIso(start)
            if (iso == null) {
                _message.value = "Start date must be dd-MM-yyyy"
                return null
            }
            startIso = iso
        } else {
            startIso = ""
        }

        if (end.isNotBlank()) {
            val iso = DateUtils.toIso(end)
            if (iso == null) {
                _message.value = "End date must be dd-MM-yyyy"
                return null
            }
            endIso = iso
        } else {
            endIso = ""
        }

        if (startIso.isNotBlank() && endIso.isNotBlank() && startIso > endIso) {
            _message.value = "Start date must be before end date"
            return null
        }
        return startIso to endIso
    }

    fun generate() {
        val range = resolveRange() ?: return

        _message.value = null
        _loading.value = true
        viewModelScope.launch {
            _report.value = getReport(range.first, range.second)
            _loading.value = false
        }
    }

    /** Writes sales, purchases, expenses and invoices in range to a CSV file. */
    fun exportCsv(uri: Uri) {
        val context = appContext
        if (context == null) {
            _message.value = "Export unavailable"
            return
        }
        val range = resolveRange() ?: return
        val (startIso, endIso) = range
        val lo = startIso.ifBlank { "0000-01-01" }
        val hi = endIso.ifBlank { "9999-12-31" }

        _message.value = null
        viewModelScope.launch {
            try {
                val saleRows = sales.sales.first().filter { it.date in lo..hi }
                val purchaseRows = purchases.purchases.first().filter { it.date in lo..hi }
                val expenseRows = expenses.expenses.first().filter { it.date in lo..hi }
                val invoiceRows = invoices.invoices.first().filter { it.date in lo..hi }

                val csv = buildCsv(saleRows, purchaseRows, expenseRows, invoiceRows)

                val stream = context.contentResolver.openOutputStream(uri)
                if (stream == null) {
                    _message.value = "CSV export failed: cannot open file"
                } else {
                    stream.use { it.write(csv.toByteArray(Charsets.UTF_8)) }
                    _message.value = "CSV saved (${saleRows.size + purchaseRows.size + expenseRows.size + invoiceRows.size} rows)"
                }
            } catch (e: Exception) {
                _message.value = "CSV export failed: ${e.message ?: "unknown error"}"
            }
        }
    }

    private fun buildCsv(
        saleRows: List<Sale>,
        purchaseRows: List<Purchase>,
        expenseRows: List<Expense>,
        invoiceRows: List<Invoice>
    ): String {
        val sb = StringBuilder()
        sb.appendLine("Type,Date,Reference,Details,Qty,Rate,Discount,GST %,Amount,Status")
        saleRows.forEach { s ->
            sb.appendLine(
                listOf(
                    "Sale", s.date, "",
                    listOf(s.itemName, s.brand, s.size).filter { it.isNotBlank() }.joinToString(" | "),
                    s.quantity.toString(), s.saleRate.toString(), s.discount.toString(),
                    "", s.totalAmount.toString(), ""
                ).joinToString(",") { csvCell(it) }
            )
        }
        purchaseRows.forEach { p ->
            sb.appendLine(
                listOf(
                    "Purchase", p.date, "",
                    listOf(p.itemName, p.brand, p.size).filter { it.isNotBlank() }.joinToString(" | "),
                    p.quantity.toString(), p.purchaseRate.toString(), p.discount.toString(),
                    "", p.totalAmount.toString(), ""
                ).joinToString(",") { csvCell(it) }
            )
        }
        expenseRows.forEach { e ->
            sb.appendLine(
                listOf(
                    "Expense", e.date, "", "${e.title} [${e.category}]",
                    "", "", "", "", e.amount.toString(), ""
                ).joinToString(",") { csvCell(it) }
            )
        }
        invoiceRows.forEach { inv ->
            val lines = try {
                LineCodec.decode(EncryptionUtil.decrypt(inv.linesEncrypted))
            } catch (ex: Exception) {
                emptyList<InvoiceLine>()
            }
            val details = if (lines.isEmpty()) inv.customerName
            else inv.customerName + " :: " + lines.joinToString(" ; ") {
                "${it.product} x${it.quantity}"
            }
            sb.appendLine(
                listOf(
                    "Invoice", inv.date, InvoiceHtml.invoiceNumber(inv), details,
                    lines.sumOf { it.quantity }.toString(), "",
                    inv.discount.toString(), inv.taxPercent.toString(),
                    inv.totalAmount.toString(),
                    inv.status
                ).joinToString(",") { csvCell(it) }
            )
        }
        return sb.toString()
    }

    /** RFC-4180-style escaping: quote cells that contain , " or newline. */
    private fun csvCell(value: String): String {
        val v = value.replace("\r", " ").replace("\n", " ")
        return if (v.contains(',') || v.contains('"')) {
            "\"" + v.replace("\"", "\"\"") + "\""
        } else {
            v
        }
    }
}
