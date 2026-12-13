#!/usr/bin/env bash
# Prints the channel a version is published in: alpha for 0.1 to 0.4, beta for 0.5 to 0.14, release from 1.0.
# CurseForge leaves a project whose files are all alpha out of its search; from 0.5 the mod is worth finding.
set -euo pipefail

if [ $# -ne 1 ] || ! [[ "$1" =~ ^([0-9]+)\.([0-9]+)\.[0-9]+$ ]]; then
    echo "Usage: scripts/version-type.sh <X.Y.Z>" >&2
    exit 1
fi

major=${BASH_REMATCH[1]}
minor=${BASH_REMATCH[2]}

if ((major >= 1)); then
    echo release
elif ((minor >= 5)); then
    echo beta
else
    echo alpha
fi
