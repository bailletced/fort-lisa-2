#!/usr/bin/env bash
# SessionStart check: report missing toolchain pieces without blocking the session.
# Everything runs in the dev container (ADR 0018): the host only needs Docker.
cd "$(dirname "$0")/.." || exit 0
# compose.yaml requires them (no default UID).
HOST_UID="$(id -u)"; HOST_GID="$(id -g)"
export HOST_UID HOST_GID
msgs=()
if ! command -v docker >/dev/null; then
  msgs+=("docker not found (required: ADR 0018)")
elif ! docker info >/dev/null 2>&1; then
  msgs+=("docker daemon not running (start Docker Desktop)")
else
  msgs+=("docker $(docker version --format '{{.Server.Version}}' 2>/dev/null)")
  if docker compose ps --status running --services 2>/dev/null | grep -qx dev; then
    msgs+=("dev container running")
  else
    msgs+=("dev container stopped (scripts/dc starts it)")
  fi
fi
[[ -x ./gradlew ]] || msgs+=("./gradlew missing (expected before J0 is done)")
printf 'fort-lisa env: %s\n' "$(IFS='; '; echo "${msgs[*]}")"
exit 0
