#!/usr/bin/env bash
set -euo pipefail
# Fire Stick TV 2.1.1: the 0.9.26 interface with the loading, EPG, detail and VOD reconnect fixes.
base=b7eabb7cd43aed89bbff92c4f1ca9384039a4a63
git cat-file -e "$base^{commit}"
git diff --exit-code "$base" -- tv app/src/main
echo 'FIRESTICK_0_9_16_SOURCES_UNCHANGED'
