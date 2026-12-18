package com.splitgrab.app.ui.navigation

import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.splitgrab.app.AppContainer
import com.splitgrab.app.ui.home.HomeScreen
import com.splitgrab.app.ui.result.ResultScreen
import com.splitgrab.app.ui.review.ReviewBillScreen
import com.splitgrab.app.ui.settings.PaymentSettingsScreen

object Routes {
    const val HOME = "home"
    const val REVIEW_SCAN = "review_scan?scanSessionId={scanSessionId}&billId={billId}"
    const val RESULT = "result/{billId}"
    const val SETTINGS = "settings"

    fun reviewFromScanSession(sessionId: String): String =
        "review_scan?scanSessionId=${Uri.encode(sessionId)}"

    fun reviewFromBillId(billId: String): String =
        "review_scan?billId=${Uri.encode(billId)}"

    fun result(billId: String): String = "result/${Uri.encode(billId)}"
}

@Composable
fun SplitGrabNavHost(
    container: AppContainer,
    sharedImages: Pair<Long, List<Uri>>?,
    onConsumeSharedImages: () -> Unit
) {
    val navController = rememberNavController()

    LaunchedEffect(sharedImages) {
        val incoming = sharedImages?.second
        if (!incoming.isNullOrEmpty()) {
            onConsumeSharedImages()
            val sessionId = container.createScanSession(incoming)
            navController.navigate(Routes.reviewFromScanSession(sessionId)) {
                launchSingleTop = true
            }
        }
    }

    NavHost(
        navController = navController,
        startDestination = Routes.HOME
    ) {
        composable(Routes.HOME) {
            HomeScreen(
                container = container,
                onImagesPicked = { uris ->
                    val sessionId = container.createScanSession(uris)
                    navController.navigate(Routes.reviewFromScanSession(sessionId))
                },
                onOpenBillResult = { billId ->
                    navController.navigate(Routes.result(billId))
                },
                onOpenSettings = {
                    navController.navigate(Routes.SETTINGS)
                }
            )
        }

        composable(
            route = Routes.REVIEW_SCAN,
            arguments = listOf(
                navArgument("scanSessionId") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
                navArgument("billId") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                }
            )
        ) { backStackEntry ->
            val scanSessionId = backStackEntry.arguments?.getString("scanSessionId")
            val billId = backStackEntry.arguments?.getString("billId")
            ReviewBillScreen(
                container = container,
                scanSessionId = scanSessionId,
                existingBillId = billId,
                onBack = { navController.popBackStack() },
                onSavedAndContinue = { savedBillId ->
                    navController.navigate(Routes.result(savedBillId)) {
                        popUpTo(Routes.HOME) { inclusive = false }
                    }
                }
            )
        }

        composable(
            route = Routes.RESULT,
            arguments = listOf(
                navArgument("billId") { type = NavType.StringType }
            )
        ) { backStackEntry ->
            val billId = backStackEntry.arguments?.getString("billId").orEmpty()
            ResultScreen(
                container = container,
                billId = billId,
                onBack = { navController.popBackStack() },
                onEditBill = { id ->
                    navController.navigate(Routes.reviewFromBillId(id))
                },
                onOpenSettings = {
                    navController.navigate(Routes.SETTINGS)
                }
            )
        }

        composable(Routes.SETTINGS) {
            PaymentSettingsScreen(
                container = container,
                onBack = { navController.popBackStack() }
            )
        }
    }
}
