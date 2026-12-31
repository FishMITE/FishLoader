package net.minecraft.world.level.levelgen.data;

import com.google.gson.JsonElement;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.minecraft.resources.Identifier;

/** Strongly-typed bidirectional Codec data model for {@code fish/worldgen/template}. */
public record FishTemplateData(List<BlockEntry> blocks, List<ConnectorEntry> connectors) {
    public record BlockEntry(int x, int y, int z, BlockStateData state) {
        public BlockEntry { Objects.requireNonNull(state, "state"); }

        public static final Codec<BlockEntry> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.fieldOf("x").forGetter(BlockEntry::x),
                Codec.INT.fieldOf("y").forGetter(BlockEntry::y),
                Codec.INT.fieldOf("z").forGetter(BlockEntry::z),
                BlockStateData.CODEC.fieldOf("state").forGetter(BlockEntry::state)
        ).apply(i, BlockEntry::new));
    }

    public record ConnectorEntry(int x, int y, int z, int face, String name,
                                 Optional<String> target, Optional<Identifier> pool) {
        public ConnectorEntry {
            Objects.requireNonNull(name, "name");
            Objects.requireNonNull(target, "target");
            Objects.requireNonNull(pool, "pool");
        }

        public static final Codec<ConnectorEntry> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.fieldOf("x").forGetter(ConnectorEntry::x),
                Codec.INT.fieldOf("y").forGetter(ConnectorEntry::y),
                Codec.INT.fieldOf("z").forGetter(ConnectorEntry::z),
                Codec.INT.fieldOf("face").forGetter(ConnectorEntry::face),
                Codec.STRING.fieldOf("name").forGetter(ConnectorEntry::name),
                Codec.STRING.optionalFieldOf("target").forGetter(ConnectorEntry::target),
                Identifier.CODEC.optionalFieldOf("pool").forGetter(ConnectorEntry::pool)
        ).apply(i, ConnectorEntry::new));
    }

    public FishTemplateData {
        blocks = List.copyOf(blocks);
        connectors = List.copyOf(connectors);
    }

    public static final Codec<FishTemplateData> CODEC = RecordCodecBuilder.create(i -> i.group(
            BlockEntry.CODEC.listOf().fieldOf("blocks").forGetter(FishTemplateData::blocks),
            ConnectorEntry.CODEC.listOf().optionalFieldOf("connectors", List.of()).forGetter(FishTemplateData::connectors)
    ).apply(i, FishTemplateData::new));

    public JsonElement toJson() {
        return CODEC.encodeStart(JsonOps.INSTANCE, this).getOrThrow(IllegalArgumentException::new);
    }

    public static Builder builder() { return new Builder(); }

    public static final class Builder {
        private final List<BlockEntry> blocks = new ArrayList<>();
        private final List<ConnectorEntry> connectors = new ArrayList<>();

        public Builder block(int x, int y, int z, BlockStateData state) {
            blocks.add(new BlockEntry(x, y, z, state));
            return this;
        }
        public Builder block(int x, int y, int z, Identifier state) {
            return block(x, y, z, BlockStateData.of(state));
        }
        public Builder block(int x, int y, int z, String state) {
            return block(x, y, z, BlockStateData.of(state));
        }
        public Builder connector(int x, int y, int z, int face, String name) {
            connectors.add(new ConnectorEntry(x, y, z, face, name, Optional.empty(), Optional.empty()));
            return this;
        }
        public Builder connector(int x, int y, int z, int face, String name, String target, Identifier pool) {
            connectors.add(new ConnectorEntry(x, y, z, face, name, Optional.of(target), Optional.of(pool)));
            return this;
        }
        public FishTemplateData build() { return new FishTemplateData(blocks, connectors); }
    }
}
