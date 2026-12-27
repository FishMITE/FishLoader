package net.neoforged.neoforge.common.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.common.RegisterModifierTypesEvent;
import net.neoforged.neoforge.common.world.BiomeModifiers.*;
import static net.neoforged.neoforge.common.world.BiomeModifiers.many;

public final class StructureModifiers {
    private StructureModifiers() {}

    public record AddSpawnsStructureModifier(List<Target> structures, List<Spawn> spawners, String boundingBox)
            implements StructureModifier {
        public AddSpawnsStructureModifier {
            structures = List.copyOf(structures);
            spawners = List.copyOf(spawners);
            if (!Set.of("piece","full").contains(boundingBox)) throw new IllegalArgumentException("Invalid bounding_box");
        }
        public void modify(Identifier id, Phase phase, Builder out) {
            if (phase == Phase.ADD && matches(structures,id,out))
                for (var spawn : spawners)
                    out.addSpawn(spawn.type(),spawn.weight(),spawn.min(),spawn.max(),boundingBox.equals("full"));
        }
    }

    public record RemoveSpawnsStructureModifier(List<Target> structures, List<Identifier> entityTypes)
            implements StructureModifier {
        public RemoveSpawnsStructureModifier {
            structures = List.copyOf(structures);
            entityTypes = List.copyOf(entityTypes);
        }
        public void modify(Identifier id, Phase phase, Builder out) {
            if (phase == Phase.REMOVE && matches(structures,id,out)) entityTypes.forEach(out::removeSpawn);
        }
    }

    public record ClearSpawnsStructureModifier(List<Target> structures, List<String> categories)
            implements StructureModifier {
        public ClearSpawnsStructureModifier {
            structures = List.copyOf(structures);
            categories = List.copyOf(categories);
            for (var name : categories)
                if (!Set.of("monster","creature","ambient","water_creature").contains(name))
                    throw new IllegalArgumentException("Unsupported R196 category " + name);
        }
        public void modify(Identifier id, Phase phase, Builder out) {
            if (phase == Phase.REMOVE && matches(structures,id,out)) categories.forEach(out::clearSpawns);
        }
    }

    private static boolean matches(List<Target> targets, Identifier id, StructureModifier.Builder builder) {
        return targets.stream().anyMatch(t -> t.tag() ? builder.inTag(t.id()) : id.equals(t.id()));
    }

    public static void register(RegisterModifierTypesEvent event) {
        var targets = many(Target.CODEC).fieldOf("structures");
        event.registerStructure(Identifier.parse("neoforge:add_spawns"),
                RecordCodecBuilder.<AddSpawnsStructureModifier>mapCodec(i -> i.group(
                        targets.forGetter(AddSpawnsStructureModifier::structures),
                        many(Spawn.CODEC).fieldOf("spawners").forGetter(AddSpawnsStructureModifier::spawners),
                        Codec.STRING.optionalFieldOf("bounding_box","piece").forGetter(AddSpawnsStructureModifier::boundingBox)
                ).apply(i, AddSpawnsStructureModifier::new)));
        event.registerStructure(Identifier.parse("neoforge:remove_spawns"),
                RecordCodecBuilder.<RemoveSpawnsStructureModifier>mapCodec(i -> i.group(
                        targets.forGetter(RemoveSpawnsStructureModifier::structures),
                        many(Identifier.CODEC).fieldOf("entity_types").forGetter(RemoveSpawnsStructureModifier::entityTypes)
                ).apply(i, RemoveSpawnsStructureModifier::new)));
        event.registerStructure(Identifier.parse("neoforge:clear_spawns"),
                RecordCodecBuilder.<ClearSpawnsStructureModifier>mapCodec(i -> i.group(
                        targets.forGetter(ClearSpawnsStructureModifier::structures),
                        many(Codec.STRING).optionalFieldOf("categories",List.of("monster","creature","ambient","water_creature"))
                                .forGetter(ClearSpawnsStructureModifier::categories)
                ).apply(i, ClearSpawnsStructureModifier::new)));
    }
}
