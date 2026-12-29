#!/bin/sh
# compiles the plugin against the libraries Paper unpacked on its first boot
set -e
cd "$(dirname "$0")"
J="${JDK:-/c/Users/user/.jdks/temurin25/jdk-25.0.5.1+2}/bin"
# a running server holds the jar open: OUT=../server/plugins/update swaps it on the next start
OUT="${OUT:-../server/plugins}"
mkdir -p build/classes "$OUT"
CP=$(cd .. && { find server/libraries -name '*.jar'; ls server/plugins/Vulcan*.jar server/plugins/off/Vulcan*.jar 2>/dev/null; } | sed 's|^|../|' | tr '\n' ';')
"$J/javac" -d build/classes -cp "$CP" PitufosTest.java
cp plugin.yml build/classes/
"$J/jar" cf "$OUT/pitufos-test.jar" -C build/classes .
