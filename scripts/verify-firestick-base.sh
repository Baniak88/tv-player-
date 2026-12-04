#!/usr/bin/env bash
set -euo pipefail
# Fire Stick TV 2.1: the 0.9.26 interface with the loading, EPG and detail fixes.
base=16721ffce475e70c4af11ade4be81028e03094a6
git cat-file -e "$base^{commit}"
git diff --exit-code "$base" -- tv app/src/main
echo 'FIRESTICK_0_9_16_SOURCES_UNCHANGED'
