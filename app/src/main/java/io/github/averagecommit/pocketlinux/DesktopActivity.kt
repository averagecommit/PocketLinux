package io.github.averagecommit.pocketlinux

import android.os.Bundle
import android.view.WindowManager
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity

class DesktopActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val web = WebView(this)
        web.settings.javaScriptEnabled = true
        web.settings.domStorageEnabled = true
        web.webViewClient = WebViewClient()
        setContentView(web)
        val password = Linux(applicationContext).password
        web.loadUrl("http://127.0.0.1:6080/vnc.html?autoconnect=1&reconnect=1&resize=remote&password=$password")
        web.requestFocus()
    }
}