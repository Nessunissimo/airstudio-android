#!/bin/bash
# Reproducible build of the unofficial Android wrapper.
#
#   ./scripts/build.sh [output.apk]
#
# Environment (all optional):
#   ANDROID_SDK   Android SDK dir (default: $ANDROID_HOME, else ~/Android/Sdk)
#   JAVA_HOME     JDK 17+ (default: java on PATH)
#   KEYSTORE      signing keystore outside this repo; if unset a throwaway
#                 debug keystore is generated under .cache/ (gitignored)
#   KEYSTORE_PASS / KEY_PASS / KEY_ALIAS   signing credentials
#
# Nothing in this repo contains firmware binaries, chime sounds, product
# photos, vendor logos or binary icon files: firmware is downloaded at
# runtime from the upstream Studio site, the other assets are replaced at
# build time with neutral placeholders (scripts/generate-placeholders.py),
# and the launcher icons are copied at build time from the pinned upstream
# checkout (public/studio-icon-512.png / studio-icon-maskable-512.png).
set -euo pipefail
cd "$(dirname "$0")/.."
ROOT="$PWD"
UPSTREAM_URL="https://github.com/airpodsreplicas/airreps-studio.git"
UPSTREAM_COMMIT="d5c53775a37031a852f53f667b4f46a2a388480b"
OUT="${1:-$ROOT/dist-test/airstudio-android.apk}"
CACHE="$ROOT/.cache"
mkdir -p "$CACHE" "$(dirname "$OUT")"

SDK="${ANDROID_SDK:-${ANDROID_HOME:-$HOME/Android/Sdk}}"
# Local convenience fallback used by the original author; harmless elsewhere.
if [ ! -d "$SDK/build-tools" ] && [ -d "$HOME/workspace/idroid-home/tools/sdk" ]; then
  SDK="$HOME/workspace/idroid-home/tools/sdk"
  [ -z "${JAVA_HOME:-}" ] && [ -d "$HOME/workspace/idroid-home/tools/jdk" ] && JAVA_HOME="$HOME/workspace/idroid-home/tools/jdk"
fi
BT="$(ls -d "$SDK"/build-tools/*/ | sort -V | tail -1)"
AJ="$(ls "$SDK"/platforms/android-*/android.jar | sort -V | tail -1)"
[ -n "${JAVA_HOME:-}" ] && export PATH="$JAVA_HOME/bin:$PATH"
JAVA="${JAVA_HOME:+$JAVA_HOME/bin/}java"
JAVAC="${JAVA_HOME:+$JAVA_HOME/bin/}javac"
KEYTOOL="${JAVA_HOME:+$JAVA_HOME/bin/}keytool"
echo "SDK=$SDK build-tools=$BT"

# 1. Upstream web app, pinned commit + our UI patch
WEB="$CACHE/upstream"
# Shallow-fetch only the pinned commit: upstream history carries large
# firmware binaries we neither need nor redistribute.
if [ ! -d "$WEB/.git" ]; then
  mkdir -p "$WEB" && git -C "$WEB" init -q
  git -C "$WEB" remote add origin "$UPSTREAM_URL"
fi
if ! git -C "$WEB" cat-file -e "$UPSTREAM_COMMIT^{commit}" 2>/dev/null; then
  git -C "$WEB" fetch -q --depth 1 origin "$UPSTREAM_COMMIT"
