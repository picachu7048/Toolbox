#!/bin/sh
set -eu
cd "$(dirname "$0")/.."
out=$(mktemp -d)
trap 'rm -rf "$out"' EXIT
java -m jdk.compiler/com.sun.tools.javac.Main -source 11 -target 11 -Xlint:-options -d "$out" \
  app/src/main/java/com/example/asciibinaryapp/SocEngine.java qa/SocRegression.java
java -cp "$out" SocRegression "${1:-app/src/test/resources/dummy_firewall_breach.txt}"
