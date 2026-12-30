/*
 * Copyright (c) Forge Development LLC and contributors
 * SPDX-License-Identifier: LGPL-2.1-only
 */

package net.neoforged.neoforge.common.crafting;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import java.util.Optional;
import net.minecraft.network.RegistryFriendlyByteBuf;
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
                var type = NeoForgeRegistries.INGREDIENT_TYPES.byIdOrThrow(buf.readVarInt());
                if (!(type.streamCodec().decode(buf) instanceof ICustomIngredient value) || value.getType() != type)
                    throw new IllegalArgumentException("Mismatched ingredient type");
                return value;
            });

    @SuppressWarnings("unchecked")
    private static <T> void encodeCustom(RegistryFriendlyByteBuf buf, IngredientType<T> type, ICustomIngredient ingredient) {
        type.streamCodec().encode(buf, (T) ingredient);
    }

    public static StreamCodec<RegistryFriendlyByteBuf, Ingredient> streamCodec(StreamCodec<RegistryFriendlyByteBuf, Ingredient> vanillaCodec) {
        return new StreamCodec<>() {
            @Override
            public Ingredient decode(RegistryFriendlyByteBuf buf) {
                if (buf.peekVarInt() == CUSTOM_INGREDIENT_MARKER) {
                    buf.readVarInt();
                    return CUSTOM_INGREDIENT_CODEC.decode(buf).toVanilla();
                } else {
                    return vanillaCodec.decode(buf);
                }
            };

            @Override
            public void encode(RegistryFriendlyByteBuf buf, Ingredient ingredient) {
                if (ingredient.isCustom() && buf.getConnectionType().isNeoForge()) {
                    buf.writeVarInt(CUSTOM_INGREDIENT_MARKER);
                    CUSTOM_INGREDIENT_CODEC.encode(buf, ingredient.getCustomIngredient());
                } else {
                    vanillaCodec.encode(buf, ingredient);
                }
            }
        };
    }

    public static StreamCodec<RegistryFriendlyByteBuf, Optional<Ingredient>> optionalStreamCodec(StreamCodec<RegistryFriendlyByteBuf, Optional<Ingredient>> vanillaCodec) {
        return new StreamCodec<>() {
            @Override
            public Optional<Ingredient> decode(RegistryFriendlyByteBuf buf) {
                if (buf.peekVarInt() == CUSTOM_INGREDIENT_MARKER) {
                    buf.readVarInt();
                    return Optional.of(CUSTOM_INGREDIENT_CODEC.decode(buf).toVanilla());
                } else {
                    return vanillaCodec.decode(buf);
                }
            }

            @Override
            public void encode(RegistryFriendlyByteBuf buf, Optional<Ingredient> ingredient) {
                if (ingredient.isPresent() && ingredient.get().isCustom() && buf.getConnectionType().isNeoForge()) {
                    buf.writeVarInt(CUSTOM_INGREDIENT_MARKER);
                    CUSTOM_INGREDIENT_CODEC.encode(buf, ingredient.get().getCustomIngredient());
                } else {
                    vanillaCodec.encode(buf, ingredient);
                }
            }
        };
    }
}
