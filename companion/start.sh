#!/bin/sh
set -eu
cd "$(dirname "$0")"
if [ -x ./platform-tools/adb ]; then PATH="$PWD/platform-tools:$PATH"; export PATH; fi
exec python3 -B ./atlas_center.py "$@"
