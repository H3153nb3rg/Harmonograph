#!/bin/sh
# Baut den gemeinsamen Rechenkern, führt den Abgleichtest aus und legt
# harmonograph-core.jar in den code-Ordner des Processing-Sketches.
# Voraussetzung: JDK 8 oder neuer (javac, jar). Aufruf: sh core/build.sh
set -e
cd "$(dirname "$0")"
OUT=build
rm -rf "$OUT" && mkdir -p "$OUT/classes" "$OUT/test"
javac -encoding UTF-8 --release 8 -nowarn -d "$OUT/classes" $(find src/main/java -name '*.java')
javac -encoding UTF-8 --release 8 -nowarn -cp "$OUT/classes" -d "$OUT/test" $(find src/test/java -name '*.java')
java -cp "$OUT/classes:$OUT/test" harmonograph.core.GoldenTest src/test/resources/golden.txt
java -cp "$OUT/classes:$OUT/test" harmonograph.core.ModesTest
mkdir -p ../Harmonograph/code
jar cf ../Harmonograph/code/harmonograph-core.jar -C "$OUT/classes" .
echo "OK: Harmonograph/code/harmonograph-core.jar"
