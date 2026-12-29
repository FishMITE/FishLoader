package net.minecraft.world.item.component;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import net.minecraft.Block;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;

/** Empty block lists retain the item's native effective targets. */
public record Tool(List<Identifier> blocks, float speed, int damagePerBlock) {
    public Tool {
        blocks = List.copyOf(blocks);
        if (blocks.size() > 1024 || !Float.isFinite(speed) || speed < 1 || damagePerBlock < -1)
            throw new IllegalArgumentException("Invalid tool properties");
    }

    public boolean matches(Block block) {
        var key = BuiltInRegistries.BLOCK.getKey(block);
        return key != null && blocks.contains(key);
    }

    public static final Codec<Tool> CODEC = RecordCodecBuilder.create(i -> i.group(
            Identifier.CODEC.listOf(0, 1024).fieldOf("blocks").forGetter(Tool::blocks),
            Codec.floatRange(1, Float.MAX_VALUE).fieldOf("speed").forGetter(Tool::speed),
            Codec.intRange(-1, Integer.MAX_VALUE).fieldOf("damage_per_block").forGetter(Tool::damagePerBlock)
    ).apply(i, Tool::new));
    public static final StreamCodec<StreamCodec.IO, Tool> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.list(Identifier.STREAM_CODEC, 1024), Tool::blocks,
            ByteBufCodecs.INT.map(Float::intBitsToFloat, Float::floatToIntBits), Tool::speed,
            ByteBufCodecs.INT, Tool::damagePerBlock, Tool::new);
}
