package net.minecraft.client.particle;

import net.minecraft.Icon;

public interface SpriteSet {
    Icon get(int age, int lifetime);
    Icon get(java.util.Random random);
}
