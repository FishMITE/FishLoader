package net.neoforged.neoforge.resource;

import com.google.gson.JsonElement;
import com.google.gson.JsonParseException;
import com.mojang.serialization.Codec;
import com.mojang.serialization.Dynamic;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import java.util.Optional;
import java.util.Set;
import net.minecraft.SharedConstants;
import net.minecraft.server.packs.AbstractPackMetadataResources;
import net.minecraft.server.packs.FixedPathPackResources;
import net.minecraft.server.packs.OverlayMetadataSection;
import net.minecraft.server.packs.OverlayedPackResources;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PackSelectionConfig;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackCompatibility;
import net.minecraft.server.packs.repository.RepositorySource;
import net.minecraft.world.flag.FeatureFlagSet;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.metadata.MetadataSectionType;
import net.minecraft.server.packs.metadata.pack.PackFormat;
import net.minecraft.server.packs.resources.ResourceMetadata;
import net.minecraft.util.InclusiveRange;
import net.xiaoyu233.fml.ModResourceManager;

/** Shared mod roots with strict Datagen metadata and optional runtime metadata. */
public final class ResourcePackLoader {
    public static final String MOD_DATA_ID = "mod_data";
    public static final String MOD_RESOURCES_ID = "mod_resources";
    private static final PackSelectionConfig MOD_PACK_SELECTION_CONFIG = new PackSelectionConfig(false, Pack.Position.TOP, false);
    private static final System.Logger LOGGER = System.getLogger(ResourcePackLoader.class.getName());
    private static final MetadataSectionType<List<String>> FEATURES = new MetadataSectionType<>(
            "features", Codec.STRING.listOf().fieldOf("enabled").codec());
    private static final MetadataSectionType<Section> CLIENT = section(PackType.CLIENT_RESOURCES);
    private static final MetadataSectionType<Section> SERVER = section(PackType.SERVER_DATA);
    private static final MetadataSectionType<Section> FALLBACK = new MetadataSectionType<>("pack",
            Codec.PASSTHROUGH.fieldOf("description").codec().xmap(
                    value -> new Section(value, new InclusiveRange<>(PackFormat.of(Integer.MAX_VALUE))), Section::description));

    private ResourcePackLoader() {}

    // Keep the original description tree until the R196 chat boundary supports ComponentSerialization.
    private record Section(Dynamic<?> description, InclusiveRange<PackFormat> supportedFormats) {}

    private static MetadataSectionType<Section> section(PackType type) {
        return new MetadataSectionType<>("pack", RecordCodecBuilder.create(i -> i.group(
                Codec.PASSTHROUGH.fieldOf("description").forGetter(Section::description),
                PackFormat.packCodec(type).forGetter(Section::supportedFormats)
        ).apply(i, Section::new)));
    }

    private static final InclusiveRange<PackFormat> UNLIMITED_SUPPORT = new InclusiveRange<>(new PackFormat(0, 0), new PackFormat(Integer.MAX_VALUE, Integer.MAX_VALUE));
    private static final MetadataSectionType<Section> OPTIONAL_CLIENT_FORMAT = new MetadataSectionType<>("pack", metadataCodecForPackType(PackType.CLIENT_RESOURCES));
    private static final MetadataSectionType<Section> OPTIONAL_SERVER_FORMAT = new MetadataSectionType<>("pack", metadataCodecForPackType(PackType.SERVER_DATA));

