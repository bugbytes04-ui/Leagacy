package com.example.secureapp.data.repository

import com.example.secureapp.data.dao.SaleDao
import com.example.secureapp.data.entity.Sale
import com.example.secureapp.utils.DateUtils
import kotlinx.coroutines.flow.Flow

class SaleRepository(private val dao: SaleDao) {

    val sales: Flow<List<Sale>> = dao.observeAll()

    suspend fun add(
        itemName: String,
        size: String,
        saleRate: Double,
        quantity: Int,
        discount: Double,
        brand: String = ""
    ) {
        val total = saleRate * quantity - discount
        dao.insert(
            Sale(
                itemName = itemName,
                size = size,
                saleRate = saleRate,
                quantity = quantity,
                discount = discount,
                totalAmount = total,
                date = DateUtils.today(),
                brand = brand
            )
        )
    }

    suspend fun delete(id: Int) = dao.deleteById(id)

    suspend fun clear() = dao.deleteAll()
}
