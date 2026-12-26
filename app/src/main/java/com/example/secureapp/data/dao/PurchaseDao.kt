package com.example.secureapp.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.example.secureapp.data.entity.Purchase
import kotlinx.coroutines.flow.Flow

@Dao
interface PurchaseDao {

    @Insert
    suspend fun insert(purchase: Purchase)

    @Insert
    suspend fun insertAll(purchases: List<Purchase>)

    @Query("SELECT * FROM purchases ORDER BY date DESC, id DESC")
    fun observeAll(): Flow<List<Purchase>>

    @Query("DELETE FROM purchases WHERE id = :id")
    suspend fun deleteById(id: Int)

    @Query("DELETE FROM purchases")
    suspend fun deleteAll()
}
