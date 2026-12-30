/*
 * Copyright (c) Forge Development LLC and contributors
 * SPDX-License-Identifier: LGPL-2.1-only
 */

package net.neoforged.neoforge.common.crafting;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.util.Optional;
import java.util.function.Function;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.crafting.Ingredient;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

public class IngredientCodecs {
    public static Codec<Ingredient> codec(Codec<Ingredient> vanillaCodec) {
        var customIngredientCodec = NeoForgeRegistries.INGREDIENT_TYPES.byNameCodec().<ICustomIngredient>dispatch(
                "neoforge:ingredient_type", ICustomIngredient::getType, IngredientCodecs::codecFor);
        return Codec.xor(customIngredientCodec, vanillaCodec)
                .xmap(
                        either -> either.map(ICustomIngredient::toVanilla, i -> i),
                        ingredient -> {
                            if (ingredient.isCustom()) {
                                return Either.left(ingredient.getCustomIngredient());
                            } else {
                                return Either.right(ingredient);
                            }
                        });
    }

    private static final int CUSTOM_INGREDIENT_MARKER = -1000;
    @SuppressWarnings("unchecked")
    private static com.mojang.serialization.MapCodec<ICustomIngredient> codecFor(IngredientType<?> type) {
        return ((com.mojang.serialization.MapCodec<ICustomIngredient>) type.codec()).validate(value ->
                value.getType() == type ? com.mojang.serialization.DataResult.success(value)
                        : com.mojang.serialization.DataResult.error(() -> "Mismatched ingredient type"));
    }

    private static final StreamCodec<RegistryFriendlyByteBuf, ICustomIngredient> CUSTOM_INGREDIENT_CODEC = StreamCodec.of(
            (buf, ingredient) -> {
                var type = ingredient.getType();
                buf.writeVarInt(NeoForgeRegistries.INGREDIENT_TYPES.getIdOrThrow(type));
                encodeCustom(buf, type, ingredient);
            }, buf -> {
                int id = buf.readVarInt();
                var type = NeoForgeRegistries.INGREDIENT_TYPES.byId(id);
                if (type == null) throw new IOException("Unknown ingredient type: " + id);
                if (!(type.streamCodec().decode(buf) instanceof ICustomIngredient value) || value.getType() != type)
                    throw new IOException("Mismatched ingredient type");
                return value;
            });

    @SuppressWarnings("unchecked")
    private static <T> void encodeCustom(RegistryFriendlyByteBuf buf, IngredientType<T> type, ICustomIngredient ingredient) throws IOException {
        type.streamCodec().encode(buf, (T) ingredient);
    }

    // Forward-only DataInput has no reader index. Replay only the consumed prefix in this case.
    private static RegistryFriendlyByteBuf replayHeader(RegistryFriendlyByteBuf source, int header) throws IOException {
        var bytes = new ByteArrayOutputStream(5);
        ByteBufCodecs.writeVarInt(new DataOutputStream(bytes), header);
        var prefix = new ByteArrayInputStream(bytes.toByteArray());
        var input = new InputStream() {
            @Override
            public int read() throws IOException {
                int next = prefix.read();
                if (next >= 0) return next;
                try {
                    return source.readUnsignedByte();
                } catch (EOFException end) {
                    return -1;
                }
            }
        };
        return new RegistryFriendlyByteBuf(new DataInputStream(input), source.registryAccess(), source.getConnectionType());
    }

    public static StreamCodec<RegistryFriendlyByteBuf, Ingredient> streamCodec(
            StreamCodec<RegistryFriendlyByteBuf, Ingredient> vanillaCodec) {
        return withCustomIngredients(vanillaCodec, Function.identity(), Function.identity());
    }

    public static StreamCodec<RegistryFriendlyByteBuf, Optional<Ingredient>> optionalStreamCodec(
            StreamCodec<RegistryFriendlyByteBuf, Optional<Ingredient>> vanillaCodec) {
        return withCustomIngredients(vanillaCodec, Optional::of, value -> value.orElse(null));
    }

    private static <T> StreamCodec<RegistryFriendlyByteBuf, T> withCustomIngredients(
            StreamCodec<RegistryFriendlyByteBuf, T> vanillaCodec,
            Function<Ingredient, T> wrap, Function<T, Ingredient> unwrap) {
        return RegistryFriendlyByteBuf.nested(StreamCodec.of((buf, value) -> {
            var ingredient = unwrap.apply(value);
            if (ingredient != null && ingredient.isCustom() && buf.getConnectionType().isNeoForge()) {
                buf.writeVarInt(CUSTOM_INGREDIENT_MARKER);
                CUSTOM_INGREDIENT_CODEC.encode(buf, ingredient.getCustomIngredient());
            } else {
                vanillaCodec.encode(buf, value);
            }
        }, buf -> {
            // Match 26.4's reader-index probe on packet streams, preserving the original nesting guard.
            var input = buf.input() instanceof InputStream stream && stream.markSupported() ? stream : null;
            if (input != null) input.mark(5);
            int header = buf.readVarInt();
            if (header == CUSTOM_INGREDIENT_MARKER) return wrap.apply(CUSTOM_INGREDIENT_CODEC.decode(buf).toVanilla());
            if (input == null) return vanillaCodec.decode(replayHeader(buf, header));
            input.reset();
            return vanillaCodec.decode(buf);
        }));
    }
}
