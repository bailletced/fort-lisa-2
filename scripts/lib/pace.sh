#!/usr/bin/env bash
# Sourced by scripts/dc, qodana, preflight and refresh-verification (host side, bash 3.2): holds coding agents to
# the verification pace (CLAUDE.md §Verification pace). It applies only under Claude Code (CLAUDECODE=1), and
# FORTLISA_PACE=off lifts it for one command. The stage of a branch lives in its git config (`make stage-pr`), so it
# goes away with the branch.

fortlisa_pace_on() {
  [[ "${CLAUDECODE:-}" == 1 && "${FORTLISA_PACE:-}" != off ]]
}

fortlisa_stage() {
  local branch
  branch="$(git branch --show-current)"
  if [[ -n "$branch" ]] && git config --get "branch.$branch.fortlisaStage"; then return; fi
  echo prototype
}

# fortlisa_require_pr_stage <what>: fails, saying what to do instead, when an agent runs a PR check on a prototype.
fortlisa_require_pr_stage() {
  fortlisa_pace_on || return 0
  [[ "$(fortlisa_stage)" != pr ]] || return 0
  cat >&2 <<MSG
fort-lisa: $1 refused, it is kept for the PR stage (CLAUDE.md §Verification pace).
  While prototyping, run the tests and qa of the touched modules.
  Work going to a PR, or full review asked by the user: make stage-pr
  This command only, for a reason you can state: prefix it with FORTLISA_PACE=off
MSG
  return 1
}

# The id of the working tree's content, new files included and ignored ones left out: committing does not change it.
# It works on a copy of the index, kept in the worktree's git directory; the caller holds the worktree's build slot.
fortlisa_tree_id() {
  local index copy
  index="$(git rev-parse --git-path index)"
  copy="$(git rev-parse --git-path fortlisa-index)"
  # -p: git compares the date of the index with those of the files to spot an edit made within the same second.
  cp -p "$index" "$copy"
  GIT_INDEX_FILE="$copy" git add -A . && GIT_INDEX_FILE="$copy" git write-tree
}

# fortlisa_whole_suites <gradle arguments…>: prints the requested tasks, one per line, when all are whole
# verification tasks. Fails on anything else (--tests, -P…, --rerun, another task): such a run is never skipped.
fortlisa_whole_suites() {
  local arg tasks=""
  for arg in "$@"; do
    case "$arg" in
      --continue | --build-cache | --no-build-cache | --stacktrace | --info | --quiet | -q | --console=*) ;;
      -*) return 1 ;;
      *)
        case "${arg##*:}" in
          check | test | qa | docCheck | verifyGoldens | integrationTest | pitest) tasks="$tasks$arg"$'\n' ;;
          *) return 1 ;;
        esac
        ;;
    esac
  done
  [[ -n "$tasks" ]] && printf '%s' "$tasks"
}

# fortlisa_already_green <tree> <tasks>: true when each task passed on that very content, by itself or within `check`.
fortlisa_already_green() {
  local file task
  file="$(git rev-parse --git-path fortlisa-green)"
  [[ -f "$file" ]] || return 1
  while IFS= read -r task; do
    grep -qxF "$1 $task" "$file" && continue
    case "${task##*:}" in
      integrationTest | pitest) return 1 ;;
      *) grep -qxF "$1 check" "$file" || return 1 ;;
    esac
  done <<<"$2"
}

# fortlisa_record_green <tree> <tasks>: remembers a green run, unless the files changed while it ran.
fortlisa_record_green() {
  local task
  [[ "$(fortlisa_tree_id)" == "$1" ]] || return 0
  while IFS= read -r task; do
    printf '%s %s\n' "$1" "$task"
  done <<<"$2" >> "$(git rev-parse --git-path fortlisa-green)"
}
