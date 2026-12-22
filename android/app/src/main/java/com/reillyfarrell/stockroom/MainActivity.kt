package com.reillyfarrell.stockroom

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.reillyfarrell.stockroom.ui.StockroomNavigation
import com.reillyfarrell.stockroom.ui.theme.StockroomTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            StockroomTheme { StockroomNavigation() }
        }
    }
}
