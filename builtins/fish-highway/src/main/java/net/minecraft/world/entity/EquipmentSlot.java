package net.minecraft.world.entity;

public enum EquipmentSlot {
    MAINHAND, FEET, LEGS, CHEST, HEAD;
    public int index() { return ordinal(); }
    public static EquipmentSlot fromArmorType(int type) {
        if (type < 0 || type > 3) throw new IllegalArgumentException("Armor type " + type);
        return values()[4 - type];
    }
}
