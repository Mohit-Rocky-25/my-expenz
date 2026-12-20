package com.myexpenz.app.ui.navigation

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.CreditCard
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.myexpenz.app.ui.screens.AutomaticTrackingScreen
import com.myexpenz.app.ui.screens.BudgetsScreen
import com.myexpenz.app.ui.screens.HomeDashboardScreen
import com.myexpenz.app.ui.screens.InsightsScreen
import com.myexpenz.app.ui.screens.OnboardingScreen
import com.myexpenz.app.ui.screens.PrivacyCenterScreen
import com.myexpenz.app.ui.screens.TransactionDetailScreen
import com.myexpenz.app.ui.screens.TransactionsScreen
import com.myexpenz.app.ui.state.MainUiState
import com.myexpenz.app.ui.state.MainViewModel
import com.myexpenz.app.ui.theme.MyExpenzTheme

sealed class AppRoute(val route: String) {
    data object Onboarding : AppRoute("onboarding")
    data object Home : AppRoute("home")
    data object Transactions : AppRoute("transactions")
    data object Insights : AppRoute("insights")
    data object Budgets : AppRoute("budgets")
    data object Settings : AppRoute("settings")
    data object PrivacyCenter : AppRoute("privacy")
    data object TransactionDetail : AppRoute("transaction/{txId}") {
        fun build(txId: String) = "transaction/$txId"
    }
}

private data class BottomNavTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
)

private val bottomTabs = listOf(
    BottomNavTab(AppRoute.Home.route, "Home", Icons.Rounded.Home, Icons.Outlined.Home),
    BottomNavTab(AppRoute.Transactions.route, "Transactions", Icons.Rounded.CreditCard, Icons.Outlined.CreditCard),
    BottomNavTab(AppRoute.Insights.route, "Insights", Icons.Rounded.BarChart, Icons.Outlined.BarChart),
    BottomNavTab(AppRoute.Budgets.route, "Budgets", Icons.Rounded.AccountBalanceWallet, Icons.Outlined.AccountBalanceWallet),
    BottomNavTab(AppRoute.Settings.route, "Settings", Icons.Rounded.Settings, Icons.Outlined.Settings),
)

