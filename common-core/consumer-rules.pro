# Preserve YCommon SDK Core public interfaces, records, and reflective entry points
-keep class com.yagay.common.sdk.** { *; }
-keepclassmembers class com.yagay.common.sdk.** { *; }
-keep class com.yagay.common.sdk.plugin.YPluginProtocol { *; }
-keepclassmembers class com.yagay.common.sdk.plugin.YPluginProtocol** { *; }

# Core-owned generic primitives (not the Hook engine).
-keep class com.yagay.hook.** { *; }
