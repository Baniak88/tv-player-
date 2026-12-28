#!/usr/bin/env bash
set -euo pipefail
# Fire Stick TV 2.5.0 sources: the Samsung look with the menu on the left and panels over live TV.
base=906e4030b6953dc61a1aaeddc5e846cd23ff8e1b
git cat-file -e "$base^{commit}"
git diff --exit-code "$base" -- tv app/src/main
echo 'FIRESTICK_0_9_16_SOURCES_UNCHANGED'
