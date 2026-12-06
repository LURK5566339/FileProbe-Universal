# 基础 Android 配置
-keepattributes *Annotation*
-keepattributes Signature
-keepattributes Exceptions
-keepattributes InnerClasses
-keepattributes EnclosingMethod

# 防止 AppCompat / AndroidX 导致状态栏塌陷
-keep class androidx.appcompat.** { *; }
-keep class androidx.core.** { *; }
-keep class androidx.fragment.** { *; }
-keep class com.google.android.material.** { *; }

# 保留所有的 View 构造函数（防止自定义 View 在 XML 引用时崩溃）
-keepclasseswithmembers class * {
    public <init>(android.content.Context, android.util.AttributeSet);
}
-keepclasseswithmembers class * {
    public <init>(android.content.Context, android.util.AttributeSet, int);
}

# 保留咱们自己手搓的自定义 View
-keep class com.xikeworks.fileprobe.universal.DashboardView { *; }
-keep class com.xikeworks.fileprobe.universal.LiquidNavView { *; }
-keep class com.xikeworks.fileprobe.universal.SkeletonShimmerView { *; }
-keep class com.xikeworks.fileprobe.universal.ScanningOverlayView { *; }

# 保留网络层和数据层，防止请求或 JSON 解析失败
-keep class com.xikeworks.fileprobe.universal.ConfigManager { *; }
-keep class com.xikeworks.fileprobe.universal.CvercClient { *; }
-keep class com.xikeworks.fileprobe.universal.Config { *; }
-keep class com.xikeworks.fileprobe.universal.UpdateManager { *; }

# 保留实体类
-keep class com.xikeworks.fileprobe.universal.AppInfoItem { *; }
-keep class com.xikeworks.fileprobe.universal.HistoryItem { *; }

# 保留四大组件和自定义 Application
-keep public class * extends android.app.Activity
-keep public class * extends android.app.Application
-keep public class * extends android.app.Service
-keep public class * extends android.content.BroadcastReceiver
-keep public class * extends android.content.ContentProvider

# 移除 Log 日志 (发布版不要日志)
-assumenosideeffects class android.util.Log {
    public static *** d(...);
    public static *** v(...);
    public static *** i(...);
    public static *** w(...);
    public static *** e(...);
}