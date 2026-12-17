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
    const val REVIEW_SCAN = "review_scan?imageUri={imageUri}&billId={billId}"
    const val RESULT = "result/{billId}"
    const val SETTINGS = "settings"

    fun reviewFromImage(uri: Uri): String =
        "review_scan?imageUri=${Uri.encode(uri.toString())}"

    fun reviewFromBillId(billId: String): String =
        "review_scan?billId=${Uri.encode(billId)}"

    fun result(billId: String): String = "result/${Uri.encode(billId)}"
}

@Composable
fun SplitGrabNavHost(
    container: AppContainer,
    sharedImageUri: Uri?,
    onConsumeSharedImage: () -> Unit
) {
    val navController = rememberNavController()

    LaunchedEffect(sharedImageUri) {
        if (sharedImageUri != null) {
            onConsumeSharedImage()
            navController.navigate(Routes.reviewFromImage(sharedImageUri)) {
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
                onImagePicked = { uri ->
                    navController.navigate(Routes.reviewFromImage(uri))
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
                navArgument("imageUri") {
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
            val encodedUri = backStackEntry.arguments?.getString("imageUri")
            val billId = backStackEntry.arguments?.getString("billId")
            ReviewBillScreen(
                container = container,
                imageUri = encodedUri?.let { Uri.parse(it) },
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
