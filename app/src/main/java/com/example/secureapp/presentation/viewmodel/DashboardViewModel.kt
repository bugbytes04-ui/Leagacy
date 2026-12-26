package com.example.secureapp.presentation.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.secureapp.data.repository.ExpenseRepository
import com.example.secureapp.data.repository.InvoiceRepository
import com.example.secureapp.data.repository.PurchaseRepository
import com.example.secureapp.data.repository.SaleRepository
import com.example.secureapp.domain.model.DashboardUiState
import com.example.secureapp.domain.model.DayTotal
import com.example.secureapp.domain.model.inventoryLedger
import com.example.secureapp.domain.model.duePaise
import com.example.secureapp.utils.DateUtils
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

class DashboardViewModel(
    sales: SaleRepository,
    purchases: PurchaseRepository,
    expenses: ExpenseRepository,
    invoices: InvoiceRepository
) : ViewModel() {

    val ui: StateFlow<DashboardUiState> =
        combine(sales.sales, purchases.purchases, expenses.expenses, invoices.invoices) { s, p, e, i ->
            val today = DateUtils.today()
            val yesterday = DateUtils.yesterday()

            val ledger = inventoryLedger(s, p, i)
            val todaySales = ledger.day(today).billed
            val yesterdaySales = ledger.day(yesterday).billed
            val todayOrders = i.count { it.date == today }
            val yesterdayOrders = i.count { it.date == yesterday }
            val todayExpenses = e.filter { it.date == today }.sumOf { it.amount }
            val yesterdayExpenses = e.filter { it.date == yesterday }.sumOf { it.amount }
            val todayProfit = ledger.day(today).profit(todayExpenses)
            val yesterdayProfit = ledger.day(yesterday).profit(yesterdayExpenses)

            val unpaid = i.filter { !it.paid }

            val stock = ledger.stock

            val week = (6 downTo 0).map { d ->
                val iso = DateUtils.isoDaysAgo(d)
                DayTotal(iso, ledger.day(iso).billed)
            }

            DashboardUiState(
                todaySales = todaySales,
                salesTrendPct = pctChange(todaySales, yesterdaySales),
                todayOrders = todayOrders,
                ordersTrendPct = pctChange(todayOrders.toDouble(), yesterdayOrders.toDouble()),
                stockValue = stock.sumOf { it.value },
                todayProfit = todayProfit,
                profitTrendPct = if (todayProfit != null && yesterdayProfit != null) pctChange(todayProfit, yesterdayProfit) else null,
                unpaidCount = unpaid.size,
                unpaidTotal = unpaid.sumOf { it.duePaise } / 100.0,
                lowStockCount = stock.count { it.inStock <= com.example.secureapp.domain.model.StockItem.LOW_STOCK_THRESHOLD },
                week = week
            )
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = DashboardUiState()
        )

    private fun pctChange(today: Double, yesterday: Double): Double? =
        if (yesterday > 0.0) (today - yesterday) / yesterday * 100.0 else null
}
