package com.example.secureapp.presentation.ui

import androidx.compose.runtime.saveable.rememberSaveable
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.secureapp.data.entity.Expense
import com.example.secureapp.presentation.viewmodel.ExpenseViewModel
import com.example.secureapp.utils.DateUtils
import com.example.secureapp.utils.Money

@Composable
fun ExpenseScreen(
    viewModel: ExpenseViewModel,
    current: Screen,
    onNavigate: (Screen) -> Unit,
    onLogout: () -> Unit,
    onAccount: () -> Unit = {}
) {
    val expenses by viewModel.expenses.collectAsState()
    val message by viewModel.message.collectAsState()

    var title by rememberSaveable { mutableStateOf("") }
    var amount by rememberSaveable { mutableStateOf("") }
    var category by rememberSaveable { mutableStateOf("") }
    var paymentMethod by rememberSaveable { mutableStateOf("Other") }
    var historyQuery by rememberSaveable { mutableStateOf("") }

    val filteredExpenses = remember(expenses, historyQuery) {
        val q = historyQuery.trim()
        if (q.isBlank()) expenses else expenses.filter { e ->
            e.title.contains(q, true) ||
                e.category.contains(q, true) ||
                e.date.contains(q, true)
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
                text = "Expense",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(12.dp))

            LabeledField("Title (rent, salaries, electricity…)", title, { title = it })
            Spacer(modifier = Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LabeledField("Amount (₹)", amount, { amount = it }, Modifier.weight(1f), KeyboardType.Decimal)
                LabeledField("Category", category, { category = it }, Modifier.weight(1f))
            }
            Spacer(modifier = Modifier.height(12.dp))

            SectionTitle("Paid from")
            ChoiceRow(listOf("Cash", "UPI", "Other"), paymentMethod, { it }) { paymentMethod = it }
            PrimaryButton("Record Expense") {
                viewModel.add(title, amount, category, paymentMethod) {
                    paymentMethod = "Other"
                    title = ""
                    amount = ""
                    category = ""
                }
            }

            message?.let {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (it.startsWith("Expense recorded")) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.error
                )
            }

            Spacer(modifier = Modifier.height(16.dp))
            SectionTitle("History (${filteredExpenses.size}${if (filteredExpenses.size != expenses.size) " of ${expenses.size}" else ""})")
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = historyQuery,
                onValueChange = { historyQuery = it },
                label = { Text("Search history (title / category / date)") },
                singleLine = true,
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(8.dp))

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                filteredExpenses.forEach { expense ->
                    ExpenseRow(
                        expense = expense,
                        onDelete = { viewModel.delete(expense) }
                    )
                }
                if (filteredExpenses.isEmpty()) {
                    Text(
                        text = if (expenses.isEmpty()) "No expenses recorded yet."
                        else "No expenses match your search.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                }
            }
        }
    }
}

@Composable
private fun ExpenseRow(expense: Expense, onDelete: () -> Unit) {
    var confirmDelete by remember { mutableStateOf(false) }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete expense?") },
            text = {
                Text("${expense.title} (${Money.format(expense.amount)}) will be permanently removed.")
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
                    text = expense.title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = listOf(expense.category, expense.paymentMethod).filter { it.isNotBlank() }.joinToString(" / "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.outline
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = Money.format(expense.amount),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.error
                        )
                        Text(
                            text = DateUtils.display(expense.date),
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
