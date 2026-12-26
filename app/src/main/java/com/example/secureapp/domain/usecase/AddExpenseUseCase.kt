package com.example.secureapp.domain.usecase

import com.example.secureapp.data.repository.ExpenseRepository

class AddExpenseUseCase(private val repository: ExpenseRepository) {

    suspend operator fun invoke(title: String, amount: Double, category: String, paymentMethod: String) {
        repository.add(title, amount, category, paymentMethod)
    }
}
