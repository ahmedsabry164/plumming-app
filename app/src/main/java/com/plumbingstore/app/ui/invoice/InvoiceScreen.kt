package com.plumbingstore.app.ui.invoice

import android.app.Activity
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Plumbing
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.plumbingstore.app.data.local.InvoiceEntryType
import com.plumbingstore.app.data.local.InvoiceWithItems
import com.plumbingstore.app.data.local.PipeUnitRule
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
import com.plumbingstore.app.ui.theme.WarningOrange
import com.plumbingstore.app.util.A4PrintHelper
import com.plumbingstore.app.util.InvoicePdfGenerator
import com.plumbingstore.app.util.InvoicePrintMode
import com.plumbingstore.app.util.SpreadsheetImporter
import com.plumbingstore.app.util.WhatsAppShareHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.math.BigDecimal
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val PaperBg = Color(0xFFFAFDFD)
private val PaidPillBg = Color(0xFFFFF4E5)
private val PaidPillText = Color(0xFFB45309)

@Composable
fun InvoiceScreen(
    viewModel: InvoiceViewModel,
    snackbarHostState: SnackbarHostState
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val uiState by viewModel.uiState.collectAsState()

    LaunchedEffect(Unit) {
        viewModel.messages.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    var showCustomerDialog by remember { mutableStateOf(false) }
    var showAddItemDialogTarget by remember { mutableStateOf<String?>(null) }
    var showAddReturnDialog by remember { mutableStateOf(false) }
    var showSavedInvoicesDialog by remember { mutableStateOf(false) }
    var showGlobalCompanyMenu by remember { mutableStateOf(false) }
    var editingItemPair by remember { mutableStateOf<Pair<DraftInvoiceItem, String>?>(null) }
    var companyPickerItemPair by remember { mutableStateOf<Pair<DraftInvoiceItem, String>?>(null) }
    var showShareChoiceDialog by remember { mutableStateOf(false) }

    val dateFormatted = remember(uiState.createdAt) {
        SimpleDateFormat("dd/MM/yyyy", Locale.ENGLISH).format(Date(uiState.createdAt))
    }
    val invCode = remember(uiState.editingInvoiceId) {
        if (uiState.editingInvoiceId > 0L) "#INV-${uiState.editingInvoiceId}" else "#INV-NEW"
    }
    val activePrintMode = when (uiState.activeTab) {
        InvoiceSubTab.INVOICE -> InvoicePrintMode.INVOICE_ONLY
        InvoiceSubTab.WITHDRAWALS -> InvoicePrintMode.WITHDRAWALS_ONLY
        InvoiceSubTab.RETURNS -> InvoicePrintMode.RETURNS_ONLY
        InvoiceSubTab.SUMMARY -> InvoicePrintMode.FULL_SETTLEMENT
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SoftBackground)
    ) {
        // 1) شريط علوي مضغوط جداً (فاتورة + أزرار سريعة: حفظ / سجل / جديد)
        Surface(
            color = DeepTeal,
            shadowElevation = 2.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "فاتورة",
                    color = PureWhite,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
                Row(
                    modifier = Modifier.padding(end = 40.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    IconButton(
                        onClick = { viewModel.saveCurrentInvoice() },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            Icons.Default.Save,
                            contentDescription = "حفظ",
                            tint = PureWhite,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(
                        onClick = { showSavedInvoicesDialog = true },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            Icons.Default.History,
                            contentDescription = "الفواتير المحفوظة",
                            tint = PureWhite,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(
                        onClick = { viewModel.clearDraft() },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            Icons.Default.Refresh,
                            contentDescription = "فاتورة جديدة",
                            tint = PureWhite,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        // 2) أربعة أزرار علوية: الفاتورة | السحب | المرتجع | الإجمالي
        Surface(
            color = PureWhite,
            shadowElevation = 1.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                InvoiceSubTab.entries.forEach { tab ->
                    val selected = uiState.activeTab == tab
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { viewModel.selectTab(tab) },
                        color = if (selected) DeepTeal else SoftBackground,
                        shape = RoundedCornerShape(8.dp),
                        border = if (selected) null else BorderStroke(1.dp, CardBorder)
                    ) {
                        Text(
                            text = tab.label,
                            color = if (selected) PureWhite else TextPrimary,
                            fontSize = 12.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            modifier = Modifier.padding(vertical = 6.dp, horizontal = 2.dp)
                        )
                    }
                }
            }
        }

        // 3) المحتوى الرئيسي حسب التاب المختار
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            when (uiState.activeTab) {
                InvoiceSubTab.INVOICE -> {
                    InvoicePaperContent(
                        uiState = uiState,
                        invCode = invCode,
                        dateFormatted = dateFormatted,
                        showGlobalCompanyMenu = showGlobalCompanyMenu,
                        onToggleGlobalCompanyMenu = { showGlobalCompanyMenu = it },
                        onSelectGlobalCompany = { comp ->
                            showGlobalCompanyMenu = false
                            viewModel.applyCompanyToAll(comp)
                        },
                        onEditCustomer = { showCustomerDialog = true },
                        onAddClick = { showAddItemDialogTarget = InvoiceEntryType.INVOICE },
                        onItemCompanyClick = { item -> companyPickerItemPair = item to InvoiceEntryType.INVOICE },
                        onItemEditClick = { item -> editingItemPair = item to InvoiceEntryType.INVOICE },
                        onPaidAmountChange = viewModel::updatePaidAmount
                    )
                }

                InvoiceSubTab.WITHDRAWALS -> {
                    WithdrawalsTabContent(
                        items = uiState.withdrawalItems,
                        total = uiState.withdrawalsTotal,
                        onAddClick = { showAddItemDialogTarget = InvoiceEntryType.WITHDRAWAL },
                        onItemCompanyClick = { item -> companyPickerItemPair = item to InvoiceEntryType.WITHDRAWAL },
                        onItemEditClick = { item -> editingItemPair = item to InvoiceEntryType.WITHDRAWAL }
                    )
                }

                InvoiceSubTab.RETURNS -> {
                    ReturnsTabContent(
                        items = uiState.returnItems,
                        total = uiState.returnsTotal,
                        getAllowedQty = { uiState.getAllowedReturnQtyFor(it.matchKey) },
                        onAddReturnClick = { showAddReturnDialog = true },
                        onItemEditClick = { item -> editingItemPair = item to InvoiceEntryType.RETURN }
                    )
                }

                InvoiceSubTab.SUMMARY -> {
                    SettlementSummaryTabContent(
                        invoiceTotal = uiState.draftTotal,
                        paidAmount = uiState.paidCapped,
                        invoiceRemaining = uiState.invoiceRemaining,
                        withdrawalsTotal = uiState.withdrawalsTotal,
                        returnsTotal = uiState.returnsTotal,
                        finalBalance = uiState.finalSettlementBalance,
                        customerName = uiState.customerName
                    )
                }
            }
        }

        // 4) الشريط السفلي المضغوط: 3 أيقونات صغيرة (تحميل PDF + مشاركة صورة واتساب + طباعة)
        Surface(
            color = PureWhite,
            shadowElevation = 4.dp,
            border = BorderStroke(0.5.dp, CardBorder)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // أيقونة تحميل PDF
                Surface(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable {
                            scope.launch {
                                val snapshot = uiState.toSnapshotInvoiceWithItems()
                                val res = withContext(Dispatchers.IO) {
                                    InvoicePdfGenerator.generateInvoicePdf(context, snapshot, activePrintMode)
                                }
                                res.onSuccess { file ->
                                    snackbarHostState.showSnackbar("تم حفظ (${activePrintMode.documentTitle}) PDF: ${file.name}")
                                }.onFailure { err ->
                                    snackbarHostState.showSnackbar(err.message ?: "تعذر إنشاء PDF.")
                                }
                            }
                        },
                    color = DeepTealLight,
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Default.Download,
                            contentDescription = "تحميل PDF",
                            tint = DeepTealDark,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                // أيقونة مشاركة (صورة على واتساب غير قابلة للتعديل)
                Surface(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { showShareChoiceDialog = true },
                    color = DeepTealLight,
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Default.Share,
                            contentDescription = "مشاركة",
                            tint = DeepTealDark,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                // أيقونة طباعة صغيرة فقط (تطبع حسب التاب المفتوح)
                Surface(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable {
                            scope.launch {
                                val snapshot = uiState.toSnapshotInvoiceWithItems()
                                val res = withContext(Dispatchers.IO) {
                                    InvoicePdfGenerator.generateInvoicePdf(context, snapshot, activePrintMode)
                                }
                                res.onSuccess { pdfFile ->
                                    val printRes = A4PrintHelper.printPdfFileA4(
                                        context = context,
                                        pdfFile = pdfFile,
                                        jobName = "${activePrintMode.documentTitle}_${snapshot.invoice.customerName ?: "عميل"}"
                                    )
                                    printRes.onFailure { err ->
                                        snackbarHostState.showSnackbar(err.message ?: "تعذر بدء الطباعة.")
                                    }
                                }.onFailure { err ->
                                    snackbarHostState.showSnackbar(err.message ?: "تعذر تجهيز الطباعة.")
                                }
                            }
                        },
                    color = DeepTeal,
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Default.Print,
                            contentDescription = "طباعة",
                            tint = PureWhite,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }

    // ==================== النوافذ المنبثقة ====================

    if (showCustomerDialog) {
        CustomerInfoDialog(
            name = uiState.customerName,
            phone = uiState.customerPhone,
            address = uiState.customerAddress,
            notes = uiState.notes,
            onDismiss = { showCustomerDialog = false },
            onSave = { n, p, a, notes ->
                viewModel.updateCustomerName(n)
                viewModel.updateCustomerPhone(p)
                viewModel.updateCustomerAddress(a)
                viewModel.updateNotes(notes)
                showCustomerDialog = false
            }
        )
    }

    showAddItemDialogTarget?.let { targetType ->
        AddItemQuickDialog(
            targetType = targetType,
            query = uiState.inlineSearchQuery,
            suggestions = uiState.inlineSuggestions,
            onQueryChange = viewModel::updateInlineSearchQuery,
            onPickProduct = { pick ->
                viewModel.addProductToTarget(
                    product = pick.product,
                    effectiveDiscountPercent = pick.effectiveDiscountPercent,
                    netPrice = pick.netPrice,
                    targetType = targetType
                )
                showAddItemDialogTarget = null
            },
            onAddManual = { name, size, qty, price ->
                viewModel.addManualItem(
                    name = name,
                    size = size,
                    quantity = qty,
                    unitPrice = price,
                    targetType = targetType
                )
                showAddItemDialogTarget = null
            },
            onDismiss = {
                viewModel.updateInlineSearchQuery("")
                showAddItemDialogTarget = null
            }
        )
    }

    if (showAddReturnDialog) {
        AddReturnItemDialog(
            options = uiState.getReturnableOptions(),
            onDismiss = { showAddReturnDialog = false },
            onSaveReturn = { option, qty ->
                viewModel.addReturnFromOption(option, qty)
                showAddReturnDialog = false
            }
        )
    }

    editingItemPair?.let { (item, entryType) ->
        EditInvoiceLineDialog(
            item = item,
            entryType = entryType,
            allowedReturnQty = if (entryType == InvoiceEntryType.RETURN) uiState.getAllowedReturnQtyFor(item.matchKey) else null,
            onDismiss = { editingItemPair = null },
            onSave = { newQty, newPrice ->
                viewModel.updateItemQuantity(item.tempId, newQty, entryType)
                viewModel.updateItemUnitPrice(item.tempId, newPrice, entryType)
                editingItemPair = null
            },
            onDelete = {
                viewModel.removeItem(item.tempId, entryType)
                editingItemPair = null
            }
        )
    }

    companyPickerItemPair?.let { (item, entryType) ->
        val options = remember(item, uiState.companies, uiState.allProducts) {
            viewModel.getCompanyPriceOptionsForItem(item)
        }
        AlertDialog(
            onDismissRequest = { companyPickerItemPair = null },
            containerColor = PureWhite,
            title = {
                Text(
                    text = "تغيير شركة الصنف",
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = item.productName,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    if (options.isEmpty()) {
                        Text("لا توجد شركات مسجلة بعد.", color = TextSecondary)
                    } else {
                        options.forEach { opt ->
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        viewModel.changeItemCompany(item.tempId, entryType, opt)
                                        companyPickerItemPair = null
                                    },
                                color = if (opt.companyName.equals(item.companyName, ignoreCase = true)) {
                                    DeepTealLight
                                } else SoftBackground,
                                border = BorderStroke(1.dp, CardBorder),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text(opt.companyName, fontWeight = FontWeight.Bold, color = TextPrimary)
                                        Text(
                                            text = if (opt.matchedFromCatalog) "سعر من قاعدة الشركة" else "نفس السعر الحالي",
                                            fontSize = 11.sp,
                                            color = TextSecondary
                                        )
                                    }
                                    Text(
                                        text = "${opt.netPrice.toPlainString()} ج.م",
                                        fontWeight = FontWeight.Bold,
                                        color = DeepTeal
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { companyPickerItemPair = null }) {
                    Text("إغلاق", color = DeepTeal)
                }
            }
        )
    }

    if (showSavedInvoicesDialog) {
        SavedInvoicesListDialog(
            savedInvoices = uiState.savedInvoices,
            onDismiss = { showSavedInvoicesDialog = false },
            onOpen = { saved ->
                viewModel.loadSavedInvoice(saved)
                showSavedInvoicesDialog = false
            },
            onDelete = { saved -> viewModel.deleteSavedInvoice(saved) }
        )
    }

    if (showShareChoiceDialog) {
        AlertDialog(
            onDismissRequest = { showShareChoiceDialog = false },
            containerColor = PureWhite,
            title = { Text("مشاركة (${activePrintMode.documentTitle})", fontWeight = FontWeight.Bold, color = TextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            showShareChoiceDialog = false
                            scope.launch {
                                val snapshot = uiState.toSnapshotInvoiceWithItems()
                                val res = withContext(Dispatchers.IO) {
                                    InvoicePdfGenerator.generateInvoiceImage(context, snapshot, activePrintMode)
                                }
                                res.onSuccess { pngFile ->
                                    WhatsAppShareHelper.shareFileToWhatsApp(
                                        context = context,
                                        file = pngFile,
                                        mimeType = "image/png",
                                        caption = activePrintMode.documentTitle
                                    )
                                }.onFailure { err ->
                                    snackbarHostState.showSnackbar(err.message ?: "تعذر تجهيز صورة الفاتورة.")
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = DeepTeal)
                    ) {
                        Text("إرسال كصورة على واتساب")
                    }
                    OutlinedButton(
                        onClick = {
                            showShareChoiceDialog = false
                            scope.launch {
                                val snapshot = uiState.toSnapshotInvoiceWithItems()
                                val res = withContext(Dispatchers.IO) {
                                    InvoicePdfGenerator.generateInvoicePdf(context, snapshot, activePrintMode)
                                }
                                res.onSuccess { pdfFile ->
                                    InvoicePdfGenerator.sharePdf(context, pdfFile)
                                }.onFailure { err ->
                                    snackbarHostState.showSnackbar(err.message ?: "تعذر مشاركة PDF.")
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        border = BorderStroke(1.dp, DeepTeal)
                    ) {
                        Text("مشاركة كملف PDF", color = DeepTeal, fontWeight = FontWeight.Bold)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showShareChoiceDialog = false }) {
                    Text("إلغاء", color = TextSecondary)
                }
            }
        )
    }
}

@Composable
private fun InvoicePaperContent(
    uiState: InvoiceUiState,
    invCode: String,
    dateFormatted: String,
    showGlobalCompanyMenu: Boolean,
    onToggleGlobalCompanyMenu: (Boolean) -> Unit,
    onSelectGlobalCompany: (String) -> Unit,
    onEditCustomer: () -> Unit,
    onAddClick: () -> Unit,
    onItemCompanyClick: (DraftInvoiceItem) -> Unit,
    onItemEditClick: (DraftInvoiceItem) -> Unit,
    onPaidAmountChange: (String) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = PaperBg),
                border = BorderStroke(1.dp, CardBorder)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    // رأس الفاتورة المضغوط: شعار صغير + شركة الفاتورة + رقم الفاتورة وحالتها
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(26.dp)
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(DeepTeal),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Default.Plumbing,
                                    contentDescription = null,
                                    tint = PureWhite,
                                    modifier = Modifier.size(16.dp)
                                )
                            }

                            Box {
                                Surface(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(7.dp))
                                        .clickable { onToggleGlobalCompanyMenu(true) },
                                    color = DeepTealLight,
                                    shape = RoundedCornerShape(7.dp),
                                    border = BorderStroke(0.5.dp, DeepTeal.copy(alpha = 0.4f))
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = uiState.globalCompanyName.ifBlank { "شركة الفاتورة" },
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = DeepTealDark,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Icon(
                                            Icons.Default.ArrowDropDown,
                                            contentDescription = null,
                                            tint = DeepTealDark,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }

                                DropdownMenu(
                                    expanded = showGlobalCompanyMenu,
                                    onDismissRequest = { onToggleGlobalCompanyMenu(false) }
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("بدون تعميم (متنوع)", fontSize = 12.sp) },
                                        onClick = { onSelectGlobalCompany("") }
                                    )
                                    uiState.companies.forEach { comp ->
                                        DropdownMenuItem(
                                            text = { Text(comp.name, fontSize = 12.sp, fontWeight = FontWeight.Medium) },
                                            onClick = { onSelectGlobalCompany(comp.name) }
                                        )
                                    }
                                }
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Text(
                                text = invCode,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = TextSecondary
                            )
                            Surface(
                                color = PaidPillBg,
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = uiState.paymentStatusLabel,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = PaidPillText,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = CardBorder, thickness = 0.7.dp)

                    // بيانات العميل والتاريخ وعدد البنود + زر (+) مضغوط بجوار عدد البنود
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clickable(onClick = onEditCustomer)
                        ) {
                            Text(
                                text = "فاتورة إلى: ${uiState.customerName.ifBlank { "اضغط لإدخال اسم العميل" }}",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val phoneAndDate = buildString {
                                if (uiState.customerPhone.isNotBlank()) {
                                    append(uiState.customerPhone)
                                    append("  •  ")
                                }
                                append(dateFormatted)
                            }
                            Text(
                                text = phoneAndDate,
                                fontSize = 10.5.sp,
                                color = TextSecondary,
                                maxLines = 1
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Surface(
                                color = SoftBackground,
                                shape = RoundedCornerShape(6.dp),
                                border = BorderStroke(0.5.dp, CardBorder)
                            ) {
                                Text(
                                    text = "${uiState.draftItems.size} بند",
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = DeepTealDark,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                )
                            }
                            Surface(
                                modifier = Modifier
                                    .size(26.dp)
                                    .clip(CircleShape)
                                    .clickable(onClick = onAddClick),
                                color = DeepTeal,
                                shape = CircleShape
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        Icons.Default.Add,
                                        contentDescription = "إضافة بند",
                                        tint = PureWhite,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }

                    // جدول الـ 5 أعمدة: البند | الشركة | الكمية | السعر | الإجمالي
                    FiveColumnTableHeader()

                    if (uiState.draftItems.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 18.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "اضغط (+) بالأعلى لإضافة بنود الفاتورة",
                                fontSize = 12.sp,
                                color = TextSecondary
                            )
                        }
                    } else {
                        uiState.draftItems.forEach { item ->
                            FiveColumnItemRow(
                                item = item,
                                onCompanyClick = { onItemCompanyClick(item) },
                                onRowClick = { onItemEditClick(item) }
                            )
                        }
                    }

                    HorizontalDivider(color = CardBorder, thickness = 0.8.dp)

                    // الإجماليات المضغوطة: الإجمالي الكلي -> المدفوع -> الباقي من الفاتورة
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("الإجمالي الكلي", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                        Text(
                            text = "${uiState.draftTotal.toPlainString()} ج.م",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = DeepTealDark
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "المدفوع (تنزيل من الإجمالي)",
                            fontSize = 11.5.sp,
                            color = TextSecondary,
                            modifier = Modifier.weight(1f)
                        )
                        Surface(
                            modifier = Modifier
                                .width(115.dp)
                                .height(36.dp),
                            shape = RoundedCornerShape(8.dp),
                            color = PureWhite,
                            border = BorderStroke(1.dp, DeepTeal.copy(alpha = 0.6f))
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                if (uiState.paidAmountText.isEmpty()) {
                                    Text(
                                        text = "0",
                                        fontSize = 13.sp,
                                        color = TextSecondary,
                                        textAlign = TextAlign.Center
                                    )
                                }
                                BasicTextField(
                                    value = uiState.paidAmountText,
                                    onValueChange = onPaidAmountChange,
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                                        color = TextPrimary,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        textAlign = TextAlign.Center
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }

                    Surface(
                        color = DeepTealLight.copy(alpha = 0.65f),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "الباقي من الفاتورة",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = DeepTealDark
                            )
                            Text(
                                text = "${uiState.invoiceRemaining.toPlainString()} ج.م",
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = DeepTealDark
                            )
                        }
                    }

                    Text(
                        text = "شكراً لك!",
                        fontSize = 10.sp,
                        color = TextSecondary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

@Composable
private fun WithdrawalsTabContent(
    items: List<DraftInvoiceItem>,
    total: BigDecimal,
    onAddClick: () -> Unit,
    onItemCompanyClick: (DraftInvoiceItem) -> Unit,
    onItemEditClick: (DraftInvoiceItem) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = PureWhite),
                border = BorderStroke(1.dp, CardBorder)
            ) {
                Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "مسحوبات إضافية (${items.size})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = DeepTealDark
                        )
                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(onClick = onAddClick),
                            color = DeepTeal,
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, tint = PureWhite, modifier = Modifier.size(16.dp))
                                Text("إضافة سحب", color = PureWhite, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    FiveColumnTableHeader()

                    if (items.isEmpty()) {
                        Text(
                            text = "لا توجد مسحوبات إضافية مسجلة.",
                            fontSize = 12.sp,
                            color = TextSecondary,
                            modifier = Modifier.padding(vertical = 12.dp)
                        )
                    } else {
                        items.forEach { item ->
                            FiveColumnItemRow(
                                item = item,
                                onCompanyClick = { onItemCompanyClick(item) },
                                onRowClick = { onItemEditClick(item) }
                            )
                        }
                    }

                    HorizontalDivider(color = CardBorder)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "إجمالي السحب",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = DeepTealDark
                        )
                        Text(
                            text = "${total.toPlainString()} ج.م",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = DeepTeal
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ReturnsTabContent(
    items: List<DraftInvoiceItem>,
    total: BigDecimal,
    getAllowedQty: (DraftInvoiceItem) -> Double,
    onAddReturnClick: () -> Unit,
    onItemEditClick: (DraftInvoiceItem) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = PureWhite),
                border = BorderStroke(1.dp, CardBorder)
            ) {
                Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "المرتجعات (${items.size})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = ErrorRed
                        )
                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(onClick = onAddReturnClick),
                            color = ErrorRed,
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, tint = PureWhite, modifier = Modifier.size(16.dp))
                                Text("إضافة مرتجع", color = PureWhite, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    FiveColumnTableHeader()

                    if (items.isEmpty()) {
                        Text(
                            text = "لا توجد مرتجعات مسجلة. يُسحب سعر وشركة المرتجع تلقائياً من الفاتورة أو السحب.",
                            fontSize = 12.sp,
                            color = TextSecondary,
                            modifier = Modifier.padding(vertical = 12.dp)
                        )
                    } else {
                        items.forEach { item ->
                            val allowed = getAllowedQty(item)
                            val isOver = item.quantity > allowed + 0.0001
                            Column {
                                FiveColumnItemRow(
                                    item = item,
                                    onCompanyClick = { onItemEditClick(item) },
                                    onRowClick = { onItemEditClick(item) }
                                )
                                if (isOver) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(ErrorRedLight)
                                            .padding(horizontal = 8.dp, vertical = 3.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.Warning,
                                            contentDescription = null,
                                            tint = ErrorRed,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = "تنبيه: الكمية المرتجعة أكبر من المسحوب (${PipeUnitRule.formatQuantityWithUnit(allowed, item.productName)})",
                                            fontSize = 10.5.sp,
                                            color = ErrorRed,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = CardBorder)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "إجمالي المرتجع",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = ErrorRed
                        )
                        Text(
                            text = "- ${total.toPlainString()} ج.م",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = ErrorRed
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SettlementSummaryTabContent(
    invoiceTotal: BigDecimal,
    paidAmount: BigDecimal,
    invoiceRemaining: BigDecimal,
    withdrawalsTotal: BigDecimal,
    returnsTotal: BigDecimal,
    finalBalance: BigDecimal,
    customerName: String
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = PureWhite),
                border = BorderStroke(1.dp, CardBorder)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "تصفية الحساب" + if (customerName.isNotBlank()) " — $customerName" else "",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = DeepTealDark
                    )

                    // 1. باقي الفاتورة لوحده أول حاجة فوق خالص
                    SettlementRow(
                        label = "1. باقي الفاتورة",
                        subLabel = "الإجمالي ${invoiceTotal.toPlainString()} - المدفوع ${paidAmount.toPlainString()}",
                        value = "${invoiceRemaining.toPlainString()} ج.م",
                        valueColor = TextPrimary
                    )

                    // 2. المسحوبات الإضافية (+)
                    SettlementRow(
                        label = "2. المسحوبات الإضافية (+)",
                        subLabel = "إجمالي السحب الإضافي",
                        value = "+ ${withdrawalsTotal.toPlainString()} ج.م",
                        valueColor = DeepTeal
                    )

                    // 3. يُخصم المرتجع (-)
                    SettlementRow(
                        label = "3. يُخصم المرتجع (-)",
                        subLabel = "إجمالي المرتجعات",
                        value = "- ${returnsTotal.toPlainString()} ج.م",
                        valueColor = ErrorRed
                    )

                    HorizontalDivider(color = CardBorder, thickness = 1.2.dp)

                    // 4. الباقي النهائي
                    val finalLabel = when {
                        finalBalance > BigDecimal.ZERO -> "الباقي النهائي (على العميل)"
                        finalBalance < BigDecimal.ZERO -> "الباقي النهائي (فائض للعميل)"
                        else -> "الباقي النهائي (الحساب خالص)"
                    }
                    Surface(
                        color = if (finalBalance < BigDecimal.ZERO) DiscountBadgeBg else DeepTeal,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = finalLabel,
                                color = if (finalBalance < BigDecimal.ZERO) DeepTealDark else PureWhite,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.5.sp
                            )
                            Text(
                                text = "${finalBalance.abs().toPlainString()} ج.م",
                                color = if (finalBalance < BigDecimal.ZERO) DeepTealDark else PureWhite,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 16.sp
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettlementRow(
    label: String,
    subLabel: String,
    value: String,
    valueColor: Color
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(label, fontWeight = FontWeight.Bold, color = TextPrimary, fontSize = 13.sp)
            Text(subLabel, color = TextSecondary, fontSize = 11.sp)
        }
        Text(value, fontWeight = FontWeight.Bold, color = valueColor, fontSize = 14.sp)
    }
}

@Composable
private fun FiveColumnTableHeader() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .background(DeepTealLight)
            .padding(horizontal = 6.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("البند", modifier = Modifier.weight(2.2f), fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = DeepTealDark)
        Text("الشركة", modifier = Modifier.weight(1.2f), fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = DeepTealDark, textAlign = TextAlign.Center)
        Text("الكمية", modifier = Modifier.weight(0.95f), fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = DeepTealDark, textAlign = TextAlign.Center)
        Text("السعر", modifier = Modifier.weight(1.0f), fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = DeepTealDark, textAlign = TextAlign.Center)
        Text("الإجمالي", modifier = Modifier.weight(1.15f), fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = DeepTealDark, textAlign = TextAlign.End)
    }
}

@Composable
private fun FiveColumnItemRow(
    item: DraftInvoiceItem,
    onCompanyClick: () -> Unit,
    onRowClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onRowClick)
            .padding(horizontal = 4.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(2.2f)) {
            Text(
                text = item.productName + (item.size?.let { " ($it)" } ?: ""),
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = TextPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        Box(
            modifier = Modifier
                .weight(1.2f)
                .padding(horizontal = 2.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                modifier = Modifier
                    .clip(RoundedCornerShape(5.dp))
                    .clickable(onClick = onCompanyClick),
                color = SoftBackground,
                shape = RoundedCornerShape(5.dp),
                border = BorderStroke(0.5.dp, CardBorder)
            ) {
                Text(
                    text = item.companyName?.ifBlank { "—" } ?: "—",
                    fontSize = 10.sp,
                    color = DeepTealDark,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                )
            }
        }
        Text(
            text = PipeUnitRule.formatQuantityWithUnit(item.quantity, item.productName),
            modifier = Modifier.weight(0.95f),
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            color = TextPrimary,
            textAlign = TextAlign.Center
        )
        Text(
            text = item.unitFinalPrice.stripTrailingZeros().toPlainString(),
            modifier = Modifier.weight(1.0f),
            fontSize = 11.sp,
            color = TextSecondary,
            textAlign = TextAlign.Center
        )
        Text(
            text = item.lineTotal.stripTrailingZeros().toPlainString(),
            modifier = Modifier.weight(1.15f),
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = DeepTealDark,
            textAlign = TextAlign.End
        )
    }
    HorizontalDivider(color = CardBorder.copy(alpha = 0.5f), thickness = 0.5.dp)
}

@Composable
private fun CustomerInfoDialog(
    name: String,
    phone: String,
    address: String,
    notes: String,
    onDismiss: () -> Unit,
    onSave: (String, String, String, String) -> Unit
) {
    var n by remember { mutableStateOf(name) }
    var p by remember { mutableStateOf(phone) }
    var a by remember { mutableStateOf(address) }
    var nt by remember { mutableStateOf(notes) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = PureWhite,
        title = { Text("بيانات العميل", fontWeight = FontWeight.Bold, color = TextPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = n, onValueChange = { n = it }, label = { Text("اسم العميل") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = p, onValueChange = { p = it }, label = { Text("رقم التليفون") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = a, onValueChange = { a = it }, label = { Text("العنوان (اختياري)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = nt, onValueChange = { nt = it }, label = { Text("ملاحظات") }, maxLines = 2, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(onClick = { onSave(n, p, a, nt) }, colors = ButtonDefaults.buttonColors(containerColor = DeepTeal)) {
                Text("حفظ")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("إلغاء", color = TextSecondary) }
        }
    )
}

@Composable
private fun AddItemQuickDialog(
    targetType: String,
    query: String,
    suggestions: List<InvoiceQuickPickItem>,
    onQueryChange: (String) -> Unit,
    onPickProduct: (InvoiceQuickPickItem) -> Unit,
    onAddManual: (String, String?, Double, BigDecimal) -> Unit,
    onDismiss: () -> Unit
) {
    var manualMode by remember { mutableStateOf(false) }
    var mName by remember { mutableStateOf("") }
    var mSize by remember { mutableStateOf("") }
    var mQty by remember { mutableStateOf("1") }
    var mPrice by remember { mutableStateOf("") }

    val voiceLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
                .orEmpty()
            if (spoken.isNotBlank()) onQueryChange(spoken)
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
                    text = if (targetType == InvoiceEntryType.WITHDRAWAL) "إضافة سحب" else "إضافة بند",
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )
                TextButton(onClick = { manualMode = !manualMode }) {
                    Text(if (manualMode) "بحث بالقاعدة" else "إدخال يدوي", color = DeepTeal, fontWeight = FontWeight.Bold)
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
                if (!manualMode) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = onQueryChange,
                        placeholder = { Text("ابحث بالاسم أو المقاس أو الكود...") },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = DeepTeal) },
                        trailingIcon = {
                            IconButton(onClick = {
                                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ar-EG")
                                }
                                runCatching { voiceLauncher.launch(intent) }
                            }) {
                                Icon(Icons.Default.Mic, contentDescription = "بحث صوتي", tint = DeepTeal)
                            }
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (suggestions.isEmpty()) {
                        Text(
                            text = if (query.isBlank()) "اكتب اسم الصنف أو اضغط على المايك للبحث الصوتي." else "لا توجد نتائج مطابقة.",
                            fontSize = 12.sp,
                            color = TextSecondary
                        )
                    } else {
                        suggestions.forEach { pick ->
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { onPickProduct(pick) },
                                color = SoftBackground,
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, CardBorder)
                            ) {
                                Row(
                                    modifier = Modifier.padding(8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = pick.product.name + (pick.product.size?.let { " ($it)" } ?: ""),
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = TextPrimary
                                        )
                                        Text(
                                            text = (pick.product.companyName ?: "بدون شركة") + if (pick.product.isPipe) " • بالمتر" else "",
                                            fontSize = 10.5.sp,
                                            color = TextSecondary
                                        )
                                    }
                                    Text(
                                        text = "${pick.netPrice.toPlainString()} ج.م",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = DeepTeal
                                    )
                                }
                            }
                        }
                    }
                } else {
                    OutlinedTextField(value = mName, onValueChange = { mName = it }, label = { Text("اسم الصنف * (المواسير بالمتر)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = mSize, onValueChange = { mSize = it }, label = { Text("المقاس (اختياري)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = mQty, onValueChange = { mQty = it }, label = { Text("الكمية") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f))
                        OutlinedTextField(value = mPrice, onValueChange = { mPrice = it }, label = { Text("السعر (ج.م)") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f))
                    }
                }
            }
        },
        confirmButton = {
            if (manualMode) {
                Button(
                    onClick = {
                        val qty = mQty.replace(",", ".").toDoubleOrNull() ?: 1.0
                        val price = SpreadsheetImporter.parsePrice(mPrice) ?: BigDecimal.ZERO
                        if (mName.isNotBlank()) onAddManual(mName, mSize, qty, price)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = DeepTeal)
                ) {
                    Text("إضافة")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("إغلاق", color = TextSecondary) }
        }
    )
}

@Composable
private fun AddReturnItemDialog(
    options: List<ReturnableItemOption>,
    onDismiss: () -> Unit,
    onSaveReturn: (ReturnableItemOption, Double) -> Unit
) {
    var selected by remember { mutableStateOf(options.firstOrNull()) }
    var qtyText by remember { mutableStateOf("1") }

    val parsedQty = qtyText.replace(",", ".").toDoubleOrNull() ?: 0.0
    val isOverLimit = selected != null && (selected!!.alreadyReturnedQty + parsedQty) > (selected!!.totalAllowedQty + 0.0001)

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = PureWhite,
        title = { Text("إضافة مرتجع", fontWeight = FontWeight.Bold, color = ErrorRed) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (options.isEmpty()) {
                    Text("أضف بنوداً في الفاتورة أو السحب أولاً لتتمكن من اختيار المرتجع بسعرها وشركتها.", fontSize = 12.sp, color = TextSecondary)
                } else {
                    Text("اختر الصنف من بنود الفاتورة / السحب:", fontSize = 12.sp, color = TextSecondary)
                    options.forEach { opt ->
                        val isChosen = selected?.matchKey == opt.matchKey
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { selected = opt },
                            color = if (isChosen) DeepTealLight else SoftBackground,
                            border = BorderStroke(1.dp, if (isChosen) DeepTeal else CardBorder),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = opt.productName + (opt.size?.let { " ($it)" } ?: ""),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = TextPrimary
                                    )
                                    Text(
                                        text = "${opt.companyName ?: "—"} • مسحوب: ${PipeUnitRule.formatQuantityWithUnit(opt.totalAllowedQty, opt.productName)}",
                                        fontSize = 10.5.sp,
                                        color = TextSecondary
                                    )
                                }
                                Text(
                                    text = "${opt.unitPrice.toPlainString()} ج.م",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = DeepTeal
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = qtyText,
                        onValueChange = { qtyText = it },
                        label = {
                            val unit = if (selected != null && PipeUnitRule.isPipeName(selected!!.productName)) "(بالمتر)" else ""
                            Text("الكمية المرتجعة $unit")
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth()
                    )

                    // تنبيه غير مانع عند تجاوز الكمية — يظهر تحذير واضح ويسمح بالحفظ عادي
                    if (isOverLimit && selected != null) {
                        Surface(
                            color = ErrorRedLight,
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, ErrorRed.copy(alpha = 0.4f))
                        ) {
                            Row(
                                modifier = Modifier.padding(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Default.Warning, contentDescription = null, tint = ErrorRed, modifier = Modifier.size(18.dp))
                                Text(
                                    text = "تنبيه: الكمية المرتجعة تتجاوز إجمالي المسحوب (${PipeUnitRule.formatQuantityWithUnit(selected!!.totalAllowedQty, selected!!.productName)}). يمكنك الحفظ رغم ذلك.",
                                    fontSize = 11.sp,
                                    color = ErrorRed,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (selected != null) {
                Button(
                    onClick = {
                        if (parsedQty > 0.0) {
                            onSaveReturn(selected!!, parsedQty)
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ErrorRed)
                ) {
                    Text("حفظ المرتجع")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("إلغاء", color = TextSecondary) }
        }
    )
}

@Composable
private fun EditInvoiceLineDialog(
    item: DraftInvoiceItem,
    entryType: String,
    allowedReturnQty: Double?,
    onDismiss: () -> Unit,
    onSave: (Double, BigDecimal) -> Unit,
    onDelete: () -> Unit
) {
    var qtyText by remember { mutableStateOf(item.quantity.toString().removeSuffix(".0")) }
    var priceText by remember { mutableStateOf(item.unitFinalPrice.stripTrailingZeros().toPlainString()) }
    val parsedQty = qtyText.replace(",", ".").toDoubleOrNull() ?: 0.0
    val isOver = allowedReturnQty != null && parsedQty > allowedReturnQty + 0.0001

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = PureWhite,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("تعديل البند", fontWeight = FontWeight.Bold, color = TextPrimary)
                IconButton(onClick = onDelete) {
                    Icon(Icons.Default.Delete, contentDescription = "حذف", tint = ErrorRed)
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = item.productName + (item.size?.let { " ($it)" } ?: ""),
                    fontWeight = FontWeight.SemiBold,
                    color = DeepTealDark
                )
                OutlinedTextField(
                    value = qtyText,
                    onValueChange = { qtyText = it },
                    label = { Text(if (item.isPipe) "الكمية (بالمتر)" else "الكمية") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = priceText,
                    onValueChange = { priceText = it },
                    label = { Text("السعر الصافي (ج.م)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
                if (isOver && allowedReturnQty != null) {
                    Surface(color = ErrorRedLight, shape = RoundedCornerShape(8.dp)) {
                        Text(
                            text = "تنبيه: الكمية أكبر من المسحوب (${PipeUnitRule.formatQuantityWithUnit(allowedReturnQty, item.productName)}) — يمكنك الحفظ رغم ذلك.",
                            fontSize = 11.sp,
                            color = ErrorRed,
                            modifier = Modifier.padding(8.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val p = SpreadsheetImporter.parsePrice(priceText) ?: item.unitFinalPrice
                    onSave(parsedQty, p)
                },
                colors = ButtonDefaults.buttonColors(containerColor = DeepTeal)
            ) {
                Text("حفظ")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("إلغاء", color = TextSecondary) }
        }
    )
}

@Composable
private fun SavedInvoicesListDialog(
    savedInvoices: List<InvoiceWithItems>,
    onDismiss: () -> Unit,
    onOpen: (InvoiceWithItems) -> Unit,
    onDelete: (InvoiceWithItems) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = PureWhite,
        title = { Text("الفواتير المحفوظة (${savedInvoices.size})", fontWeight = FontWeight.Bold, color = TextPrimary) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (savedInvoices.isEmpty()) {
                    Text("لا توجد فواتير محفوظة بعد.", color = TextSecondary, fontSize = 12.sp)
                } else {
                    savedInvoices.forEach { inv ->
                        val dateStr = SimpleDateFormat("dd/MM/yyyy", Locale.ENGLISH).format(Date(inv.invoice.createdAt))
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onOpen(inv) },
                            color = SoftBackground,
                            border = BorderStroke(1.dp, CardBorder),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "#${inv.invoice.id} • ${inv.invoice.customerName ?: "عميل نقدي"}",
                                        fontWeight = FontWeight.Bold,
                                        color = TextPrimary,
                                        fontSize = 13.sp
                                    )
                                    Text(
                                        text = "$dateStr • الباقي النهائي: ${inv.finalSettlementBalance.toPlainString()} ج.م",
                                        color = DeepTeal,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                IconButton(onClick = { onDelete(inv) }, modifier = Modifier.size(30.dp)) {
                                    Icon(Icons.Default.Delete, contentDescription = "حذف", tint = ErrorRed, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("إغلاق", color = DeepTeal, fontWeight = FontWeight.Bold) }
        }
    )
}
