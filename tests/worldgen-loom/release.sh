#!/bin/sh
set -eu
cd "$(dirname "$0")/../.."
sh gradlew "$@" checkDatagenRelease
sh tests/worldgen-loom/check.sh "$@"
