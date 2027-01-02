#!/usr/bin/env bash
# Linux host, JDK 21+, g++ with C++17. Run from either version's source checkout.
# Usage: bash run_blind499.sh SOURCE_TREE APK VERIFIED_OFFSETS WORK_DIRECTORY [EXAMPLES.tsv] > results.tsv
set -euo pipefail
if [[ $# -lt 4 || $# -gt 5 ]]; then
    echo "Usage: bash run_blind499.sh SOURCE_TREE APK VERIFIED_OFFSETS WORK_DIRECTORY [EXAMPLES.tsv]" >&2
    exit 2
fi
tests=$(cd "$(dirname "$0")" && pwd)
source_dir=$1/app/src/main
work=$4
mkdir -p "$work"
export TMPDIR="$work"
java_home=${JAVA_HOME:-$(dirname "$(dirname "$(readlink -f "$(command -v javac)")")")}
build=$(mktemp -d "$work/blind499.XXXXXXXX")
extra_sources=()
for name in Reading499 Instructions410 Everyday410 Cross410 TimeMode410 Context410 Details411 Retry411 Situations411 Periods411 Transit411 Precision411 Direction411 Grammar411 Context412 Weekly412 Usage412 Aspect412 Choices412 Place412 Location413 Slavic413 French413 Retry413 Gerund413 Roles413 English413 Service413 Euro413 Views414 Retail414 Consistency414 German414 Temporal414 Places414 Weather414 Plans415 Arrivals415 PostTime415 Appointments415 Venues415 Everyday416 Household416 Admission416 Service416 German416 Transit416 Journey416 Requests416 Paths416 Idiom416 Details417 Everyday417 Errands417 Requests417 Alarm417 Plans417 Transit417 Idioms417 Context418 Usage418 Nuance418 Idiom418 Russian418 VisitWindow DomesticSense EverydayUsage EuropeanSense EverydayContext WeeklyOpening Measure499 Sense499 Refine499; do
    file="$source_dir/java/ru/fraza/translate/$name.java"
    if [[ -f "$file" ]]; then
        extra_sources+=("$file")
    fi
done
"$java_home/bin/javac" -J-Djava.io.tmpdir="$build" --release 11 -encoding UTF-8 \
    -sourcepath "$source_dir/java" -d "$build" "$tests/Blind499.java" "${extra_sources[@]}"
g++ -pipe -O3 -std=c++17 -pthread -march=native -fPIC -shared \
    -I"$java_home/include" -I"$java_home/include/linux" \
    "$source_dir/cpp/neural48.cpp" -o "$build/libatlasnmt.so"
"$java_home/bin/java" --enable-native-access=ALL-UNNAMED -Xmx400m \
    -Djava.io.tmpdir="$build" -Djava.library.path="$build" -cp "$build" \
    ru.fraza.translate.Blind499 "$2" "$3" "${5:-$tests/blind499.tsv}"
