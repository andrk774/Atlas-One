#!/bin/bash
set -eu
cd "$(dirname "$0")"
bin="$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/linux-x86_64/bin"
function build_pixels(){
  mkdir -p "../jniLibs/$1"
  "$bin/$2" -O2 -std=c++17 -Icodec -fno-exceptions -fno-rtti -fno-strict-aliasing -fvisibility=hidden -fstack-protector-strong -D_FORTIFY_SOURCE=2 -fPIC -shared -static-libstdc++ -Wl,-z,max-page-size=16384,-z,relro,-z,now,-z,defs -o "../jniLibs/$1/libunitypixels.so" unitypixels.cpp codec/{astc,etc,bcn}.cpp -lm
  "$bin/llvm-strip" "../jniLibs/$1/libunitypixels.so"
}
build_pixels arm64-v8a aarch64-linux-android26-clang++
build_pixels armeabi-v7a armv7a-linux-androideabi26-clang++
build_pixels x86 i686-linux-android26-clang++
build_pixels x86_64 x86_64-linux-android26-clang++
