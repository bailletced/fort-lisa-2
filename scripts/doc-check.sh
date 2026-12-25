#!/usr/bin/env bash
# Feature pages must have a "Points d'entrée" section, and every backticked capitalised identifier
# in it (a bare class/object/interface name, no member) must be declared in the Kotlin sources.
set -euo pipefail
export LC_ALL=C.UTF-8 2>/dev/null || true
root="$(cd "$(dirname "$0")/.." && pwd)"
status=0
bt=$'\x60'   # a backtick: a literal one inside single quotes trips shellcheck SC2016
# Every declared name, read once: one search of the sources per name took minutes.
declared=$(grep -rhoE "(class|interface|object|typealias) +[A-Za-z0-9_]+" "$root"/battle "$root"/apps \
  --include='*.kt' --exclude-dir=build | awk '{print $NF}' | sort -u)
shopt -s nullglob
for page in "$root"/docs/*/features/*.md; do
  base="$(basename "$page")"
  [[ "$base" == _template.md || "$base" == README.md ]] && continue
  rel="${page#"$root"/}"
  # 'd.{1,3}entr' tolerates both ' and ’ whatever the locale.
  if ! grep -qE "^## Points d.{1,3}entr" "$page"; then
    echo "DOC_CHECK $rel: missing '## Points d'entrée' section"; status=1; continue
  fi
  names=$(awk '/^## Points d.{1,3}entr/{f=1;next} /^## /{f=0} f' "$page" | grep -oE "${bt}[A-Z][A-Za-z0-9_]*${bt}" | tr -d "$bt" | sort -u || true)
  for name in $names; do
    if ! grep -qxF "$name" <<<"$declared"; then
      echo "DOC_CHECK $rel: \`$name\` not declared in battle/ or apps/"; status=1
    fi
  done
done
exit $status
