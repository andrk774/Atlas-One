#!/bin/bash
# Offline fixture for the editor. This signing identity is temporary and never bundled.
set -eu
mkdir -p "$1";cd "$1"
mkdir -p res/values res/values-ru res/raw assets
cat >AndroidManifest.xml <<'XML'
<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="demo.atlas.sample" android:versionCode="1">
  <uses-sdk android:minSdkVersion="26" android:targetSdkVersion="35"/>
  <application android:label="@string/title" android:hasCode="false"/>
</manifest>
XML
echo '<resources><string name="title">Same</string><string name="same">Same</string><string name="other">Hello</string><string name="styled"><b>Bold</b></string></resources>' >res/values/strings.xml
echo '<resources><string name="title">Пример</string></resources>' >res/values-ru/strings.xml
printf 'hello\n' >assets/readme.txt
printf '{"demo":true}' >res/raw/config.json
printf '\0\0' >assets/binary.txt
aapt2 compile --dir res -o compiled.zip
aapt2 link -I "$ANDROID_JAR" --manifest AndroidManifest.xml -A assets -o sample.apk compiled.zip
if [ ! -s local.p12 ];then
  umask 077
  openssl rand -hex 16 > local.pass
  keytool -genkeypair -alias local -storetype PKCS12 -keystore local.p12 -storepass:file local.pass -keyalg RSA -keysize 2048 -validity 30 -dname CN=LocalTest
fi
apksigner sign --ks local.p12 --ks-pass file:local.pass --out input.apk sample.apk