    private static Codec<Section> metadataCodecForPackType(PackType type) {
        int lastPreMinor = PackFormat.lastPreMinorVersion(type);
        MapCodec<InclusiveRange<PackFormat>> formatCodec = PackFormat.IntermediaryFormat.PACK_CODEC.flatXmap(
                intermediary -> {
                    if (intermediary.min().isEmpty() && intermediary.max().isEmpty() && intermediary.format().isEmpty() && intermediary.supported().isEmpty()) {
                        return DataResult.success(UNLIMITED_SUPPORT);
                    }
                    return intermediary.validate(lastPreMinor, true, false, "Pack", "supported_formats");
                },
                range -> {
                    if (range.equals(UNLIMITED_SUPPORT)) {
                        return DataResult.success(new PackFormat.IntermediaryFormat(Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty()));
                    }
                    return DataResult.success(PackFormat.IntermediaryFormat.fromRange(range, lastPreMinor));
                });
        return RecordCodecBuilder.create(
                in -> in.group(
                        Codec.PASSTHROUGH.optionalFieldOf("description", new Dynamic<>(JsonOps.INSTANCE, JsonOps.INSTANCE.createString(""))).forGetter(Section::description),
                        formatCodec.forGetter(Section::supportedFormats))
                        .apply(in, Section::new));
    }

    /** R196 supplies the mounted game jar, without a modern ServerPacksSource. */
    public static Optional<PackResources> openVanillaPack() {
        var roots = ModResourceManager.vanillaRoots();
        return roots.isEmpty() ? Optional.empty() : Optional.of(open("vanilla", roots));
    }

    public static List<PackResources> openModPacks(PackType type, Set<String> generatedMods) {
        var version = SharedConstants.getCurrentVersion().packVersion(type);
        var packs = new ArrayList<PackResources>();
        for (var entry : ModResourceManager.packRoots().entrySet()) {
            var id = entry.getKey();
            if (id.equals("minecraft") || generatedMods.contains(id)) continue;
            var roots = entry.getValue();
            if (roots.stream().noneMatch(root -> Files.exists(root.resolve(PackResources.PACK_META)))) continue;
            var supplier = createPackForMod(roots);
            String name = "mod/" + id;
            try {
                var metadata = readPackMetadata(name, supplier, type, version, false);
                supplier.openResources(name, metadata).forEach(packs::add);
            } catch (IOException | RuntimeException e) {
                LOGGER.log(System.Logger.Level.WARNING, "Cannot read pack metadata for " + name, e);
            }
        }
        return List.copyOf(packs);
    }

    /** R196 uses the loader's ordered, already mounted roots instead of IModFile. */
    public static RepositorySource buildPackFinder(Map<String, List<Path>> roots, PackType type) {
        return accept -> {
            var children = new ArrayList<Pack>();
            for (var entry : roots.entrySet()) {
                if (entry.getKey().equals("minecraft")) continue;
                var id = "mod/" + entry.getKey();
                try {
                    var supplier = createPackForMod(entry.getValue());
                    children.add(readWithOptionalMeta(id, supplier, type, MOD_PACK_SELECTION_CONFIG).hidden());
                } catch (IOException | RuntimeException e) {
                    LOGGER.log(System.Logger.Level.WARNING, "Cannot read pack metadata for " + id, e);
                }
            }
            // R196 has no per-mod showAsResourcePack/showAsDataPack flags.
            String id = type == PackType.CLIENT_RESOURCES ? MOD_RESOURCES_ID : MOD_DATA_ID;
            var metadata = new Pack.Metadata(new Dynamic<>(JsonOps.INSTANCE, JsonOps.INSTANCE.createString(id)),
                    PackCompatibility.COMPATIBLE, FeatureFlagSet.of(), List.of(), false);
            accept.accept(new Pack(id, createPackForMod(List.of()), metadata,
                    new PackSelectionConfig(true, Pack.Position.TOP, false)).withChildren(children));
        };
    }

    public static Pack readWithOptionalMeta(String id, Pack.ResourcesSupplier resources, PackType type,
                                            PackSelectionConfig selectionConfig) throws IOException {
        var metadata = readPackMetadata(id, resources, type, SharedConstants.getCurrentVersion().packVersion(type), true);
        return new Pack(id, resources, metadata, selectionConfig);
    }

