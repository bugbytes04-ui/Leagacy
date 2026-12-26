package com.example.secureapp.data.repository

import com.example.secureapp.data.dao.PurchaseDao
import com.example.secureapp.data.entity.Purchase
import com.example.secureapp.utils.DateUtils
import kotlinx.coroutines.flow.Flow

class PurchaseRepository(private val dao: PurchaseDao) {

    val purchases: Flow<List<Purchase>> = dao.observeAll()

    suspend fun add(
        itemName: String,
        size: String,
        purchaseRate: Double,
        quantity: Int,
        discount: Double,
        brand: String = "",
        paymentMethod: String
    ) {
        val total = purchaseRate * quantity - discount
        dao.insert(
            Purchase(
                itemName = itemName,
                size = size,
                purchaseRate = purchaseRate,
                quantity = quantity,
                discount = discount,
                totalAmount = total,
                paymentMethod = paymentMethod,
                date = DateUtils.today(),
                brand = brand
            )
        )
    }

    suspend fun delete(id: Int) = dao.deleteById(id)

    suspend fun clear() = dao.deleteAll()
}
