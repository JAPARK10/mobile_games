package com.realmdefenders.game

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import android.util.Log
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.realmdefenders.game.ui.screens.GameScreen
import com.realmdefenders.game.ui.screens.MainMenuScreen
import com.realmdefenders.game.engine.DifficultyLevel
import com.realmdefenders.game.ui.theme.RealmDefendersTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            RealmDefendersTheme {
                RealmDefendersApp()
            }
        }
    }
}

@Composable
fun RealmDefendersApp() {
    val navController = rememberNavController()
    NavHost(navController = navController, startDestination = "menu") {
        composable("menu") {
            MainMenuScreen(
                onPlayClicked = { difficulty ->
                    Log.d("RealmDefenders", "MainActivity: onPlayClicked - difficulty ${difficulty.name}")
                    navController.navigate("game/${difficulty.name}") {
                        launchSingleTop = true
                    }
                }
            )
        }
        composable("game/{difficulty}") { backStackEntry ->
            val difficultyName = backStackEntry.arguments?.getString("difficulty") ?: "NORMAL"
            val difficulty = DifficultyLevel.valueOf(difficultyName)
            
            GameScreen(
                difficulty = difficulty,
                onBackToMenu = {
                    navController.popBackStack("menu", inclusive = false)
                }
            )
        }
    }
}
