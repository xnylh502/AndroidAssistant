# Editor module ProGuard rules
-keep class com.linbo.editor.core.EditorJsBridge { *; }
-keepclassmembers class com.linbo.editor.core.EditorJsBridge {
    @android.webkit.JavascriptInterface <methods>;
}
