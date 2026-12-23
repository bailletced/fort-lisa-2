#!/usr/bin/env bash
# PreToolUse hook (Bash): refuse any command that would credit Claude as a commit co-author.
set -euo pipefail
cmd=$(jq -r '.tool_input.command // ""')
if grep -qiE 'co-authored-by:.*(claude|anthropic)' <<<"$cmd"; then
  jq -n '{hookSpecificOutput: {hookEventName: "PreToolUse", permissionDecision: "deny",
    permissionDecisionReason: "fort-lisa: never add Claude as co-author (no Co-Authored-By trailer naming Claude or Anthropic). Remove the trailer and retry."}}'
fi
exit 0
