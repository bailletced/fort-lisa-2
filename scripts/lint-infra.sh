#!/usr/bin/env bash
# Linters of everything that is not Kotlin (ADR 0019). Runs in the dev container (infraLint task).
set -euo pipefail
cd "$(dirname "$0")/.."
mapfile -t shells < <(grep -rlE '^#!/usr/bin/env bash' scripts)
shellcheck -x "${shells[@]}"
find docker -name Dockerfile -print0 | xargs -0 hadolint
if [[ -d .github/workflows ]]; then actionlint .github/workflows/*.yml; fi
gitleaks dir --config .gitleaks.toml --no-banner --redact --log-level warn .
echo "infraLint: ok"
