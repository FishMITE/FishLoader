"""Compare the patched 26.4.1 tag sources and a FishLoader shadow jar offline."""
from pathlib import Path
import difflib
import hashlib
import json
import os
import subprocess
import sys
import tempfile
import zipfile

here = Path(__file__).resolve().parent
neo, fish = (Path(arg).resolve(strict=True) for arg in sys.argv[1:])
mc = neo / "projects/neoforge/src/main/java/net/minecraft"
forge = neo / "src/main/java/net/neoforged/neoforge"
# Keep the file order and fingerprint in sync with TAG_MIGRATION.md section 1.
baseline = [mc / f"{name}.java" for name in (
    "tags/TagKey", "tags/TagEntry", "tags/TagBuilder", "tags/TagFile", "tags/TagLoader",
    "tags/TagNetworkSerialization", "core/MappedRegistry", "core/HolderSet",
    "data/tags/TagsProvider", "server/ReloadableServerResources",
)]
baseline.extend([forge / "event/TagsUpdatedEvent.java", forge / "common/conditions/ConditionContext.java"])
fingerprint = hashlib.sha256(b"".join(path.read_bytes() for path in baseline)).hexdigest()
if fingerprint != "6cfdbb73e57d2767772f2df5278039dbd473e480282fb7905305aca9d1bb3610":
    sys.exit(f"Reference sources changed ({fingerprint}). Review TAG_MIGRATION.md section 1.")
print("26.4.1 reference SHA-256", fingerprint, flush=True)

cache = Path(os.environ.get("GRADLE_USER_HOME", Path.home() / ".gradle")) / "caches"
artifacts = cache / "neoformruntime/artifacts"
modules = cache / "modules-2/files-2.1"
manifest = json.loads((artifacts / "minecraft_26.4.1_version_manifest.json").read_text())


def library(group, artifact, version):
    root = modules / group / artifact / version
    return next(root.glob(f"*/{artifact}-{version}.jar"))


reference = [artifacts / "minecraft_26.4.1_client.jar"]
for dependency in manifest["libraries"]:
    parts = dependency["name"].split(":")
    if len(parts) == 3:
        reference.append(library(*parts))
reference.append(library("org.jetbrains", "annotations", "26.0.2"))
highway = [fish, fish.parents[1] / "generated/1.6.4-MITE-highway.jar", library("it.unimi.dsi", "fastutil", "8.5.12")]
names = ["TagNetworkSerialization", "TagKey", "TagBuilder", "TagEntry", "TagFile", "TagLoader"]
sources = [mc / f"tags/{name}.java" for name in names]
sources.append(mc / "core/HolderSet.java")
for extension in ["ITagBuilderExtension", "IHolderSetExtension"]:
    sources.append(forge / f"common/extensions/{extension}.java")


sources.extend([mc / "data/tags/BlockItemTagsProvider.java", mc / "data/tags/BlockItemTagAppender.java",
                mc / "references/BlockItemId.java", mc / "tags/BlockItemTagId.java",
                forge / "common/extensions/ICombinedAppenderExtension.java",
                mc / "data/PackOutput.java", forge / "common/extensions/PackOutputExtension.java",
                forge / "data/loading/ModIdAwarePackOutput.java", mc / "data/tags/TagsProvider.java",
                mc / "data/tags/TagAppender.java", forge / "common/extensions/ITagAppenderExtension.java"])


