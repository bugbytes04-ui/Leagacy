package com.example.secureapp.utils

import java.util.Locale
import kotlin.math.abs

/**
 * Indian currency formatting: ₹ symbol + lakh/crore digit grouping.
 * Example: 1234567.5 → ₹12,34,567.50
 */
object Money {

    private const val RUPEE = "\u20B9" // ₹

    fun format(amount: Double): String {
        // Guard: String.format("%.2f", NaN/Infinity) produces unparseable text
        // and the split below would throw. Treat them as zero-value output.
        val safe = if (amount.isNaN() || amount.isInfinite()) 0.0 else amount
        val sign = if (safe < 0) "-" else ""
        val fixed = String.format(Locale.US, "%.2f", abs(safe))
        val parts = fixed.split(".")
        return "$sign$RUPEE${groupIndian(parts[0])}.${parts[1]}"
    }

    /** Groups digits the Indian way: last 3, then pairs (1,00,00,000). */
    private fun groupIndian(digits: String): String {
        if (digits.length <= 3) return digits
        val last3 = digits.takeLast(3)
        val rest = digits.dropLast(3)
        val groups = ArrayDeque<String>()
        var i = rest.length
        while (i > 0) {
            val start = maxOf(0, i - 2)
            groups.addFirst(rest.substring(start, i))
            i = start
        }
        return groups.joinToString(",") + "," + last3
    }
}
