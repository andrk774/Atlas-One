#!/usr/bin/env bash
# Usage: quality494.sh <compiled app classes> <model directory> <new output> [prior runs]
# Linux, JDK 21+, g++ and Python 3. No cloud APIs, network, or Android device.
set -euo pipefail
if [ "$#" -lt 3 ] || [ "$#" -gt 4 ]; then
    echo "Usage: $0 <classes> <models> <new output> [previous results]" >&2
    exit 2
fi
classes=$(realpath "$1")
models=$(realpath "$2")
for file in nmt en-ru ru-en; do test -s "$models/$file.atlas48"; done
test -s "$classes/ru/fraza/translate/Neural48.class"
mkdir "$3"
out=$(realpath "$3")
previous=""
if [ "$#" -eq 4 ]; then previous=$(realpath "$4"); fi
cd "$(dirname "$0")"/../..
JAVA_HOME=${JAVA_HOME:-$(dirname "$(dirname "$(readlink -f "$(command -v javac)")")")}
g++ -O3 -std=c++17 -pthread -march=native -fPIC -shared \
    -I"$JAVA_HOME/include" -I"$JAVA_HOME/include/linux" app/src/main/cpp/neural48.cpp -o "$out/libatlasnmt.so"
javac --release 11 -proc:none -cp "$classes" -d "$out" tests/neural48/Quality491.java
sets=(technical selection validation diagnostic blind unseen sealed reserved)
if [[ "${ATLAS_QUALITY_496:-0}" == 1 ]]; then
    sets+=(fresh last rare)
fi
for name in "${sets[@]}"; do
    case "$name" in
        fresh|last|rare) ref="docs/0.49.6/$name.tsv" ;;
        unseen|sealed|reserved) ref="docs/0.49.5/$name.tsv" ;;
        diagnostic|blind) ref="docs/0.49.4/$name.tsv" ;;
        *) ref="docs/0.49.3/$name.tsv" ;;
    esac
    java --enable-native-access=ALL-UNNAMED -Xmx680m -Djava.library.path="$out" -cp "$out:$classes" \
        ru.fraza.translate.Quality491 "$models" "$ref" >"$out/$name.tsv"
    if [ -n "$previous" ]; then
        python3 -B tests/neural48/compare493.py "$ref" "$previous/$name.tsv" \
            "$out/$name.tsv" "$out/result-$name.tsv" | tee "$out/$name.log"
    fi
done
