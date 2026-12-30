package net.minecraft.world.item.crafting;

import net.minecraft.*;
import net.minecraft.resources.Identifier;
import org.moddedmite.fishloader.builtin.highway.game.crafting.CraftingPacks;
import java.util.*;

/** Snapshot of one operation, including the selected quality and pre-decrement remainders. */
public final class CraftingPlan {
    private final Object version = CraftingPacks.version();
    private final Identifier id;
    private final ItemStack result;
    private final ItemStack[] inputs, remainders;
    private final int[] costs, skills;
    private final float difficulty;
    private final int period, experience;
    private final boolean repair;

    private CraftingPlan(CraftingInput input, CraftingResult raw, ItemStack selected) {
        id = CraftingPacks.recipeId(raw);
        result = selected.copy();
        repair = raw.isRepair();
        skills = raw.applicable_skillsets == null ? new int[0] : raw.applicable_skillsets.clone();
        var player = input.player();
        var context = new MiteRules.Craft(player,input.grid().getEventHandler(),raw,result,input.grid());
        difficulty = context.difficulty(result.getQuality());
        period = period(context,difficulty);
        experience = context.experience(difficulty);
        inputs = new ItemStack[input.size()];
        remainders = new ItemStack[input.size()];
        costs = new int[input.size()];
        for (int i=0;i<input.size();i++) {
            var stack = input.getItem(i);
            if (stack == null) continue;
            inputs[i] = stack.copy();
            costs[i] = Math.min(stack.stackSize,raw.consumption);
            remainders[i] = remainder(stack,result,raw.recipe);
        }
    }

    public static ItemStack remainder(ItemStack stack, ItemStack output, IRecipe recipe) {
        if (recipe instanceof org.moddedmite.fishloader.builtin.highway.game.crafting.BookCopyRecipe
                && stack != null && stack.getItem() == Item.writtenBook) {
            var original = stack.copy();
            original.stackSize = 1;
            return original;
        }
        return remainder(stack, output);
    }

    public static ItemStack remainder(ItemStack stack, ItemStack output) {
        if (stack == null) return null;
        var value = ((net.neoforged.neoforge.common.extensions.IItemStackExtension)(Object)stack.copy()).getCraftingRemainder();
        if (value == null || value.stackSize <= 0) {
            if (stack.itemID != Block.workbench.blockID) return null;
            var part = BlockWorkbench.getBlockComponent(stack.getItemSubtype());
            return part == null ? null : part.copy();
        }
        // A filled vessel can become another vessel without producing a second empty one.
        if (output != null && value.getItem() == stack.getItem().getContainerItem()
                && (value.getItem() == output.getItem() || value.getItem() instanceof ItemVessel
                && value.getItem().getClass() == output.getItem().getClass())) return null;
        return value.copy();
    }

    public static Optional<CraftingPlan> evaluate(CraftingInput input, World world) {
        var raw = CraftingPacks.craft(input,world);
        if (raw == null || raw.item_stack == null || raw.consumption <= 0) return Optional.empty();
        var context = new MiteRules.Craft(input.player(), input.grid().getEventHandler(), raw, raw.item_stack, input.grid());
        if (!context.permitted()) return Optional.empty();
        return Optional.of(new CraftingPlan(input,raw,raw.item_stack));
    }

    public static CraftingPlan menu(MITEContainerCrafting menu) {
        var slot = (SlotCrafting)menu.getSlot(0);
        var raw = menu.current_crafting_result;
        if (raw == null || raw.item_stack == null || slot.getStack()==null || raw.consumption<=0
                || !slot.canPlayerCraftItem(menu.player) || !menu.canInteractWith(menu.player)) return null;
        if (raw.isRepair()) {
            var current = org.moddedmite.fishloader.builtin.highway.game.crafting.NativeRecipes.repair(
                    new CraftingInput(menu.craft_matrix, menu.player), menu.player.worldObj);
            if (current == null || current.consumption != raw.consumption || !same(current.item_stack, raw.item_stack)
                    || menu.repair_fail_condition != 0) return null;
            raw = current;
        }
        var output = raw.item_stack.copy();
        if (output.getItem().hasQuality()) output.setQuality(slot.getStack().getQuality());
        if (output.getItem() instanceof ItemRunestone) output.setItemSubtype(slot.crafting_result_index);
        if (!same(output,slot.getStack())) return null;
        return new CraftingPlan(new CraftingInput(menu.craft_matrix,menu.player),raw,output);
    }

