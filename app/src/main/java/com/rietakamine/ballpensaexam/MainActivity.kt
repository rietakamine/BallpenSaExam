package com.rietakamine.ballpensaexam

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.rietakamine.ballpensaexam.ui.navigation.AppNavHost
import com.rietakamine.ballpensaexam.ui.theme.BallpensaTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { BallpensaTheme { AppNavHost() } }
    }
}