#!/usr/bin/env bash
# Baut die APK direkt mit den Android-Build-Tools (ohne Gradle). Aufruf: bash build.sh
set -euo pipefail
cd "$(dirname "$0")"
SDK="${ANDROID_HOME:?ANDROID_HOME fehlt}"; SDK="${SDK//\\//}"
JH="${JAVA_HOME:?JAVA_HOME fehlt}"; JH="${JH//\\//}"
BT="$SDK/build-tools/35.0.0"; JAR="$SDK/platforms/android-35/android.jar"
rm -rf build; mkdir -p build/cls build/dex
"$BT/aapt2" compile --dir res -o build/res.zip
"$BT/aapt2" link -o build/base.apk -I "$JAR" --manifest AndroidManifest.xml -A assets --java build/gen build/res.zip
"$JH/bin/javac" -encoding UTF-8 -source 11 -target 11 -Xlint:-options -cp "$JAR" -d build/cls build/gen/com/songliste/platinum/R.java src/com/songliste/platinum/*.java
echo '-keep class com.songliste.platinum.MainActivity { public <init>(); }' > build/rules.pro
"$JH/bin/jar" cf build/cls.jar -C build/cls .
"$JH/bin/java" -cp "$BT/lib/d8.jar" com.android.tools.r8.R8 --release --min-api 21 --lib "$JAR" --pg-conf build/rules.pro --output build/dex build/cls.jar
"$JH/bin/jar" uf build/base.apk -C build/dex classes.dex
"$BT/zipalign" -f -p 4 build/base.apk build/aligned.apk
if [ ! -f signing.p12 ]; then
  python -c "import secrets;print(secrets.token_hex(16),end='')" > signing.pass
  "$JH/bin/keytool" -genkeypair -keystore signing.p12 -storetype PKCS12 -storepass:file signing.pass -alias app -keyalg RSA -keysize 3072 -validity 10950 -dname "CN=Karaoke Songliste"
fi
"$JH/bin/java" -jar "$BT/lib/apksigner.jar" sign --ks signing.p12 --ks-pass file:signing.pass --ks-key-alias app --v1-signing-enabled true --v2-signing-enabled true --out Karaoke-Songlist.apk build/aligned.apk
rm -f Karaoke-Songlist.apk.idsig
"$JH/bin/java" -jar "$BT/lib/apksigner.jar" verify --verbose --min-sdk-version 21 Karaoke-Songlist.apk | head -5
"$BT/aapt2" dump badging Karaoke-Songlist.apk | grep -E "^package|sdkVersion|targetSdk|launchable|permission" || true
ls -la Karaoke-Songlist.apk
