#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
SDK="$ANDROID_HOME"
PLATFORM="$ANDROID_PLATFORM"
BT_VERSION="$ANDROID_BUILD_TOOLS"
AJAR="$SDK/platforms/$PLATFORM/android.jar"
BT="$SDK/build-tools/$BT_VERSION"
[[ -f "$AJAR" && -x "$BT/aapt" && -x "$BT/aidl" && -f "$BT/lib/d8.jar" ]] || { echo "Android SDK platform/build-tools are missing" >&2; exit 1; }
[[ -n "$KOTLIN_HOME" && -f "$KOTLIN_HOME/lib/kotlin-compiler.jar" ]] || { echo "KOTLIN_HOME is required" >&2; exit 1; }

BUILD="$ROOT/build-ci"
DEPS="$BUILD/music-deps"
rm -rf "$BUILD"
mkdir -p "$BUILD/obj" "$BUILD/apistub" "$BUILD/dex" "$BUILD/unsigned" "$BUILD/aidl" "$DEPS"

fetch() {
    local url="$1" out="$2" sha="$3"
    curl -fsSL "$url" -o "$out"
    printf '%s  %s\n' "$sha" "$out" | sha256sum -c -
}

fetch https://repo.maven.apache.org/maven2/org/luckypray/dexkit/2.3.1/dexkit-2.3.1.aar "$DEPS/dexkit.aar" DA4448017A2A66DD299DA2A300DB05987E253AA6E865AD7A7879A7A48906B373
fetch https://repo.maven.apache.org/maven2/com/google/flatbuffers/flatbuffers-java/23.5.26/flatbuffers-java-23.5.26.jar "$DEPS/flatbuffers.jar" 8d10cac2ea9878896077ba437d76fdb1b9a07f55a863c560bb8a024b04103f8b
fetch https://repo.maven.apache.org/maven2/io/github/libxposed/service/102.0.0/service-102.0.0.aar "$DEPS/service.aar" a665e4af4638924047f5d5cb610553e15bc2c0ea2ce64a27afb6dee257ff014c
fetch https://repo.maven.apache.org/maven2/io/github/libxposed/interface/102.0.0/interface-102.0.0.aar "$DEPS/interface.aar" 4e0b76d6050be1d3dc0d35525180ad7d9b60a47fd8d8fe1d18c2bdc840be9ddb

unzip -oq "$DEPS/dexkit.aar" -d "$DEPS"
unzip -oq "$DEPS/service.aar" classes.jar -d "$DEPS/service"
unzip -oq "$DEPS/interface.aar" classes.jar -d "$DEPS/interface"
DEXKIT="$DEPS/classes.jar"
FLATBUFFERS="$DEPS/flatbuffers.jar"
SERVICE="$DEPS/service/classes.jar"
SERVICE_INTERFACE="$DEPS/interface/classes.jar"
STDLIB="$KOTLIN_HOME/lib/kotlin-stdlib.jar"

find "$ROOT/apistub" -name '*.java' > "$BUILD/api_sources.txt"
javac -encoding UTF-8 -source 8 -target 8 -bootclasspath "$AJAR" -d "$BUILD/apistub" @"$BUILD/api_sources.txt"

while IFS= read -r aidl_file; do
    "$BT/aidl" "$aidl_file" -p "$SDK/platforms/$PLATFORM/framework.aidl" -I "$ROOT/camera/aidl" -o "$BUILD/aidl"
done < <(find "$ROOT/camera/aidl" -name '*.aidl')
find "$BUILD/aidl" -name '*.java' > "$BUILD/aidl_sources.txt"
javac -encoding UTF-8 -source 8 -target 8 -bootclasspath "$AJAR" -d "$BUILD/obj" @"$BUILD/aidl_sources.txt"

find "$ROOT/camera/src" -name '*.kt' > "$BUILD/kotlin_sources.txt"
java -cp "$KOTLIN_HOME/lib/*" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -no-stdlib -no-reflect -jvm-target 11 -classpath "$AJAR:$BUILD/apistub:$BUILD/obj:$STDLIB:$DEXKIT:$FLATBUFFERS" -d "$BUILD/obj" @"$BUILD/kotlin_sources.txt"

find "$ROOT/src" -name '*.java' > "$BUILD/module_sources.txt"
javac -encoding UTF-8 -source 8 -target 8 -bootclasspath "$AJAR" -classpath "$BUILD/apistub:$BUILD/obj:$STDLIB:$DEXKIT:$FLATBUFFERS:$SERVICE:$SERVICE_INTERFACE" -d "$BUILD/obj" -nowarn @"$BUILD/module_sources.txt"

find "$BUILD/obj" -name '*.class' > "$BUILD/dex_inputs.txt"
java -cp "$BT/lib/d8.jar" com.android.tools.r8.D8 --release --min-api 26 --lib "$AJAR" --classpath "$BUILD/apistub" --output "$BUILD/dex" @"$BUILD/dex_inputs.txt" "$STDLIB" "$DEXKIT" "$FLATBUFFERS" "$SERVICE" "$SERVICE_INTERFACE"

"$BT/aapt" package -f -M "$ROOT/AndroidManifest.xml" -S "$ROOT/res" -I "$AJAR" -F "$BUILD/unsigned/base.apk"
(cd "$BUILD/dex" && "$BT/aapt" add "$BUILD/unsigned/base.apk" classes.dex)
mkdir -p "$BUILD/meta/META-INF/xposed"
cp "$ROOT/META-INF/xposed/java_init.list" "$ROOT/META-INF/xposed/module.prop" "$ROOT/META-INF/xposed/scope.list" "$BUILD/meta/META-INF/xposed/"
cp "$ROOT/META-INF/OHealthFluidUnlock-LICENSE.txt" "$ROOT/META-INF/DexKit-LICENSE.txt" "$ROOT/META-INF/FlatBuffers-LICENSE.txt" "$ROOT/META-INF/libxposed-service-LICENSE.txt" "$BUILD/meta/META-INF/"
(cd "$BUILD/meta" && "$BT/aapt" add "$BUILD/unsigned/base.apk" META-INF/xposed/java_init.list META-INF/xposed/module.prop META-INF/xposed/scope.list META-INF/OHealthFluidUnlock-LICENSE.txt META-INF/DexKit-LICENSE.txt META-INF/FlatBuffers-LICENSE.txt META-INF/libxposed-service-LICENSE.txt)
for abi in arm64-v8a armeabi-v7a x86 x86_64; do
    mkdir -p "$BUILD/native/lib/$abi"
    cp "$DEPS/jni/$abi/libdexkit.so" "$BUILD/native/lib/$abi/"
    (cd "$BUILD/native" && "$BT/aapt" add "$BUILD/unsigned/base.apk" "lib/$abi/libdexkit.so")
done
"$BT/zipalign" -f 4 "$BUILD/unsigned/base.apk" "$ROOT/OHealthBridge-v2.97.0-unsigned.apk"
echo "Wrote $ROOT/OHealthBridge-v2.97.0-unsigned.apk"
