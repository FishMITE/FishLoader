package net.neoforged.neoforge.resource;

import com.google.gson.JsonElement;
import com.google.gson.JsonParseException;
import com.mojang.serialization.Codec;
import com.mojang.serialization.Dynamic;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import net.minecraft.SharedConstants;
import net.minecraft.server.packs.AbstractPackMetadataResources;
import net.minecraft.server.packs.FixedPathPackResources;
import net.minecraft.server.packs.OverlayMetadataSection;
import net.minecraft.server.packs.OverlayedPackResources;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.metadata.MetadataSectionType;
import net.minecraft.server.packs.metadata.pack.PackFormat;
import net.minecraft.server.packs.resources.ResourceMetadata;
import net.minecraft.util.InclusiveRange;
import net.xiaoyu233.fml.ModResourceManager;

/** Datagen's strict mod-pack path. The game pack finder has different metadata defaults. */
public final class ResourcePackLoader {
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

    /** R196 supplies the mounted game jar, without a modern ServerPacksSource. */
    public static Optional<PackResources> openVanillaPack(PackType type) {
        var roots = ModResourceManager.vanillaRoots();
        return roots.isEmpty() ? Optional.empty() : Optional.of(open("vanilla", roots, type));
    }

    public static List<PackResources> openModPacks(PackType type, Set<String> generatedMods) {
        var version = SharedConstants.getCurrentVersion().packVersion(type);
        var packs = new ArrayList<PackResources>();
        for (var entry : ModResourceManager.packRoots().entrySet()) {
            var id = entry.getKey();
            if (id.equals("minecraft") || generatedMods.contains(id)) continue;
            var roots = entry.getValue();
            if (roots.stream().noneMatch(root -> Files.exists(root.resolve(PackResources.PACK_META)))) continue;
            createPackForMod("mod/" + id, roots, type, version).ifPresent(packs::add);
        }
        return List.copyOf(packs);
    }

    static Optional<PackResources> createPackForMod(String id, List<Path> roots, PackType type, PackFormat version) {
        // All roots here are directories or borrowed Loader file systems. No ZipFile ownership transfers.
        try {
            var primary = open(id, roots, type);
            // FixedPathPackResources normally recovers malformed sections using vanilla defaults.
            // Datagen must instead apply Pack.readPackMetadata's strict fallback rules.
            ResourceMetadata metadata = AbstractPackMetadataResources.loadMetadata(primary);
            Section pack;
            try {
                pack = metadata.getSection(type == PackType.CLIENT_RESOURCES ? CLIENT : SERVER).orElse(null);
            } catch (JsonParseException e) {
                LOGGER.log(System.Logger.Level.WARNING, "Invalid pack format for " + id + ", trying fallback", e);
                pack = metadata.getSection(FALLBACK).orElse(null);
            }
            if (pack == null) throw new IOException("Missing pack section");
            JsonElement description = pack.description().convert(JsonOps.INSTANCE).getValue();
            if (description.isJsonNull()) throw new IOException("Null pack description");
            var features = metadata.getSection(FEATURES).orElse(List.of());
            if (!features.isEmpty()) throw new IOException("Unsupported feature flags " + features);

            var overlays = new ArrayList<PackResources>();
            for (var key : List.of(OverlayMetadataSection.forPackType(type), OverlayMetadataSection.forPackTypeNeoForge(type))) {
                var section = metadata.getSection(key);
                if (section.isEmpty()) continue;
                for (var name : section.get().overlaysForVersion(version)) {
                    if (name.equals(".") || name.equals("..")) throw new IOException("Invalid overlay directory " + name);
                    overlays.add(open(id, roots.stream().map(root -> root.resolve(name)).toList(), type));
                }
            }
            return Optional.of(overlays.isEmpty() ? primary : new OverlayedPackResources(primary, overlays));
        } catch (IOException | RuntimeException e) {
            LOGGER.log(System.Logger.Level.WARNING, "Cannot read pack metadata for " + id, e);
            return Optional.empty();
        }
    }

    private static PackResources open(String id, List<Path> roots, PackType type) {
        if (roots.size() == 1) return new PathPackResources(id, Optional.empty(), roots.getFirst());
        var builder = new FixedPathPackResources.Builder();
        for (var root : roots.reversed()) {
            builder.pushRootPath(root);
            var directory = root.resolve(type.getDirectory());
            builder.pushPathForType(type, directory);
            builder.exposeNamespace(PathPackResources.getNamespaces(directory));
        }
        return builder.build(id, Optional.empty());
    }
}
