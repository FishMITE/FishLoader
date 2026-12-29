package org.moddedmite.fishloader.builtin.highway.game.crafting;

import net.minecraft.*;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.crafting.MiteRules;
import net.minecraft.world.level.block.state.BlockState;
import org.moddedmite.fishloader.builtin.highway.game.Highway;

public final class RuleScopes {
    private RuleScopes() {}
    public static final ScopedValue<MiteRules.Harvest> TOOL=ScopedValue.newInstance();
    public static final ScopedValue<MiteRules.Craft> QUALITY=ScopedValue.newInstance();
    public static final ScopedValue<Meal> MEAL=ScopedValue.newInstance();

    public static MiteRules.Harvest harvest(ItemStack stack,Block block,int meta,World world,BlockPos pos,EntityPlayer player) {
        var state=world==null ? null : Highway.getBlockState(world,pos.getX(),pos.getY(),pos.getZ());
        if (state==null || state.isAir() || state.getBlock()!=block) state=BlockState.of(block,meta);
        return new MiteRules.Harvest(stack,state,world,pos,player);
    }

    public static MiteRules.Harvest tool(Object item,Block block) {
        if (!TOOL.isBound()) return null;
        var c=TOOL.get();
        return c.tool()!=null && c.tool().getItem()==item && c.state().getBlock()==block ? c : null;
    }

    public record Meal(ItemStack stack, EntityPlayer player, MiteRules.Food values) {
        public Meal(ItemStack stack,EntityPlayer player) { this(stack,player,MiteRules.food(stack,player)); }
    }
    public static MiteRules.Food meal(Item item, EntityPlayer player) {
        if (!MEAL.isBound()) return null;
        var meal=MEAL.get();
        return meal.player()==player && meal.stack().getItem()==item ? meal.values() : null;
    }
}
