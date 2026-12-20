#!/bin/sh
set -eu
cd "$(dirname "$0")"
out=$(mktemp -d)
trap 'rm -r -- "$out"' EXIT
javac --release 8 -encoding UTF-8 -d "$out" $(find stubs -name '*.java') Orbit.java
jar cfm ../../app/src/main/assets/java-center/Orbit.jar MANIFEST.MF -C "$out" Board.class -C "$out" Orbit.class
bytes=$(wc -c < ../../app/src/main/assets/java-center/Orbit.jar | tr -d ' ')
sed "s/^MIDlet-Jar-Size:.*/MIDlet-Jar-Size: $bytes/" Orbit.jad > "$out/Orbit.jad"
cp "$out/Orbit.jad" Orbit.jad
