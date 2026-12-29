package net.minecraft.world.entity;

public enum EquipmentSlot {
    MAINHAND, FEET, LEGS, CHEST, HEAD;
    public enum Type { HAND, HUMANOID_ARMOR }
    public Type getType() { return this == MAINHAND ? Type.HAND : Type.HUMANOID_ARMOR; }
    public int getIndex() { return this == MAINHAND ? 0 : ordinal() - 1; }
    public int index() { return ordinal(); }
    public static EquipmentSlot fromArmorType(int type) {
        if (type < 0 || type > 3) throw new IllegalArgumentException("Armor type " + type);
        return values()[4 - type];
    }
}
