package com.example.secureapp.presentation.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.secureapp.data.entity.Expense
import com.example.secureapp.data.repository.ExpenseRepository
import com.example.secureapp.domain.usecase.AddExpenseUseCase
import com.example.secureapp.utils.Money
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class ExpenseViewModel(
    private val addExpense: AddExpenseUseCase,
    private val repository: ExpenseRepository
) : ViewModel() {

    val expenses: StateFlow<List<Expense>> = repository.expenses.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList()
    )

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message

    fun add(
        title: String,
        amountText: String,
        category: String,
        paymentMethod: String,
        onAdded: () -> Unit
    ) {
        val amount = amountText.toDoubleOrNull()

        if (title.isBlank()) {
            _message.value = "Expense title is required"
            return
        }
        if (amount == null || !amount.isFinite() || amount <= 0.0) {
            _message.value = "Enter a valid amount"
            return
        }

        viewModelScope.launch {
            addExpense(title.trim(), amount, category.trim().ifBlank { "other" }, paymentMethod)
            _message.value = "Expense recorded (${Money.format(amount)})"
            onAdded()
        }
    }

    /** Removes a recorded expense. */
    fun delete(expense: Expense) {
        viewModelScope.launch {
            repository.delete(expense.id)
            _message.value = "Expense deleted"
        }
    }

    fun clearMessage() {
        _message.value = null
    }
}
