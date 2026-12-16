package com.local.cam365tv
import java.net.Soket
import android.webkit.WebView
class MainActivity{


    init{        waitForHttpServer()
        .start() }
    }

    private fun waitForHttpServer() {
        for (attempt in 1..40) {
            try {
                Socket().use { socket ->
                    socket.connect(InetSocketAddress("127.0.0.1", 4000), 400)
                }
                serverReady = true
                uiHandler.post {
                    statusView.text = "Сервер запущен, открываю видео..."
                    webView.loadUrl(SERVER_URL)
                }
                return
            } catch (_: Exception) {
                Thread.sleep(500)
            }
        }

        uiHandler.post {
            statusView.text = "Порт 4000 не отвечает.\nНажмите «Лог» на пульте для диагностики."
            showControlsTemporarily()
        }
    }

    private fun applyVideoFullscreenCss(enable: Boolean) {
        val js = if (enable) {
            """
            (function() {
                var btns = document.querySelectorAll('button, input[type=button]');
                for (var i = 0; i < btns.length; i++) {
                    var t = (btns[i].innerText || btns[i].value || '').toLowerCase();
                    if (t.indexOf('start') !== -1 && t.indexOf('video') !== -1) {
                        btns[i].click();
                        break;
                    }
                }
                var st = document.getElementById('tv-fs-style');
                if (!st) {
                    st = document.createElement('style');
                    st.id = 'tv-fs-style';
                    document.head.appendChild(st);
                }
                st.innerHTML = 'html, body { background:#000 !important; margin:0 !important; padding:0 !important; overflow:hidden !important; } ' +
                    'img { position:fixed !important; top:0 !important; left:0 !important; width:100vw !important; height:100vh !important; object-fit:contain !important; background:#000 !important; z-index:99999 !important; }';
            })();
            """.trimIndent()
        } else {
            """
            (function() {
                var st = document.getElementById('tv-fs-style');
                if (st) st.remove();
            })();
            """.trimIndent()
        }
        webView.evaluateJavascript(js, null)
    }

    private fun showSettingsDialog() {
        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(40, 24, 40, 16)
        }

        val ipEdit = EditText(this).apply {
            hint = "Авто (сейчас: $activeIp) или 255.255.255.255"
            setText(prefs.getString(KEY_IP, ""))
        }
        val userEdit = EditText(this).apply {
            hint = "Логин (по умолчанию admin)"
            setText(prefs.getString(KEY_USER, "admin"))
        }
        val passEdit = EditText(this).apply {
            hint = "Пароль (по умолчанию 6666)"
            inputType = InputType.TYPE_CLASS_TEXT
            setText(prefs.getString(KEY_PASS, "6666"))
        }

        container.addView(TextView(this).apply { text = "IP камеры (оставьте пустым для автопоиска):" })
        container.addView(ipEdit)
        container.addView(TextView(this).apply { text = "Логин:" })
        container.addView(userEdit)
        container.addView(TextView(this).apply { text = "Пароль:" })
        container.addView(passEdit)

        AlertDialog.Builder(this)
            .setTitle("Настройки камеры")
            .setView(container)
            .setPositiveButton("Сохранить и перезапустить") { _, _ ->
                prefs.edit()
                    .putString(KEY_IP, ipEdit.text.toString().trim())
                    .putString(KEY_USER, userEdit.text.toString().trim().ifEmpty { "admin" })
                    .putString(KEY_PASS, passEdit.text.toString().trim())
                    .apply()
                restartApp()
            }
            .setNegativeButton("Отмена", null)
            .show()
    }

    private fun showLogsDialog() {
        val logs = try {
            Python.getInstance().getModule("cam_server").callAttr("get_logs").toString()
        } catch (e: Exception) {
            "Не удалось получить логи: ${e.message}"
        }

        val scroll = ScrollView(this)
        val tv = TextView(this).apply {
            text = logs
            textSize = 13f
            setPadding(24, 16, 24, 16)
        }
        scroll.addView(tv)

        AlertDialog.Builder(this)
            .setTitle("Логи aiopppp (IP: $activeIp)")
            .setView(scroll)
            .setPositiveButton("Закрыть", null)
            .show()
    }

    private fun restartApp() {
        val intent = packageManager.getLaunchIntentForPackage(packageName)
        if (intent != null) {
            val restartIntent = Intent.makeRestartActivityTask(intent.component)
            startActivity(restartIntent)
        }
        Runtime.getRuntime().exit(0)
    }
}
