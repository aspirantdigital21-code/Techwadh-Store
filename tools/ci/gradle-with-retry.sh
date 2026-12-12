#!/usr/bin/env bash
# Retry only explicit Maven Central rate limits, never compilation/lint/test failures.
set -euo pipefail
log="$(mktemp)"
trap 'rm -f "$log"' EXIT
for attempt in 1 2 3; do
  set +e
  gradle "$@" 2>&1 | tee "$log"
  codes=("${PIPESTATUS[@]}")
  set -e
  if (( codes[1] != 0 )); then exit "${codes[1]}"; fi
  status="${codes[0]}"
  if (( status == 0 )); then exit 0; fi
  if (( attempt == 3 )) || ! grep -Ei 'https://(repo\.maven\.apache\.org|repo1\.maven\.org)/.*(429|Too Many Requests)' "$log" >/dev/null || grep -E '(^|[[:space:]])e: .*\.kt:|Lint found [1-9][0-9]* errors|There were failing tests|[[:space:]]FAILED[[:space:]]*$' "$log" >/dev/null; then
    exit "$status"
  fi
  delay=$((60 * attempt))
  echo "Maven Central HTTP 429: backoff ${delay}s; retry $((attempt+1))/3."
  sleep "$delay"
done
