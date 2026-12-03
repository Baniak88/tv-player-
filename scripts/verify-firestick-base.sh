#!/usr/bin/env bash
set -euo pipefail
# The Android module consumes the shared TV sources without changing files in place.
git diff --exit-code HEAD -- tv app/src/main
echo 'TV_SOURCES_UNCHANGED_BY_ANDROID_BUILD'
