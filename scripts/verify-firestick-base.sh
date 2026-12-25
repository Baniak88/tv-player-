#!/usr/bin/env bash
set -euo pipefail
# Fire Stick TV 2.3.2 sources: growing live reserve and playback information.
base=fdea5a1baff5535723c73386dd11fe3162ce01d0
git cat-file -e "$base^{commit}"
git diff --exit-code "$base" -- tv app/src/main
echo 'FIRESTICK_0_9_16_SOURCES_UNCHANGED'
