package net.minecraft.world.effect;

import com.google.common.collect.ComparisonChain;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;
import java.util.function.IntUnaryOperator;
import net.minecraft.*;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/** The native map stores these instances directly. Duration and amplifier live in PotionEffect. */
public class MobEffectInstance extends PotionEffect implements Comparable<MobEffectInstance> {
    public static MobEffectInstance fromNative(PotionEffect value) {
        if (value instanceof MobEffectInstance instance) return instance;
        var registry = BuiltInRegistries.MOB_EFFECT;
        var effect = registry.wrapAsHolder(registry.byId(value.getPotionID()));
        var instance = new MobEffectInstance(effect, value.getDuration(), value.getAmplifier(), value.getIsAmbient(), true);
        instance.setPotionDurationMax(value.getIsPotionDurationMax());
        return instance;
    }

    @Override public boolean getIsPotionDurationMax() { return isInfiniteDuration() || super.getIsPotionDurationMax(); }
    @Override public boolean getIsAmbient() { return ambient; }
    @Override public void combine(PotionEffect other) { update(fromNative(other)); }

    public static final int INFINITE_DURATION = -1;
    public static final int MIN_AMPLIFIER = 0;
    public static final int MAX_AMPLIFIER = 255;
    public static final Codec<MobEffectInstance> CODEC = RecordCodecBuilder.create(
        i -> i.group(
                MobEffect.CODEC.fieldOf("id").forGetter(MobEffectInstance::getEffect),
                MobEffectInstance.Details.MAP_CODEC.forGetter(MobEffectInstance::asDetails)
            )
            .apply(i, MobEffectInstance::new)
    );
    public static final StreamCodec<RegistryFriendlyByteBuf, MobEffectInstance> STREAM_CODEC = StreamCodec.composite(
        MobEffect.STREAM_CODEC, MobEffectInstance::getEffect, MobEffectInstance.Details.STREAM_CODEC, MobEffectInstance::asDetails, MobEffectInstance::new
    );
    private final Holder<MobEffect> effect;
    private boolean ambient;
    private boolean visible;
    private boolean showIcon;
    private MobEffectInstance hiddenEffect;
    private final MobEffectInstance.BlendState blendState = new MobEffectInstance.BlendState();

    public MobEffectInstance(Holder<MobEffect> effect) {
        this(effect, 0, 0);
    }

    public MobEffectInstance(Holder<MobEffect> effect, int duration) {
        this(effect, duration, 0);
    }

    public MobEffectInstance(Holder<MobEffect> effect, int duration, int amplifier) {
        this(effect, duration, amplifier, false, true);
    }

    public MobEffectInstance(Holder<MobEffect> effect, int duration, int amplifier, boolean ambient, boolean visible) {
        this(effect, duration, amplifier, ambient, visible, visible);
    }

    public MobEffectInstance(Holder<MobEffect> effect, int duration, int amplifier, boolean ambient, boolean visible, boolean showIcon) {
        this(effect, duration, amplifier, ambient, visible, showIcon, null);
    }

    public MobEffectInstance(
        Holder<MobEffect> effect, int duration, int amplifier, boolean ambient, boolean visible, boolean showIcon, MobEffectInstance hiddenEffect
    ) {
        super(BuiltInRegistries.MOB_EFFECT.getId(effect.value()), duration, Math.clamp(amplifier, 0, 255), ambient);
        if (getPotionID() < 0) throw new IllegalArgumentException("Unregistered mob effect");
        this.effect = effect;
        this.ambient = ambient;
        this.visible = visible;
        this.showIcon = showIcon;
        this.hiddenEffect = hiddenEffect;
    }

    public MobEffectInstance(MobEffectInstance copy) {
        this(copy.effect, copy.getDuration(), copy.getAmplifier(), copy.ambient, copy.visible, copy.showIcon);
    }

    private MobEffectInstance(Holder<MobEffect> effect, MobEffectInstance.Details details) {
        this(
            effect,
            details.duration(),
            details.amplifier(),
            details.ambient(),
            details.showParticles(),
            details.showIcon(),
            details.hiddenEffect().map(hidden -> new MobEffectInstance(effect, hidden)).orElse(null)
        );
    }

