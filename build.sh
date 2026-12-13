#!/bin/bash
set -eu
bt=${BT:-$ANDROID_HOME/build-tools/35.0.0}
jar=$ANDROID_HOME/platforms/android-35/android.jar
mkdir -p out/classes
if [ -n "${ECJ:-}" ]; then
 java -jar "$ECJ" -1.8 -encoding UTF-8 -bootclasspath "$jar:$bt/core-lambda-stubs.jar" -d out/classes Main.java
else
 javac -encoding UTF-8 -source 8 -target 8 -bootclasspath "$jar:$bt/core-lambda-stubs.jar" -d out/classes Main.java
fi
"$bt/d8" --lib "$jar" --min-api 28 --output out $(find out/classes -name '*.class')
"$bt/aapt2" link -I "$jar" --manifest AndroidManifest.xml -o out/base.apk
(cd out && zip -q base.apk classes.dex)
"$bt/zipalign" -f 4 out/base.apk out/aligned.apk
"$bt/apksigner" sign --ks "${KEYSTORE:?}" --ks-pass env:KS_PASS --out PhoneManager.apk out/aligned.apk
"$bt/apksigner" verify --print-certs PhoneManager.apk
