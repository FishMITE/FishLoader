package net.minecraft.world.level.storage.loot.parameters;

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

    public static final LootContextParam<Entity> THIS_ENTITY = create("this_entity");
    public static final LootContextParam<Entity> INTERACTING_ENTITY = create("interacting_entity");
    public static final LootContextParam<Entity> TARGET_ENTITY = create("target_entity");
    public static final LootContextParam<EntityPlayer> LAST_DAMAGE_PLAYER = create("last_damage_player");
    public static final LootContextParam<DamageSource> DAMAGE_SOURCE = create("damage_source");
    public static final LootContextParam<Entity> ATTACKING_ENTITY = create("attacking_entity");
    public static final LootContextParam<Entity> DIRECT_ATTACKING_ENTITY = create("direct_attacking_entity");
    public static final LootContextParam<Vec3> ORIGIN = create("origin");
    public static final LootContextParam<BlockState> BLOCK_STATE = create("block_state");
    public static final LootContextParam<TileEntity> BLOCK_ENTITY = create("block_entity");
    public static final LootContextParam<ItemStack> TOOL = create("tool");
    public static final LootContextParam<Float> EXPLOSION_RADIUS = create("explosion_radius");
    public static final LootContextParam<Integer> ENCHANTMENT_LEVEL = create("enchantment_level");
    public static final LootContextParam<Boolean> ENCHANTMENT_ACTIVE = create("enchantment_active");
    /** MITE/Fish extension: carries BlockBreakInfo so fortune events & metadata conditions run identically on loot tables. */
    public static final LootContextParam<BlockBreakInfo> BLOCK_BREAK_INFO = create("fish:block_break_info");

    private static <T> LootContextParam<T> create(String name) {
        return new LootContextParam<>(Identifier.parse(name));
    }
}
