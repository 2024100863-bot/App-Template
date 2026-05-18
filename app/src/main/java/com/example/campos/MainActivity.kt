package com.example.makeshell

import android.os.Bundle
import android.webkit.WebView
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.example.makeshell.ui.screens.WebViewScreen
import com.example.makeshell.ui.theme.MakeShellTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WebView.setWebContentsDebuggingEnabled(true)

        setContent {
            MakeShellTheme {
                WebViewScreen(
                    url = "https://appassets.androidplatform.net/assets/interface_here/index.html",
                    onExit = { finish() }
                )
            }
        }
    }
}

