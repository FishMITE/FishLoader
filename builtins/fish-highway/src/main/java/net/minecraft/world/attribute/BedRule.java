package net.minecraft.world.attribute;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;
import com.mojang.serialization.Dynamic;
import net.minecraft.util.StringRepresentable;
import net.minecraft.World;

public record BedRule(BedRule.Rule canSleep, BedRule.Rule canSetSpawn, boolean destroyOnUse, boolean destroyOnLeave, Optional<Dynamic<?>> errorMessage) {
    public static final BedRule CAN_SLEEP_WHEN_DARK = new BedRule(
        BedRule.Rule.WHEN_DARK, BedRule.Rule.ALWAYS, false, false, Optional.of(noSleepMessage())
    );
    public static final BedRule DESTROY_ON_USE = new BedRule(BedRule.Rule.NEVER, BedRule.Rule.NEVER, true, false, Optional.empty());
    public static final BedRule DESTROY_ON_LEAVE = new BedRule(
        BedRule.Rule.WHEN_DARK, BedRule.Rule.NEVER, false, true, Optional.of(noSleepMessage())
    );
    public static final Codec<BedRule> CODEC = RecordCodecBuilder.create(
        i -> i.group(
                BedRule.Rule.CODEC.fieldOf("can_sleep").forGetter(BedRule::canSleep),
                BedRule.Rule.CODEC.fieldOf("can_set_spawn").forGetter(BedRule::canSetSpawn),
                Codec.BOOL.optionalFieldOf("destroy_on_use", false).forGetter(BedRule::destroyOnUse),
                Codec.BOOL.optionalFieldOf("destroy_on_leave", false).forGetter(BedRule::destroyOnLeave),
                Codec.PASSTHROUGH.optionalFieldOf("error_message").forGetter(BedRule::errorMessage)
            )
            .apply(i, BedRule::new)
    );

    public boolean canSleep(World level) {
        return this.canSleep.test(level);
    }

    public boolean canSetSpawn(World level) {
        return this.canSetSpawn.test(level);
    }

    // R196 lacks the modern component codec. Preserve the complete JSON component on round trips.
    private static Dynamic<?> noSleepMessage() {
        var message = new com.google.gson.JsonObject();
        message.addProperty("translate", "block.minecraft.bed.no_sleep");
        return new Dynamic<>(com.mojang.serialization.JsonOps.INSTANCE, message);
    }

    public enum Rule implements StringRepresentable {
        ALWAYS("always"),
        WHEN_DARK("when_dark"),
        NEVER("never");

        public static final Codec<BedRule.Rule> CODEC = StringRepresentable.fromEnum(BedRule.Rule::values);
        private final String name;

        Rule(String name) {
            this.name = name;
        }

        public boolean test(World level) {
            return switch (this) {
                case ALWAYS -> true;
                case WHEN_DARK -> !level.isDaytime();
                case NEVER -> false;
            };
        }

        @Override
        public String getSerializedName() {
            return this.name;
        }
    }
}
