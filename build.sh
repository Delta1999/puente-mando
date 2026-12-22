#!/usr/bin/env bash
# Compila, prueba y firma el APK sin Gradle. Uso: ./build.sh
set -euo pipefail
cd "$(dirname "$0")"
SDK="${ANDROID_HOME:-$HOME/Android/Sdk}"
BT="$SDK/build-tools/34.0.0"
JAR="$SDK/platforms/android-34/android.jar"

rm -rf build && mkdir -p build/gen build/classes build/test build/dex
javac -d build/test src/es/puente/mando/Keys.java test/KeysTest.java
java -cp build/test KeysTest

"$BT/aapt2" compile --dir res -o build/res.zip
"$BT/aapt2" link -I "$JAR" --manifest AndroidManifest.xml --java build/gen -o build/base.apk build/res.zip
javac --release 17 -classpath "$JAR" -d build/classes $(find src build/gen -name '*.java')
"$BT/d8" --min-api 33 --lib "$JAR" --output build/dex $(find build/classes -name '*.class')
(cd build/dex && zip -q ../base.apk classes.dex)
"$BT/zipalign" -f 4 build/base.apk build/aligned.apk

[ -f debug.keystore ] || keytool -genkeypair -keystore debug.keystore -storepass android -keypass android \
    -alias debug -keyalg RSA -validity 10000 -dname "CN=Debug"
"$BT/apksigner" sign --ks debug.keystore --ks-pass pass:android --out puente-mando.apk build/aligned.apk
echo "APK: $PWD/puente-mando.apk"
