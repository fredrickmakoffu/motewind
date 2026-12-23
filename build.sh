#!/usr/bin/env bash
# Builds motewind.apk with Debian/Ubuntu packages: aapt apksigner zipalign dalvik-exchange android-sdk-platform-23
set -euo pipefail
cd "$(dirname "$0")"
JAR=/usr/lib/android-sdk/platforms/android-23/android.jar
rm -rf build && mkdir -p build/classes dist
javac -nowarn --release 8 -classpath "$JAR" -d build/classes $(find app/java -name '*.java')
dalvik-exchange --dex --min-sdk-version=26 --output=build/classes.dex build/classes
aapt package -f -M app/AndroidManifest.xml -S app/res -A app/assets -I "$JAR" -0 arsc -F build/unaligned.apk
(cd build && aapt add unaligned.apk classes.dex >/dev/null)
zipalign -f -p 4 build/unaligned.apk build/aligned.apk
[ -f signing.keystore ] || keytool -genkeypair -keystore signing.keystore -storepass motewind -keypass motewind \
  -alias motewind -keyalg RSA -keysize 2048 -validity 10000 -dname CN=Motewind
apksigner sign --ks signing.keystore --ks-pass pass:motewind --out dist/motewind.apk build/aligned.apk
apksigner verify --min-sdk-version 26 dist/motewind.apk
