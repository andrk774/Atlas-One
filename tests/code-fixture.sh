#!/bin/bash
set -eu
here=$(cd "$(dirname "$0")" && pwd)
mkdir -p "$1";cd "$1"
mkdir -p compiled dex assets
cat >AndroidManifest.xml <<'XML'
<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="demo.atlas.sample" android:versionName="original" android:versionCode="1">
  <uses-sdk android:minSdkVersion="26" android:targetSdkVersion="35"/>
  <application android:label="Demo" android:allowBackup="false">
    <activity android:name="demo.atlas.sample.Home" android:exported="true"/>
  </application>
</manifest>
XML
echo 'initial' >assets/note.txt
javac -proc:none -source 8 -target 8 -bootclasspath "$ANDROID_JAR" -d compiled "$here"/fixture/*.java
"${D8:-d8}" --min-api 26 --lib "$ANDROID_JAR" --output dex compiled/demo/atlas/sample/*.class
aapt2 link -I "$ANDROID_JAR" --manifest AndroidManifest.xml -A assets -o code.apk
python3 -c 'import zipfile
with zipfile.ZipFile("code.apk","a") as z:z.write("dex/classes.dex","classes.dex")'
