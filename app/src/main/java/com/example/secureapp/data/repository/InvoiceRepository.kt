package com.example.secureapp.data.repository

import com.example.secureapp.data.dao.InvoiceDao
import com.example.secureapp.data.entity.Invoice
import kotlinx.coroutines.flow.Flow

class InvoiceRepository(private val dao: InvoiceDao) {

    val invoices: Flow<List<Invoice>> = dao.observeAll()

    suspend fun add(invoice: Invoice) = dao.insert(invoice)

    suspend fun getById(id: Int): Invoice? = dao.getById(id)

    suspend fun recordPayment(original: Invoice, updated: Invoice): Boolean =
        dao.recordPayment(original.id, original.receiptLog, original.paid, original.linesEncrypted,
            updated.receiptLog, updated.paid) == 1

    suspend fun delete(id: Int) = dao.deleteById(id)
}
