package com.example.secureapp.data.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "purchases")
data class Purchase(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val itemName: String,
    val size: String,
    val purchaseRate: Double,
    val quantity: Int,
    val discount: Double,
    val totalAmount: Double,
    val date: String,
    /** Brand of the garment (Levi's, Raymonds, …); blank when unbranded. */
    val brand: String = "",
    val paymentMethod: String = ""
)
