#!/usr/bin/env bash
set -euo pipefail
FIXTURES=$(realpath "${1:?Pass a private directory containing CMG fixtures}")
cd "$(dirname "$0")/.."
mkdir -p build/editor-test
SRC=(app/src/main/java/com/cpfilmz/careercreator/{CareerEngine,CareerEditor,SlamAnimations,InstallNames,WindowsInstaller}.java tests/EditorSmoke.java)
if [[ -n "${ECJ_JAR:-}" ]]; then
  java -jar "$ECJ_JAR" -source 17 -target 17 -proc:none -d build/editor-test "${SRC[@]}"
else
  javac -d build/editor-test "${SRC[@]}"
fi
java -cp build/editor-test EditorSmoke "$FIXTURES"
