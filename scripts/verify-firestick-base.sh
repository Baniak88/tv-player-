#!/usr/bin/env bash
set -euo pipefail
# Fire Stick TV 2.2: the 0.9.26 interface with the loading, EPG, detail, navigation and VOD fixes.
base=ba611c289ac136579010b37445439220153c642f
git cat-file -e "$base^{commit}"
git diff --exit-code "$base" -- tv app/src/main
echo 'FIRESTICK_0_9_16_SOURCES_UNCHANGED'
