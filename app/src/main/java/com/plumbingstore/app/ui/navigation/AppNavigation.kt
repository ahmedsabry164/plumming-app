package com.plumbingstore.app.ui.navigation

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.plumbingstore.app.PlumbingStoreApplication
import com.plumbingstore.app.ui.backup.BackupScreen
import com.plumbingstore.app.ui.catalogs.CatalogsScreen
import com.plumbingstore.app.ui.database.DatabaseScreen
import com.plumbingstore.app.ui.invoice.InvoiceScreen
import com.plumbingstore.app.ui.invoice.InvoiceViewModel
import com.plumbingstore.app.ui.search.ProductDetailScreen
import com.plumbingstore.app.ui.search.SearchScreen
import com.plumbingstore.app.ui.settings.AppUpdateScreen
import com.plumbingstore.app.ui.settings.SettingsScreen
import com.plumbingstore.app.ui.theme.DeepTeal
import com.plumbingstore.app.ui.theme.DeepTealLight
import com.plumbingstore.app.ui.theme.PureWhite
import com.plumbingstore.app.ui.theme.SoftBackground
import com.plumbingstore.app.ui.theme.TextSecondary

object Routes {
    const val SEARCH = "search"
    const val PRODUCT_DETAIL = "product_detail/{productId}"
    const val INVOICE = "invoice"
    const val CATALOGS = "catalogs"
    const val SETTINGS = "settings"
    const val DATABASE = "database"
    const val BACKUP = "backup"
    const val UPDATE = "update"

    fun productDetail(productId: Long) = "product_detail/$productId"
}

private data class BottomTab(
    val route: String,
    val label: String,
    val icon: ImageVector
)

@Composable
fun AppNavigation(app: PlumbingStoreApplication) {
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val invoiceViewModel: InvoiceViewModel = viewModel(
        factory = InvoiceViewModel.Factory(app.repository)
    )

    val tabs = remember {
        listOf(
            BottomTab(Routes.SEARCH, "البحث", Icons.Default.Search),
            BottomTab(Routes.INVOICE, "الفاتورة", Icons.Default.ReceiptLong),
            BottomTab(Routes.CATALOGS, "الكتالوجات", Icons.Default.MenuBook),
            BottomTab(Routes.SETTINGS, "الإعدادات", Icons.Default.Settings)
        )
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    val showBottomBar = tabs.any { it.route == currentRoute }

    Scaffold(
        containerColor = SoftBackground,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        bottomBar = {
            if (showBottomBar) {
                NavigationBar(containerColor = PureWhite) {
                    tabs.forEach { tab ->
                        val selected = currentRoute == tab.route
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                if (!selected) {
                                    navController.navigate(tab.route) {
                                        popUpTo(Routes.SEARCH) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                }
                            },
                            icon = { Icon(tab.icon, contentDescription = tab.label) },
                            label = {
                                Text(
                                    text = tab.label,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = DeepTeal,
                                selectedTextColor = DeepTeal,
                                indicatorColor = DeepTealLight,
                                unselectedIconColor = TextSecondary,
                                unselectedTextColor = TextSecondary
                            )
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = Routes.SEARCH,
            modifier = Modifier.padding(innerPadding)
        ) {
            composable(Routes.SEARCH) {
                SearchScreen(
                    repository = app.repository,
                    snackbarHostState = snackbarHostState,
                    onProductClick = { productId ->
                        navController.navigate(Routes.productDetail(productId))
                    },
                    onAddToInvoice = { product, effectiveDiscount, netPrice ->
                        invoiceViewModel.addProductWithNetPrice(product, effectiveDiscount, netPrice)
                    }
                )
            }

            composable(
                route = Routes.PRODUCT_DETAIL,
                arguments = listOf(navArgument("productId") { type = NavType.LongType })
            ) { backStackEntry ->
                val productId = backStackEntry.arguments?.getLong("productId") ?: 0L
                ProductDetailScreen(
                    productId = productId,
                    repository = app.repository,
                    snackbarHostState = snackbarHostState,
                    onBack = { navController.popBackStack() },
                    onAddToInvoice = { product, effectiveDiscount, netPrice ->
                        invoiceViewModel.addProductWithNetPrice(product, effectiveDiscount, netPrice)
                    }
                )
            }

            composable(Routes.INVOICE) {
                InvoiceScreen(
                    viewModel = invoiceViewModel,
                    snackbarHostState = snackbarHostState
                )
            }

            composable(Routes.CATALOGS) {
                CatalogsScreen(
                    repository = app.repository,
                    snackbarHostState = snackbarHostState
                )
            }

            composable(Routes.SETTINGS) {
                SettingsScreen(
                    onOpenDatabase = { navController.navigate(Routes.DATABASE) },
                    onOpenBackup = { navController.navigate(Routes.BACKUP) },
                    onOpenUpdate = { navController.navigate(Routes.UPDATE) }
                )
            }

            composable(Routes.DATABASE) {
                DatabaseScreen(
                    repository = app.repository,
                    snackbarHostState = snackbarHostState,
                    onBack = { navController.popBackStack() }
                )
            }

            composable(Routes.BACKUP) {
                BackupScreen(
                    repository = app.repository,
                    snackbarHostState = snackbarHostState,
                    onBack = { navController.popBackStack() }
                )
            }

            composable(Routes.UPDATE) {
                AppUpdateScreen(
                    snackbarHostState = snackbarHostState,
                    onBack = { navController.popBackStack() }
                )
            }
        }
    }
}
