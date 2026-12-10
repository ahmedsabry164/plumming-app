package com.plumbingstore.app.ui.database

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.plumbingstore.app.data.local.CompanyEntity
import com.plumbingstore.app.data.local.ProductEntity
import com.plumbingstore.app.data.repository.ImportMode
import com.plumbingstore.app.data.repository.ImportProductRow
import com.plumbingstore.app.data.repository.StoreRepository
import com.plumbingstore.app.util.AppUpdateManager
import com.plumbingstore.app.util.BackupRestoreManager
import com.plumbingstore.app.util.ColumnMapping
import com.plumbingstore.app.util.FileStorageHelper
import com.plumbingstore.app.util.GitHubReleaseInfo
import com.plumbingstore.app.util.ParsedSpreadsheet
import com.plumbingstore.app.util.QuickListDraftItem
import com.plumbingstore.app.util.QuickListParser
import com.plumbingstore.app.util.SpreadsheetImporter
import com.plumbingstore.app.util.WhatsAppShareHelper
import kotlinx.coroutines.Dispatchers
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
import kotlinx.coroutines.withContext
import java.math.BigDecimal

data class DatabaseUiState(
    val productCount: Int = 0,
    val companyCount: Int = 0,
    val catalogCount: Int = 0,
    val invoiceCount: Int = 0,
    val companies: List<CompanyEntity> = emptyList(),
    val products: List<ProductEntity> = emptyList(),
    val isBusy: Boolean = false,
    val busyMessage: String? = null,
    val parsedSpreadsheet: ParsedSpreadsheet? = null,
    val columnMapping: ColumnMapping = ColumnMapping(),
    val importMode: ImportMode = ImportMode.UPDATE_EXISTING,
    val importTargetCompany: String = "",
    val importDiscount1: String = "",
    val importDiscount2: String = "",
    val quickListCompany: String = "",
    val quickListDiscount1: String = "",
    val quickListDiscount2: String = "",
    val quickListDrafts: List<QuickListDraftItem> = emptyList(),
    val githubRepoSlug: String = "",
    val latestReleaseInfo: GitHubReleaseInfo? = null,
    val updateDownloadProgress: Int? = null
)

