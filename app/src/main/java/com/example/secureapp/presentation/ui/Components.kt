package com.example.secureapp.presentation.ui

import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.semantics.Role
import com.example.secureapp.presentation.Discount
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.secureapp.domain.model.StockItem
import com.example.secureapp.domain.model.stockLabel
import com.example.secureapp.utils.Money

/**
 * Shared shell used by every protected screen:
 *  - brand top bar (LEGACY + account/logout)
 *  - 6-tab icon bottom navigation
 */
@Composable
fun AppShell(
    current: Screen,
    onNavigate: (Screen) -> Unit,
    onLogout: () -> Unit,
    onAccount: () -> Unit = {},
    content: @Composable ColumnScope.() -> Unit
) {
    Scaffold(
        modifier = Modifier.imePadding(),
        topBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.primary)
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp)
                    .heightIn(min = 56.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Filled.Storefront,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(28.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "LEGACY",
                        color = MaterialTheme.colorScheme.onPrimary,
                        style = MaterialTheme.typography.titleLarge,
                        letterSpacing = 3.sp
                    )
                    Text(
                        text = "Clothing Store POS",
                        color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f),
                        style = MaterialTheme.typography.labelSmall
                    )
                }
                IconButton(onClick = onAccount) {
                    Icon(
                        imageVector = Icons.Filled.Settings,
                        contentDescription = "Settings",
                        tint = MaterialTheme.colorScheme.onPrimary
                    )
                }
                IconButton(onClick = onLogout) {
                    Icon(
                        imageVector = Icons.Filled.PowerSettingsNew,
                        contentDescription = "Logout",
                        tint = MaterialTheme.colorScheme.onPrimary
                    )
                }
            }
        },
        bottomBar = {
            Surface(shadowElevation = 10.dp) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surface)
                        .navigationBarsPadding()
                        .padding(vertical = 6.dp)
                ) {
                    NavTab(Icons.Filled.Home, "Home", current == Screen.Dashboard) {
                        onNavigate(Screen.Dashboard)
                    }
                    NavTab(Icons.Filled.ReceiptLong, "Billing", current == Screen.Invoice) {
                        onNavigate(Screen.Invoice)
                    }
                    NavTab(Icons.Filled.ShoppingCart, "Purchase", current == Screen.Purchase) {
                        onNavigate(Screen.Purchase)
                    }
                    NavTab(Icons.Filled.Inventory2, "Stock", current == Screen.Stock) {
                        onNavigate(Screen.Stock)
                    }
                    NavTab(Icons.Filled.BarChart, "Reports", current == Screen.Report) {
                        onNavigate(Screen.Report)
                    }
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            content = content
        )
    }
}

@Composable
private fun RowScope.NavTab(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val tint = if (selected) MaterialTheme.colorScheme.secondary
    else MaterialTheme.colorScheme.outline
    Column(
        modifier = Modifier
            .weight(1f)
            .heightIn(min = 48.dp)
            .selectable(selected = selected, role = Role.Tab, onClick = onClick)
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            style = MaterialTheme.typography.labelSmall,
            color = tint,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
        )
    }
}

/** Full-width labelled input used by every data-entry form. */
@Composable
fun LabeledField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    keyboardType: KeyboardType = KeyboardType.Text
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        modifier = modifier.fillMaxWidth()
    )
}

/** Small KPI card used on secondary screens. */
@Composable
fun StatCard(title: String, value: String, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier,
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

/** Section title used across screens. */
@Composable
fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary
    )
}

/** Convenience: primary full-width button (onClick is the trailing lambda). */
@Composable
fun PrimaryButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.fillMaxWidth().heightIn(min = 48.dp)
    ) {
        Text(text)
    }
}

/** PaddingValues helper so screens can size their scroll areas. */
@Composable
fun rememberContentPadding(): PaddingValues = PaddingValues(0.dp)

private val StockGreen = LegacyColors.BadgeInFg
private val StockOrange = LegacyColors.BadgeLowFg
private val StockRed = LegacyColors.BadgeOutFg

private fun stockStatusColor(inStock: Int): Color = when {
    inStock <= 0 -> StockRed
    inStock <= StockItem.LOW_STOCK_THRESHOLD -> StockOrange
    else -> StockGreen
}

