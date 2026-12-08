#!/bin/bash
# YouTube App build. Env (defaults are this workspace's paths):
#   ANDROID_HOME Android SDK with platforms/android-34 and build-tools/34.0.0 (Gradle + AGP 8.7 build the APK)
#   BUILD_TOOLS  build-tools 34.0.0 (zipalign, apksigner)
#   JAVA_HOME    JDK 17 (d8 fails on JDK 21)
#   APP_KEYSTORE / APP_KEYSTORE_PASS  deflight-app.p12 and its password
# Output: out/gen5w-youtube-app-v<V>-nemesis-package.zip and out/gen5w-youtube-app-v<V>-usb.zip
set -euo pipefail
cd "$(dirname "$0")"
BUILD_TOOLS=${BUILD_TOOLS:-/opt/asdk/sdk/build-tools/34.0.0}
export JAVA_HOME=${JAVA_HOME:-/opt/asdk/jdk-17.0.21.1+2}
export PATH="$JAVA_HOME/bin:$PATH"
PROXY_JAVA_OPTS=${JAVA_TOOL_OPTIONS:-}   # Gradle needs the proxy settings; the build tools don't
export JAVA_TOOL_OPTIONS=
APP_KEYSTORE=${APP_KEYSTORE:-keys/deflight-app.p12}
APP_KEYSTORE_PASS=${APP_KEYSTORE_PASS:-$(cat keys/deflight-app.p12.pass)}

V=$(sed -n "s/.*versionName '\([^']*\)'.*/\1/p" app/build.gradle)
B=stage
rm -rf "$B" && mkdir -p "$B" out

# the app and its engine (GeckoView 118, from Mozilla's Maven) through Gradle; signed here with the DeFlight key
export ANDROID_HOME=${ANDROID_HOME:-/opt/asdk/sdk}
echo "sdk.dir=$ANDROID_HOME" > local.properties
(JAVA_TOOL_OPTIONS="$PROXY_JAVA_OPTS" ${GRADLE:-/opt/gradle-8.14.3/bin/gradle} -q --no-daemon :app:assembleRelease)
"$BUILD_TOOLS/zipalign" -f 4 app/build/outputs/apk/release/app-release-unsigned.apk "$B/aligned.apk"
"$BUILD_TOOLS/apksigner" sign --ks "$APP_KEYSTORE" --ks-type PKCS12 --ks-key-alias deflight \
  --ks-pass "pass:$APP_KEYSTORE_PASS" --v1-signer-name DEFLIGHT --min-sdk-version 19 \
  --out "$B/YouTube.apk" "$B/aligned.apk"
"$BUILD_TOOLS/apksigner" verify "$B/YouTube.apk"

P="$B/pkg"
mkdir -p "$P/app"
sed "s/@VERSION@/$V/g" pkg/NEMESIS.data.in > "$P/NEMESIS.data"
cp pkg/icon.png "$P/icon.png"
mkdir -p "$P/scripts" && cp pkg/scripts/*.sh "$P/scripts/" && chmod 755 "$P/scripts/"*.sh
cp "$B/YouTube.apk" "$P/app/YouTube.apk"
PKG="out/gen5w-youtube-app-v$V-nemesis-package.zip"
rm -f "$PKG" && (cd "$P" && zip -q -X -r "../../$PKG" NEMESIS.data icon.png app scripts)

U="$B/usb"
mkdir -p "$U/packages"
printf '[nemesis]\nversion=1.0\ntype=install\npath=packages/deflight.yt.app.zip\n' > "$U/NEMESIS.data"
cp "$PKG" "$U/packages/deflight.yt.app.zip"
USB="out/gen5w-youtube-app-v$V-usb.zip"
rm -f "$USB" && (cd "$U" && zip -q -X -r "../../$USB" NEMESIS.data packages)
ls -l out
(cd out && sha256sum "gen5w-youtube-app-v$V-nemesis-package.zip" "gen5w-youtube-app-v$V-usb.zip" > SHA256SUMS && cat SHA256SUMS)
