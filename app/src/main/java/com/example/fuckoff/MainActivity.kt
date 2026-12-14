package com.example.fuckoff

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.example.fuckoff.ui.MainScreen
import com.example.fuckoff.ui.theme.FUCKOFFTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            FUCKOFFTheme {
                MainScreen()
            }
        }
    }
}
