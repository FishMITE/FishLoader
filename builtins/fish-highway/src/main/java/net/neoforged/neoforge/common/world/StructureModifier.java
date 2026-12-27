package net.neoforged.neoforge.common.world;

import net.minecraft.resources.Identifier;

@FunctionalInterface
public interface StructureModifier {
    enum Phase { BEFORE_EVERYTHING, ADD, REMOVE, MODIFY, AFTER_EVERYTHING }

    interface Builder {
        boolean inTag(Identifier tag);
        void addSpawn(Identifier entity, int weight, int min, int max, boolean whole);
        void clearSpawns(String category);
        void addSpawn(Identifier entity, int weight, int min, int max);
        void removeSpawn(Identifier entity);
        void clearSpawns();
    }

    void modify(Identifier target, Phase phase, Builder builder);
}
