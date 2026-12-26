package com.example.secureapp.presentation.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.secureapp.data.repository.InvoiceRepository
import com.example.secureapp.data.repository.PurchaseRepository
import com.example.secureapp.data.repository.SaleRepository
import com.example.secureapp.domain.model.StockItem
import com.example.secureapp.domain.model.inventoryLedger
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

class StockViewModel(
    sales: SaleRepository,
    purchases: PurchaseRepository,
    invoices: InvoiceRepository
) : ViewModel() {

    /** Full ledger (drives the summary stats) — sales, purchases AND billing. */
    val allItems: StateFlow<List<StockItem>> =
        combine(sales.sales, purchases.purchases, invoices.invoices) { s, p, i ->
            inventoryLedger(s, p, i).stock
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList()
        )

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query

    /** Ledger filtered by the search box. */
    val items: StateFlow<List<StockItem>> =
        combine(allItems, _query) { list, q ->
            if (q.isBlank()) list
            else list.filter {
                it.itemName.contains(q, true) ||
                    it.brand.contains(q, true) ||
                    it.size.contains(q, true)
            }
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList()
        )

    fun onQueryChange(value: String) {
        _query.value = value
    }
}
