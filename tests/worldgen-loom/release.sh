#!/bin/sh
set -eu
cd "$(dirname "$0")/../.."
sh gradlew "$@" checkCapabilitiesRelease
sh tests/worldgen-loom/check.sh "$@"
