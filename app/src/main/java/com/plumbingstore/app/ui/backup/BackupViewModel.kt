package com.plumbingstore.app.ui.backup

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.plumbingstore.app.data.local.CompanyEntity
import com.plumbingstore.app.data.local.ProductEntity
import com.plumbingstore.app.data.repository.StoreRepository
import com.plumbingstore.app.util.BackupRestoreManager
import com.plumbingstore.app.util.CompanyFileTransferHelper
import com.plumbingstore.app.util.LastBackupMeta
import com.plumbingstore.app.util.WhatsAppShareHelper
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class BackupUiState(
    val productCount: Int = 0,
    val companyCount: Int = 0,
    val catalogCount: Int = 0,
    val invoiceCount: Int = 0,
    val companies: List<CompanyEntity> = emptyList(),
    val products: List<ProductEntity> = emptyList(),
    val lastBackupMeta: LastBackupMeta? = null,
    val isBusy: Boolean = false,
    val busyMessage: String? = null
)

class BackupViewModel(
    private val repository: StoreRepository
) : ViewModel() {

    private val _localState = MutableStateFlow(LocalBackupState())
    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    private val countsFlow = combine(
        repository.observeProductCount(),
        repository.observeAllCompanies(),
        repository.observeCatalogCount(),
        repository.observeInvoiceCount(),
        repository.observeAllProducts()
    ) { productCount, companies, catalogCount, invoiceCount, products ->
        CountsSnapshot(
            productCount = productCount,
            companies = companies,
            catalogCount = catalogCount,
            invoiceCount = invoiceCount,
            products = products
        )
    }

    val uiState: StateFlow<BackupUiState> = combine(
        countsFlow,
        _localState
    ) { counts, local ->
        BackupUiState(
            productCount = counts.productCount,
            companyCount = counts.companies.size,
            catalogCount = counts.catalogCount,
            invoiceCount = counts.invoiceCount,
            companies = counts.companies,
            products = counts.products,
            lastBackupMeta = local.lastBackupMeta,
            isBusy = local.isBusy,
            busyMessage = local.busyMessage
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = BackupUiState()
    )

    fun initialize(context: Context) {
        val lastMeta = BackupRestoreManager.getLastBackupMeta(context)
        _localState.update { it.copy(lastBackupMeta = lastMeta) }
    }

    fun uploadFullBackupToDrive(context: Context, useTimestampName: Boolean) {
        viewModelScope.launch {
            setBusy(true, "جاري تجهيز ملف قاعدة البيانات للرفع على Google Drive...")
            val result = BackupRestoreManager.createShareableBackupZipFile(context)
            setBusy(false)
            result.onSuccess { zipFile ->
                val targetFile = if (useTimestampName) {
                    zipFile
                } else {
                    val fixed = java.io.File(zipFile.parentFile, "PlumbingStore_Backup.zip")
                    zipFile.copyTo(fixed, overwrite = true)
                    fixed
                }
                CompanyFileTransferHelper.markFileUploaded(context, targetFile.name)
                BackupRestoreManager.launchGoogleDriveUpload(context, targetFile)
                _localState.update {
                    it.copy(lastBackupMeta = BackupRestoreManager.getLastBackupMeta(context))
                }
            }.onFailure { err ->
                emitMessage(err.message ?: "تعذر تجهيز النسخة الاحتياطية لـ Google Drive.")
            }
        }
    }

    fun uploadCompanyFileToDrive(
        context: Context,
        company: CompanyEntity,
        companyProducts: List<ProductEntity>,
        useTimestampName: Boolean
    ) {
        viewModelScope.launch {
            setBusy(true, "جاري تجهيز ملف شركة (${company.name})...")
            val baseName = CompanyFileTransferHelper.buildCompanyFileName(company.name)
            val fileName = if (useTimestampName) {
                val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                baseName.removeSuffix(".plumbing") + "_$stamp.plumbing"
            } else {
                baseName
            }
            val res = CompanyFileTransferHelper.exportCompanyToPlumbingFile(
                context = context,
                company = company,
                products = companyProducts,
                customFileName = fileName
            )
            setBusy(false)
            res.onSuccess { file ->
                CompanyFileTransferHelper.markFileUploaded(context, file.name)
                BackupRestoreManager.launchGoogleDriveUpload(context, file)
            }.onFailure { err ->
                emitMessage(err.message ?: "تعذر تجهيز ملف الشركة.")
            }
        }
    }

    fun createLocalBackupZip(context: Context, destinationUri: Uri) {
        viewModelScope.launch {
            setBusy(true, "جاري إنشاء ملف النسخة الاحتياطية (ZIP)...")
            val result = BackupRestoreManager.createBackupZip(context, destinationUri)
            setBusy(false)
            result.onSuccess { summary ->
                val sizeKb = (summary.totalBytes / 1024L).coerceAtLeast(1L)
                _localState.update {
                    it.copy(lastBackupMeta = BackupRestoreManager.getLastBackupMeta(context))
                }
                emitMessage("تم حفظ النسخة الاحتياطية بنجاح (${summary.filesArchived} ملف • $sizeKb KB).")
            }.onFailure { err ->
                emitMessage(err.message ?: "فشل إنشاء النسخة الاحتياطية.")
            }
        }
    }

    fun shareBackupToWhatsApp(context: Context) {
        viewModelScope.launch {
            setBusy(true, "جاري تجهيز النسخة الاحتياطية للإرسال عبر واتساب...")
            val result = BackupRestoreManager.createShareableBackupZipFile(context)
            setBusy(false)
            result.onSuccess { zipFile ->
                WhatsAppShareHelper.shareFileToWhatsApp(
                    context = context,
                    file = zipFile,
                    mimeType = "application/zip",
                    caption = "نسخة احتياطية كاملة - دليل السباكة والصحي"
                )
            }.onFailure { err ->
                emitMessage(err.message ?: "تعذر مشاركة النسخة الاحتياطية.")
            }
        }
    }

    fun restoreAnyBackupOrCompanyFile(context: Context, sourceUri: Uri) {
        viewModelScope.launch {
            setBusy(true, "جاري قراءة واسترجاع الملف المختار...")
            // جرّب أولاً كملف شركة (.plumbing / JSON)
            val companyRes = CompanyFileTransferHelper.importCompanyFromPlumbingUri(context, sourceUri, repository)
            if (companyRes.isSuccess) {
                setBusy(false)
                val (compName, summary) = companyRes.getOrThrow()
                emitMessage("تم استيراد ملف شركة ($compName): إضافة ${summary.insertedCount}، تحديث ${summary.updatedCount}.")
                return@launch
            }

            // وإلا استرجعه كنسخة احتياطية كاملة (.zip)
            val zipRes = BackupRestoreManager.restoreBackupZip(context, sourceUri)
            setBusy(false)
            zipRes.onSuccess { summary ->
                emitMessage("تم استرجاع قاعدة البيانات الكاملة بنجاح (${summary.filesRestored} ملف).")
            }.onFailure { err ->
                emitMessage(err.message ?: "تعذر قراءة الملف المختار. تأكد أنه ملف نسخة احتياطية (.zip) أو ملف شركة (.plumbing).")
            }
        }
    }

    private fun setBusy(busy: Boolean, message: String? = null) {
        _localState.update { it.copy(isBusy = busy, busyMessage = if (busy) message else null) }
    }

    private fun emitMessage(message: String) {
        _messages.tryEmit(message)
    }

    private data class CountsSnapshot(
        val productCount: Int,
        val companies: List<CompanyEntity>,
        val catalogCount: Int,
        val invoiceCount: Int,
        val products: List<ProductEntity>
    )

    private data class LocalBackupState(
        val lastBackupMeta: LastBackupMeta? = null,
        val isBusy: Boolean = false,
        val busyMessage: String? = null
    )

    class Factory(private val repository: StoreRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return BackupViewModel(repository) as T
        }
    }
}
