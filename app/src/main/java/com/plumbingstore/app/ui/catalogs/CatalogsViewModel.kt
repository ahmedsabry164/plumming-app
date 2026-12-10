package com.plumbingstore.app.ui.catalogs

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.plumbingstore.app.data.local.CatalogType
import com.plumbingstore.app.data.local.CatalogWithFiles
import com.plumbingstore.app.data.repository.StoreRepository
import com.plumbingstore.app.util.FileStorageHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class CatalogsViewModel(
    private val repository: StoreRepository
) : ViewModel() {

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    val catalogs: StateFlow<List<CatalogWithFiles>> = repository
        .observeAllCatalogsWithFiles()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList()
        )

    fun createImageAlbumCatalog(
        context: Context,
        title: String,
        companyName: String?,
        imageUris: List<Uri>
    ) {
        val trimmedTitle = title.trim()
        if (trimmedTitle.isBlank() || imageUris.isEmpty()) return

        viewModelScope.launch {
            runCatching {
                val savedPaths = withContext(Dispatchers.IO) {
                    imageUris.mapNotNull { uri ->
                        FileStorageHelper.copyUriToInternalStorage(
                            context = context,
                            sourceUri = uri,
                            subDirectory = FileStorageHelper.DIR_CATALOG_IMAGES,
                            fallbackExtension = "jpg"
                        )
                    }
                }
                if (savedPaths.isEmpty()) error("تعذر حفظ الصور المختارة.")

                repository.createCatalogWithFiles(
                    title = trimmedTitle,
                    companyName = companyName?.trim()?.ifBlank { null },
                    type = CatalogType.IMAGE_ALBUM,
                    coverImagePath = savedPaths.first(),
                    filePathsWithCaptions = savedPaths.map { it to null }
                )
            }.onSuccess {
                _messages.tryEmit("تم إضافة ألبوم الكتالوج بنجاح.")
            }.onFailure { err ->
                _messages.tryEmit(err.message ?: "تعذر حفظ الكتالوج.")
            }
        }
    }

    fun createPdfCatalog(
        context: Context,
        title: String,
        companyName: String?,
        pdfUri: Uri
    ) {
        val trimmedTitle = title.trim()
        if (trimmedTitle.isBlank()) return

        viewModelScope.launch {
            runCatching {
                val savedPdfPath = withContext(Dispatchers.IO) {
                    FileStorageHelper.copyUriToInternalStorage(
                        context = context,
                        sourceUri = pdfUri,
                        subDirectory = FileStorageHelper.DIR_CATALOG_PDFS,
                        fallbackExtension = "pdf"
                    )
                } ?: error("تعذر حفظ ملف الـ PDF المختار.")

                repository.createCatalogWithFiles(
                    title = trimmedTitle,
                    companyName = companyName?.trim()?.ifBlank { null },
                    type = CatalogType.PDF,
                    coverImagePath = null,
                    filePathsWithCaptions = listOf(savedPdfPath to null)
                )
            }.onSuccess {
                _messages.tryEmit("تم رفع كتالوج الـ PDF بنجاح.")
            }.onFailure { err ->
                _messages.tryEmit(err.message ?: "تعذر رفع ملف الـ PDF.")
            }
        }
    }

    fun deleteCatalog(catalogWithFiles: CatalogWithFiles) {
        viewModelScope.launch {
            runCatching {
                repository.deleteCatalog(catalogWithFiles)
                FileStorageHelper.deleteInternalFile(catalogWithFiles.catalog.coverImagePath)
                catalogWithFiles.files.forEach { FileStorageHelper.deleteInternalFile(it.filePath) }
            }.onSuccess {
                _messages.tryEmit("تم حذف الكتالوج (${catalogWithFiles.catalog.title}).")
            }
        }
    }

    class Factory(private val repository: StoreRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return CatalogsViewModel(repository) as T
        }
    }
}
