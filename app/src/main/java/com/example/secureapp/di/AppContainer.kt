package com.example.secureapp.di

import android.content.Context
import com.example.secureapp.data.backup.BackupManager
import com.example.secureapp.data.database.AppDatabase
import com.example.secureapp.data.repository.ExpenseRepository
import com.example.secureapp.data.repository.InvoiceRepository
import com.example.secureapp.data.repository.PurchaseRepository
import com.example.secureapp.data.repository.SaleRepository
import com.example.secureapp.data.repository.UserRepository
import com.example.secureapp.domain.usecase.AddExpenseUseCase
import com.example.secureapp.domain.usecase.AddInvoiceUseCase
import com.example.secureapp.domain.usecase.AddPurchaseUseCase
import com.example.secureapp.domain.usecase.GetReportUseCase

/**
 * Manual dependency container (poor-man's DI). One instance lives for the
 * whole process, created in [com.example.secureapp.MainActivity].
 */
class AppContainer(context: Context) {

    val appContext: Context = context.applicationContext

    private val database = AppDatabase.get(appContext)

    // Repositories
    val userRepository = UserRepository(database.userDao())
    val saleRepository = SaleRepository(database.saleDao())
    val purchaseRepository = PurchaseRepository(database.purchaseDao())
    val expenseRepository = ExpenseRepository(database.expenseDao())
    val invoiceRepository = InvoiceRepository(database.invoiceDao())

    // Backup / restore
    val backupManager = BackupManager(database)

    // Use cases
    val addPurchaseUseCase = AddPurchaseUseCase(purchaseRepository)
    val addExpenseUseCase = AddExpenseUseCase(expenseRepository)
    val addInvoiceUseCase = AddInvoiceUseCase(invoiceRepository)
    val getReportUseCase = GetReportUseCase(saleRepository, expenseRepository, invoiceRepository, purchaseRepository)
}
