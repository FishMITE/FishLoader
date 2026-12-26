#!/bin/sh
set -eu
cd "$(dirname "$0")/../.."
sh gradlew "$@" checkWorldgenRelease
sh tests/worldgen-loom/check.sh "$@"
