package net.minecraft.world.damagesource;

import net.minecraft.resources.*;
import net.minecraft.core.registries.Registries;
import java.util.*;

public final class DamageTypes {
    private DamageTypes() {}
    private static final Map<ResourceKey<DamageType>, String> NAMES = new LinkedHashMap<>();
    private static ResourceKey<DamageType> define(String id, String message) {
        var key = ResourceKey.create(Registries.DAMAGE_TYPE, Identifier.parse(id));
        NAMES.put(key, message);
        return key;
    }
    public static Map<ResourceKey<DamageType>, String> builtins() { return Collections.unmodifiableMap(NAMES); }
    public static final ResourceKey<DamageType> IN_FIRE = define("in_fire", "inFire");
    public static final ResourceKey<DamageType> ON_FIRE = define("on_fire", "onFire");
    public static final ResourceKey<DamageType> LAVA = define("lava", "lava");
    public static final ResourceKey<DamageType> IN_WALL = define("in_wall", "inWall");
    public static final ResourceKey<DamageType> DROWN = define("drown", "drown");
    public static final ResourceKey<DamageType> REVERSE_DROWN = define("mite:reverse_drown", "reverse_drown");
    public static final ResourceKey<DamageType> WATER = define("mite:water", "drown");
    public static final ResourceKey<DamageType> STARVE = define("starve", "starve");
    public static final ResourceKey<DamageType> CACTUS = define("cactus", "cactus");
    public static final ResourceKey<DamageType> FALL = define("fall", "fall");
    public static final ResourceKey<DamageType> OUT_OF_WORLD = define("out_of_world", "outOfWorld");
    public static final ResourceKey<DamageType> GENERIC = define("generic", "generic");
    public static final ResourceKey<DamageType> MAGIC = define("magic", "magic");
    public static final ResourceKey<DamageType> WITHER = define("wither", "wither");
    public static final ResourceKey<DamageType> ANVIL = define("anvil", "anvil");
    public static final ResourceKey<DamageType> FALLING_BLOCK = define("falling_block", "fallingBlock");
    public static final ResourceKey<DamageType> POISON = define("mite:poison", "poison");
    public static final ResourceKey<DamageType> DIVINE_LIGHTNING = define("mite:divine_lightning", "divine_lightning");
    public static final ResourceKey<DamageType> ABSOLUTE = define("mite:absolute", "absolute");
    public static final ResourceKey<DamageType> SUNLIGHT = define("mite:sunlight", "sunlight");
    public static final ResourceKey<DamageType> PEPSIN = define("mite:pepsin", "pepsin");
    public static final ResourceKey<DamageType> ACID = define("mite:acid", "acid");
    public static final ResourceKey<DamageType> MELT = define("mite:melt", "melt");
    public static final ResourceKey<DamageType> PIG_NIBBLE = define("mite:pig_nibble", "pigNibble");
    public static final ResourceKey<DamageType> MOB_ATTACK = define("mob_attack", "mob");
    public static final ResourceKey<DamageType> PLAYER_ATTACK = define("player_attack", "player");
    public static final ResourceKey<DamageType> ARROW = define("arrow", "arrow");
    public static final ResourceKey<DamageType> FIREBALL = define("fireball", "fireball");
    public static final ResourceKey<DamageType> UNATTRIBUTED_FIREBALL = define("unattributed_fireball", "onFire");
    public static final ResourceKey<DamageType> THROWN = define("thrown", "thrown");
    public static final ResourceKey<DamageType> INDIRECT_MAGIC = define("indirect_magic", "indirectMagic");
    public static final ResourceKey<DamageType> THORNS = define("thorns", "thorns");
    public static final ResourceKey<DamageType> PLAYER_EXPLOSION = define("player_explosion", "explosion.player");
    public static final ResourceKey<DamageType> EXPLOSION = define("explosion", "explosion");
}
