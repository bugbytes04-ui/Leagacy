package com.example.secureapp.presentation.ui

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
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.secureapp.domain.model.StockItem
import com.example.secureapp.presentation.viewmodel.StockViewModel
import com.example.secureapp.utils.Money

private val Green = LegacyColors.BadgeInFg
private val Orange = LegacyColors.BadgeLowFg
private val Red = LegacyColors.BadgeOutFg

@Composable
fun StockScreen(
    viewModel: StockViewModel,
    current: Screen,
    onNavigate: (Screen) -> Unit,
    onLogout: () -> Unit,
    onAccount: () -> Unit = {}
) {
    val all by viewModel.allItems.collectAsState()
    val items by viewModel.items.collectAsState()
    val query by viewModel.query.collectAsState()

    AppShell(current = current, onNavigate = onNavigate, onLogout = onLogout, onAccount = onAccount) {
        // Single scrollable page so the search field stays reachable when the keyboard opens.
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
        ) {
            Text(
                text = "Stock Management",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Live balance: purchased − sold, per item · brand · size",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.outline
            )
            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                StatCard(
                    title = "SKUs",
                    value = "${all.size}",
                    modifier = Modifier.weight(1f)
                )
                StatCard(
                    title = "Units",
                    value = "${all.sumOf { it.inStock.coerceAtLeast(0) }}",
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            StatCard(
                title = "Stock value at cost",
                value = Money.format(all.sumOf { it.value }),
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(12.dp))

            OutlinedTextField(
                value = query,
                onValueChange = viewModel::onQueryChange,
                label = { Text("Search item, brand or size") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(12.dp))
            SectionTitle("Items (${items.size})")
            Spacer(modifier = Modifier.height(8.dp))

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items.forEach { item ->
                    StockRow(item)
                }

                if (items.isEmpty()) {
                    Text(
                        text = if (query.isBlank()) {
                            "No stock yet — record a Purchase (Stock In) to start tracking."
                        } else {
                            "No items match \"$query\"."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                }
            }
        }
    }
}

@Composable
private fun StockRow(item: StockItem) {
    val (statusColor, statusLabel) = when (item.status) {
        StockItem.Status.OK -> Green to "In stock"
        StockItem.Status.LOW -> Orange to "Low stock"
        StockItem.Status.OUT -> Red to "Out of stock"
        StockItem.Status.NEGATIVE -> Red to "Check — negative"
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (item.brand.isNotBlank()) {
                        "${item.itemName} · ${item.brand} · ${item.size}"
                    } else {
                        "${item.itemName} · ${item.size}"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Bought ${item.bought} · Sold ${item.sold}" +
                        if (item.avgCost > 0) "  ·  avg cost ${Money.format(item.avgCost)}" else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.outline
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = item.inStock.toString(),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = statusColor
                )
                Text(
                    text = statusLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = statusColor
                )
                Text(
                    text = Money.format(item.value),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}
