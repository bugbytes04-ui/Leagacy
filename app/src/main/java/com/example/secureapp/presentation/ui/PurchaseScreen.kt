package com.example.secureapp.presentation.ui

import androidx.compose.runtime.saveable.rememberSaveable
import com.example.secureapp.presentation.Discount
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import com.example.secureapp.data.entity.Purchase
import com.example.secureapp.domain.model.StockItem
import com.example.secureapp.domain.model.stockLabel
import com.example.secureapp.presentation.viewmodel.PurchaseViewModel
import com.example.secureapp.utils.DateUtils
import com.example.secureapp.utils.Money

@Composable
fun PurchaseScreen(
    viewModel: PurchaseViewModel,
    current: Screen,
    onNavigate: (Screen) -> Unit,
    onLogout: () -> Unit,
    onAccount: () -> Unit = {}
) {
    val purchases by viewModel.purchases.collectAsState()
    val stock by viewModel.stock.collectAsState()
    val message by viewModel.message.collectAsState()

    var searchText by rememberSaveable { mutableStateOf("") }
    var paymentMethod by rememberSaveable { mutableStateOf("Other") }
    var historyQuery by rememberSaveable { mutableStateOf("") }
    val selected = remember(stock, searchText) {
        stock.firstOrNull { stockLabel(it.itemName, it.brand, it.size) == searchText }
    }
    var itemName by rememberSaveable { mutableStateOf("") }
    var brand by rememberSaveable { mutableStateOf("") }
    var size by rememberSaveable { mutableStateOf("") }
    var rate by rememberSaveable { mutableStateOf("") }
    var qty by rememberSaveable { mutableStateOf("") }
    var discount by rememberSaveable { mutableStateOf(Discount.NONE) }

    val filteredPurchases = remember(purchases, historyQuery) {
        val q = historyQuery.trim()
        if (q.isBlank()) purchases else purchases.filter { p ->
            p.itemName.contains(q, true) ||
                p.brand.contains(q, true) ||
                p.size.contains(q, true) ||
                p.date.contains(q, true)
        }
    }

    AppShell(current = current, onNavigate = onNavigate, onLogout = onLogout, onAccount = onAccount) {
        // Single scrollable page: the whole form scrolls when the keyboard opens,
        // so every field stays reachable (and focused fields auto-scroll into view).
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
        ) {
            Text(
                text = "Purchase (Stock Inward)",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(12.dp))

            StockSearchField(
                label = "Item (search existing or type new)",
                stock = stock,
                value = searchText,
                onValueChange = {
                    if (selected != null) {
                        brand = ""
                        size = ""
                    }
                    itemName = it.trim()
                    searchText = it
                },
                onSelect = { item ->
                    itemName = item.itemName
                    brand = item.brand
                    size = item.size
                    searchText = stockLabel(item.itemName, item.brand, item.size)
                },
                selected = selected?.takeIf { it.itemName == itemName && it.brand == brand && it.size == size },
                onCreateNew = {
                    // When creating new, parse the typed text as itemName
                    // User can then edit brand/size below
                    itemName = searchText.trim()
                    brand = ""
                    size = ""
                },
                hintText = "Search inventory or type new item name"
            )

            Spacer(modifier = Modifier.height(8.dp))

            // Item detail fields (editable for new items, pre-filled for existing)
            Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LabeledField("Item Name *", itemName, { itemName = it }, Modifier.weight(1f))
                    LabeledField("Brand", brand, { brand = it }, Modifier.weight(1f))
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LabeledField("Size *", size, { size = it }, Modifier.weight(1f))
                }
            }
            Spacer(modifier = Modifier.height(8.dp))

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LabeledField("Purchase Rate (₹) *", rate, { rate = it }, Modifier.weight(1f), KeyboardType.Decimal)
                LabeledField("Qty *", qty, { qty = it }, Modifier.weight(1f), KeyboardType.Number)
            }
            DiscountPicker("Discount", discount) { discount = it }
            Spacer(modifier = Modifier.height(12.dp))

            SectionTitle("Paid from")
            ChoiceRow(listOf("Cash", "UPI", "Other"), paymentMethod, { it }) { paymentMethod = it }
            PrimaryButton("Record Purchase") {
                viewModel.add(itemName, brand, size, rate, qty, discount, paymentMethod) {
                    paymentMethod = "Other"
                    searchText = ""
                    itemName = ""
                    brand = ""
                    size = ""
                    rate = ""
                    qty = ""
                    discount = Discount.NONE
                }
            }

            message?.let {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (it.startsWith("Purchase recorded")) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.error
                )
            }

            Spacer(modifier = Modifier.height(16.dp))
            SectionTitle("History (${filteredPurchases.size}${if (filteredPurchases.size != purchases.size) " of ${purchases.size}" else ""})")
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = historyQuery,
                onValueChange = { historyQuery = it },
                label = { Text("Search history (item / brand / size / date)") },
                singleLine = true,
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(8.dp))

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                filteredPurchases.forEach { purchase ->
                    PurchaseRow(
                        purchase = purchase,
                        onDelete = { viewModel.delete(purchase) }
                    )
                }
                if (filteredPurchases.isEmpty()) {
                    Text(
                        text = if (purchases.isEmpty()) "No purchases recorded yet."
                        else "No purchases match your search.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                }
            }
        }
    }
}

@Composable
private fun PurchaseRow(purchase: Purchase, onDelete: () -> Unit) {
    var confirmDelete by remember { mutableStateOf(false) }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete purchase?") },
            text = {
                Text(
                    "${purchase.itemName} · ${purchase.size} (${Money.format(purchase.totalAmount)}) " +
                        "will be removed. Stock will be recalculated."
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

    Card(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = if (purchase.brand.isNotBlank()) {
                        "${purchase.itemName} · ${purchase.brand} · ${purchase.size}"
                    } else {
                        "${purchase.itemName} · ${purchase.size}"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = purchase.paymentMethod.let { if (it.isBlank()) "" else "$it / " } + "Qty ${purchase.quantity} @ ${Money.format(purchase.purchaseRate)}" +
                        if (purchase.discount > 0) "  − disc ${Money.format(purchase.discount)}" else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.outline
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = Money.format(purchase.totalAmount),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = DateUtils.display(purchase.date),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.outline
                        )
                    }
                    TextButton(onClick = { confirmDelete = true }) {
                        Text("Delete", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }
}
