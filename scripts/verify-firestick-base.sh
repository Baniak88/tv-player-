#!/usr/bin/env bash
set -euo pipefail
# Fire Stick TV 2.2.2: the 0.9.26 interface with the loading, EPG, detail, navigation, VOD and seek fixes.
base=6a30409b177ff7e129ee2260d527161ebd7100d8
git cat-file -e "$base^{commit}"
git diff --exit-code "$base" -- tv app/src/main
echo 'FIRESTICK_0_9_16_SOURCES_UNCHANGED'
