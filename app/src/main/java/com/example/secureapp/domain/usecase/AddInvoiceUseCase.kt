package com.example.secureapp.domain.usecase

import com.example.secureapp.domain.model.StoreDetails
import com.example.secureapp.domain.model.withPayment
import com.example.secureapp.domain.model.paise
import com.example.secureapp.data.entity.Invoice
import com.example.secureapp.data.repository.InvoiceRepository
import com.example.secureapp.domain.model.InvoiceLine
import com.example.secureapp.domain.model.LineCodec
import com.example.secureapp.utils.DateUtils
import com.example.secureapp.utils.EncryptionUtil

class AddInvoiceUseCase(private val repository: InvoiceRepository) {

    suspend operator fun invoke(
        customerName: String,
        customerPhone: String,
        discount: Double,
        taxPercent: Double,
        totalAmount: Double,
        lines: List<InvoiceLine>,
        store: StoreDetails,
        paymentMethod: String = "Cash",
        roundOff: Double = 0.0
    ) {
        val payload = EncryptionUtil.encrypt(LineCodec.encode(lines, com.example.secureapp.data.StoreProfile.json(store).toString()))
        val invoice = Invoice(
                customerName = customerName,
                customerPhone = customerPhone,
                date = DateUtils.today(),
                discount = discount,
                taxPercent = taxPercent,
                totalAmount = totalAmount,
                paid = totalAmount == 0.0,
                linesEncrypted = payload,
                sellerGstin = store.gstin,
                paymentMethod = paymentMethod,
                roundOff = roundOff
            )
        repository.add(
            if (paymentMethod == "Credit" || invoice.paid) invoice
            else invoice.withPayment(invoice.date, paymentMethod, totalAmount.paise())
        )
    }
}
