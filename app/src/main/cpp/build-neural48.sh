#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
bin="$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/linux-x86_64/bin"
for target in arm64-v8a:aarch64 armeabi-v7a:armv7a x86:i686 x86_64:x86_64; do
  abi=${target%%:*}
  arch=${target#*:}
  arch="$arch-linux-android"
  if [ "$abi" = armeabi-v7a ]; then arch="${arch}eabi"; fi
  mkdir -p "../jniLibs/$abi"
  "$bin/${arch}26-clang++" -O3 -std=c++17 -fvisibility=hidden -fstack-protector-strong -D_FORTIFY_SOURCE=2 \
    -fPIC -shared -static-libstdc++ -Wl,-z,max-page-size=16384,-z,relro,-z,now,-z,defs -s \
    -o "../jniLibs/$abi/libatlasnmt.so" neural48.cpp
done
