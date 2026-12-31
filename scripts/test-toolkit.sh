#!/usr/bin/env bash
set -euo pipefail
FIXTURES=$(realpath "${1:?Pass a private directory containing ROS and CMG fixtures}")
cd "$(dirname "$0")/.."
mkdir -p build/toolkit-test
SRC=(app/src/main/java/com/cpfilmz/careercreator/{CareerEngine,CareerEditor,SlamAnimations,InstallNames,WindowsInstaller,FaceSync,FacePack,AutoFaceSync,CareerBackup,FaceScanReport,ZipDirectoryProbe,PreviewFaceMatcher,FacePlayerLookup,FacePackIndex,IffFaceDecoder,FaceHistory,FacePackMemory,FaceNameEvidence,FaceLibrary}.java tests/ToolkitSmoke.java tests/FacePackSmoke.java tests/FaceReportSmoke.java tests/PreviewFaceSmoke.java tests/FacePlayerLookupSmoke.java tests/FacePackIndexSmoke.java tests/IffFaceSmoke.java tests/FaceHistorySmoke.java tests/FacePackMemorySmoke.java tests/FaceNameEvidenceSmoke.java tests/FaceLibrarySmoke.java)
if [[ -n "${ECJ_JAR:-}" ]]; then
  java -jar "$ECJ_JAR" -source 17 -target 17 -proc:none -d build/toolkit-test "${SRC[@]}"
else
  javac -d build/toolkit-test "${SRC[@]}"
fi
java -cp build/toolkit-test com.cpfilmz.careercreator.ToolkitSmoke "$FIXTURES"
java -cp build/toolkit-test com.cpfilmz.careercreator.FacePackSmoke "$FIXTURES"
java -cp build/toolkit-test com.cpfilmz.careercreator.FaceReportSmoke
java -cp build/toolkit-test com.cpfilmz.careercreator.PreviewFaceSmoke
java -cp build/toolkit-test com.cpfilmz.careercreator.FacePlayerLookupSmoke
java -cp build/toolkit-test com.cpfilmz.careercreator.FacePackIndexSmoke
java -cp build/toolkit-test com.cpfilmz.careercreator.IffFaceSmoke "$FIXTURES"

java -cp build/toolkit-test com.cpfilmz.careercreator.FaceHistorySmoke
java -cp build/toolkit-test com.cpfilmz.careercreator.FacePackMemorySmoke

java -cp build/toolkit-test com.cpfilmz.careercreator.FaceNameEvidenceSmoke "$FIXTURES"

java -cp build/toolkit-test com.cpfilmz.careercreator.FaceLibrarySmoke
