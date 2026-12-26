package com.example.secureapp.data.repository

import com.example.secureapp.data.dao.ExpenseDao
import com.example.secureapp.data.entity.Expense
import com.example.secureapp.utils.DateUtils
import kotlinx.coroutines.flow.Flow

class ExpenseRepository(private val dao: ExpenseDao) {

    val expenses: Flow<List<Expense>> = dao.observeAll()

    suspend fun add(title: String, amount: Double, category: String, paymentMethod: String) {
        dao.insert(
            Expense(
                title = title,
                amount = amount,
                category = category,
                paymentMethod = paymentMethod,
                date = DateUtils.today()
            )
        )
    }

    suspend fun delete(id: Int) = dao.deleteById(id)

    suspend fun clear() = dao.deleteAll()
}
