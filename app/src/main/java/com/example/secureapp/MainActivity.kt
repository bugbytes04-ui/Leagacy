package com.example.secureapp

import android.content.Context
import android.os.Bundle
import android.util.Log
import android.view.Gravity
import android.widget.TextView
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.fragment.app.FragmentActivity
import com.example.secureapp.data.entity.Invoice
import com.example.secureapp.di.AppContainer
import com.example.secureapp.presentation.vmFactory
import com.example.secureapp.presentation.ui.AccountScreen
import com.example.secureapp.presentation.ui.DashboardScreen
import com.example.secureapp.presentation.ui.ExpenseScreen
import com.example.secureapp.presentation.ui.InvoicePrintScreen
import com.example.secureapp.presentation.ui.InvoiceScreen
import com.example.secureapp.presentation.ui.LegacyColors
import com.example.secureapp.presentation.ui.LegacyShapes
import com.example.secureapp.presentation.ui.LegacyTypography
import com.example.secureapp.presentation.ui.LockScreen
import com.example.secureapp.presentation.ui.LoginScreen
import com.example.secureapp.presentation.ui.PurchaseScreen
import com.example.secureapp.presentation.ui.ReportScreen
import com.example.secureapp.presentation.ui.Screen
import com.example.secureapp.presentation.ui.StockScreen
import com.example.secureapp.presentation.viewmodel.AccountViewModel
import com.example.secureapp.presentation.viewmodel.DashboardViewModel
import com.example.secureapp.presentation.viewmodel.ExpenseViewModel
import com.example.secureapp.presentation.viewmodel.InvoiceViewModel
import com.example.secureapp.presentation.viewmodel.LoginViewModel
import com.example.secureapp.presentation.viewmodel.PurchaseViewModel
import com.example.secureapp.presentation.viewmodel.ReportViewModel
import com.example.secureapp.presentation.viewmodel.StockViewModel
import com.example.secureapp.utils.BiometricAuth

class MainActivity : FragmentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Native placeholder drawn BEFORE any Compose/DB work. It disappears as
        // soon as setContent draws; if it stays on screen, the UI framework
        // never started — which is exactly what we need to tell apart from a
        // blank WebView.
        val placeholder = TextView(this).apply {
            setText(R.string.starting_legacy)
            setTextColor(0xFF2C221E.toInt())
            setBackgroundColor(0xFFFAF7F2.toInt())
            textSize = 16f
            gravity = Gravity.CENTER
        }
        setContentView(placeholder)

        val container = try {
            AppContainer(applicationContext)
        } catch (t: Throwable) {
            Log.e("Legacy", "startup failed", t)
            placeholder.setText(R.string.startup_error)
            return
        }
        setContent {
            MaterialTheme(
                colorScheme = lightColorScheme(
                    primary = LegacyColors.Espresso,          // brand ink
                    onPrimary = LegacyColors.Linen,
                    primaryContainer = LegacyColors.Subtle,
                    onPrimaryContainer = LegacyColors.Espresso,
                    secondary = LegacyColors.Terracotta,      // accent
                    onSecondary = Color.White,
                    secondaryContainer = LegacyColors.TintTerracotta,
                    onSecondaryContainer = LegacyColors.Espresso,
                    tertiary = LegacyColors.Clay,
                    onTertiary = LegacyColors.Linen,
                    background = LegacyColors.Linen,
                    onBackground = LegacyColors.Espresso,
                    surface = LegacyColors.Card,
                    onSurface = LegacyColors.Espresso,
                    surfaceVariant = LegacyColors.Subtle,
                    onSurfaceVariant = LegacyColors.Clay,
                    outline = LegacyColors.Clay,
                    outlineVariant = LegacyColors.Sand,
                    error = LegacyColors.BadgeOutFg,
                    onError = Color.White,
                    errorContainer = LegacyColors.BadgeOutBg,
                    onErrorContainer = LegacyColors.BadgeOutFg,
                    surfaceDim = LegacyColors.Sand,
                    surfaceBright = LegacyColors.Card,
                    surfaceContainerLowest = LegacyColors.Card,
                    surfaceContainerLow = LegacyColors.LinenSoft,
                    surfaceContainer = LegacyColors.Subtle,
                    surfaceContainerHigh = LegacyColors.SandDeep,
                    surfaceContainerHighest = LegacyColors.Sand
                ),
                typography = LegacyTypography,
                shapes = LegacyShapes
            ) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    LegacyBillingApp(container)
                }
            }
        }
    }
}

