#!/usr/bin/env bash
set -euo pipefail
# Fire Stick TV 2.3.0 sources with the redesigned glass interface.
base=8982aa76baa8734429f568eb50cf4991795c0764
git cat-file -e "$base^{commit}"
git diff --exit-code "$base" -- tv app/src/main
echo 'FIRESTICK_0_9_16_SOURCES_UNCHANGED'
