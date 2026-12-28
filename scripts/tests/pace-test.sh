#!/usr/bin/env bash
# Tests of the verification pace (scripts/lib/pace.sh) through the host scripts and the Makefile, in a throwaway
# repository with a fake `docker` (scripts/tests/fake-docker). Runs on the host: make test-scripts.
set -euo pipefail
source_root="$(cd "$(dirname "$0")/../.." && pwd)"
work="$(mktemp -d)"
repo="$work/repo"
mkdir -p "$work/bin" "$repo"
cp -R "$source_root/scripts" "$source_root/Makefile" "$repo/"
cp "$source_root/scripts/tests/fake-docker" "$work/bin/docker"
export PATH="$work/bin:$PATH" FAKE_LOG="$work/log" FORTLISA_LOCK_DIR="$work/locks" CLAUDECODE=1
unset FORTLISA_PACE FORTLISA_CONTAINER FORTLISA_GRADLE_SLOT_HELD COMPOSE_PROJECT_NAME FORTLISA_GRADLE_SLOTS
cd "$repo"
git init -q -b feat/sample
git config user.name test
git config user.email test@example.invalid
git config commit.gpgsign false
git add -A
git commit -qm initial

failures=0
fail() {
  echo "FAIL  $1"
  failures=$((failures + 1))
}
# expect <what> <status> <commands run in the container> <command…>
expect() {
  local what="$1" want="$2/$3" status=0 count
  shift 3
  : > "$FAKE_LOG"
  "$@" > "$work/out" 2>&1 || status=$?
  count="$(grep -c '^start' "$FAKE_LOG" || true)"
  if [[ "$status/$count" == "$want" ]]; then
    echo "ok    $what"
  else
    fail "$what: status/runs $status/$count, want $want"
    cat "$work/out"
  fi
}

expect "pitest is refused on a prototype" 1 0 scripts/dc ./gradlew :battle:domain:pitest
expect "pitest is refused inside a shell" 1 0 scripts/dc bash -c './gradlew pitest && echo done'
expect "pitest is refused behind env" 1 0 scripts/dc env A=1 ./gradlew pitest
expect "reading a pitest report is not refused" 0 1 scripts/dc cat build/reports/pitest/mutations.xml
expect "Qodana is refused on a prototype" 1 0 scripts/qodana
expect "preflight is refused on a prototype" 1 0 scripts/preflight
expect "refresh-verification is refused on a prototype" 1 0 scripts/refresh-verification
expect "the refusal can be lifted for one command" 0 1 env FORTLISA_PACE=off scripts/dc ./gradlew pitest
expect "a person is never refused" 0 1 env -u CLAUDECODE scripts/dc ./gradlew pitest
make -s stage-pr > /dev/null
expect "pitest runs at the PR stage" 0 1 scripts/dc ./gradlew :battle:domain:pitest
git checkout -q -b feat/other
expect "the stage belongs to the branch" 1 0 scripts/dc ./gradlew :battle:domain:pitest
git checkout -q --detach
expect "a detached HEAD is a prototype" 1 0 scripts/dc ./gradlew :battle:domain:pitest
expect "a detached HEAD has no stage to set" 2 0 make -s stage-pr
git checkout -q feat/sample
make -s stage-prototype > /dev/null
expect "a branch goes back to the prototype stage" 1 0 scripts/dc ./gradlew :battle:domain:pitest

# Same files from here on: each run is judged against the green runs before it.
expect "a failed check keeps its status" 7 1 env FAKE_STATUS=7 scripts/dc ./gradlew check
expect "a failed check runs again" 0 1 scripts/dc ./gradlew check
expect "a green check is skipped on the same files" 0 0 scripts/dc ./gradlew check --continue
expect "check covers the tests of a module" 0 0 scripts/dc ./gradlew :battle:domain:test qa
expect "check does not cover the server tests" 0 1 scripts/dc ./gradlew check :apps:server:integrationTest
expect "green server tests are skipped" 0 0 scripts/dc ./gradlew :apps:server:integrationTest
expect "filtered tests always run" 0 1 scripts/dc ./gradlew :battle:domain:test --tests '*Match*'
expect "another task always runs" 0 1 scripts/dc ./gradlew check regenerateGoldens
expect "a run with a property always runs" 0 1 scripts/dc ./gradlew check -Pany=1
expect "a skip can be lifted" 0 1 env FORTLISA_PACE=off scripts/dc ./gradlew check
expect "a person is never skipped" 0 1 env -u CLAUDECODE scripts/dc ./gradlew check

# New files: nothing is green yet.
echo new > new.txt
expect "qa runs on new files" 0 1 scripts/dc ./gradlew qa
expect "green qa is skipped" 0 0 scripts/dc ./gradlew qa
expect "check in a subdirectory runs" 0 1 bash -c "cd scripts && ./dc ../gradlew check"
expect "neither qa nor a check in a subdirectory stands for check" 0 1 scripts/dc ./gradlew check
git add -A
git commit -qm "add a file"
expect "committing the same files keeps check green" 0 0 scripts/dc ./gradlew check

echo more >> new.txt
cp new.txt "$work/before"
expect "check runs while a file changes" 0 1 env FAKE_TOUCH=new.txt scripts/dc ./gradlew check
cp "$work/before" new.txt
expect "that run does not count as green" 0 1 scripts/dc ./gradlew check
touch .git/fortlisa-index.lock
expect "check runs when git cannot tell the files" 0 1 scripts/dc ./gradlew check
if ! git diff --cached --quiet; then fail "the real index is left alone"; fi

: > "$FAKE_LOG"
FAKE_SLEEP=1 scripts/dc ./gradlew assemble > /dev/null 2>&1 &
FAKE_SLEEP=1 env -u CLAUDECODE scripts/dc bash -c './gradlew classes' > /dev/null 2>&1 &
wait
if [[ "$(cut -d' ' -f1 "$FAKE_LOG" | paste -s -d' ' -)" == "start end start end" ]]; then
  echo "ok    two builds of one worktree run one after the other"
else
  fail "two builds of one worktree overlapped"
fi

if (( failures > 0 )); then
  echo "$failures failed" >&2
  exit 1
fi
