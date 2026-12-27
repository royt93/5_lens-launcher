# Copy of AdmobApplovinWrapper 1.8.5 consumer rules (its AAR proguard.txt) without five blanket keeps for com.google.android.gms.ads.**,
# com.google.ads.**, com.google.android.gms.internal.ads.**, com.google.android.gms.common.** and com.google.android.gms.ads.identifier.**.
# play-services-ads and play-services-basement ship their own rules; the blanket keeps stopped R8 from renaming about 7000 classes (Play R8 metric).
# Used with optimization.keepRules.ignoreFrom in app/build.gradle. When the wrapper version changes, re-copy its rules and update the line below.
# WRAPPER_VERSION=1.8.5
# ==============================================================================
# AdmobWrapper SDK — Consumer ProGuard Rules (1.1.3+)
# ==============================================================================
# Rules này được AUTO-INHERIT khi caller minify app của họ (qua `isMinifyEnabled=true`).
# Caller KHÔNG cần copy các rule này vào proguard-rules.pro của họ.
#
# Nội dung:
#   1. Keep public API của SDK (caller code tham chiếu trực tiếp)
#   2. Keep AdMob + AppLovin + UMP internal class (provider SDK phản chiếu qua reflection)
#   3. Keep Kotlin metadata cho sealed class/data class công khai
# ==============================================================================

# ------------------------------------------------------------------------------
# 1) SDK public surface — app caller tham chiếu
# ------------------------------------------------------------------------------

# AdManager singleton + public methods
-keep public class com.roy.sdkadbmob.AdManager { public *; }
-keepclassmembernames class com.roy.sdkadbmob.AdManager { public *; }

# Suspend function extensions (AdManagerSuspend.kt) — file-facade class
-keep public class com.roy.sdkadbmob.AdManagerSuspendKt { public *; }

# Public config + error + listener classes — data shape phải stable
-keep public class com.roy.sdkadbmob.AdSdkConfig { *; }
-keep public class com.roy.sdkadbmob.AdSafetyLimits { *; }
-keep public class com.roy.sdkadbmob.AdSafetyStatus { *; }
-keep public class com.roy.sdkadbmob.AdSafetyDefaults { *; }
-keep public class com.roy.sdkadbmob.AdError { *; }
-keep public class com.roy.sdkadbmob.AdError$* { *; }

# Listener interfaces — callback API, không được obfuscate
-keep public interface com.roy.sdkadbmob.BannerAdListener { *; }
-keep public interface com.roy.sdkadbmob.InterstitialAdListener { *; }
-keep public interface com.roy.sdkadbmob.AppOpenAdListener { *; }
-keep public interface com.roy.sdkadbmob.RewardedAdListener { *; }
-keep public interface com.roy.sdkadbmob.PaidEventListener { *; }
-keep public interface com.roy.sdkadbmob.ErrorReporter { *; }

# Annotation markers — caller dùng @OptIn
-keep public @interface com.roy.sdkadbmob.ExperimentalAdApi
-keep public @interface com.roy.sdkadbmob.InternalAdApi

# BackoffController — optional public utility
-keep public class com.roy.sdkadbmob.BackoffController { public *; }

# UIUtils / SafeLogger / NetworkUtils — public helper
-keep public class com.roy.sdkadbmob.UIUtils { public *; }
-keep public class com.roy.sdkadbmob.SafeLogger { public *; }
-keep public class com.roy.sdkadbmob.NetworkUtils { public *; }

# ShimmerView là custom View, XML inflation cần empty 2-arg constructor
-keep public class com.roy.sdkadbmob.ShimmerView {
    public <init>(android.content.Context);
    public <init>(android.content.Context, android.util.AttributeSet);
    public <init>(android.content.Context, android.util.AttributeSet, int);
    public *;
}

# ------------------------------------------------------------------------------
# 2) Third-party SDK — AdMob / AppLovin / UMP
# ------------------------------------------------------------------------------

# Google Mobile Ads SDK (AdMob)
-dontwarn com.google.android.gms.ads.**
-dontwarn com.google.ads.**

# AppLovin MAX + mediation
# `-keep com.applovin.**` + UMP keep đã xoá (2026-07-29): trùng rule có sẵn trong chính
# applovin-sdk-13.6.3.aar's bundled proguard.txt (auto-merge qua AGP, khỏi cần khai lại) —
# xem doc/audit/audit_gemini.md mục 16.5. Giữ dòng mediation adapter riêng vì KHÔNG nằm
# trong AppLovin AAR (đây là adapter của Google Mobile Ads mediation, package khác).
-keep class com.google.ads.mediation.applovin.** { *; }
-dontwarn com.google.ads.mediation.applovin.**
# AppLovin OMID viewability đóng gói `com.iab.omid.library.applovin.*` tham chiếu Amazon PrivacyPass
# (attestation TÙY CHỌN, KHÔNG bundle) → R8 partner minify báo "Missing class com.amazon.privacypass.*".
# Bắt smoke-verify R8 1.3.0 (2026-07-11). -dontwarn để bỏ qua class optional vắng mặt.
-dontwarn com.amazon.privacypass.**
-dontwarn com.iab.omid.**

# ------------------------------------------------------------------------------
# 3) Kotlin — giữ metadata cho sealed class + data class reflection
# ------------------------------------------------------------------------------

# Kotlin metadata annotation — Kotlin reflection + sealed class discovery
-keepattributes *Annotation*, Signature, InnerClasses, EnclosingMethod

# Coroutines — tránh R8 optimization đụng suspend continuation
-keepclassmembers class kotlinx.coroutines.** { volatile <fields>; }
-keep class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keep class kotlinx.coroutines.CoroutineExceptionHandler {}
-dontwarn kotlinx.coroutines.**

# kotlinx-serialization (nếu consumer có) — tránh strip KSerializer
-keep,includedescriptorclasses class com.roy.sdkadbmob.**$$serializer { *; }
-keepclassmembers class com.roy.sdkadbmob.** {
    *** Companion;
}

# Javascript interface for WebView (nếu app dùng)
# -keepclassmembers class fqcn.of.javascript.interface.for.webview { public *; }