class DatabaseViewModel(
    private val repository: StoreRepository
) : ViewModel() {

    private val _localState = MutableStateFlow(LocalDatabaseState())
    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    private val countsAndListsFlow = combine(
        repository.observeProductCount(),
        repository.observeAllCompanies(),
        repository.observeCatalogCount(),
        repository.observeInvoiceCount(),
        repository.observeAllProducts()
    ) { productCount, companies, catalogCount, invoiceCount, products ->
        DataSnapshot(
            productCount = productCount,
            companies = companies,
            catalogCount = catalogCount,
            invoiceCount = invoiceCount,
            products = products
        )
    }

    val uiState: StateFlow<DatabaseUiState> = combine(
        countsAndListsFlow,
        _localState
    ) { snapshot, local ->
        DatabaseUiState(
            productCount = snapshot.productCount,
            companyCount = snapshot.companies.size,
            catalogCount = snapshot.catalogCount,
            invoiceCount = snapshot.invoiceCount,
            companies = snapshot.companies,
            products = snapshot.products,
            isBusy = local.isBusy,
            busyMessage = local.busyMessage,
            parsedSpreadsheet = local.parsedSpreadsheet,
            columnMapping = local.columnMapping,
            importMode = local.importMode,
            importTargetCompany = local.importTargetCompany,
            importDiscount1 = local.importDiscount1,
            importDiscount2 = local.importDiscount2,
            quickListCompany = local.quickListCompany,
            quickListDiscount1 = local.quickListDiscount1,
            quickListDiscount2 = local.quickListDiscount2,
            quickListDrafts = local.quickListDrafts,
            githubRepoSlug = local.githubRepoSlug,
            latestReleaseInfo = local.latestReleaseInfo,
            updateDownloadProgress = local.updateDownloadProgress
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = DatabaseUiState()
    )

    fun initUpdaterConfig(context: Context) {
        val saved = AppUpdateManager.getSavedRepoSlug(context)
        if (saved.isNotBlank() && _localState.value.githubRepoSlug.isBlank()) {
            _localState.update { it.copy(githubRepoSlug = saved) }
        }
    }

    // ==================== استيراد شيت الأسعار ====================

    fun loadSpreadsheet(context: Context, uri: Uri, preselectedCompany: CompanyEntity? = null) {
        viewModelScope.launch {
            setBusy(true, "جاري قراءة ملف الأسعار...")
            val result = withContext(Dispatchers.IO) {
                SpreadsheetImporter.parseUri(context, uri)
            }
            setBusy(false)
            result.onSuccess { parsed ->
                val suggested = SpreadsheetImporter.suggestColumnMapping(parsed.headers)
                _localState.update {
                    it.copy(
                        parsedSpreadsheet = parsed,
                        columnMapping = suggested,
                        importMode = ImportMode.UPDATE_EXISTING,
                        importTargetCompany = preselectedCompany?.name.orEmpty(),
                        importDiscount1 = preselectedCompany?.defaultDiscountPercent
                            ?.takeIf { d -> d > 0.0 }?.toString()?.removeSuffix(".0").orEmpty(),
                        importDiscount2 = preselectedCompany?.secondDiscountPercent
                            ?.takeIf { d -> d > 0.0 }?.toString()?.removeSuffix(".0").orEmpty()
                    )
                }
            }.onFailure { error ->
                emitMessage(error.message ?: "تعذر قراءة الملف.")
            }
        }
    }

    fun updateColumnMapping(mapping: ColumnMapping) {
        _localState.update { it.copy(columnMapping = mapping) }
    }

    fun updateImportMode(mode: ImportMode) {
        _localState.update { it.copy(importMode = mode) }
    }

    fun updateImportTargetCompany(company: String, existingList: List<CompanyEntity>) {
        val matched = existingList.firstOrNull { it.name.equals(company.trim(), ignoreCase = true) }
        _localState.update {
            it.copy(
                importTargetCompany = company,
                importDiscount1 = matched?.defaultDiscountPercent
                    ?.takeIf { d -> d > 0.0 }?.toString()?.removeSuffix(".0") ?: it.importDiscount1,
                importDiscount2 = matched?.secondDiscountPercent
                    ?.takeIf { d -> d > 0.0 }?.toString()?.removeSuffix(".0") ?: it.importDiscount2
            )
        }
    }

    fun updateImportDiscounts(d1: String, d2: String) {
        _localState.update { it.copy(importDiscount1 = d1, importDiscount2 = d2) }
    }

    fun dismissImportDialog() {
        _localState.update {
            it.copy(
                parsedSpreadsheet = null,
                columnMapping = ColumnMapping()
            )
        }
    }

    fun confirmSpreadsheetImport() {
        val current = _localState.value
        val parsed = current.parsedSpreadsheet ?: return
        val mapping = current.columnMapping
        if (!mapping.isValid) {
            emitMessage("يجب تحديد عمود (الاسم) وعمود (سعر اللستة) على الأقل.")
            return
        }

        val targetCompany = current.importTargetCompany.trim()
        val d1 = SpreadsheetImporter.parsePrice(current.importDiscount1)?.toDouble() ?: 0.0
        val d2 = SpreadsheetImporter.parsePrice(current.importDiscount2)?.toDouble() ?: 0.0

        viewModelScope.launch {
            setBusy(true, "جاري استيراد الأصناف إلى قاعدة البيانات...")
            val rows = withContext(Dispatchers.Default) {
                SpreadsheetImporter.mapToImportRows(
                    spreadsheet = parsed,
                    mapping = mapping,
                    overrideCompanyName = targetCompany.ifBlank { null }
                )
            }
            if (rows.isEmpty()) {
                setBusy(false)
                emitMessage("لم يتم العثور على صفوف صالحة تحتوي على اسم وسعر.")
                return@launch
            }

            runCatching {
                if (targetCompany.isNotBlank()) {
                    repository.saveCompanyDiscount(
                        name = targetCompany,
                        discountPercent = d1,
                        secondDiscountPercent = d2
                    )
                }
                repository.importProducts(rows, current.importMode)
            }.onSuccess { summary ->
                dismissImportDialog()
                emitMessage(
                    "تم الاستيراد بنجاح: إضافة ${summary.insertedCount}، تحديث ${summary.updatedCount}، تخطي ${summary.skippedCount}"
                )
            }.onFailure { error ->
                emitMessage(error.message ?: "حدث خطأ أثناء استيراد البيانات.")
            }
            setBusy(false)
        }
    }

    // ==================== إدخال لستة سريعة (كتابة / صوت / لصق) ====================

    fun prepareQuickListForCompany(company: CompanyEntity?) {
        _localState.update {
            it.copy(
                quickListCompany = company?.name.orEmpty(),
                quickListDiscount1 = company?.defaultDiscountPercent
                    ?.takeIf { d -> d > 0.0 }?.toString()?.removeSuffix(".0").orEmpty(),
                quickListDiscount2 = company?.secondDiscountPercent
                    ?.takeIf { d -> d > 0.0 }?.toString()?.removeSuffix(".0").orEmpty()
            )
        }
    }

    fun updateQuickListCompany(company: String, existingList: List<CompanyEntity>) {
        val matched = existingList.firstOrNull { it.name.equals(company.trim(), ignoreCase = true) }
        _localState.update {
            it.copy(
                quickListCompany = company,
                quickListDiscount1 = matched?.defaultDiscountPercent
                    ?.takeIf { d -> d > 0.0 }?.toString()?.removeSuffix(".0") ?: it.quickListDiscount1,
                quickListDiscount2 = matched?.secondDiscountPercent
                    ?.takeIf { d -> d > 0.0 }?.toString()?.removeSuffix(".0") ?: it.quickListDiscount2
            )
        }
    }

    fun updateQuickListDiscounts(d1: String, d2: String) {
        _localState.update { it.copy(quickListDiscount1 = d1, quickListDiscount2 = d2) }
    }

    fun parseAndAddQuickListText(rawText: String) {
        val parsed = QuickListParser.parseInput(rawText)
        if (parsed.isEmpty()) {
            emitMessage("لم يتم التعرف على بنود صالحة في النص.")
            return
        }
        _localState.update { it.copy(quickListDrafts = it.quickListDrafts + parsed) }
    }

    fun addEmptyQuickListRow() {
        _localState.update {
            it.copy(quickListDrafts = it.quickListDrafts + QuickListDraftItem())
        }
    }

    fun updateQuickListRow(updated: QuickListDraftItem) {
        _localState.update { state ->
            state.copy(
                quickListDrafts = state.quickListDrafts.map { item ->
                    if (item.id == updated.id) updated else item
                }
            )
        }
    }

    fun removeQuickListRow(id: Long) {
        _localState.update { state ->
            state.copy(quickListDrafts = state.quickListDrafts.filterNot { it.id == id })
        }
    }

    fun clearQuickList() {
        _localState.update { it.copy(quickListDrafts = emptyList()) }
    }

    fun saveQuickList(onSaved: () -> Unit = {}) {
        val current = _localState.value
        val sharedCompany = current.quickListCompany.trim()
        val d1 = SpreadsheetImporter.parsePrice(current.quickListDiscount1)?.toDouble() ?: 0.0
        val d2 = SpreadsheetImporter.parsePrice(current.quickListDiscount2)?.toDouble() ?: 0.0

        val importRows = current.quickListDrafts.mapNotNull { draft ->
            val name = draft.name.trim()
            val listPrice = SpreadsheetImporter.parsePrice(draft.listPriceText)
            if (name.isBlank() || listPrice == null) return@mapNotNull null

            val wholesalePrice = SpreadsheetImporter.parsePrice(draft.wholesalePriceText)
            ImportProductRow(
                name = name,
                code = null,
                companyName = sharedCompany.ifBlank { null },
                size = draft.size.trim().ifBlank { null },
                listPrice = listPrice,
                wholesalePrice = wholesalePrice
            )
        }

        if (importRows.isEmpty()) {
            emitMessage("يرجى التأكد من وجود اسم وسعر قطعة صحيح لبند واحد على الأقل.")
            return
        }

        viewModelScope.launch {
            setBusy(true, "جاري حفظ وتحديث اللستة...")
            runCatching {
                if (sharedCompany.isNotBlank()) {
                    repository.saveCompanyDiscount(
                        name = sharedCompany,
                        discountPercent = d1,
                        secondDiscountPercent = d2
                    )
                }
                repository.importProducts(importRows, ImportMode.UPDATE_EXISTING)
            }.onSuccess { summary ->
                _localState.update { it.copy(quickListDrafts = emptyList()) }
                onSaved()
                emitMessage(
                    "تم حفظ اللستة: إضافة ${summary.insertedCount}، تحديث ${summary.updatedCount}، تخطي ${summary.skippedCount}"
                )
            }.onFailure { error ->
                emitMessage(error.message ?: "تعذر حفظ اللستة.")
            }
            setBusy(false)
        }
    }

    // ==================== إدارة خصومات الشركات (الخصم الأول + الخصم الثاني) ====================

    fun saveCompany(
        name: String,
        discountPercent: Double,
        secondDiscountPercent: Double = 0.0,
        existingId: Long = 0L
    ) {
        val trimmedName = name.trim()
        if (trimmedName.isBlank()) {
            emitMessage("يرجى إدخال اسم الشركة.")
            return
        }
        if (discountPercent < 0.0 || discountPercent > 100.0 ||
            secondDiscountPercent < 0.0 || secondDiscountPercent > 100.0
        ) {
            emitMessage("نسب الخصم يجب أن تكون بين 0% و 100%.")
            return
        }
        viewModelScope.launch {
            runCatching {
                repository.saveCompanyDiscount(
                    name = trimmedName,
                    discountPercent = discountPercent,
                    secondDiscountPercent = secondDiscountPercent,
                    existingId = existingId
                )
            }.onSuccess {
                emitMessage(if (existingId == 0L) "تمت إضافة قاعدة بيانات الشركة." else "تم تحديث خصومات الشركة.")
            }.onFailure { error ->
                emitMessage(error.message ?: "تعذر حفظ بيانات الشركة.")
            }
        }
    }

    fun deleteCompany(company: CompanyEntity) {
        viewModelScope.launch {
            runCatching {
                repository.deleteCompany(company)
            }.onSuccess {
                emitMessage("تم حذف الشركة (${company.name}).")
            }.onFailure { error ->
                emitMessage(error.message ?: "تعذر حذف الشركة.")
            }
        }
    }

    // ==================== إدارة الأصناف يدوياً ====================

    fun saveProduct(
        context: Context,
        id: Long = 0L,
        code: String?,
        name: String,
        companyName: String?,
        size: String?,
        listPrice: BigDecimal,
        wholesalePrice: BigDecimal?,
        existingImagePath: String?,
        newImageUri: Uri?,
        category: String? = null
    ) {
        val trimmedName = name.trim()
        if (trimmedName.isBlank()) {
            emitMessage("يرجى إدخال اسم الصنف.")
            return
        }

        viewModelScope.launch {
            setBusy(true, "جاري حفظ الصنف...")
            runCatching {
                val finalImagePath = if (newImageUri != null) {
                    val copied = withContext(Dispatchers.IO) {
                        FileStorageHelper.copyUriToInternalStorage(
                            context = context,
                            sourceUri = newImageUri,
                            subDirectory = FileStorageHelper.DIR_PRODUCT_IMAGES,
                            fallbackExtension = "jpg"
                        )
                    }
                    if (copied != null && !existingImagePath.isNullOrBlank() && existingImagePath != copied) {
                        FileStorageHelper.deleteInternalFile(existingImagePath)
                    }
                    copied ?: existingImagePath
                } else {
                    existingImagePath
                }

                repository.saveProduct(
                    id = id,
                    code = code?.trim()?.ifBlank { null },
                    name = trimmedName,
                    companyName = companyName?.trim()?.ifBlank { null },
                    size = size?.trim()?.ifBlank { null },
                    listPrice = listPrice,
                    wholesalePrice = wholesalePrice,
                    imagePath = finalImagePath,
                    category = category
                )
            }.onSuccess {
                emitMessage(if (id == 0L) "تمت إضافة الصنف بنجاح." else "تم تحديث بيانات الصنف.")
            }.onFailure { error ->
                emitMessage(error.message ?: "تعذر حفظ الصنف.")
            }
            setBusy(false)
        }
    }

    fun deleteProduct(product: ProductEntity) {
        viewModelScope.launch {
            runCatching {
                repository.deleteProduct(product)
                FileStorageHelper.deleteInternalFile(product.imagePath)
            }.onSuccess {
                emitMessage("تم حذف الصنف (${product.name}).")
            }.onFailure { error ->
                emitMessage(error.message ?: "تعذر حذف الصنف.")
            }
        }
    }

    // ==================== النسخ الاحتياطي والاسترجاع والمشاركة على واتساب ====================

    fun createBackupZip(context: Context, destinationUri: Uri) {
        viewModelScope.launch {
            setBusy(true, "جاري إنشاء النسخة الاحتياطية (ZIP)...")
            val result = BackupRestoreManager.createBackupZip(context, destinationUri)
            setBusy(false)
            result.onSuccess { summary ->
                val sizeKb = (summary.totalBytes / 1024L).coerceAtLeast(1L)
                emitMessage("تم حفظ النسخة الاحتياطية بنجاح (${summary.filesArchived} ملف • $sizeKb KB).")
            }.onFailure { error ->
                emitMessage(error.message ?: "فشل إنشاء النسخة الاحتياطية.")
            }
        }
    }

    fun shareFullBackupToWhatsApp(context: Context) {
        viewModelScope.launch {
            setBusy(true, "جاري تجهيز ملف قاعدة البيانات للإرسال عبر واتساب...")
            val result = BackupRestoreManager.createShareableBackupZipFile(context)
            setBusy(false)
            result.onSuccess { zipFile ->
                WhatsAppShareHelper.shareFileToWhatsApp(
                    context = context,
                    file = zipFile,
                    mimeType = "application/zip",
                    caption = "نسخة احتياطية كاملة - قاعدة بيانات دليل السباكة والصحي"
                )
            }.onFailure { error ->
                emitMessage(error.message ?: "تعذر تجهيز النسخة الاحتياطية للمشاركة.")
            }
        }
    }

    fun restoreBackupZip(context: Context, sourceUri: Uri) {
        viewModelScope.launch {
            setBusy(true, "جاري استرجاع النسخة الاحتياطية...")
            val result = BackupRestoreManager.restoreBackupZip(context, sourceUri)
            setBusy(false)
            result.onSuccess { summary ->
                emitMessage("تم استرجاع النسخة الاحتياطية بنجاح (${summary.filesRestored} ملف).")
            }.onFailure { error ->
                emitMessage(error.message ?: "فشل استرجاع النسخة الاحتياطية.")
            }
        }
    }

    // ==================== تحديث التطبيق التلقائي (GitHub Releases / APK) ====================

    fun updateGithubRepoSlug(context: Context, value: String) {
        _localState.update { it.copy(githubRepoSlug = value) }
        AppUpdateManager.saveRepoSlug(context, value)
    }

    fun checkForAppUpdates(context: Context) {
        val repo = _localState.value.githubRepoSlug.trim()
        if (repo.isBlank()) {
            emitMessage("أدخل اسم مستودع GitHub أولاً (مثال: username/PlumbingStoreApp).")
            return
        }
        AppUpdateManager.saveRepoSlug(context, repo)

        viewModelScope.launch {
            setBusy(true, "جاري البحث عن تحديثات جديدة على GitHub...")
            val result = AppUpdateManager.checkLatestGitHubRelease(repo)
            setBusy(false)
            result.onSuccess { release ->
                _localState.update { it.copy(latestReleaseInfo = release) }
                if (release.isNewerThanCurrent) {
                    emitMessage("يتوفر تحديث جديد (${release.tagName})!")
                } else {
                    emitMessage("أنت تستخدم أحدث إصدار حالياً (${AppUpdateManager.getCurrentVersionName()}).")
                }
            }.onFailure { error ->
                emitMessage(error.message ?: "تعذر التحقق من التحديثات.")
            }
        }
    }

    fun downloadAndInstallLatestRelease(context: Context) {
        val url = _localState.value.latestReleaseInfo?.apkDownloadUrl
        if (url.isNullOrBlank()) {
            emitMessage("لا يوجد رابط APK مباشر في هذا الإصدار.")
            return
        }

        viewModelScope.launch {
            _localState.update { it.copy(updateDownloadProgress = 0) }
            val result = AppUpdateManager.downloadAndInstallApk(context, url) { pct ->
                _localState.update { it.copy(updateDownloadProgress = pct) }
            }
            _localState.update { it.copy(updateDownloadProgress = null) }
            result.onFailure { error ->
                emitMessage(error.message ?: "تعذر تحميل أو تثبيت التحديث.")
            }
        }
    }

    fun installLocalApkUpdate(context: Context, apkUri: Uri) {
        viewModelScope.launch {
            setBusy(true, "جاري تجهيز ملف التحديث للتثبيت...")
            val result = AppUpdateManager.installApkFromUri(context, apkUri)
            setBusy(false)
            result.onFailure { error ->
                emitMessage(error.message ?: "تعذر تثبيت ملف الـ APK.")
            }
        }
    }

    private fun setBusy(busy: Boolean, message: String? = null) {
        _localState.update { it.copy(isBusy = busy, busyMessage = if (busy) message else null) }
    }

    private fun emitMessage(message: String) {
        _messages.tryEmit(message)
    }

    private data class DataSnapshot(
        val productCount: Int,
        val companies: List<CompanyEntity>,
        val catalogCount: Int,
        val invoiceCount: Int,
        val products: List<ProductEntity>
    )

    private data class LocalDatabaseState(
        val isBusy: Boolean = false,
        val busyMessage: String? = null,
        val parsedSpreadsheet: ParsedSpreadsheet? = null,
        val columnMapping: ColumnMapping = ColumnMapping(),
        val importMode: ImportMode = ImportMode.UPDATE_EXISTING,
        val importTargetCompany: String = "",
        val importDiscount1: String = "",
        val importDiscount2: String = "",
        val quickListCompany: String = "",
        val quickListDiscount1: String = "",
        val quickListDiscount2: String = "",
        val quickListDrafts: List<QuickListDraftItem> = emptyList(),
        val githubRepoSlug: String = "",
        val latestReleaseInfo: GitHubReleaseInfo? = null,
        val updateDownloadProgress: Int? = null
    )

    class Factory(private val repository: StoreRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return DatabaseViewModel(repository) as T
        }
    }
}
