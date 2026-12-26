#!/bin/sh
set -eu
cd "$(dirname "$0")/../.."
sh gradlew "$@" checkDimensionsRelease
sh tests/worldgen-loom/check.sh "$@"