    private MobEffectInstance.Details asDetails() {
        return new MobEffectInstance.Details(
            this.getAmplifier(),
            this.getDuration(),
            this.isAmbient(),
            this.isVisible(),
            this.showIcon(),
            Optional.ofNullable(this.hiddenEffect).map(MobEffectInstance::asDetails)
        );
    }

    public float getBlendFactor(EntityLivingBase livingEntity, float partialTickTime) {
        return this.blendState.getFactor(livingEntity, partialTickTime);
    }

    private void setDetailsFrom(MobEffectInstance copy) {
        this.setDuration(copy.getDuration());
        this.setAmplifier(copy.getAmplifier());
        this.ambient = copy.ambient;
        this.visible = copy.visible;
        this.showIcon = copy.showIcon;
    }

    public boolean update(MobEffectInstance takeOver) {
        if (!this.effect.equals(takeOver.effect)) {
            throw new IllegalArgumentException("This method should only be called for matching effects!");
        }

        boolean changed = false;
        if (takeOver.getAmplifier() > this.getAmplifier()) {
            if (takeOver.isShorterDurationThan(this)) {
                MobEffectInstance prevHiddenEffect = this.hiddenEffect;
                this.hiddenEffect = new MobEffectInstance(this);
                this.hiddenEffect.hiddenEffect = prevHiddenEffect;
            }

            this.setAmplifier(takeOver.getAmplifier());
            this.setDuration(takeOver.getDuration());
            changed = true;
        } else if (this.isShorterDurationThan(takeOver)) {
            if (takeOver.getAmplifier() == this.getAmplifier()) {
                this.setDuration(takeOver.getDuration());
                changed = true;
            } else if (this.hiddenEffect == null) {
                this.hiddenEffect = new MobEffectInstance(takeOver);
            } else {
                this.hiddenEffect.update(takeOver);
            }
        }

        if (!takeOver.ambient && this.ambient || changed) {
            this.ambient = takeOver.ambient;
            changed = true;
        }

        if (takeOver.visible != this.visible) {
            this.visible = takeOver.visible;
            changed = true;
        }

        if (takeOver.showIcon != this.showIcon) {
            this.showIcon = takeOver.showIcon;
            changed = true;
        }

        return changed;
    }

    private boolean isShorterDurationThan(MobEffectInstance other) {
        return !this.isInfiniteDuration() && (this.getDuration() < other.getDuration() || other.isInfiniteDuration());
    }

    public boolean isInfiniteDuration() {
        return this.getDuration() == -1;
    }

    public boolean endsWithin(int ticks) {
        return !this.isInfiniteDuration() && this.getDuration() <= ticks;
    }

    public MobEffectInstance withScaledDuration(float scale) {
        MobEffectInstance copy = new MobEffectInstance(this);
        copy.setDuration(copy.mapDuration(duration -> Math.max((int)Math.floor(duration * scale), 1)));
        return copy;
    }

    public int mapDuration(IntUnaryOperator mapper) {
        return !this.isInfiniteDuration() && this.getDuration() != 0 ? mapper.applyAsInt(this.getDuration()) : this.getDuration();
    }

    public Holder<MobEffect> getEffect() {
        return this.effect;
    }

    public boolean isAmbient() {
        return this.ambient;
    }

    public boolean isVisible() {
        return this.visible;
    }

    public boolean showIcon() {
        return this.showIcon;
    }

    public boolean tickServer(WorldServer serverLevel, EntityLivingBase target, Runnable onEffectUpdate) {
        if (!this.hasRemainingDuration()) {
            return false;
        }

        int tickCount = this.isInfiniteDuration() ? target.ticksExisted : this.getDuration();
        if (this.effect.value().shouldApplyEffectTickThisTick(tickCount, this.getAmplifier())
            && !this.effect.value().applyEffectTick(serverLevel, target, this.getAmplifier())) {
            return false;
        }

        this.tickDownDuration();
        if (this.downgradeToHiddenEffect()) {
            onEffectUpdate.run();
        }

        return this.hasRemainingDuration();
    }

