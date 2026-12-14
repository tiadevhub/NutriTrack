#!/bin/sh
# Linux / macOS version of RUN.bat
cd "$(dirname "$0")"
mkdir -p out lib
ls lib/*.jar >/dev/null 2>&1 || curl -L -o lib/h2.jar https://repo1.maven.org/maven2/com/h2database/h2/2.2.224/h2-2.2.224.jar
javac --release 17 --add-modules jdk.httpserver -d out $(find src -name "*.java") && \
java --add-modules jdk.httpserver -cp "out:lib/*" main.Main
