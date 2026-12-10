package com.plumbingstore.app.ui.customers

import android.content.Context
import android.content.Intent
import android.net.Uri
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Notes
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.lifecycle.viewmodel.compose.viewModel
import com.plumbingstore.app.data.local.ContactEntity
import com.plumbingstore.app.data.local.ContactRole
import com.plumbingstore.app.data.repository.StoreRepository
import com.plumbingstore.app.ui.theme.CardBorder
import com.plumbingstore.app.ui.theme.DeepTeal
import com.plumbingstore.app.ui.theme.DeepTealDark
import com.plumbingstore.app.ui.theme.DeepTealLight
import com.plumbingstore.app.ui.theme.ErrorRed
import com.plumbingstore.app.ui.theme.PureWhite
import com.plumbingstore.app.ui.theme.SoftBackground
import com.plumbingstore.app.ui.theme.TextPrimary
import com.plumbingstore.app.ui.theme.TextSecondary

private enum class CustomersSubTab(val label: String) {
    CUSTOMERS("العملاء"),
    TECHNICIANS("الفنيين"),
    TECH_NUMBERS("أرقام الفنيين")
}

private val CallGreen = Color(0xFF15803D)

private fun dialPhoneNumber(context: Context, phone: String) {
    val clean = phone.trim()
    if (clean.isBlank()) return
    val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$clean")).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(intent) }
}

