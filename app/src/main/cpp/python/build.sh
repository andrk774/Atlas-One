#!/usr/bin/env bash
set -eu
cd "$(dirname "$0")"
args=(-std=gnu11 -Os -DNDEBUG -fvisibility=hidden -fstack-protector-strong -fPIC -shared -Icore/include -Icore/src -Iinclude core/src/lib.c grammar/parser.c grammar/scanner.c bridge.c)
if [[ "$1" == host ]];then
  cc -I"$JAVA_HOME/include" -I"$JAVA_HOME/include/linux" "${args[@]}" -o "$2/libatlaspython.so"
  exit
fi
bin="$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/linux-x86_64/bin"
build_atlas_parser(){
  out="../../jniLibs/$1/libatlaspython.so"
  mkdir -p "$(dirname "$out")"
  "$bin/$2" "${args[@]}" -Wl,-z,defs,-z,max-page-size=16384,-z,now,-z,relro -o "$out"
  "$bin/llvm-strip" "$out"
}
build_atlas_parser arm64-v8a aarch64-linux-android26-clang
build_atlas_parser armeabi-v7a armv7a-linux-androideabi26-clang
build_atlas_parser x86 i686-linux-android26-clang
build_atlas_parser x86_64 x86_64-linux-android26-clang
