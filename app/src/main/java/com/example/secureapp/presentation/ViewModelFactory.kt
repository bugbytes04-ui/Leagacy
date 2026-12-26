package com.example.secureapp.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider

/** Tiny factory helper so screens can build ViewModels without Hilt. */
inline fun <VM : ViewModel> vmFactory(crossinline producer: () -> VM): ViewModelProvider.Factory =
    object : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = producer() as T
    }
