#!/usr/bin/env bash
set -euo pipefail
FIXTURES=$(realpath "${1:?Pass a private directory containing ROS and CMG fixtures}")
cd "$(dirname "$0")/.."
mkdir -p build/toolkit-test
SRC=(app/src/main/java/com/cpfilmz/careercreator/{CareerEngine,CareerEditor,SlamAnimations,InstallNames,WindowsInstaller,FaceSync,FacePack,AutoFaceSync,CareerBackup}.java tests/ToolkitSmoke.java tests/FacePackSmoke.java)
if [[ -n "${ECJ_JAR:-}" ]]; then
  java -jar "$ECJ_JAR" -source 17 -target 17 -proc:none -d build/toolkit-test "${SRC[@]}"
else
  javac -d build/toolkit-test "${SRC[@]}"
fi
java -cp build/toolkit-test com.cpfilmz.careercreator.ToolkitSmoke "$FIXTURES"
java -cp build/toolkit-test com.cpfilmz.careercreator.FacePackSmoke "$FIXTURES"
