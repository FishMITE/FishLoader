package net.minecraft.world.item.component;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.registries.codec.RegistryCodecs;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.Block;
import net.minecraft.world.level.block.state.BlockState;

public record Tool(List<Tool.Rule> rules, float defaultMiningSpeed, int damagePerBlock, boolean canDestroyBlocksInCreative) {
    public static final Codec<Tool> CODEC = RecordCodecBuilder.create(
        i -> i.group(
                Tool.Rule.CODEC.listOf().fieldOf("rules").forGetter(Tool::rules),
                Codec.FLOAT.optionalFieldOf("default_mining_speed", 1.0F).forGetter(Tool::defaultMiningSpeed),
                Codec.intRange(0, Integer.MAX_VALUE).optionalFieldOf("damage_per_block", 1).forGetter(Tool::damagePerBlock),
                Codec.BOOL.optionalFieldOf("can_destroy_blocks_in_creative", true).forGetter(Tool::canDestroyBlocksInCreative)
            )
            .apply(i, Tool::new)
    );
    public static final StreamCodec<RegistryFriendlyByteBuf, Tool> STREAM_CODEC = StreamCodec.composite(
        ByteBufCodecs.list(Tool.Rule.STREAM_CODEC, 65535),
        Tool::rules,
        ByteBufCodecs.IO_FLOAT,
        Tool::defaultMiningSpeed,
        ByteBufCodecs.IO_VAR_INT,
        Tool::damagePerBlock,
        ByteBufCodecs.BOOL,
        Tool::canDestroyBlocksInCreative,
        Tool::new
    );

    public float getMiningSpeed(BlockState state) {
        for (Tool.Rule rule : this.rules) {
            if (rule.speed.isPresent() && state.is(rule.blocks)) {
                return rule.speed.get();
            }
        }

        return this.defaultMiningSpeed;
    }

    public boolean isCorrectForDrops(BlockState state) {
        for (Tool.Rule rule : this.rules) {
            if (rule.correctForDrops.isPresent() && state.is(rule.blocks)) {
                return rule.correctForDrops.get();
            }
        }

        return false;
    }

    public record Rule(HolderSet<Block> blocks, Optional<Float> speed, Optional<Boolean> correctForDrops) {
        public static final Codec<Tool.Rule> CODEC = RecordCodecBuilder.create(
            i -> i.group(
                    RegistryCodecs.holderSet(Registries.BLOCK).fieldOf("blocks").forGetter(Tool.Rule::blocks),
                    Codec.floatRange(Float.MIN_VALUE, Float.MAX_VALUE).optionalFieldOf("speed").forGetter(Tool.Rule::speed),
                    Codec.BOOL.optionalFieldOf("correct_for_drops").forGetter(Tool.Rule::correctForDrops)
                )
                .apply(i, Tool.Rule::new)
        );
        public static final StreamCodec<RegistryFriendlyByteBuf, Tool.Rule> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.holderSet(Registries.BLOCK),
            Tool.Rule::blocks,
            ByteBufCodecs.IO_FLOAT.apply(ByteBufCodecs::optional),
            Tool.Rule::speed,
            ByteBufCodecs.BOOL.apply(ByteBufCodecs::optional),
            Tool.Rule::correctForDrops,
            Tool.Rule::new
        );

        public static Tool.Rule minesAndDrops(HolderSet<Block> blocks, float speed) {
            return new Tool.Rule(blocks, Optional.of(speed), Optional.of(true));
        }

        public static Tool.Rule deniesDrops(HolderSet<Block> blocks) {
            return new Tool.Rule(blocks, Optional.empty(), Optional.of(false));
        }

        public static Tool.Rule overrideSpeed(HolderSet<Block> blocks, float speed) {
            return new Tool.Rule(blocks, Optional.of(speed), Optional.empty());
        }
    }
}
