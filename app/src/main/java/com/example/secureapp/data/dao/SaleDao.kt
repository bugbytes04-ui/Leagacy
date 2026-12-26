package com.example.secureapp.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.example.secureapp.data.entity.Sale
import kotlinx.coroutines.flow.Flow

@Dao
interface SaleDao {

    @Insert
    suspend fun insert(sale: Sale)

    @Insert
    suspend fun insertAll(sales: List<Sale>)

    @Query("SELECT * FROM sales ORDER BY date DESC, id DESC")
    fun observeAll(): Flow<List<Sale>>

    @Query("DELETE FROM sales WHERE id = :id")
    suspend fun deleteById(id: Int)

    @Query("DELETE FROM sales")
    suspend fun deleteAll()
}
