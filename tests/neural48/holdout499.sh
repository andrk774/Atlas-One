#!/usr/bin/env bash
# Reuse the exact Blind499 build and host runner with only the corpus changed.
set -euo pipefail
if [[ $# != 4 ]]; then
    echo "Usage: bash holdout499.sh SOURCE_TREE APK VERIFIED_OFFSETS WORK_DIRECTORY" >&2
    exit 2
fi
tests=$(cd "$(dirname "$0")" && pwd)
mkdir -p "$4"
inputs=$(mktemp -d "$4/holdout499.XXXXXXXX")
cp "$tests/Blind499.java" "$tests/run_blind499.sh" "$inputs/"
cp "$tests/holdout499.tsv" "$inputs/blind499.tsv"
exec bash "$inputs/run_blind499.sh" "$@"
