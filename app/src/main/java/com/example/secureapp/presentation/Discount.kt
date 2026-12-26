package com.example.secureapp.presentation

import java.math.BigDecimal
import java.math.RoundingMode

enum class Discount(val percent: Int) {
    NONE(0), FIVE(5), TEN(10), FIFTEEN(15), TWENTY(20);

    fun amount(base: Double): Double {
        if (!base.isFinite()) return Double.NaN
        return BigDecimal.valueOf(base).multiply(BigDecimal.valueOf(percent.toLong()))
            .movePointLeft(2).setScale(2, RoundingMode.HALF_UP).toDouble()
    }
}
