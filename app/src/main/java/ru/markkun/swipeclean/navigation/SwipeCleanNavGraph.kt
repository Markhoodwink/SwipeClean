package ru.markkun.swipeclean.navigation

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import ru.markkun.swipeclean.core.domain.DeckType
import ru.markkun.swipeclean.di.AppContainer
import ru.markkun.swipeclean.feature.duplicates.DuplicatesScreen
import ru.markkun.swipeclean.feature.duplicates.DuplicatesViewModel
import ru.markkun.swipeclean.feature.home.HomeScreen
import ru.markkun.swipeclean.feature.home.HomeViewModel
import ru.markkun.swipeclean.feature.search.NoteSearchScreen
import ru.markkun.swipeclean.feature.search.NoteSearchViewModel
import ru.markkun.swipeclean.feature.settings.AboutPrivacyScreen
import ru.markkun.swipeclean.feature.settings.SettingsScreen
import ru.markkun.swipeclean.feature.settings.SettingsViewModel
import ru.markkun.swipeclean.feature.swipe.SwipeScreen
import ru.markkun.swipeclean.feature.swipe.SwipeViewModel
import ru.markkun.swipeclean.feature.videos.VideosScreen
import ru.markkun.swipeclean.feature.videos.VideosViewModel

private const val ROUTE_HOME = "home"
private const val ROUTE_DUPLICATES = "duplicates"
private const val ROUTE_VIDEOS = "videos"
private const val ROUTE_SEARCH = "search"
private const val ROUTE_SETTINGS = "settings"
private const val ROUTE_ABOUT = "about"
private const val ARG_DECK_TYPE = "deckType"
private const val ROUTE_SWIPE = "swipe/{$ARG_DECK_TYPE}"

@Composable
fun SwipeCleanNavGraph(
    appContainer: AppContainer,
    modifier: Modifier = Modifier,
) {
    val navController = rememberNavController()

    NavHost(
        navController = navController,
        startDestination = ROUTE_HOME,
        modifier = modifier,
    ) {
        composable(ROUTE_HOME) {
            val homeViewModel: HomeViewModel = viewModel(
                factory = HomeViewModel.factory(appContainer),
            )
            HomeScreen(
                viewModel = homeViewModel,
                onOpenDeck = { deckType ->
                    navController.navigate("swipe/${deckType.routeArg}") {
                        launchSingleTop = true
                    }
                },
                onOpenDuplicates = {
                    navController.navigate(ROUTE_DUPLICATES) {
                        launchSingleTop = true
                    }
                },
                onOpenVideos = {
                    navController.navigate(ROUTE_VIDEOS) {
                        launchSingleTop = true
                    }
                },
                onOpenSearch = {
                    navController.navigate(ROUTE_SEARCH) {
                        launchSingleTop = true
                    }
                },
                onOpenSettings = {
                    navController.navigate(ROUTE_SETTINGS) {
                        launchSingleTop = true
                    }
                },
            )
        }

        composable(ROUTE_DUPLICATES) {
            val duplicatesViewModel: DuplicatesViewModel = viewModel(
                factory = DuplicatesViewModel.factory(appContainer),
            )
            DuplicatesScreen(
                viewModel = duplicatesViewModel,
                onNavigateBack = {
                    navController.popBackStack()
                },
            )
        }

        composable(ROUTE_VIDEOS) {
            val videosViewModel: VideosViewModel = viewModel(
                factory = VideosViewModel.factory(appContainer),
            )
            VideosScreen(
                viewModel = videosViewModel,
                onNavigateBack = {
                    navController.popBackStack()
                },
            )
        }

        composable(ROUTE_SEARCH) {
            val searchViewModel: NoteSearchViewModel = viewModel(
                factory = NoteSearchViewModel.factory(appContainer),
            )
            NoteSearchScreen(
                viewModel = searchViewModel,
                onNavigateBack = {
                    navController.popBackStack()
                },
            )
        }

        composable(ROUTE_SETTINGS) {
            val settingsViewModel: SettingsViewModel = viewModel(
                factory = SettingsViewModel.factory(appContainer),
            )
            SettingsScreen(
                viewModel = settingsViewModel,
                onNavigateBack = {
                    navController.popBackStack()
                },
                onOpenAbout = {
                    navController.navigate(ROUTE_ABOUT) {
                        launchSingleTop = true
                    }
                },
            )
        }

        composable(ROUTE_ABOUT) {
            AboutPrivacyScreen(
                onNavigateBack = {
                    navController.popBackStack()
                },
            )
        }

        composable(
            route = ROUTE_SWIPE,
            arguments = listOf(
                navArgument(ARG_DECK_TYPE) {
                    type = NavType.StringType
                },
            ),
        ) { backStackEntry ->
            val rawDeckArg = backStackEntry.arguments?.getString(ARG_DECK_TYPE)
            val deckType = DeckType.fromRouteArg(rawDeckArg)
            if (deckType == null) {
                navController.popBackStack()
                return@composable
            }

            val swipeViewModel: SwipeViewModel = viewModel(
                key = "swipe_${deckType.routeArg}",
                factory = SwipeViewModel.factory(
                    appContainer = appContainer,
                    deckType = deckType,
                ),
            )
            SwipeScreen(
                viewModel = swipeViewModel,
                onNavigateBack = {
                    navController.popBackStack()
                },
            )
        }
    }
}
