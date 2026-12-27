#!/bin/sh
set -eu
cd "$(dirname "$0")/../.."
sh gradlew "$@" checkPayloadRelease
sh tests/worldgen-loom/check.sh "$@"
