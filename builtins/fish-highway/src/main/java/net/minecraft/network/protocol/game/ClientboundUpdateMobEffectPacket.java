package net.minecraft.network.protocol.game;

import java.io.*;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.VarInt;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;

/** Immutable visible layer. The legacy tracker and the in-process connection share the same snapshot. */
public record ClientboundUpdateMobEffectPacket(int entityId, Holder<MobEffect> effect,
        int amplifier, int duration, int flags) {
    public interface Access {
        ClientboundUpdateMobEffectPacket highway$update();
        void highway$startBlending();
    }

    public ClientboundUpdateMobEffectPacket(int entityId, MobEffectInstance value, boolean blend) {
        this(entityId, value.getEffect(), value.getAmplifier(), value.getDuration(),
                (value.isAmbient() ? 1 : 0) | (value.isVisible() ? 2 : 0) | (value.showIcon() ? 4 : 0) | (blend ? 8 : 0));
    }

    public MobEffectInstance instance() {
        return new MobEffectInstance(effect, duration, amplifier, (flags & 1) != 0, (flags & 2) != 0, (flags & 4) != 0);
    }
    public boolean shouldBlend() { return (flags & 8) != 0; }
    public int slot() { return BuiltInRegistries.MOB_EFFECT.getId(effect.value()); }
    public int size() {
        return VarInt.getByteSize(entityId) + VarInt.getByteSize(slot()) + VarInt.getByteSize(amplifier)
                + VarInt.getByteSize(duration) + 1;
    }
    public void write(DataOutput out) throws IOException {
        VarInt.write(out, entityId);
        VarInt.write(out, slot());
        VarInt.write(out, amplifier);
        VarInt.write(out, duration);
        out.writeByte(flags);
    }
    public static ClientboundUpdateMobEffectPacket read(DataInput in) throws IOException {
        int entity = VarInt.read(in);
        var registry = BuiltInRegistries.MOB_EFFECT;
        var type = registry.byId(VarInt.read(in));
        int amp = VarInt.read(in), ticks = VarInt.read(in), flags = in.readUnsignedByte();
        if (type == null || amp < 0 || amp > 255 || ticks < -1 || flags > 15)
            throw new IOException("Invalid entity effect update");
        return new ClientboundUpdateMobEffectPacket(entity, registry.wrapAsHolder(type), amp, ticks, flags);
    }
}
