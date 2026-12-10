package com.plumbingstore.app.ui.database

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.plumbingstore.app.data.local.CompanyEntity
import com.plumbingstore.app.data.local.ProductEntity
import com.plumbingstore.app.data.repository.ImportMode
import com.plumbingstore.app.data.repository.StoreRepository
import com.plumbingstore.app.ui.theme.CardBorder
import com.plumbingstore.app.ui.theme.DeepTeal
import com.plumbingstore.app.ui.theme.DeepTealDark
import com.plumbingstore.app.ui.theme.DeepTealLight
import com.plumbingstore.app.ui.theme.DiscountBadgeBg
import com.plumbingstore.app.ui.theme.ErrorRed
import com.plumbingstore.app.ui.theme.ErrorRedLight
import com.plumbingstore.app.ui.theme.PureWhite
import com.plumbingstore.app.ui.theme.SoftBackground
import com.plumbingstore.app.ui.theme.TextPrimary
import com.plumbingstore.app.ui.theme.TextSecondary
import com.plumbingstore.app.util.ArabicVoicePlumbingNormalizer
import com.plumbingstore.app.util.ColumnMapping
import com.plumbingstore.app.util.ParsedSpreadsheet
import com.plumbingstore.app.util.QuickListDraftItem
import com.plumbingstore.app.util.SpreadsheetImporter
import com.plumbingstore.app.util.WhatsAppShareHelper
import kotlinx.coroutines.launch

private val WhatsAppGreen = Color(0xFF1E9E54)

