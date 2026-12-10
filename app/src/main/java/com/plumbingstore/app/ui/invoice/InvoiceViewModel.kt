package com.plumbingstore.app.ui.invoice

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.plumbingstore.app.data.local.CompanyEntity
import com.plumbingstore.app.data.local.InvoiceEntity
import com.plumbingstore.app.data.local.InvoiceEntryType
import com.plumbingstore.app.data.local.InvoiceItemEntity
import com.plumbingstore.app.data.local.InvoiceWithItems
import com.plumbingstore.app.data.local.PipeUnitRule
import com.plumbingstore.app.data.local.ProductEntity
import com.plumbingstore.app.data.repository.StoreRepository
import com.plumbingstore.app.util.ArabicVoicePlumbingNormalizer
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.concurrent.atomic.AtomicLong

enum class InvoiceSubTab(val label: String) {
    INVOICE("الفاتورة"),
    WITHDRAWALS("السحب"),
    RETURNS("المرتجع"),
    SUMMARY("الإجمالي")
}

data class DraftInvoiceItem(
    val tempId: Long,
    val productId: Long?,
    val productName: String,
    val companyName: String?,
    val size: String?,
    val quantity: Double,
    val listPrice: BigDecimal,
    val discountPercent: Double,
    val customUnitPrice: BigDecimal? = null,
    val entryType: String = InvoiceEntryType.INVOICE
) {
    val isPipe: Boolean
        get() = PipeUnitRule.isPipeName(productName)

    val unitFinalPrice: BigDecimal
        get() = (customUnitPrice ?: listPrice
            .multiply(BigDecimal.valueOf(1.0 - (discountPercent / 100.0))))
            .setScale(2, RoundingMode.HALF_UP)

    val lineTotal: BigDecimal
        get() = unitFinalPrice
            .multiply(BigDecimal.valueOf(quantity))
            .setScale(2, RoundingMode.HALF_UP)

    val matchKey: String
        get() = "${ArabicVoicePlumbingNormalizer.normalizeText(productName)}|${ArabicVoicePlumbingNormalizer.normalizeText(size)}"
}

data class InvoiceQuickPickItem(
    val product: ProductEntity,
    val effectiveDiscountPercent: Double,
    val netPrice: BigDecimal
)

data class CompanyPriceOption(
    val companyName: String,
    val productId: Long?,
    val listPrice: BigDecimal,
    val discountPercent: Double,
    val netPrice: BigDecimal,
    val matchedFromCatalog: Boolean
)

data class ReturnableItemOption(
    val matchKey: String,
    val productId: Long?,
    val productName: String,
    val size: String?,
    val companyName: String?,
    val unitPrice: BigDecimal,
    val listPrice: BigDecimal,
    val discountPercent: Double,
    val totalAllowedQty: Double,
    val alreadyReturnedQty: Double
) {
    val remainingAllowedQty: Double
        get() = (totalAllowedQty - alreadyReturnedQty).coerceAtLeast(0.0)
}

