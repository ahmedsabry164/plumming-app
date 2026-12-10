package com.plumbingstore.app.ui.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.plumbingstore.app.data.local.CompanyEntity
import com.plumbingstore.app.data.local.ProductEntity
import com.plumbingstore.app.data.repository.StoreRepository
import com.plumbingstore.app.util.ArabicVoicePlumbingNormalizer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import java.math.BigDecimal
import java.math.RoundingMode

data class ProductWithPricing(
    val product: ProductEntity,
    val discountLabel: String,
    val effectiveDiscountPercent: Double,
    val netPrice: BigDecimal
)

data class SearchUiState(
    val query: String = "",
    val selectedCompany: String? = null,
    val companies: List<CompanyEntity> = emptyList(),
    val results: List<ProductWithPricing> = emptyList(),
    val totalProducts: Int = 0
) {
    val hasActiveSearch: Boolean
        get() = query.trim().isNotEmpty() || selectedCompany != null
}

class SearchViewModel(
    repository: StoreRepository
) : ViewModel() {

    private val _query = MutableStateFlow("")
    private val _selectedCompany = MutableStateFlow<String?>(null)

    val uiState: StateFlow<SearchUiState> = combine(
        _query,
        _selectedCompany,
        repository.observeAllProducts(),
        repository.observeAllCompanies()
    ) { query, selectedCompany, products, companies ->
        val companyMap = companies.associateBy {
            ArabicVoicePlumbingNormalizer.normalizeText(it.name)
        }
        val tokens = ArabicVoicePlumbingNormalizer.tokenize(query)
        val hasActiveSearch = tokens.isNotEmpty() || selectedCompany != null

        // حسب طلب المستخدم: لا تعرض أي قائمة ثابتة قبل البحث؛ اعرض فقط نتائج البحث
        val filtered = if (!hasActiveSearch) {
            emptyList()
        } else {
            products.filter { product ->
                val companyMatch = selectedCompany == null ||
                    product.companyName.equals(selectedCompany, ignoreCase = true)
                if (!companyMatch) return@filter false
                if (tokens.isEmpty()) return@filter true

                val haystack = buildString {
                    append(product.normalizedName)
                    append(' ')
                    append(product.normalizedSize.orEmpty())
                    append(' ')
                    append(ArabicVoicePlumbingNormalizer.normalizeText(product.companyName))
                    append(' ')
                    append(product.code.orEmpty().lowercase())
                }
                tokens.all { token -> haystack.contains(token) }
            }.map { product ->
                val comp = product.companyName?.let {
                    companyMap[ArabicVoicePlumbingNormalizer.normalizeText(it)]
                }
                val effDisc = comp?.effectiveDiscountPercent ?: 0.0
                val net = comp?.calculateNetPrice(product.listPrice)
                    ?: product.listPrice.setScale(2, RoundingMode.HALF_UP)
                val label = if (comp != null && effDisc > 0.0) {
                    comp.formatDiscountBadge()
                } else {
                    ""
                }
                ProductWithPricing(
                    product = product,
                    discountLabel = label,
                    effectiveDiscountPercent = effDisc,
                    netPrice = net
                )
            }
        }

        SearchUiState(
            query = query,
            selectedCompany = selectedCompany,
            companies = companies,
            results = filtered,
            totalProducts = products.size
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SearchUiState()
    )

    fun updateQuery(newQuery: String) {
        _query.value = newQuery
    }

    fun selectCompany(companyName: String?) {
        _selectedCompany.value = if (_selectedCompany.value == companyName) null else companyName
    }

    class Factory(private val repository: StoreRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return SearchViewModel(repository) as T
        }
    }
}
