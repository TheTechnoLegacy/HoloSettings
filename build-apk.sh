#!/bin/sh
# Builds TechnoSettings.apk without Gradle. Needs (Ubuntu/Debian): openjdk-21-jdk-headless aapt apksigner zipalign dalvik-exchange
# and an android.jar (API 34), e.g. https://raw.githubusercontent.com/Sable/android-platforms/master/android-34/android.jar
set -e
JAR=${1:-android.jar}
OUT=build; M=app/src/main
rm -rf $OUT && mkdir -p $OUT/gen $OUT/classes
aapt package -f -m -J $OUT/gen -M $M/AndroidManifest.xml -S $M/res -I "$JAR" --min-sdk-version 23 --target-sdk-version 24 --version-code 1 --version-name 1.0 -F $OUT/unsigned.apk
javac -nowarn -source 8 -target 8 -encoding UTF-8 -bootclasspath "$JAR" -d $OUT/classes $OUT/gen/com/techno/settings/R.java $M/java/com/techno/settings/*.java
dalvik-exchange --dex --min-sdk-version=23 --output=$OUT/classes.dex $OUT/classes
( cd $OUT && cp unsigned.apk unaligned.apk && aapt add unaligned.apk classes.dex && zipalign -p -f 4 unaligned.apk aligned.apk )
# Keep debug.keystore in the project folder: every build must use the SAME key, or Android refuses to update the installed app.
[ -f debug.keystore ] || keytool -genkeypair -keystore debug.keystore -storepass android -keypass android -alias androiddebugkey -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Android Debug,O=Android,C=US"
apksigner sign --ks debug.keystore --ks-pass pass:android --key-pass pass:android --ks-key-alias androiddebugkey --out $OUT/TechnoSettings.apk $OUT/aligned.apk
echo "Built $OUT/TechnoSettings.apk"
