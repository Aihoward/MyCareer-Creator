#!/usr/bin/env bash
set -euo pipefail
if [ $# -ne 1 ]; then echo "Usage: $0 DIRECTORY_WITH_PRIVATE_FIXTURES" >&2; exit 2; fi
root="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
out="$(mktemp -d)"
trap 'rm -rf "$out"' EXIT
base="$root/app/src/main/java/com/cpfilmz/careercreator"
src=("$base/CareerEngine.java" "$base/InstallNames.java" "$base/SlamAnimations.java" "$base/WindowsInstaller.java" "$base/CareerBatch.java" "$root/tests/ConvenienceSmoke.java" "$root/tests/BatchSlamSmoke.java")
if [[ -n "${ECJ_JAR:-}" ]]; then
  java -jar "$ECJ_JAR" -source 17 -target 17 -proc:none -d "$out" "${src[@]}"
else
  javac -d "$out" "${src[@]}"
fi
java -Xmx512m -cp "$out" ConvenienceSmoke "$@"

java -Xmx512m -cp "$out" BatchSlamSmoke "$@"
