#!/bin/bash
set -euo pipefail
out=${1:?directory for test media}
mkdir -p "$out"
ffmpeg -loglevel error -f lavfi -i color=c=blue:s=160x120:r=24:d=2 -f lavfi -i sine=frequency=440:duration=2 -c:v libx264 -pix_fmt yuv420p -c:a aac -threads 1 -y "$out/kadr-sound.mp4"
ffmpeg -loglevel error -i "$out/kadr-sound.mp4" -an -c:v copy -y "$out/kadr-silent.mp4"
ffmpeg -loglevel error -i "$out/kadr-sound.mp4" -f lavfi -i sine=frequency=440:duration=1 -map 0:v -map 1:a -c:v copy -c:a aac -y "$out/kadr-short.mp4"
