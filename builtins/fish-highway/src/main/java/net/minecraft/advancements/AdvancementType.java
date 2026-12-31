package net.minecraft.advancements;

import com.mojang.serialization.Codec;
import net.minecraft.network.chat.Component;
import net.minecraft.util.StringRepresentable;

public enum AdvancementType implements StringRepresentable {
    TASK, CHALLENGE, GOAL;

    public static final Codec<AdvancementType> CODEC = StringRepresentable.fromEnum(AdvancementType::values);
    public String getSerializedName() { return name().toLowerCase(java.util.Locale.ROOT); }
    public net.minecraft.ChatFormatting getChatColor() {
        return this == CHALLENGE ? net.minecraft.ChatFormatting.DARK_PURPLE : net.minecraft.ChatFormatting.GREEN;
    }

    public net.minecraft.network.chat.MutableComponent createAnnouncement(AdvancementHolder holder, net.minecraft.ServerPlayer player) {
        return Component.translatable("chat.type.advancement." + getSerializedName(),
                Component.literal(player.getEntityName()), Advancement.name(holder));
    }

    public Component getDisplayName() { return Component.translatable("advancements.toast." + getSerializedName()); }
}
