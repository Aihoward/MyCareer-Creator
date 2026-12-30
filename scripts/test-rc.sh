#!/usr/bin/env bash
set -euo pipefail
if [ $# -ne 2 ]; then echo "Usage: test-rc.sh DIRECTORY_WITH_PERSONAL_FIXTURES DIRECTORY_WITH_CONFIRMED_FLAGG_DIAGNOSTIC"; exit 1; fi
FIXTURES=$(realpath "$1")
DIAG=$(realpath "$2")
cd "$(dirname "$0")/.."
mkdir -p build/rc-test
SRC=(app/src/main/java/com/cpfilmz/careercreator/CareerEngine.java app/src/main/java/com/cpfilmz/careercreator/SlamAnimations.java app/src/main/java/com/cpfilmz/careercreator/WindowsInstaller.java app/src/main/java/com/cpfilmz/careercreator/InstallNames.java tests/ReleaseCandidateSmoke.java)
if [[ -n "${ECJ_JAR:-}" ]]; then
  java -jar "$ECJ_JAR" -source 17 -target 17 -proc:none -d build/rc-test "${SRC[@]}"
else
  javac -d build/rc-test "${SRC[@]}"
fi
java -cp build/rc-test ReleaseCandidateSmoke "$FIXTURES" "$DIAG"
