package com.plumbingstore.app.data.repository

import com.plumbingstore.app.data.local.AppDatabase
import com.plumbingstore.app.data.local.CatalogEntity
import com.plumbingstore.app.data.local.CatalogFileEntity
import com.plumbingstore.app.data.local.CatalogWithFiles
import com.plumbingstore.app.data.local.CompanyEntity
import com.plumbingstore.app.data.local.ContactEntity
import com.plumbingstore.app.data.local.InvoiceEntity
import com.plumbingstore.app.data.local.InvoiceItemEntity
import com.plumbingstore.app.data.local.InvoiceWithItems
import com.plumbingstore.app.data.local.ProductEntity
import com.plumbingstore.app.util.ArabicVoicePlumbingNormalizer
import kotlinx.coroutines.flow.Flow
import java.math.BigDecimal

enum class ImportMode { APPEND_ALL, UPDATE_EXISTING }

data class ImportProductRow(
    val name: String,
    val code: String?,
    val companyName: String?,
    val size: String?,
    val listPrice: BigDecimal,
    val wholesalePrice: BigDecimal?,
    val category: String? = null
)

data class ImportResultSummary(
    val insertedCount: Int,
    val updatedCount: Int,
    val skippedCount: Int
)

class StoreRepository(private val dbProvider: () -> AppDatabase) {

    private val db: AppDatabase
        get() = dbProvider()

    // ==================== Companies ====================

    fun observeAllCompanies(): Flow<List<CompanyEntity>> = db.companyDao().observeAll()

