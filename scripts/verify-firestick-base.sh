#!/usr/bin/env bash
set -euo pipefail
# Fire Stick TV 2.3.1 sources: optimised build and recovery from unrecognised answers.
base=c025cb8996e35ea1c8a592f36097ef90ac5b3e5f
git cat-file -e "$base^{commit}"
git diff --exit-code "$base" -- tv app/src/main
echo 'FIRESTICK_0_9_16_SOURCES_UNCHANGED'
