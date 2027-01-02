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
javac --release 11 -d "$out" "$src"/{Tokenizer48,Native48,Opus48,MadTokenizer49,Quantity494,Context494,Meaning494,Reading499,Instructions410,Everyday410,Cross410,TimeMode410,Context410,Details411,Retry411,Situations411,Periods411,Transit411,Precision411,Direction411,Grammar411,Context412,Weekly412,Usage412,Aspect412,Choices412,Place412,Location413,Slavic413,French413,Retry413,Gerund413,Roles413,English413,Service413,Euro413,Views414,Retail414,Consistency414,German414,Temporal414,Places414,Weather414,Plans415,Arrivals415,PostTime415,Appointments415,Venues415,Everyday416,Household416,Admission416,Service416,German416,Transit416,Journey416,Requests416,Paths416,Idiom416,Details417,Everyday417,Errands417,Requests417,Alarm417,Plans417,Transit417,Idioms417,Context418,Usage418,Nuance418,Idiom418,Russian418,Measure499,Sense499,Refine499,Inference48,Inuktitut497,Meitei497,Klingon497}.java tests/neural48/{Smoke48,LongText48,MadSmoke49,Script497}.java
java --enable-native-access=ALL-UNNAMED -Xmx128m -Djava.library.path="$out" -cp "$out" \
    ru.fraza.translate.Smoke48 app/src/main/assets/neural48 "$apk" "${offsets[@]}"
java --enable-native-access=ALL-UNNAMED -Xmx128m -Djava.library.path="$out" -cp "$out" \
    ru.fraza.translate.LongText48 app/src/main/assets/neural48 "$apk" "${offsets[0]}"
java --enable-native-access=ALL-UNNAMED -Xmx200m -Djava.library.path="$out" -cp "$out" \
    ru.fraza.translate.Script497 app/src/main/assets/neural48 "$apk" "${offsets[@]}"
if [[ ${#offsets[@]} == 14 ]]; then
  java --enable-native-access=ALL-UNNAMED -Xmx160m -Djava.library.path="$out" -cp "$out" \
      ru.fraza.translate.MadSmoke49 app/src/main/assets/neural48 "$apk" "${offsets[12]}"
fi