    suspend fun saveCompanyDiscount(
        name: String,
        discountPercent: Double,
        secondDiscountPercent: Double = 0.0,
        existingId: Long = 0L
    ) {
        val trimmed = name.trim()
        val existing = if (existingId == 0L) db.companyDao().findByName(trimmed) else null
        val targetId = if (existingId != 0L) existingId else existing?.id ?: 0L
        db.companyDao().upsert(
            CompanyEntity(
                id = targetId,
                name = trimmed,
                defaultDiscountPercent = discountPercent.coerceIn(0.0, 100.0),
                secondDiscountPercent = secondDiscountPercent.coerceIn(0.0, 100.0),
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun deleteCompany(company: CompanyEntity) {
        db.companyDao().delete(company)
    }

    // ==================== Products ====================

    fun observeAllProducts(): Flow<List<ProductEntity>> = db.productDao().observeAll()

    fun observeProductCount(): Flow<Int> = db.productDao().observeCount()

    fun observeProductById(id: Long): Flow<ProductEntity?> = db.productDao().observeById(id)

    suspend fun saveProduct(
        id: Long = 0L,
        code: String?,
        name: String,
        companyName: String?,
        size: String?,
        listPrice: BigDecimal,
        wholesalePrice: BigDecimal?,
        imagePath: String?,
        category: String? = null
    ): Long {
        val cleanCompany = companyName?.trim()?.ifBlank { null }
        if (!cleanCompany.isNullOrBlank() && db.companyDao().findByName(cleanCompany) == null) {
            db.companyDao().upsert(
                CompanyEntity(
                    name = cleanCompany,
                    defaultDiscountPercent = 0.0,
                    secondDiscountPercent = 0.0
                )
            )
        }

        val entity = ProductEntity(
            id = id,
            code = code?.trim()?.ifBlank { null },
            name = name.trim(),
            normalizedName = ArabicVoicePlumbingNormalizer.normalizeText(name),
            companyName = cleanCompany,
            size = size?.trim()?.ifBlank { null },
            normalizedSize = size?.let { ArabicVoicePlumbingNormalizer.normalizeText(it).ifBlank { null } },
            listPrice = listPrice,
            wholesalePrice = wholesalePrice,
            imagePath = imagePath,
            updatedAt = System.currentTimeMillis(),
            category = category?.trim()?.ifBlank { null }
        )
        return db.productDao().upsert(entity)
    }

    suspend fun deleteProduct(product: ProductEntity) {
        db.productDao().delete(product)
    }

    suspend fun importProducts(
        rows: List<ImportProductRow>,
        mode: ImportMode
    ): ImportResultSummary {
        val now = System.currentTimeMillis()

        val distinctCompanies = rows.mapNotNull { it.companyName?.trim()?.ifBlank { null } }.distinct()
        for (compName in distinctCompanies) {
            if (db.companyDao().findByName(compName) == null) {
                db.companyDao().upsert(
                    CompanyEntity(
                        name = compName,
                        defaultDiscountPercent = 0.0,
                        secondDiscountPercent = 0.0,
                        updatedAt = now
                    )
                )
            }
        }

        if (mode == ImportMode.APPEND_ALL) {
            val toInsert = rows.mapNotNull { row ->
                val cleanName = row.name.trim()
                if (cleanName.isBlank()) return@mapNotNull null
                ProductEntity(
                    code = row.code?.trim()?.ifBlank { null },
                    name = cleanName,
                    normalizedName = ArabicVoicePlumbingNormalizer.normalizeText(cleanName),
                    companyName = row.companyName?.trim()?.ifBlank { null },
                    size = row.size?.trim()?.ifBlank { null },
                    normalizedSize = row.size?.let { ArabicVoicePlumbingNormalizer.normalizeText(it).ifBlank { null } },
                    listPrice = row.listPrice,
                    wholesalePrice = row.wholesalePrice,
                    updatedAt = now,
                    category = row.category?.trim()?.ifBlank { null }
                )
            }
            if (toInsert.isNotEmpty()) db.productDao().insertAll(toInsert)
            return ImportResultSummary(
                insertedCount = toInsert.size,
                updatedCount = 0,
                skippedCount = rows.size - toInsert.size
            )
        }

        val existingList = db.productDao().getAllOnce()
        val byCode = existingList
            .filter { !it.code.isNullOrBlank() }
            .associateBy { it.code!!.trim().lowercase() }
            .toMutableMap()
        val byKey = existingList
            .associateBy { buildMatchKey(it.normalizedName, it.companyName, it.normalizedSize) }
            .toMutableMap()

        val toInsert = mutableListOf<ProductEntity>()
        val toUpdate = mutableListOf<ProductEntity>()
        var skipped = 0

        for (row in rows) {
            val cleanName = row.name.trim()
            if (cleanName.isBlank()) {
                skipped++
                continue
            }
            val normName = ArabicVoicePlumbingNormalizer.normalizeText(cleanName)
            val normSize = row.size?.let { ArabicVoicePlumbingNormalizer.normalizeText(it).ifBlank { null } }
            val cleanCode = row.code?.trim()?.ifBlank { null }
            val cleanCompany = row.companyName?.trim()?.ifBlank { null }
            val key = buildMatchKey(normName, cleanCompany, normSize)

            val matched = cleanCode?.lowercase()?.let { byCode[it] } ?: byKey[key]
            if (matched != null) {
                val updated = matched.copy(
                    code = cleanCode ?: matched.code,
                    name = cleanName,
                    normalizedName = normName,
                    companyName = cleanCompany ?: matched.companyName,
                    size = row.size?.trim()?.ifBlank { null } ?: matched.size,
                    normalizedSize = normSize ?: matched.normalizedSize,
                    listPrice = row.listPrice,
                    wholesalePrice = row.wholesalePrice ?: matched.wholesalePrice,
                    updatedAt = now,
                    category = row.category?.trim()?.ifBlank { null } ?: matched.category
                )
                toUpdate.add(updated)
                byKey[key] = updated
                cleanCode?.lowercase()?.let { byCode[it] = updated }
            } else {
                val created = ProductEntity(
                    code = cleanCode,
                    name = cleanName,
                    normalizedName = normName,
                    companyName = cleanCompany,
                    size = row.size?.trim()?.ifBlank { null },
                    normalizedSize = normSize,
                    listPrice = row.listPrice,
                    wholesalePrice = row.wholesalePrice,
                    updatedAt = now,
                    category = row.category?.trim()?.ifBlank { null }
                )
                toInsert.add(created)
                byKey[key] = created
                cleanCode?.lowercase()?.let { byCode[it] = created }
            }
        }

        if (toUpdate.isNotEmpty()) db.productDao().updateAll(toUpdate)
        if (toInsert.isNotEmpty()) db.productDao().insertAll(toInsert)

        return ImportResultSummary(
            insertedCount = toInsert.size,
            updatedCount = toUpdate.size,
            skippedCount = skipped
        )
    }

    private fun buildMatchKey(normName: String, company: String?, normSize: String?): String {
        val c = ArabicVoicePlumbingNormalizer.normalizeText(company)
        val s = normSize.orEmpty()
        return "$normName|$c|$s"
    }

    // ==================== Invoices ====================

    fun observeInvoiceCount(): Flow<Int> = db.invoiceDao().observeCount()

    fun observeAllInvoicesWithItems(): Flow<List<InvoiceWithItems>> = db.invoiceDao().observeAllWithItems()

    suspend fun saveInvoice(
        customerName: String?,
        customerPhone: String?,
        notes: String?,
        items: List<InvoiceItemEntity>
    ): Long {
        val total = items.fold(BigDecimal.ZERO) { acc, item -> acc.add(item.lineTotal) }
        val invoiceId = db.invoiceDao().insertInvoice(
            InvoiceEntity(
                customerName = customerName?.trim()?.ifBlank { null },
                customerPhone = customerPhone?.trim()?.ifBlank { null },
                notes = notes?.trim()?.ifBlank { null },
                totalAmount = total,
                createdAt = System.currentTimeMillis()
            )
        )
        val linkedItems = items.map { it.copy(invoiceId = invoiceId) }
        db.invoiceDao().insertItems(linkedItems)
        return invoiceId
    }

    suspend fun saveOrUpdateInvoiceWithLedger(
        invoice: InvoiceEntity,
        items: List<InvoiceItemEntity>
    ): Long {
        val invoiceId = if (invoice.id > 0L) {
            db.invoiceDao().updateInvoice(invoice)
            db.invoiceDao().deleteItemsForInvoice(invoice.id)
            invoice.id
        } else {
            db.invoiceDao().insertInvoice(invoice)
        }
        if (items.isNotEmpty()) {
            db.invoiceDao().insertItems(items.map { it.copy(id = 0L, invoiceId = invoiceId) })
        }
        return invoiceId
    }

    suspend fun deleteInvoice(invoice: InvoiceEntity) {
        db.invoiceDao().deleteInvoice(invoice)
    }

    // ==================== Catalogs ====================

    fun observeAllCatalogsWithFiles(): Flow<List<CatalogWithFiles>> = db.catalogDao().observeAllWithFiles()

    fun observeCatalogCount(): Flow<Int> = db.catalogDao().observeCount()

    suspend fun createCatalogWithFiles(
        title: String,
        companyName: String?,
        type: String,
        coverImagePath: String?,
        filePathsWithCaptions: List<Pair<String, String?>>
    ): Long {
        val catalogId = db.catalogDao().insertCatalog(
            CatalogEntity(
                title = title.trim(),
                companyName = companyName?.trim()?.ifBlank { null },
                type = type,
                coverImagePath = coverImagePath,
                createdAt = System.currentTimeMillis()
            )
        )
        val fileEntities = filePathsWithCaptions.mapIndexed { idx, (path, caption) ->
            CatalogFileEntity(
                catalogId = catalogId,
                filePath = path,
                caption = caption,
                sortOrder = idx
            )
        }
        if (fileEntities.isNotEmpty()) {
            db.catalogDao().insertFiles(fileEntities)
        }
        return catalogId
    }

    suspend fun addFilesToExistingCatalog(
        catalogId: Long,
        filePathsWithCaptions: List<Pair<String, String?>>
    ) {
        val startOrder = db.catalogDao().getMaxSortOrder(catalogId) + 1
        val entities = filePathsWithCaptions.mapIndexed { idx, (path, caption) ->
            CatalogFileEntity(
                catalogId = catalogId,
                filePath = path,
                caption = caption,
                sortOrder = startOrder + idx
            )
        }
        if (entities.isNotEmpty()) {
            db.catalogDao().insertFiles(entities)
        }
    }

    suspend fun deleteCatalog(catalogWithFiles: CatalogWithFiles) {
        db.catalogDao().deleteCatalog(catalogWithFiles.catalog)
    }

    // ==================== Contacts (العملاء والفنيين) ====================

    fun observeAllContacts(): Flow<List<ContactEntity>> = db.contactDao().observeAll()

    fun observeContactsByRole(role: String): Flow<List<ContactEntity>> = db.contactDao().observeByRole(role)

    suspend fun saveContact(contact: ContactEntity): Long = db.contactDao().upsert(contact)

    suspend fun deleteContact(contact: ContactEntity) = db.contactDao().delete(contact)
}
