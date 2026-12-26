package com.example.secureapp.data.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "sales")
data class Sale(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val itemName: String,
    val size: String,
    val saleRate: Double,
    val quantity: Int,
    val discount: Double,
    val totalAmount: Double,
    val date: String,
    /** Brand of the garment (Levi's, Raymonds, …); blank when unbranded. */
    val brand: String = ""
)
