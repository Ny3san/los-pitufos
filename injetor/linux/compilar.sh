#!/bin/sh
# Builds dist/pitufos-linux (x86_64) from dist/pitufos.dll. Needs g++, cargo, python3 and JAVA_HOME with a JDK.
set -e
cd "$(dirname "$0")/.."
python3 linux/payloads.py dist/pitufos.dll build/linux/payload
cargo rustc --release --lib --crate-type staticlib --manifest-path ../native/Cargo.toml --target-dir build/linux/rust
FLAGS="-std=c++17 -O2 -Wall -Wextra -s"
g++ $FLAGS -shared -fPIC -fvisibility=hidden -static-libstdc++ -static-libgcc -Wl,--exclude-libs,ALL -Wl,-z,defs \
    -DPAYLOADS='"build/linux/payload"' -I"$JAVA_HOME/include" -I"$JAVA_HOME/include/linux" \
    cpp/pitufos.cpp build/linux/rust/release/libpitufos_native.a -o build/linux/pitufos.so -lpthread -ldl -lm
g++ $FLAGS -static -DLIBRARY='"build/linux/pitufos.so"' cpp/linux.cpp -o dist/pitufos-linux
echo local > dist/pitufos-linux.version  # built here: it does not swap itself for the release (cpp/linux.cpp, update)
echo "Done: dist/pitufos-linux"
