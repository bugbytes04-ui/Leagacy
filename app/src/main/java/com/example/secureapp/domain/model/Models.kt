package com.example.secureapp.domain.model

/** A single line on an invoice (plain domain object, never persisted directly). */
data class InvoiceLine(
    val product: String,
    val quantity: Int,
    val unitPrice: Double,
    val discount: Double,
    val total: Double
)

/** Aggregated KPI numbers shown on the dashboard. */
data class DashboardSummary(
    val totalSales: Double = 0.0,
    val totalPurchases: Double = 0.0,
    val totalExpenses: Double = 0.0,
    val invoiceCount: Int = 0,
    val invoiceTotal: Double = 0.0
)

/** One day's sales total for the dashboard chart. */
data class DayTotal(val iso: String, val total: Double)

/** Everything the modern dashboard renders (computed in DashboardViewModel). */
data class DashboardUiState(
    val todaySales: Double = 0.0,
    /** % change vs yesterday; null when yesterday had no sales. */
    val salesTrendPct: Double? = null,
    val todayOrders: Int = 0,
    val ordersTrendPct: Double? = null,
    val stockValue: Double = 0.0,
    val todayProfit: Double? = 0.0,
    val profitTrendPct: Double? = null,
    val unpaidCount: Int = 0,
    val unpaidTotal: Double = 0.0,
    val lowStockCount: Int = 0,
    val week: List<DayTotal> = emptyList()
)

/** Result of a date-ranged report query. */
data class ReportSummary(
    val salesTotal: Double = 0.0,
    val expenseTotal: Double = 0.0,
    val invoiceTotal: Double = 0.0,
    val purchaseTotal: Double = 0.0,
    /** GST collected on invoices in range (tax portion of invoice totals). */
    val gstTotal: Double = 0.0,
    /** Sum of round-off adjustments on invoices in range. */
    val roundOffTotal: Double = 0.0,
    val costOfGoodsSold: Double? = null,
    val netProfit: Double? = null,
    val closingStock: Double = 0.0,
    val saleCount: Int = 0,
    val expenseCount: Int = 0,
    val invoiceCount: Int = 0,
    val purchaseCount: Int = 0
)

/**
 * Serialises invoice line items to a compact string before encryption.
 * Uses unit-separator (\u001F) and newline so product names stay safe.
 */
object LineCodec {

    // Optional one-line JSON header inside the encrypted payload. Older invoices
    // contain only item rows. The header never has unit-separated item fields.
    private const val STORE = "\u001eSTORE:"

    fun storeJson(payload: String): String? =
        if (payload.startsWith(STORE)) payload.substringBefore('\n').removePrefix(STORE) else null

    fun encode(lines: List<InvoiceLine>, storeJson: String? = null): String {
        val header = if (storeJson == null) "" else "$STORE$storeJson\n"
        return header + encodeRows(lines)
    }

    private fun encodeRows(lines: List<InvoiceLine>): String =
        lines.joinToString("\n") { line ->
            listOf(
                line.product,
                line.quantity.toString(),
                line.unitPrice.toString(),
                line.discount.toString(),
                line.total.toString()
            ).joinToString("\u001F")
        }

    fun decode(payload: String): List<InvoiceLine> {
        if (payload.isBlank()) return emptyList()
        return payload.split("\n").mapNotNull { row ->
            if (row.startsWith(STORE)) return@mapNotNull null
            val parts = row.split("\u001F")
            if (parts.size != 5) return@mapNotNull null
            InvoiceLine(
                product = parts[0],
                quantity = parts[1].toIntOrNull() ?: return@mapNotNull null,
                unitPrice = parts[2].toDoubleOrNull() ?: return@mapNotNull null,
                discount = parts[3].toDoubleOrNull() ?: return@mapNotNull null,
                total = parts[4].toDoubleOrNull() ?: return@mapNotNull null
            )
        }
    }
}
