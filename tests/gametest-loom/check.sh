#!/bin/sh
set -eu
cd "$(dirname "$0")/../.."
loom="$PWD/../fish-loom"
version=$(sed -n 's/^version=//p' gradle.properties)
sh gradlew "$@" fishTestFrameworkJar generatePomFileForLoaderPublication
p=$(mktemp -d "$PWD/build/gametest-loom.XXXXXX")
repo="$p/repo/org/moddedmite/fishloader/$version"
mkdir -p "$repo" "$p/src/gametest/java/example" "$p/src/gametest/resources" "$p/libs"
cp "build/libs/fishloader-$version-all.jar" "$repo/fishloader-$version.jar"
cp build/publications/loader/pom-default.xml "$repo/fishloader-$version.pom"
cp build/gametest/mods/fish-*.jar "$p/libs/"
cp tests/mods/gametest/GameTests.java "$p/src/gametest/java/example/"
cp tests/mods/gametest/fish.mod.json "$p/src/gametest/resources/"
sed 's/worldgen-example/game-example/' tests/worldgen-loom/settings.gradle > "$p/settings.gradle"
cp tests/gametest-loom/build.gradle "$p/"
sh "$loom/gradlew" -p "$p" "-PloomDir=$loom" "-PfishLoaderRepo=$p/repo" "-PloaderVersion=$version" "$@" runGameTest
