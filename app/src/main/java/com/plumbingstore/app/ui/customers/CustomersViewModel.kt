package com.plumbingstore.app.ui.customers

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.plumbingstore.app.data.local.ContactEntity
import com.plumbingstore.app.data.local.ContactRole
import com.plumbingstore.app.data.repository.StoreRepository
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class CustomersUiState(
    val customers: List<ContactEntity> = emptyList(),
    val technicians: List<ContactEntity> = emptyList()
)

class CustomersViewModel(
    private val repository: StoreRepository
) : ViewModel() {

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    val uiState: StateFlow<CustomersUiState> = repository.observeAllContacts()
        .map { all ->
            CustomersUiState(
                customers = all.filter { it.role == ContactRole.CUSTOMER },
                technicians = all.filter { it.role == ContactRole.TECHNICIAN }
            )
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = CustomersUiState()
        )

    fun saveContact(
        id: Long = 0L,
        name: String,
        phone: String,
        email: String?,
        address: String?,
        notes: String?,
        role: String
    ) {
        val cleanName = name.trim()
        val cleanPhone = phone.trim()
        if (cleanName.isBlank() || cleanPhone.isBlank()) {
            _messages.tryEmit("يرجى إدخال الاسم ورقم التليفون.")
            return
        }
        viewModelScope.launch {
            runCatching {
                repository.saveContact(
                    ContactEntity(
                        id = id,
                        name = cleanName,
                        phone = cleanPhone,
                        email = email?.trim()?.ifBlank { null },
                        address = address?.trim()?.ifBlank { null },
                        notes = notes?.trim()?.ifBlank { null },
                        role = role
                    )
                )
            }.onSuccess {
                _messages.tryEmit(if (id == 0L) "تم الحفظ بنجاح." else "تم تحديث البيانات.")
            }.onFailure { err ->
                _messages.tryEmit(err.message ?: "تعذر حفظ البيانات.")
            }
        }
    }

    fun deleteContact(contact: ContactEntity) {
        viewModelScope.launch {
            runCatching {
                repository.deleteContact(contact)
            }.onSuccess {
                _messages.tryEmit("تم حذف (${contact.name}).")
            }
        }
    }

    class Factory(private val repository: StoreRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return CustomersViewModel(repository) as T
        }
    }
}
