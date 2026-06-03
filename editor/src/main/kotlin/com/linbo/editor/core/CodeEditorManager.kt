package com.linbo.editor.core

import android.annotation.SuppressLint
import android.content.Context
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import com.linbo.editor.model.EditorConfig
import com.linbo.editor.model.Language

/**
 * 基于 WebView + CodeMirror 6 的代码编辑器核心
 * 通过 JavaScript Bridge 与 Kotlin 双向通信
 */
class CodeEditorManager(private val context: Context) {

    private var webView: WebView? = null
    private val bridge = EditorJsBridge()

    // 回调
    var onContentChanged: ((String) -> Unit)? = null
    var onCursorChanged: ((Int, Int) -> Unit)? = null
    var onReady: (() -> Unit)? = null

    @SuppressLint("SetJavaScriptEnabled")
    fun createWebView(): WebView {
        val wv = WebView(context).apply {
            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                allowFileAccess = true
                loadWithOverviewMode = true
                useWideViewPort = true
                setSupportZoom(false)
                builtInZoomControls = false
                displayZoomControls = false
            }
            webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView?, url: String?) {
                    super.onPageFinished(view, url)
                    onReady?.invoke()
                }
            }
            webChromeClient = WebChromeClient()
        }

        bridge.onContentChanged = { content -> onContentChanged?.invoke(content) }
        bridge.onCursorChanged = { line, col -> onCursorChanged?.invoke(line, col) }
        wv.addJavascriptInterface(bridge, "AndroidBridge")
        wv.loadUrl("file:///android_asset/editor/index.html")
        webView = wv
        return wv
    }

    fun setContent(content: String, language: String = "plaintext") {
        val escaped = content
            .replace("\\", "\\\\")
            .replace("\"", "\\\"")
            .replace("\n", "\\n")
            .replace("\r", "\\r")
            .replace("\t", "\\t")
        evaluateJs("editorSetContent(\"$escaped\", \"$language\")")
    }

    fun getContent(callback: (String) -> Unit) {
        webView?.evaluateJavascript("editorGetContent()") { result ->
            val content = result?.removeSurrounding("\"")
                ?.replace("\\n", "\n")
                ?.replace("\\t", "\t")
                ?.replace("\\\\", "\\")
                ?: ""
            callback(content)
        }
    }

    fun setLanguage(language: Language) {
        evaluateJs("editorSetLanguage(\"${language.modeId}\")")
    }

    fun setTheme(isDark: Boolean) {
        evaluateJs("editorSetTheme(${isDark})")
    }

    fun setFontSize(size: Int) {
        evaluateJs("editorSetFontSize($size)")
    }

    fun setTabSize(size: Int) {
        evaluateJs("editorSetTabSize($size)")
    }

    fun setWordWrap(enabled: Boolean) {
        evaluateJs("editorSetWordWrap($enabled)")
    }

    fun setLineNumbers(enabled: Boolean) {
        evaluateJs("editorSetLineNumbers($enabled)")
    }

    fun setReadOnly(readOnly: Boolean) {
        evaluateJs("editorSetReadOnly($readOnly)")
    }

    fun goToLine(line: Int) {
        evaluateJs("editorGoToLine($line)")
    }

    fun setLineHighlights(addedLines: List<Int>, deletedLines: List<Int>) {
        val added = addedLines.joinToString(prefix = "[", postfix = "]")
        val deleted = deletedLines.joinToString(prefix = "[", postfix = "]")
        evaluateJs("editorSetLineHighlights($added, $deleted)")
    }

    fun clearLineHighlights() {
        evaluateJs("editorClearLineHighlights()")
    }

    fun find(query: String) {
        val escaped = query.replace("\\", "\\\\").replace("\"", "\\\"")
        evaluateJs("editorFind(\"$escaped\")")
    }

    fun replace(query: String, replacement: String) {
        val eq = query.replace("\\", "\\\\").replace("\"", "\\\"")
        val er = replacement.replace("\\", "\\\\").replace("\"", "\\\"")
        evaluateJs("editorReplace(\"$eq\", \"$er\")")
    }

    fun undo() { evaluateJs("editorUndo()") }
    fun redo() { evaluateJs("editorRedo()") }

    fun insertText(text: String) {
        val escaped = text.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n")
        evaluateJs("editorInsertText(\"$escaped\")")
    }

    fun applyConfig(config: EditorConfig) {
        setFontSize(config.fontSize)
        setTabSize(config.tabSize)
        setWordWrap(config.wordWrap)
        setLineNumbers(config.lineNumbers)
    }

    fun focus() {
        evaluateJs("editorFocus()")
    }

    fun destroy() {
        webView?.apply {
            removeJavascriptInterface("AndroidBridge")
            destroy()
        }
        webView = null
    }

    private fun evaluateJs(script: String) {
        webView?.evaluateJavascript(script, null)
    }
}

/**
 * WebView JavaScript Bridge — JS 调 Kotlin 的入口
 */
class EditorJsBridge {
    var onContentChanged: ((String) -> Unit)? = null
    var onCursorChanged: ((Int, Int) -> Unit)? = null

    @JavascriptInterface
    fun onContentChange(content: String) {
        onContentChanged?.invoke(content)
    }

    @JavascriptInterface
    fun onCursorChange(line: Int, column: Int) {
        onCursorChanged?.invoke(line, column)
    }

    @JavascriptInterface
    fun onEditorReady() {
        // 编辑器初始化完成
    }

    @JavascriptInterface
    fun log(message: String) {
        android.util.Log.d("EditorBridge", message)
    }
}
