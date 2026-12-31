package smoke;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import net.minecraft.*;
import net.minecraft.client.particle.ClientParticles;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.data.AtlasIds;
import net.minecraft.data.PackOutput;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.neoforged.neoforge.client.data.ParticleDescriptionProvider;
import org.moddedmite.fishloader.builtin.highway.game.client.ClientResources;
import org.moddedmite.fishloader.builtin.highway.game.client.model.AtlasSprites;

final class ParticleChecks {
    private static final Identifier SPARK = Identifier.parse("example:copper_spark");
    private static final Identifier ALIAS = Identifier.parse("example:spark_alias");

    static void verify(SimpleReloadableResourceManager manager, Path root) throws Exception {
        var type = (SimpleParticleType) BuiltInRegistries.PARTICLE_TYPE.getValueOrThrow(SPARK);
        new ParticleDescriptionProvider(new PackOutput(root)) {
            protected void addDescriptions() {
                try {
                    spriteSet(new SimpleParticleType(), SPARK);
                    throw new AssertionError("Unregistered particle accepted");
                } catch (NullPointerException expected) {}
                try {
                    spriteSet(type, SPARK, 0, false);
                    throw new AssertionError("Zero frames accepted");
                } catch (IllegalArgumentException expected) {}
                try {
                    spriteSet(type, List.of());
                    throw new AssertionError("Empty list accepted");
                } catch (IllegalArgumentException expected) {}
                spriteSet(type, SPARK, 257, true);
                var frames = descriptions.get(SPARK);
                if (frames.size() != 257 || !frames.getFirst().equals(SPARK + "_256") || !frames.getLast().equals(SPARK + "_0"))
                    throw new AssertionError("Reverse enumeration");
                try {
                    spriteSet(type, ALIAS);
                    throw new AssertionError("Duplicate particle accepted");
                } catch (IllegalArgumentException expected) {}
            }
        }.addDescriptions();

        var resources = ClientParticles.RESOURCES;
        var base = new AtlasSprites(ClientResources.of(manager), true, Set.of());
        var missing = new TextureAtlasSprite("missingno") {};
        var first = base.get(AtlasSprites.physicalName(AtlasIds.PARTICLES, SPARK));
        var last = base.get(AtlasSprites.physicalName(AtlasIds.PARTICLES, ALIAS));
        java.util.function.Function<Identifier, TextureAtlasSprite> lookup =
                id -> base.get(AtlasSprites.physicalName(AtlasIds.PARTICLES, id));
        resources.prepare(ClientResources.of(manager), lookup, missing).run();
        var level = WorldEventChecks.shell(WorldEventChecks.Level.class);
        level.init();
        var effect = resources.getProvider(type).createParticle(type, level, 0, 64, 0, 0, 0, 0, RandomSource.create(196));
        effect.noClip = true;
        var field = effect.getClass().getDeclaredField("frames");
        field.setAccessible(true);
        var set = (SpriteSet) field.get(effect);
        var icon = EntityFX.class.getDeclaredField("particleIcon");
        icon.setAccessible(true);
        if (set.size() != 2 || set.first() != first || set.get(9, 10) != first || set.get(10, 10) != last
                || icon.get(effect) != first || set.get(RandomSource.create(196)) != set.get(RandomSource.create(196).nextInt(2), 1))
            throw new AssertionError("Generated particle frames");
        var restore = resources.checkpoint();
        var pack = root.resolve("particles");
        var folder = Files.createDirectories(pack.resolve("assets/example/particles"));
        Files.writeString(folder.resolve("unused.json"), "invalid and deliberately ignored");
        var file = folder.resolve("copper_spark.json");
        Files.writeString(file, """
                {"textures":["example:spark_alias","example:absent","example:spark_alias"]}
                """);
        manager.reloadResourcePack(new FolderResourcePack(pack.toFile()));
        var view = ClientResources.of(manager);
        var replacement = new AtlasSprites(view, true, Set.of());
        var alias = replacement.get(AtlasSprites.physicalName(AtlasIds.PARTICLES, ALIAS));
        var publish = resources.prepare(view, id -> replacement.get(AtlasSprites.physicalName(AtlasIds.PARTICLES, id)), missing);
        if (set.first() != first) throw new AssertionError("Published before stitch");
        // A failed R196 stitch must leave the active effect on the previously published sprites.
        var tiny = new Stitcher(1, 1, true);
        replacement.sprites().forEach(tiny::addSprite);
        try {
            tiny.doStitch();
            throw new AssertionError("Undersized atlas accepted");
        } catch (StitcherException expected) {
            if (set.size() != 2 || set.first() != first || icon.get(effect) != first)
                throw new AssertionError("Failed stitch changed live particle frames");
        }
        var retry = new Stitcher(2048, 2048, true);
        replacement.sprites().forEach(retry::addSprite);
        retry.doStitch();
        if (!retry.getStichSlots().containsAll(replacement.sprites())) throw new AssertionError("Incomplete atlas retry");
        publish.run();
        effect.onUpdate();
        if (set.size() != 3 || set.first() != alias || set.get(1, 2) != missing || set.get(2, 2) != alias
                || icon.get(effect) != alias) throw new AssertionError("Live particle rebind");
        restore.run();
        if (set.first() != first || set.size() != 2) throw new AssertionError("Particle rollback");
        for (String empty : List.of("{}", "{\"textures\":[]}")) {
            Files.writeString(file, empty);
            resources.prepare(view, lookup, missing).run();
            if (set.size() != 1 || set.first() != missing) throw new AssertionError("Empty particle description");
        }
        Files.writeString(file, "{\"textures\":[" + String.join(",", Collections.nCopies(257, "\"example:copper_spark\"")) + "]}");
        resources.prepare(view, lookup, missing).run();
        if (set.size() != 257 || set.get(256, 256) != first) throw new AssertionError("Long frame list");
        manager.reloadResources(new ArrayList<>());
        resources.prepare(ClientResources.of(manager), lookup, missing).run();
        if (set.size() != 2 || set.first() != first) throw new AssertionError("Particle overlay removal");
        var empty = new SimpleReloadableResourceManager(null);
        resources.prepare(ClientResources.of(empty), lookup, missing).run();
        if (set.size() != 0) throw new AssertionError("Stale frames after description deletion");
        restore.run();
    }
}
