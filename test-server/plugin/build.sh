#!/bin/sh
# compiles the plugin against the libraries Paper unpacked on its first boot
set -e
cd "$(dirname "$0")"
J="${JDK:-/c/Users/user/.jdks/temurin25/jdk-25.0.5.1+2}/bin"
mkdir -p build/classes
CP=$(cd .. && find server/libraries -name '*.jar' | sed 's|^|../|' | tr '\n' ';')
"$J/javac" -d build/classes -cp "$CP" PitufosTest.java
cp plugin.yml build/classes/
"$J/jar" cf ../server/plugins/pitufos-test.jar -C build/classes .
