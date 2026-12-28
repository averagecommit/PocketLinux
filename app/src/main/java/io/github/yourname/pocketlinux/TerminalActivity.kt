package io.github.yourname.pocketlinux // change to your package name

import android.os.Bundle
import android.view.ViewGroup.LayoutParams
import android.view.inputmethod.InputMethodManager
import android.webkit.*
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView

// Runs inside the ttyd page: colors, sticky Ctrl/Alt and special keys
private const val JS = """
(function wait() {
  if (!window.term) return setTimeout(wait, 300);
  var core = term._core.coreService, send = core.triggerDataEvent.bind(core);
  window.mods = { c: false, a: false };
  window.paint = function (bg, fg) {
    term.options.theme = { background: bg, foreground: fg, cursor: fg, selectionBackground: '#88888866' };
    document.body.style.background = bg;
  };
  function done() { mods.c = mods.a = false; PL.used(); }
  core.triggerDataEvent = function (d, u) {
    if (d.length === 1 && (mods.c || mods.a)) {
      if (mods.c) d = String.fromCharCode(d.toUpperCase().charCodeAt(0) & 31);
      if (mods.a) d = '\x1b' + d;
      done();
    }
    send(d, u);
  };
  window.special = function (code) {
    var m = 1 + (mods.a ? 2 : 0) + (mods.c ? 4 : 0), out;
    if (code.length > 1) out = '\x1b[' + code[0] + (m > 1 ? ';' + m : '') + '~';
    else if (m > 1) out = '\x1b[1;' + m + code;
    else out = (term.modes.applicationCursorKeysMode ? '\x1bO' : '\x1b[') + code;
    done();
    send(out, true);
  };
  PL.ready();
})();
"""

class TerminalActivity : ComponentActivity() {
    private lateinit var web: WebView
    private var ctrl by mutableStateOf(false)
    private var alt by mutableStateOf(false)
    private var bg = "#000000"
    private var fg = "#ffffff"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val linux = Linux(applicationContext)

        web = WebView(this).apply {
            // without this the page can get a zero or wrong size
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            addJavascriptInterface(object {
                @JavascriptInterface
                fun used() = runOnUiThread { ctrl = false; alt = false }

                @JavascriptInterface
                fun ready() = runOnUiThread { paint() }
            }, "PL")
            webViewClient = object : WebViewClient() {
                override fun onReceivedHttpAuthRequest(
                    view: WebView, handler: HttpAuthHandler, host: String, realm: String
                ) = handler.proceed("pocket", linux.password)

                override fun onPageFinished(view: WebView, url: String) {
                    view.evaluateJavascript(JS, null)
                }
            }
        }

        Thread {
            linux.startTerminal()
            var up = false
            for (i in 1..30) {
                try {
                    java.net.Socket("127.0.0.1", 7681).close()
                    up = true
                    break
                } catch (e: java.io.IOException) {
                    Thread.sleep(500)
                }
            }
            runOnUiThread {
                // "dom" renderer: the default GPU one can draw nothing in a WebView
                if (up) web.loadUrl("http://127.0.0.1:7681/?rendererType=dom&fontSize=12")
                else web.loadData("Terminal did not start. Use Repair in the menu.", "text/plain", "utf-8")
            }
        }.start()

        setContent {
            AppTheme(loadTheme(this@TerminalActivity)) {
                val colors = MaterialTheme.colorScheme
                SideEffect {
                    bg = hex(colors.background)
                    fg = hex(colors.onBackground)
                    paint()
                }
                Surface(Modifier.fillMaxSize(), color = colors.background) {
                    Column(Modifier.safeDrawingPadding()) {
                        AndroidView({ web }, Modifier.weight(1f).fillMaxWidth())
                        // both rows have 9 keys, so the arrows line up
                        Row {
                            Key("ESC") { raw("\\x1b") }
                            Key("TAB") { raw("\\t") }
                            Key("CTRL", ctrl) { ctrl = !ctrl; syncMods() }
                            Key("ALT", alt) { alt = !alt; syncMods() }
                            Key("HOME") { special("H") }
                            Key("↑") { special("A") }
                            Key("END") { special("F") }
                            Key("PGUP") { special("5~") }
                            Key("DEL") { special("3~") }
                        }
                        Row {
                            Key("/") { raw("/") }
                            Key("-") { raw("-") }
                            Key("|") { raw("|") }
                            Key("~") { raw("~") }
                            Key("←") { special("D") }
                            Key("↓") { special("B") }
                            Key("→") { special("C") }
                            Key("PGDN") { special("6~") }
                            Key("⌨") { showKeyboard() }
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun RowScope.Key(label: String, on: Boolean = false, action: () -> Unit) {
        Surface(
            onClick = action,
            color = if (on) MaterialTheme.colorScheme.secondaryContainer
            else MaterialTheme.colorScheme.background,
            modifier = Modifier.weight(1f).height(42.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(label, fontSize = 11.sp, maxLines = 1, softWrap = false)
            }
        }
    }

    private fun hex(c: Color) = "#%06x".format(c.toArgb() and 0xFFFFFF)
    private fun js(code: String) = web.evaluateJavascript(code, null)
    private fun paint() = js("window.paint && paint('$bg', '$fg')")
    private fun syncMods() = js("window.mods && (mods.c = $ctrl, mods.a = $alt)")
    private fun raw(text: String) = js("window.term && term._core.coreService.triggerDataEvent('$text', true)")
    private fun special(code: String) = js("window.special && special('$code')")

    private fun showKeyboard() {
        web.requestFocus()
        js("window.term && term.focus()")
        getSystemService(InputMethodManager::class.java).showSoftInput(web, 0)
    }
}
