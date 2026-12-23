#!/usr/bin/env bash
# Prints qa-metrics.json: line coverage (Kover), mutation score per module (PIT), bench time (benchCheck).
set -euo pipefail
cd "$(dirname "$0")/.."
coverage=null
if [[ -f build/reports/kover/report.xml ]]; then
  # The last LINE counter is the report total: Kover lists the per-class counters first.
  line=$(grep -o '<counter type="LINE"[^>]*>' build/reports/kover/report.xml | tail -1)
  missed=$(sed -E 's/.*missed="([0-9]+)".*/\1/' <<<"$line")
  covered=$(sed -E 's/.*covered="([0-9]+)".*/\1/' <<<"$line")
  coverage=$(awk -v m="$missed" -v c="$covered" 'BEGIN { if (m + c == 0) print "null"; else printf "%.1f", 100 * c / (m + c) }')
fi
mutation="{"
sep=""
for report in battle/*/build/reports/pitest/mutations.xml; do
  [[ -f "$report" ]] || continue
  module=$(cut -d/ -f2 <<<"$report")
  total=$(grep -c "<mutation " "$report" || true)
  killed=$(grep -cE "status='(KILLED|TIMED_OUT)'" "$report" || true)
  score=$(awk -v k="$killed" -v t="$total" 'BEGIN { if (t == 0) print "null"; else printf "%.1f", 100 * k / t }')
  mutation+="$sep\"$module\":$score"
  sep=","
done
mutation+="}"
bench=null
if [[ -f apps/cli/build/bench/stress-100v100.txt ]]; then
  bench=$(grep -o 'ms_per_tick_median=[0-9.]*' apps/cli/build/bench/stress-100v100.txt | cut -d= -f2)
  bench=${bench:-null}
fi
printf '{"lineCoverage":%s,"mutationScore":%s,"benchMsPerTick":%s}\n' "$coverage" "$mutation" "$bench"
