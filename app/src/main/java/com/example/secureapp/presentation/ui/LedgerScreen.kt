package com.example.secureapp.presentation.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.secureapp.data.entity.Invoice
import com.example.secureapp.domain.model.*
import com.example.secureapp.presentation.viewmodel.InvoiceViewModel
import com.example.secureapp.utils.DateUtils
import com.example.secureapp.utils.InvoiceHtml
import com.example.secureapp.utils.Money
import java.math.BigDecimal

private fun money(paise: Long) = Money.format(paise / 100.0)

@Composable
fun LedgerScreen(vm: InvoiceViewModel, navigate: (Screen) -> Unit, logout: () -> Unit) {
    val bills by vm.invoices.collectAsState()
    val purchases by vm.purchases.collectAsState(emptyList())
    val expenses by vm.expenses.collectAsState(emptyList())
    val message by vm.message.collectAsState()
    var tab by rememberSaveable { mutableStateOf("Customers") }
    var query by rememberSaveable { mutableStateOf("") }
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    var period by rememberSaveable { mutableStateOf("Today") }
    var owingOnly by rememberSaveable { mutableStateOf(false) }
    val groups = remember(bills) { bills.groupBy { it.customerKey } }
    val account = groups[selected]
    BackHandler(enabled = selected != null) { selected = null }

    AppShell(Screen.Ledger, navigate, logout, onAccount = { navigate(Screen.Account) }) {
        SectionTitle("Account ledgers")
        ChoiceRow(listOf("Customers", "Cash", "UPI"), tab, { it }) {
            tab = it
            selected = null
        }
        message?.let { feedback ->
            Snackbar(action = { TextButton(onClick = vm::clearMessage) {
                Text("OK", color = MaterialTheme.colorScheme.inversePrimary)
            } }) { Text(feedback) }
        }
        if (tab == "Customers" && account == null) {
            val matches = remember(groups, query, owingOnly) {
                groups.values.filter { rows ->
                    (!owingOnly || rows.any { it.duePaise > 0 }) && rows.any {
                        it.customerName.contains(query.trim(), true) || it.customerPhone.contains(query.trim())
                    }
                }.sortedByDescending { rows -> rows.sumOf { it.duePaise } }
            }
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item { LabeledField("Search name or phone", query, { query = it }) }
                item {
                    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        Checkbox(checked = owingOnly, onCheckedChange = { owingOnly = it })
                        Text("Outstanding only")
                    }
                    Text("Total due  ${money(matches.sumOf { rows -> rows.sumOf { it.duePaise } })}",
                        fontWeight = FontWeight.Bold)
                    Text("Bills are grouped by phone, or by name when no phone is saved.",
                        style = MaterialTheme.typography.bodySmall)
                }
                if (matches.isEmpty()) item { Text("No matching customer bills.") }
                items(matches, key = { it.first().customerKey }) { rows ->
                    val customer = rows.first()
                    Card(Modifier.fillMaxWidth().clickable { selected = customer.customerKey }) {
                        Column(Modifier.padding(14.dp)) {
                            Text(customer.customerName, fontWeight = FontWeight.Bold)
                            if (customer.customerPhone.isNotBlank()) Text(customer.customerPhone)
                            Text("${rows.size} bills   /   Due ${money(rows.sumOf { it.duePaise })}")
                            Text("View account", color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        } else if (tab == "Customers" && account != null) {
            val first = account.first()
            TextButton(onClick = { selected = null }) { Text("Back to customers") }
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    SectionTitle(first.customerName)
                    if (first.customerPhone.isNotBlank()) Text(first.customerPhone)
                    LedgerTotals("Billed", account.sumOf { it.totalAmount.paise() },
                        "Received", account.sumOf { it.receivedPaise }, "Due", account.sumOf { it.duePaise })
                }
                items(account, key = { it.id }) { invoice ->
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(12.dp)) {
                            Text(InvoiceHtml.invoiceNumber(invoice), fontWeight = FontWeight.Bold)
                            Text("${DateUtils.display(invoice.date)}   Bill ${Money.format(invoice.totalAmount)}")
                            for (receipt in invoice.receipts()) {
                                val action = if (receipt.amount < 0) "Reversed" else "Received"
                                Text("${DateUtils.display(receipt.date)}   $action ${receipt.method} ${money(kotlin.math.abs(receipt.amount))}",
                                    style = MaterialTheme.typography.bodySmall)
                            }
                            if (invoice.paid && invoice.receiptLog.isEmpty()) Text("Old payment shown on bill date", style = MaterialTheme.typography.bodySmall)
                            Text("Due ${money(invoice.duePaise)}", fontWeight = FontWeight.Bold)
                            PaymentActions(invoice, vm)
                        }
                    }
                }
            }
        } else {
            val today = DateUtils.today()
            val entries = remember(tab, bills, purchases, expenses, period, today) {
                accountEntries(tab, bills, purchases, expenses).filter { period == "All dates" || it.date == today }
            }
            val incoming = entries.sumOf { it.amount.coerceAtLeast(0L) }
            val outgoing = -entries.sumOf { it.amount.coerceAtMost(0L) }
            key(tab, period) {
                LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        ChoiceRow(listOf("Today", "All dates"), period, { it }) { period = it }
                        LedgerTotals("Money in", incoming, "Money out", outgoing, "Net movement", incoming - outgoing)
                        Text("Only recorded $tab transactions. Older paid bills use their invoice date. Unassigned payments are excluded.",
                            style = MaterialTheme.typography.bodySmall)
                    }
                    if (entries.isEmpty()) item { Text("No $tab entries for this period.") }
                    items(entries) { entry ->
                        Card(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(12.dp)) {
                                Text(entry.description, fontWeight = FontWeight.Bold)
                                Text("${entry.reference}   /   ${DateUtils.display(entry.date)}")
                                Text((if (entry.amount > 0) "+ " else "") + money(entry.amount),
                                    color = if (entry.amount < 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LedgerTotals(a: String, x: Long, b: String, y: Long, c: String, z: Long) {
    Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("$a   ${money(x)}")
            Text("$b   ${money(y)}")
            Divider()
            Text("$c   ${money(z)}", fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
fun PaymentActions(invoice: Invoice, vm: InvoiceViewModel) {
    val busy by vm.saving.collectAsState()
    var action by remember(invoice) { mutableStateOf("") }
    if (invoice.duePaise > 0) {
        TextButton(enabled = !busy, onClick = { action = "Receive payment" }) { Text("Receive payment") }
    }
    if (invoice.receivedPaise > 0) {
        TextButton(enabled = !busy, onClick = { action = "Reverse payments" }) { Text("Reverse payments") }
    }
    if (action.isEmpty()) return
    val reverse = action == "Reverse payments"
    var method by remember { mutableStateOf(invoice.paymentMethod.takeIf { it in paymentModes } ?: "Cash") }
    var amount by remember { mutableStateOf(BigDecimal.valueOf(invoice.duePaise, 2).toPlainString()) }
    val paise = parsePayment(amount)
    AlertDialog(
        onDismissRequest = { action = "" },
        title = { Text(action) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("${invoice.customerName} / ${InvoiceHtml.invoiceNumber(invoice)}")
                if (reverse) {
                    Text("Reverse all ${money(invoice.receivedPaise)} received on this bill? This records a correction today and reopens the bill. It does not send money.")
                } else {
                    Text("Outstanding ${money(invoice.duePaise)}")
                    ChoiceRow(paymentModes, method, { it }) { method = it }
                    LabeledField("Amount received", amount, { amount = it }, keyboardType = KeyboardType.Decimal)
                    if (paise == null || paise > invoice.duePaise) {
                        Text("Enter a positive amount up to the outstanding balance.", color = MaterialTheme.colorScheme.error)
                    } else Text("Remaining ${money(invoice.duePaise - paise)}")
                }
            }
        },
        confirmButton = {
            Button(enabled = !busy && (reverse || (paise != null && paise <= invoice.duePaise)), onClick = {
                vm.recordPayment(invoice, method, paise ?: 0L, reverse)
                action = ""
            }) { Text(if (reverse) "Reverse" else "Record") }
        },
        dismissButton = { TextButton(onClick = { action = "" }) { Text("Cancel") } }
    )
}