def run(folder, libraries, extra):
    folder.mkdir()
    if extra:
        # Load the patched HolderSet and its package-private callers from one code source.
        # Otherwise the JVM rejects mixed signed/unsigned classes in net.minecraft.core.
        with zipfile.ZipFile(libraries[0]) as jar:
            for name in jar.namelist():
                path = Path(name)
                if path.parent == Path("net/minecraft/core") and path.suffix == ".class" and not path.stem.startswith("HolderSet"):
                    jar.extract(name, folder)
                if path.parent == Path("net/minecraft/data") and path.suffix == ".class" and not path.stem.startswith("PackOutput"):
                    jar.extract(name, folder)
    cp = os.pathsep.join(map(str, [folder, *libraries]))
    subprocess.run(["javac", "-proc:none", "-cp", cp, "-d", folder, *extra,
                    here / "java/TagParity.java", here / "java/ProviderParity.java"], cwd=folder, check=True)
    subprocess.run(["java", "-cp", cp, "TagParity", "results.txt"], cwd=folder, check=True)
    subprocess.run(["java", "-cp", cp, "ProviderParity"], cwd=folder, check=True)
    api = subprocess.check_output(["javap", "-protected", "-classpath", cp,
                                   *["net.minecraft.tags." + n for n in names + ["TagNetworkSerialization$NetworkPayload", "TagEntry$Lookup",
                                      "TagLoader$ElementLookup", "TagLoader$EntryWithSource", "TagLoader$LoadResult"]],
                                   "net.minecraft.data.tags.BlockItemTagsProvider$CombinedAppender",
                                   "net.minecraft.data.tags.BlockItemTagAppender",
                                   "net.neoforged.neoforge.common.extensions.ICombinedAppenderExtension",
                                   "net.minecraft.data.tags.TagsProvider", "net.minecraft.data.tags.TagsProvider$TagLookup",
                                   "net.minecraft.data.tags.TagAppender", "net.neoforged.neoforge.common.extensions.ITagAppenderExtension",
                                   "net.minecraft.advancements.predicates.TagPredicate",
                                   "net.minecraft.core.HolderOwner", "net.minecraft.core.WritableRegistry",
                                   "net.minecraft.core.LayeredRegistryAccess", "net.minecraft.core.RegistrationInfo",
                                   "net.minecraft.core.registries.codec.RegistryCodecs",
                                   "net.minecraft.core.registries.codec.RegistryFileCodec",
                                   "net.minecraft.core.registries.codec.RegistryFixedCodec",
                                   "net.minecraft.core.registries.codec.HolderSetCodec",
                                   "net.minecraft.server.packs.resources.Resource",
                                   "net.minecraft.server.packs.resources.ResourceProvider",
                                   "net.minecraft.server.packs.resources.ResourceManager",
                                   "net.minecraft.server.packs.resources.ResourceManager$Selector",
                                   "net.minecraft.server.packs.resources.ResourceManager$Empty",
                                   "net.minecraft.core.HolderSet", "net.minecraft.core.HolderSet$Named",
                                   "net.minecraft.core.HolderSet$Direct", "net.minecraft.core.HolderSet$ListBacked",
                                   "net.neoforged.neoforge.common.extensions.IHolderSetExtension",
                                   "net.neoforged.neoforge.common.extensions.ITagBuilderExtension"], text=True)
    return (folder / "results.txt").read_text().splitlines(True), api.splitlines(True), cp


def diff(pair):
    return "".join(difflib.unified_diff(*pair, fromfile="26.4.1", tofile="Highway"))


with tempfile.TemporaryDirectory() as tmp:
    upstream = run(Path(tmp) / "reference", reference, sources)
    local = run(Path(tmp) / "highway", highway, [])
    for side, other in [(local, "reference"), (upstream, "highway")]:
        source = Path(tmp) / other / "generated/data/demo/tags/sample/child.json"
        subprocess.run(["java", "-cp", side[2], "ProviderParity", source], cwd=tmp, check=True)
        packet = (Path(tmp) / other / "packet.bin").read_bytes()
        exchange = Path(tmp) / (other + "-receiver")
        exchange.mkdir()
        (exchange / "packet.bin").write_bytes(packet)
        subprocess.run(["java", "-cp", side[2], "TagParity", "received.txt"], cwd=exchange, check=True)
    print("Cross-loaded generated tag files and update packets")
    print("".join(local[0]))
    signatures = diff((upstream[1], local[1]))
    if signatures:
        sys.exit(signatures)
    print("Public and protected signatures matched")
    differences = diff((upstream[0], local[0]))
    if differences:
        sys.exit(differences)
    print("TagParity behavior matched")
