package com.plumbingstore.app.ui.backup

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.plumbingstore.app.data.repository.StoreRepository
import com.plumbingstore.app.util.AppUpdateManager
import com.plumbingstore.app.util.BackupRestoreManager
import com.plumbingstore.app.util.GitHubReleaseInfo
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

data class BackupUiState(
    val productCount: Int = 0,
    val companyCount: Int = 0,
    val catalogCount: Int = 0,
    val invoiceCount: Int = 0,
    val lastBackupMeta: LastBackupMeta? = null,
    val isBusy: Boolean = false,
    val busyMessage: String? = null,
    val githubRepoSlug: String = "",
    val latestReleaseInfo: GitHubReleaseInfo? = null,
    val updateDownloadProgress: Int? = null
)

class BackupViewModel(
    repository: StoreRepository
) : ViewModel() {

    private val _localState = MutableStateFlow(LocalBackupState())
    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    private val countsFlow = combine(
        repository.observeProductCount(),
        repository.observeAllCompanies(),
        repository.observeCatalogCount(),
        repository.observeInvoiceCount()
    ) { products, companies, catalogs, invoices ->
        CountsSnapshot(
            productCount = products,
            companyCount = companies.size,
            catalogCount = catalogs,
            invoiceCount = invoices
        )
    }

    val uiState: StateFlow<BackupUiState> = combine(
        countsFlow,
        _localState
    ) { counts, local ->
        BackupUiState(
            productCount = counts.productCount,
            companyCount = counts.companyCount,
            catalogCount = counts.catalogCount,
            invoiceCount = counts.invoiceCount,
            lastBackupMeta = local.lastBackupMeta,
            isBusy = local.isBusy,
            busyMessage = local.busyMessage,
            githubRepoSlug = local.githubRepoSlug,
            latestReleaseInfo = local.latestReleaseInfo,
            updateDownloadProgress = local.updateDownloadProgress
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = BackupUiState()
    )

    fun initialize(context: Context) {
        val savedRepo = AppUpdateManager.getSavedRepoSlug(context)
        val lastMeta = BackupRestoreManager.getLastBackupMeta(context)
        _localState.update {
            it.copy(
                githubRepoSlug = if (savedRepo.isNotBlank()) savedRepo else it.githubRepoSlug,
                lastBackupMeta = lastMeta
            )
        }
    }

    fun backupToGoogleDrive(context: Context) {
        viewModelScope.launch {
            setBusy(true, "جاري ضغط قاعدة البيانات والصور والكتالوجات...")
            val result = BackupRestoreManager.createShareableBackupZipFile(context)
            setBusy(false)
            result.onSuccess { zipFile ->
                BackupRestoreManager.launchGoogleDriveUpload(context, zipFile)
                _localState.update {
                    it.copy(lastBackupMeta = BackupRestoreManager.getLastBackupMeta(context))
                }
            }.onFailure { err ->
                emitMessage(err.message ?: "تعذر تجهيز النسخة الاحتياطية لـ Google Drive.")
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

    fun restoreBackupZip(context: Context, sourceUri: Uri) {
        viewModelScope.launch {
            setBusy(true, "جاري استرجاع البيانات والصور من النسخة الاحتياطية...")
            val result = BackupRestoreManager.restoreBackupZip(context, sourceUri)
            setBusy(false)
            result.onSuccess { summary ->
                emitMessage("تم استرجاع النسخة الاحتياطية بنجاح (${summary.filesRestored} ملف).")
            }.onFailure { err ->
                emitMessage(err.message ?: "فشل استرجاع النسخة الاحتياطية.")
            }
        }
    }

    // ==================== تحديث التطبيق التلقائي ====================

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
            }.onFailure { err ->
                emitMessage(err.message ?: "تعذر التحقق من التحديثات.")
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
            result.onFailure { err ->
                emitMessage(err.message ?: "تعذر تحميل أو تثبيت التحديث.")
            }
        }
    }

    fun installLocalApkUpdate(context: Context, apkUri: Uri) {
        viewModelScope.launch {
            setBusy(true, "جاري تجهيز ملف التحديث للتثبيت...")
            val result = AppUpdateManager.installApkFromUri(context, apkUri)
            setBusy(false)
            result.onFailure { err ->
                emitMessage(err.message ?: "تعذر تثبيت ملف الـ APK.")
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
        val companyCount: Int,
        val catalogCount: Int,
        val invoiceCount: Int
    )

    private data class LocalBackupState(
        val lastBackupMeta: LastBackupMeta? = null,
        val isBusy: Boolean = false,
        val busyMessage: String? = null,
        val githubRepoSlug: String = "",
        val latestReleaseInfo: GitHubReleaseInfo? = null,
        val updateDownloadProgress: Int? = null
    )

    class Factory(private val repository: StoreRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return BackupViewModel(repository) as T
        }
    }
}