fi
git -C "$WEB" checkout -q -f "$UPSTREAM_COMMIT"
git -C "$WEB" clean -q -fd
for patch in "$ROOT"/patches/*.patch; do git -C "$WEB" apply "$patch"; done
(cd "$WEB" && npm ci --no-audit --no-fund && npm run build)

# 2. Assemble web assets, dropping anything we do not redistribute
WWW="$CACHE/www"
rm -rf "$WWW" && mkdir -p "$WWW"
cp -a "$WEB/dist/." "$WWW/"
rm -rf "$WWW/firmware" "$WWW/chimes" "$WWW/buds" "$WWW/chips" \
       "$WWW/og-banner.png" "$WWW/_headers" "$WWW/_redirects"
python3 "$ROOT/scripts/generate-placeholders.py" "$WWW"
# The home illustration was removed; do not precache its old placeholder.
python3 - "$WWW/sw.js" <<'PY'
import pathlib, re, sys
p = pathlib.Path(sys.argv[1])
if p.exists():
    s = p.read_text()
    s = re.sub(r'\["\./buds/studio-pair\.webp","[^"]+"\],?', '', s)
    p.write_text(s)
PY
cp "$ROOT/android/assets-src/ble-shim.js" "$ROOT/android/assets-src/studio-ui.css" "$WWW/"
cp "$ROOT/LICENSE" "$WWW/LICENSE.txt"
cat > "$WWW/NOTICE.txt" <<'EOF'
AirStudio Android — unofficial Android companion based on AirReps Studio (MIT), upstream:
https://github.com/airpodsreplicas/airreps-studio
UI/EQ/controls work offline; firmware is not bundled and is downloaded
online from the upstream Studio site. The launcher/header icon is the
upstream AirReps Studio icon, used under the MIT license. Not affiliated
with Apple, AirReps, Airoha or FlyCC. Trademarks belong to their owners.
EOF
python3 - "$WWW/index.html" <<'PY'
import pathlib, sys
p = pathlib.Path(sys.argv[1]); s = p.read_text()
for tag, anchor in [('<script src="/ble-shim.js"></script>', "<head>"),
                    ('<link rel="stylesheet" href="/studio-ui.css">', "</head>")]:
    if tag not in s:
        s = s.replace(anchor, (anchor + "\n    " + tag) if anchor == "<head>"
                      else ("    " + tag + "\n  " + anchor), 1)
p.write_text(s)
PY
node --check "$WWW/ble-shim.js"

# 3. Compile the native wrapper and package the APK
BUILD="$CACHE/build"
rm -rf "$BUILD" && mkdir -p "$BUILD/compiled" "$BUILD/classes" "$BUILD/dex" "$BUILD/assets"
cp -a "$WWW" "$BUILD/assets/www"
# Stage resources and drop in the launcher icons from the pinned upstream
# checkout: the PNGs are build-time copies, never committed to this repo.
RES="$BUILD/res"
cp -a "$ROOT/android/app/res" "$RES"
mkdir -p "$RES/mipmap-xxxhdpi" "$RES/drawable-nodpi"
cp "$WEB/public/studio-icon-512.png" "$RES/mipmap-xxxhdpi/ic_launcher.png"
cp "$WEB/public/studio-icon-maskable-512.png" \
   "$RES/drawable-nodpi/ic_launcher_foreground.png"
"$BT/aapt2" compile --dir "$RES" -o "$BUILD/compiled"
"$BT/aapt2" link -o "$BUILD/unsigned.apk" -I "$AJ" \
  --manifest "$ROOT/android/app/AndroidManifest.xml" -A "$BUILD/assets" \
  "$BUILD"/compiled/*.flat \
  --min-sdk-version 26 --target-sdk-version 34 \
  --version-code 1 --version-name 0.1.0-airstudio1
"$JAVAC" -encoding UTF-8 --release 8 -cp "$AJ" -d "$BUILD/classes" \
  $(find "$ROOT/android/app/src" -name '*.java')
"$BT/d8" --lib "$AJ" --output "$BUILD/dex" $(find "$BUILD/classes" -name '*.class')
(cd "$BUILD" && zip -q unsigned.apk -j dex/classes.dex)
"$BT/zipalign" -f 4 "$BUILD/unsigned.apk" "$BUILD/aligned.apk"

KS="${KEYSTORE:-$CACHE/debug.keystore}"
if [ ! -f "$KS" ]; then
  "$KEYTOOL" -genkeypair -keystore "$KS" -storepass "${KEYSTORE_PASS:-android}" \
    -keypass "${KEY_PASS:-android}" -alias "${KEY_ALIAS:-unofficial}" \
    -keyalg RSA -keysize 2048 -validity 10000 \
    -dname "CN=AirStudio Android, C=IT" >/dev/null
fi
"$BT/apksigner" sign --ks "$KS" --ks-pass "pass:${KEYSTORE_PASS:-android}" \
  --key-pass "pass:${KEY_PASS:-android}" --out "$OUT" "$BUILD/aligned.apk"
"$BT/apksigner" verify --verbose "$OUT" | head -4
"$BT/aapt" dump badging "$OUT" | head -4
ls -lh "$OUT"; sha256sum "$OUT"
echo BUILD_OK "$OUT"
