package net.minecraft.world.item.component;

import com.mojang.serialization.Codec;
import com.mojang.datafixers.util.Either;
import org.moddedmite.fishloader.builtin.highway.game.serialization.SpawnSerialization;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.minecraft.resources.Identifier;
import net.minecraft.ItemStack;
import org.moddedmite.fishloader.builtin.highway.game.serialization.ItemStackSerialization;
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
            Codec.either(Codec.intRange(0, 32767), Identifier.CODEC)
                    .optionalFieldOf("subtype", Either.left(0)).forGetter(UseRemainder::savedSubtype),
            IngredientComponents.CODEC.optionalFieldOf("components", DataComponentPatch.EMPTY).forGetter(UseRemainder::persistentComponents)
    ).apply(i, UseRemainder::decode));

    private DataComponentPatch persistentComponents() {
        var saved = components;
        for (var type : components.keySet()) if (type.isTransient()) saved = saved.without(type);
        return saved;
    }

    private static boolean egg(Identifier id) {
        return ITEM.getValue(id) instanceof net.minecraft.ItemMonsterPlacer;
    }

    private Either<Integer, Identifier> savedSubtype() {
        return egg(id) ? Either.right(Identifier.parse(SpawnSerialization.entityKey(subtype))) : Either.left(subtype);
    }

    private static UseRemainder decode(Identifier id, int count, Either<Integer, Identifier> subtype,
                                       DataComponentPatch components) {
        if (egg(id) != subtype.right().isPresent())
            throw new IllegalArgumentException("Spawn egg remainder requires an entity key");
        return new UseRemainder(id, count, subtype.map(n -> n,
                key -> (int) SpawnSerialization.entitySlot(key.toString())), components);
    }

    private static final ScopedValue<Integer> DEPTH = ScopedValue.newInstance();
    private static int nextDepth() throws IOException {
        int next = DEPTH.orElse(0) + 1;
        if (next > 16) throw new IOException("Remainder nesting exceeds 16");
        return next;
    }
    public static final StreamCodec<StreamCodec.IO,UseRemainder> STREAM_CODEC = StreamCodec.of((io, value) -> {
        Identifier.STREAM_CODEC.encode(io, value.id);
        io.output().writeByte(value.count);
        if (egg(value.id)) Identifier.STREAM_CODEC.encode(io, Identifier.parse(SpawnSerialization.entityKey(value.subtype)));
        else io.output().writeShort(value.subtype);
        ScopedValue.where(DEPTH, nextDepth()).call(() -> {
            ComponentNetwork.write(io.output(), value.components);
            return null;
        });
    }, io -> {
        var id = Identifier.STREAM_CODEC.decode(io);
        int count = io.input().readUnsignedByte();
        int subtype = egg(id) ? SpawnSerialization.entitySlot(Identifier.STREAM_CODEC.decode(io).toString())
                : io.input().readUnsignedShort();
        return new UseRemainder(id, count, subtype,
                ScopedValue.where(DEPTH, nextDepth()).call(() -> ComponentNetwork.read(io.input())));
    });

    public UseRemainder {
        ItemStackSerialization.validateHeader(subtype, components);
        if (count < 1 || count > 127)
            throw new IllegalArgumentException("Invalid use remainder");
    }
    public UseRemainder(Identifier id) { this(id, 1, 0, DataComponentPatch.EMPTY); }
    public UseRemainder(ItemStack stack) {
        this(ITEM.getResourceKeyOrThrow(stack.getItem()).identifier(), stack.stackSize,
                stack.getItemSubtype(), ItemStackSerialization.payload(stack));
    }
    public ItemStack create() {
        var result = new ItemStack(ITEM.getValueOrThrow(id), count, subtype);
        result.applyComponents(components);
        if (result.stackSize > result.getMaxStackSize()) throw new IllegalArgumentException("Oversized remainder");
        return result;
    }
}
