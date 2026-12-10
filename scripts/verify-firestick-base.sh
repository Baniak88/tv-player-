#!/usr/bin/env bash
set -euo pipefail
# Fire Stick TV 2.2.3: the 0.9.26 interface with the loading, EPG, detail, navigation, VOD and seek fixes.
base=e39dcae07eb7a74185b3d31fcc1af42a3a5fd091
git cat-file -e "$base^{commit}"
git diff --exit-code "$base" -- tv app/src/main
echo 'FIRESTICK_0_9_16_SOURCES_UNCHANGED'
