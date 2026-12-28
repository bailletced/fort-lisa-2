#!/usr/bin/env bash
# Sourced by scripts/dc, down-idle and prune-worktrees (host side, bash 3.2): machine-wide Gradle slots and container use
# markers, under one directory shared by every worktree of this user.
#
# A slot is a directory <kind>-<n> created with mkdir, which is atomic: no flock on macOS. Its `owner` file holds
# the PID of the scripts/dc that took it; a slot whose owner is dead (killed terminal, SIGKILL) is reclaimed.

# macOS gives each process tree its own TMPDIR at times (sandboxes); DARWIN_USER_TEMP_DIR is the same for every
# process of the user, which is what makes the slots shared.
fortlisa_lock_dir() {
  local base
  base="${FORTLISA_LOCK_DIR:-}"
  if [[ -z "$base" ]]; then
    base="$(getconf DARWIN_USER_TEMP_DIR 2>/dev/null || true)"
    base="${base:-${TMPDIR:-/tmp}}"
    base="${base%/}/fortlisa-gradle-locks"
  fi
  mkdir -p "$base/active" "$base/last-used"
  printf '%s\n' "$base"
}

# The compose project name: the worktree's folder name, as docker compose derives it.
fortlisa_project() {
  [[ -n "${COMPOSE_PROJECT_NAME:-}" ]] && { printf "%s\n" "$COMPOSE_PROJECT_NAME"; return; }
  basename "$(pwd)" | tr '[:upper:]' '[:lower:]' | tr -cd 'a-z0-9_-'
}

# fortlisa_in_use <project>: true while a scripts/dc command of that project runs; clears the markers of dead ones.
fortlisa_in_use() {
  local dir marker pid used=1
  dir="$(fortlisa_lock_dir)"
  for marker in "$dir/active/$1".*; do
    [[ -e "$marker" ]] || continue
    pid="${marker##*.}"
    if kill -0 "$pid" 2>/dev/null; then used=0; else rm -f "$marker"; fi
  done
  return "$used"
}

# fortlisa_acquire_slot <what> [<kind> <count>]: takes one of <count> slots of <kind> (default: the
# FORTLISA_GRADLE_SLOTS (2) Gradle slots), prints its directory; waits, polling every 2 s, while all are busy.
fortlisa_acquire_slot() {
  local what="$1" kind="${2:-gradle}" dir slots i slot waited=0
  dir="$(fortlisa_lock_dir)"
  slots="${3:-${FORTLISA_GRADLE_SLOTS:-2}}"
  while :; do
    i=1
    while (( i <= slots )); do
      slot="$dir/$kind-$i"
      if mkdir "$slot" 2>/dev/null; then
        printf '%s\n%s\n%s\n' "$$" "$(date +%s)" "$what" > "$slot/owner"
        if (( waited )); then echo "fort-lisa: got $kind slot $i" >&2; fi
        printf '%s\n' "$slot"
        return 0
      fi
      # A reclaimed slot is tried again at once.
      if ! fortlisa_reclaim_if_stale "$slot"; then i=$((i + 1)); fi
    done
    if (( ! waited )); then
      echo "fort-lisa: all $slots $kind slots of this machine are busy, waiting:" >&2
      for slot in "$dir/$kind"-*; do
        if [[ -f "$slot/owner" ]]; then
          echo "  - $(sed -n 3p "$slot/owner") (pid $(sed -n 1p "$slot/owner"))" >&2
        fi
      done
      waited=1
    fi
    sleep 2
  done
}

fortlisa_release_slot() {
  rm -rf "$1"
}

# A slot is stale when its owner process is gone, or when it has had no owner file for 30 s (its creator died
# between mkdir and the write). The check and the removal run under a short-lived mutex, so that two waiters
# never remove a slot a third one has just retaken. Succeeds only when it removed the slot.
fortlisa_reclaim_if_stale() {
  local slot="$1" mutex pid age reclaimed=1
  mutex="$(dirname "$slot")/.reclaim"
  mkdir "$mutex" 2>/dev/null || { fortlisa_clear_old_mutex "$mutex"; return 1; }
  if [[ -d "$slot" ]]; then
    if [[ -f "$slot/owner" ]]; then
      pid="$(sed -n 1p "$slot/owner")"
      if [[ -n "$pid" ]] && ! kill -0 "$pid" 2>/dev/null; then
        echo "fort-lisa: reclaiming $(basename "$slot") from dead pid $pid" >&2
        rm -rf "$slot"; reclaimed=0
      fi
    else
      age=$(( $(date +%s) - $(fortlisa_mtime "$slot") ))
      if (( age > 30 )); then rm -rf "$slot"; reclaimed=0; fi
    fi
  fi
  rmdir "$mutex"
  return "$reclaimed"
}

# A reclaim mutex left by a killed process is cleared after 60 s.
fortlisa_clear_old_mutex() {
  local mutex="$1" age
  [[ -d "$mutex" ]] || return 0
  age=$(( $(date +%s) - $(fortlisa_mtime "$mutex") ))
  if (( age > 60 )); then rmdir "$mutex" 2>/dev/null || true; fi
}

# Modification time in epoch seconds, BSD (macOS) or GNU stat.
fortlisa_mtime() {
  stat -f %m "$1" 2>/dev/null || stat -c %Y "$1" 2>/dev/null || date +%s
}
