package ru.markkun.swipeclean

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import ru.markkun.swipeclean.di.SwipeCleanApplication
import ru.markkun.swipeclean.feature.stage0.Stage0Screen
import ru.markkun.swipeclean.feature.stage0.Stage0ViewModel
import ru.markkun.swipeclean.ui.theme.SwipeCleanTheme

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val appContainer = (application as SwipeCleanApplication).appContainer

        setContent {
            SwipeCleanTheme {
                val navController = rememberNavController()
                NavHost(
                    navController = navController,
                    startDestination = ROUTE_STAGE0,
                ) {
                    composable(ROUTE_STAGE0) {
                        val stage0ViewModel: Stage0ViewModel = viewModel(
                            factory = Stage0ViewModel.factory(appContainer),
                        )
                        Stage0Screen(viewModel = stage0ViewModel)
                    }
                }
            }
        }
    }

    private companion object {
        const val ROUTE_STAGE0 = "stage0"
    }
}
