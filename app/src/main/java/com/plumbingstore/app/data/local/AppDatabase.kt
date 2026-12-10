package com.plumbingstore.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        CompanyEntity::class,
        ProductEntity::class,
        InvoiceEntity::class,
        InvoiceItemEntity::class,
        CatalogEntity::class,
        CatalogFileEntity::class,
        ContactEntity::class
    ],
    version = 4,
    exportSchema = false
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun companyDao(): CompanyDao
    abstract fun productDao(): ProductDao
    abstract fun invoiceDao(): InvoiceDao
    abstract fun catalogDao(): CatalogDao
    abstract fun contactDao(): ContactDao

    companion object {
        const val DATABASE_NAME = "plumbing_store_v1.db"

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE products ADD COLUMN category TEXT DEFAULT NULL")
                db.execSQL("ALTER TABLE invoices ADD COLUMN customerAddress TEXT DEFAULT NULL")
                db.execSQL("ALTER TABLE invoices ADD COLUMN globalCompanyName TEXT DEFAULT NULL")
                db.execSQL("ALTER TABLE invoices ADD COLUMN paidAmount TEXT NOT NULL DEFAULT '0'")
                db.execSQL("ALTER TABLE invoice_items ADD COLUMN entryType TEXT NOT NULL DEFAULT 'INVOICE'")
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS contacts (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        name TEXT NOT NULL,
                        phone TEXT NOT NULL,
                        email TEXT DEFAULT NULL,
                        address TEXT DEFAULT NULL,
                        notes TEXT DEFAULT NULL,
                        role TEXT NOT NULL DEFAULT 'CUSTOMER',
                        createdAt INTEGER NOT NULL DEFAULT 0
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_contacts_role ON contacts(role)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_contacts_name ON contacts(name)")
            }
        }

        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    DATABASE_NAME
                )
                    .addMigrations(MIGRATION_2_3, MIGRATION_3_4)
                    .build()
                    .also { INSTANCE = it }
            }
        }

        fun closeAndReset() {
            synchronized(this) {
                INSTANCE?.close()
                INSTANCE = null
            }
        }
    }
}
