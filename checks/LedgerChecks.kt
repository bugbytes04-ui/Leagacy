import com.example.secureapp.data.entity.*
import com.example.secureapp.domain.model.*
import com.example.secureapp.utils.InvoiceHtml

fun main() {
    val bill = Invoice(3, "Ajay", "9000000000", "2026-12-15", 0.0, 0.0, 1500.0,
        false, "", paymentMethod = "Credit")
    val day = "2026-12-16"
    val cash = bill.withPayment(day, "Cash", 50000L)
    check(cash.duePaise == 100000L && cash.status == "PARTIAL")
    val html = InvoiceHtml.build(cash, listOf(InvoiceLine("Shirt", 1, 1500.0, 0.0, 1500.0)), StoreDetails())
    check("PARTIAL" in html && "500.00" in html && "1,000.00" in html)
    val paid = cash.withPayment("2026-12-17", "UPI", 100000L)
    check(paid.paid && paid.duePaise == 0L && paid.paymentSummary() == "Cash + UPI")
    check(paid.receipts().first().date == day)
    check(runCatching { paid.withPayment(day, "Cash", 1L) }.isFailure)
    check(runCatching { cash.withPayment(day, "UPI", 100001L) }.isFailure)
    check(runCatching { cash.withPayment(day, "Cash", -1L) }.isFailure)
    check(runCatching { cash.withPayment(day, "Credit", 100L) }.isFailure)
    check(parsePayment("0.01") == 1L && parsePayment("1.005") == null && parsePayment("0") == null)
    check(bill.customerKey == bill.copy(customerName = "Ajay Kumar").customerKey)
    check(bill.customerKey != bill.copy(customerPhone = "9000000001").customerKey)
    val outgoing = Expense(1, "Freight", 50.25, "", day, "Cash")
    val purchase = Purchase(1, "Shirt", "M", 750.0, 1, 0.0, 750.0, day, "Brand", "UPI")
    fun net(invoice: Invoice, method: String) =
        accountEntries(method, listOf(invoice), listOf(purchase), listOf(outgoing)).sumOf { it.amount }
    check(net(paid, "Cash") == 44975L && net(paid, "UPI") == 25000L)
    val reversed = paid.reversePayments("2026-12-18")
    check(reversed.duePaise == 150000L && !reversed.paid && reversed.receipts().size == 4)
    check(net(reversed, "Cash") == -5025L && net(reversed, "UPI") == -75000L)
    val legacy = bill.copy(paid = true, paymentMethod = "Cash")
    check(legacy.duePaise == 0L && net(legacy, "Cash") == 144975L)
    check(net(bill.copy(paid = true), "Cash") == -5025L)
    check(bill.copy(paymentMethod = "UPI").receivedPaise == 0L)
    println("Ledger checks passed")
}
