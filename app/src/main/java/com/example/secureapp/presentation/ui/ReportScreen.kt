package com.example.secureapp.presentation.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.secureapp.presentation.viewmodel.ReportViewModel
import com.example.secureapp.utils.Money
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ReportScreen(
    viewModel: ReportViewModel,
    current: Screen,
    onNavigate: (Screen) -> Unit,
    onLogout: () -> Unit,
    onAccount: () -> Unit = {}
) {
    val startDate by viewModel.startDate.collectAsState()
    val endDate by viewModel.endDate.collectAsState()
    val report by viewModel.report.collectAsState()
    val loading by viewModel.loading.collectAsState()
    val message by viewModel.message.collectAsState()

    val csvLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        uri?.let { viewModel.exportCsv(it) }
    }

    AppShell(current = current, onNavigate = onNavigate, onLogout = onLogout, onAccount = onAccount) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Report",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Custom date range (dd-MM-yyyy)",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.outline
            )
            Spacer(modifier = Modifier.height(8.dp))

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = startDate,
                    onValueChange = viewModel::onStartDateChange,
                    label = { Text("Start date") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = endDate,
                    onValueChange = viewModel::onEndDateChange,
                    label = { Text("End date") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                    modifier = Modifier.weight(1f)
                )
            }
            Text(
                text = "Example: 01-04-2026 to 31-03-2027 (FY). Leave blank for all time.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.outline
            )
            Spacer(modifier = Modifier.height(4.dp))

            PrimaryButton(if (loading) "Generating…" else "Generate Report") {
                if (!loading) viewModel.generate()
            }

            if (report != null) {
                OutlinedButton(
                    onClick = {
                        val stamp = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())
                        csvLauncher.launch("legacy-report-$stamp.csv")
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Export report as CSV") }
            }

            message?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (it.startsWith("CSV saved")) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.error
                )
            }

            when {
                loading -> {
                    CircularProgressIndicator(modifier = Modifier.align(Alignment.CenterHorizontally))
                }
                report != null -> {
                    val r = report!!
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.fillMaxWidth().padding(14.dp)) {
                            Text(
                                text = "Summary (₹)",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            if (r.saleCount > 0) ReportLine("Previous sales (${r.saleCount})", Money.format(r.salesTotal), MaterialTheme.colorScheme.primary)
                            ReportLine("Invoices (${r.invoiceCount})", Money.format(r.invoiceTotal), MaterialTheme.colorScheme.primary)
                            ReportLine("Purchases (${r.purchaseCount})", Money.format(r.purchaseTotal), MaterialTheme.colorScheme.secondary)
                            ReportLine("Expenses (${r.expenseCount})", Money.format(r.expenseTotal), MaterialTheme.colorScheme.error)
                            Spacer(modifier = Modifier.height(6.dp))
                            ReportLine("GST on invoices", Money.format(r.gstTotal), MaterialTheme.colorScheme.primary)
                            if (kotlin.math.abs(r.roundOffTotal) >= 0.005) {
                                ReportLine("Round off", Money.format(r.roundOffTotal), MaterialTheme.colorScheme.outline)
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            ReportLine("Sales excluding GST", Money.format(r.salesTotal + r.invoiceTotal - r.gstTotal), MaterialTheme.colorScheme.primary)
                            ReportLine("Cost of goods sold", r.costOfGoodsSold?.let { Money.format(it) } ?: "Incomplete", MaterialTheme.colorScheme.primary)
                            ReportLine("Net profit", r.netProfit?.let { Money.format(it) } ?: "Incomplete", MaterialTheme.colorScheme.primary)
                            ReportLine("Closing stock at cost", Money.format(r.closingStock), MaterialTheme.colorScheme.primary)
                            if (r.netProfit == null) {
                                Text("Some items could not be matched to available stock. Check invoice details and purchase records.", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
                else -> {
                    Text(
                        text = "Pick a date range and tap Generate.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun ReportLine(label: String, value: String, valueColor: Color) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Bold,
            color = valueColor
        )
    }
}