@Composable
fun DatabaseScreen(
    repository: StoreRepository,
    snackbarHostState: SnackbarHostState,
    onBack: () -> Unit = {}
) {
    val context = LocalContext.current
    val viewModel: DatabaseViewModel = viewModel(
        factory = DatabaseViewModel.Factory(repository)
    )
    val uiState by viewModel.uiState.collectAsState()
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        viewModel.messages.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    var selectedCompanyDetail by remember { mutableStateOf<CompanyEntity?>(null) }
    var showQuickListDialog by remember { mutableStateOf(false) }
    var fabExpanded by remember { mutableStateOf(false) }

    var showCompanyDialog by remember { mutableStateOf(false) }
    var editingCompany by remember { mutableStateOf<CompanyEntity?>(null) }

    var showProductDialog by remember { mutableStateOf(false) }
    var editingProduct by remember { mutableStateOf<ProductEntity?>(null) }
    var prefillProductCompany by remember { mutableStateOf<String?>(null) }
    var prefillProductCategory by remember { mutableStateOf<String?>(null) }

    var pendingSpreadsheetCompany by remember { mutableStateOf<CompanyEntity?>(null) }

    val spreadsheetPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.loadSpreadsheet(context, uri, pendingSpreadsheetCompany)
            pendingSpreadsheetCompany = null
        }
    }

    val productsByCompany = remember(uiState.products) {
        uiState.products.groupBy {
            ArabicVoicePlumbingNormalizer.normalizeText(it.companyName)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(SoftBackground)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // شريط علوي مدمج مع زر رجوع وإضافة شركة
            Surface(
                color = DeepTeal,
                shadowElevation = 2.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onBack, modifier = Modifier.size(36.dp)) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "رجوع",
                                tint = PureWhite
                            )
                        }
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "البيانات والشركات",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = PureWhite
                        )
                    }
                    Surface(
                        color = PureWhite.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.clickable {
                            editingCompany = null
                            showCompanyDialog = true
                        }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                Icons.Default.Add,
                                contentDescription = null,
                                tint = PureWhite,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "شركة",
                                color = PureWhite,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 92.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // شبكة مربعات الشركات (كل مربع باسم الشركة والأقسام/البنود بداخلها)
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "الشركات والأقسام (${uiState.companies.size})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = DeepTealDark
                        )
                        Text(
                            text = "اضغط على الشركة لفتح بنودها",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                    }
                }

                if (uiState.companies.isEmpty()) {
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = PureWhite),
                            border = BorderStroke(1.dp, CardBorder),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    Icons.Default.Business,
                                    contentDescription = null,
                                    tint = DeepTeal,
                                    modifier = Modifier.size(36.dp)
                                )
                                Text(
                                    text = "لا توجد شركات مضافة بعد",
                                    fontWeight = FontWeight.Bold,
                                    color = TextPrimary
                                )
                                Text(
                                    text = "استخدم زر (+) بالأسفل لاستيراد شيت أسعار أو الإدخال بالصوت، أو أضف شركة من الأعلى.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                        }
                    }
                } else {
                    val rows = uiState.companies.chunked(2)
                    items(rows.size) { rowIdx ->
                        val pair = rows[rowIdx]
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            pair.forEach { company ->
                                val compKey = ArabicVoicePlumbingNormalizer.normalizeText(company.name)
                                val compProducts = productsByCompany[compKey].orEmpty()
                                val categories = compProducts
                                    .mapNotNull { it.category?.trim()?.ifBlank { null } }
                                    .distinct()
                                CompanySquareCard(
                                    company = company,
                                    productCount = compProducts.size,
                                    categories = categories,
                                    modifier = Modifier.weight(1f),
                                    onClick = { selectedCompanyDetail = company }
                                )
                            }
                            if (pair.size == 1) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }

                // ملخص قاعدة البيانات في الأسفل
                item {
                    Spacer(Modifier.height(4.dp))
                    StatsOverviewCard(
                        productCount = uiState.productCount,
                        companyCount = uiState.companyCount,
                        catalogCount = uiState.catalogCount,
                        invoiceCount = uiState.invoiceCount
                    )
                }
            }
        }

        // زر الزائد العائم (+) يفتح خيارين: رفع ملف أو مايك/صوت
        Column(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            AnimatedVisibility(visible = fabExpanded) {
                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            color = PureWhite,
                            shape = RoundedCornerShape(8.dp),
                            shadowElevation = 3.dp,
                            border = BorderStroke(1.dp, CardBorder)
                        ) {
                            Text(
                                text = "رفع ملف Excel / CSV",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = TextPrimary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                        SmallFloatingActionButton(
                            onClick = {
                                fabExpanded = false
                                pendingSpreadsheetCompany = null
                                spreadsheetPicker.launch(
                                    arrayOf(
                                        "text/csv",
                                        "text/comma-separated-values",
                                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                                        "application/vnd.ms-excel",
                                        "*/*"
                                    )
                                )
                            },
                            containerColor = DeepTealLight,
                            contentColor = DeepTealDark,
                            shape = CircleShape
                        ) {
                            Icon(Icons.Default.UploadFile, contentDescription = "رفع ملف")
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            color = PureWhite,
                            shape = RoundedCornerShape(8.dp),
                            shadowElevation = 3.dp,
                            border = BorderStroke(1.dp, CardBorder)
                        ) {
                            Text(
                                text = "إدخال بالصوت / لستة",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = TextPrimary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                        SmallFloatingActionButton(
                            onClick = {
                                fabExpanded = false
                                viewModel.prepareQuickListForCompany(null)
                                showQuickListDialog = true
                            },
                            containerColor = DeepTealLight,
                            contentColor = DeepTealDark,
                            shape = CircleShape
                        ) {
                            Icon(Icons.Default.Mic, contentDescription = "إدخال بالصوت")
                        }
                    }
                }
            }

            FloatingActionButton(
                onClick = { fabExpanded = !fabExpanded },
                containerColor = DeepTeal,
                contentColor = PureWhite,
                shape = CircleShape
            ) {
                Icon(
                    imageVector = if (fabExpanded) Icons.Default.Close else Icons.Default.Add,
                    contentDescription = "إضافة قوائم أسعار"
                )
            }
        }

        if (uiState.isBusy) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.35f)),
                contentAlignment = Alignment.Center
            ) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = PureWhite),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(20.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(color = DeepTeal, modifier = Modifier.size(26.dp))
                        Text(
                            text = uiState.busyMessage ?: "جاري التنفيذ...",
                            color = TextPrimary,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }
    }

    // ==================== النوافذ المنبثقة ====================

    selectedCompanyDetail?.let { activeCompany ->
        val freshCompany = uiState.companies.firstOrNull { it.id == activeCompany.id } ?: activeCompany
        val compProducts = productsByCompany[
            ArabicVoicePlumbingNormalizer.normalizeText(freshCompany.name)
        ].orEmpty()

        CompanyDatabaseDetailDialog(
            company = freshCompany,
            products = compProducts,
            onDismiss = { selectedCompanyDetail = null },
            onEditCompany = {
                editingCompany = freshCompany
                showCompanyDialog = true
            },
            onDeleteCompany = {
                viewModel.deleteCompany(freshCompany)
                selectedCompanyDetail = null
            },
            onAddManualProduct = { selectedCat ->
                editingProduct = null
                prefillProductCompany = freshCompany.name
                prefillProductCategory = selectedCat
                showProductDialog = true
            },
            onImportCsvForCompany = {
                pendingSpreadsheetCompany = freshCompany
                spreadsheetPicker.launch(
                    arrayOf(
                        "text/csv",
                        "text/comma-separated-values",
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                        "application/vnd.ms-excel",
                        "*/*"
                    )
                )
            },
            onQuickEntryForCompany = {
                viewModel.prepareQuickListForCompany(freshCompany)
                showQuickListDialog = true
            },
            onEditProduct = { prod ->
                editingProduct = prod
                prefillProductCompany = freshCompany.name
                prefillProductCategory = prod.category
                showProductDialog = true
            },
            onDeleteProduct = { prod -> viewModel.deleteProduct(prod) },
            onShareWhatsAppText = {
                val text = WhatsAppShareHelper.formatCompanyProductsForWhatsApp(freshCompany, compProducts)
                WhatsAppShareHelper.shareTextToWhatsApp(context, text)
            },
            onShareWhatsAppCsv = {
                scope.launch {
                    val csvResult = WhatsAppShareHelper.createCompanyCsvFile(context, freshCompany, compProducts)
                    csvResult.onSuccess { file ->
                        WhatsAppShareHelper.shareFileToWhatsApp(
                            context = context,
                            file = file,
                            mimeType = "text/csv",
                            caption = "قاعدة بيانات شركة ${freshCompany.name}"
                        )
                    }.onFailure { err ->
                        snackbarHostState.showSnackbar(err.message ?: "تعذر إنشاء ملف CSV.")
                    }
                }
            }
        )
    }

    if (uiState.parsedSpreadsheet != null) {
        ColumnMappingDialog(
            parsed = uiState.parsedSpreadsheet!!,
            mapping = uiState.columnMapping,
            importMode = uiState.importMode,
            targetCompany = uiState.importTargetCompany,
            discount1 = uiState.importDiscount1,
            discount2 = uiState.importDiscount2,
            existingCompanies = uiState.companies,
            onMappingChange = viewModel::updateColumnMapping,
            onModeChange = viewModel::updateImportMode,
            onCompanyChange = { viewModel.updateImportTargetCompany(it, uiState.companies) },
            onDiscountsChange = viewModel::updateImportDiscounts,
            onDismiss = viewModel::dismissImportDialog,
            onConfirm = viewModel::confirmSpreadsheetImport
        )
    }

    if (showQuickListDialog) {
        QuickListEntryDialog(
            companyName = uiState.quickListCompany,
            discount1 = uiState.quickListDiscount1,
            discount2 = uiState.quickListDiscount2,
            drafts = uiState.quickListDrafts,
            existingCompanies = uiState.companies,
            onCompanyChange = { viewModel.updateQuickListCompany(it, uiState.companies) },
            onDiscountsChange = viewModel::updateQuickListDiscounts,
            onParseRawText = viewModel::parseAndAddQuickListText,
            onAddEmptyRow = viewModel::addEmptyQuickListRow,
            onUpdateRow = viewModel::updateQuickListRow,
            onRemoveRow = viewModel::removeQuickListRow,
            onClearAll = viewModel::clearQuickList,
            onDismiss = { showQuickListDialog = false },
            onSave = { viewModel.saveQuickList { showQuickListDialog = false } }
        )
    }

    if (showCompanyDialog) {
        CompanyEditorDialog(
            initial = editingCompany,
            onDismiss = { showCompanyDialog = false },
            onSave = { name, d1, d2 ->
                viewModel.saveCompany(
                    name = name,
                    discountPercent = d1,
                    secondDiscountPercent = d2,
                    existingId = editingCompany?.id ?: 0L
                )
                showCompanyDialog = false
            }
        )
    }

    if (showProductDialog) {
        ProductEditorDialog(
            initial = editingProduct,
            defaultCompanyName = prefillProductCompany,
            defaultCategory = prefillProductCategory,
            onDismiss = { showProductDialog = false },
            onSave = { code, name, company, size, listPrice, wholesalePrice, newImageUri, category ->
                viewModel.saveProduct(
                    context = context,
                    id = editingProduct?.id ?: 0L,
                    code = code,
                    name = name,
                    companyName = company,
                    size = size,
                    listPrice = listPrice,
                    wholesalePrice = wholesalePrice,
                    existingImagePath = editingProduct?.imagePath,
                    newImageUri = newImageUri,
                    category = category
                )
                showProductDialog = false
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CompanySquareCard(
    company: CompanyEntity,
    productCount: Int,
    categories: List<String>,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Card(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = PureWhite),
        border = BorderStroke(1.dp, CardBorder),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(DeepTealLight),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Default.Business,
                        contentDescription = null,
                        tint = DeepTealDark,
                        modifier = Modifier.size(19.dp)
                    )
                }
                Surface(
                    color = DiscountBadgeBg,
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text(
                        text = "$productCount صنف",
                        style = MaterialTheme.typography.labelSmall,
                        color = DeepTealDark,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
            }

            Text(
                text = company.name,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Text(
                text = company.formatDiscountBadge(),
                style = MaterialTheme.typography.labelSmall,
                color = DeepTeal,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            val displayCats = if (categories.isEmpty()) listOf("عام") else categories.take(4)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                displayCats.forEach { cat ->
                    Surface(
                        color = SoftBackground,
                        shape = RoundedCornerShape(6.dp),
                        border = BorderStroke(0.5.dp, CardBorder)
                    ) {
                        Text(
                            text = cat,
                            fontSize = 10.sp,
                            color = TextSecondary,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                if (categories.size > 4) {
                    Text(
                        text = "+${categories.size - 4}",
                        fontSize = 10.sp,
                        color = DeepTeal,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 3.dp, vertical = 2.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun StatsOverviewCard(
    productCount: Int,
    companyCount: Int,
    catalogCount: Int,
    invoiceCount: Int
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = PureWhite),
        border = BorderStroke(1.dp, CardBorder)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "ملخص قاعدة البيانات",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = DeepTealDark
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StatTile("الأصناف", productCount.toString(), Modifier.weight(1f))
                StatTile("الشركات", companyCount.toString(), Modifier.weight(1f))
                StatTile("الكتالوجات", catalogCount.toString(), Modifier.weight(1f))
                StatTile("الفواتير", invoiceCount.toString(), Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun StatTile(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        color = SoftBackground,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, CardBorder)
    ) {
        Column(
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = DeepTeal
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary
            )
        }
    }
}

@Composable
private fun EmptyHintText(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = TextSecondary,
        modifier = Modifier.padding(vertical = 6.dp)
    )
}

@Composable
private fun CompanyDatabaseDetailDialog(
    company: CompanyEntity,
    products: List<ProductEntity>,
    onDismiss: () -> Unit,
    onEditCompany: () -> Unit,
    onDeleteCompany: () -> Unit,
    onAddManualProduct: (selectedCategory: String?) -> Unit,
    onImportCsvForCompany: () -> Unit,
    onQuickEntryForCompany: () -> Unit,
    onEditProduct: (ProductEntity) -> Unit,
    onDeleteProduct: (ProductEntity) -> Unit,
    onShareWhatsAppText: () -> Unit,
    onShareWhatsAppCsv: () -> Unit
) {
    var search by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf<String?>(null) }

    val categories = remember(products) {
        products.mapNotNull { it.category?.trim()?.ifBlank { null } }.distinct()
    }

    val filtered = remember(products, search, selectedCategory) {
        val q = ArabicVoicePlumbingNormalizer.normalizeText(search)
        products.filter { prod ->
            val catMatch = selectedCategory == null || prod.category?.trim() == selectedCategory
            val searchMatch = q.isBlank() ||
                prod.normalizedName.contains(q) ||
                (prod.code?.contains(search, ignoreCase = true) == true) ||
                (prod.category?.contains(search, ignoreCase = true) == true)
            catMatch && searchMatch
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = PureWhite,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(company.name, fontWeight = FontWeight.Bold, color = TextPrimary)
                    Text(
                        text = company.formatDiscountBadge(),
                        style = MaterialTheme.typography.bodySmall,
                        color = DeepTeal,
                        fontWeight = FontWeight.Bold
                    )
                }
                IconButton(onClick = onEditCompany) {
                    Icon(Icons.Default.Edit, contentDescription = "تعديل الخصم", tint = DeepTeal)
                }
                IconButton(onClick = onDeleteCompany) {
                    Icon(Icons.Default.Delete, contentDescription = "حذف الشركة", tint = ErrorRed)
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // أزرار مشاركة قائمة الشركة
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Button(
                        onClick = onShareWhatsAppText,
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = WhatsAppGreen),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("إرسال واتساب", style = MaterialTheme.typography.labelMedium)
                    }
                    OutlinedButton(
                        onClick = onShareWhatsAppCsv,
                        modifier = Modifier.weight(1f),
                        border = BorderStroke(1.dp, WhatsAppGreen),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            "ملف CSV واتساب",
                            color = WhatsAppGreen,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                // أزرار إضافة أصناف لهذه الشركة
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedButton(
                        onClick = { onAddManualProduct(selectedCategory) },
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp)
                    ) {
                        Text("+ صنف", color = DeepTeal, style = MaterialTheme.typography.labelMedium)
                    }
                    OutlinedButton(
                        onClick = onQuickEntryForCompany,
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp)
                    ) {
                        Text("+ صوت/لستة", color = DeepTeal, style = MaterialTheme.typography.labelMedium)
                    }
                    OutlinedButton(
                        onClick = onImportCsvForCompany,
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp)
                    ) {
                        Text("+ ملف", color = DeepTeal, style = MaterialTheme.typography.labelMedium)
                    }
                }

                // فلتر البنود / الأقسام داخل الشركة (مثل: أبيض، بولي، جوان، مواد عازلة)
                if (categories.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = selectedCategory == null,
                            onClick = { selectedCategory = null },
                            label = { Text("الكل (${products.size})") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = DeepTeal,
                                selectedLabelColor = PureWhite
                            )
                        )
                        categories.forEach { cat ->
                            FilterChip(
                                selected = selectedCategory == cat,
                                onClick = { selectedCategory = if (selectedCategory == cat) null else cat },
                                label = { Text(cat) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = DeepTeal,
                                    selectedLabelColor = PureWhite
                                )
                            )
                        }
                    }
                }

                if (products.isNotEmpty()) {
                    OutlinedTextField(
                        value = search,
                        onValueChange = { search = it },
                        placeholder = { Text("بحث داخل ${company.name}...") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (filtered.isEmpty()) {
                    EmptyHintText("لا توجد أصناف مسجلة في هذا القسم حتى الآن.")
                } else {
                    filtered.take(50).forEach { prod ->
                        val net = company.calculateNetPrice(prod.listPrice)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .border(1.dp, CardBorder, RoundedCornerShape(8.dp))
                                .padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = prod.name + (prod.size?.let { " ($it)" } ?: ""),
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = TextPrimary,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    if (!prod.category.isNullOrBlank()) {
                                        Surface(
                                            color = DeepTealLight,
                                            shape = RoundedCornerShape(4.dp)
                                        ) {
                                            Text(
                                                text = prod.category,
                                                fontSize = 10.sp,
                                                color = DeepTealDark,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = "لستة: ${prod.listPrice.stripTrailingZeros().toPlainString()} | صافي: ${net.stripTrailingZeros().toPlainString()} ج.م" +
                                        if (prod.isPipe) " (للمتر)" else "",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = DeepTeal,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            IconButton(onClick = { onEditProduct(prod) }, modifier = Modifier.size(30.dp)) {
                                Icon(Icons.Default.Edit, contentDescription = "تعديل", tint = DeepTeal, modifier = Modifier.size(18.dp))
                            }
                            IconButton(onClick = { onDeleteProduct(prod) }, modifier = Modifier.size(30.dp)) {
                                Icon(Icons.Default.Delete, contentDescription = "حذف", tint = ErrorRed, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("إغلاق", color = DeepTeal, fontWeight = FontWeight.Bold)
            }
        }
    )
}

@Composable
private fun ColumnMappingDialog(
    spreadsheet: ParsedSpreadsheet,
    mapping: ColumnMapping,
    importMode: ImportMode,
    targetCompany: String,
    discount1: String,
    discount2: String,
    savedCompanies: List<CompanyEntity>,
    onTargetCompanyChange: (String) -> Unit,
    onDiscountsChange: (String, String) -> Unit,
    onMappingChange: (ColumnMapping) -> Unit,
    onModeChange: (ImportMode) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = PureWhite,
        title = {
            Column {
                Text("مطابقة أعمدة الشيت", fontWeight = FontWeight.Bold, color = TextPrimary)
                Text(
                    text = "${spreadsheet.fileName} (${spreadsheet.rows.size} صف)",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = targetCompany,
                    onValueChange = onTargetCompanyChange,
                    label = { Text("اسم الشركة الموحد (اختياري)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (savedCompanies.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        savedCompanies.forEach { comp ->
                            FilterChip(
                                selected = targetCompany.equals(comp.name, ignoreCase = true),
                                onClick = { onTargetCompanyChange(comp.name) },
                                label = { Text(comp.name) }
                            )
                        }
                    }
                }

                // الخصم الأول + الخصم الثاني المتتاليان
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = discount1,
                        onValueChange = { onDiscountsChange(it, discount2) },
                        label = { Text("الخصم الأول (%)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = discount2,
                        onValueChange = { onDiscountsChange(discount1, it) },
                        label = { Text("الخصم الثاني (%)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                }

                HorizontalDivider(color = CardBorder)

                ColumnDropdownField(
                    label = "عمود اسم الصنف *",
                    headers = spreadsheet.headers,
                    selectedIndex = mapping.nameColumnIndex,
                    onSelect = { onMappingChange(mapping.copy(nameColumnIndex = it)) }
                )
                ColumnDropdownField(
                    label = "عمود سعر اللستة *",
                    headers = spreadsheet.headers,
                    selectedIndex = mapping.listPriceColumnIndex,
                    onSelect = { onMappingChange(mapping.copy(listPriceColumnIndex = it)) }
                )
                ColumnDropdownField(
                    label = "عمود الكود (اختياري)",
                    headers = spreadsheet.headers,
                    selectedIndex = mapping.codeColumnIndex,
                    onSelect = { onMappingChange(mapping.copy(codeColumnIndex = it)) }
                )
                ColumnDropdownField(
                    label = "عمود الشركة من الشيت (اختياري)",
                    headers = spreadsheet.headers,
                    selectedIndex = mapping.companyColumnIndex,
                    onSelect = { onMappingChange(mapping.copy(companyColumnIndex = it)) }
                )
                ColumnDropdownField(
                    label = "عمود المقاس (اختياري)",
                    headers = spreadsheet.headers,
                    selectedIndex = mapping.sizeColumnIndex,
                    onSelect = { onMappingChange(mapping.copy(sizeColumnIndex = it)) }
                )
                ColumnDropdownField(
                    label = "عمود سعر الجملة (اختياري)",
                    headers = spreadsheet.headers,
                    selectedIndex = mapping.wholesalePriceColumnIndex,
                    onSelect = { onMappingChange(mapping.copy(wholesalePriceColumnIndex = it)) }
                )

                HorizontalDivider(color = CardBorder)

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onModeChange(ImportMode.UPDATE_EXISTING) }
                ) {
                    RadioButton(
                        selected = importMode == ImportMode.UPDATE_EXISTING,
                        onClick = { onModeChange(ImportMode.UPDATE_EXISTING) },
                        colors = RadioButtonDefaults.colors(selectedColor = DeepTeal)
                    )
                    Text("تحديث الأسعار الموجودة وإضافة الجديد", style = MaterialTheme.typography.bodySmall)
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onModeChange(ImportMode.APPEND_ALL) }
                ) {
                    RadioButton(
                        selected = importMode == ImportMode.APPEND_ALL,
                        onClick = { onModeChange(ImportMode.APPEND_ALL) },
                        colors = RadioButtonDefaults.colors(selectedColor = DeepTeal)
                    )
                    Text("إضافة كل الصفوف كأصناف جديدة", style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                enabled = mapping.isValid,
                colors = ButtonDefaults.buttonColors(containerColor = DeepTeal)
            ) {
                Text("بدء الاستيراد")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("إلغاء", color = TextSecondary)
            }
        }
    )
}

@Composable
private fun ColumnDropdownField(
    label: String,
    headers: List<String>,
    selectedIndex: Int?,
    onSelect: (Int?) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val selectedText = selectedIndex?.let { headers.getOrNull(it) } ?: "— غير محدد —"

    Box(modifier = Modifier.fillMaxWidth()) {
        OutlinedTextField(
            value = selectedText,
            onValueChange = {},
            readOnly = true,
            label = { Text(label) },
            modifier = Modifier
                .fillMaxWidth()
                .clickable { expanded = true },
            enabled = false
        )
        Box(
            modifier = Modifier
                .matchParentSize()
                .clickable { expanded = true }
        )
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            DropdownMenuItem(
                text = { Text("— غير محدد —", color = TextSecondary) },
                onClick = {
                    onSelect(null)
                    expanded = false
                }
            )
            headers.forEachIndexed { index, header ->
                DropdownMenuItem(
                    text = { Text("${index + 1}. $header") },
                    onClick = {
                        onSelect(index)
                        expanded = false
                    }
                )
            }
        }
    }
}

@Composable
private fun CompanyEditorDialog(
    initial: CompanyEntity?,
    onDismiss: () -> Unit,
    onSave: (name: String, d1: Double, d2: Double) -> Unit
) {
    var name by remember { mutableStateOf(initial?.name.orEmpty()) }
    var d1Text by remember {
        mutableStateOf(initial?.defaultDiscountPercent?.toString()?.removeSuffix(".0").orEmpty())
    }
    var d2Text by remember {
        mutableStateOf(initial?.secondDiscountPercent?.toString()?.removeSuffix(".0").orEmpty())
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = PureWhite,
        title = {
            Text(
                text = if (initial == null) "إضافة قاعدة بيانات شركة" else "تعديل خصومات الشركة",
                fontWeight = FontWeight.Bold,
                color = TextPrimary
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("اسم الشركة *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = d1Text,
                        onValueChange = { d1Text = it },
                        label = { Text("الخصم الأول (%)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = d2Text,
                        onValueChange = { d2Text = it },
                        label = { Text("الخصم الثاني (%)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                }
                Text(
                    text = "يتم تطبيق الخصم الأول أولاً ثم تطبيق الخصم الثاني على المبلغ المتبقي تلقائياً.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val d1 = ArabicVoicePlumbingNormalizer.normalizeDigits(d1Text).toDoubleOrNull() ?: 0.0
                    val d2 = ArabicVoicePlumbingNormalizer.normalizeDigits(d2Text).toDoubleOrNull() ?: 0.0
                    onSave(name, d1, d2)
                },
                colors = ButtonDefaults.buttonColors(containerColor = DeepTeal)
            ) {
                Text("حفظ")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("إلغاء", color = TextSecondary)
            }
        }
    )
}


@Composable
private fun ProductEditorDialog(
    initial: ProductEntity?,
    defaultCompanyName: String? = null,
    defaultCategory: String? = null,
    onDismiss: () -> Unit,
    onSave: (
        code: String?,
        name: String,
        company: String?,
        size: String?,
        listPrice: java.math.BigDecimal,
        wholesalePrice: java.math.BigDecimal?,
        newImageUri: Uri?,
        category: String?
    ) -> Unit
) {
    var name by remember { mutableStateOf(initial?.name.orEmpty()) }
    var code by remember { mutableStateOf(initial?.code.orEmpty()) }
    var company by remember { mutableStateOf(initial?.companyName ?: defaultCompanyName.orEmpty()) }
    var category by remember { mutableStateOf(initial?.category ?: defaultCategory.orEmpty()) }
    var size by remember { mutableStateOf(initial?.size.orEmpty()) }
    var listPriceText by remember {
        mutableStateOf(initial?.listPrice?.stripTrailingZeros()?.toPlainString().orEmpty())
    }
    var wholesalePriceText by remember {
        mutableStateOf(initial?.wholesalePrice?.stripTrailingZeros()?.toPlainString().orEmpty())
    }
    var selectedImageUri by remember { mutableStateOf<Uri?>(null) }
    var validationError by remember { mutableStateOf<String?>(null) }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) selectedImageUri = uri
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = PureWhite,
        title = {
            Text(
                text = if (initial == null) "إضافة صنف جديد" else "تعديل الصنف",
                fontWeight = FontWeight.Bold,
                color = TextPrimary
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("اسم الصنف * (المواسير بالمتر)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = listPriceText,
                    onValueChange = { listPriceText = it },
                    label = { Text("سعر اللستة (ج.م) *") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = wholesalePriceText,
                    onValueChange = { wholesalePriceText = it },
                    label = { Text("سعر الجملة (ج.م - اختياري)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = company,
                    onValueChange = { company = it },
                    label = { Text("الشركة") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = category,
                    onValueChange = { category = it },
                    label = { Text("القسم / البند (مثال: أبيض، بولي، جوان، مواد عازلة)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = size,
                        onValueChange = { size = it },
                        label = { Text("المقاس") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = code,
                        onValueChange = { code = it },
                        label = { Text("الكود") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                OutlinedButton(
                    onClick = { imagePicker.launch("image/*") },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Image, contentDescription = null, tint = DeepTeal)
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (selectedImageUri != null) "تم اختيار صورة جديدة" else "اختيار صورة للصنف من المعرض",
                        color = DeepTeal
                    )
                }

                if (validationError != null) {
                    Surface(color = ErrorRedLight, shape = RoundedCornerShape(8.dp)) {
                        Text(
                            text = validationError.orEmpty(),
                            color = ErrorRed,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(8.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val parsedListPrice = SpreadsheetImporter.parsePrice(listPriceText)
                    val parsedWholesale = SpreadsheetImporter.parsePrice(wholesalePriceText)
                    when {
                        name.isBlank() -> validationError = "يرجى إدخال اسم الصنف."
                        parsedListPrice == null -> validationError = "يرجى إدخال سعر لستة صحيح."
                        else -> {
                            onSave(
                                code,
                                name,
                                company,
                                size,
                                parsedListPrice,
                                parsedWholesale,
                                selectedImageUri,
                                category
                            )
                        }
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = DeepTeal)
            ) {
                Text("حفظ")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("إلغاء", color = TextSecondary)
            }
        }
    )
}

@Composable
private fun QuickListEntryDialog(
    companyName: String,
    discount1: String,
    discount2: String,
    savedCompanies: List<CompanyEntity>,
    drafts: List<QuickListDraftItem>,
    onCompanyChange: (String) -> Unit,
    onDiscountsChange: (String, String) -> Unit,
    onParseAndAdd: (String) -> Unit,
    onAddEmptyRow: () -> Unit,
    onUpdateRow: (QuickListDraftItem) -> Unit,
    onRemoveRow: (Long) -> Unit,
    onClearAll: () -> Unit,
    onDismiss: () -> Unit,
    onSave: () -> Unit
) {
    var rawInput by remember { mutableStateOf("") }
    val clipboardManager = LocalClipboardManager.current

    val voiceLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
                .orEmpty()
                .trim()
            if (spoken.isNotBlank()) {
                onParseAndAdd(spoken)
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = PureWhite,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "إدخال لستة سريعة",
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )
                if (drafts.isNotEmpty()) {
                    TextButton(onClick = onClearAll) {
                        Text("مسح الكل", color = ErrorRed)
                    }
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = companyName,
                    onValueChange = onCompanyChange,
                    label = { Text("اسم الشركة (يُطبق على كل البنود)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp)
                )

                if (savedCompanies.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        savedCompanies.forEach { company ->
                            val selected = companyName.equals(company.name, ignoreCase = true)
                            FilterChip(
                                selected = selected,
                                onClick = { onCompanyChange(company.name) },
                                label = { Text(company.name) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = DeepTealLight,
                                    selectedLabelColor = DeepTeal
                                )
                            )
                        }
                    }
                }

                // الخصم الأول + الخصم الثاني المتتاليان للشركة المختارة
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = discount1,
                        onValueChange = { onDiscountsChange(it, discount2) },
                        label = { Text("الخصم الأول (%)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = discount2,
                        onValueChange = { onDiscountsChange(discount1, it) },
                        label = { Text("الخصم الثاني (%)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                }

                HorizontalDivider(color = CardBorder)

                OutlinedTextField(
                    value = rawInput,
                    onValueChange = { rawInput = it },
                    label = { Text("اكتب بنداً أو الصق عدة أسطر") },
                    placeholder = {
                        Text(
                            "مثال:\nكوع لحام 20 ملي 15 / 12\nمحبس زاوية 1/2 بوصة قطعة 95 جملة 80",
                            style = MaterialTheme.typography.bodySmall
                        )
                    },
                    minLines = 3,
                    maxLines = 5,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp)
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            if (rawInput.isNotBlank()) {
                                onParseAndAdd(rawInput)
                                rawInput = ""
                            }
                        },
                        enabled = rawInput.isNotBlank(),
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = DeepTeal),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("إضافة")
                    }

                    OutlinedButton(
                        onClick = {
                            val pasted = clipboardManager.getText()?.text.orEmpty()
                            onParseAndAdd(pasted)
                        },
                        border = BorderStroke(1.dp, DeepTeal),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        Icon(
                            Icons.Default.ContentPaste,
                            contentDescription = "لصق من الحافظة",
                            tint = DeepTeal,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("لصق", color = DeepTeal, fontWeight = FontWeight.Bold)
                    }

                    OutlinedButton(
                        onClick = {
                            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                putExtra(
                                    RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                                    RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                                )
                                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ar-EG")
                                putExtra(
                                    RecognizerIntent.EXTRA_PROMPT,
                                    "قل اسم الصنف والمقاس وسعر القطعة والجملة..."
                                )
                            }
                            runCatching { voiceLauncher.launch(intent) }
                        },
                        border = BorderStroke(1.dp, DeepTeal),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        Icon(
                            Icons.Default.Mic,
                            contentDescription = "إدخال صوتي",
                            tint = DeepTeal,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("صوتي", color = DeepTeal, fontWeight = FontWeight.Bold)
                    }
                }

                TextButton(
                    onClick = onAddEmptyRow,
                    modifier = Modifier.align(Alignment.End)
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, tint = DeepTeal)
                    Spacer(Modifier.width(4.dp))
                    Text("إضافة سطر فارغ يدوياً", color = DeepTeal)
                }

                HorizontalDivider(color = CardBorder)

                Text(
                    text = "جدول المراجعة (${drafts.size} بند) — التحديث تلقائي للأصناف الموجودة:",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )

                if (drafts.isEmpty()) {
                    Text(
                        text = "أضف بنوداً بالكتابة أو بالصوت لتظهر هنا للمراجعة والتعديل قبل الحفظ.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        drafts.forEachIndexed { index, item ->
                            QuickListDraftRowCard(
                                index = index + 1,
                                item = item,
                                onUpdate = onUpdateRow,
                                onDelete = { onRemoveRow(item.id) }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onSave,
                enabled = drafts.isNotEmpty(),
                colors = ButtonDefaults.buttonColors(containerColor = DeepTeal)
            ) {
                Text("حفظ اللستة (${drafts.size})")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("إغلاق", color = TextSecondary)
            }
        }
    )
}

@Composable
private fun QuickListDraftRowCard(
    index: Int,
    item: QuickListDraftItem,
    onUpdate: (QuickListDraftItem) -> Unit,
    onDelete: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(SoftBackground)
            .border(1.dp, CardBorder, RoundedCornerShape(10.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "بند #$index",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = DeepTeal
            )
            IconButton(
                onClick = onDelete,
                modifier = Modifier.size(28.dp)
            ) {
                Icon(
                    Icons.Default.Delete,
                    contentDescription = "حذف البند",
                    tint = ErrorRed,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        OutlinedTextField(
            value = item.name,
            onValueChange = { onUpdate(item.copy(name = it)) },
            label = { Text("اسم الصنف *") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedTextField(
                value = item.size,
                onValueChange = { onUpdate(item.copy(size = it)) },
                label = { Text("المقاس") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = item.listPriceText,
                onValueChange = { onUpdate(item.copy(listPriceText = it)) },
                label = { Text("القطعة *") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = item.wholesalePriceText,
                onValueChange = { onUpdate(item.copy(wholesalePriceText = it)) },
                label = { Text("الجملة") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.weight(1f)
            )
        }
    }
}
