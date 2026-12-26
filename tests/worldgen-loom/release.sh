#!/bin/sh
set -eu
cd "$(dirname "$0")/../.."
sh gradlew "$@" checkConditionsRelease
sh tests/worldgen-loom/check.sh "$@"
