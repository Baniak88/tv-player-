#!/usr/bin/env bash
set -euo pipefail
# Fire Stick TV 2.3.2 sources: growing live reserve and playback information.
base=8b1ff07b27abee784c4471f3c554deee18daf56b
git cat-file -e "$base^{commit}"
git diff --exit-code "$base" -- tv app/src/main
echo 'FIRESTICK_0_9_16_SOURCES_UNCHANGED'
