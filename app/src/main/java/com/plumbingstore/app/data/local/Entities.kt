package com.plumbingstore.app.data.local

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation
import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.round

object CatalogType {
    const val IMAGE_ALBUM = "IMAGE_ALBUM"
    const val PDF = "PDF"
}

object InvoiceEntryType {
    const val INVOICE = "INVOICE"
    const val WITHDRAWAL = "WITHDRAWAL"
    const val RETURN = "RETURN"
}

object PipeUnitRule {
    fun isPipeName(name: String?): Boolean {
        val n = name.orEmpty().trim()
        return n.contains("ماسور") || n.contains("مواسير")
    }

    fun formatQuantityWithUnit(quantity: Double, productName: String?): String {
        val q = if (quantity % 1.0 == 0.0) {
            quantity.toLong().toString()
        } else {
            BigDecimal.valueOf(quantity).stripTrailingZeros().toPlainString()
        }
        return if (isPipeName(productName)) "$q م" else q
    }
}

@Entity(
    tableName = "companies",
    indices = [Index(value = ["name"], unique = true)]
)
data class CompanyEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val defaultDiscountPercent: Double = 0.0,
    val secondDiscountPercent: Double = 0.0,
    val updatedAt: Long = System.currentTimeMillis()
) {
    val effectiveDiscountPercent: Double
        get() {
            val f1 = 1.0 - (defaultDiscountPercent.coerceIn(0.0, 100.0) / 100.0)
            val f2 = 1.0 - (secondDiscountPercent.coerceIn(0.0, 100.0) / 100.0)
            return round((1.0 - f1 * f2) * 10000.0) / 100.0
        }

    fun calculateNetPrice(listPrice: BigDecimal): BigDecimal {
        val f1 = 1.0 - (defaultDiscountPercent.coerceIn(0.0, 100.0) / 100.0)
        val f2 = 1.0 - (secondDiscountPercent.coerceIn(0.0, 100.0) / 100.0)
        return listPrice
            .multiply(BigDecimal.valueOf(f1 * f2))
            .setScale(2, RoundingMode.HALF_UP)
    }

    fun formatDiscountBadge(): String {
        val d1 = defaultDiscountPercent.toString().removeSuffix(".0")
        val d2 = secondDiscountPercent.toString().removeSuffix(".0")
        return when {
            defaultDiscountPercent > 0.0 && secondDiscountPercent > 0.0 ->
                "خصم $d1% + $d2% (صافي ${effectiveDiscountPercent.toString().removeSuffix(".0")}%)"
            defaultDiscountPercent > 0.0 -> "خصم $d1%"
            secondDiscountPercent > 0.0 -> "خصم $d2%"
            else -> "بدون خصم (0%)"
        }
    }
}

@Entity(
    tableName = "products",
    indices = [
        Index(value = ["normalizedName"]),
        Index(value = ["companyName"]),
        Index(value = ["code"])
    ]
)
data class ProductEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val code: String? = null,
    val name: String,
    val normalizedName: String,
    val companyName: String? = null,
    val size: String? = null,
    val normalizedSize: String? = null,
    val listPrice: BigDecimal,
    val wholesalePrice: BigDecimal? = null,
    val imagePath: String? = null,
    val updatedAt: Long = System.currentTimeMillis(),
    val category: String? = null
) {
    val isPipe: Boolean
        get() = PipeUnitRule.isPipeName(name)
}

@Entity(tableName = "invoices")
data class InvoiceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val customerName: String? = null,
    val customerPhone: String? = null,
    val notes: String? = null,
    val totalAmount: BigDecimal,
    val createdAt: Long = System.currentTimeMillis(),
    val customerAddress: String? = null,
    val globalCompanyName: String? = null,
    val paidAmount: BigDecimal = BigDecimal.ZERO
)

@Entity(
    tableName = "invoice_items",
    foreignKeys = [
        ForeignKey(
            entity = InvoiceEntity::class,
            parentColumns = ["id"],
            childColumns = ["invoiceId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["invoiceId"])]
)
data class InvoiceItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val invoiceId: Long,
    val productId: Long? = null,
    val productName: String,
    val companyName: String? = null,
    val size: String? = null,
    val quantity: Double,
    val listPrice: BigDecimal,
    val discountPercent: Double,
    val unitFinalPrice: BigDecimal,
    val lineTotal: BigDecimal,
    val entryType: String = InvoiceEntryType.INVOICE
)

data class InvoiceWithItems(
    @Embedded val invoice: InvoiceEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "invoiceId"
    )
    val items: List<InvoiceItemEntity>
) {
    val invoiceItems: List<InvoiceItemEntity>
        get() = items.filter { it.entryType == InvoiceEntryType.INVOICE }

    val withdrawalItems: List<InvoiceItemEntity>
        get() = items.filter { it.entryType == InvoiceEntryType.WITHDRAWAL }

    val returnItems: List<InvoiceItemEntity>
        get() = items.filter { it.entryType == InvoiceEntryType.RETURN }

    val invoiceTotal: BigDecimal
        get() = invoiceItems.fold(BigDecimal.ZERO) { acc, it -> acc.add(it.lineTotal) }
            .setScale(2, RoundingMode.HALF_UP)

    val paidCapped: BigDecimal
        get() = invoice.paidAmount.max(BigDecimal.ZERO).min(invoiceTotal)
            .setScale(2, RoundingMode.HALF_UP)

    val invoiceRemaining: BigDecimal
        get() = invoiceTotal.subtract(paidCapped).max(BigDecimal.ZERO)
            .setScale(2, RoundingMode.HALF_UP)

    val withdrawalsTotal: BigDecimal
        get() = withdrawalItems.fold(BigDecimal.ZERO) { acc, it -> acc.add(it.lineTotal) }
            .setScale(2, RoundingMode.HALF_UP)

    val returnsTotal: BigDecimal
        get() = returnItems.fold(BigDecimal.ZERO) { acc, it -> acc.add(it.lineTotal) }
            .setScale(2, RoundingMode.HALF_UP)

    val finalSettlementBalance: BigDecimal
        get() = invoiceRemaining.add(withdrawalsTotal).subtract(returnsTotal)
            .setScale(2, RoundingMode.HALF_UP)
}

@Entity(tableName = "catalogs")
data class CatalogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val companyName: String? = null,
    val type: String,
    val coverImagePath: String? = null,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "catalog_files",
    foreignKeys = [
        ForeignKey(
            entity = CatalogEntity::class,
            parentColumns = ["id"],
            childColumns = ["catalogId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["catalogId"])]
)
data class CatalogFileEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val catalogId: Long,
    val filePath: String,
    val caption: String? = null,
    val sortOrder: Int = 0
)

data class CatalogWithFiles(
    @Embedded val catalog: CatalogEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "catalogId"
    )
    val files: List<CatalogFileEntity>
)

object ContactRole {
    const val CUSTOMER = "CUSTOMER"
    const val TECHNICIAN = "TECHNICIAN"
}

@Entity(
    tableName = "contacts",
    indices = [Index(value = ["role"]), Index(value = ["name"])]
)
data class ContactEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val phone: String,
    val email: String? = null,
    val address: String? = null,
    val notes: String? = null,
    val role: String = ContactRole.CUSTOMER,
    val createdAt: Long = System.currentTimeMillis()
)
