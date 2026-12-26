package com.example.secureapp.domain.usecase

import com.example.secureapp.data.repository.ExpenseRepository
import com.example.secureapp.data.repository.InvoiceRepository
import com.example.secureapp.data.repository.PurchaseRepository
import com.example.secureapp.data.repository.SaleRepository
import com.example.secureapp.domain.model.ReportSummary
import kotlinx.coroutines.flow.first
import com.example.secureapp.domain.model.inventoryLedger

/**
 * Builds a report for the inclusive date range [start]..[end]
 * (ISO "yyyy-MM-dd" strings; blank start/end means "no lower/upper bound").
 */
class GetReportUseCase(
    private val sales: SaleRepository,
    private val expenses: ExpenseRepository,
    private val invoices: InvoiceRepository,
    private val purchases: PurchaseRepository
) {

    /** Inclusive ISO lower/upper bounds for the given raw start/end values. */
    fun bounds(start: String, end: String): Pair<String, String> =
        start.ifBlank { "0000-01-01" } to end.ifBlank { "9999-12-31" }

    suspend fun salesInRange(start: String, end: String) =
        bounds(start, end).let { (lo, hi) ->
            sales.sales.first().filter { it.date in lo..hi }
        }

    suspend fun purchasesInRange(start: String, end: String) =
        bounds(start, end).let { (lo, hi) ->
            purchases.purchases.first().filter { it.date in lo..hi }
        }

    suspend fun expensesInRange(start: String, end: String) =
        bounds(start, end).let { (lo, hi) ->
            expenses.expenses.first().filter { it.date in lo..hi }
        }

    suspend fun invoicesInRange(start: String, end: String) =
        bounds(start, end).let { (lo, hi) ->
            invoices.invoices.first().filter { it.date in lo..hi }
        }

    suspend operator fun invoke(start: String, end: String): ReportSummary {
        val (lo, hi) = bounds(start, end)
        // Bring forward opening inventory without counting earlier revenue in this period.
        val allSales = salesInRange("", hi)
        val allPurchases = purchasesInRange("", hi)
        val allInvoices = invoicesInRange("", hi)
        val ledger = inventoryLedger(allSales, allPurchases, allInvoices)
        val period = ledger.period(lo, hi)
        val saleRows = allSales.filter { it.date >= lo }
        val expenseRows = expensesInRange(start, end)
        val invoiceRows = allInvoices.filter { it.date >= lo }
        val purchaseRows = allPurchases.filter { it.date >= lo }
        val expensesTotal = expenseRows.sumOf { it.amount }
        val roundOffTotal = invoiceRows.sumOf { it.roundOff }

        return ReportSummary(
            salesTotal = saleRows.sumOf { it.totalAmount },
            expenseTotal = expensesTotal,
            invoiceTotal = invoiceRows.sumOf { it.totalAmount },
            purchaseTotal = purchaseRows.sumOf { it.totalAmount },
            gstTotal = period.gst,
            costOfGoodsSold = period.cost.takeUnless { period.missingCost },
            netProfit = period.profit(expensesTotal),
            closingStock = ledger.stock.sumOf { it.value },
            roundOffTotal = roundOffTotal,
            saleCount = saleRows.size,
            expenseCount = expenseRows.size,
            invoiceCount = invoiceRows.size,
            purchaseCount = purchaseRows.size
        )
    }
}