data class InvoiceUiState(
    val editingInvoiceId: Long = 0L,
    val createdAt: Long = System.currentTimeMillis(),
    val activeTab: InvoiceSubTab = InvoiceSubTab.INVOICE,
    val customerName: String = "",
    val customerPhone: String = "",
    val customerAddress: String = "",
    val notes: String = "",
    val globalCompanyName: String = "",
    val paidAmountText: String = "",
    val inlineSearchQuery: String = "",
    val inlineSuggestions: List<InvoiceQuickPickItem> = emptyList(),
    val draftItems: List<DraftInvoiceItem> = emptyList(),
    val withdrawalItems: List<DraftInvoiceItem> = emptyList(),
    val returnItems: List<DraftInvoiceItem> = emptyList(),
    val companies: List<CompanyEntity> = emptyList(),
    val allProducts: List<ProductEntity> = emptyList(),
    val savedInvoices: List<InvoiceWithItems> = emptyList()
) {
    val draftTotal: BigDecimal
        get() = draftItems.fold(BigDecimal.ZERO) { acc, item -> acc.add(item.lineTotal) }
            .setScale(2, RoundingMode.HALF_UP)

    val parsedPaidAmount: BigDecimal
        get() = paidAmountText.trim().replace(",", ".").toBigDecimalOrNull()
            ?.max(BigDecimal.ZERO)
            ?.setScale(2, RoundingMode.HALF_UP)
            ?: BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP)

    val paidCapped: BigDecimal
        get() = parsedPaidAmount.min(draftTotal).setScale(2, RoundingMode.HALF_UP)

    val invoiceRemaining: BigDecimal
        get() = draftTotal.subtract(paidCapped).max(BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP)

    val withdrawalsTotal: BigDecimal
        get() = withdrawalItems.fold(BigDecimal.ZERO) { acc, item -> acc.add(item.lineTotal) }
            .setScale(2, RoundingMode.HALF_UP)

    val returnsTotal: BigDecimal
        get() = returnItems.fold(BigDecimal.ZERO) { acc, item -> acc.add(item.lineTotal) }
            .setScale(2, RoundingMode.HALF_UP)

    val finalSettlementBalance: BigDecimal
        get() = invoiceRemaining.add(withdrawalsTotal).subtract(returnsTotal)
            .setScale(2, RoundingMode.HALF_UP)

    val paymentStatusLabel: String
        get() = when {
            draftTotal <= BigDecimal.ZERO -> "مسودة"
            paidCapped <= BigDecimal.ZERO -> "آجل"
            invoiceRemaining <= BigDecimal.ZERO -> "مدفوع بالكامل"
            else -> "مدفوع جزئياً"
        }

    fun getAllowedReturnQtyFor(matchKey: String): Double {
        val invQty = draftItems.filter { it.matchKey == matchKey }.sumOf { it.quantity }
        val wQty = withdrawalItems.filter { it.matchKey == matchKey }.sumOf { it.quantity }
        return invQty + wQty
    }

    fun getAlreadyReturnedQtyFor(matchKey: String): Double {
        return returnItems.filter { it.matchKey == matchKey }.sumOf { it.quantity }
    }

    fun getReturnableOptions(): List<ReturnableItemOption> {
        val grouped = linkedMapOf<String, MutableList<DraftInvoiceItem>>()
        (draftItems + withdrawalItems).forEach { item ->
            grouped.getOrPut(item.matchKey) { mutableListOf() }.add(item)
        }
        return grouped.map { (key, list) ->
            val ref = list.last()
            ReturnableItemOption(
                matchKey = key,
                productId = ref.productId,
                productName = ref.productName,
                size = ref.size,
                companyName = ref.companyName,
                unitPrice = ref.unitFinalPrice,
                listPrice = ref.listPrice,
                discountPercent = ref.discountPercent,
                totalAllowedQty = list.sumOf { it.quantity },
                alreadyReturnedQty = getAlreadyReturnedQtyFor(key)
            )
        }
    }

    fun toSnapshotInvoiceWithItems(): InvoiceWithItems {
        val allEntities = (
            draftItems.map { it.toEntity(editingInvoiceId, InvoiceEntryType.INVOICE) } +
                withdrawalItems.map { it.toEntity(editingInvoiceId, InvoiceEntryType.WITHDRAWAL) } +
                returnItems.map { it.toEntity(editingInvoiceId, InvoiceEntryType.RETURN) }
            )
        return InvoiceWithItems(
            invoice = InvoiceEntity(
                id = editingInvoiceId,
                customerName = customerName.trim().ifBlank { null },
                customerPhone = customerPhone.trim().ifBlank { null },
                customerAddress = customerAddress.trim().ifBlank { null },
                globalCompanyName = globalCompanyName.trim().ifBlank { null },
                paidAmount = paidCapped,
                notes = notes.trim().ifBlank { null },
                totalAmount = draftTotal,
                createdAt = createdAt
            ),
            items = allEntities
        )
    }

    private fun DraftInvoiceItem.toEntity(invoiceId: Long, type: String): InvoiceItemEntity {
        return InvoiceItemEntity(
            invoiceId = invoiceId,
            productId = productId,
            productName = productName,
            companyName = companyName,
            size = size,
            quantity = quantity,
            listPrice = listPrice,
            discountPercent = discountPercent,
            unitFinalPrice = unitFinalPrice,
            lineTotal = lineTotal,
            entryType = type
        )
    }
}

