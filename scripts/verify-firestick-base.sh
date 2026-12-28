#!/usr/bin/env bash
set -euo pipefail
# Fire Stick TV 2.5.0 sources: the Samsung look with the menu on the left and panels over live TV.
base=840424a177b671dda0c8fc3d51529fcbd193c2a6
git cat-file -e "$base^{commit}"
git diff --exit-code "$base" -- tv app/src/main
echo 'FIRESTICK_0_9_16_SOURCES_UNCHANGED'
