package net.minecraft.world.level.storage.loot.parameters;

import net.minecraft.resources.Identifier;

public record LootContextParam<T>(Identifier name) {
    @Override public String toString() { return "<parameter " + name + ">"; }
}
