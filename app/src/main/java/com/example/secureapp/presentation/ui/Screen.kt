package com.example.secureapp.presentation.ui

/** Destinations of the single-activity navigation. */
sealed class Screen(val label: String) {
    data object Login : Screen("Login")
    data object Lock : Screen("Lock")
    data object Dashboard : Screen("Dashboard")
    data object Purchase : Screen("Purchase")
    data object Expense : Screen("Expense")
    data object Ledger : Screen("Ledgers")
    data object Invoice : Screen("Billing")
    data object InvoicePrint : Screen("Print")
    data object Stock : Screen("Stock")
    data object Report : Screen("Report")
    data object Account : Screen("Account")
}
