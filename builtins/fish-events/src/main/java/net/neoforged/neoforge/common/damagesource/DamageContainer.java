package net.neoforged.neoforge.common.damagesource;

import net.minecraft.DamageSource;

/** One invocation, including any hurt-resistance adjustment and the minimum-hit rule. */
public final class DamageContainer {
    private final DamageSource source;
    private final float original;
    private float amount, resisted, blocked, protection, absorbed, minimum, lost;
    private boolean writable = true;

    public DamageContainer(DamageSource source, float original) {
        this.source = source;
        this.original = amount = original;
    }
    public DamageSource getSource() { return source; }
    public float getOriginalDamage() { return original; }
    public float getNewDamage() { return amount; }
    public void setNewDamage(float value) {
        if (!writable) throw new IllegalStateException("Damage event closed");
        if (!Float.isFinite(value) || value < 0) throw new IllegalArgumentException("Invalid damage " + value);
        amount = value;
    }
    public float getResistedDamage() { return resisted; }
    public float getBlockedDamage() { return blocked; }
    public float getProtectionReduction() { return protection; }
    public float getAbsorbedDamage() { return absorbed; }
    public float getMinimumAdjustment() { return minimum; }
    public float getHealthDamage() { return lost; }

    /** The tracker owns the write transitions. Only its view is exposed to listeners. */
    public static final class Tracker {
        private final DamageContainer view;
        private float afterDefense, absorption;
        public Tracker(DamageSource source, float original) { view = new DamageContainer(source, original); }
        public DamageContainer view() { return view; }
        public void close() { view.writable = false; }
        public void beforeDefense(float amount) { view.resisted = view.amount - amount; }
        public void defense(float afterBlock, float result, float absorption) {
            view.blocked = view.amount - view.resisted - afterBlock;
            view.protection = afterBlock - result;
            this.afterDefense = result;
            this.absorption = absorption;
        }
        public void beforeLoss(float amount, float remaining) {
            view.absorbed = absorption - remaining;
            view.minimum = amount - (afterDefense - view.absorbed);
            view.amount = amount;
            view.writable = true;
        }
        public void finish(float lost) { view.lost = lost; }
    }
}