    public void tickClient() {
        if (this.hasRemainingDuration()) {
            this.tickDownDuration();
            this.downgradeToHiddenEffect();
        }

        this.blendState.tick(this);
    }

    private boolean hasRemainingDuration() {
        return this.isInfiniteDuration() || this.getDuration() > 0;
    }

    private void tickDownDuration() {
        if (this.hiddenEffect != null) {
            this.hiddenEffect.tickDownDuration();
        }

        this.setDuration(this.mapDuration(d -> d - 1));
    }

    private boolean downgradeToHiddenEffect() {
        if (this.getDuration() == 0 && this.hiddenEffect != null) {
            this.setDetailsFrom(this.hiddenEffect);
            this.hiddenEffect = this.hiddenEffect.hiddenEffect;
            return true;
        } else {
            return false;
        }
    }

    public void onEffectStarted(EntityLivingBase mob) {
        this.effect.value().onEffectStarted(mob, this.getAmplifier());
    }

    public void onMobRemoved(WorldServer level, EntityLivingBase mob) {
        this.effect.value().onMobRemoved(level, mob, this.getAmplifier());
    }

    public void onMobHurt(WorldServer level, EntityLivingBase mob, DamageSource source, float damage) {
        this.effect.value().onMobHurt(level, mob, this.getAmplifier(), source, damage);
    }

    public String getDescriptionId() {
        return this.effect.value().getDescriptionId();
    }

    @Override
    public String toString() {
        String result;
        if (this.getAmplifier() > 0) {
            result = this.getDescriptionId() + " x " + (this.getAmplifier() + 1) + ", Duration: " + this.describeDuration();
        } else {
            result = this.getDescriptionId() + ", Duration: " + this.describeDuration();
        }

        if (!this.visible) {
            result = result + ", Particles: false";
        }

        if (!this.showIcon) {
            result = result + ", Show Icon: false";
        }

        return result;
    }

