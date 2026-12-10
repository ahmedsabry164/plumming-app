package com.plumbingstore.app.ui.settings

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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.InstallMobile
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.plumbingstore.app.ui.theme.CardBorder
import com.plumbingstore.app.ui.theme.DeepTeal
import com.plumbingstore.app.ui.theme.DeepTealDark
import com.plumbingstore.app.ui.theme.DeepTealLight
import com.plumbingstore.app.ui.theme.ErrorRed
import com.plumbingstore.app.ui.theme.PureWhite
import com.plumbingstore.app.ui.theme.SoftBackground
import com.plumbingstore.app.ui.theme.TextPrimary
import com.plumbingstore.app.ui.theme.TextSecondary
import com.plumbingstore.app.ui.theme.WarningOrange
import com.plumbingstore.app.util.AppUpdateManager
import com.plumbingstore.app.util.GitHubReleaseInfo
import com.plumbingstore.app.util.GitHubRepoEntry
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
    onOpenDatabase: () -> Unit,
    onOpenBackup: () -> Unit,
    onOpenUpdate: () -> Unit,
    onBack: () -> Unit = {}
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SoftBackground)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "الإعدادات",
            style = MaterialTheme.typography.titleLarge,
            color = DeepTeal,
            fontWeight = FontWeight.Bold
        )

        SettingsOptionCard(
            title = "البيانات",
            subtitle = "مربعات الشركات والأقسام وقوائم الأسعار وإضافة البنود",
            icon = Icons.Default.Storage,
            iconTint = DeepTeal,
            iconBg = DeepTealLight,
            onClick = onOpenDatabase
        )

        SettingsOptionCard(
            title = "الباك أب",
            subtitle = "إرسال واتساب، حفظ جوجل درايف، تحميل على الجهاز، واسترجاع .zip",
            icon = Icons.Default.CloudUpload,
            iconTint = DeepTeal,
            iconBg = DeepTealLight,
            onClick = onOpenBackup
        )

        SettingsOptionCard(
            title = "التحديث",
            subtitle = "تحديث التطبيق تلقائياً من GitHub وإدارة المستودعات (v${AppUpdateManager.getCurrentVersionName()})",
            icon = Icons.Default.SystemUpdate,
            iconTint = WarningOrange,
            iconBg = Color(0xFFFFFBEB),
            onClick = onOpenUpdate
        )
    }
}

@Composable
private fun SettingsOptionCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    iconTint: Color,
    iconBg: Color,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = PureWhite),
        border = BorderStroke(1.dp, CardBorder),
        shape = RoundedCornerShape(16.dp)
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                color = iconBg,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.size(46.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(24.dp))
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }
        }
    }
}

