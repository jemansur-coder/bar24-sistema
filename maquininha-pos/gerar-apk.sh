#!/usr/bin/env bash
# Gera o APK do garçom para a maquininha da Get Store, sem Android Studio (Ubuntu ou o Docker bar24-apk da VPS):
#   sudo apt-get install openjdk-17-jdk-headless android-sdk-build-tools android-sdk-platform-23 apksigner zipalign dalvik-exchange zip curl
#
#   ./gerar-apk.sh teste   → versão de TESTE (mostra "VERSÃO DE TESTE", deixa trocar o servidor e simular o pagamento)
#   ./gerar-apk.sh loja    → versão final para enviar à Get Store (só HTTPS, servidor fixo)
#
# Assinatura v1 + v2 (exigência da Get Store). A chave da loja fica FORA da pasta do código, em $CHAVES
# (padrão /chaves no Docker, /home/bar24/chaves na VPS). Na primeira vez ela é criada. GUARDE UMA CÓPIA.
set -euo pipefail
cd "$(dirname "$0")"
MODO=${1:-teste}
[ "$MODO" = teste ] || [ "$MODO" = loja ] || { echo "Use: $0 teste|loja"; exit 1; }
. ./app.conf

SDKJAR=${ANDROID_JAR:-/usr/lib/android-sdk/platforms/android-23/android.jar}
DX=$(command -v dalvik-exchange || command -v dx)
B=build/$MODO
rm -rf "$B"; mkdir -p "$B"/{gen,classes,res,libs,kstd} saida

echo "1/7 Configuração ($MODO, versão $VERSAO_NOME / código $VERSAO_CODIGO)"
TESTE=false; CLEAR=false
[ "$MODO" = teste ] && TESTE=true && CLEAR=true
mkdir -p "$B/gen/br/com/bar24horas/garcom"
cat > "$B/gen/br/com/bar24horas/garcom/Config.java" <<JAVA
package br.com.bar24horas.garcom;
/** Gerado pelo gerar-apk.sh. Não edite. */
final class Config {
    static final boolean TESTE = $TESTE;
    static final String SERVIDOR = "$SERVIDOR";
    static final String VERSAO = "$VERSAO_NOME";
    private Config() {}
}
JAVA
sed -e "s#@PACOTE@#$PACOTE#" -e "s#@VCODE@#$VERSAO_CODIGO#" -e "s#@VNAME@#$VERSAO_NOME#" -e "s#@CLEARTEXT@#$CLEAR#" \
  AndroidManifest.xml > "$B/AndroidManifest.xml"

echo "2/7 Recursos"
aapt2 compile --dir res -o "$B/res/res.zip"
# a plataforma 23 não conhece <queries> (Android 11): o aapt2 só copia a tag para o manifesto final
aapt2 link -I "$SDKJAR" --manifest "$B/AndroidManifest.xml" --java "$B/gen" --custom-package br.com.bar24horas.garcom \
  -o "$B/base.apk" "$B/res/res.zip" --auto-add-overlay

echo "3/7 SDK de Hardware (libs/*.aar) e biblioteca do Kotlin que ele usa"
for a in libs/*.aar; do unzip -q -o -p "$a" classes.jar > "$B/libs/$(basename "$a" .aar).jar"; done
KSTD=libs/kotlin-stdlib-1.9.24.jar   # já vem na pasta (o Docker da VPS não tem curl)
[ -f "$KSTD" ] || curl -sfL -o "$KSTD" https://repo1.maven.org/maven2/org/jetbrains/kotlin/kotlin-stdlib/1.9.24/kotlin-stdlib-1.9.24.jar
(cd "$B/kstd" && unzip -q "../../../$KSTD" 'kotlin/*' && find kotlin -mindepth 1 -type d ! -path kotlin/jvm ! -path kotlin/jvm/internal -prune -exec rm -rf {} + && find . -type f ! -name '*.class' -delete)
CP=$(ls "$B"/libs/*.jar | tr '\n' ':')

echo "4/7 Compilando"
javac -nowarn -Xlint:-options -encoding UTF-8 -source 8 -target 8 -bootclasspath "$SDKJAR" -cp "$CP" -d "$B/classes" \
  $(find "$B/gen" src -name '*.java')

echo "5/7 Convertendo para Android (DEX)"
"$DX" --dex --min-sdk-version=22 --output="$B/classes.dex" "$B/classes" "$B"/libs/*.jar "$B/kstd"
cp "$B/base.apk" "$B/semassinatura.apk"
(cd "$B" && zip -q -j semassinatura.apk classes.dex)

echo "6/7 Alinhando"
zipalign -f -p 4 "$B/semassinatura.apk" "$B/alinhado.apk"

echo "7/7 Assinando (v1 + v2)"
if [ "$MODO" = loja ]; then
  CHAVES=${CHAVES:-/chaves}
  KS="$CHAVES/garcom-pos.keystore"
  SENHA_ARQ="$CHAVES/garcom-pos.senha"
  mkdir -p "$CHAVES"; chmod 700 "$CHAVES"
  if [ ! -f "$KS" ]; then
    echo "   Primeira vez: criando a chave de assinatura em $KS"
    head -c 24 /dev/urandom | base64 | tr -dc 'A-Za-z0-9' > "$SENHA_ARQ"; chmod 600 "$SENHA_ARQ"
    keytool -genkeypair -keystore "$KS" -storetype PKCS12 -storepass "$(cat "$SENHA_ARQ")" -keypass "$(cat "$SENHA_ARQ")" -alias bar24 \
      -keyalg RSA -keysize 3072 -validity 12000 -dname "CN=Bar 24 Horas, O=MindNext, C=BR" >/dev/null 2>&1
    chmod 600 "$KS"
    echo "   >>> GUARDE uma cópia de $KS e $SENHA_ARQ fora daqui (gerenciador de senhas). <<<"
  fi
  PASS=$(cat "$SENHA_ARQ")
else
  KS=build/teste.keystore; PASS=bar24teste
  [ -f "$KS" ] || keytool -genkeypair -keystore "$KS" -storetype PKCS12 -storepass "$PASS" -keypass "$PASS" -alias bar24 \
      -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Bar 24 Teste, O=MindNext, C=BR" >/dev/null 2>&1
fi
OUT="saida/bar24-garcom-pos-$VERSAO_NOME-$MODO.apk"
apksigner sign --ks "$KS" --ks-pass "pass:$PASS" --ks-key-alias bar24 --min-sdk-version 22 \
  --v1-signing-enabled true --v2-signing-enabled true --v3-signing-enabled false --v4-signing-enabled false --out "$OUT" "$B/alinhado.apk"
apksigner verify --verbose "$OUT" | grep -E "Verified using v1|Verified using v2"
rm -rf "$B"
echo "Pronto: $OUT ($(du -h "$OUT" | cut -f1))"
