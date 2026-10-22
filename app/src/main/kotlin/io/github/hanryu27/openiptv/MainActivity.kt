package io.github.hanryu27.openiptv

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import dagger.hilt.android.AndroidEntryPoint
import io.github.hanryu27.openiptv.core.ui.theme.OpenIptvTheme
import io.github.hanryu27.openiptv.feature.mobile.HelloScreen

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            OpenIptvTheme {
                HelloScreen()
            }
        }
    }
}
