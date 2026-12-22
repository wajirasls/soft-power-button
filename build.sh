#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"

SDK="${ANDROID_HOME:-/home/wajira/apk_sh/sdk}"
BT=$SDK/build-tools/34.0.0
PLATFORM=$SDK/platforms/android-34/android.jar
OUT=build

rm -rf $OUT
mkdir -p $OUT/compiled $OUT/classes $OUT/dex

# 1. Compile resources
$BT/aapt2 compile --dir res -o $OUT/compiled/res.zip

# 2. Link resources + manifest into an APK
$BT/aapt2 link -o $OUT/app-unsigned.apk \
    -I $PLATFORM \
    --manifest AndroidManifest.xml \
    --min-sdk-version 23 \
    --target-sdk-version 34 \
    $OUT/compiled/res.zip

# 3. Compile Java
javac -source 8 -target 8 -bootclasspath $PLATFORM \
    -d $OUT/classes $(find src -name '*.java')

# 4. Dex
$BT/d8 --lib $PLATFORM --min-api 23 --output $OUT/dex $(find $OUT/classes -name '*.class')

# 5. Package classes.dex into the APK
cp $OUT/dex/classes.dex $OUT/classes.dex
(cd $OUT && zip -q app-unsigned.apk classes.dex)

# 6. Align + sign
$BT/zipalign -f 4 $OUT/app-unsigned.apk $OUT/app-aligned.apk
if [ ! -f debug.keystore ]; then
    keytool -genkeypair -keystore debug.keystore -storepass android -keypass android \
        -alias androiddebugkey -keyalg RSA -keysize 2048 -validity 10000 \
        -dname "CN=Android Debug,O=Android,C=US"
fi
$BT/apksigner sign --ks debug.keystore --ks-pass pass:android --key-pass pass:android \
    --out $OUT/SoftPower.apk $OUT/app-aligned.apk

echo "Built: $OUT/SoftPower.apk"
