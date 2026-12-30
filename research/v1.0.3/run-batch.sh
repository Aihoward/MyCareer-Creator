#!/usr/bin/env bash
set -euo pipefail
root="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
if (( $# < 2 || $# > 3 )); then
  echo "Usage: $0 roster.ROS progressed.CMG [QOL roster INI ZIP]" >&2
  exit 2
fi
out="$(mktemp -d)"
trap 'rm -rf "$out"' EXIT
base="$root/app/src/main/java/com/cpfilmz/careercreator"
src=("$base/CareerEngine.java" "$base/InstallNames.java" "$base/SlamAnimations.java" "$base/WindowsInstaller.java" "$root/research/v1.0.3/BatchRegression.java")
if [[ -n "${ECJ_JAR:-}" ]]; then
  java -jar "$ECJ_JAR" -source 17 -target 17 -proc:none -d "$out" "${src[@]}"
else
  javac -d "$out" "${src[@]}"
fi
java -Xmx512m -cp "$out" BatchRegression "$@"
