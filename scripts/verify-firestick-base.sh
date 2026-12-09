#!/usr/bin/env bash
set -euo pipefail
# Fire Stick TV 2.1.1: the 0.9.26 interface with the loading, EPG, detail and VOD reconnect fixes.
base=f3d0cfa643cd14b54cd269f5cdaf8612d91e0236
git cat-file -e "$base^{commit}"
git diff --exit-code "$base" -- tv app/src/main
echo 'FIRESTICK_0_9_16_SOURCES_UNCHANGED'
