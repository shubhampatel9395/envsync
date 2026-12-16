#!/usr/bin/env bash
set -euo pipefail

# Resolve the pinned distribution before the single build invocation.
wrapper=./mvnw
if [[ ${RUNNER_OS:-} == Windows ]]; then
  wrapper=./mvnw.cmd
fi

export MVNW_VERBOSE=true
log=$(mktemp)
trap 'rm -f "$log"' EXIT
mirror=https://maven-central.storage-download.googleapis.com/maven2
for delay in 10 30 0; do
  if "$wrapper" --version 2>&1 | tee "$log"; then
    # The wrapper keys its cache by URL. Reuse that URL for the build.
    if [[ ${MVNW_REPOURL:-} == "$mirror" ]]; then
      {
        echo "MVNW_REPOURL=$mirror"
        echo 'MAVEN_ARGS=--settings .github/maven-central-mirror.xml'
      } >> "$GITHUB_ENV"
    fi
    exit 0
  else
    status=$?
  fi
  if (( delay == 0 )) || grep -Fq 'Failed to validate Maven distribution SHA-256' "$log"; then
    exit "$status"
  fi
  if [[ -z ${MVNW_REPOURL:-} ]] && grep -Eiq '(^|[^0-9])429([^0-9]|$).*Too Many Requests' "$log"; then
    echo "::warning::Maven Central rate limited this runner. Switching to Google's Central mirror."
    export MVNW_REPOURL="$mirror"
  fi
  echo "::warning::Maven initialization failed. Retrying in ${delay}s."
  sleep "$delay"
done
