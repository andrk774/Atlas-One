#!/usr/bin/env bash
# Linux / JDK 21+. Run against a signed APK. No Android device, external provider or Internet access.
set -euo pipefail
apk=$(realpath "$1")
cd "$(dirname "$0")"/../..
jni=app/src/main/cpp/neural48.cpp
src=app/src/main/java/ru/fraza/translate
out=$(mktemp -d)
positions=$(python3 -B tools/neural48/models.py --all-offsets --verify "$apk")
read -r -a offsets <<< "$positions"
JAVA_HOME=${JAVA_HOME:-$(dirname "$(dirname "$(readlink -f "$(command -v javac)")")")}
g++ -O3 -std=c++17 -pthread -march=native -fPIC -shared \
    -I"$JAVA_HOME/include" -I"$JAVA_HOME/include/linux" "$jni" -o "$out/libatlasnmt.so"
javac --release 11 -d "$out" "$src"/{Tokenizer48,Native48,Opus48,MadTokenizer49,Inference48}.java tests/neural48/{Smoke48,LongText48,MadSmoke49}.java
java --enable-native-access=ALL-UNNAMED -Xmx128m -Djava.library.path="$out" -cp "$out" \
    ru.fraza.translate.Smoke48 app/src/main/assets/neural48 "$apk" "${offsets[@]}"
java --enable-native-access=ALL-UNNAMED -Xmx128m -Djava.library.path="$out" -cp "$out" \
    ru.fraza.translate.LongText48 app/src/main/assets/neural48 "$apk" "${offsets[0]}"
if [[ ${#offsets[@]} == 11 ]]; then
  java --enable-native-access=ALL-UNNAMED -Xmx160m -Djava.library.path="$out" -cp "$out" \
      ru.fraza.translate.MadSmoke49 app/src/main/assets/neural48 "$apk" "${offsets[10]}"
fi
