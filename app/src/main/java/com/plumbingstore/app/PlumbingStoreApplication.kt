package com.plumbingstore.app

import android.app.Application
import com.plumbingstore.app.data.local.AppDatabase
import com.plumbingstore.app.data.repository.StoreRepository

class PlumbingStoreApplication : Application() {
    val repository: StoreRepository by lazy {
        StoreRepository { AppDatabase.getInstance(this) }
    }
}
