package net.minecraft.world.item.component;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.minecraft.resources.Identifier;
import net.minecraft.ItemStack;
import java.io.IOException;
import net.minecraft.network.codec.StreamCodec;
import org.moddedmite.fishloader.builtin.highway.game.network.ComponentNetwork;
import net.minecraft.core.component.*;
import net.neoforged.neoforge.common.crafting.IngredientComponents;
import static net.minecraft.core.registries.BuiltInRegistries.ITEM;

public record UseRemainder(Identifier id, int count, int subtype, DataComponentPatch components) {
    public static final Codec<UseRemainder> CODEC = RecordCodecBuilder.create(i -> i.group(
            Identifier.CODEC.fieldOf("id").forGetter(UseRemainder::id),
            Codec.intRange(1, 127).optionalFieldOf("count", 1).forGetter(UseRemainder::count),
            Codec.intRange(0, 32767).optionalFieldOf("subtype", 0).forGetter(UseRemainder::subtype),
            IngredientComponents.CODEC.optionalFieldOf("components", DataComponentPatch.EMPTY).forGetter(UseRemainder::components)
    ).apply(i, UseRemainder::new));

    private static final ScopedValue<Integer> DEPTH = ScopedValue.newInstance();
    private static int nextDepth() throws IOException {
        int next = DEPTH.orElse(0) + 1;
        if (next > 16) throw new IOException("Remainder nesting exceeds 16");
        return next;
    }
    public static final StreamCodec<StreamCodec.IO,UseRemainder> STREAM_CODEC = StreamCodec.of((io, value) -> {
        Identifier.STREAM_CODEC.encode(io, value.id);
        io.output().writeByte(value.count);
        io.output().writeShort(value.subtype);
        ScopedValue.where(DEPTH, nextDepth()).call(() -> {
            ComponentNetwork.write(io.output(), value.components);
            return null;
        });
    }, io -> new UseRemainder(Identifier.STREAM_CODEC.decode(io), io.input().readUnsignedByte(),
            io.input().readUnsignedShort(), ScopedValue.where(DEPTH, nextDepth()).call(() -> ComponentNetwork.read(io.input()))));

    public UseRemainder {
        if (count < 1 || count > 127 || subtype < 0 || subtype > 32767 || components.isPatched(MiteDataComponents.SUBTYPE))
            throw new IllegalArgumentException("Invalid use remainder");
    }
    public UseRemainder(Identifier id) { this(id, 1, 0, DataComponentPatch.EMPTY); }
    public UseRemainder(ItemStack stack) {
        this(ITEM.getResourceKeyOrThrow(stack.getItem()).identifier(), stack.stackSize,
                stack.getItemSubtype(), stack.getComponentsPatch().without(MiteDataComponents.SUBTYPE));
    }
    public ItemStack create() {
        var result = new ItemStack(ITEM.getValueOrThrow(id), count, subtype);
        result.applyComponents(components);
        if (result.stackSize > result.getMaxStackSize()) throw new IllegalArgumentException("Oversized remainder");
        return result;
    }
}
