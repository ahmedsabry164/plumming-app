package com.plumbingstore.app.ui.search

import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddShoppingCart
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.plumbingstore.app.data.local.ProductEntity
import com.plumbingstore.app.data.repository.StoreRepository
import com.plumbingstore.app.ui.theme.CardBorder
import com.plumbingstore.app.ui.theme.DeepTeal
import com.plumbingstore.app.ui.theme.DeepTealLight
import com.plumbingstore.app.ui.theme.DiscountBadgeBg
import com.plumbingstore.app.ui.theme.PureWhite
import com.plumbingstore.app.ui.theme.SoftBackground
import com.plumbingstore.app.ui.theme.TextPrimary
import com.plumbingstore.app.ui.theme.TextSecondary
import com.plumbingstore.app.util.VoiceSearchManager
import kotlinx.coroutines.launch
import java.io.File
import java.math.BigDecimal

@Composable
fun SearchScreen(
    repository: StoreRepository,
    snackbarHostState: SnackbarHostState,
    onProductClick: (Long) -> Unit,
    onAddToInvoice: (ProductEntity, Double, BigDecimal) -> Unit
) {
    val viewModel: SearchViewModel = viewModel(factory = SearchViewModel.Factory(repository))
    val uiState by viewModel.uiState.collectAsState()
    val scope = rememberCoroutineScope()

    val voiceLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            VoiceSearchManager.extractBestResult(result.data)?.let { spoken ->
                viewModel.updateQuery(spoken)
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SoftBackground)
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Text(
            text = "دليل السباكة والصحي",
            style = MaterialTheme.typography.titleLarge,
            color = DeepTeal,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(10.dp))

        OutlinedTextField(
            value = uiState.query,
            onValueChange = viewModel::updateQuery,
            placeholder = { Text("ابحث بالاسم، المقاس، الكود أو الشركة...") },
            singleLine = true,
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = DeepTeal) },
            trailingIcon = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (uiState.query.isNotEmpty()) {
                        IconButton(onClick = { viewModel.updateQuery("") }) {
                            Icon(Icons.Default.Close, contentDescription = "مسح", tint = TextSecondary)
                        }
                    }
                    IconButton(onClick = {
                        runCatching { voiceLauncher.launch(VoiceSearchManager.createVoiceIntent()) }
                    }) {
                        Icon(Icons.Default.Mic, contentDescription = "بحث صوتي", tint = DeepTeal)
                    }
                }
            },
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = PureWhite,
                unfocusedContainerColor = PureWhite,
                focusedBorderColor = DeepTeal,
                unfocusedBorderColor = CardBorder
            ),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        )

        if (uiState.companies.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                uiState.companies.forEach { company ->
                    FilterChip(
                        selected = uiState.selectedCompany == company.name,
                        onClick = { viewModel.selectCompany(company.name) },
                        label = { Text(company.name) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = DeepTealLight,
                            selectedLabelColor = DeepTeal
                        )
                    )
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        if (!uiState.hasActiveSearch) {
            // مساحة هادئة وفارغة تماماً حتى يبدأ المستخدم بالكتابة أو البحث الصوتي
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = null,
                        tint = CardBorder,
                        modifier = Modifier.size(56.dp)
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "اكتب اسم الصنف أو اضغط على الميكروفون للبحث",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                }
            }
        } else if (uiState.results.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "لا توجد نتائج مطابقة لبحثك.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
            }
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 16.dp)
            ) {
                items(uiState.results, key = { it.product.id }) { item ->
                    ProductSearchCard(
                        item = item,
                        onClick = { onProductClick(item.product.id) },
                        onAdd = {
                            onAddToInvoice(item.product, item.effectiveDiscountPercent, item.netPrice)
                            scope.launch {
                                snackbarHostState.showSnackbar("تمت إضافة (${item.product.name}) إلى الفاتورة")
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun ProductSearchCard(
    item: ProductWithPricing,
    onClick: () -> Unit,
    onAdd: () -> Unit
) {
    val product = item.product
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = PureWhite),
        border = BorderStroke(1.dp, CardBorder),
        shape = RoundedCornerShape(12.dp)
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (!product.imagePath.isNullOrBlank() && File(product.imagePath).exists()) {
                AsyncImage(
                    model = File(product.imagePath),
                    contentDescription = product.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(8.dp))
                )
                Spacer(Modifier.width(12.dp))
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = product.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                val meta = listOfNotNull(
                    product.companyName?.takeIf { it.isNotBlank() },
                    product.size?.takeIf { it.isNotBlank() },
                    product.code?.takeIf { it.isNotBlank() }?.let { "كود: $it" }
                ).joinToString(" • ")
                if (meta.isNotBlank()) {
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
                Spacer(Modifier.height(6.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "${item.netPrice.stripTrailingZeros().toPlainString()} ج.م",
                        style = MaterialTheme.typography.titleMedium,
                        color = DeepTeal,
                        fontWeight = FontWeight.Bold
                    )
                    if (item.effectiveDiscountPercent > 0.0) {
                        Surface(color = DiscountBadgeBg, shape = RoundedCornerShape(6.dp)) {
                            Text(
                                text = "لستة ${product.listPrice.stripTrailingZeros().toPlainString()} • ${item.discountLabel}",
                                style = MaterialTheme.typography.labelSmall,
                                color = DeepTeal,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }

            IconButton(onClick = onAdd) {
                Icon(
                    Icons.Default.AddShoppingCart,
                    contentDescription = "إضافة للفاتورة",
                    tint = DeepTeal
                )
            }
        }
    }
}
