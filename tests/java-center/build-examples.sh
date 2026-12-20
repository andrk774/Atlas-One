#!/bin/sh
# JDK 21 or newer. Write a new directory without changing project files.
set -eu
out=${1:?Specify a new output directory}
mkdir -- "$out"
out=$(cd "$out" && pwd)
cd "$(dirname "$0")"
classes="$out/.classes"
mkdir "$classes"
javac --release 17 -encoding UTF-8 -d "$classes" Hello17.java Numbers17.java Dialog17.java
javac --release 21 -encoding UTF-8 -d "$classes" Atlas21.java Counter21.java
for main in Atlas21 Counter21 Dialog17; do
    jar --create --file "$out/$main.jar" --main-class "$main" -C "$classes" "$main.class"
done
cp "$classes/Hello17.class" "$classes/Numbers17.class" "$out/"
cp *.java README_RU.txt Orbit.jad ../../app/src/main/assets/java-center/Orbit.jar "$out/"
javac --release 8 -encoding UTF-8 -d "$classes" $(find stubs -name '*.java') Touch.java
python3 -B notes.py "$classes"
jar cfm "$out/Touch.jar" TOUCH.MF -C "$classes" Touch.class -C "$classes" Keys.class -C "$classes" do.wav -C "$classes" mi.wav -C "$classes" sol.wav
