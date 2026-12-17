#!/usr/bin/env bash
# Rebuild the host JNI decoder and compare generated Texture2D fixtures with UnityPy.
set -euo pipefail
cd "$(dirname "$0")/../.."
: "${JAVA_HOME:?Point JAVA_HOME at a JDK}"
: "${XZ_JAR:?Set XZ_JAR to an absolute path to xz-1.12.jar}"
work="$(mktemp -d)"
trap 'rm -rf -- "$work"' EXIT
cpp=app/src/main/cpp
src=app/src/main/java/ru/unity
g++ -std=c++17 -O2 -fno-strict-aliasing -shared -fPIC -I"$JAVA_HOME/include" -I"$JAVA_HOME/include/linux" \
    -I"$cpp/codec" "$cpp/unitypixels.cpp" "$cpp"/codec/{astc,etc,bcn}.cpp -o "$work/libunitypixels.so"
"$JAVA_HOME/bin/javac" -cp "$XZ_JAR" -d "$work" "$src"/{UnityFile,Catalog,Pixels}.java tests/unity/Check.java
python3 tests/unity/fixtures.py "$work/samples"
"$JAVA_HOME/bin/java" -Djava.library.path="$work" -cp "$work:$XZ_JAR" ru.unity.Check "$work/samples"
python3 tests/unity/verify_png.py "$work/samples"
