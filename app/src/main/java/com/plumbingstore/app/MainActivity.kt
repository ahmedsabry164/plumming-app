package com.plumbingstore.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.plumbingstore.app.ui.navigation.AppNavigation
import com.plumbingstore.app.ui.theme.PlumbingStoreTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = application as PlumbingStoreApplication
        setContent {
            PlumbingStoreTheme {
                AppNavigation(app = app)
            }
        }
    }
}
