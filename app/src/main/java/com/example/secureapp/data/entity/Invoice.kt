package com.example.secureapp.data.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "invoices")
data class Invoice(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val customerName: String,
    val customerPhone: String,
    val date: String,
    val discount: Double,
    val taxPercent: Double,
    val totalAmount: Double,
    val paid: Boolean,
    /** AES-256 encrypted, Base64 "iv:ct" payload holding all line items. */
    val linesEncrypted: String,
    /** Seller GSTIN (15 chars, e.g. 22AAAAA0000A1Z5). Empty when not supplied. */
    val sellerGstin: String = "",
    /** Cash / UPI / Card / Credit */
    val paymentMethod: String = "Cash",
    /** Round-off adjustment (total rounded to nearest ₹; typically −0.50..+0.50). */
    val roundOff: Double = 0.0,
    val receiptLog: String = ""
)