    private static boolean same(ItemStack a,ItemStack b) {
        return a == b || a != null && b != null && a.stackSize == b.stackSize
                && net.neoforged.neoforge.transfer.item.ItemResource.of(a).matches(b);
    }
    public boolean matchesResult(ItemStack stack) { return same(result,stack); }
    public boolean matches(InventoryCrafting grid) {
        if (version != CraftingPacks.version() || inputs.length != grid.getSizeInventory()) return false;
        for (int i=0;i<inputs.length;i++)
            if (!same(inputs[i],grid.getStackInSlot(i))) return false;
        return true;
    }
    public boolean equivalent(CraftingPlan other) {
        if (other == null || inputs.length != other.inputs.length || version != other.version) return false;
        for (int i=0;i<inputs.length;i++)
            if (!same(inputs[i],other.inputs[i]) || !same(remainders[i],other.remainders[i])) return false;
        return Objects.equals(id,other.id) && period==other.period && experience==other.experience
                && difficulty==other.difficulty && repair==other.repair && Arrays.equals(skills,other.skills)
                && Arrays.equals(costs,other.costs) && same(result,other.result);
    }
    public Optional<Identifier> recipeId() { return Optional.ofNullable(id); }
    public int size() { return inputs.length; }
    public ItemStack input(int i) { return inputs[i]==null ? null : inputs[i].copy(); }
    public int consumption(int i) { return costs[i]; }
    public ItemStack remainingItem(int i) { return remainders[i]==null ? null : remainders[i].copy(); }
    public ItemStack result() { return result.copy(); }
    public int period() { return period; }
    public int experience() { return experience; }
    public float difficulty() { return difficulty; }
    public int[] skills() { return skills.clone(); }
    public boolean repair() { return repair; }

    public static int basePeriod(float difficulty) {
        if (difficulty < 25) return 25;
        return difficulty > 100 ? 100+(int)Math.round(Math.pow(difficulty-100,.8f)) : Math.round(difficulty);
    }
    public static int period(EntityPlayer player, float difficulty) {
        if (player.openContainer instanceof MITEContainerCrafting menu && menu.current_crafting_result!=null
                && menu.getSlot(0).getStack()!=null)
            return period(new MiteRules.Craft(player,menu,menu.current_crafting_result,menu.getSlot(0).getStack()),difficulty);
        int time = basePeriod(difficulty);
        if (player.hasCurse(Curse.clumsiness)) time *= 2;
        return (int)Math.max(25,time/(1+player.getLevelModifier(EnumLevelBonus.CRAFTING)+bonus(player.openContainer)));
    }
    public static int period(MiteRules.Craft context,float difficulty) {
        var player=context.player();
        var extension=(net.neoforged.neoforge.common.extensions.IPlayerExtension)player;
        int time=basePeriod(difficulty);
        if (player!=null && extension.hasCraftingPenalty(context,player.hasCurse(Curse.clumsiness)))
            time=(int)Math.min(Integer.MAX_VALUE,2L*time);
        float level=player==null ? 0 : extension.getCraftingLevelBonus(context,player.getLevelModifier(EnumLevelBonus.CRAFTING));
        float work=bonus(context.menu());
        if (context.bench() instanceof net.neoforged.neoforge.common.extensions.IBlockExtension bench)
            work=bench.getWorkbenchSpeedBonus(context,work);
        float speed=1+level+work;
        if (!(speed>0) || !Float.isFinite(speed)) throw new IllegalArgumentException("Invalid crafting speed");
        int ticks=MiteRules.item(context.output()).getCraftingTicks(context,(int)Math.max(25,time/speed));
        if (player!=null) ticks=extension.getCraftingTicks(context,ticks);
        return Math.clamp(ticks,25,Integer.MAX_VALUE-600);
    }
    private static float bonus(Container menu) {
        if (!(menu instanceof ContainerWorkbench bench)) return 0;
        var custom = WorkbenchRules.custom(menu);
        if (custom != null) return custom.tier().speedBonus();
        var recipe = bench.getRecipe();
        var output = bench.getSlot(0).getStack();
        if (output == null) return 0;
        var required = recipe == null ? output.getItem().getHardestMetalMaterial() : recipe.getMaterialToCheckToolBenchHardnessAgainst();
        if (required == null) return .2f;
        var tool = BlockWorkbench.getToolMaterial(bench.getBlockMetadata());
        if (tool==Material.flint || tool==Material.obsidian) return .2f;
        if (tool==Material.copper || tool==Material.silver || tool==Material.gold) return .3f;
        if (tool==Material.iron) return .4f;
        if (tool==Material.ancient_metal) return .5f;
        if (tool==Material.mithril) return .6f;
        return tool==Material.adamantium ? .7f : 0;
    }
}
