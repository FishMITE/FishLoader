#!/bin/sh
set -eu
cd "$(dirname "$0")/../.."
sh gradlew "$@" checkAttachmentsRelease
sh tests/worldgen-loom/check.sh "$@"
