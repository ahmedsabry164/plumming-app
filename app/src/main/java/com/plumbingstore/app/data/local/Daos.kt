package com.plumbingstore.app.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface CompanyDao {
    @Query("SELECT * FROM companies ORDER BY name ASC")
    fun observeAll(): Flow<List<CompanyEntity>>

    @Query("SELECT * FROM companies")
    suspend fun getAllOnce(): List<CompanyEntity>

    @Query("SELECT * FROM companies WHERE LOWER(name) = LOWER(:name) LIMIT 1")
    suspend fun findByName(name: String): CompanyEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(company: CompanyEntity): Long

    @Delete
    suspend fun delete(company: CompanyEntity)
}

@Dao
interface ProductDao {
    @Query("SELECT * FROM products ORDER BY updatedAt DESC, id DESC")
    fun observeAll(): Flow<List<ProductEntity>>

    @Query("SELECT COUNT(*) FROM products")
    fun observeCount(): Flow<Int>

    @Query("SELECT * FROM products WHERE id = :id LIMIT 1")
    fun observeById(id: Long): Flow<ProductEntity?>

    @Query("SELECT * FROM products")
    suspend fun getAllOnce(): List<ProductEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(product: ProductEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(products: List<ProductEntity>)

    @Update
    suspend fun updateAll(products: List<ProductEntity>)

    @Delete
    suspend fun delete(product: ProductEntity)
}

@Dao
interface InvoiceDao {
    @Transaction
    @Query("SELECT * FROM invoices ORDER BY createdAt DESC")
    fun observeAllWithItems(): Flow<List<InvoiceWithItems>>

    @Query("SELECT COUNT(*) FROM invoices")
    fun observeCount(): Flow<Int>

    @Insert
    suspend fun insertInvoice(invoice: InvoiceEntity): Long

    @Update
    suspend fun updateInvoice(invoice: InvoiceEntity)

    @Insert
    suspend fun insertItems(items: List<InvoiceItemEntity>)

    @Query("DELETE FROM invoice_items WHERE invoiceId = :invoiceId")
    suspend fun deleteItemsForInvoice(invoiceId: Long)

    @Delete
    suspend fun deleteInvoice(invoice: InvoiceEntity)
}

@Dao
interface CatalogDao {
    @Transaction
    @Query("SELECT * FROM catalogs ORDER BY createdAt DESC")
    fun observeAllWithFiles(): Flow<List<CatalogWithFiles>>

    @Query("SELECT COUNT(*) FROM catalogs")
    fun observeCount(): Flow<Int>

    @Insert
    suspend fun insertCatalog(catalog: CatalogEntity): Long

    @Insert
    suspend fun insertFiles(files: List<CatalogFileEntity>)

    @Query("SELECT COALESCE(MAX(sortOrder), -1) FROM catalog_files WHERE catalogId = :catalogId")
    suspend fun getMaxSortOrder(catalogId: Long): Int

    @Delete
    suspend fun deleteCatalog(catalog: CatalogEntity)
}

@Dao
interface ContactDao {
    @Query("SELECT * FROM contacts ORDER BY name COLLATE NOCASE ASC")
    fun observeAll(): Flow<List<ContactEntity>>

    @Query("SELECT * FROM contacts WHERE role = :role ORDER BY name COLLATE NOCASE ASC")
    fun observeByRole(role: String): Flow<List<ContactEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(contact: ContactEntity): Long

    @Delete
    suspend fun delete(contact: ContactEntity)
}
