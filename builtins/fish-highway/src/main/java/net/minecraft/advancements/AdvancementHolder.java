package net.minecraft.advancements;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.worldgen.BootstrapContext;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;

import net.neoforged.neoforge.common.extensions.AdvancementHolderExtension;

public record AdvancementHolder(Identifier id, Advancement value) implements AdvancementHolderExtension {


    public static AdvancementHolder wrap(Holder.Reference<Advancement> holder) {
        return new AdvancementHolder(holder.key().identifier(), holder.value());
    }

    public void register(BootstrapContext<Advancement> output) {
        output.register(ResourceKey.create(Registries.ADVANCEMENT, this.id), this.value);
    }

    @Override
    public boolean equals(Object obj) {
        return this == obj ? true : obj instanceof AdvancementHolder holder && this.id.equals(holder.id);
    }

    @Override
    public int hashCode() {
        return this.id.hashCode();
    }

    @Override
    public String toString() {
        return this.id.toString();
    }
}
