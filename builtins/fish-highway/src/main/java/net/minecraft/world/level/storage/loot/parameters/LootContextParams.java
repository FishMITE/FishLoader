package net.minecraft.world.level.storage.loot.parameters;

import net.minecraft.util.context.ContextKey;
import net.minecraft.BlockBreakInfo;
import net.minecraft.DamageSource;
import net.minecraft.Entity;
import net.minecraft.EntityPlayer;
import net.minecraft.ItemStack;
import net.minecraft.TileEntity;
import net.minecraft.Vec3;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.state.BlockState;

public final class LootContextParams {
    private LootContextParams() {}

    public static final ContextKey<Entity> THIS_ENTITY = create("this_entity");
    public static final ContextKey<Entity> INTERACTING_ENTITY = create("interacting_entity");
    public static final ContextKey<Entity> TARGET_ENTITY = create("target_entity");
    public static final ContextKey<EntityPlayer> LAST_DAMAGE_PLAYER = create("last_damage_player");
    public static final ContextKey<DamageSource> DAMAGE_SOURCE = create("damage_source");
    public static final ContextKey<Entity> ATTACKING_ENTITY = create("attacking_entity");
    public static final ContextKey<Entity> DIRECT_ATTACKING_ENTITY = create("direct_attacking_entity");
    public static final ContextKey<Vec3> ORIGIN = create("origin");
    public static final ContextKey<BlockState> BLOCK_STATE = create("block_state");
    public static final ContextKey<TileEntity> BLOCK_ENTITY = create("block_entity");
    public static final ContextKey<ItemStack> TOOL = create("tool");
    public static final ContextKey<Float> EXPLOSION_RADIUS = create("explosion_radius");
    public static final ContextKey<Integer> ENCHANTMENT_LEVEL = create("enchantment_level");
    public static final ContextKey<Boolean> ENCHANTMENT_ACTIVE = create("enchantment_active");
    /** MITE/Fish extension: carries BlockBreakInfo so fortune events & metadata conditions run identically on loot tables. */
    public static final ContextKey<BlockBreakInfo> BLOCK_BREAK_INFO = create("fish:block_break_info");

    private static <T> ContextKey<T> create(String name) {
        return new ContextKey<>(Identifier.parse(name));
    }
}
