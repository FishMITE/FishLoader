#!/bin/sh
set -eu
cd "$(dirname "$0")/../.."
loom=${LOOM_DIR:-"$PWD/../fish-loom"}
version=$(sed -n 's/^version=//p' gradle.properties)
sh gradlew "$@" shadowJar generatePomFileForLoaderPublication
project=$(mktemp -d "$PWD/build/worldgen-loom.XXXXXX")
repo="$project/repo/org/moddedmite/fishloader/$version"
main="$project/src/main"
data="$project/src/datagen"
mkdir -p "$repo" "$main/java/example" "$main/resources" "$data/java/example"
cp "build/libs/fishloader-$version-all.jar" "$repo/fishloader-$version.jar"
cp build/publications/loader/pom-default.xml "$repo/fishloader-$version.pom"
cp tests/worldgen-loom/*.gradle tests/worldgen-loom/dependencies.txt "$project/"
cp tests/mods/worldgen/*.java "$main/java/example/"
cp -R tests/mods/highway/assets "$main/resources/"
cp tests/mods/worldgen/fish.mod.json "$main/resources/"
fixtures=tests/fixtures/datagen
for name in ExampleContent SpellRegistered PackCheck AtHeight Pillar SymmetricPair PaintAbove; do
    cp "$fixtures/java/example/$name.java" "$main/java/example/"
done
for name in ExampleData WorldgenData MarketData; do
    cp "$fixtures/java/example/$name.java" "$data/java/example/"
done
cp -R "$fixtures/resources" "$data/"
run_loom() {
    sh "$loom/gradlew" -p "$project" "-PloomDir=$loom" "-PfishLoaderRepo=$project/repo" \
        "-PloaderVersion=$version" "-PmappingCoordinate=org.moddedmite:$mapping:v2" "$@"
}
for mapping in intermediary:196 yarn:196+build.1; do
    if [ "$mapping" = intermediary:196 ]; then
        cp tests/worldgen-loom/AttachmentApi.java "$main/java/example/"
    else
        sed -e 's/net.minecraft.Entity /net.minecraft.entity.Entity /g' \
            -e 's/net.minecraft.ItemStack /net.minecraft.item.ItemStack /g' \
            -e 's/net.minecraft.World /net.minecraft.world.World /g' \
            -e 's/net.minecraft.Chunk /net.minecraft.world.chunk.Chunk /g' \
            -e 's/net.minecraft.TileEntity /net.minecraft.block.entity.BlockEntity /g' \
            tests/worldgen-loom/AttachmentApi.java > "$main/java/example/AttachmentApi.java"
    fi
    run_loom "$@" clean runData
    snapshot="$project/snapshot-${mapping%%:*}"
    cp -R "$project/build/generated/datagen" "$snapshot"
    run_loom "$@" checkGeneratedResources runServerData runClientData remapJar
    jar="$project/worldgen-${mapping%%:*}.jar"
    cp "$project/build/libs/worldgen-example.jar" "$jar"
    python3 tests/worldgen-loom/verify.py "$project" "$jar" "$snapshot"
    sh gradlew "$@" "-PworldgenModJar=$jar" worldgenLaunchTest
    echo "Worldgen external mod verified for $mapping"
done
