package net.neoforged.neoforge.common.world;

import net.minecraft.resources.Identifier;

@FunctionalInterface
public interface BiomeModifier {
    enum Phase { BEFORE_EVERYTHING, ADD, REMOVE, MODIFY, AFTER_EVERYTHING }

    interface Builder {
        boolean inTag(Identifier tag);
        void addCarver(Identifier carver);
        void removeCarver(Identifier carver);
        void addSpawn(Identifier entity, int weight, int min, int max);
        void removeSpawn(Identifier entity);
        void addSpawnCost(Identifier entity, double charge, double energyBudget);
        void removeSpawnCost(Identifier entity);
        void addFeature(Identifier step, Identifier feature);
        void removeFeature(Identifier step, Identifier feature);
    }

    void modify(Identifier target, Phase phase, Builder builder);
}