@Composable
fun CustomersScreen(
    repository: StoreRepository,
    snackbarHostState: SnackbarHostState
) {
    val context = LocalContext.current
    val viewModel: CustomersViewModel = viewModel(
        factory = CustomersViewModel.Factory(repository)
    )
    val uiState by viewModel.uiState.collectAsState()

    var activeSubTab by remember { mutableStateOf(CustomersSubTab.CUSTOMERS) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedContact by remember { mutableStateOf<ContactEntity?>(null) }
    var showEditorDialog by remember { mutableStateOf(false) }
    var editingContact by remember { mutableStateOf<ContactEntity?>(null) }

    LaunchedEffect(Unit) {
        viewModel.messages.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    val currentList = remember(uiState, activeSubTab, searchQuery) {
        val base = when (activeSubTab) {
            CustomersSubTab.CUSTOMERS -> uiState.customers
            CustomersSubTab.TECHNICIANS, CustomersSubTab.TECH_NUMBERS -> uiState.technicians
        }
        val q = searchQuery.trim().lowercase()
        if (q.isBlank()) base
        else base.filter {
            it.name.lowercase().contains(q) ||
                it.phone.contains(q) ||
                (it.email?.lowercase()?.contains(q) == true) ||
                (it.notes?.lowercase()?.contains(q) == true)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(SoftBackground)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // شريط علوي مضغوط
            Surface(color = DeepTeal, shadowElevation = 2.dp) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 52.dp, top = 10.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "العملاء والفنيين",
                        color = PureWhite,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // الزرين الرئيسيين (العملاء | الفنيين) وتحتهم زر (أرقام الفنيين)
            Surface(color = PureWhite, shadowElevation = 1.dp) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SubTabPill(
                            label = CustomersSubTab.CUSTOMERS.label,
                            selected = activeSubTab == CustomersSubTab.CUSTOMERS,
                            modifier = Modifier.weight(1f),
                            onClick = { activeSubTab = CustomersSubTab.CUSTOMERS }
                        )
                        SubTabPill(
                            label = CustomersSubTab.TECHNICIANS.label,
                            selected = activeSubTab == CustomersSubTab.TECHNICIANS,
                            modifier = Modifier.weight(1f),
                            onClick = { activeSubTab = CustomersSubTab.TECHNICIANS }
                        )
                    }

                    SubTabPill(
                        label = CustomersSubTab.TECH_NUMBERS.label,
                        selected = activeSubTab == CustomersSubTab.TECH_NUMBERS,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { activeSubTab = CustomersSubTab.TECH_NUMBERS }
                    )
                }
            }

            // شريط بحث
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("ابحث بالاسم أو رقم التليفون...") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = DeepTeal) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            )

            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 84.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (currentList.isEmpty()) {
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
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = if (activeSubTab == CustomersSubTab.CUSTOMERS) Icons.Default.Person else Icons.Default.Build,
                                    contentDescription = null,
                                    tint = DeepTeal,
                                    modifier = Modifier.size(36.dp)
                                )
                                Text(
                                    text = if (activeSubTab == CustomersSubTab.CUSTOMERS) {
                                        "لا يوجد عملاء مسجلين بعد"
                                    } else {
                                        "لا يوجد فنيين مسجلين بعد"
                                    },
                                    fontWeight = FontWeight.Bold,
                                    color = TextPrimary
                                )
                                Text(
                                    text = "اضغط على زر (+) بالأسفل لتسجيل اسم ورقم التليفون والبيانات.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                } else {
                    items(currentList, key = { it.id }) { contact ->
                        ContactCardRow(
                            contact = contact,
                            showDirectNumberHighlight = activeSubTab == CustomersSubTab.TECH_NUMBERS,
                            onCardClick = { selectedContact = contact },
                            onCallClick = { dialPhoneNumber(context, contact.phone) }
                        )
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = {
                editingContact = null
                showEditorDialog = true
            },
            containerColor = DeepTeal,
            contentColor = PureWhite,
            shape = CircleShape,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp)
        ) {
            Icon(Icons.Default.Add, contentDescription = "إضافة")
        }
    }

    // صفحة تفاصيل الفني / العميل مع زر الاتصال المباشر
    selectedContact?.let { active ->
        val fresh = (uiState.customers + uiState.technicians).firstOrNull { it.id == active.id } ?: active
        ContactDetailDialog(
            contact = fresh,
            onDismiss = { selectedContact = null },
            onCall = { dialPhoneNumber(context, fresh.phone) },
            onEdit = {
                editingContact = fresh
                selectedContact = null
                showEditorDialog = true
            },
            onDelete = {
                viewModel.deleteContact(fresh)
                selectedContact = null
            }
        )
    }

    if (showEditorDialog) {
        val defaultRole = if (activeSubTab == CustomersSubTab.CUSTOMERS) {
            ContactRole.CUSTOMER
        } else {
            ContactRole.TECHNICIAN
        }
        ContactEditorDialog(
            initial = editingContact,
            defaultRole = defaultRole,
            onDismiss = { showEditorDialog = false },
            onSave = { name, phone, email, address, notes, role ->
                viewModel.saveContact(
                    id = editingContact?.id ?: 0L,
                    name = name,
                    phone = phone,
                    email = email,
                    address = address,
                    notes = notes,
                    role = role
                )
                showEditorDialog = false
            }
        )
    }
}

@Composable
private fun SubTabPill(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick),
        color = if (selected) DeepTeal else SoftBackground,
        shape = RoundedCornerShape(10.dp),
        border = if (selected) null else BorderStroke(1.dp, CardBorder)
    ) {
        Text(
            text = label,
            color = if (selected) PureWhite else TextPrimary,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 8.dp)
        )
    }
}