@Composable
fun AppUpdateScreen(
    snackbarHostState: SnackbarHostState,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var repos by remember { mutableStateOf(AppUpdateManager.getSavedRepos(context)) }
    var activeRepoId by remember { mutableStateOf(AppUpdateManager.getActiveRepoId(context)) }
    var isChecking by remember { mutableStateOf(false) }
    var downloadProgress by remember { mutableStateOf<Int?>(null) }
    var latestRelease by remember { mutableStateOf<GitHubReleaseInfo?>(null) }
    var showRepoDialog by remember { mutableStateOf(false) }
    var editingRepo by remember { mutableStateOf<GitHubRepoEntry?>(null) }

    val activeRepo = repos.firstOrNull { it.id == activeRepoId } ?: repos.firstOrNull()

    val localApkPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val res = AppUpdateManager.installApkFromUri(context, uri)
                res.onFailure { snackbarHostState.showSnackbar(it.message ?: "تعذر تثبيت ملف APK.") }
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
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 92.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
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
                        text = "التحديث",
                        style = MaterialTheme.typography.titleLarge,
                        color = DeepTeal,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // بطاقة فحص وتثبيت التحديث التلقائي
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = PureWhite),
                    border = BorderStroke(1.dp, CardBorder),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "تحديث التطبيق تلقائياً",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary
                        )
                        Text(
                            text = "الإصدار الحالي: v${AppUpdateManager.getCurrentVersionName()}",
                            style = MaterialTheme.typography.bodySmall,
                            color = DeepTeal,
                            fontWeight = FontWeight.Bold
                        )
                        Surface(
                            color = SoftBackground,
                            shape = RoundedCornerShape(20.dp),
                            border = BorderStroke(1.dp, CardBorder)
                        ) {
                            Text(
                                text = activeRepo?.slug ?: "لا يوجد مستودع متصل",
                                style = MaterialTheme.typography.labelMedium,
                                color = DeepTealDark,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                            )
                        }

                        Button(
                            onClick = {
                                val slug = activeRepo?.slug
                                if (slug.isNullOrBlank()) {
                                    scope.launch { snackbarHostState.showSnackbar("أضف مستودع GitHub أولاً من زر (+).") }
                                    return@Button
                                }
                                scope.launch {
                                    isChecking = true
                                    val result = AppUpdateManager.checkLatestGitHubRelease(slug)
                                    isChecking = false
                                    result.onSuccess { release ->
                                        latestRelease = release
                                        if (release.isNewerThanCurrent) {
                                            snackbarHostState.showSnackbar("يتوفر تحديث جديد (${release.tagName})!")
                                        } else {
                                            snackbarHostState.showSnackbar("التطبيق محدث لآخر إصدار (v${AppUpdateManager.getCurrentVersionName()}).")
                                        }
                                    }.onFailure { err ->
                                        snackbarHostState.showSnackbar(err.message ?: "تعذر فحص التحديثات.")
                                    }
                                }
                            },
                            enabled = !isChecking && downloadProgress == null,
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = DeepTeal),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            if (isChecking) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    color = PureWhite,
                                    strokeWidth = 2.dp
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("جاري الفحص...")
                            } else {
                                Icon(Icons.Default.SystemUpdate, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("البحث عن تحديث جديد وتثبيته", fontWeight = FontWeight.Bold)
                            }
                        }

                        OutlinedButton(
                            onClick = {
                                localApkPicker.launch(arrayOf("application/vnd.android.package-archive", "*/*"))
                            },
                            modifier = Modifier.fillMaxWidth(),
                            border = BorderStroke(1.dp, DeepTeal),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.InstallMobile, contentDescription = null, tint = DeepTeal, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("تثبيت تحديث من ملف APK محلي", color = DeepTeal)
                        }

                        downloadProgress?.let { pct ->
                            Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("جاري تحميل التحديث... $pct%", color = DeepTeal, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodySmall)
                                LinearProgressIndicator(progress = { pct / 100f }, modifier = Modifier.fillMaxWidth(), color = DeepTeal)
                            }
                        }

                        latestRelease?.let { release ->
                            Surface(
                                color = if (release.isNewerThanCurrent) DeepTealLight else SoftBackground,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, CardBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = if (release.isNewerThanCurrent) "إصدار جديد متاح: ${release.title} (${release.tagName})"
                                        else "آخر إصدار على GitHub: ${release.tagName} (مُحدّث)",
                                        fontWeight = FontWeight.Bold,
                                        color = TextPrimary
                                    )
                                    if (release.releaseNotes.isNotBlank()) {
                                        Text(release.releaseNotes, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                                    }
                                    if (release.isNewerThanCurrent && !release.apkDownloadUrl.isNullOrBlank()) {
                                        Button(
                                            onClick = {
                                                scope.launch {
                                                    downloadProgress = 0
                                                    val res = AppUpdateManager.downloadAndInstallApk(context, release.apkDownloadUrl) { p ->
                                                        downloadProgress = p
                                                    }
                                                    downloadProgress = null
                                                    res.onFailure { snackbarHostState.showSnackbar(it.message ?: "فشل تحميل التحديث.") }
                                                }
                                            },
                                            modifier = Modifier.fillMaxWidth(),
                                            colors = ButtonDefaults.buttonColors(containerColor = DeepTealDark)
                                        ) {
                                            Text("تحميل وتثبيت الإصدار ${release.tagName} الآن")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // قائمة مستودعات GitHub (تبديل / تغيير / إزالة)
            item {
                Text(
                    text = "مستودعات GitHub المتصلة (${repos.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = DeepTealDark
                )
            }

            items(repos, key = { it.id }) { repo ->
                val isActive = repo.id == activeRepo?.id
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            activeRepoId = repo.id
                            AppUpdateManager.saveReposList(context, repos, activeRepoId)
                            scope.launch { snackbarHostState.showSnackbar("تم تفعيل المستودع: ${repo.slug}") }
                        },
                    colors = CardDefaults.cardColors(containerColor = if (isActive) DeepTealLight else PureWhite),
                    border = BorderStroke(if (isActive) 1.5.dp else 1.dp, if (isActive) DeepTeal else CardBorder),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(if (isActive) Color(0xFF1E9E54) else Color(0xFF94A3B8))
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(repo.slug, fontWeight = FontWeight.Bold, color = TextPrimary, style = MaterialTheme.typography.bodyMedium)
                            Text(
                                text = if (isActive) "${repo.label} • المستودع النشط" else "${repo.label} • اضغط للتفعيل",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary
                            )
                        }
                        IconButton(onClick = {
                            editingRepo = repo
                            showRepoDialog = true
                        }) {
                            Icon(Icons.Default.Edit, contentDescription = "تغيير المستودع", tint = DeepTeal, modifier = Modifier.size(20.dp))
                        }
                        IconButton(onClick = {
                            val updated = repos.filterNot { it.id == repo.id }
                            repos = updated
                            if (activeRepoId == repo.id) {
                                activeRepoId = updated.firstOrNull()?.id.orEmpty()
                            }
                            AppUpdateManager.saveReposList(context, updated, activeRepoId)
                            scope.launch { snackbarHostState.showSnackbar("تمت إزالة المستودع") }
                        }) {
                            Icon(Icons.Default.Delete, contentDescription = "إزالة المستودع", tint = ErrorRed, modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = {
                editingRepo = null
                showRepoDialog = true
            },
            containerColor = DeepTeal,
            contentColor = PureWhite,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp)
        ) {
            Icon(Icons.Default.Add, contentDescription = "إضافة مستودع جديد")
        }
    }

    if (showRepoDialog) {
        var slugInput by remember(editingRepo) { mutableStateOf(editingRepo?.slug.orEmpty()) }
        var labelInput by remember(editingRepo) { mutableStateOf(editingRepo?.label.orEmpty()) }

        AlertDialog(
            onDismissRequest = { showRepoDialog = false },
            containerColor = PureWhite,
            title = {
                Text(
                    text = if (editingRepo != null) "تغيير مستودع GitHub" else "إضافة مستودع GitHub جديد",
                    fontWeight = FontWeight.Bold,
                    color = DeepTeal
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = slugInput,
                        onValueChange = { slugInput = it },
                        label = { Text("المستودع (owner/repo)") },
                        placeholder = { Text("ahmedsabry164/plumming-app") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = labelInput,
                        onValueChange = { labelInput = it },
                        label = { Text("وصف مختصر (اختياري)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val normalized = AppUpdateManager.normalizeRepoSlug(slugInput)
                        if (!normalized.contains('/')) {
                            scope.launch { snackbarHostState.showSnackbar("أدخل المستودع بصيغة owner/repo") }
                            return@Button
                        }
                        val cleanLabel = labelInput.trim().ifBlank { "مستودع GitHub" }
                        val target = editingRepo
                        if (target != null) {
                            repos = repos.map { if (it.id == target.id) it.copy(slug = normalized, label = cleanLabel) else it }
                        } else {
                            val newEntry = GitHubRepoEntry("repo_${System.currentTimeMillis()}", normalized, cleanLabel)
                            repos = repos + newEntry
                            activeRepoId = newEntry.id
                        }
                        AppUpdateManager.saveReposList(context, repos, activeRepoId)
                        showRepoDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = DeepTeal)
                ) {
                    Text(if (editingRepo != null) "حفظ التغيير" else "إضافة وتفعيل")
                }
            },
            dismissButton = {
                TextButton(onClick = { showRepoDialog = false }) {
                    Text("إلغاء", color = TextSecondary)
                }
            }
        )
    }
}
