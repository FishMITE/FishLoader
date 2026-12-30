package net.minecraft.world.item.crafting;

import com.mojang.serialization.Codec;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.StringRepresentable;

public enum CraftingBookCategory implements StringRepresentable {
    BUILDING("building", 0),
    REDSTONE("redstone", 1),
    EQUIPMENT("equipment", 2),
    MISC("misc", 3);

    public static final Codec<CraftingBookCategory> CODEC = StringRepresentable.fromEnum(CraftingBookCategory::values);
    public static final StreamCodec<StreamCodec.IO, CraftingBookCategory> STREAM_CODEC = ByteBufCodecs.idMapper(id -> id >= 0 && id < values().length ? values()[id] : BUILDING, CraftingBookCategory::id);
    private final String name;
    private final int id;

    CraftingBookCategory(String name, int id) {
        this.name = name;
        this.id = id;
    }

    @Override
    public String getSerializedName() {
        return this.name;
    }

    private int id() {
        return this.id;
    }
}
