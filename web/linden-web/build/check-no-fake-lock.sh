#!/usr/bin/env bash
# No fake lock in production builds (web app item 5, point 5).
#
# Searches the production build for the fake lock's marker – and, as a control, the local test build, where it must
# be found. Without the control, a renamed marker would leave this check green forever.
# Usage: bash build/check-no-fake-lock.sh <production build folder> <fake-lock build folder>
set -euo pipefail

marker='FAKE-LOCK-DO-NOT-SHIP' # the same text as FAKE_LOCK_MARKER in linden-crypto/src/fake-lock.ts
production="${1:?the production build folder, e.g. dist}"
control="${2:?the fake-lock build folder, e.g. dist-fake-lock}"

# A missing or empty folder is an error, never a pass: "nothing found" must mean "searched and clean".
for folder in "$production" "$control"; do
  if [ ! -d "$folder" ] || [ -z "$(ls -A "$folder")" ]; then
    echo "::error::$folder is missing or empty – build it first (npm run build, npm run build:fake-lock)."
    exit 1
  fi
done

# grep -r -l -F: search every file, list only file names, plain text (no pattern).
# Exit status 0 = found, 1 = not found, anything else = grep itself failed.
search() {
  set +e
  grep -rlF -- "$marker" "$1"
  local status=$?
  set -e
  return "$status"
}

if search "$control" >/dev/null; then
  :
elif [ $? -eq 1 ]; then
  echo "::error::Control failed: the fake-lock build ($control) does not contain $marker." \
    "The marker was renamed or removed – this check could no longer find the fake lock."
  exit 1
else
  echo "::error::Could not search $control."
  exit 1
fi

if found="$(search "$production")"; then
  echo "::error::The production build ($production) contains the fake lock – it must never ship:"
  echo "$found"
  exit 1
elif [ $? -ne 1 ]; then
  echo "::error::Could not search $production."
  exit 1
fi

echo "OK – $production has no fake lock; the control found it in $control."
