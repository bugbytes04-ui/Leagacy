package com.example.secureapp.data.backup

import android.content.Context
import com.example.secureapp.data.StoreProfile
import android.net.Uri
import com.example.secureapp.data.database.AppDatabase
import com.example.secureapp.data.entity.Expense
import com.example.secureapp.data.entity.Invoice
import com.example.secureapp.data.entity.Purchase
import com.example.secureapp.data.entity.Sale
import com.example.secureapp.data.entity.User
import com.example.secureapp.domain.model.InvoiceLine
import com.example.secureapp.domain.model.LineCodec
import com.example.secureapp.utils.EncryptionUtil
import androidx.room.withTransaction
import kotlinx.coroutines.flow.first
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException

/**
 * Full data backup / restore as a single JSON file (Storage Access Framework).
 *
 * The AES key lives in the device Keystore and never leaves it, so encrypted
 * payloads are NOT portable. At export time invoice lines and passwords are
 * decrypted into the file; at import time they are re-encrypted with the
 * LOCAL key. The backup file therefore contains secrets in clear text —
 * the user must store it safely (this is the only way cross-device restore
 * can work with Keystore-backed encryption).
 */
class BackupManager(private val database: AppDatabase) {

    companion object {
        const val FORMAT = 1
        private const val APP_TAG = "LegacyBillingIndia"
    }

    /** Writes every table to [uri] as pretty-printed JSON. */
    suspend fun exportTo(context: Context, uri: Uri) {
        val sales = database.saleDao().observeAll().first()
        val purchases = database.purchaseDao().observeAll().first()
        val expenses = database.expenseDao().observeAll().first()
        val invoices = database.invoiceDao().observeAll().first()
        val users = database.userDao().findAll()

        val root = JSONObject().apply {
            put("app", APP_TAG)
            put("store", StoreProfile.json(StoreProfile.load(context)))
            put("format", FORMAT)
            put("exportedAt", System.currentTimeMillis())
            put("sales", JSONArray().also { arr -> sales.forEach { arr.put(saleJson(it)) } })
            put("purchases", JSONArray().also { arr -> purchases.forEach { arr.put(purchaseJson(it)) } })
            put("expenses", JSONArray().also { arr -> expenses.forEach { arr.put(expenseJson(it)) } })
            put("invoices", JSONArray().also { arr -> invoices.forEach { arr.put(invoiceJson(it)) } })
            put("users", JSONArray().also { arr -> users.forEach { arr.put(userJson(it)) } })
        }

        val stream = context.contentResolver.openOutputStream(uri)
            ?: throw IOException("Could not open the selected file for writing")
        stream.use { it.write(root.toString(2).toByteArray(Charsets.UTF_8)) }
    }

    /**
     * Replaces ALL local data with the contents of [uri] (single transaction,
     * so a bad file can never leave the database half-wiped).
     */
    suspend fun importFrom(context: Context, uri: Uri) {
        val text = context.contentResolver.openInputStream(uri)
            ?.use { it.readBytes().toString(Charsets.UTF_8) }
            ?: throw IOException("Could not read the selected file")

        val root = try {
            JSONObject(text)
        } catch (e: Exception) {
            throw IllegalArgumentException("Not a valid Legacy backup file")
        }
        if (root.optString("app") != APP_TAG) {
            throw IllegalArgumentException("Not a valid Legacy backup file")
        }
        if (root.optInt("format", -1) != FORMAT) {
            throw IllegalArgumentException("Unsupported backup format")
        }

        val sales = parseSales(root.optJSONArray("sales"))
        val purchases = parsePurchases(root.optJSONArray("purchases"))
        val expenses = parseExpenses(root.optJSONArray("expenses"))
        val invoices = parseInvoices(root.optJSONArray("invoices"))
        val users = parseUsers(root.optJSONArray("users"))

        database.withTransaction {
            database.saleDao().deleteAll()
            database.saleDao().insertAll(sales)
            database.purchaseDao().deleteAll()
            database.purchaseDao().insertAll(purchases)
            database.expenseDao().deleteAll()
            database.expenseDao().insertAll(expenses)
            database.invoiceDao().deleteAll()
            database.invoiceDao().insertAll(invoices)
            // Never wipe the users table from a backup — keep the local
            // credentials so the restore can't lock the owner out.
            if (users.isNotEmpty()) {
                database.userDao().insertAll(users)
            }
        }
        root.optJSONObject("store")?.let { StoreProfile.save(context, StoreProfile.parse(it)) }
    }

    // ---- export helpers ----

    private fun saleJson(s: Sale) = JSONObject().apply {
        put("id", s.id); put("itemName", s.itemName); put("brand", s.brand)
        put("size", s.size); put("saleRate", s.saleRate); put("quantity", s.quantity)
        put("discount", s.discount); put("totalAmount", s.totalAmount); put("date", s.date)
    }

    private fun purchaseJson(p: Purchase) = JSONObject().apply {
        put("id", p.id); put("itemName", p.itemName); put("brand", p.brand)
        put("size", p.size); put("purchaseRate", p.purchaseRate); put("quantity", p.quantity)
        put("discount", p.discount); put("totalAmount", p.totalAmount); put("date", p.date); put("paymentMethod", p.paymentMethod)
    }

