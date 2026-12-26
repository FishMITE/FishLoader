#!/bin/sh
set -eu
cd "$(dirname "$0")/../.."
sh gradlew "$@" checkDataMapsRelease
sh tests/worldgen-loom/check.sh "$@"
