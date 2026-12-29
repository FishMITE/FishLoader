package net.minecraft.world.item.component;

import com.mojang.serialization.Codec;
import net.minecraft.ItemStack;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.codec.*;
import net.minecraft.resources.Identifier;
import java.util.List;

public record Repairable(List<Identifier> items) {
    public Repairable {
        items = List.copyOf(items);
        if (items.size() > 256) throw new IllegalArgumentException("Too many repair materials");
    }
    public static final Codec<Repairable> CODEC = Identifier.CODEC.listOf(0, 256)
            .xmap(Repairable::new, Repairable::items).fieldOf("items").codec();
    public static final StreamCodec<StreamCodec.IO, Repairable> STREAM_CODEC =
            ByteBufCodecs.list(Identifier.STREAM_CODEC, 256).map(Repairable::new, Repairable::items);

    public boolean matches(ItemStack stack) {
        return stack != null && items.contains(BuiltInRegistries.ITEM.getKey(stack.getItem()));
    }
}