@Composable
private fun LegacyBillingApp(container: AppContainer) {
    val context = LocalContext.current
    val prefs = remember {
        context.getSharedPreferences("legacy_login", Context.MODE_PRIVATE)
    }
    val savedUser = remember { prefs.getString("username", "")?.trim().orEmpty() }

    // A remembered session plus a device screen lock opens the app on the
    // biometric Lock screen instead of the password form.
    val lockOnStart = remember {
        val active = prefs.getBoolean("session_active", false) && savedUser.isNotEmpty()
        when {
            !active -> false
            BiometricAuth.canAuthenticate(context) -> true
            else -> {
                prefs.edit().remove("session_active").apply()
                false
            }
        }
    }

    // rememberSaveable: survives rotation / process death so the user is not
    // logged out and in-progress navigation is not wiped on screen rotation.
    // Screen is a sealed class, so we persist its unique label string.
    var screenName by rememberSaveable {
        mutableStateOf(if (lockOnStart) Screen.Lock.label else Screen.Login.label)
    }
    var loggedInUser by rememberSaveable { mutableStateOf(savedUser.ifEmpty { "Admin" }) }
    var invoiceToPrintId by rememberSaveable { mutableStateOf(-1) }

    val screen = remember(screenName) {
        when (screenName) {
            Screen.Lock.label -> Screen.Lock
            Screen.Dashboard.label -> Screen.Dashboard
            Screen.Purchase.label -> Screen.Purchase
            Screen.Expense.label -> Screen.Expense
            Screen.Ledger.label -> Screen.Ledger
            Screen.Invoice.label -> Screen.Invoice
            Screen.InvoicePrint.label -> Screen.InvoicePrint
            Screen.Stock.label -> Screen.Stock
            Screen.Report.label -> Screen.Report
            Screen.Account.label -> Screen.Account
            else -> Screen.Login
        }
    }
    fun navigate(target: Screen) {
        screenName = target.label
    }

    val billing: InvoiceViewModel = viewModel(
        factory = vmFactory {
            InvoiceViewModel(
                container.addInvoiceUseCase,
                container.invoiceRepository,
                container.saleRepository,
                container.purchaseRepository,
                container.expenseRepository
            )
        }
    )
    val drafts = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
    fun logout() {
        billing.discardDraft()
        listOf(Screen.Invoice, Screen.Purchase, Screen.Expense).forEach { drafts.removeState(it.label) }
        prefs.edit().remove("session_active").apply()
        navigate(Screen.Login)
    }

    // System back: return to Dashboard (or Invoice for the print view)
    // instead of killing the app. Login and Lock are root screens.
    BackHandler(
        enabled = screen != Screen.Login && screen != Screen.Dashboard && screen != Screen.Lock
    ) {
        navigate(
            when (screen) {
                Screen.InvoicePrint -> Screen.Invoice
                else -> Screen.Dashboard
            }
        )
    }

    when (screen) {
        Screen.Lock -> {
            LockScreen(
                username = loggedInUser,
                onUnlocked = { navigate(Screen.Dashboard) },
                onUsePassword = {
                    prefs.edit().remove("session_active").apply()
                    navigate(Screen.Login)
                }
            )
        }

        Screen.Login -> {
            val vm: LoginViewModel = viewModel(factory = vmFactory { LoginViewModel(container.userRepository) })
            LoginScreen(
                viewModel = vm,
                onLoggedIn = { name ->
                    loggedInUser = name
                    navigate(Screen.Dashboard)
                }
            )
        }

        Screen.Dashboard -> {
            val vm: DashboardViewModel = viewModel(
                factory = vmFactory {
                    DashboardViewModel(
                        container.saleRepository,
                        container.purchaseRepository,
                        container.expenseRepository,
                        container.invoiceRepository
                    )
                }
            )
            DashboardScreen(
                vm,
                screen,
                { navigate(it) },
                { logout() },
                loggedInUser,
                onAccount = { navigate(Screen.Account) }
            )
        }


        Screen.Purchase -> {
            val vm: PurchaseViewModel = viewModel(
                factory = vmFactory {
                    PurchaseViewModel(
                        container.addPurchaseUseCase,
                        container.purchaseRepository,
                        container.saleRepository,
                        container.invoiceRepository
                    )
                }
            )
            drafts.SaveableStateProvider(screen.label) {
                PurchaseScreen(vm, screen, { navigate(it) }, { logout() }, onAccount = { navigate(Screen.Account) })
            }
        }

        Screen.Expense -> {
            val vm: ExpenseViewModel = viewModel(
                factory = vmFactory { ExpenseViewModel(container.addExpenseUseCase, container.expenseRepository) }
            )
            drafts.SaveableStateProvider(screen.label) {
                ExpenseScreen(vm, screen, { navigate(it) }, { logout() }, onAccount = { navigate(Screen.Account) })
            }
        }

        Screen.Ledger -> com.example.secureapp.presentation.ui.LedgerScreen(
            billing, { navigate(it) }, { logout() }
        )

        Screen.Invoice -> {
            drafts.SaveableStateProvider(screen.label) {
                InvoiceScreen(
                    billing,
                    screen,
                    { navigate(it) },
                    { logout() },
                    onPrint = { inv ->
                        invoiceToPrintId = inv.id
                        navigate(Screen.InvoicePrint)
                    },
                    onAccount = { navigate(Screen.Account) }
                )
            }
        }

        Screen.Stock -> {
            val vm: StockViewModel = viewModel(
                factory = vmFactory {
                    StockViewModel(
                        container.saleRepository,
                        container.purchaseRepository,
                        container.invoiceRepository
                    )
                }
            )
            StockScreen(vm, screen, { navigate(it) }, { logout() }, onAccount = { navigate(Screen.Account) })
        }

        Screen.InvoicePrint -> {
            // Re-load by id so rotation (which drops the in-memory object) works.
            var loaded by remember(invoiceToPrintId) { mutableStateOf<Invoice?>(null) }
            LaunchedEffect(invoiceToPrintId) {
                loaded = if (invoiceToPrintId > 0) {
                    container.invoiceRepository.getById(invoiceToPrintId)
                } else {
                    null
                }
                if (loaded == null) navigate(Screen.Invoice)
            }
            val inv = loaded
            if (inv != null) {
                InvoicePrintScreen(
                    invoice = inv,
                    onBack = { navigate(Screen.Invoice) }
                )
            }
        }

        Screen.Report -> {
            val vm: ReportViewModel = viewModel(
                factory = vmFactory {
                    ReportViewModel(
                        container.getReportUseCase,
                        container.saleRepository,
                        container.purchaseRepository,
                        container.expenseRepository,
                        container.invoiceRepository,
                        container.appContext
                    )
                }
            )
            ReportScreen(vm, screen, { navigate(it) }, { logout() }, onAccount = { navigate(Screen.Account) })
        }

        Screen.Account -> {
            val vm: AccountViewModel = viewModel(
                factory = vmFactory {
                    AccountViewModel(
                        container.userRepository,
                        loggedInUser,
                        container.backupManager,
                        container.appContext
                    )
                }
            )
            AccountScreen(
                vm,
                screen,
                { navigate(it) },
                { logout() },
                onCredentialsChanged = { newName ->
                    // Stay logged in under the new username after a successful rename.
                    newName?.let { loggedInUser = it }
                }
            )
        }
    }
}
