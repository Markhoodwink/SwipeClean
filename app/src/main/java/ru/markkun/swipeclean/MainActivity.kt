package ru.markkun.swipeclean

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import ru.markkun.swipeclean.di.SwipeCleanApplication
import ru.markkun.swipeclean.navigation.SwipeCleanNavGraph
import ru.markkun.swipeclean.ui.theme.SwipeCleanTheme

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val appContainer = (application as SwipeCleanApplication).appContainer

        setContent {
            SwipeCleanTheme {
                SwipeCleanNavGraph(appContainer = appContainer)
            }
        }
    }
}
