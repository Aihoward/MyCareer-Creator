#!/usr/bin/env bash
set -euo pipefail
if [ $# -ne 2 ]; then echo "Usage: test-engine.sh PATH_TO_PERSONAL_FIXTURES PATH_TO_CONFIRMED_EDWARDS_CMG"; exit 1; fi
FIXTURES=$(realpath "$1")
EDWARDS=$(realpath "$2")
cd "$(dirname "$0")/.."
mkdir -p build/test
if [ -n "${ECJ_JAR:-}" ]; then
  java -jar "$ECJ_JAR" -source 17 -target 17 -proc:none -d build/test app/src/main/java/com/cpfilmz/careercreator/CareerEngine.java tests/EngineSmoke.java
else
  javac -d build/test app/src/main/java/com/cpfilmz/careercreator/CareerEngine.java tests/EngineSmoke.java
fi
java -cp build/test EngineSmoke "$FIXTURES" "$EDWARDS"
