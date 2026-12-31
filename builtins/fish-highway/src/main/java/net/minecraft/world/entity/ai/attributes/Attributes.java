package net.minecraft.world.entity.ai.attributes;

import net.minecraft.*;
import net.minecraft.core.*;
import net.minecraft.resources.Identifier;
import static net.minecraft.core.registries.BuiltInRegistries.ATTRIBUTE;

public final class Attributes {
    private Attributes() {}
    public static void bootstrap() {}
    private static Holder<Attribute> bind(String path, Attribute attribute) {
        var id = Identifier.withDefaultNamespace(path);
        Registry.register(ATTRIBUTE, id, attribute);
        return ATTRIBUTE.get(id).orElseThrow();
    }
    public static final Holder<Attribute> MAX_HEALTH = bind("max_health", SharedMonsterAttributes.maxHealth);
    public static final Holder<Attribute> FOLLOW_RANGE = bind("follow_range", SharedMonsterAttributes.followRange);
    public static final Holder<Attribute> KNOCKBACK_RESISTANCE = bind("knockback_resistance", SharedMonsterAttributes.knockbackResistance);
    public static final Holder<Attribute> MOVEMENT_SPEED = bind("movement_speed", SharedMonsterAttributes.movementSpeed);
    public static final Holder<Attribute> MINING_EFFICIENCY = bind("mining_efficiency",
            new RangedAttribute("player.mining_efficiency", 0, 0, 1024).setShouldWatch(true));
    public static final Holder<Attribute> BLOCK_BREAK_SPEED = bind("block_break_speed",
            new RangedAttribute("player.block_break_speed", 1, 0, 1024).setShouldWatch(true));
    public static final Holder<Attribute> ATTACK_DAMAGE = bind("attack_damage", SharedMonsterAttributes.attackDamage);
}