    private String describeDuration() {
        return this.isInfiniteDuration() ? "infinite" : Integer.toString(this.getDuration());
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        } else {
            return !(o instanceof MobEffectInstance that)
                ? false
                : this.getDuration() == that.getDuration()
                    && this.getAmplifier() == that.getAmplifier()
                    && this.ambient == that.ambient
                    && this.visible == that.visible
                    && this.showIcon == that.showIcon
                    && this.effect.equals(that.effect);
        }
    }

    @Override
    public int hashCode() {
        int result = this.effect.hashCode();
        result = 31 * result + this.getDuration();
        result = 31 * result + this.getAmplifier();
        result = 31 * result + (this.ambient ? 1 : 0);
        result = 31 * result + (this.visible ? 1 : 0);
        return 31 * result + (this.showIcon ? 1 : 0);
    }

    public int compareTo(MobEffectInstance o) {
        int updateCutOff = 32147;
        return (this.getDuration() <= 32147 || o.getDuration() <= 32147) && (!this.isAmbient() || !o.isAmbient())
            ? ComparisonChain.start()
                .compareFalseFirst(this.isAmbient(), o.isAmbient())
                .compareFalseFirst(this.isInfiniteDuration(), o.isInfiniteDuration())
                .compare(this.getDuration(), o.getDuration())
                // Neo: allow effects to specify a custom sort order
                .compare(this.getEffect().value().getSortOrder(this), o.getEffect().value().getSortOrder(o))
                .result()
            : ComparisonChain.start()
                .compare(this.isAmbient(), o.isAmbient())
                // Neo: allow effects to specify a custom sort order
                .compare(this.getEffect().value().getSortOrder(this), o.getEffect().value().getSortOrder(o))
                .result();
    }

    public void onEffectAdded(EntityLivingBase livingEntity) {
        this.effect.value().onEffectAdded(livingEntity, this.getAmplifier());
    }

    public boolean is(Holder<MobEffect> effect) {
        return this.effect.equals(effect);
    }

    public void copyBlendState(MobEffectInstance instance) {
        this.blendState.copyFrom(instance.blendState);
    }

    public void skipBlending() {
        this.blendState.setImmediate(this);
    }

    private static class BlendState {
        private float factor;
        private float factorPreviousFrame;

        public void setImmediate(MobEffectInstance instance) {
            this.factor = hasEffect(instance) ? 1.0F : 0.0F;
            this.factorPreviousFrame = this.factor;
        }

        public void copyFrom(MobEffectInstance.BlendState other) {
            this.factor = other.factor;
            this.factorPreviousFrame = other.factorPreviousFrame;
        }

        public void tick(MobEffectInstance instance) {
            this.factorPreviousFrame = this.factor;
            boolean hasEffect = hasEffect(instance);
            float target = hasEffect ? 1.0F : 0.0F;
            if (this.factor != target) {
                MobEffect effect = instance.getEffect().value();
                int blendDuration = hasEffect ? effect.getBlendInDurationTicks() : effect.getBlendOutDurationTicks();
                if (blendDuration == 0) {
                    this.factor = target;
                } else {
                    float maxDeltaPerTick = 1.0F / blendDuration;
                    this.factor = this.factor + Math.clamp(target - this.factor, -maxDeltaPerTick, maxDeltaPerTick);
                }
            }
        }

        private static boolean hasEffect(MobEffectInstance instance) {
            return !instance.endsWithin(instance.getEffect().value().getBlendOutAdvanceTicks());
        }

        public float getFactor(EntityLivingBase livingEntity, float partialTickTime) {
            if (livingEntity.isDead) {
                this.factorPreviousFrame = this.factor;
            }

            return this.factorPreviousFrame + partialTickTime * (this.factor - this.factorPreviousFrame);
        }
    }

    private record Details(
        int amplifier, int duration, boolean ambient, boolean showParticles, boolean showIcon, Optional<MobEffectInstance.Details> hiddenEffect
    ) {
        public static final MapCodec<MobEffectInstance.Details> MAP_CODEC = MapCodec.recursive(
            "MobEffectInstance.Details",
            codec -> RecordCodecBuilder.mapCodec(
                i -> i.group(
                        Codec.intRange(0, 255).optionalFieldOf("amplifier", 0).forGetter(MobEffectInstance.Details::amplifier),
                        Codec.INT.optionalFieldOf("duration", 0).forGetter(MobEffectInstance.Details::duration),
                        Codec.BOOL.optionalFieldOf("ambient", false).forGetter(MobEffectInstance.Details::ambient),
                        Codec.BOOL.optionalFieldOf("show_particles", true).forGetter(MobEffectInstance.Details::showParticles),
                        Codec.BOOL.optionalFieldOf("show_icon").forGetter(d -> Optional.of(d.showIcon())),
                        codec.optionalFieldOf("hidden_effect").forGetter(MobEffectInstance.Details::hiddenEffect)
                    )
                    .apply(i, MobEffectInstance.Details::create)
            )
        );
        public static final StreamCodec<StreamCodec.IO, MobEffectInstance.Details> STREAM_CODEC = StreamCodec.recursive(
            subCodec -> StreamCodec.composite(
                ByteBufCodecs.VAR_INT,
                MobEffectInstance.Details::amplifier,
                ByteBufCodecs.VAR_INT,
                MobEffectInstance.Details::duration,
                ByteBufCodecs.BOOL,
                MobEffectInstance.Details::ambient,
                ByteBufCodecs.BOOL,
                MobEffectInstance.Details::showParticles,
                ByteBufCodecs.BOOL,
                MobEffectInstance.Details::showIcon,
                subCodec.apply(ByteBufCodecs::optional),
                MobEffectInstance.Details::hiddenEffect,
                MobEffectInstance.Details::new
            )
        );

        private static MobEffectInstance.Details create(
            int amplifier, int duration, boolean ambient, boolean showParticles, Optional<Boolean> showIcon, Optional<MobEffectInstance.Details> hiddenEffect
        ) {
            return new MobEffectInstance.Details(amplifier, duration, ambient, showParticles, showIcon.orElse(showParticles), hiddenEffect);
        }
    }
}
