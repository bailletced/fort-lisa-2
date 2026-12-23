#!/usr/bin/env bash
# SessionStart check: report missing toolchain pieces without blocking the session.
cd "$(dirname "$0")/.." || exit 0
msgs=()
if command -v java >/dev/null; then
  jv=$(java -version 2>&1 | head -1 | sed -E 's/.*"([0-9]+).*/\1/')
  msgs+=("JDK $jv (required version: see ADR 0014 once written)")
else
  msgs+=("java not found")
fi
[[ -x ./gradlew ]] || msgs+=("./gradlew missing (expected before J0 is done)")
command -v node >/dev/null && msgs+=("node $(node -v)") || msgs+=("node not found (needed for visualizer/)")
printf 'fort-lisa env: %s\n' "$(IFS='; '; echo "${msgs[*]}")"
exit 0
