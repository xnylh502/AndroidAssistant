package com.linbo.androidassistant.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.net.Uri
import android.view.View
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.OpenInFull
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.linbo.androidassistant.ui.theme.AuroraBackground
import com.linbo.androidassistant.ui.theme.AppPrimary
import com.linbo.androidassistant.ui.theme.AppPrimaryVariant
import com.linbo.androidassistant.ui.theme.AppSecondary
import com.linbo.androidassistant.model.ResourcePreviewState
import java.io.File
import java.util.Locale

private enum class FrontendPreviewOrientation {
    PORTRAIT,
    LANDSCAPE,
}

private data class FrontendEntrySpec(
    val entryFile: File,
    val rootDirectory: File,
    val baseUrl: String,
    val documentMimeType: String,
    val documentText: String,
    val renderKey: String,
)

private val previewAliasExtensions = setOf(
    "html", "htm", "svg", "css", "js", "mjs", "cjs", "json",
)

@Composable
fun FrontendPreviewCard(
    preview: ResourcePreviewState,
    modifier: Modifier = Modifier,
) {
    val entryFile = remember(preview.path) { File(preview.path) }
    val spec = remember(preview.path) { buildFrontendEntrySpec(entryFile) }
    var fullscreen by rememberSaveable(preview.path) { mutableStateOf(false) }
    var reloadToken by rememberSaveable(preview.path) { mutableStateOf(0) }
    var orientationName by rememberSaveable(preview.path) {
        mutableStateOf(FrontendPreviewOrientation.PORTRAIT.name)
    }
    val orientation = runCatching { FrontendPreviewOrientation.valueOf(orientationName) }
        .getOrDefault(FrontendPreviewOrientation.PORTRAIT)

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            color = Color.Transparent,
            border = androidx.compose.foundation.BorderStroke(
                0.8.dp,
                Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.10f), Color.White.copy(alpha = 0.04f))),
            ),
        ) {
            Box(
                modifier = Modifier.background(
                    Brush.verticalGradient(listOf(Color(0xFF16181F).copy(alpha = 0.70f), Color(0xFF0E0F14).copy(alpha = 0.60f))),
                ),
            ) {
            Column(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = preview.title,
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary,
                        )
                        Text(
                            text = "以本地前端页面方式加载，同目录的 JS、CSS、图片资源会一起参与渲染。",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                        )
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        PreviewActionChip(
                            label = "刷新",
                            icon = Icons.Outlined.Refresh,
                            onClick = { reloadToken += 1 },
                        )
                        PreviewActionChip(
                            label = "全屏",
                            icon = Icons.Outlined.OpenInFull,
                            onClick = { fullscreen = true },
                            accent = true,
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OrientationChip(
                        label = "竖屏",
                        selected = orientation == FrontendPreviewOrientation.PORTRAIT,
                    ) { orientationName = FrontendPreviewOrientation.PORTRAIT.name }
                    OrientationChip(
                        label = "横屏",
                        selected = orientation == FrontendPreviewOrientation.LANDSCAPE,
                    ) { orientationName = FrontendPreviewOrientation.LANDSCAPE.name }
                }
            }
            }
        }

        Surface(
            modifier = Modifier.fillMaxSize(),
            shape = RoundedCornerShape(16.dp),
            color = Color.Transparent,
            border = androidx.compose.foundation.BorderStroke(
                0.8.dp,
                Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.06f), Color.White.copy(alpha = 0.02f))),
            ),
        ) {
            Box(modifier = Modifier.background(Color(0xFF050508).copy(alpha = 0.80f))) {
            when {
                !entryFile.exists() -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("前端预览文件不存在", color = TextSecondary)
                    }
                }

                spec == null -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("当前文件无法作为前端页面载入", color = TextSecondary)
                    }
                }

                else -> {
                    Box(modifier = Modifier.fillMaxSize().padding(top = 8.dp)) {
                        key(spec.renderKey, reloadToken) {
                            FrontendWebViewport(
                                spec = spec,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(top = 4.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    }

    if (fullscreen && spec != null) {
        FrontendPreviewDialog(
            preview = preview,
            spec = spec,
            reloadToken = reloadToken,
            orientation = orientation,
            onRefresh = { reloadToken += 1 },
            onOrientationChange = { orientationName = it.name },
            onDismiss = { fullscreen = false },
        )
    }
}

@Composable
private fun FrontendPreviewDialog(
    preview: ResourcePreviewState,
    spec: FrontendEntrySpec,
    reloadToken: Int,
    orientation: FrontendPreviewOrientation,
    onRefresh: () -> Unit,
    onOrientationChange: (FrontendPreviewOrientation) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val latestOrientation by rememberUpdatedState(orientation)
    val isLandscape = orientation == FrontendPreviewOrientation.LANDSCAPE

    DisposableEffect(activity, reloadToken, orientation) {
        val previousOrientation = activity?.requestedOrientation
            ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        val window = activity?.window
        val previousSystemUiVisibility = window?.decorView?.systemUiVisibility ?: 0
        val controller = window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        controller?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller?.hide(WindowInsetsCompat.Type.systemBars())
        window?.decorView?.systemUiVisibility =
            previousSystemUiVisibility or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
        activity?.requestedOrientation = when (latestOrientation) {
            FrontendPreviewOrientation.PORTRAIT -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            FrontendPreviewOrientation.LANDSCAPE -> ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        }
        onDispose {
            controller?.show(WindowInsetsCompat.Type.systemBars())
            window?.decorView?.systemUiVisibility = previousSystemUiVisibility
            activity?.requestedOrientation = previousOrientation
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = Color(0xFF050608),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black),
            ) {
                key(spec.renderKey, reloadToken, orientation) {
                    FrontendWebViewport(
                        spec = spec,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                Row(
                    modifier = if (isLandscape) {
                        Modifier
                            .align(Alignment.TopStart)
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                    } else {
                        Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .background(Color(0xFF0D1014))
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                    },
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        modifier = Modifier.clickable(onClick = onDismiss),
                        shape = RoundedCornerShape(999.dp),
                        color = if (isLandscape) Color(0xCC11151B) else GlassSurface,
                        border = androidx.compose.foundation.BorderStroke(1.dp, BorderLight),
                    ) {
                        Text(
                            text = "退出",
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            style = MaterialTheme.typography.labelLarge,
                            color = TextPrimary,
                        )
                    }
                    Text(
                        text = preview.title,
                        style = MaterialTheme.typography.titleSmall,
                        color = Color.White,
                        maxLines = 1,
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OrientationChip(
                            label = "竖屏",
                            selected = orientation == FrontendPreviewOrientation.PORTRAIT,
                        ) { onOrientationChange(FrontendPreviewOrientation.PORTRAIT) }
                        OrientationChip(
                            label = "横屏",
                            selected = orientation == FrontendPreviewOrientation.LANDSCAPE,
                        ) { onOrientationChange(FrontendPreviewOrientation.LANDSCAPE) }
                        PreviewActionChip(
                            label = "刷新",
                            icon = Icons.Outlined.Refresh,
                            onClick = onRefresh,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FrontendWebViewport(
    spec: FrontendEntrySpec,
    modifier: Modifier = Modifier,
) {
    AndroidView(
        modifier = modifier,
        factory = { context ->
            WebView(context).apply {
                configureFrontendSettings()
                webChromeClient = WebChromeClient()
                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(
                        view: WebView?,
                        request: WebResourceRequest?,
                    ): Boolean = false

                    override fun onPageFinished(view: WebView?, url: String?) {
                        super.onPageFinished(view, url)
                        view?.post {
                            view.evaluateJavascript(frontendAutofitScript, null)
                        }
                    }

                    override fun shouldInterceptRequest(
                        view: WebView?,
                        request: WebResourceRequest?,
                    ): WebResourceResponse? {
                        return interceptFrontendRequest(
                            request = request,
                            rootDirectory = spec.rootDirectory,
                        )
                    }
                }
                loadFrontendDocument(spec)
                tag = spec.renderKey
            }
        },
        update = { webView ->
            if (webView.tag != spec.renderKey) {
                webView.loadFrontendDocument(spec)
                webView.tag = spec.renderKey
            }
        },
    )
}

private fun WebView.loadFrontendDocument(spec: FrontendEntrySpec) {
    loadDataWithBaseURL(
        spec.baseUrl,
        spec.documentText,
        spec.documentMimeType,
        "utf-8",
        null,
    )
}

private fun interceptFrontendRequest(
    request: WebResourceRequest?,
    rootDirectory: File,
): WebResourceResponse? {
    val requestUri = request?.url ?: return null
    if (!requestUri.scheme.equals("file", ignoreCase = true)) {
        return null
    }
    val resolved = resolveFrontendAsset(rootDirectory, requestUri) ?: return null
    val mimeType = guessFrontendMimeType(resolved.name)
    val encoding = if (mimeType.startsWith("text/") || mimeType.contains("javascript") || mimeType.contains("json")) {
        "utf-8"
    } else {
        null
    }
    return runCatching {
        WebResourceResponse(mimeType, encoding, resolved.inputStream())
    }.getOrNull()
}

private fun resolveFrontendAsset(
    rootDirectory: File,
    requestUri: Uri,
): File? {
    val requestedPath = requestUri.path.orEmpty()
    if (requestedPath.isBlank()) {
        return null
    }
    val relativePath = when {
        requestedPath.startsWith(rootDirectory.absolutePath) -> {
            requestedPath.removePrefix(rootDirectory.absolutePath).trimStart('/')
        }

        else -> requestedPath.trimStart('/')
    }
    if (relativePath.isBlank()) {
        return null
    }
    val direct = File(rootDirectory, relativePath)
    val alias = if (relativePath.endsWith(".txt", ignoreCase = true)) null else File(rootDirectory, "$relativePath.txt")
    val rootPath = rootDirectory.canonicalFile.path
    return sequenceOf(direct, alias)
        .filterNotNull()
        .map { it.canonicalFile }
        .firstOrNull { file ->
            file.exists() &&
                file.isFile &&
                (file.path == rootPath || file.path.startsWith("$rootPath${File.separator}"))
        }
}

private fun buildFrontendEntrySpec(entryFile: File): FrontendEntrySpec? {
    if (!entryFile.exists() || !entryFile.isFile) {
        return null
    }
    val rootDirectory = entryFile.parentFile ?: return null
    val documentText = runCatching { entryFile.readText() }.getOrNull() ?: return null
    val extension = canonicalFrontendExtension(entryFile.name)
    val mimeType = when (extension) {
        "svg" -> "image/svg+xml"
        else -> "text/html"
    }
    return FrontendEntrySpec(
        entryFile = entryFile,
        rootDirectory = rootDirectory,
        baseUrl = ensureTrailingSlash(Uri.fromFile(rootDirectory).toString()),
        documentMimeType = mimeType,
        documentText = documentText,
        renderKey = "${entryFile.absolutePath}:${entryFile.lastModified()}",
    )
}

private fun canonicalFrontendName(fileName: String): String {
    if (!fileName.lowercase(Locale.getDefault()).endsWith(".txt")) {
        return fileName
    }
    val withoutTxt = fileName.dropLast(4)
    val nestedExtension = withoutTxt.substringAfterLast('.', "").lowercase(Locale.getDefault())
    return if (nestedExtension in previewAliasExtensions) {
        withoutTxt
    } else {
        fileName
    }
}

private fun canonicalFrontendExtension(fileName: String): String =
    canonicalFrontendName(fileName)
        .substringAfterLast('.', "")
        .lowercase(Locale.getDefault())

private fun guessFrontendMimeType(fileName: String): String =
    when (canonicalFrontendExtension(fileName)) {
        "html", "htm" -> "text/html"
        "css" -> "text/css"
        "js", "mjs", "cjs" -> "text/javascript"
        "json" -> "application/json"
        "svg" -> "image/svg+xml"
        "png" -> "image/png"
        "jpg", "jpeg" -> "image/jpeg"
        "gif" -> "image/gif"
        "webp" -> "image/webp"
        "bmp" -> "image/bmp"
        "ico" -> "image/x-icon"
        else -> "text/plain"
    }

private fun ensureTrailingSlash(value: String): String =
    if (value.endsWith("/")) value else "$value/"

private fun WebView.configureFrontendSettings() {
    settings.apply {
        javaScriptEnabled = true
        domStorageEnabled = true
        allowFileAccess = true
        allowContentAccess = true
        allowFileAccessFromFileURLs = true
        allowUniversalAccessFromFileURLs = true
        useWideViewPort = true
        loadWithOverviewMode = true
        builtInZoomControls = true
        displayZoomControls = false
        mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
    }
    setBackgroundColor(android.graphics.Color.TRANSPARENT)
}

private val frontendAutofitScript = """
    (function() {
      var head = document.head || document.getElementsByTagName('head')[0];
      if (head && !document.querySelector('meta[name="viewport"]')) {
        var meta = document.createElement('meta');
        meta.name = 'viewport';
        meta.content = 'width=device-width, initial-scale=1, maximum-scale=5, user-scalable=yes';
        head.appendChild(meta);
      }
      if (!window.__linodxApplyPreviewFit) {
        window.__linodxApplyPreviewFit = function() {
          var html = document.documentElement;
          var body = document.body;
          if (!html || !body) return;
          html.style.margin = '0';
          body.style.margin = '0';
          html.style.overflow = 'hidden';
          body.style.overflow = 'hidden';
          body.style.transform = '';
          body.style.transformOrigin = 'top left';
          body.style.width = '';
          body.style.minHeight = '';

          var viewportWidth = window.innerWidth || html.clientWidth || 1;
          var viewportHeight = window.innerHeight || html.clientHeight || 1;
          var contentWidth = Math.max(
            body.scrollWidth || 0,
            body.offsetWidth || 0,
            html.scrollWidth || 0,
            html.offsetWidth || 0,
            viewportWidth
          );
          var contentHeight = Math.max(
            body.scrollHeight || 0,
            body.offsetHeight || 0,
            html.scrollHeight || 0,
            html.offsetHeight || 0,
            viewportHeight
          );

          var scaleX = viewportWidth / contentWidth;
          var scaleY = viewportHeight / contentHeight;
          var scale = Math.min(scaleX, scaleY);
          if (!isFinite(scale) || scale <= 0) scale = 1;
          if (scale < 0.999) {
            body.style.transform = 'scale(' + scale + ')';
            body.style.width = (100 / scale) + '%';
            body.style.minHeight = (100 / scale) + '%';
          }
        };
        window.addEventListener('resize', window.__linodxApplyPreviewFit, { passive: true });
        window.addEventListener('load', window.__linodxApplyPreviewFit, { passive: true });
        if (document.fonts && document.fonts.ready) {
          document.fonts.ready.then(window.__linodxApplyPreviewFit);
        }
      }
      window.__linodxApplyPreviewFit();
      setTimeout(window.__linodxApplyPreviewFit, 80);
      setTimeout(window.__linodxApplyPreviewFit, 220);
      return true;
    })();
""".trimIndent()

@Composable
private fun PreviewActionChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    accent: Boolean = false,
) {
    Surface(
        modifier = Modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(999.dp),
        color = if (accent) AppPrimary.copy(alpha = 0.12f) else Color.White.copy(alpha = 0.04f),
        border = androidx.compose.foundation.BorderStroke(
            0.8.dp,
            if (accent) Brush.horizontalGradient(listOf(AppSecondary.copy(alpha = 0.40f), AppPrimary.copy(alpha = 0.40f))) else Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.10f), Color.White.copy(alpha = 0.04f))),
        ),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (accent) AccentOrange else TextSecondary,
                modifier = Modifier.size(14.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                color = if (accent) AccentOrange else TextSecondary,
            )
        }
    }
}

@Composable
private fun OrientationChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(999.dp),
        color = if (selected) AppPrimary.copy(alpha = 0.10f) else Color.White.copy(alpha = 0.04f),
        border = androidx.compose.foundation.BorderStroke(
            0.8.dp,
            if (selected) Brush.horizontalGradient(listOf(AppPrimary.copy(alpha = 0.40f), AppPrimaryVariant.copy(alpha = 0.30f))) else Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.08f), Color.White.copy(alpha = 0.03f))),
        ),
    ) {
        Text(
            text = label,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) AccentOrange else TextSecondary,
        )
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
