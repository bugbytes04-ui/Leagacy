package com.example.secureapp.presentation.ui

import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import com.example.secureapp.data.StoreProfile
import com.example.secureapp.presentation.Discount
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.material3.AlertDialog
import com.example.secureapp.data.entity.Invoice
import com.example.secureapp.domain.model.StockItem
import com.example.secureapp.domain.model.duePaise
import com.example.secureapp.domain.model.paymentSummary
import com.example.secureapp.domain.model.status
import com.example.secureapp.domain.model.stockLabel
import com.example.secureapp.presentation.viewmodel.InvoiceViewModel
import com.example.secureapp.utils.DateUtils
import com.example.secureapp.utils.InvoiceHtml
import com.example.secureapp.utils.Money

@Composable
fun InvoiceScreen(
    viewModel: InvoiceViewModel,
    current: Screen,
    onNavigate: (Screen) -> Unit,
    onLogout: () -> Unit,
    onPrint: (Invoice) -> Unit,
    onAccount: () -> Unit = {}
) {
    val invoices by viewModel.invoices.collectAsState()
    val lines by viewModel.lines.collectAsState()
    val stock by viewModel.stock.collectAsState()
    val saving by viewModel.saving.collectAsState()
    val message by viewModel.message.collectAsState()

    var searchQuery by rememberSaveable { mutableStateOf("") }
    var statusFilter by rememberSaveable { mutableStateOf("All") } // All / Unpaid / Paid

    val filteredInvoices = remember(invoices, searchQuery, statusFilter) {
        val q = searchQuery.trim()
        invoices.filter { inv ->
            val matchesStatus = when (statusFilter) {
                "Paid" -> inv.paid
                "Unpaid" -> !inv.paid
                else -> true
            }
            val matchesQuery = q.isBlank() ||
                inv.customerName.contains(q, true) ||
                inv.customerPhone.contains(q, true) ||
                InvoiceHtml.invoiceNumber(inv).contains(q, true)
            matchesStatus && matchesQuery
        }
    }

    var customerName by rememberSaveable { mutableStateOf("") }
    var customerPhone by rememberSaveable { mutableStateOf("") }
    val context = LocalContext.current
    val store = remember(context) { StoreProfile.load(context) }
    var paymentMethod by rememberSaveable { mutableStateOf("Cash") }
    var product by rememberSaveable { mutableStateOf("") }
    val selectedStock = remember(stock, product) {
        stock.firstOrNull { stockLabel(it.itemName, it.brand, it.size) == product }
    }
    var qty by rememberSaveable { mutableStateOf("1") }
    var price by rememberSaveable { mutableStateOf("") }
    var lineDiscount by rememberSaveable { mutableStateOf(Discount.NONE) }
    var invoiceDiscount by rememberSaveable { mutableStateOf(Discount.NONE) }
    var gstPercent by rememberSaveable { mutableStateOf("18") }

    AppShell(current = current, onNavigate = onNavigate, onLogout = onLogout, onAccount = onAccount) {
        message?.let { feedback ->
            androidx.compose.material3.Snackbar(
                action = { TextButton(onClick = viewModel::clearMessage) { Text("OK", color = MaterialTheme.colorScheme.inversePrimary) } }
            ) { Text(feedback) }
        }
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item {
                Text(
                    text = "Billing (Tax Invoice)",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
            }

            item {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp)) {
                        Text(store.name, fontWeight = FontWeight.Bold)
                        val contact = listOf(store.phone, store.email).filter { it.isNotBlank() }
                        if (contact.isNotEmpty()) Text(contact.joinToString("  |  "), style = MaterialTheme.typography.bodySmall)
                        if (store.gstin.isNotBlank()) Text("GSTIN: ${store.gstin}", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            item { SectionTitle("Customer") }
            item {
                LabeledField("Customer name", customerName, { customerName = it })
            }
            item {
                LabeledField(
                    "Mobile (10-digit, optional)",
                    customerPhone,
                    { customerPhone = it },
                    keyboardType = KeyboardType.Phone
                )
            }
            item { SectionTitle("Payment method") }
            item {
                ChoiceRow(listOf("Cash", "UPI", "Card", "Credit"), paymentMethod, { it }) { paymentMethod = it }
            }

            item {
                Text(if (paymentMethod == "Credit") "Outstanding until you record a payment in Ledgers."
                    else "Saving records full payment by $paymentMethod. For partial payments, choose Credit and record the amount in Ledgers.",
                    style = MaterialTheme.typography.bodySmall)
            }
            item { SectionTitle("Add line item") }
            item {
                StockSearchField(
                    label = "Product (search or add new)",
                    stock = stock,
                    value = product,
                    onValueChange = { product = it },
                    onSelect = { item ->
                        product = stockLabel(item.itemName, item.brand, item.size)
                    },
                    selected = selectedStock,
                    hintText = "Search inventory or type new product name"
                )
            }
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    LabeledField("Qty", qty, { qty = it }, Modifier.weight(1f), KeyboardType.Number)
                    LabeledField("Unit price (₹)", price, { price = it }, Modifier.weight(1f), KeyboardType.Decimal)
                }
            }
            item {
                DiscountPicker("Item discount", lineDiscount) { lineDiscount = it }
            }
            item {
                PrimaryButton("Add Line", enabled = !saving) {
                    viewModel.addLine(product, qty, price, lineDiscount) {
                        product = ""
                        qty = "1"
                        price = ""
                        lineDiscount = Discount.NONE
                    }
                }
            }

            if (lines.isNotEmpty()) {
                item { SectionTitle("Line items (${lines.size})") }
                itemsIndexed(lines, key = { index, _ -> "draft-$index" }) { index, line ->
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = line.product,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "${line.quantity} × ${Money.format(line.unitPrice)}" +
                                        if (line.discount > 0) " − ${Money.format(line.discount)}" else "",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.outline
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = Money.format(line.total),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                TextButton(enabled = !saving, onClick = { viewModel.removeLine(index) }) {
                                    Text("Remove", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }
            }

            item { SectionTitle("GST & totals") }
            item {
                Text(
                    text = "GST rate",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            item {
                ChoiceRow(listOf("0", "5", "12", "18", "28"), gstPercent, { "$it%" }) { gstPercent = it }
            }
            item {
                DiscountPicker("Invoice discount", invoiceDiscount) { invoiceDiscount = it }
            }
            item {
                val subtotal = lines.sumOf { it.total }
                val net = subtotal - invoiceDiscount.amount(subtotal)
                val total = kotlin.math.round(net + net * gstPercent.toDouble() / 100.0)
                Text("Total including GST: ${Money.format(total)}", fontWeight = FontWeight.Bold)
            }
            item {
                PrimaryButton(if (saving) "Saving..." else "Save Invoice", enabled = !saving) {
                    viewModel.saveInvoice(
                        customerName,
                        customerPhone,
                        store,
                        paymentMethod,
                        invoiceDiscount,
                        gstPercent
                    ) {
                        customerName = ""
                        customerPhone = ""
                        invoiceDiscount = Discount.NONE
                        paymentMethod = "Cash"
                        product = ""
                        qty = "1"
                        price = ""
                        lineDiscount = Discount.NONE
                    }
                }
            }
            item { Spacer(modifier = Modifier.height(8.dp)) }
            item { SectionTitle("Saved invoices (${filteredInvoices.size}${if (filteredInvoices.size != invoices.size) " of ${invoices.size}" else ""})") }
            item {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    label = { Text("Search bill no / customer / phone") },
                    singleLine = true,
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    modifier = Modifier.fillMaxWidth()
                )
            }
            item {
                ChoiceRow(listOf("All", "Unpaid", "Paid"), statusFilter, { it }) { statusFilter = it }
            }

            items(filteredInvoices, key = { "invoice-${it.id}" }) { invoice ->
                InvoiceRow(
                    invoice = invoice,
                    lines = viewModel.decodeLines(invoice),
                    viewModel = viewModel,
                    onPrint = { onPrint(invoice) },
                    onDelete = { viewModel.deleteInvoice(invoice) }
                )
            }

            if (filteredInvoices.isEmpty()) {
                item {
                    Text(
                        text = if (invoices.isEmpty()) "No invoices yet — create one above."
                        else "No invoices match your search.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                }
            }
        }
    }
}

@Composable
private fun InvoiceRow(
    invoice: Invoice,
    lines: List<com.example.secureapp.domain.model.InvoiceLine>,
    viewModel: InvoiceViewModel,
    onPrint: () -> Unit,
    onDelete: () -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete invoice?") },
            text = {
                Text(
                    "${InvoiceHtml.invoiceNumber(invoice)} for ${invoice.customerName} " +
                        "(${Money.format(invoice.totalAmount)}) will be permanently removed. " +
                        "Its ledger entries will also be removed and stock recalculated."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    onDelete()
                }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text("Cancel") }
            }
        )
    }

    Card(
        modifier = Modifier.fillMaxWidth().clickable { expanded = !expanded },
        colors = CardDefaults.cardColors(
            containerColor = if (invoice.paid) MaterialTheme.colorScheme.secondaryContainer
            else MaterialTheme.colorScheme.surface
        )
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = InvoiceHtml.invoiceNumber(invoice),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = invoice.customerName,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = buildString {
                            append(invoice.paymentSummary())
                            if (invoice.customerPhone.isNotBlank()) append(" · ").append(invoice.customerPhone)
                            append(" · ").append(DateUtils.display(invoice.date))
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = Money.format(invoice.totalAmount),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = invoice.status,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (invoice.paid) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.error
                    )
                }
                // Print is always one tap away — no need to expand the row first.
                IconButton(onClick = onPrint) {
                    Icon(
                        imageVector = Icons.Filled.Print,
                        contentDescription = "Print ${InvoiceHtml.invoiceNumber(invoice)}",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }

            if (expanded) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    // Parens around each conditional so a discount can never
                    // swallow the GSTIN segment (string-precedence bug).
                    text = "GST: ${"%.1f".format(invoice.taxPercent)}%" +
                        (if (invoice.discount > 0) "   ·   Disc: ${Money.format(invoice.discount)}" else "") +
                        (if (invoice.sellerGstin.isNotBlank()) "   ·   GSTIN: ${invoice.sellerGstin}" else "") +
                        (if (kotlin.math.abs(invoice.roundOff) >= 0.005) "   ·   Round off: ${Money.format(invoice.roundOff)}" else ""),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.outline
                )
                Spacer(modifier = Modifier.height(4.dp))
                lines.forEach { line ->
                    Text(
                        text = "• ${line.product} — ${line.quantity} × ${Money.format(line.unitPrice)} = ${Money.format(line.total)}",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text("Due ${Money.format(invoice.duePaise / 100.0)}")
                // Scrollable so the actions are never clipped on narrow screens.
                Row(modifier = Modifier.horizontalScroll(rememberScrollState())) {
                    PaymentActions(invoice, viewModel)
                    TextButton(onClick = onPrint) {
                        Text("Print / Save PDF")
                    }
                    TextButton(onClick = { confirmDelete = true }) {
                        Text("Delete", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }
}
