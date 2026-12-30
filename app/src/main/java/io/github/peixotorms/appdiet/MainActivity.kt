package io.github.peixotorms.appdiet

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import io.github.peixotorms.appdiet.ui.DietApp
import io.github.peixotorms.appdiet.ui.DietTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent { DietTheme { DietApp() } }
    }
}
