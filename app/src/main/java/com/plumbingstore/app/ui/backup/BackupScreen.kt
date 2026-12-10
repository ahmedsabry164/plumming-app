package com.plumbingstore.app.ui.backup

import android.net.Uri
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.plumbingstore.app.data.local.CompanyEntity
import com.plumbingstore.app.data.repository.StoreRepository
import com.plumbingstore.app.ui.theme.CardBorder
import com.plumbingstore.app.ui.theme.DeepTeal
import com.plumbingstore.app.ui.theme.DeepTealDark
import com.plumbingstore.app.ui.theme.DeepTealLight
import com.plumbingstore.app.ui.theme.PureWhite
import com.plumbingstore.app.ui.theme.SoftBackground
import com.plumbingstore.app.ui.theme.TextPrimary
import com.plumbingstore.app.ui.theme.TextSecondary
import com.plumbingstore.app.ui.theme.WarningOrange
import com.plumbingstore.app.util.ArabicVoicePlumbingNormalizer
import com.plumbingstore.app.util.CompanyFileTransferHelper
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val WhatsAppGreen = Color(0xFF1E9E54)

@Composable
fun BackupScreen(
    repository: StoreRepository,
    snackbarHostState: SnackbarHostState,
    onBack: () -> Unit = {}
) {
    val context = LocalContext.current
    val viewModel: BackupViewModel = viewModel(
        factory = BackupViewModel.Factory(repository)
    )
    val uiState by viewModel.uiState.collectAsState()

    var pendingRestoreUri by remember { mutableStateOf<Uri?>(null) }
    var showOverwriteFullDialog by remember { mutableStateOf(false) }
    var showCompanyPickerDialog by remember { mutableStateOf(false) }
    var pendingOverwriteCompany by remember { mutableStateOf<CompanyEntity?>(null) }

    LaunchedEffect(Unit) {
        viewModel.initialize(context)
        viewModel.messages.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    val localBackupCreator = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        if (uri != null) {
            viewModel.createLocalBackupZip(context, uri)
        }
    }

    val anyFileRestorer = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            pendingRestoreUri = uri
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(SoftBackground)
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع", tint = DeepTeal)
                    }
                    Text(
                        text = "الباك أب (النسخ الاحتياطي)",
                        style = MaterialTheme.typography.titleLarge,
                        color = DeepTeal,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = PureWhite),
                    border = BorderStroke(1.dp, CardBorder),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(11.dp)
                    ) {
                        Text(
                            text = "نسخة احتياطية كاملة (.zip) وملفات الشركات",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary
                        )
                        Text(
                            text = "تشمل قاعدة البيانات كاملة مع الأصناف والشركات والفواتير والكتالوجات، أو ملف مستقل لكل شركة.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            BackupStatPill("الأصناف", uiState.productCount.toString(), Modifier.weight(1f))
                            BackupStatPill("الشركات", uiState.companyCount.toString(), Modifier.weight(1f))
                            BackupStatPill("الكتالوجات", uiState.catalogCount.toString(), Modifier.weight(1f))
                            BackupStatPill("الفواتير", uiState.invoiceCount.toString(), Modifier.weight(1f))
                        }

                        // 1. فتح مجلد Database Plumbing App على جوجل درايف مباشرة
                        Button(
                            onClick = { CompanyFileTransferHelper.openDriveDatabaseFolder(context) },
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = DeepTeal),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(19.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("فتح مجلد جوجل درايف (Database)", fontWeight = FontWeight.Bold)
                        }

                        // 2. رفع قاعدة البيانات كاملة إلى جوجل درايف (مع سؤال Overwrite لو موجودة بنفس الاسم)
                        OutlinedButton(
                            onClick = {
                                if (CompanyFileTransferHelper.wasFileUploadedBefore(context, "PlumbingStore_Backup.zip")) {
                                    showOverwriteFullDialog = true
                                } else {
                                    viewModel.uploadFullBackupToDrive(context, useTimestampName = false)
                                }
                            },
                            modifier = Modifier.fillMaxWidth().height(46.dp),
                            border = BorderStroke(1.5.dp, DeepTeal),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.CloudUpload, contentDescription = null, tint = DeepTeal, modifier = Modifier.size(19.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("حفظ النسخة الكاملة على جوجل درايف", color = DeepTeal, fontWeight = FontWeight.Bold)
                        }

                        // 3. رفع ملف شركة معينة على جوجل درايف (.plumbing)
                        OutlinedButton(
                            onClick = { showCompanyPickerDialog = true },
                            modifier = Modifier.fillMaxWidth().height(46.dp),
                            border = BorderStroke(1.5.dp, DeepTealDark),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.Business, contentDescription = null, tint = DeepTealDark, modifier = Modifier.size(19.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("رفع ملف شركة محددة على جوجل درايف", color = DeepTealDark, fontWeight = FontWeight.Bold)
                        }

                        // 4. إرسال قاعدة بيانات كاملة عبر الواتساب (.zip)
                        Button(
                            onClick = { viewModel.shareBackupToWhatsApp(context) },
                            modifier = Modifier.fillMaxWidth().height(46.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = WhatsAppGreen),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(19.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("إرسال قاعدة بيانات كاملة عبر الواتساب", fontWeight = FontWeight.Bold)
                        }

                        // 5. تحميل نسخة على الجهاز (.zip)
                        Button(
                            onClick = {
                                val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                                localBackupCreator.launch("PlumbingStore_Backup_$stamp.zip")
                            },
                            modifier = Modifier.fillMaxWidth().height(46.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = DeepTealDark),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(19.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("تحميل نسخة على الجهاز (.zip)", fontWeight = FontWeight.Bold)
                        }

                        // 6. استرجاع نسخة (.zip) أو استيراد ملف شركة (.plumbing)
                        OutlinedButton(
                            onClick = { anyFileRestorer.launch(arrayOf("*/*")) },
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                            border = BorderStroke(1.5.dp, WarningOrange),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.Restore, contentDescription = null, tint = WarningOrange, modifier = Modifier.size(19.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("استرجاع نسخة (.zip) أو ملف شركة", color = WarningOrange, fontWeight = FontWeight.Bold)
                        }

                        uiState.lastBackupMeta?.let { meta ->
                            val dateFormatted = SimpleDateFormat("yyyy-MM-dd • hh:mm a", Locale.US)
                                .format(Date(meta.timestampMillis))
                            val sizeKb = (meta.sizeBytes / 1024L).coerceAtLeast(1L)
                            Surface(
                                color = DeepTealLight,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "آخر نسخة احتياطية: $dateFormatted (${meta.targetLabel} • $sizeKb KB)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = DeepTealDark,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }
                    }
                }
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

    // سؤال Overwrite للنسخة الكاملة
    if (showOverwriteFullDialog) {
        AlertDialog(
            onDismissRequest = { showOverwriteFullDialog = false },
            containerColor = PureWhite,
            title = { Text("الملف موجود بنفس الاسم", fontWeight = FontWeight.Bold, color = WarningOrange) },
            text = {
                Text(
                    "سبق رفع ملف باسم (PlumbingStore_Backup.zip) على جوجل درايف. هل تريد عمل Overwrite (استبدال بنفس الاسم) أم حفظه باسم جديد بالتاريخ؟",
                    color = TextPrimary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showOverwriteFullDialog = false
                        viewModel.uploadFullBackupToDrive(context, useTimestampName = false)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = DeepTeal)
                ) {
                    Text("استبدال (Overwrite)")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showOverwriteFullDialog = false
                        viewModel.uploadFullBackupToDrive(context, useTimestampName = true)
                    }
                ) {
                    Text("حفظ باسم جديد", color = DeepTealDark, fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    // اختيار شركة لرفع ملفها الخاص
    if (showCompanyPickerDialog) {
        AlertDialog(
            onDismissRequest = { showCompanyPickerDialog = false },
            containerColor = PureWhite,
            title = { Text("اختر الشركة لرفع ملفها", fontWeight = FontWeight.Bold, color = TextPrimary) },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (uiState.companies.isEmpty()) {
                        Text("لا توجد شركات مسجلة بعد.", color = TextSecondary, fontSize = 12.sp)
                    } else {
                        uiState.companies.forEach { comp ->
                            val fileName = CompanyFileTransferHelper.buildCompanyFileName(comp.name)
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        showCompanyPickerDialog = false
                                        if (CompanyFileTransferHelper.wasFileUploadedBefore(context, fileName)) {
                                            pendingOverwriteCompany = comp
                                        } else {
                                            val prods = uiState.products.filter {
                                                ArabicVoicePlumbingNormalizer.normalizeText(it.companyName) ==
                                                    ArabicVoicePlumbingNormalizer.normalizeText(comp.name)
                                            }
                                            viewModel.uploadCompanyFileToDrive(context, comp, prods, useTimestampName = false)
                                        }
                                    },
                                color = SoftBackground,
                                border = BorderStroke(1.dp, CardBorder),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(comp.name, fontWeight = FontWeight.Bold, color = TextPrimary)
                                    Text(fileName, fontSize = 11.sp, color = DeepTeal)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showCompanyPickerDialog = false }) {
                    Text("إغلاق", color = TextSecondary)
                }
            }
        )
    }

    // سؤال Overwrite لملف الشركة
    pendingOverwriteCompany?.let { comp ->
        val fileName = CompanyFileTransferHelper.buildCompanyFileName(comp.name)
        val prods = uiState.products.filter {
            ArabicVoicePlumbingNormalizer.normalizeText(it.companyName) ==
                ArabicVoicePlumbingNormalizer.normalizeText(comp.name)
        }
        AlertDialog(
            onDismissRequest = { pendingOverwriteCompany = null },
            containerColor = PureWhite,
            title = { Text("ملف الشركة موجود مسبقاً", fontWeight = FontWeight.Bold, color = WarningOrange) },
            text = {
                Text(
                    "سبق رفع ملف ($fileName) على جوجل درايف. هل تريد عمل Overwrite (استبدال بنفس الاسم) أم حفظه باسم جديد بالتاريخ؟",
                    color = TextPrimary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingOverwriteCompany = null
                        viewModel.uploadCompanyFileToDrive(context, comp, prods, useTimestampName = false)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = DeepTeal)
                ) {
                    Text("استبدال (Overwrite)")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        pendingOverwriteCompany = null
                        viewModel.uploadCompanyFileToDrive(context, comp, prods, useTimestampName = true)
                    }
                ) {
                    Text("حفظ باسم جديد", color = DeepTealDark, fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    pendingRestoreUri?.let { uri ->
        AlertDialog(
            onDismissRequest = { pendingRestoreUri = null },
            containerColor = PureWhite,
            title = {
                Text(
                    text = "تأكيد استرجاع / استيراد الملف",
                    fontWeight = FontWeight.Bold,
                    color = WarningOrange
                )
            },
            text = {
                Text(
                    text = "إذا كان الملف نسخة كاملة (.zip) سيتم استبدال قاعدة البيانات الحالية، وإذا كان ملف شركة (.plumbing) سيتم تحديث وإضافة أصناف تلك الشركة. هل تريد المتابعة؟",
                    color = TextPrimary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.restoreAnyBackupOrCompanyFile(context, uri)
                        pendingRestoreUri = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = WarningOrange)
                ) {
                    Text("نعم، تنفيذ الآن")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingRestoreUri = null }) {
                    Text("إلغاء", color = TextSecondary)
                }
            }
        )
    }
}

@Composable
private fun BackupStatPill(label: String, value: String, modifier: Modifier = Modifier) {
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
            Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = DeepTeal)
            Text(label, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
        }
    }
}