@Composable
private fun ContactCardRow(
    contact: ContactEntity,
    showDirectNumberHighlight: Boolean,
    onCardClick: () -> Unit,
    onCallClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onCardClick),
        colors = CardDefaults.cardColors(containerColor = PureWhite),
        border = BorderStroke(1.dp, CardBorder),
        shape = RoundedCornerShape(12.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(DeepTealLight),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (contact.role == ContactRole.CUSTOMER) Icons.Default.Person else Icons.Default.Build,
                    contentDescription = null,
                    tint = DeepTealDark,
                    modifier = Modifier.size(20.dp)
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = contact.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = contact.phone,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (showDirectNumberHighlight) DeepTeal else TextSecondary,
                    fontWeight = if (showDirectNumberHighlight) FontWeight.Bold else FontWeight.Medium,
                    modifier = Modifier.clickable(onClick = onCallClick)
                )
                if (!contact.notes.isNullOrBlank()) {
                    Text(
                        text = contact.notes,
                        fontSize = 11.sp,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // زر اتصال مباشر من داخل التطبيق
            Surface(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onCallClick),
                color = CallGreen,
                shape = CircleShape
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Default.Call,
                        contentDescription = "اتصال",
                        tint = PureWhite,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun ContactDetailDialog(
    contact: ContactEntity,
    onDismiss: () -> Unit,
    onCall: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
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
                    Text(contact.name, fontWeight = FontWeight.Bold, color = TextPrimary)
                    Text(
                        text = if (contact.role == ContactRole.CUSTOMER) "عميل" else "فني",
                        fontSize = 12.sp,
                        color = DeepTeal,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                IconButton(onClick = onEdit) {
                    Icon(Icons.Default.Edit, contentDescription = "تعديل", tint = DeepTeal)
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Default.Delete, contentDescription = "حذف", tint = ErrorRed)
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // رقم التليفون قابل للضغط للاتصال المباشر
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(onClick = onCall),
                    color = DeepTealLight,
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.Phone, contentDescription = null, tint = DeepTealDark)
                            Text(
                                text = contact.phone,
                                fontWeight = FontWeight.Bold,
                                color = DeepTealDark,
                                fontSize = 15.sp
                            )
                        }
                        Text("اتصال الآن", color = CallGreen, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }

                if (!contact.email.isNullOrBlank()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.Email, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(18.dp))
                        Text(contact.email, color = TextPrimary, fontSize = 13.sp)
                    }
                }

                if (!contact.address.isNullOrBlank()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.LocationOn, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(18.dp))
                        Text(contact.address, color = TextPrimary, fontSize = 13.sp)
                    }
                }

                if (!contact.notes.isNullOrBlank()) {
                    HorizontalDivider(color = CardBorder)
                    Row(
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.Notes, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(18.dp))
                        Text(contact.notes, color = TextPrimary, fontSize = 13.sp)
                    }
                }

                Button(
                    onClick = onCall,
                    modifier = Modifier.fillMaxWidth().height(46.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = CallGreen),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(Icons.Default.Call, contentDescription = null, tint = PureWhite)
                    Spacer(Modifier.width(8.dp))
                    Text("اتصال مباشر", color = PureWhite, fontWeight = FontWeight.Bold)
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
private fun ContactEditorDialog(
    initial: ContactEntity?,
    defaultRole: String,
    onDismiss: () -> Unit,
    onSave: (String, String, String?, String?, String?, String) -> Unit
) {
    var name by remember { mutableStateOf(initial?.name.orEmpty()) }
    var phone by remember { mutableStateOf(initial?.phone.orEmpty()) }
    var email by remember { mutableStateOf(initial?.email.orEmpty()) }
    var address by remember { mutableStateOf(initial?.address.orEmpty()) }
    var notes by remember { mutableStateOf(initial?.notes.orEmpty()) }
    var role by remember { mutableStateOf(initial?.role ?: defaultRole) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = PureWhite,
        title = {
            Text(
                text = if (initial == null) "إضافة جهة اتصال" else "تعديل البيانات",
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
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SubTabPill(
                        label = "عميل",
                        selected = role == ContactRole.CUSTOMER,
                        modifier = Modifier.weight(1f),
                        onClick = { role = ContactRole.CUSTOMER }
                    )
                    SubTabPill(
                        label = "فني",
                        selected = role == ContactRole.TECHNICIAN,
                        modifier = Modifier.weight(1f),
                        onClick = { role = ContactRole.TECHNICIAN }
                    )
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("الاسم *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text("رقم التليفون *") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it },
                    label = { Text("الإيميل (اختياري)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = address,
                    onValueChange = { address = it },
                    label = { Text("العنوان / المنطقة (اختياري)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("ملاحظات / التخصص (اختياري)") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(name, phone, email, address, notes, role) },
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
