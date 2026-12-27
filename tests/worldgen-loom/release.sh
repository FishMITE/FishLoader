#!/bin/sh
set -eu
cd "$(dirname "$0")/../.."
sh gradlew "$@" checkModifierRelease
sh tests/worldgen-loom/check.sh "$@"
