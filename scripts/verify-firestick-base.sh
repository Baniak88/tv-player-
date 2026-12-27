#!/usr/bin/env bash
set -euo pipefail
# Fire Stick TV 2.4.0 sources: episode arrows, saved seasons and episodes, remembered tracks.
base=773d9845f31c86a7e396d690d011bebaa7a29af7
git cat-file -e "$base^{commit}"
git diff --exit-code "$base" -- tv app/src/main
echo 'FIRESTICK_0_9_16_SOURCES_UNCHANGED'
