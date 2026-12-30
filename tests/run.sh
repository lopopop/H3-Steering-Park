#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
dest=$(mktemp -d)
trap 'rm -rf "$dest"' EXIT
compiler=(javac)
if [[ -n ${ECJ_JAR:-} ]]; then compiler=(java -jar "$ECJ_JAR" -1.8 -proc:none); fi
"${compiler[@]}" -encoding UTF-8 -d "$dest" app/src/main/java/dev/h3/steering/{Panel,Gate,Timing,Guard,Menu}.java tests/{Test,MenuTest}.java
java -cp "$dest" dev.h3.steering.Test
