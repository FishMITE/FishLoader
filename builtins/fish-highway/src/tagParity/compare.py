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
allow_host_io = sys.argv[-1] == "--host-io"
paths = sys.argv[1:-1] if allow_host_io else sys.argv[1:]
neo, fish = (Path(arg).resolve(strict=True) for arg in paths)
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
sources.extend([mc / "core/HolderSet.java", mc / "core/HolderGetter.java",
                mc / "core/Holder.java", mc / "core/HolderLookup.java",
                forge / "registries/datamaps/IWithData.java",
                forge / "common/extensions/IHolderExtension.java",
                forge / "common/extensions/IHolderLookupProviderExtension.java",
                forge / "common/extensions/HolderLookupRegistryLookupExtension.java",
                forge / "common/extensions/HolderLookupRegistryLookupDelegateExtension.java",
                mc / "network/codec/ByteBufCodecs.java", mc / "network/RegistryFriendlyByteBuf.java",
                forge / "common/extensions/HolderGetterExtension.java",
                forge / "common/extensions/HolderGetterProviderExtension.java"])
set_sources = sorted((forge / "registries/holdersets").glob("*Set*.java"))
sources.extend(set_sources)
# The registration order in the fixture is tied to this revision of NeoForgeMod.
wire_sources = [mc / "network/codec/ByteBufCodecs.java", mc / "network/RegistryFriendlyByteBuf.java",
                forge / "network/connection/ConnectionType.java", forge / "common/NeoForgeMod.java", *set_sources]
wire_digest = hashlib.sha256(b"".join(path.read_bytes() for path in wire_sources)).hexdigest()
if wire_digest != "d6edd280c0269256d64cd40eed70ee0b4f0175d0f9ade567cf3996d3d1e04bac":
    sys.exit(f"Holder-set reference changed ({wire_digest}). Review packet codecs and registration order.")
print("26.4.1 holder-set reference SHA-256", wire_digest, flush=True)
sources.extend(sorted((here / "reference/fixtures").glob("*.java")))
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
        # ConnectionType imports two payloads solely for Javadoc links. Avoid pulling in the FML handshake.
        connection = folder / "ConnectionType.java"
        connection.write_text("".join(line for line in (forge / "network/connection/ConnectionType.java")
                                      .read_text().splitlines(True)
                                      if not line.startswith("import net.neoforged.neoforge.network.payload.")))
        extra = [*extra, connection]
        # Keep each patched package in one code source. Skip all classes that javac will regenerate.
        packages = {Path("net/minecraft") / name for name in ("core", "data", "network", "network/codec")}
        replaced = {Path("net/minecraft") / path.relative_to(mc).with_suffix("") for path in extra if path.is_relative_to(mc)}
        with zipfile.ZipFile(libraries[0]) as jar:
            for name in jar.namelist():
                path = Path(name)
                if path.parent in packages and path.suffix == ".class" and path.parent / path.stem.split("$")[0] not in replaced:
                    jar.extract(name, folder)
    cp = os.pathsep.join(map(str, [folder, *libraries]))
    subprocess.run(["javac", "-proc:none", "-cp", cp, "-d", folder, *extra,
                    here / folder.name / "ParityBuffer.java", here / "java/TagParity.java", here / "java/ProviderParity.java"], cwd=folder, check=True)
    subprocess.run(["java", "-cp", cp, "TagParity", "results.txt"], cwd=folder, check=True)
    subprocess.run(["java", "-cp", cp, "ProviderParity"], cwd=folder, check=True)
    set_types = [path.stem for path in set_sources]
    set_types.extend(name + "$Type" for name in ("AnyHolderSet", "AndHolderSet", "OrHolderSet", "NotHolderSet"))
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
                                   *["net.neoforged.neoforge.registries.holdersets." + name for name in set_types],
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
    if (Path(tmp) / "reference/packet.bin").read_bytes() != (Path(tmp) / "highway/packet.bin").read_bytes():
        sys.exit("Wire bytes differ between 26.4.1 and Highway")
    for side, other in [(local, "reference"), (upstream, "highway")]:
        source = Path(tmp) / other / "generated/data/demo/tags/sample/child.json"
        subprocess.run(["java", "-cp", side[2], "ProviderParity", source], cwd=tmp, check=True)
        packet = (Path(tmp) / other / "packet.bin").read_bytes()
        exchange = Path(tmp) / (other + "-receiver")
        exchange.mkdir()
        (exchange / "packet.bin").write_bytes(packet)
        subprocess.run(["java", "-cp", side[2], "TagParity", "received.txt"], cwd=exchange, check=True)
    print("Cross-loaded generated tag files, keys, tag payloads, update packets, vanilla and nested NeoForge holder sets")
    print("".join(local[0]))
    signatures = diff((upstream[1], local[1]))
    if signatures:
        print(signatures)
        # Only the two known transport type parameters may differ in host mode.
        projected = [line.replace("StreamCodec<io.netty.buffer.ByteBuf,", "StreamCodec<net.minecraft.network.codec.StreamCodec$IO,")
                     if "TagKey<T>> streamCodec(" in line or "TagNetworkSerialization$NetworkPayload> STREAM_CODEC;" in line
                     else line for line in upstream[1]]
        if projected != local[1]:
            sys.exit("Unexpected public or protected signature differences")
        print("Host transport signature differences: TagKey.streamCodec and NetworkPayload.STREAM_CODEC")
    else:
        print("Public and protected signatures matched")
    differences = diff((upstream[0], local[0]))
    if differences:
        sys.exit(differences)
    print("TagParity behavior matched")
    if signatures and not allow_host_io:
        sys.exit("Strict API comparison failed: host transport signature differences")
