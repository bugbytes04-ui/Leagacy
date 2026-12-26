import com.example.secureapp.data.entity.Invoice
import com.example.secureapp.data.entity.Purchase
import com.example.secureapp.data.entity.Sale
import com.example.secureapp.domain.model.*
import kotlin.math.abs

// Run as a JVM main with the app's entity and domain classes. Test invoices
// use the real line codec with plaintext in place of device-backed encryption.
fun main() {
    fun expect(actual: Double?, expected: Double) {
        check(actual != null && abs(actual - expected) < 0.00001) {
            "Expected $expected, received $actual"
        }
    }
    val first = "2026-12-15"
    val second = "2026-12-16"
    val third = "2026-12-17"
    val stock = Purchase(1, "Shirt", "M", 1000.0, 10, 1000.0, 9000.0, first, "ABC")
    val line = InvoiceLine(stockLabel("shirt", "ABC", "M"), 2, 1500.0, 300.0, 2700.0)
    val bill = Invoice(1, "Buyer", "", second, 270.0, 18.0, 2867.0, false,
        LineCodec.encode(listOf(line)), roundOff = -0.4)
    fun ledger(
        purchases: List<Purchase> = listOf(stock),
        invoices: List<Invoice> = listOf(bill),
        sales: List<Sale> = emptyList()
    ) = inventoryLedger(sales, purchases, invoices) { LineCodec.decode(it.linesEncrypted) }

    val original = ledger()
    val day = original.period(second, second)
    check(original.stock.single().inStock == 8)
    expect(original.stock.single().value, 7200.0)
    expect(day.billed, 2867.0)
    expect(day.gst, 437.4)
    expect(day.cost, 1800.0)
    expect(day.profit(100.0), 529.6)
    expect(original.day(first).profit(0.0), 0.0)
    expect(ledger(invoices = listOf(bill.copy(paid = true))).day(second).profit(100.0), 529.6)
    expect(ledger(invoices = emptyList()).stock.single().value, 9000.0)

    val restock = stock.copy(date = third, quantity = 2, purchaseRate = 1400.0,
        discount = 0.0, totalAmount = 2800.0)
    val later = ledger(listOf(restock, stock))
    expect(later.stock.single().value, 10000.0)
    expect(later.stock.single().avgCost, 1000.0)
    expect(later.day(second).profit(100.0), 529.6)
    val oldSale = Sale(1, "Shirt", "M", 1500.0, 1, 0.0, 1500.0, third, "ABC")
    val combined = ledger(listOf(restock, stock), sales = listOf(oldSale))
    expect(combined.stock.single().value, 9000.0)
    expect(combined.period(first, third).profit(100.0), 1029.6)
    expect(combined.day(third).profit(0.0), 500.0)

    val plain = bill.copy(linesEncrypted = LineCodec.encode(listOf(line.copy(product = "shirt"))))
    expect(ledger(invoices = listOf(plain)).stock.single().value, 7200.0)
    val ambiguous = ledger(listOf(stock, stock.copy(size = "L")), listOf(plain))
    check(ambiguous.day(second).profit(0.0) == null && ambiguous.stock.all { it.sold == 0 })
    check(ledger(purchases = emptyList()).day(second).profit(0.0) == null)
    check(ledger(invoices = listOf(bill.copy(linesEncrypted = ""))).day(second).missingCost)
    val single = bill.copy(
        totalAmount = 1500.0, discount = 0.0, taxPercent = 0.0, roundOff = 0.0,
        linesEncrypted = LineCodec.encode(listOf(line.copy(quantity = 1, discount = 0.0, total = 1500.0)))
    )
    val one = ledger(invoices = listOf(single))
    expect(one.day(second).billed, 1500.0)
    expect(one.day(second).profit(0.0), 600.0)
    expect(one.day(second).profit(800.0), -200.0)
    expect(one.stock.single().value, 8100.0)
    val lastUnit = stock.copy(quantity = 1, discount = 100.0, totalAmount = 900.0)
    val loss = single.copy(totalAmount = 750.0, discount = 750.0)
    val soldOut = ledger(listOf(lastUnit), listOf(loss))
    expect(soldOut.stock.single().value, 0.0)
    expect(soldOut.day(second).profit(0.0), -150.0)
    val replenished = ledger(listOf(restock, lastUnit), listOf(loss))
    expect(replenished.stock.single().avgCost, 1400.0)
    expect(replenished.stock.single().value, 2800.0)
    expect(replenished.period(second, third).profit(0.0), -150.0)
    println("Stock and profit checks passed")
}
