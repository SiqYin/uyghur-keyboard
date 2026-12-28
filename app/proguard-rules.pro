# Preserve JNI entry points for native KenLM bridge
-keep class com.siqyin.uyghurkeyboard.engine.KenLmScorer { *; }
-keepclasseswithmembernames,includedescriptorclasses class * {
    native <methods>;
}

# Keep IME service, settings activity, and data classes
-keep public class com.siqyin.uyghurkeyboard.UyghurImeService { *; }
-keep public class com.siqyin.uyghurkeyboard.settings.SettingsActivity { *; }
-keep class com.siqyin.uyghurkeyboard.engine.Candidate { *; }
-keep class com.siqyin.uyghurkeyboard.keyboard.ClipboardEntry { *; }

# Keep custom View constructors used via XML/reflection
-keep public class com.siqyin.uyghurkeyboard.** extends android.view.View {
    public <init>(android.content.Context);
    public <init>(android.content.Context, android.util.AttributeSet);
    public <init>(android.content.Context, android.util.AttributeSet, int);
}

# Silence optional warnings from AndroidX / Material
-dontwarn java.lang.invoke.**
