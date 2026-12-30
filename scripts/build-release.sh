#!/usr/bin/env bash
# Build with official Android SDK Build-Tools 35.0.0, Android API 35, JDK (or ECJ).
# The release signing keystore/password are supplied externally and are NEVER in source.
set -euo pipefail
cd "$(dirname "$0")/.."
: "${ANDROID_SDK_ROOT:?Set ANDROID_SDK_ROOT to your Android SDK directory}"
: "${CAREER_KEYSTORE:?Set CAREER_KEYSTORE to your private release.p12 path}"
: "${CAREER_PASSWORD_FILE:?Set CAREER_PASSWORD_FILE to the private signing-password.txt path}"
BT="${ANDROID_BUILD_TOOLS:-$ANDROID_SDK_ROOT/build-tools/35.0.0}"
SDK="$ANDROID_SDK_ROOT/platforms/android-35/android.jar"
KEY=$(realpath "$CAREER_KEYSTORE")
PASS=$(realpath "$CAREER_PASSWORD_FILE")
BUILD="$PWD/build/manual"
mkdir -p "$BUILD"/{gen,classes,dex}
rm -rf "$BUILD/classes" "$BUILD/dex"; mkdir -p "$BUILD/classes" "$BUILD/dex"
"$BT/aapt2" compile --dir app/src/main/res -o "$BUILD/res.zip"
"$BT/aapt2" link -I "$SDK" --manifest app/src/main/AndroidManifest.xml --java "$BUILD/gen" -o "$BUILD/base.apk" "$BUILD/res.zip"
mapfile -t SRC < <(find app/src/main/java "$BUILD/gen" -name '*.java')
if [[ -n "${ECJ_JAR:-}" ]]; then
  java -jar "$ECJ_JAR" -source 8 -target 8 -bootclasspath "$SDK:$BT/core-lambda-stubs.jar" -proc:none -d "$BUILD/classes" "${SRC[@]}"
else
  javac -source 8 -target 8 -bootclasspath "$SDK:$BT/core-lambda-stubs.jar" -proc:none -d "$BUILD/classes" "${SRC[@]}"
fi
mapfile -t CLASSES < <(find "$BUILD/classes" -name '*.class')
"$BT/d8" --release --min-api 26 --lib "$SDK" --output "$BUILD/dex" "${CLASSES[@]}"
cp "$BUILD/base.apk" "$BUILD/unsigned.apk"
(cd "$BUILD/dex"; zip -q -0 ../unsigned.apk classes.dex)
"$BT/zipalign" -f -p 4 "$BUILD/unsigned.apk" "$BUILD/aligned.apk"
"$BT/apksigner" sign --ks "$KEY" --ks-key-alias careercreator --ks-pass "file:$PASS" --v1-signing-enabled true --v2-signing-enabled true --v3-signing-enabled true --out "$BUILD/MyCareer_Creator.apk" "$BUILD/aligned.apk"
"$BT/apksigner" verify --verbose --print-certs "$BUILD/MyCareer_Creator.apk"
"$BT/zipalign" -c -p 4 "$BUILD/MyCareer_Creator.apk"
sha256sum "$BUILD/MyCareer_Creator.apk"
