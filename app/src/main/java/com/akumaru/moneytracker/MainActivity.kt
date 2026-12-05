package com.akumaru.moneytracker

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.core.content.IntentCompat

class MainActivity : ComponentActivity() {

    private val vm: MoneyViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) handleIntent(intent)
        setContent {
            AppTheme {
                var screen by rememberSaveable { mutableStateOf(Screen.Home) }
                BackHandler(enabled = screen != Screen.Home) { screen = Screen.Home }
                when (screen) {
                    Screen.Home -> HomeScreen(
                        vm,
                        onCategorize = { screen = Screen.Categorize },
                        onRules = { screen = Screen.Rules },
                        onCategories = { screen = Screen.Categories },
                    )
                    Screen.Categorize -> CategorizeScreen(vm, onDone = { screen = Screen.Home })
                    Screen.Rules -> RulesScreen(vm, onBack = { screen = Screen.Home })
                    Screen.Categories -> CategoriesScreen(vm, onBack = { screen = Screen.Home })
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        intent ?: return
        val uri: Uri? = when (intent.action) {
            Intent.ACTION_VIEW -> intent.data
            Intent.ACTION_SEND -> IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
            else -> null
        }
        if (uri != null) vm.import(uri)
    }
}

enum class Screen { Home, Categorize, Rules, Categories }

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    val green = Color(0xFF1E6B52)
    val scheme = if (isSystemInDarkTheme()) {
        darkColorScheme(primary = Color(0xFF7FD3B2), secondary = Color(0xFFF2C14E))
    } else {
        lightColorScheme(primary = green, secondary = Color(0xFFB8860B))
    }
    MaterialTheme(colorScheme = scheme, content = content)
}
