#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
ANDROID_DIR="$ROOT_DIR/android"

test -f "$ANDROID_DIR/settings.gradle.kts"
test -f "$ANDROID_DIR/app/build.gradle.kts"

# Flutter 3.50.4 requires Gradle 9.3.1+. Use AGP 9.1.1 and migrate the included
# CloudStream library to the public AGP DSL while retaining Kotlin plugin compatibility.
sed -i 's/id("com.android.application") version "[^"]*"/id("com.android.application") version "9.1.1"/' \
  "$ANDROID_DIR/settings.gradle.kts"
sed -i 's#gradle-[0-9.]*-\(all\|bin\)\.zip#gradle-9.3.1-\1.zip#' \
  "$ANDROID_DIR/gradle/wrapper/gradle-wrapper.properties"
# Flutter plugins still use the legacy Kotlin Android plugin. Keep AGP 9's
# compatibility switches enabled until those third-party plugins migrate.
if ! grep -q '^android\.builtInKotlin=' "$ANDROID_DIR/gradle.properties"; then
  printf '\nandroid.builtInKotlin=false\nandroid.newDsl=false\n' >> "$ANDROID_DIR/gradle.properties"
fi

# Preserve the legacy Android package identifier so a correctly signed release can
# upgrade the existing 64 TV installation instead of creating a second app.
sed -i 's/applicationId = ".*"/applicationId = "com.aistudio.soloiptv.knfby"/' \
  "$ANDROID_DIR/app/build.gradle.kts"
sed -i 's/minSdk = flutter.minSdkVersion/minSdk = 24/' \
  "$ANDROID_DIR/app/build.gradle.kts"
sed -i 's/compileSdk = flutter.compileSdkVersion/compileSdk = 36/' \
  "$ANDROID_DIR/app/build.gradle.kts"

# Flutter federated plugins may declare an older compileSdk than the app. Forcing
# every Android library/application module to API 36 avoids AAR metadata failures
# when a transitive plugin (for example flutter_plugin_android_lifecycle) requires it.
ROOT_ANDROID_BUILD="$ANDROID_DIR/build.gradle.kts"
if ! grep -q "Set Android library compile SDK when its plugin is applied" "$ROOT_ANDROID_BUILD"; then
  cat >> "$ROOT_ANDROID_BUILD" <<'GRADLE'

// Finalize Android library compile SDK after each plugin has configured its DSL,
// but before AGP locks it. This covers Flutter federated plugins such as file_picker.
subprojects {
    plugins.withId("com.android.library") {
        extensions.configure<com.android.build.api.variant.LibraryAndroidComponentsExtension>("androidComponents") {
            finalizeDsl { androidDsl ->
                androidDsl.compileSdk = 36
            }
        }
    }
}
GRADLE
fi

# Reuse the exact version catalog and CS3 runtime module already maintained by 64 TV.
mkdir -p "$ANDROID_DIR/gradle"
cp "$ROOT_DIR/gradle/libs.versions.toml" "$ANDROID_DIR/gradle/libs.versions.toml"

# Flutter's generated Android host already places AGP on the plugin classpath.
# Do not request a second, versioned AGP alias from the included library module:
# Gradle cannot compare that request with Flutter's classpath-loaded plugin.
sed -i \
  -e 's/alias(libs.plugins.android.library)/id("com.android.library")\n    id("org.jetbrains.kotlin.android")/' \
  -e 's/^android {/extensions.configure<com.android.build.api.dsl.LibraryExtension> {/' \
  -e 's/compileSdk { version = release(36) { minorApiLevel = 1 } }/compileSdk = 36/' \
  "$ROOT_DIR/cloudstream-runtime/build.gradle.kts"

# Use the supported Kotlin compilerOptions DSL instead of deprecated kotlinOptions.
if ! grep -q 'compilerOptions' "$ROOT_DIR/cloudstream-runtime/build.gradle.kts"; then
  cat >> "$ROOT_DIR/cloudstream-runtime/build.gradle.kts" <<'KOTLIN'

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_11)
    }
}
KOTLIN
fi

if ! grep -q 'include(":cloudstream-runtime")' "$ANDROID_DIR/settings.gradle.kts"; then
  cat >> "$ANDROID_DIR/settings.gradle.kts" <<'GRADLE'

include(":cloudstream-runtime")
project(":cloudstream-runtime").projectDir = file("../cloudstream-runtime")
GRADLE
fi

if ! grep -q 'implementation(project(":cloudstream-runtime"))' "$ANDROID_DIR/app/build.gradle.kts"; then
  cat >> "$ANDROID_DIR/app/build.gradle.kts" <<'GRADLE'

