package com.example.secureapp.domain.usecase

import com.example.secureapp.data.repository.PurchaseRepository

class AddPurchaseUseCase(private val repository: PurchaseRepository) {

    suspend operator fun invoke(
        itemName: String,
        size: String,
        purchaseRate: Double,
        quantity: Int,
        discount: Double,
        brand: String = "",
        paymentMethod: String
    ) {
        repository.add(itemName, size, purchaseRate, quantity, discount, brand, paymentMethod)
    }
}
