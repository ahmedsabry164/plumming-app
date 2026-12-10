package com.plumbingstore.app.ui.search

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AddShoppingCart
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.plumbingstore.app.data.local.ProductEntity
import com.plumbingstore.app.data.repository.StoreRepository
import com.plumbingstore.app.ui.theme.CardBorder
import com.plumbingstore.app.ui.theme.DeepTeal
import com.plumbingstore.app.ui.theme.PureWhite
import com.plumbingstore.app.ui.theme.SoftBackground
import com.plumbingstore.app.ui.theme.TextPrimary
import com.plumbingstore.app.ui.theme.TextSecondary
import com.plumbingstore.app.util.ArabicVoicePlumbingNormalizer
import kotlinx.coroutines.launch
import java.io.File
import java.math.BigDecimal
import java.math.RoundingMode

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProductDetailScreen(
    productId: Long,
    repository: StoreRepository,
    snackbarHostState: SnackbarHostState,
    onBack: () -> Unit,
    onAddToInvoice: (ProductEntity, Double, BigDecimal) -> Unit
) {
    val product by repository.observeProductById(productId).collectAsState(initial = null)
    val companies by repository.observeAllCompanies().collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()

    Scaffold(
        containerColor = SoftBackground,
        topBar = {
            TopAppBar(
                title = { Text("تفاصيل الصنف", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = PureWhite,
                    titleContentColor = TextPrimary
                )
            )
        }
    ) { padding ->
        val p = product
        if (p == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center
            ) {
                Text("الصنف غير موجود", color = TextSecondary)
            }
            return@Scaffold
        }

        val company = companies.firstOrNull {
            ArabicVoicePlumbingNormalizer.normalizeText(it.name) ==
                ArabicVoicePlumbingNormalizer.normalizeText(p.companyName)
        }

        val effDiscount = company?.effectiveDiscountPercent ?: 0.0
        val netPrice = company?.calculateNetPrice(p.listPrice)
            ?: p.listPrice.setScale(2, RoundingMode.HALF_UP)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (!p.imagePath.isNullOrBlank() && File(p.imagePath).exists()) {
                AsyncImage(
                    model = File(p.imagePath),
                    contentDescription = p.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(PureWhite)
                )
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = PureWhite),
                border = BorderStroke(1.dp, CardBorder),
                shape = RoundedCornerShape(14.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = p.name,
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                    DetailLine("الشركة", p.companyName ?: "—")
                    DetailLine("المقاس", p.size ?: "—")
                    DetailLine("الكود", p.code ?: "—")
                    DetailLine("سعر اللستة", "${p.listPrice.stripTrailingZeros().toPlainString()} ج.م")
                    DetailLine("خصم الشركة", company?.formatDiscountBadge() ?: "0%")
                    DetailLine("الصافي بعد الخصم", "${netPrice.stripTrailingZeros().toPlainString()} ج.م", highlight = true)
                    p.wholesalePrice?.let {
                        DetailLine("سعر الجملة", "${it.stripTrailingZeros().toPlainString()} ج.م")
                    }
                }
            }

            Button(
                onClick = {
                    onAddToInvoice(p, effDiscount, netPrice)
                    scope.launch {
                        snackbarHostState.showSnackbar("تمت إضافة (${p.name}) إلى الفاتورة")
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = DeepTeal),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Default.AddShoppingCart, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("إضافة إلى الفاتورة")
            }
        }
    }
}

@Composable
private fun DetailLine(label: String, value: String, highlight: Boolean = false) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, color = TextSecondary, style = MaterialTheme.typography.bodyMedium)
        Text(
            text = value,
            color = if (highlight) DeepTeal else TextPrimary,
            fontWeight = if (highlight) FontWeight.Bold else FontWeight.Medium,
            style = MaterialTheme.typography.bodyMedium
        )
    }
}
