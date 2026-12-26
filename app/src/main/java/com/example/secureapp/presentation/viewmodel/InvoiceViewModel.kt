package com.example.secureapp.presentation.viewmodel

import com.example.secureapp.presentation.Discount
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.secureapp.domain.model.StoreDetails
import com.example.secureapp.domain.model.withPayment
import com.example.secureapp.domain.model.reversePayments
import com.example.secureapp.utils.DateUtils
import com.example.secureapp.data.repository.ExpenseRepository
import com.example.secureapp.data.entity.Invoice
import com.example.secureapp.data.repository.InvoiceRepository
import com.example.secureapp.data.repository.PurchaseRepository
import com.example.secureapp.data.repository.SaleRepository
import com.example.secureapp.domain.model.InvoiceLine
import com.example.secureapp.domain.model.LineCodec
import com.example.secureapp.domain.model.StockItem
import com.example.secureapp.domain.model.inventoryLedger
import com.example.secureapp.domain.model.parseStockLabel
import com.example.secureapp.domain.model.stockKey
import com.example.secureapp.domain.model.stockLabel
import com.example.secureapp.domain.usecase.AddInvoiceUseCase
import com.example.secureapp.utils.EncryptionUtil
import com.example.secureapp.utils.Money
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class InvoiceViewModel(
    private val addInvoice: AddInvoiceUseCase,
    private val repository: InvoiceRepository,
    saleRepository: SaleRepository,
    purchaseRepository: PurchaseRepository,
    expenseRepository: ExpenseRepository
) : ViewModel() {

    val purchases = purchaseRepository.purchases
    val expenses = expenseRepository.expenses
    val invoices: StateFlow<List<Invoice>> = repository.invoices.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList()
    )

    /** Live stock ledger — billing may only consume what is actually available. */
    val stock: StateFlow<List<StockItem>> =
        combine(saleRepository.sales, purchaseRepository.purchases, repository.invoices) { s, p, i ->
            inventoryLedger(s, p, i).stock
        }.stateIn(scope = viewModelScope, started = SharingStarted.Eagerly, initialValue = emptyList())

    private val _lines = MutableStateFlow<List<InvoiceLine>>(emptyList())
    val lines: StateFlow<List<InvoiceLine>> = _lines

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message

    private val _saving = MutableStateFlow(false)
    val saving: StateFlow<Boolean> = _saving

    fun discardDraft() {
        _lines.value = emptyList()
        _message.value = null
    }

    fun addLine(
        product: String,
        qtyText: String,
        priceText: String,
        discountRate: Discount,
        onAdded: () -> Unit
    ) {
        if (_saving.value) return
        val qty = qtyText.trim().toIntOrNull()
        val price = priceText.toDoubleOrNull()

        if (product.isBlank()) {
            _message.value = "Enter a product name"
            return
        }
        if (qty == null || qty <= 0) {
            _message.value = "Quantity must be at least 1"
            return
        }
        if (price == null || !price.isFinite() || price <= 0.0) {
            _message.value = "Enter a valid unit price"
            return
        }
        val discount = discountRate.amount(qty * price)
        if (!discount.isFinite() || discount < 0.0 || discount >= qty * price) {
            _message.value = "Discount must be between 0 and line total"
            return
        }

        // --- stock gate: known SKUs are checked against live inventory;
        // brand-new products are allowed (billing may precede stock-in). ---
        val (name, brand, size) = parseStockLabel(product)
        val matches = stock.value.filter {
            if (size.isBlank()) it.itemName.equals(name, ignoreCase = true)
            else stockKey(it.itemName, it.brand, it.size) == stockKey(name, brand, size)
        }
        if (matches.size > 1) {
            _message.value = "Select a brand and size from the product list."
            return
        }
        val item = matches.singleOrNull()
        val productLabel = item?.let { stockLabel(it.itemName, it.brand, it.size) } ?: product.trim()
        if (item != null) {
            val key = stockKey(item.itemName, item.brand, item.size)
            // qty available = stock − what this draft invoice already holds
            val alreadyInInvoice = _lines.value.sumOf { line ->
                val (n, b, s) = parseStockLabel(line.product)
                if (stockKey(n, b, s) == key) line.quantity else 0
            }
            val remaining = item.inStock - alreadyInInvoice
            if (remaining <= 0) {
                _message.value = "Out of stock: ${stockLabel(name, brand, size)}"
                return
            }
            if (qty > remaining) {
                _message.value = "Blocked: only $remaining in stock (requested $qty)"
                return
            }
        }

        val total = qty * price - discount
        _lines.value = _lines.value + InvoiceLine(productLabel, qty, price, discount, total)
        _message.value = null
        onAdded()
    }

    fun removeLine(index: Int) {
        if (_saving.value) return
        _lines.value = _lines.value.filterIndexed { i, _ -> i != index }
    }

    fun saveInvoice(
        customerName: String,
        customerPhone: String,
        store: StoreDetails,
        paymentMethod: String,
        discountRate: Discount,
        gstText: String,
        onSaved: () -> Unit
    ) {
        if (_saving.value) return
        if (customerName.isBlank()) {
            _message.value = "Customer name is required"
            return
        }
        if (_lines.value.isEmpty()) {
            _message.value = "Add at least one line item"
            return
        }

        // Indian mobile (optional): exactly 10 digits starting 6-9
        val phone = customerPhone.trim()
        if (phone.isNotBlank() && !Regex("""^[6-9]\d{9}$""").matches(phone)) {
            _message.value = "Mobile must be a valid 10-digit Indian number"
            return
        }

        // GSTIN (optional): 15 alphanumeric characters
        val gstin = store.gstin.trim().uppercase()
        if (gstin.isNotBlank() && !Regex("""^[0-9A-Z]{15}$""").matches(gstin)) {
            _message.value = "GSTIN must be exactly 15 characters"
            return
        }

        val subtotal = _lines.value.sumOf { it.total }
        val discount = discountRate.amount(subtotal)
        val gstPercent = gstText.trim().toDoubleOrNull() ?: 0.0

        if (!discount.isFinite() || !gstPercent.isFinite() ||
            discount < 0.0 || gstPercent < 0.0 || gstPercent > 28.0
        ) {
            _message.value = "Discount/GST values are out of range (GST max 28%)"
            return
        }

        val afterDiscount = subtotal - discount
        if (!afterDiscount.isFinite() || afterDiscount < 0.0) {
            _message.value = "Discount exceeds the subtotal"
            return
        }

        // --- final stock gate: check known SKUs against live inventory.
        // Unknown SKUs are new products and are allowed through. ---
        val grouped = _lines.value.groupBy { line ->
            val (n, b, s) = parseStockLabel(line.product)
            stockKey(n, b, s)
        }
        for ((key, group) in grouped) {
            val item = stock.value.find { stockKey(it.itemName, it.brand, it.size) == key }
            if (item == null) continue // new product — no stock row yet
            val wanted = group.sumOf { it.quantity }
            if (wanted > item.inStock) {
                _message.value =
                    "Blocked: ${stockLabel(item.itemName, item.brand, item.size)} has only ${item.inStock} in stock (need $wanted)"
                return
            }
        }

        val gstAmount = afterDiscount * gstPercent / 100.0
        val rawTotal = afterDiscount + gstAmount
        // Round the grand total to the nearest rupee (standard retail practice)
        // and keep the difference so the printed invoice reconciles exactly.
        val total = kotlin.math.round(rawTotal)
        val roundOff = total - rawTotal

        val draft = _lines.value
        _saving.value = true
        viewModelScope.launch {
            try {
                addInvoice(
                    customerName = customerName.trim(),
                    customerPhone = phone,
                    discount = discount,
                    taxPercent = gstPercent,
                    totalAmount = total,
                    lines = draft,
                    store = store.copy(gstin = gstin),
                    paymentMethod = paymentMethod,
                    roundOff = roundOff
                )
                _lines.value = emptyList()
                _message.value = "Invoice saved (${Money.format(total)})"
                onSaved()
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                _message.value = "Could not save the invoice. Please try again."
            } finally {
                _saving.value = false
            }
        }
    }

    fun recordPayment(invoice: Invoice, method: String, amount: Long, reverse: Boolean) {
        if (_saving.value) return
        _saving.value = true
        viewModelScope.launch {
            try {
                val date = DateUtils.today()
                val updated = if (reverse) invoice.reversePayments(date)
                    else invoice.withPayment(date, method, amount)
                _message.value = when {
                    !repository.recordPayment(invoice, updated) -> "Invoice changed. Check the balance and try again."
                    reverse -> "Payment reversed"
                    else -> "Received ${Money.format(amount / 100.0)} by $method"
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                _message.value = "Payment could not be recorded. Check the balance."
            } finally {
                _saving.value = false
            }
        }
    }

    /** Permanently removes an invoice (stock ledger recalculates automatically). */
    fun deleteInvoice(invoice: Invoice) {
        viewModelScope.launch {
            repository.delete(invoice.id)
            _message.value = "Invoice deleted"
        }
    }

    /** Decrypts + decodes the line items of [invoice] for display. */
    fun decodeLines(invoice: Invoice): List<InvoiceLine> = try {
        LineCodec.decode(EncryptionUtil.decrypt(invoice.linesEncrypted))
    } catch (e: Exception) {
        emptyList()
    }

    fun clearMessage() {
        _message.value = null
    }
}
