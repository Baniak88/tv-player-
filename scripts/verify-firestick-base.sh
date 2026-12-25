#!/usr/bin/env bash
set -euo pipefail
# Fire Stick TV 2.3.1 sources: optimised build and recovery from unrecognised answers.
base=84bc3e36fa3b784fdf9ddb5c3eed8a3a50f3222e
git cat-file -e "$base^{commit}"
git diff --exit-code "$base" -- tv app/src/main
echo 'FIRESTICK_0_9_16_SOURCES_UNCHANGED'