dependencies {
    implementation(project(":cloudstream-runtime"))
    implementation("androidx.core:core:1.15.0")
    implementation("com.squareup.okhttp3:okhttp:4.10.0")
}
GRADLE
fi

KOTLIN_DIR="$ANDROID_DIR/app/src/main/kotlin/com/sixtyfourtv/sixty_four_tv"
mkdir -p "$KOTLIN_DIR"
cp "$ROOT_DIR/tool/flutter_android/FlutterCs3PluginBridge.kt" "$KOTLIN_DIR/FlutterCs3PluginBridge.kt"

cat > "$KOTLIN_DIR/MainActivity.kt" <<'KOTLIN'
package com.sixtyfourtv.sixty_four_tv

import android.os.Bundle
import android.view.WindowManager
import io.flutter.embedding.android.FlutterActivity
import io.flutter.embedding.engine.FlutterEngine
import io.flutter.plugin.common.MethodChannel

class MainActivity : FlutterActivity() {
    private var cs3Bridge: FlutterCs3PluginBridge? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    override fun configureFlutterEngine(flutterEngine: FlutterEngine) {
        super.configureFlutterEngine(flutterEngine)
        val bridge = FlutterCs3PluginBridge(applicationContext)
        cs3Bridge = bridge
        MethodChannel(
            flutterEngine.dartExecutor.binaryMessenger,
            "64tv/cs3"
        ).setMethodCallHandler(bridge)
    }

    override fun cleanUpFlutterEngine(flutterEngine: FlutterEngine) {
        MethodChannel(
            flutterEngine.dartExecutor.binaryMessenger,
            "64tv/cs3"
        ).setMethodCallHandler(null)
        cs3Bridge?.dispose()
        cs3Bridge = null
        super.cleanUpFlutterEngine(flutterEngine)
    }
}
KOTLIN

MANIFEST="$ANDROID_DIR/app/src/main/AndroidManifest.xml"
RES_DIR="$ANDROID_DIR/app/src/main/res"
sed -i 's/android:label="[^"]*"/android:label="64 TV"/' "$MANIFEST"

# Keep the Android TV launcher entry and its original 64 TV banner artwork.
mkdir -p "$RES_DIR/drawable" "$RES_DIR/xml" "$RES_DIR/values"
cp "$ROOT_DIR/app/src/main/res/drawable/tv_banner.xml" "$RES_DIR/drawable/tv_banner.xml"
sed -i 's#@drawable/img_app_icon_clean_1781088825402#@drawable/ic_launcher_foreground#' "$RES_DIR/drawable/tv_banner.xml"
cat > "$RES_DIR/xml/file_paths.xml" <<'XML'
<?xml version="1.0" encoding="utf-8"?>
<paths xmlns:android="http://schemas.android.com/apk/res/android">
    <cache-path name="apk_updates" path="updates/" />
</paths>
XML
cp "$ROOT_DIR/app/src/main/res/xml/network_security_config.xml" "$RES_DIR/xml/network_security_config.xml"
cp "$ROOT_DIR/app/src/main/res/values/strings.xml" "$RES_DIR/values/strings.xml"
if ! grep -q 'android.software.leanback' "$MANIFEST"; then
  sed -i '/<application/i\    <uses-feature android:name="android.hardware.touchscreen" android:required="false" />\n    <uses-feature android:name="android.software.leanback" android:required="false" />' "$MANIFEST"
fi
if ! grep -q 'LEANBACK_LAUNCHER' "$MANIFEST"; then
  sed -i '/android.intent.category.LAUNCHER/a\                <category android:name="android.intent.category.LEANBACK_LAUNCHER" />' "$MANIFEST"
fi
if ! grep -q 'android:banner=' "$MANIFEST"; then
  sed -i 's/<application/<application android:banner="@drawable\/tv_banner"/' "$MANIFEST"
  sed -i 's/<activity /<activity android:banner="@drawable\/tv_banner" /' "$MANIFEST"
fi

# Retain compatibility with older IPTV endpoints while applying stricter TLS policy
# to controlled services via the original network security configuration.
if ! grep -q 'android:networkSecurityConfig' "$MANIFEST"; then
  sed -i 's/<application/<application android:networkSecurityConfig="@xml\/network_security_config"/' "$MANIFEST"
fi
if ! grep -q 'android:allowBackup' "$MANIFEST"; then
  sed -i 's/<application/<application android:allowBackup="false"/' "$MANIFEST"
fi
if ! grep -q 'android:usesCleartextTraffic' "$MANIFEST"; then
  sed -i 's/<application/<application android:usesCleartextTraffic="true"/' "$MANIFEST"
