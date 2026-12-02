#!/usr/bin/env bash
# Gera o APK do app nativo do garçom (GetNet) SEM Android Studio (Linux/Ubuntu):
#   sudo apt-get install android-sdk-build-tools android-sdk-platform-23 apksigner zipalign dalvik-exchange
# O jeito "oficial" é abrir a pasta android-getnet/ no Android Studio (ou ./gradlew assembleRelease).
# Uso: android-getnet/build-apk-sem-android-studio.sh [chave.keystore] [senha]
# Assina com v1 + v2 (exigência GetNet; --min-sdk-version 21 força a v1, que o apksigner pula quando minSdk >= 24). Guarde a chave: atualizações exigem a mesma.
set -euo pipefail
cd "$(dirname "$0")"
B=build
SDKJAR=${ANDROID_JAR:-/usr/lib/android-sdk/platforms/android-23/android.jar}
KS=${1:-$B/teste.keystore}
PASS=${2:-bar24teste}
DX=$(command -v dalvik-exchange || command -v dx)
G=app/build.gradle
PKG=$(grep -o "applicationId '[^']*'" $G | head -1 | cut -d"'" -f2)
NS=$(grep -o "namespace '[^']*'" $G | head -1 | cut -d"'" -f2)
VCODE=$(grep -o 'versionCode [0-9][0-9]*' $G | head -1 | awk '{print $2}')
VER=$(grep -o "versionName '[^']*'" $G | head -1 | cut -d"'" -f2)
MIN=$(grep -o 'minSdk [0-9][0-9]*' $G | head -1 | awk '{print $2}')
TGT=$(grep -o 'targetSdk [0-9][0-9]*' $G | head -1 | awk '{print $2}')

rm -rf "$B/tmp"; mkdir -p "$B/tmp"/{res,gen,classes}
echo "1/5 Recursos (aapt2)"
# a plataforma 23 do apt não conhece <queries> (Android 11): o aapt2 apenas copia a tag
sed "s#<manifest xmlns:android=\"http://schemas.android.com/apk/res/android\">#<manifest xmlns:android=\"http://schemas.android.com/apk/res/android\" package=\"$NS\" android:versionCode=\"$VCODE\" android:versionName=\"$VER\"><uses-sdk android:minSdkVersion=\"$MIN\" android:targetSdkVersion=\"$TGT\" />#" \
  app/src/main/AndroidManifest.xml > "$B/tmp/AndroidManifest.xml"
aapt2 compile --dir app/src/main/res -o "$B/tmp/res/res.zip"
aapt2 link -I "$SDKJAR" --manifest "$B/tmp/AndroidManifest.xml" --java "$B/tmp/gen" -o "$B/tmp/base.apk" "$B/tmp/res/res.zip" \
  --rename-manifest-package "$PKG"
echo "2/5 Compilando Java"
javac -nowarn -Xlint:-options -source 8 -target 8 -bootclasspath "$SDKJAR" -d "$B/tmp/classes" $(find "$B/tmp/gen" app/src/main/java -name '*.java')
echo "3/5 DEX"
"$DX" --dex --min-sdk-version=$MIN --output="$B/tmp/classes.dex" "$B/tmp/classes"
(cd "$B/tmp" && cp base.apk semassinatura.apk && zip -q -j semassinatura.apk classes.dex)
echo "4/5 Alinhando"
zipalign -f -p 4 "$B/tmp/semassinatura.apk" "$B/tmp/alinhado.apk"
echo "5/5 Assinando (v1 + v2)"
if [ ! -f "$KS" ]; then
  keytool -genkeypair -keystore "$KS" -storepass "$PASS" -keypass "$PASS" -alias bar24 \
    -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Bar 24 Horas, O=MindNext, C=BR" >/dev/null 2>&1
fi
OUT="$B/bar24-garcom-getnet-$VER.apk"
apksigner sign --ks "$KS" --ks-pass "pass:$PASS" --ks-key-alias bar24 --min-sdk-version 21 --v1-signing-enabled true --v2-signing-enabled true --out "$OUT" "$B/tmp/alinhado.apk"
apksigner verify --verbose --min-sdk-version 21 "$OUT" | grep -E "v1 scheme|v2 scheme"
echo "Pronto: android-getnet/$OUT"