class InvoiceViewModel(
    private val repository: StoreRepository
) : ViewModel() {

    private val idCounter = AtomicLong(1L)
    private val _draftState = MutableStateFlow(InvoiceUiState())
    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 6)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    private val catalogFlow = combine(
        repository.observeAllProducts(),
        repository.observeAllCompanies()
    ) { products, companies -> products to companies }

    val uiState: StateFlow<InvoiceUiState> = combine(
        _draftState,
        repository.observeAllInvoicesWithItems(),
        catalogFlow
    ) { draft, saved, (products, companies) ->
        val tokens = ArabicVoicePlumbingNormalizer.tokenize(draft.inlineSearchQuery)
        val companyMap = companies.associateBy {
            ArabicVoicePlumbingNormalizer.normalizeText(it.name)
        }
        val suggestions = if (tokens.isEmpty()) {
            emptyList()
        } else {
            products.filter { p ->
                val haystack = buildString {
                    append(p.normalizedName)
                    append(' ')
                    append(p.normalizedSize.orEmpty())
                    append(' ')
                    append(ArabicVoicePlumbingNormalizer.normalizeText(p.companyName))
                    append(' ')
                    append(p.code.orEmpty().lowercase())
                }
                tokens.all { t -> haystack.contains(t) }
            }.take(10).map { p ->
                val comp = p.companyName?.let {
                    companyMap[ArabicVoicePlumbingNormalizer.normalizeText(it)]
                }
                val effDisc = comp?.effectiveDiscountPercent ?: 0.0
                val net = comp?.calculateNetPrice(p.listPrice)
                    ?: p.listPrice.setScale(2, RoundingMode.HALF_UP)
                InvoiceQuickPickItem(
                    product = p,
                    effectiveDiscountPercent = effDisc,
                    netPrice = net
                )
            }
        }

        draft.copy(
            companies = companies,
            allProducts = products,
            savedInvoices = saved,
            inlineSuggestions = suggestions
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = InvoiceUiState()
    )

    fun selectTab(tab: InvoiceSubTab) {
        _draftState.update { it.copy(activeTab = tab) }
    }

    fun updateCustomerName(value: String) {
        _draftState.update { it.copy(customerName = value) }
    }

    fun updateCustomerPhone(value: String) {
        _draftState.update { it.copy(customerPhone = value) }
    }

    fun updateCustomerAddress(value: String) {
        _draftState.update { it.copy(customerAddress = value) }
    }

    fun updateNotes(value: String) {
        _draftState.update { it.copy(notes = value) }
    }

    fun updatePaidAmount(value: String) {
        _draftState.update { it.copy(paidAmountText = value) }
    }

    fun updateInlineSearchQuery(value: String) {
        _draftState.update { it.copy(inlineSearchQuery = value) }
    }

    /**
     * يظل هذا التوقيع مطابقاً تماماً حتى لا يتأثر SearchScreen أو ProductDetailScreen
     */
    fun addProductWithNetPrice(
        product: ProductEntity,
        effectiveDiscountPercent: Double,
        netPrice: BigDecimal
    ) {
        addProductToTarget(
            product = product,
            effectiveDiscountPercent = effectiveDiscountPercent,
            netPrice = netPrice,
            targetType = InvoiceEntryType.INVOICE
        )
    }

    fun addProductToTarget(
        product: ProductEntity,
        effectiveDiscountPercent: Double,
        netPrice: BigDecimal,
        targetType: String
    ) {
        val currentUi = uiState.value
        val activeGlobalCompany = currentUi.globalCompanyName.trim()

        var chosenProduct = product
        var chosenCompany = product.companyName
        var chosenDiscount = effectiveDiscountPercent
        var chosenNetPrice = netPrice

        if (activeGlobalCompany.isNotBlank() &&
            !activeGlobalCompany.equals(product.companyName, ignoreCase = true)
        ) {
            val matched = findProductInCompany(
                productName = product.name,
                size = product.size,
                targetCompanyName = activeGlobalCompany,
                allProducts = currentUi.allProducts,
                companies = currentUi.companies
            )
            if (matched != null) {
                chosenProduct = matched.first
                chosenCompany = matched.first.companyName ?: activeGlobalCompany
                chosenDiscount = matched.second
                chosenNetPrice = matched.third
            }
        }

        _draftState.update { state ->
            val targetList = when (targetType) {
                InvoiceEntryType.WITHDRAWAL -> state.withdrawalItems
                InvoiceEntryType.RETURN -> state.returnItems
                else -> state.draftItems
            }
            val existing = targetList.firstOrNull {
                it.productId != null && it.productId == chosenProduct.id &&
                    it.companyName.equals(chosenCompany, ignoreCase = true)
            }
            val updatedList = if (existing != null) {
                targetList.map {
                    if (it.tempId == existing.tempId) it.copy(quantity = it.quantity + 1.0) else it
                }
            } else {
                targetList + DraftInvoiceItem(
                    tempId = idCounter.getAndIncrement(),
                    productId = chosenProduct.id,
                    productName = chosenProduct.name,
                    companyName = chosenCompany,
                    size = chosenProduct.size,
                    quantity = 1.0,
                    listPrice = chosenProduct.listPrice,
                    discountPercent = chosenDiscount,
                    customUnitPrice = chosenNetPrice,
                    entryType = targetType
                )
            }
            when (targetType) {
                InvoiceEntryType.WITHDRAWAL -> state.copy(withdrawalItems = updatedList, inlineSearchQuery = "")
                InvoiceEntryType.RETURN -> state.copy(returnItems = updatedList, inlineSearchQuery = "")
                else -> state.copy(draftItems = updatedList, inlineSearchQuery = "")
            }
        }
    }

    fun addManualItem(
        name: String,
        size: String?,
        quantity: Double,
        unitPrice: BigDecimal,
        companyName: String? = null,
        targetType: String = InvoiceEntryType.INVOICE
    ) {
        val cleanName = name.trim()
        if (cleanName.isBlank()) return
        val resolvedCompany = companyName?.trim()?.ifBlank { null }
            ?: _draftState.value.globalCompanyName.trim().ifBlank { null }
        val newItem = DraftInvoiceItem(
            tempId = idCounter.getAndIncrement(),
            productId = null,
            productName = cleanName,
            companyName = resolvedCompany,
            size = size?.trim()?.ifBlank { null },
            quantity = quantity.coerceAtLeast(0.1),
            listPrice = unitPrice,
            discountPercent = 0.0,
            customUnitPrice = unitPrice,
            entryType = targetType
        )
        _draftState.update { state ->
            when (targetType) {
                InvoiceEntryType.WITHDRAWAL -> state.copy(withdrawalItems = state.withdrawalItems + newItem)
                InvoiceEntryType.RETURN -> state.copy(returnItems = state.returnItems + newItem)
                else -> state.copy(draftItems = state.draftItems + newItem)
            }
        }
    }

    fun addReturnFromOption(option: ReturnableItemOption, quantity: Double) {
        val safeQty = quantity.coerceAtLeast(0.1)
        _draftState.update { state ->
            val existing = state.returnItems.firstOrNull { it.matchKey == option.matchKey }
            val updated = if (existing != null) {
                state.returnItems.map {
                    if (it.tempId == existing.tempId) {
                        it.copy(
                            quantity = it.quantity + safeQty,
                            companyName = option.companyName,
                            customUnitPrice = option.unitPrice
                        )
                    } else it
                }
            } else {
                state.returnItems + DraftInvoiceItem(
                    tempId = idCounter.getAndIncrement(),
                    productId = option.productId,
                    productName = option.productName,
                    companyName = option.companyName,
                    size = option.size,
                    quantity = safeQty,
                    listPrice = option.listPrice,
                    discountPercent = option.discountPercent,
                    customUnitPrice = option.unitPrice,
                    entryType = InvoiceEntryType.RETURN
                )
            }
            state.copy(returnItems = updated)
        }
    }

    /**
     * اختيار "شركة الفاتورة" من الأعلى: يُعمم الشركة على جميع بنود الفاتورة والسحب
     * ويجلب سعر كل صنف من قائمة أسعار تلك الشركة تلقائياً، ثم يزامن أسعار المرتجعات.
     */
    fun applyCompanyToAll(companyName: String) {
        val cleanCompany = companyName.trim()
        val currentUi = uiState.value
        val products = currentUi.allProducts
        val companies = currentUi.companies

        _draftState.update { state ->
            if (cleanCompany.isBlank()) {
                return@update state.copy(globalCompanyName = "")
            }

            fun remapItem(item: DraftInvoiceItem): DraftInvoiceItem {
                val matched = findProductInCompany(
                    productName = item.productName,
                    size = item.size,
                    targetCompanyName = cleanCompany,
                    allProducts = products,
                    companies = companies
                )
                return if (matched != null) {
                    item.copy(
                        productId = matched.first.id,
                        companyName = matched.first.companyName ?: cleanCompany,
                        listPrice = matched.first.listPrice,
                        discountPercent = matched.second,
                        customUnitPrice = matched.third
                    )
                } else {
                    item.copy(companyName = cleanCompany)
                }
            }

            val updatedInvoice = state.draftItems.map(::remapItem)
            val updatedWithdrawals = state.withdrawalItems.map(::remapItem)
            val poolByKey = (updatedInvoice + updatedWithdrawals).associateBy { it.matchKey }
            val updatedReturns = state.returnItems.map { ret ->
                val src = poolByKey[ret.matchKey]
                if (src != null) {
                    ret.copy(
                        companyName = src.companyName,
                        listPrice = src.listPrice,
                        discountPercent = src.discountPercent,
                        customUnitPrice = src.unitFinalPrice
                    )
                } else ret
            }

            state.copy(
                globalCompanyName = cleanCompany,
                draftItems = updatedInvoice,
                withdrawalItems = updatedWithdrawals,
                returnItems = updatedReturns
            )
        }
        if (cleanCompany.isNotBlank()) {
            _messages.tryEmit("تم تطبيق شركة ($cleanCompany) وتحديث الأسعار.")
        }
    }

    fun getCompanyPriceOptionsForItem(item: DraftInvoiceItem): List<CompanyPriceOption> {
        val currentUi = uiState.value
        val normName = ArabicVoicePlumbingNormalizer.normalizeText(item.productName)
        val normSize = ArabicVoicePlumbingNormalizer.normalizeText(item.size)
        val companyMap = currentUi.companies.associateBy {
            ArabicVoicePlumbingNormalizer.normalizeText(it.name)
        }

        return currentUi.companies.map { comp ->
            val compNorm = ArabicVoicePlumbingNormalizer.normalizeText(comp.name)
            val exact = currentUi.allProducts.firstOrNull { p ->
                ArabicVoicePlumbingNormalizer.normalizeText(p.companyName) == compNorm &&
                    p.normalizedName == normName &&
                    (normSize.isBlank() || p.normalizedSize.orEmpty() == normSize)
            } ?: currentUi.allProducts.firstOrNull { p ->
                ArabicVoicePlumbingNormalizer.normalizeText(p.companyName) == compNorm &&
                    p.normalizedName == normName
            }
            if (exact != null) {
                val c = companyMap[compNorm]
                CompanyPriceOption(
                    companyName = comp.name,
                    productId = exact.id,
                    listPrice = exact.listPrice,
                    discountPercent = c?.effectiveDiscountPercent ?: 0.0,
                    netPrice = c?.calculateNetPrice(exact.listPrice)
                        ?: exact.listPrice.setScale(2, RoundingMode.HALF_UP),
                    matchedFromCatalog = true
                )
            } else {
                CompanyPriceOption(
                    companyName = comp.name,
                    productId = item.productId,
                    listPrice = item.listPrice,
                    discountPercent = item.discountPercent,
                    netPrice = item.unitFinalPrice,
                    matchedFromCatalog = false
                )
            }
        }
    }

    fun changeItemCompany(tempId: Long, entryType: String, option: CompanyPriceOption) {
        _draftState.update { state ->
            fun updateList(list: List<DraftInvoiceItem>) = list.map {
                if (it.tempId == tempId) {
                    it.copy(
                        productId = option.productId,
                        companyName = option.companyName,
                        listPrice = option.listPrice,
                        discountPercent = option.discountPercent,
                        customUnitPrice = option.netPrice
                    )
                } else it
            }
            val newInv = if (entryType == InvoiceEntryType.INVOICE) updateList(state.draftItems) else state.draftItems
            val newW = if (entryType == InvoiceEntryType.WITHDRAWAL) updateList(state.withdrawalItems) else state.withdrawalItems
            val poolByKey = (newInv + newW).associateBy { it.matchKey }
            val newRet = state.returnItems.map { ret ->
                val src = poolByKey[ret.matchKey]
                if (src != null) ret.copy(companyName = src.companyName, customUnitPrice = src.unitFinalPrice)
                else ret
            }
            state.copy(draftItems = newInv, withdrawalItems = newW, returnItems = newRet)
        }
    }

    fun updateItemQuantity(tempId: Long, newQty: Double, entryType: String = InvoiceEntryType.INVOICE) {
        if (newQty <= 0.0) {
            removeItem(tempId, entryType)
            return
        }
        _draftState.update { state ->
            fun upd(list: List<DraftInvoiceItem>) = list.map {
                if (it.tempId == tempId) it.copy(quantity = newQty) else it
            }
            when (entryType) {
                InvoiceEntryType.WITHDRAWAL -> state.copy(withdrawalItems = upd(state.withdrawalItems))
                InvoiceEntryType.RETURN -> state.copy(returnItems = upd(state.returnItems))
                else -> state.copy(draftItems = upd(state.draftItems))
            }
        }
    }

    fun updateItemUnitPrice(tempId: Long, newPrice: BigDecimal, entryType: String = InvoiceEntryType.INVOICE) {
        _draftState.update { state ->
            fun upd(list: List<DraftInvoiceItem>) = list.map {
                if (it.tempId == tempId) it.copy(customUnitPrice = newPrice) else it
            }
            when (entryType) {
                InvoiceEntryType.WITHDRAWAL -> state.copy(withdrawalItems = upd(state.withdrawalItems))
                InvoiceEntryType.RETURN -> state.copy(returnItems = upd(state.returnItems))
                else -> state.copy(draftItems = upd(state.draftItems))
            }
        }
    }

    fun removeItem(tempId: Long, entryType: String = InvoiceEntryType.INVOICE) {
        _draftState.update { state ->
            when (entryType) {
                InvoiceEntryType.WITHDRAWAL -> state.copy(withdrawalItems = state.withdrawalItems.filterNot { it.tempId == tempId })
                InvoiceEntryType.RETURN -> state.copy(returnItems = state.returnItems.filterNot { it.tempId == tempId })
                else -> state.copy(draftItems = state.draftItems.filterNot { it.tempId == tempId })
            }
        }
    }

    fun clearDraft() {
        _draftState.update {
            InvoiceUiState(
                createdAt = System.currentTimeMillis(),
                activeTab = InvoiceSubTab.INVOICE
            )
        }
    }

    fun loadSavedInvoice(saved: InvoiceWithItems) {
        fun InvoiceItemEntity.toDraft() = DraftInvoiceItem(
            tempId = idCounter.getAndIncrement(),
            productId = productId,
            productName = productName,
            companyName = companyName,
            size = size,
            quantity = quantity,
            listPrice = listPrice,
            discountPercent = discountPercent,
            customUnitPrice = unitFinalPrice,
            entryType = entryType
        )

        _draftState.update {
            it.copy(
                editingInvoiceId = saved.invoice.id,
                createdAt = saved.invoice.createdAt,
                activeTab = InvoiceSubTab.INVOICE,
                customerName = saved.invoice.customerName.orEmpty(),
                customerPhone = saved.invoice.customerPhone.orEmpty(),
                customerAddress = saved.invoice.customerAddress.orEmpty(),
                notes = saved.invoice.notes.orEmpty(),
                globalCompanyName = saved.invoice.globalCompanyName.orEmpty(),
                paidAmountText = saved.invoice.paidAmount
                    .takeIf { amt -> amt > BigDecimal.ZERO }
                    ?.stripTrailingZeros()
                    ?.toPlainString()
                    .orEmpty(),
                draftItems = saved.invoiceItems.map { e -> e.toDraft() },
                withdrawalItems = saved.withdrawalItems.map { e -> e.toDraft() },
                returnItems = saved.returnItems.map { e -> e.toDraft() }
            )
        }
        _messages.tryEmit("تم فتح الفاتورة #${saved.invoice.id}")
    }

    fun saveCurrentInvoice() {
        val state = _draftState.value
        if (state.draftItems.isEmpty() && state.withdrawalItems.isEmpty() && state.returnItems.isEmpty()) {
            _messages.tryEmit("الفاتورة فارغة، أضف أصنافاً أولاً.")
            return
        }

        val snapshot = state.toSnapshotInvoiceWithItems()
        viewModelScope.launch {
            runCatching {
                repository.saveOrUpdateInvoiceWithLedger(
                    invoice = snapshot.invoice,
                    items = snapshot.items
                )
            }.onSuccess { id ->
                _draftState.update { it.copy(editingInvoiceId = id) }
                _messages.tryEmit("تم حفظ الفاتورة #$id بنجاح.")
            }.onFailure { err ->
                _messages.tryEmit(err.message ?: "تعذر حفظ الفاتورة.")
            }
        }
    }

    fun deleteSavedInvoice(invoiceWithItems: InvoiceWithItems) {
        viewModelScope.launch {
            runCatching {
                repository.deleteInvoice(invoiceWithItems.invoice)
            }.onSuccess {
                if (_draftState.value.editingInvoiceId == invoiceWithItems.invoice.id) {
                    clearDraft()
                }
                _messages.tryEmit("تم حذف الفاتورة #${invoiceWithItems.invoice.id}.")
            }
        }
    }

    private fun findProductInCompany(
        productName: String,
        size: String?,
        targetCompanyName: String,
        allProducts: List<ProductEntity>,
        companies: List<CompanyEntity>
    ): Triple<ProductEntity, Double, BigDecimal>? {
        val normComp = ArabicVoicePlumbingNormalizer.normalizeText(targetCompanyName)
        val normName = ArabicVoicePlumbingNormalizer.normalizeText(productName)
        val normSize = ArabicVoicePlumbingNormalizer.normalizeText(size)
        val matchedProduct = allProducts.firstOrNull { p ->
            ArabicVoicePlumbingNormalizer.normalizeText(p.companyName) == normComp &&
                p.normalizedName == normName &&
                (normSize.isBlank() || p.normalizedSize.orEmpty() == normSize)
        } ?: allProducts.firstOrNull { p ->
            ArabicVoicePlumbingNormalizer.normalizeText(p.companyName) == normComp &&
                p.normalizedName == normName
        } ?: return null

        val compEntity = companies.firstOrNull {
            ArabicVoicePlumbingNormalizer.normalizeText(it.name) == normComp
        }
        val disc = compEntity?.effectiveDiscountPercent ?: 0.0
        val net = compEntity?.calculateNetPrice(matchedProduct.listPrice)
            ?: matchedProduct.listPrice.setScale(2, RoundingMode.HALF_UP)
        return Triple(matchedProduct, disc, net)
    }

    class Factory(private val repository: StoreRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return InvoiceViewModel(repository) as T
        }
    }
}
