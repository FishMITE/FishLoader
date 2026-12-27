#!/bin/sh
set -eu
cd "$(dirname "$0")/../.."
sh gradlew "$@" checkReloadRelease
sh tests/worldgen-loom/check.sh "$@"
