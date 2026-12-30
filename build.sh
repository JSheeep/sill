#!/bin/bash
# apt install default-jdk aapt apksigner zipalign dalvik-exchange libandroid-23-java
set -e; cd "$(dirname "$0")"; J=/usr/lib/android-sdk/platforms/android-23/android.jar
rm -rf out; mkdir -p out/c out/t out/stub
javac -Xlint:-options --release 8 -cp $J -d out/stub stubs/android/webkit/*.java
javac -Xlint:-options -Xlint:-deprecation -source 8 -target 8 -bootclasspath $J -cp out/stub -d out/c src/dev/cleanlauncher/bar/*.java
javac -d out/t -cp out/c test/T.java; java -cp out/t:out/c dev.cleanlauncher.bar.T
dalvik-exchange --dex --min-sdk-version=28 --output=out/classes.dex out/c
aapt package -f -M AndroidManifest.xml -S res -A assets -I $J -F out/raw.apk
(cd out && aapt add raw.apk classes.dex >/dev/null); zipalign -f -p 4 out/raw.apk out/al.apk
[ -f signing.keystore ] || keytool -genkeypair -keystore signing.keystore -storepass cleanlauncher -alias launcher -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Clean Launcher" 2>/dev/null
apksigner sign --ks signing.keystore --ks-pass pass:cleanlauncher --out clean-launcher.apk out/al.apk; rm -f *.idsig
apksigner verify --verbose clean-launcher.apk | grep -E "^Verif|v2|v3 "; aapt dump badging clean-launcher.apk | grep -E "package|sdk|target|leanback"

# Test the page that is really inside the finished app
rm -rf out/apk; mkdir out/apk; unzip -q clean-launcher.apk 'assets/*' -d out/apk
R=$(python3 test/run.py /tmp/shots "$PWD/out/apk/assets" 2>&1); echo "$R" | tail -5; [ "$R" = "page ok" ] || { rm -f clean-launcher.apk; echo "NOT BUILT: page test failed"; exit 1; }
