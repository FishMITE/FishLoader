#!/bin/sh
set -eu
cd "$(dirname "$0")/../.."
sh gradlew "$@" checkTransferRelease
sh tests/worldgen-loom/check.sh "$@"
