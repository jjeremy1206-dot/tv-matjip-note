package com.tvmatjip.android

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.tvmatjip.android.ui.TvMatjipApp
import com.tvmatjip.android.ui.theme.TvMatjipTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            TvMatjipTheme {
                TvMatjipApp()
            }
        }
    }
}