@Composable
fun MyExpenzNavHost(
    uiState: MainUiState,
    viewModel: MainViewModel,
    onShareCsv: (String) -> Unit,
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val colors = MyExpenzTheme.colors

    val showBottomBar = bottomTabs.any { tab ->
        currentDestination?.hierarchy?.any { it.route == tab.route } == true
    }

    LaunchedEffect(uiState.lastExportCsv) {
        val csv = uiState.lastExportCsv
        if (csv != null) {
            onShareCsv(csv)
            viewModel.clearCsvExportBuffer()
        }
    }

    val startDestination = if (uiState.preferences.onboardingCompleted) {
        AppRoute.Home.route
    } else {
        AppRoute.Onboarding.route
    }

    Scaffold(
        containerColor = colors.background,
        bottomBar = {
            if (showBottomBar) {
                androidx.compose.foundation.layout.Column {
                    HorizontalDivider(thickness = 1.dp, color = colors.borderSoft)
                    NavigationBar(
                        containerColor = colors.surface,
                        tonalElevation = 0.dp,
                    ) {
                        bottomTabs.forEach { tab ->
                            val selected = currentDestination?.hierarchy?.any { it.route == tab.route } == true
                            NavigationBarItem(
                                selected = selected,
                                onClick = {
                                    navController.navigate(tab.route) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label,
                                    )
                                },
                                label = { Text(tab.label) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = colors.accent,
                                    selectedTextColor = colors.accent,
                                    unselectedIconColor = colors.textMuted,
                                    unselectedTextColor = colors.textMuted,
                                    indicatorColor = Color.Transparent,
                                ),
                            )
                        }
                    }
                }
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = startDestination,
            modifier = Modifier.padding(innerPadding),
        ) {
            composable(AppRoute.Onboarding.route) {
                OnboardingScreen(
                    tracking = uiState.tracking,
                    onShown = { viewModel.onPermissionExplanationShown() },
                    onEnableTracking = { viewModel.openNotificationSettings() },
                    onContinue = {
                        viewModel.completeOnboarding()
                        navController.navigate(AppRoute.Home.route) {
                            popUpTo(AppRoute.Onboarding.route) { inclusive = true }
                        }
                    },
                )
            }

            composable(AppRoute.Home.route) {
                HomeDashboardScreen(
                    uiState = uiState,
                    onOpenTracking = { navController.navigate(AppRoute.Settings.route) },
                    onOpenTransactions = { navController.navigate(AppRoute.Transactions.route) },
                    onOpenInsights = { navController.navigate(AppRoute.Insights.route) },
                    onOpenPrivacy = { navController.navigate(AppRoute.PrivacyCenter.route) },
                    onOpenTransaction = { txId ->
                        navController.navigate(AppRoute.TransactionDetail.build(txId))
                    },
                    onOpenOnboarding = { navController.navigate(AppRoute.Onboarding.route) },
                )
            }

            composable(AppRoute.Transactions.route) {
                TransactionsScreen(
                    transactions = uiState.transactions,
                    currency = uiState.preferences.currency,
                    onOpenTransaction = { txId ->
                        navController.navigate(AppRoute.TransactionDetail.build(txId))
                    },
                )
            }

            composable(AppRoute.Insights.route) {
                InsightsScreen(
                    summary = uiState.summary,
                    currency = uiState.preferences.currency,
                )
            }

            composable(AppRoute.Budgets.route) {
                BudgetsScreen(
                    budgets = uiState.budgetProgressList,
                    currency = uiState.preferences.currency,
                    onSaveBudget = { category, limitMinor ->
                        viewModel.saveBudget(category, limitMinor)
                    },
                    onDeleteBudget = { id -> viewModel.deleteBudget(id) },
                )
            }

            composable(AppRoute.Settings.route) {
                AutomaticTrackingScreen(
                    uiState = uiState,
                    onBack = { navController.popBackStack() },
                    onOpenSystemSettings = { viewModel.openNotificationSettings() },
                    onTogglePaused = { paused -> viewModel.setTrackingPaused(paused) },
                    onToggleSource = { source, enabled -> viewModel.setSourceEnabled(source, enabled) },
                    onOpenPrivacyCenter = { navController.navigate(AppRoute.PrivacyCenter.route) },
                    onCycleTheme = { next -> viewModel.setThemePreference(next) },
                    onSelectCurrency = { code -> viewModel.setCurrency(code) },
                    onExportCsv = {
                        viewModel.prepareCsvExport()
                    },
                    onDeleteAllData = { viewModel.deleteAllLocalData() },
                )
            }

            composable(AppRoute.PrivacyCenter.route) {
                PrivacyCenterScreen(
                    uiState = uiState,
                    onBack = { navController.popBackStack() },
                    onOpenSystemSettings = { viewModel.openNotificationSettings() },
                    onTogglePaused = { paused -> viewModel.setTrackingPaused(paused) },
                    onExportCsv = { viewModel.prepareCsvExport() },
                    onDeleteAllData = { viewModel.deleteAllLocalData() },
                )
            }

            composable(
                route = AppRoute.TransactionDetail.route,
                arguments = listOf(navArgument("txId") { type = NavType.StringType }),
            ) { entry ->
                val txId = entry.arguments?.getString("txId")
                val tx = uiState.transactions.firstOrNull { it.id == txId }
                TransactionDetailScreen(
                    transaction = tx,
                    onBack = { navController.popBackStack() },
                    onUpdateCategory = { id, cat -> viewModel.updateTransactionCategory(id, cat) },
                    onDelete = { id ->
                        viewModel.deleteTransaction(id)
                        navController.popBackStack()
                    },
                )
            }
        }
    }
}
