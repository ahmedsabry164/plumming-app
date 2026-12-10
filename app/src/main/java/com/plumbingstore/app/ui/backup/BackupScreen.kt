package com.plumbingstore.app.ui.backup

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Download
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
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
    var pendingRestoreFromDrive by remember { mutableStateOf(false) }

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

    val backupRestorer = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            pendingRestoreFromDrive = false
            pendingRestoreUri = uri
        }
    }

    val drivePrefs = remember(context) {
        context.getSharedPreferences("drive_restore_prefs", Context.MODE_PRIVATE)
    }

    val driveBackupRestorer = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val uri = result.data?.data
            if (uri != null) {
                if (uri.authority?.contains("docs.storage") == true) {
                    drivePrefs.edit().putString("last_drive_uri", uri.toString()).apply()
                }
                pendingRestoreFromDrive = true
                pendingRestoreUri = uri
            }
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
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "نسخة احتياطية كاملة (.zip)",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary
                        )
                        Text(
                            text = "تشمل قاعدة البيانات كاملة مع الأصناف والشركات والفواتير والكتالوجات والصور.",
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

                        // 1. إرسال قاعدة بيانات كاملة عبر الواتساب (.zip)
                        Button(
                            onClick = { viewModel.shareBackupToWhatsApp(context) },
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = WhatsAppGreen),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(19.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("إرسال قاعدة بيانات كاملة عبر الواتساب", fontWeight = FontWeight.Bold)
                        }

                        // 2. حفظ النسخة على جوجل درايف (.zip)
                        Button(
                            onClick = { viewModel.backupToGoogleDrive(context) },
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = DeepTeal),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.CloudUpload, contentDescription = null, modifier = Modifier.size(19.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("حفظ النسخة على جوجل درايف", fontWeight = FontWeight.Bold)
                        }

                        // 3. استرجاع نسخة من جوجل درايف (.zip)
                        OutlinedButton(
                            onClick = {
                                val driveDirectIntent = Intent(Intent.ACTION_GET_CONTENT).apply {
                                    addCategory(Intent.CATEGORY_OPENABLE)
                                    type = "*/*"
                                    putExtra(
                                        Intent.EXTRA_MIME_TYPES,
                                        arrayOf(
                                            "application/zip",
                                            "application/x-zip-compressed",
                                            "application/octet-stream"
                                        )
                                    )
                                    setPackage("com.google.android.apps.docs")
                                }
                                val canOpenDriveDirectly = context.packageManager.queryIntentActivities(
                                    driveDirectIntent,
                                    PackageManager.MATCH_DEFAULT_ONLY
                                ).isNotEmpty()

                                if (canOpenDriveDirectly) {
                                    driveBackupRestorer.launch(driveDirectIntent)
                                } else {
                                    val savedDriveUri = drivePrefs.getString("last_drive_uri", null)
                                        ?.let { runCatching { Uri.parse(it) }.getOrNull() }
                                    val fallbackIntent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                                        addCategory(Intent.CATEGORY_OPENABLE)
                                        type = "*/*"
                                        putExtra(
                                            Intent.EXTRA_MIME_TYPES,
                                            arrayOf(
                                                "application/zip",
                                                "application/x-zip-compressed",
                                                "application/octet-stream"
                                            )
                                        )
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && savedDriveUri != null) {
                                            putExtra(DocumentsContract.EXTRA_INITIAL_URI, savedDriveUri)
                                        }
                                    }
                                    driveBackupRestorer.launch(fallbackIntent)
                                }
                            },
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                            border = BorderStroke(1.5.dp, DeepTeal),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.CloudDownload, contentDescription = null, tint = DeepTeal, modifier = Modifier.size(19.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("استرجاع نسخة من جوجل درايف", color = DeepTeal, fontWeight = FontWeight.Bold)
                        }

                        // 4. تحميل نسخة على الجهاز (.zip)
                        Button(
                            onClick = {
                                val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                                localBackupCreator.launch("PlumbingStore_Backup_$stamp.zip")
                            },
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = DeepTealDark),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(19.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("تحميل نسخة على الجهاز (.zip)", fontWeight = FontWeight.Bold)
                        }

                        // 5. استرجاع النسخة من الجهاز (.zip)
                        OutlinedButton(
                            onClick = {
                                backupRestorer.launch(
                                    arrayOf(
                                        "application/zip",
                                        "application/x-zip-compressed",
                                        "application/octet-stream",
                                        "*/*"
                                    )
                                )
                            },
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                            border = BorderStroke(1.5.dp, WarningOrange),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.Restore, contentDescription = null, tint = WarningOrange, modifier = Modifier.size(19.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("استرجاع النسخة من الجهاز (.zip)", color = WarningOrange, fontWeight = FontWeight.Bold)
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

    pendingRestoreUri?.let { uri ->
        AlertDialog(
            onDismissRequest = { pendingRestoreUri = null },
            containerColor = PureWhite,
            title = {
                Text(
                    text = if (pendingRestoreFromDrive) "استرجاع نسخة من جوجل درايف" else "تأكيد استرجاع النسخة الاحتياطية",
                    fontWeight = FontWeight.Bold,
                    color = WarningOrange
                )
            },
            text = {
                Text(
                    text = "سيتم استبدال قاعدة البيانات والصور والكتالوجات الحالية بمحتوى ملف النسخة الاحتياطية المختار (.zip). هل تريد المتابعة؟",
                    color = TextPrimary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.restoreBackupZip(context, uri)
                        pendingRestoreUri = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = WarningOrange)
                ) {
                    Text("نعم، استرجاع الآن")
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