fi

# The source asset has a .png filename but is JPEG-encoded. Decode and
# re-encode it as real PNG files before placing it in Android resource folders.
SOURCE_ICON="$ROOT_DIR/app/src/main/res/drawable/img_app_icon_clean_1781088825402.png"
if [ -f "$SOURCE_ICON" ]; then
  python3 -m pip install --quiet Pillow
  python3 - "$SOURCE_ICON" "$ANDROID_DIR/app/src/main/res" <<'PY'
from PIL import Image, ImageOps
from pathlib import Path
import sys

source = Path(sys.argv[1])
res = Path(sys.argv[2])
with Image.open(source) as raw:
    image = raw.convert("RGBA")
    # Keep the complete approved logo visible on a square black canvas.
    side = max(image.width, image.height)
    canvas = Image.new("RGBA", (side, side), (0, 0, 0, 255))
    canvas.alpha_composite(ImageOps.contain(image, (side, side)).convert("RGBA"),
                           ((side - ImageOps.contain(image, (side, side)).width) // 2,
                            (side - ImageOps.contain(image, (side, side)).height) // 2))
    foreground = canvas.resize((512, 512), Image.Resampling.LANCZOS)
    (res / "drawable").mkdir(parents=True, exist_ok=True)
    foreground.save(res / "drawable/ic_launcher_foreground.png", format="PNG", optimize=True)
    sizes = {"mdpi": 48, "hdpi": 72, "xhdpi": 96, "xxhdpi": 144, "xxxhdpi": 192}
    for density, size in sizes.items():
        folder = res / f"mipmap-{density}"
        folder.mkdir(parents=True, exist_ok=True)
        icon = canvas.resize((size, size), Image.Resampling.LANCZOS)
        icon.save(folder / "ic_launcher.png", format="PNG", optimize=True)
        icon.save(folder / "ic_launcher_round.png", format="PNG", optimize=True)
PY
  mkdir -p "$ANDROID_DIR/app/src/main/res/mipmap-anydpi-v26"
  cat > "$ANDROID_DIR/app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml" <<'XML'
<?xml version="1.0" encoding="utf-8"?>
<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
    <background android:drawable="@android:color/black" />
    <foreground android:drawable="@drawable/ic_launcher_foreground" />
</adaptive-icon>
XML
  cp "$ANDROID_DIR/app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml" \
    "$ANDROID_DIR/app/src/main/res/mipmap-anydpi-v26/ic_launcher_round.xml"
fi
if ! grep -q 'android.permission.INTERNET' "$MANIFEST"; then
  sed -i '/<manifest/a\    <uses-permission android:name="android.permission.INTERNET" />' "$MANIFEST"
fi
for permission in android.permission.ACCESS_NETWORK_STATE android.permission.MODIFY_AUDIO_SETTINGS android.permission.WAKE_LOCK android.permission.REQUEST_INSTALL_PACKAGES; do
  if ! grep -q "$permission" "$MANIFEST"; then
    sed -i "/<manifest/a\\    <uses-permission android:name=\"$permission\" />" "$MANIFEST"
  fi
done

# Allow Android's package installer to read only APKs placed in the dedicated cache folder.
if ! grep -q 'androidx.core.content.FileProvider' "$MANIFEST"; then
  sed -i '/<\/application>/i\        <provider android:name="androidx.core.content.FileProvider" android:authorities="${applicationId}.fileprovider" android:exported="false" android:grantUriPermissions="true"><meta-data android:name="android.support.FILE_PROVIDER_PATHS" android:resource="@xml/file_paths" /></provider>' "$MANIFEST"
fi


echo "Configured Flutter Android host with the existing 64 TV CS3 runtime."

# Preserve dynamically loaded CS3 plugin classes and avoid R8 resolving optional OkHttp TLS providers.
# CS3 providers are loaded dynamically from external DEX files. R8 cannot see
# those classes during static analysis, and shrinking can remove host APIs that
# plugins access reflectively. Keep release bytecode/resources intact; the
# separate 45 MiB gate will verify the actual resulting APK size.
if ! grep -q '64TV_KEEP_DYNAMIC_CS3_CLASSES' "$ANDROID_DIR/app/build.gradle.kts"; then
  cat >> "$ANDROID_DIR/app/build.gradle.kts" <<'GRADLE'

// 64TV_KEEP_DYNAMIC_CS3_CLASSES
android {
    buildTypes {
        getByName("release") {
            isMinifyEnabled = false
            isShrinkResources = false
        }
    }
}
GRADLE
fi
