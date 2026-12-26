package com.example.secureapp.presentation.viewmodel

import com.example.secureapp.presentation.Discount
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.secureapp.data.entity.Purchase
import com.example.secureapp.data.repository.InvoiceRepository
import com.example.secureapp.data.repository.PurchaseRepository
import com.example.secureapp.data.repository.SaleRepository
import com.example.secureapp.domain.model.StockItem
import com.example.secureapp.domain.model.inventoryLedger
import com.example.secureapp.domain.usecase.AddPurchaseUseCase
import com.example.secureapp.utils.Money
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class PurchaseViewModel(
    private val addPurchase: AddPurchaseUseCase,
    private val repository: PurchaseRepository,
    saleRepository: SaleRepository,
    invoiceRepository: InvoiceRepository
) : ViewModel() {

    val purchases: StateFlow<List<Purchase>> = repository.purchases.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList()
    )

    /** Live stock ledger for the inventory search (restock the same SKU). */
    val stock: StateFlow<List<StockItem>> =
        combine(
            saleRepository.sales,
            repository.purchases,
            invoiceRepository.invoices
        ) { s, p, i -> inventoryLedger(s, p, i).stock }
            .stateIn(scope = viewModelScope, started = SharingStarted.Eagerly, initialValue = emptyList())

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message

    fun add(
        itemName: String,
        brand: String,
        size: String,
        rateText: String,
        qtyText: String,
        discountRate: Discount,
        paymentMethod: String,
        onAdded: () -> Unit
    ) {
        val rate = rateText.toDoubleOrNull()
        val qty = qtyText.trim().toIntOrNull()

        if (itemName.isBlank() || size.isBlank()) {
            _message.value = "Enter item name and size (select from inventory or type new)"
            return
        }
        if (rate == null || !rate.isFinite() || rate <= 0.0) {
            _message.value = "Enter a valid purchase rate"
            return
        }
        if (qty == null || qty <= 0) {
            _message.value = "Quantity must be at least 1"
            return
        }
        val discount = discountRate.amount(rate * qty)
        if (!discount.isFinite() || discount < 0.0) {
            _message.value = "Discount cannot be negative"
            return
        }

        viewModelScope.launch {
            addPurchase(itemName.trim(), size.trim(), rate, qty, discount, brand.trim(), paymentMethod)
            _message.value = "Purchase recorded (${Money.format(rate * qty - discount)})"
            onAdded()
        }
    }

    /** Removes a recorded purchase; the stock ledger recalculates automatically. */
    fun delete(purchase: Purchase) {
        viewModelScope.launch {
            repository.delete(purchase.id)
            _message.value = "Purchase deleted"
        }
    }

    fun clearMessage() {
        _message.value = null
    }
}
