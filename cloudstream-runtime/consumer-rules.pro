# Consumer R8/ProGuard keep rules for CloudStream v4.9.1-aligned runtime API surface
# Required so future reflection-based plugin loading is not stripped in Release builds.

-keep class com.lagradost.cloudstream3.** { *; }
-keep interface com.lagradost.cloudstream3.** { *; }
-keep class com.lagradost.cloudstream3.plugins.** { *; }
-keep @com.lagradost.cloudstream3.plugins.CloudstreamPlugin class * { *; }
-keep class * extends com.lagradost.cloudstream3.plugins.BasePlugin {
    public <init>();
    public *;
}
-keep class * extends com.lagradost.cloudstream3.MainAPI { *; }

# Jackson annotations & kotlin-reflect metadata used by BasePlugin.Manifest and CS3 JSON models
-keepattributes *Annotation*, Signature, EnclosingMethod, InnerClasses
-keep class com.fasterxml.jackson.annotation.** { *; }
-keep class com.fasterxml.jackson.module.kotlin.** { *; }

# kotlinx.serialization runtime used by MainAPIKt.getJson(), AppUtils, and inlined plugin code
-keep class kotlinx.serialization.** { *; }

# NiceHttp compatibility shim backed by OkHttp 4.10.0
-keep class com.lagradost.nicehttp.** { *; }
-keep interface com.lagradost.nicehttp.** { *; }

# Jsoup HTML parser used reflectively by scraping CS3 plugins
-keep class org.jsoup.** { *; }

# 64 TV runtime adapter, multi-plugin engine & static security inspector
-keep class com.sixtyfourtv.cloudstream.runtime.** { *; }
