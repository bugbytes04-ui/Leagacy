package com.example.secureapp.domain.model

import com.example.secureapp.data.entity.Expense
import com.example.secureapp.data.entity.Invoice
import com.example.secureapp.data.entity.Purchase
import java.math.BigDecimal
import java.math.RoundingMode

fun Double.paise(): Long = BigDecimal.valueOf(this).movePointRight(2)
    .setScale(0, RoundingMode.HALF_UP).longValueExact()

fun parsePayment(input: String): Long? {
    val value = input.trim()
    if (!value.matches(Regex("[0-9]{1,12}([.][0-9]{1,2})?"))) return null
    return BigDecimal(value).movePointRight(2).longValueExact().takeIf { it > 0 }
}

data class Receipt(val date: String, val method: String, val amount: Long) {
    fun encode() = "$date|$method|$amount"
}

val paymentModes = listOf("Cash", "UPI", "Card")

// Before version 5 we only had a paid flag. Keep the original method when known.
fun Invoice.receipts(): List<Receipt> {
    if (receiptLog.isEmpty()) return if (paid && totalAmount > 0) listOf(
        Receipt(date, paymentMethod.takeIf { it in paymentModes } ?: "Unknown", totalAmount.paise())
    ) else emptyList()
    return receiptLog.split(';').map { row ->
        val (day, mode, amount) = row.split('|')
        Receipt(day, mode, amount.toLong())
    }
}

val Invoice.receivedPaise get() = receipts().sumOf { it.amount }
val Invoice.duePaise get() = totalAmount.paise() - receivedPaise
val Invoice.status get() = when {
    paid -> "PAID"
    receivedPaise > 0 -> "PARTIAL"
    else -> "UNPAID"
}
val Invoice.customerKey get() = if (customerPhone.isNotBlank()) "tel:${customerPhone.trim()}"
    else "name:${customerName.trim().lowercase()}"

fun Invoice.paymentSummary(): String = receipts().groupBy { it.method }
    .filterValues { rows -> rows.sumOf { it.amount } > 0 }
    .keys.joinToString(" + ").ifBlank { if (paid) paymentMethod else "Credit" }

fun Invoice.withPayment(day: String, mode: String, amount: Long): Invoice {
    require(mode in paymentModes && amount > 0 && amount <= duePaise)
    val entries = receipts() + Receipt(day, mode, amount)
    return copy(receiptLog = entries.joinToString(";") { it.encode() }, paid = amount == duePaise)
}

// Never erase a receipt when correcting a mistake. Post the opposite entry today.
fun Invoice.reversePayments(day: String): Invoice {
    require(receivedPaise > 0)
    val entries = receipts()
    val reversals = entries.groupBy { it.method }.mapNotNull { (mode, rows) ->
        val net = rows.sumOf { it.amount }
        if (net > 0) Receipt(day, mode, -net) else null
    }
    return copy(receiptLog = (entries + reversals).joinToString(";") { it.encode() }, paid = false)
}

data class LedgerEntry(val date: String, val description: String, val amount: Long, val reference: String)

fun accountEntries(
    mode: String, bills: List<Invoice>, purchases: List<Purchase>, expenses: List<Expense>
): List<LedgerEntry> = buildList {
    for (bill in bills) for (entry in bill.receipts()) {
        if (entry.method == mode) add(LedgerEntry(entry.date, bill.customerName, entry.amount,
            "Bill #${bill.id}" + (if (entry.amount < 0) " correction" else "") +
                (if (bill.receiptLog.isEmpty()) " (invoice date)" else "")))
    }
    for (p in purchases) if (p.paymentMethod == mode)
        add(LedgerEntry(p.date, p.itemName, -p.totalAmount.paise(), "Purchase #${p.id}"))
    for (e in expenses) if (e.paymentMethod == mode)
        add(LedgerEntry(e.date, e.title, -e.amount.paise(), "Expense #${e.id}"))
}.sortedByDescending { it.date }
