#!/usr/bin/env bash
# Tests of scripts/prune-worktrees in a throwaway repository with a fake `docker` (scripts/tests/fake-docker-prune).
# Runs on the host: make test-scripts.
set -euo pipefail
source_root="$(cd "$(dirname "$0")/../.." && pwd)"
work="$(mktemp -d)"
repo="$work/repo"
mkdir -p "$work/bin" "$repo"
cp -R "$source_root/scripts" "$repo/"
cp "$source_root/scripts/tests/fake-docker-prune" "$work/bin/docker"
export PATH="$work/bin:$PATH" FAKE_LOG="$work/log" FORTLISA_LOCK_DIR="$work/locks"
unset COMPOSE_PROJECT_NAME DRY_RUN
cd "$repo"
git init -q

failures=0
# expect_removals <what> <removals, in order>
expect_removals() {
  if [[ "$(cat "$FAKE_LOG")" == "$2" ]]; then
    echo "ok    $1"
  else
    echo "FAIL  $1: removed"
    cat "$FAKE_LOG"
    failures=$((failures + 1))
  fi
}

: > "$FAKE_LOG"
DRY_RUN=1 scripts/prune-worktrees > /dev/null
expect_removals "a dry run removes nothing" ""

scripts/prune-worktrees > /dev/null
expect_removals "only what the deleted worktree left goes, its network before its volumes" "rm -f gone-container
network rm gone_default
volume rm gone_gradle-cache
volume rm gone_viz-node-modules"

if (( failures > 0 )); then exit 1; fi
