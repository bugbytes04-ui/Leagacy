import com.example.secureapp.data.entity.Invoice
import com.example.secureapp.domain.model.InvoiceLine
import com.example.secureapp.domain.model.LineCodec
import com.example.secureapp.domain.model.StoreDetails
import com.example.secureapp.utils.InvoiceHtml

fun main() {
    val lines = listOf(InvoiceLine("Cotton shirt", 1, 1500.0, 0.0, 1500.0))
    val old = LineCodec.encode(lines)
    check(LineCodec.decode(old) == lines && LineCodec.storeJson(old) == null)
    val snapshot = """{"name":"A & B","address":"Floor 1\nMarket"}"""
    val saved = LineCodec.encode(lines, snapshot)
    check(LineCodec.storeJson(saved) == snapshot)
    check(LineCodec.decode(saved) == lines)
    val invoice = Invoice(2, "Buyer", "9000000000", "2026-12-17", 0.0,
        0.0, 1500.0, true, saved, sellerGstin = "24ABCDE1234F1Z5")
    val store = StoreDetails("A & B", "Floor 1\nMarket", "+91 8000000000",
        "shop@example.org", invoice.sellerGstin)
    val html = InvoiceHtml.build(invoice, lines, store)
    listOf("A &amp; B", "Floor 1<br>Market", store.phone, store.email, store.gstin,
        invoice.customerPhone, "Cotton shirt", "1,500.00").forEach { check(it in html) { it } }
    val blank = InvoiceHtml.build(invoice, lines, StoreDetails())
    listOf("billing@example.com", "98765 43210", "12, Market Road", "Email:", "Phone:")
        .forEach { check(it !in blank) { it } }
    println("Billing details and legacy invoice checks passed")
}
