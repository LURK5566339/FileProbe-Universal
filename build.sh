#!/bin/bash
set -e
# Android SDK 路径：默认值按作者机器的布局，换机器时用环境变量覆盖
SDK=${ANDROID_SDK:-/opt/android-sdk/android-12}
BT=$SDK
AJ=$SDK/android.jar
cd "$(dirname "$0")"
rm -rf out && mkdir -p out/gen out/classes out/dex out/compiled
echo "[1/6] aapt2 compile"
$BT/aapt2 compile --dir app/src/main/res -o out/compiled/res.zip
i=0
for r in $(find app/build/libs -maxdepth 2 -type d -name res); do
  i=$((i+1))
  $BT/aapt2 compile --dir "$r" -o out/compiled/lib$i.zip || echo "skip $r"
done
echo "[2/6] aapt2 link"
PKGS=$(for d in app/build/libs/*/; do if [ -f "$d/AndroidManifest.xml" ]; then grep -o 'package="[^"]*"' "$d/AndroidManifest.xml" | head -1 | sed 's/package="//;s/"//'; fi; done | sort -u | paste -sd: -)
$BT/aapt2 link -o out/base.apk -I "$AJ" \
  --manifest app/src/main/AndroidManifest.xml \
  --java out/gen --min-sdk-version 28 --target-sdk-version 31 --version-code 5 --version-name 1.2.0 \
  --extra-packages "$PKGS" --auto-add-overlay \
  -A app/src/main/assets \
  out/compiled/*.zip
echo "[3/6] javac"
find app/src/main/java out/gen -name '*.java' > out/sources.txt
javac --release 8 -encoding UTF-8 -nowarn \
  -cp "$AJ:$(ls app/build/libs/*/classes.jar | paste -sd: -)" \
  -d out/classes @out/sources.txt 2>&1 | grep -v "^Note:" | grep -v "bootstrap class path" || true
if [ ! -f out/classes/com/xikeworks/fileprobe/universal/MainActivity.class ]; then echo "JAVAC FAILED"; exit 1; fi
echo "[4/6] d8"
LIBS=$(ls app/build/libs/*/classes.jar | paste -sd' ' -)
$BT/d8 --min-api 28 --lib "$AJ" --release --output out/dex $(find out/classes -name '*.class') $LIBS
echo "[5/6] package"
cp out/base.apk out/unsigned.apk
(cd out/dex && zip -q ../unsigned.apk classes*.dex)
python3 normalize_zip.py out/unsigned.apk out/unsigned_norm.apk
$BT/zipalign -f -p 4 out/unsigned_norm.apk out/aligned.apk
echo "[6/6] sign"
# 这里用调试签名，只为验证产物可安装；正式发布请换成自己的 keystore
$BT/apksigner sign --ks ~/.android/debug.keystore --ks-pass pass:android --key-pass pass:android \
  --ks-key-alias android --out out/FileProbe-Universal-1.2.0.apk out/aligned.apk
$BT/apksigner verify --print-certs out/FileProbe-Universal-1.2.0.apk | head -5
ls -la out/FileProbe-Universal-1.2.0.apk
