package com.plumbingstore.app.ui.catalogs

import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Collections
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.plumbingstore.app.data.local.CatalogType
import com.plumbingstore.app.data.local.CatalogWithFiles
import com.plumbingstore.app.data.repository.StoreRepository
import com.plumbingstore.app.ui.theme.CardBorder
import com.plumbingstore.app.ui.theme.DeepTeal
import com.plumbingstore.app.ui.theme.DeepTealLight
import com.plumbingstore.app.ui.theme.ErrorRed
import com.plumbingstore.app.ui.theme.PureWhite
import com.plumbingstore.app.ui.theme.SoftBackground
import com.plumbingstore.app.ui.theme.TextPrimary
import com.plumbingstore.app.ui.theme.TextSecondary
import com.plumbingstore.app.util.WhatsAppShareHelper
import kotlinx.coroutines.launch
import java.io.File

private val WhatsAppGreen = Color(0xFF1E9E54)

@Composable
fun CatalogsScreen(
    repository: StoreRepository,
    snackbarHostState: SnackbarHostState
) {
    val context = LocalContext.current
    val viewModel: CatalogsViewModel = viewModel(factory = CatalogsViewModel.Factory(repository))
    val catalogs by viewModel.catalogs.collectAsState()
    val scope = rememberCoroutineScope()

    var selectedAlbum by remember { mutableStateOf<CatalogWithFiles?>(null) }
    var selectedPdfCatalog by remember { mutableStateOf<CatalogWithFiles?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.messages.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(SoftBackground)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp)
        ) {
            Text(
                text = "كتالوجات الشركات",
                style = MaterialTheme.typography.titleLarge,
                color = DeepTeal,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(12.dp))

            if (catalogs.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = "لا توجد كتالوجات مرفوعة بعد. اضغط على زر (+) لإضافة صور أو ملف PDF.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(bottom = 80.dp)
                ) {
                    items(catalogs, key = { it.catalog.id }) { item ->
                        val isPdf = item.catalog.type == CatalogType.PDF
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (isPdf) {
                                        val pdfFile = item.files.firstOrNull()?.filePath?.let { File(it) }
                                        if (pdfFile != null && pdfFile.exists()) {
                                            selectedPdfCatalog = item
                                        } else {
                                            scope.launch {
                                                snackbarHostState.showSnackbar("ملف الـ PDF غير موجود.")
                                            }
                                        }
                                    } else {
                                        selectedAlbum = item
                                    }
                                },
                            colors = CardDefaults.cardColors(containerColor = PureWhite),
                            border = BorderStroke(1.dp, CardBorder),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val cover = item.catalog.coverImagePath?.let { File(it) }
                                if (!isPdf && cover != null && cover.exists()) {
                                    AsyncImage(
                                        model = cover,
                                        contentDescription = item.catalog.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(64.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                    )
                                } else {
                                    Icon(
                                        imageVector = if (isPdf) Icons.Default.PictureAsPdf else Icons.Default.Collections,
                                        contentDescription = null,
                                        tint = if (isPdf) ErrorRed else DeepTeal,
                                        modifier = Modifier.size(44.dp)
                                    )
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.catalog.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = TextPrimary,
                                        fontWeight = FontWeight.Bold
                                    )
                                    val subtitle = buildString {
                                        if (!item.catalog.companyName.isNullOrBlank()) {
                                            append(item.catalog.companyName)
                                            append(" • ")
                                        }
                                        append(if (isPdf) "ملف PDF" else "${item.files.size} صور")
                                    }
                                    Text(
                                        text = subtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary
                                    )
                                }

                                // إرسال الكتالوج مباشرة عبر واتساب
                                IconButton(
                                    onClick = {
                                        val filesToShare = item.files.sortedBy { it.sortOrder }.map { File(it.filePath) }
                                        val caption = buildString {
                                            append("كتالوج: ${item.catalog.title}")
                                            item.catalog.companyName?.takeIf { it.isNotBlank() }?.let {
                                                append(" ($it)")
                                            }
                                        }
                                        if (isPdf) {
                                            filesToShare.firstOrNull()?.let { pdfFile ->
                                                WhatsAppShareHelper.shareFileToWhatsApp(
                                                    context = context,
                                                    file = pdfFile,
                                                    mimeType = "application/pdf",
                                                    caption = caption
                                                )
                                            }
                                        } else {
                                            WhatsAppShareHelper.shareMultipleFilesToWhatsApp(
                                                context = context,
                                                files = filesToShare,
                                                mimeType = "image/*",
                                                caption = caption
                                            )
                                        }
                                    }
                                ) {
                                    Icon(
                                        Icons.Default.Share,
                                        contentDescription = "إرسال الكتالوج عبر واتساب",
                                        tint = WhatsAppGreen
                                    )
                                }

                                IconButton(onClick = { viewModel.deleteCatalog(item) }) {
                                    Icon(Icons.Default.Delete, contentDescription = "حذف", tint = ErrorRed)
                                }
                            }
                        }
                    }
                }
            }
        }

        // زر (+) العائم لإضافة كتالوج جديد مباشرة من صفحة الكتالوجات
        FloatingActionButton(
            onClick = { showAddDialog = true },
            containerColor = DeepTeal,
            contentColor = PureWhite,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(20.dp)
        ) {
            Icon(Icons.Default.Add, contentDescription = "إضافة كتالوج")
        }
    }

    if (showAddDialog) {
        AddCatalogDialog(
            onDismiss = { showAddDialog = false },
            onUploadImages = { title, company, uris ->
                viewModel.createImageAlbumCatalog(context, title, company, uris)
                showAddDialog = false
            },
            onUploadPdf = { title, company, pdfUri ->
                viewModel.createPdfCatalog(context, title, company, pdfUri)
                showAddDialog = false
            }
        )
    }

    selectedPdfCatalog?.let { pdfCatalog ->
        val pdfFile = pdfCatalog.files.firstOrNull()?.filePath?.let { File(it) }
        if (pdfFile != null && pdfFile.exists()) {
            InAppPdfCatalogViewer(
                title = pdfCatalog.catalog.title,
                pdfFile = pdfFile,
                onDismiss = { selectedPdfCatalog = null },
                onShare = {
                    WhatsAppShareHelper.shareFileToWhatsApp(
                        context = context,
                        file = pdfFile,
                        mimeType = "application/pdf",
                        caption = pdfCatalog.catalog.title
                    )
                }
            )
        }
    }

    selectedAlbum?.let { album ->
        AlertDialog(
            onDismissRequest = { selectedAlbum = null },
            containerColor = PureWhite,
            title = { Text(album.catalog.title, fontWeight = FontWeight.Bold, color = TextPrimary) },
            text = {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.height(420.dp)
                ) {
                    items(album.files.sortedBy { it.sortOrder }, key = { it.id }) { fileEntity ->
                        val img = File(fileEntity.filePath)
                        if (img.exists()) {
                            AsyncImage(
                                model = img,
                                contentDescription = fileEntity.caption,
                                contentScale = ContentScale.FillWidth,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val imgs = album.files.sortedBy { it.sortOrder }.map { File(it.filePath) }
                        WhatsAppShareHelper.shareMultipleFilesToWhatsApp(
                            context = context,
                            files = imgs,
                            mimeType = "image/*",
                            caption = "كتالوج: ${album.catalog.title}"
                        )
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = WhatsAppGreen)
                ) {
                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("إرسال الكتالوج واتساب")
                }
            },
            dismissButton = {
                TextButton(onClick = { selectedAlbum = null }) {
                    Text("إغلاق", color = DeepTeal)
                }
            }
        )
    }
}

