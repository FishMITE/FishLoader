package net.minecraft.world.item.component;

import com.mojang.serialization.Codec;
import net.minecraft.world.level.saveddata.maps.MapId;
import static net.minecraft.core.component.MiteDataComponents.*;
import org.moddedmite.fishloader.builtin.highway.game.serialization.SpawnSerialization;
import net.minecraft.core.component.predicates.PredicateCodecs;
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

public record UseRemainder(Identifier id, int count, DataComponentPatch components) {
    public static final Codec<UseRemainder> CODEC = Codec.withAlternative(PredicateCodecs.record(i -> i.group(
            Identifier.CODEC.fieldOf("id").forGetter(UseRemainder::id),
            Codec.intRange(1, 99).optionalFieldOf("count", 1).forGetter(UseRemainder::count),
            IngredientComponents.CODEC.optionalFieldOf("components", DataComponentPatch.EMPTY).forGetter(UseRemainder::persistentComponents)
    ).apply(i, UseRemainder::new)), Identifier.CODEC, UseRemainder::new);

    private DataComponentPatch persistentComponents() {
        var saved = components;
        for (var type : components.keySet()) if (type.isTransient()) saved = saved.without(type);
        return saved;
    }

    private static DataComponentPatch template(ItemStack stack) {
        var patch = DataComponentPatch.builder().addAll(ItemStackSerialization.payload(stack));
        int variant = stack.getItemSubtype();
        if (stack.getItem() instanceof net.minecraft.ItemMonsterPlacer)
            patch.set(SPAWN_EGG_ENTITY, Identifier.parse(SpawnSerialization.entityKey(variant)));
        else if (variant != 0) {
            if (stack.getItem() instanceof net.minecraft.ItemMap) patch.set(DataComponents.MAP_ID, new MapId(variant));
            else patch.set(SUBTYPE, variant);
        }
        return patch.build();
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
        ScopedValue.where(DEPTH, nextDepth()).call(() -> {
            ComponentNetwork.write(io.output(), value.components);
            return null;
        });
    }, io -> {
        var id = Identifier.STREAM_CODEC.decode(io);
        int count = io.input().readUnsignedByte();
        return new UseRemainder(id, count,
                ScopedValue.where(DEPTH, nextDepth()).call(() -> ComponentNetwork.read(io.input())));
    });

    public UseRemainder {
        if (count < 1 || count > 99)
            throw new IllegalArgumentException("Invalid use remainder");
    }
    public UseRemainder(Identifier id) { this(id, 1, DataComponentPatch.EMPTY); }
    public UseRemainder(ItemStack stack) {
        this(ITEM.getResourceKeyOrThrow(stack.getItem()).identifier(), stack.stackSize,
                template(stack));
    }
    public ItemStack create() {
        var item = ITEM.getValueOrThrow(id);
        var entity = components.get(SPAWN_EGG_ENTITY);
        if (entity != null && (entity.isEmpty() || components.isPatched(SUBTYPE))
                || (item instanceof net.minecraft.ItemMonsterPlacer) != (entity != null))
            throw new IllegalArgumentException("Spawn egg remainder requires an entity key");
        int variant = entity == null ? 0 : SpawnSerialization.entitySlot(entity.orElseThrow().toString());
        var result = new ItemStack(item, count, variant);
        result.applyComponents(components.without(SPAWN_EGG_ENTITY));
        if (result.stackSize > result.getMaxStackSize()) throw new IllegalArgumentException("Oversized remainder");
        return result;
    }
}
