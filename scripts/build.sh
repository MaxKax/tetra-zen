#!/bin/bash
# Builds the app without Gradle.
# Needs JDK 11 or newer and ANDROID_HOME with platform 36 and build-tools 36 or newer.
# Writes app/build/tetrazen-unsigned.apk, or a signed app/build/tetrazen.apk
# if KEYSTORE and KEYSTORE_PASS_FILE are set.
set -euo pipefail

root="$(cd "$(dirname "$0")/.." && pwd)"
app="$root/app"
[ -f "$root/scripts/local.sh" ] && . "$root/scripts/local.sh" # own paths, not in the repository

if [ -z "${ANDROID_JAR:-}" ]; then
  sdk="${ANDROID_HOME:-${ANDROID_SDK_ROOT:?ANDROID_HOME is not set}}"
  tools="${BUILD_TOOLS:-$(ls -d "$sdk"/build-tools/3[6-9]* | grep -v -- -rc | sort -V | tail -1)}"
  export PATH="$tools:$PATH"
  ANDROID_JAR="$sdk/platforms/android-36/android.jar"
  D8_JAR="$tools/lib/d8.jar"
fi

tmp="$(mktemp -d)"
trap 'rm -rf "$tmp"' EXIT
mkdir -p "$tmp/classes" "$tmp/dex" "$tmp/gen" "$app/build"

aapt package -f -m -J "$tmp/gen" -M "$app/AndroidManifest.xml" -S "$app/res" -A "$app/assets" \
  -I "${RES_JAR:-$ANDROID_JAR}" -F "$tmp/raw.apk"

# Sorted, so the same sources always give the same APK
find "$app/src" "$tmp/gen" -name '*.java' | LC_ALL=C sort > "$tmp/sources"
javac --release 11 -nowarn -encoding UTF-8 -classpath "$ANDROID_JAR" -d "$tmp/classes" @"$tmp/sources"
java -cp "$D8_JAR" com.android.tools.r8.D8 --release --min-api 30 --lib "$ANDROID_JAR" \
  --output "$tmp/dex" $(find "$tmp/classes" -name '*.class' | LC_ALL=C sort)
(cd "$tmp/dex" && touch -t 200801010000 classes.dex && aapt add "$tmp/raw.apk" classes.dex > /dev/null)
zipalign -f -p 4 "$tmp/raw.apk" "$tmp/aligned.apk"

if [ -n "${KEYSTORE:-}" ]; then
  out="$app/build/tetrazen.apk"
  apksigner sign --ks "$KEYSTORE" --ks-pass "file:$KEYSTORE_PASS_FILE" --out "$tmp/signed.apk" "$tmp/aligned.apk"
  apksigner verify "$tmp/signed.apk"
  cp "$tmp/signed.apk" "$out"
else
  out="$app/build/tetrazen-unsigned.apk"
  cp "$tmp/aligned.apk" "$out"
fi
echo "done: $out ($(du -h "$out" | cut -f1))"