/**
 * Inventory search box shared by Billing and Purchase:
 * type to filter the live stock ledger, tap a row to select the SKU
 * (item · brand · size) and show its availability underneath.
 * Supports both selecting existing items and creating new ones inline.
 */
@Composable
fun StockSearchField(
    label: String,
    stock: List<StockItem>,
    value: String,
    onValueChange: (String) -> Unit,
    onSelect: (StockItem) -> Unit,
    modifier: Modifier = Modifier,
    selected: StockItem? = null,
    onCreateNew: (() -> Unit)? = null,
    hintText: String = "Type to search or enter new item name"
) {
    var expanded by remember { mutableStateOf(false) }
    val matches = remember(value, stock) {
        val q = value.trim()
        val filtered = if (q.isBlank()) stock
        else stock.filter { stockLabel(it.itemName, it.brand, it.size).contains(q, true) }
        filtered.take(8)
    }
    
    val showCreateNew = remember(value, stock) {
        val q = value.trim()
        q.isNotBlank() && stock.none { stockLabel(it.itemName, it.brand, it.size).equals(q, true) }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        OutlinedTextField(
            value = value,
            onValueChange = {
                onValueChange(it)
                expanded = true
            },
            label = { Text(label) },
            placeholder = { Text(hintText) },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            trailingIcon = {
                if (showCreateNew && onCreateNew != null) {
                    IconButton(onClick = { expanded = false; onCreateNew() }) {
                        Icon(
                            imageVector = Icons.Filled.AddCircle,
                            contentDescription = "Create new item",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        DropdownMenu(
            expanded = expanded && (matches.isNotEmpty() || (showCreateNew && onCreateNew != null)),
            onDismissRequest = { expanded = false },
            properties = androidx.compose.ui.window.PopupProperties(focusable = false)
        ) {
            // Show existing matches
            matches.forEach { item ->
                val itemLabel = stockLabel(item.itemName, item.brand, item.size)
                DropdownMenuItem(
                    text = {
                        Column {
                            Text(
                                text = itemLabel,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = buildString {
                                    append("${item.inStock} in stock")
                                    if (item.avgCost > 0) append("  ·  avg ").append(Money.format(item.avgCost))
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = stockStatusColor(item.inStock)
                            )
                        }
                    },
                    onClick = {
                        expanded = false
                        onSelect(item)
                    }
                )
            }
            
            // Show "Create new" option when text doesn't match any existing item
            if (showCreateNew && onCreateNew != null) {
                DropdownMenuItem(
                    text = {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AddCircleOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(end = 12.dp).size(20.dp)
                            )
                            Text(
                                text = "Create new: \"${value.trim()}\"",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    },
                    onClick = {
                        expanded = false
                        onCreateNew()
                    }
                )
            }
        }

        when {
            stock.isEmpty() -> Text(
                text = "No inventory yet — type a new item name above.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.outline,
                modifier = Modifier.padding(top = 4.dp)
            )
            selected != null -> Text(
                text = buildString {
                    append("Selected: ").append(selected.itemName)
                    if (selected.brand.isNotBlank()) append(" · ").append(selected.brand)
                    append(" · ").append(selected.size)
                    append("  |  In stock: ").append(selected.inStock)
                    if (selected.avgCost > 0) append("  ·  avg cost ").append(Money.format(selected.avgCost))
                },
                style = MaterialTheme.typography.bodySmall,
                color = stockStatusColor(selected.inStock),
                modifier = Modifier.padding(top = 4.dp).fillMaxWidth()
            )
        }
    }
}

@Composable
fun DiscountPicker(label: String, selected: Discount, onSelect: (Discount) -> Unit) {
    Column {
        Text(label)
        ChoiceRow(Discount.values().toList(), selected, { "${it.percent}%" }, onSelect)
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun <T> ChoiceRow(options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit) {
    androidx.compose.foundation.layout.FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp)
    ) {
        options.forEach { option ->
            androidx.compose.material3.FilterChip(
                selected = selected == option,
                onClick = { onSelect(option) },
                label = { Text(label(option)) }
            )
        }
    }
}
