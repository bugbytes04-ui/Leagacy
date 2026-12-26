package com.example.secureapp.domain.model

import com.example.secureapp.data.entity.Invoice
import com.example.secureapp.data.entity.Purchase
import com.example.secureapp.data.entity.Sale
import com.example.secureapp.utils.EncryptionUtil

/** One stock line (item + brand + size) with running balances. */
data class StockItem(
    val itemName: String,
    val brand: String,
    val size: String,
    val bought: Int,
    val sold: Int,
    val inStock: Int,
    /** Weighted-average cost per unit from purchase history. */
    val avgCost: Double,
    /** inStock × avgCost (never negative). */
    val value: Double
) {
    val status: Status
        get() = when {
            inStock < 0 -> Status.NEGATIVE
            inStock == 0 -> Status.OUT
            inStock <= LOW_STOCK_THRESHOLD -> Status.LOW
            else -> Status.OK
        }

    enum class Status { OK, LOW, OUT, NEGATIVE }

    companion object {
        const val LOW_STOCK_THRESHOLD = 3
    }
}

/** Canonical stock key (case-insensitive): item | brand | size. */
fun stockKey(itemName: String, brand: String, size: String): String =
    "${itemName.trim().lowercase()}|${brand.trim().lowercase()}|${size.trim().lowercase()}"

/** Picker/display label: "Item · Brand · Size" (brand omitted when blank). */
fun stockLabel(itemName: String, brand: String, size: String): String =
    if (brand.isBlank()) "${itemName.trim()} · ${size.trim()}"
    else "${itemName.trim()} · ${brand.trim()} · ${size.trim()}"

/** Parses a picker label back to (item, brand, size). */
fun parseStockLabel(label: String): Triple<String, String, String> {
    val parts = label.split(" · ").map { it.trim() }.filter { it.isNotEmpty() }
    return when (parts.size) {
        3 -> Triple(parts[0], parts[1], parts[2])
        2 -> Triple(parts[0], "", parts[1])
        else -> Triple(label.trim(), "", "")
    }
}

/** Dates have no time of day, so purchases enter inventory before that day's sales. */
data class TradingDay(
    var billed: Double = 0.0,
    var gst: Double = 0.0,
    var cost: Double = 0.0,
    var missingCost: Boolean = false
) {
    fun profit(expenses: Double): Double? =
        if (missingCost) null else billed - gst - cost - expenses
}

data class InventoryLedger(val stock: List<StockItem>, val days: Map<String, TradingDay>) {
    fun day(date: String) = days[date] ?: TradingDay()

    fun period(start: String, end: String): TradingDay {
        val result = TradingDay()
        for ((date, day) in days) if (date in start..end) {
            result.billed += day.billed
            result.gst += day.gst
            result.cost += day.cost
            result.missingCost = result.missingCost || day.missingCost
        }
        return result
    }
}

private class Balance(val name: String, val brand: String, val size: String) {
    var bought = 0
    var sold = 0
    val units get() = bought - sold
    var average = 0.0

    fun receive(purchase: Purchase) {
        if (purchase.quantity <= 0) return
        val remaining = units.coerceAtLeast(0)
        average = (remaining * average + purchase.totalAmount) / (remaining + purchase.quantity)
        bought += purchase.quantity
    }

    fun issue(quantity: Int, day: TradingDay) {
        if (quantity > units || average <= 0.0) day.missingCost = true
        day.cost += quantity.coerceAtMost(units.coerceAtLeast(0)) * average
        sold += quantity
    }

    fun item() = StockItem(name, brand, size, bought, sold, units, average, units.coerceAtLeast(0) * average)
}

fun inventoryLedger(
    sales: List<Sale>,
    purchases: List<Purchase>,
    invoices: List<Invoice>,
    decode: (Invoice) -> List<InvoiceLine> = { LineCodec.decode(EncryptionUtil.decrypt(it.linesEncrypted)) }
): InventoryLedger {
    val receipts = purchases.groupBy { it.date }
    val legacy = sales.groupBy { it.date }
    val billing = invoices.groupBy { it.date }
    val days = mutableMapOf<String, TradingDay>()
    val balances = mutableMapOf<String, Balance>()
    val byName = mutableMapOf<String, MutableList<Balance>>()
    fun balance(name: String, brand: String, size: String) =
        balances.getOrPut(stockKey(name, brand, size)) {
            Balance(name.trim(), brand.trim(), size.trim()).also {
                byName.getOrPut(it.name.lowercase()) { mutableListOf() }.add(it)
            }
        }

    for (date in (receipts.keys + legacy.keys + billing.keys).sorted()) {
        val day = TradingDay()
        days[date] = day
        for (p in receipts[date].orEmpty()) balance(p.itemName, p.brand, p.size).receive(p)
        for (sale in legacy[date].orEmpty()) {
            day.billed += sale.totalAmount
            balance(sale.itemName, sale.brand, sale.size).issue(sale.quantity, day)
        }
        for (invoice in billing[date].orEmpty()) {
            day.billed += invoice.totalAmount
            day.gst += (invoice.totalAmount - invoice.roundOff) * invoice.taxPercent / (100 + invoice.taxPercent)
            val lines = try { decode(invoice) } catch (_: Exception) { emptyList() }
            if (lines.isEmpty()) day.missingCost = true
            for (line in lines) {
                val (name, brand, size) = parseStockLabel(line.product)
                // A historical plain name is safe to match only when there is one variant.
                val sku = if (size.isBlank()) byName[name.lowercase()]?.singleOrNull()
                    else balances[stockKey(name, brand, size)] ?: balance(name, brand, size)
                if (sku == null) day.missingCost = true else sku.issue(line.quantity, day)
            }
        }
    }
    val items = balances.values.map { it.item() }
        .sortedWith(compareBy({ it.inStock }, { it.itemName.lowercase() }))
    return InventoryLedger(items, days)
}
