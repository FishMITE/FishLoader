package net.minecraft.world.level.storage.loot.functions;

import net.minecraft.util.context.ContextKey;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.minecraft.core.component.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.ItemStack;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.storage.loot.*;
import net.minecraft.world.level.storage.loot.parameters.*;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;

public final class CopyComponentsFunction extends LootItemConditionalFunction {
    public enum Source {
        BLOCK_ENTITY("block_entity"),
        THIS("this"),
        ATTACKING_ENTITY("attacking_entity"),
        LAST_DAMAGE_PLAYER("last_damage_player");

        private final String name;
        public static final Codec<Source> CODEC = Codec.STRING.comapFlatMap(s -> {
            for (var v : values()) if (v.name.equals(s)) return DataResult.success(v);
            return DataResult.error(() -> "Unknown copy_components source: " + s);
        }, s -> s.name);

        Source(String name) { this.name = name; }
        public ContextKey<?> param() {
            return switch (this) {
                case BLOCK_ENTITY -> LootContextParams.BLOCK_ENTITY;
                case THIS -> LootContextParams.THIS_ENTITY;
                case ATTACKING_ENTITY -> LootContextParams.ATTACKING_ENTITY;
                case LAST_DAMAGE_PLAYER -> LootContextParams.LAST_DAMAGE_PLAYER;
            };
        }
    }

    public static final MapCodec<CopyComponentsFunction> CODEC = RecordCodecBuilder.mapCodec(i -> commonFields(i).and(i.group(
            Source.CODEC.fieldOf("source").forGetter(f -> f.source),
            Identifier.CODEC.listOf().optionalFieldOf("include").forGetter(f -> f.include),
            Identifier.CODEC.listOf().optionalFieldOf("exclude").forGetter(f -> f.exclude)
    )).apply(i, CopyComponentsFunction::new));

    private final Source source;
    private final Optional<List<Identifier>> include;
    private final Optional<List<Identifier>> exclude;

    private CopyComponentsFunction(List<LootItemCondition> conditions, Source source,
                                   Optional<List<Identifier>> include, Optional<List<Identifier>> exclude) {
        super(conditions);
        this.source = source;
        this.include = include.map(List::copyOf);
        this.exclude = exclude.map(List::copyOf);
    }

    public static LootItemConditionalFunction.Builder<?> copyComponents(Source source,
                                                                        Optional<List<Identifier>> include,
                                                                        Optional<List<Identifier>> exclude) {
        return simpleBuilder(c -> new CopyComponentsFunction(c, source, include, exclude));
    }

    @Override
    protected ItemStack run(ItemStack stack, LootContext context) {
        return Runtime.run(stack, context, source, include, exclude);
    }

    private static final class Runtime {
        static ItemStack run(ItemStack stack, LootContext context, Source source,
                             Optional<List<Identifier>> include, Optional<List<Identifier>> exclude) {
            if (stack == null) return null;
            Object raw = context.getOptionalParameter(source.param());
            if (!(raw instanceof DataComponentHolder holder)) return stack;
            var map = holder.getComponents();
            var patch = DataComponentPatch.builder();
            for (var entry : map) {
                if (!entry.type().transfersToBlock()) continue;
                // A native inventory is moved only at the final delivery boundary.
                if (raw instanceof net.minecraft.TileEntity && entry.type() == DataComponents.CONTAINER
                        && context.getOptionalParameter(LootContextParams.BLOCK_BREAK_INFO) != null) continue;
                var id = BuiltInRegistries.DATA_COMPONENT_TYPE.getKey(entry.type());
                if (id == null) continue;
                if (include.isPresent() && !include.get().contains(id)) continue;
                if (exclude.isPresent() && exclude.get().contains(id)) continue;
                add(patch, entry);
            }
            ((MutableDataComponentHolder) stack).applyComponents(patch.build());
            return stack;
        }

        private static <T> void add(DataComponentPatch.Builder patch, TypedDataComponent<T> entry) {
            patch.set(entry.type(), entry.value());
        }
    }

    @Override public Set<ContextKey<?>> getReferencedContextParams() { return Set.of(source.param()); }
    @Override public LootItemFunctionType<CopyComponentsFunction> getType() { return LootRegistries.COPY_COMPONENTS; }
}