    private fun expenseJson(e: Expense) = JSONObject().apply {
        put("id", e.id); put("title", e.title); put("amount", e.amount)
        put("category", e.category); put("date", e.date); put("paymentMethod", e.paymentMethod)
    }

    private fun invoiceJson(inv: Invoice) = JSONObject().apply {
        put("id", inv.id); put("customerName", inv.customerName)
        put("customerPhone", inv.customerPhone); put("date", inv.date)
        put("discount", inv.discount); put("taxPercent", inv.taxPercent)
        put("totalAmount", inv.totalAmount); put("paid", inv.paid)
        put("sellerGstin", inv.sellerGstin); put("paymentMethod", inv.paymentMethod)
        put("roundOff", inv.roundOff); put("receiptLog", inv.receiptLog)
        val lines = try {
            val payload = EncryptionUtil.decrypt(inv.linesEncrypted)
            LineCodec.storeJson(payload)?.let { put("store", JSONObject(it)) }
            LineCodec.decode(payload)
        } catch (e: Exception) {
            emptyList<InvoiceLine>()
        }
        put("lines", JSONArray().also { arr ->
            lines.forEach { line ->
                arr.put(JSONObject().apply {
                    put("product", line.product); put("quantity", line.quantity)
                    put("unitPrice", line.unitPrice); put("discount", line.discount)
                    put("total", line.total)
                })
            }
        })
    }

    private fun userJson(u: User) = JSONObject().apply {
        put("username", u.username)
        put("password", try {
            EncryptionUtil.decrypt(u.passwordEncrypted)
        } catch (e: Exception) {
            ""
        })
    }

    // ---- import helpers ----

    private fun parseSales(arr: JSONArray?): List<Sale> {
        if (arr == null) return emptyList()
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            Sale(
                id = o.optInt("id"),
                itemName = o.optString("itemName"),
                size = o.optString("size"),
                saleRate = o.optDouble("saleRate", 0.0),
                quantity = o.optInt("quantity"),
                discount = o.optDouble("discount", 0.0),
                totalAmount = o.optDouble("totalAmount", 0.0),
                date = o.optString("date"),
                brand = o.optString("brand")
            )
        }
    }

    private fun parsePurchases(arr: JSONArray?): List<Purchase> {
        if (arr == null) return emptyList()
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            Purchase(
                id = o.optInt("id"),
                itemName = o.optString("itemName"),
                size = o.optString("size"),
                paymentMethod = o.optString("paymentMethod"),
                purchaseRate = o.optDouble("purchaseRate", 0.0),
                quantity = o.optInt("quantity"),
                discount = o.optDouble("discount", 0.0),
                totalAmount = o.optDouble("totalAmount", 0.0),
                date = o.optString("date"),
                brand = o.optString("brand")
            )
        }
    }

    private fun parseExpenses(arr: JSONArray?): List<Expense> {
        if (arr == null) return emptyList()
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            Expense(
                id = o.optInt("id"),
                title = o.optString("title"),
                amount = o.optDouble("amount", 0.0),
                paymentMethod = o.optString("paymentMethod"),
                category = o.optString("category"),
                date = o.optString("date")
            )
        }
    }

    private fun parseInvoices(arr: JSONArray?): List<Invoice> {
        if (arr == null) return emptyList()
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val linesArr = o.optJSONArray("lines")
            val lines = if (linesArr == null) emptyList() else {
                (0 until linesArr.length()).mapNotNull { j ->
                    val lo = linesArr.optJSONObject(j) ?: return@mapNotNull null
                    InvoiceLine(
                        product = lo.optString("product"),
                        quantity = lo.optInt("quantity"),
                        unitPrice = lo.optDouble("unitPrice", 0.0),
                        discount = lo.optDouble("discount", 0.0),
                        total = lo.optDouble("total", 0.0)
                    )
                }
            }
            Invoice(
                id = o.optInt("id"),
                customerName = o.optString("customerName"),
                customerPhone = o.optString("customerPhone"),
                date = o.optString("date"),
                discount = o.optDouble("discount", 0.0),
                taxPercent = o.optDouble("taxPercent", 0.0),
                totalAmount = o.optDouble("totalAmount", 0.0),
                paid = o.optBoolean("paid", false),
                // Re-encrypt with THIS device's Keystore key.
                linesEncrypted = EncryptionUtil.encrypt(LineCodec.encode(lines, o.optJSONObject("store")?.toString())),
                sellerGstin = o.optString("sellerGstin"),
                paymentMethod = o.optString("paymentMethod").ifBlank { "Cash" },
                roundOff = o.optDouble("roundOff", 0.0),
                receiptLog = o.optString("receiptLog")
            )
        }
    }

    private fun parseUsers(arr: JSONArray?): List<User> {
        if (arr == null) return emptyList()
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val username = o.optString("username")
            val password = o.optString("password")
            if (username.isBlank() || password.isBlank()) return@mapNotNull null
            User(username, EncryptionUtil.encrypt(password))
        }
    }
}
