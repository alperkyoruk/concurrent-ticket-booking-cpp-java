#!/usr/bin/env bash
# javac + jar → java/bilet.jar  (Maven/Gradle bilinçli olarak yok, SPEC §2)
# JAVA_HOME ayarlıysa onun javac/jar'ı kullanılır, değilse PATH'teki.
set -euo pipefail
cd "$(dirname "$0")"

BIN="${JAVA_HOME:+$JAVA_HOME/bin/}"

rm -rf out bilet.jar
mkdir -p out
find src -name '*.java' > out/kaynaklar.txt
"${BIN}javac" --release 25 -d out @out/kaynaklar.txt
"${BIN}jar" --create --file bilet.jar --main-class tr.edu.ytu.bilet.Main -C out tr
echo "bilet.jar hazir"
