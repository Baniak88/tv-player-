#!/usr/bin/env bash
set -euo pipefail
# Fire Stick TV 2.4.0 sources: episode arrows, saved seasons and episodes, remembered tracks.
base=694219ecca62322a003df8a4d1ab820cf6e4e351
git cat-file -e "$base^{commit}"
git diff --exit-code "$base" -- tv app/src/main
echo 'FIRESTICK_0_9_16_SOURCES_UNCHANGED'
