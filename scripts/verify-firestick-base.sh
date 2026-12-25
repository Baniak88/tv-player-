#!/usr/bin/env bash
set -euo pipefail
# Fire Stick TV 2.2.3: the 0.9.26 interface with the loading, EPG, detail, navigation, VOD and seek fixes.
base=d9989d880204e5dab07a75554cbe465fe8deb158
git cat-file -e "$base^{commit}"
git diff --exit-code "$base" -- tv app/src/main
echo 'FIRESTICK_0_9_16_SOURCES_UNCHANGED'
