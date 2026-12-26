#!/bin/sh
set -eu
cd "$(dirname "$0")/../.."
sh gradlew "$@" checkRegistriesRelease
sh tests/worldgen-loom/check.sh "$@"