    static Pack.Metadata readPackMetadata(String id, Pack.ResourcesSupplier supplier, PackType type,
                                          PackFormat version, boolean optional) throws IOException {
        try (var primary = supplier.openMetadata(id)) {
            // Read strictly even for multi-root packs whose normal metadata lookup tolerates broken sections.
            ResourceMetadata metadata = AbstractPackMetadataResources.loadMetadata(primary);
            var key = type == PackType.CLIENT_RESOURCES
                    ? (optional ? OPTIONAL_CLIENT_FORMAT : CLIENT) : (optional ? OPTIONAL_SERVER_FORMAT : SERVER);
            Section pack;
            try {
                pack = metadata.getSection(key).orElse(null);
            } catch (JsonParseException e) {
                LOGGER.log(System.Logger.Level.WARNING, "Invalid pack format for " + id + ", trying fallback", e);
                pack = metadata.getSection(FALLBACK).orElse(null);
            }
            if (pack == null) {
                if (!optional) throw new IOException("Missing pack section");
                pack = new Section(new Dynamic<>(JsonOps.INSTANCE, JsonOps.INSTANCE.createString(id)), UNLIMITED_SUPPORT);
            }
            JsonElement description = pack.description().convert(JsonOps.INSTANCE).getValue();
            if (description.isJsonNull()) throw new IOException("Null pack description");
            var features = metadata.getSection(FEATURES).orElse(List.of());
            if (!features.isEmpty()) throw new IOException("Unsupported feature flags " + features);
            var overlays = new ArrayList<String>();
            for (var overlay : List.of(OverlayMetadataSection.forPackType(type), OverlayMetadataSection.forPackTypeNeoForge(type))) {
                try {
                    metadata.getSection(overlay).ifPresent(section -> overlays.addAll(section.overlaysForVersion(version)));
                } catch (JsonParseException error) {
                    if (!optional) throw error;
                    LOGGER.log(System.Logger.Level.WARNING, "Invalid " + overlay.name() + " in " + id, error);
                }
            }
            var compatibility = pack.supportedFormats().equals(UNLIMITED_SUPPORT) ? PackCompatibility.COMPATIBLE
                    : PackCompatibility.forVersion(pack.supportedFormats(), version);
            return new Pack.Metadata(pack.description(), compatibility, FeatureFlagSet.of(), overlays, primary.isHidden());
        } catch (JsonParseException e) {
            throw new IOException("Invalid metadata for " + id, e);
        }
    }

    public static Pack.ResourcesSupplier createPackForMod(List<Path> roots) {
        return new ModResourcesSupplier(List.copyOf(roots));
    }

    private record ModResourcesSupplier(List<Path> roots) implements Pack.ResourcesSupplier {
        @Override
        public PackResources openMetadata(String id) {
            return ResourcePackLoader.open(id, roots);
        }

        @Override
        public Stream<PackResources> openResources(String id, Pack.Metadata metadata) {
            var primary = openMetadata(id);
            if (metadata.overlays().isEmpty()) return Stream.of(primary);
            var overlays = new ArrayList<PackResources>();
            for (var name : metadata.overlays()) {
                if (name.equals(".") || name.equals("..") || !name.matches("[-_a-zA-Z0-9.]+"))
                    throw new IllegalArgumentException("Invalid overlay directory " + name);
                overlays.add(ResourcePackLoader.open(id, roots.stream().map(root -> root.resolve(name)).toList()));
            }
            return Stream.of(new OverlayedPackResources(primary, overlays));
        }
    }

    private static PackResources open(String id, List<Path> roots) {
        if (roots.size() == 1) return new PathPackResources(id, Optional.empty(), roots.getFirst());
        var builder = new FixedPathPackResources.Builder();
        for (var root : roots.reversed()) {
            builder.pushRootPath(root);
            for (var type : PackType.values()) {
                var directory = root.resolve(type.getDirectory());
                builder.pushPathForType(type, directory);
                builder.exposeNamespace(type, PathPackResources.getNamespaces(directory));
            }
        }
        return builder.build(id, Optional.empty());
    }
}
