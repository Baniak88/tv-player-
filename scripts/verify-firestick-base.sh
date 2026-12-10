#!/usr/bin/env bash
set -euo pipefail
# Fire Stick TV 2.2.3: the 0.9.26 interface with the loading, EPG, detail, navigation, VOD and seek fixes.
base=e26145c4bb86125f6edaf17bb53b57a75c6a066a
git cat-file -e "$base^{commit}"
git diff --exit-code "$base" -- tv app/src/main
echo 'FIRESTICK_0_9_16_SOURCES_UNCHANGED'