@Composable
private fun AddCatalogDialog(
    onDismiss: () -> Unit,
    onUploadImages: (title: String, company: String?, uris: List<Uri>) -> Unit,
    onUploadPdf: (title: String, company: String?, pdfUri: Uri) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var company by remember { mutableStateOf("") }
    var isPdfMode by remember { mutableStateOf(false) }
    var selectedImageUris by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var selectedPdfUri by remember { mutableStateOf<Uri?>(null) }

    val multiImagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetMultipleContents()
    ) { uris ->
        if (uris.isNotEmpty()) selectedImageUris = uris
    }

    val pdfPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) selectedPdfUri = uri
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = PureWhite,
        title = {
            Text("إضافة كتالوج جديد", fontWeight = FontWeight.Bold, color = TextPrimary)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("عنوان الكتالوج *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = company,
                    onValueChange = { company = it },
                    label = { Text("اسم الشركة (اختياري)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { isPdfMode = false },
                        modifier = Modifier.weight(1f),
                        border = BorderStroke(1.dp, if (!isPdfMode) DeepTeal else CardBorder)
                    ) {
                        Text("ألبوم صور", color = if (!isPdfMode) DeepTeal else TextSecondary)
                    }
                    OutlinedButton(
                        onClick = { isPdfMode = true },
                        modifier = Modifier.weight(1f),
                        border = BorderStroke(1.dp, if (isPdfMode) DeepTeal else CardBorder)
                    ) {
                        Text("ملف PDF", color = if (isPdfMode) DeepTeal else TextSecondary)
                    }
                }

                if (!isPdfMode) {
                    Button(
                        onClick = { multiImagePicker.launch("image/*") },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = DeepTealLight)
                    ) {
                        Icon(Icons.Default.Collections, contentDescription = null, tint = DeepTeal)
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (selectedImageUris.isEmpty()) "اختيار صور الكتالوج" else "تم اختيار ${selectedImageUris.size} صورة",
                            color = DeepTeal
                        )
                    }
                } else {
                    Button(
                        onClick = { pdfPicker.launch(arrayOf("application/pdf")) },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = DeepTealLight)
                    ) {
                        Icon(Icons.Default.PictureAsPdf, contentDescription = null, tint = DeepTeal)
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (selectedPdfUri == null) "اختيار ملف PDF" else "تم اختيار ملف PDF",
                            color = DeepTeal
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (!isPdfMode && selectedImageUris.isNotEmpty()) {
                        onUploadImages(title, company, selectedImageUris)
                    } else if (isPdfMode && selectedPdfUri != null) {
                        onUploadPdf(title, company, selectedPdfUri!!)
                    }
                },
                enabled = title.isNotBlank() && ((!isPdfMode && selectedImageUris.isNotEmpty()) || (isPdfMode && selectedPdfUri != null)),
                colors = ButtonDefaults.buttonColors(containerColor = DeepTeal)
            ) {
                Text("حفظ الكتالوج")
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
private fun InAppPdfCatalogViewer(
    title: String,
    pdfFile: File,
    onDismiss: () -> Unit,
    onShare: () -> Unit
) {
    var pageCount by remember(pdfFile) { mutableIntStateOf(0) }
    var currentPage by remember(pdfFile) { mutableIntStateOf(0) }
    var renderedBitmap by remember(pdfFile) { mutableStateOf<Bitmap?>(null) }
    var scale by remember(pdfFile) { mutableFloatStateOf(1f) }
    var offsetX by remember(pdfFile) { mutableFloatStateOf(0f) }
    var offsetY by remember(pdfFile) { mutableFloatStateOf(0f) }

    val rendererHolder = remember(pdfFile) {
        runCatching {
            val pfd = ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY)
            val renderer = PdfRenderer(pfd)
            pageCount = renderer.pageCount
            pfd to renderer
        }.getOrNull()
    }

    DisposableEffect(rendererHolder) {
        onDispose {
            runCatching { rendererHolder?.second?.close() }
            runCatching { rendererHolder?.first?.close() }
        }
    }

    LaunchedEffect(rendererHolder, currentPage) {
        val renderer = rendererHolder?.second ?: return@LaunchedEffect
        if (currentPage !in 0 until renderer.pageCount) return@LaunchedEffect
        scale = 1f
        offsetX = 0f
        offsetY = 0f
        renderedBitmap = withContext(Dispatchers.IO) {
            renderer.openPage(currentPage).use { page ->
                val bmpWidth = (page.width * 2).coerceAtMost(2200)
                val bmpHeight = (page.height * 2).coerceAtMost(3200)
                val bitmap = Bitmap.createBitmap(bmpWidth, bmpHeight, Bitmap.Config.ARGB_8888)
                bitmap.eraseColor(android.graphics.Color.WHITE)
                page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                bitmap
            }
        }
    }

    androidx.compose.ui.window.Dialog(
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF182222))
        ) {
            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(DeepTeal)
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "إغلاق", tint = PureWhite)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        color = PureWhite,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1
                    )
                    Text(
                        text = if (pageCount > 0) "صفحة ${currentPage + 1} من $pageCount" else "جاري الفتح...",
                        color = PureWhite.copy(alpha = 0.85f),
                        style = MaterialTheme.typography.labelSmall
                    )
                }
                IconButton(onClick = onShare) {
                    Icon(Icons.Default.Share, contentDescription = "مشاركة", tint = PureWhite)
                }
            }

            // Zoomable + Swipeable PDF page canvas (السحب يمين للتالي وشمال للسابق عند عدم التكبير)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .pointerInput(currentPage, pageCount, scale) {
                        if (scale <= 1.05f) {
                            var totalDrag = 0f
                            detectHorizontalDragGestures(
                                onDragStart = { totalDrag = 0f },
                                onHorizontalDrag = { _, dragAmount ->
                                    totalDrag += dragAmount
                                },
                                onDragEnd = {
                                    if (totalDrag > 60f && currentPage < pageCount - 1) {
                                        currentPage++
                                    } else if (totalDrag < -60f && currentPage > 0) {
                                        currentPage--
                                    }
                                    totalDrag = 0f
                                }
                            )
                        } else {
                            detectTransformGestures { _, pan, zoom, _ ->
                                val nextScale = (scale * zoom).coerceIn(1f, 4f)
                                scale = nextScale
                                if (nextScale > 1f) {
                                    offsetX += pan.x
                                    offsetY += pan.y
                                } else {
                                    offsetX = 0f
                                    offsetY = 0f
                                }
                            }
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                val bmp = renderedBitmap
                if (bmp != null) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "صفحة الكتالوج",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(8.dp)
                            .graphicsLayer(
                                scaleX = scale,
                                scaleY = scale,
                                translationX = offsetX,
                                translationY = offsetY
                            )
                    )
                } else {
                    Text("جاري عرض الصفحة...", color = PureWhite)
                }
            }

            // Bottom page & zoom controls
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF0E1717))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { if (currentPage > 0) currentPage-- },
                        enabled = currentPage > 0,
                        border = BorderStroke(1.dp, PureWhite.copy(alpha = 0.35f))
                    ) {
                        Text("السابق", color = PureWhite)
                    }
                    Text(
                        text = if (pageCount > 0) "${currentPage + 1} / $pageCount" else "-",
                        color = Color(0xFF80CBC4),
                        fontWeight = FontWeight.Bold
                    )
                    OutlinedButton(
                        onClick = { if (currentPage < pageCount - 1) currentPage++ },
                        enabled = currentPage < pageCount - 1,
                        border = BorderStroke(1.dp, PureWhite.copy(alpha = 0.35f))
                    ) {
                        Text("التالي", color = PureWhite)
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { scale = (scale - 0.5f).coerceAtLeast(1f) }) {
                        Icon(Icons.Default.ZoomOut, contentDescription = "تصغير", tint = PureWhite)
                    }
                    IconButton(onClick = { scale = (scale + 0.5f).coerceAtMost(4f) }) {
                        Icon(Icons.Default.ZoomIn, contentDescription = "تكبير", tint = PureWhite)
                    }
                }
            }
        }
    }
}
