#!/usr/bin/env bash
set -euo pipefail
root="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
if (( $# < 3 )); then
  echo "Usage: $0 generated.CMG pregame-saved-as.CMG postgame-autosaved.CMG [additional progressed.CMG...]" >&2
  exit 2
fi
out="$(mktemp -d)"
trap 'rm -rf "$out"' EXIT
src=("$root/app/src/main/java/com/cpfilmz/careercreator/CareerEngine.java" "$root/research/v1.0.3/IdentityLab.java")
if [[ -n "${ECJ_JAR:-}" ]]; then
  java -jar "$ECJ_JAR" -source 17 -target 17 -proc:none -d "$out" "${src[@]}"
else
  javac -d "$out" "${src[@]}"
fi
java -Xmx512m -cp "$out" IdentityLab "$@"
