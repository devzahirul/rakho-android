#!/usr/bin/env bash
# Runs ./gradlew with the given arguments. If it fails because a repository refused a download
# (for example HTTP 429 from Maven Central), waits and retries; any other failure, such as a
# failing test or a compile error, is returned immediately.
# Usage: tools/ci/gradle_retry.sh <gradle arguments>
set -uo pipefail
log=$(mktemp)
for attempt in 1 2 3 4; do
  ./gradlew "$@" 2>&1 | tee "$log"
  status=${PIPESTATUS[0]}
  [ "$status" -eq 0 ] && exit 0
  if ! grep -qE "status code 429|Too Many Requests|Could not download|Could not GET|Read timed out|Connection reset" "$log"; then
    exit "$status"
  fi
  [ "$attempt" -eq 4 ] && break
  echo "::warning::repository error (attempt $attempt); retrying in $((attempt * 90)) s"
  sleep $((attempt * 90))
done
exit "$status"
