package com.example.secureapp.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.example.secureapp.data.entity.Invoice
import kotlinx.coroutines.flow.Flow

@Dao
interface InvoiceDao {

    @Insert
    suspend fun insert(invoice: Invoice)

    @Insert
    suspend fun insertAll(invoices: List<Invoice>)

    @Query("SELECT * FROM invoices WHERE id = :id LIMIT 1")
    suspend fun getById(id: Int): Invoice?

    @Query("SELECT * FROM invoices ORDER BY date DESC, id DESC")
    fun observeAll(): Flow<List<Invoice>>

    @Query("""UPDATE invoices SET paid = :paid, receiptLog = :log
        WHERE id = :id AND receiptLog = :previous AND paid = :wasPaid AND linesEncrypted = :payload""")
    suspend fun recordPayment(id: Int, previous: String, wasPaid: Boolean, payload: String, log: String, paid: Boolean): Int

    @Query("DELETE FROM invoices WHERE id = :id")
    suspend fun deleteById(id: Int)

    @Query("DELETE FROM invoices")
    suspend fun deleteAll()
}
