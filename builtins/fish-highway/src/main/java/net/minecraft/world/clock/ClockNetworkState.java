package net.minecraft.world.clock;

import net.minecraft.network.codec.StreamCodec;

public record ClockNetworkState(long totalTicks, float partialTick, float rate) {
    public static final StreamCodec<StreamCodec.IO, ClockNetworkState> STREAM_CODEC = StreamCodec.ofIO((out, value) -> {
        out.writeLong(value.totalTicks);
        out.writeFloat(value.partialTick);
        out.writeFloat(value.rate);
    }, in -> new ClockNetworkState(in.readLong(), in.readFloat(), in.readFloat()));

    public ClockNetworkState {
        if (!Float.isFinite(partialTick) || !Float.isFinite(rate) || rate < 0 || partialTick < 0 || partialTick >= 1)
            throw new IllegalArgumentException("Invalid world clock state");
    }
}
