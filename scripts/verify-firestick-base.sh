#!/usr/bin/env bash
set -euo pipefail
# Fire Stick TV 2.2.1: the 0.9.26 interface with the loading, EPG, detail, navigation, VOD and seek fixes.
base=0406e0ed759d36ac1fa4b5e95de4c823b1a22bd6
git cat-file -e "$base^{commit}"
git diff --exit-code "$base" -- tv app/src/main
echo 'FIRESTICK_0_9_16_SOURCES_UNCHANGED'
