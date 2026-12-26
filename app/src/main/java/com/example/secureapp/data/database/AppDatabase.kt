package com.example.secureapp.data.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.secureapp.data.dao.ExpenseDao
import com.example.secureapp.data.dao.InvoiceDao
import com.example.secureapp.data.dao.PurchaseDao
import com.example.secureapp.data.dao.SaleDao
import com.example.secureapp.data.dao.UserDao
import com.example.secureapp.data.entity.Expense
import com.example.secureapp.data.entity.Invoice
import com.example.secureapp.data.entity.Purchase
import com.example.secureapp.data.entity.Sale
import com.example.secureapp.data.entity.User

@Database(
    entities = [User::class, Sale::class, Purchase::class, Expense::class, Invoice::class],
    version = 5,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun userDao(): UserDao
    abstract fun saleDao(): SaleDao
    abstract fun purchaseDao(): PurchaseDao
    abstract fun expenseDao(): ExpenseDao
    abstract fun invoiceDao(): InvoiceDao

    companion object {

        /** v1 → v2: Indian billing columns (GSTIN + payment method). */
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL(
                    "ALTER TABLE invoices ADD COLUMN sellerGstin TEXT NOT NULL DEFAULT ''"
                )
                database.execSQL(
                    "ALTER TABLE invoices ADD COLUMN paymentMethod TEXT NOT NULL DEFAULT 'Cash'"
                )
            }
        }

        /** v2 → v3: garment brand on sales & purchases. */
        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL(
                    "ALTER TABLE sales ADD COLUMN brand TEXT NOT NULL DEFAULT ''"
                )
                database.execSQL(
                    "ALTER TABLE purchases ADD COLUMN brand TEXT NOT NULL DEFAULT ''"
                )
            }
        }

        /** v3 → v4: invoice round-off adjustment column. */
        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL(
                    "ALTER TABLE invoices ADD COLUMN roundOff REAL NOT NULL DEFAULT 0"
                )
            }
        }

        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE invoices ADD COLUMN receiptLog TEXT NOT NULL DEFAULT ''")
                database.execSQL("ALTER TABLE purchases ADD COLUMN paymentMethod TEXT NOT NULL DEFAULT ''")
                database.execSQL("ALTER TABLE expenses ADD COLUMN paymentMethod TEXT NOT NULL DEFAULT ''")
            }
        }

        @Volatile
        private var instance: AppDatabase? = null

        fun get(context: Context): AppDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "legacy_billing.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
                    .build()
                    .also { instance = it }
            }
    }
}
