#!/usr/bin/env bash
set -euo pipefail
# Fire Stick TV 2.0: the 0.9.26 interface with the channel-loading and EPG fixes.
base=fc47764ec5c70ec3de8bfc70e863af556839dcc6
git cat-file -e "$base^{commit}"
git diff --exit-code "$base" -- tv app/src/main
echo 'FIRESTICK_0_9_16_SOURCES_UNCHANGED'
