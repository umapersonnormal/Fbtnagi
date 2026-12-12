package com.camfbt.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.camfbt.app.ui.MainScreen
import com.camfbt.app.ui.theme.CamFbtTheme

/** Tela de entrada do app: só monta o tema e a tela principal. */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            CamFbtTheme {
                MainScreen()
            }
        }
    }
}
