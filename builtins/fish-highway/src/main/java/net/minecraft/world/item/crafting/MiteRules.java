package net.minecraft.world.item.crafting;

import net.minecraft.*;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.extensions.*;

/** R196 rule inputs. Treat supplied stacks as read-only. */
public final class MiteRules {
    private MiteRules() {}
    public static IItemExtension item(ItemStack stack) { return (IItemExtension)stack.getItem(); }
    public record Harvest(ItemStack tool, BlockState state, World world, BlockPos pos, EntityPlayer player) {
        public int requiredLevel(int nativeLevel) {
            return ((IBlockExtension)state.getBlock()).getRequiredHarvestLevel(this,nativeLevel);
        }
    }
    public record Craft(EntityPlayer player, Container menu, CraftingResult recipe, ItemStack output, InventoryCrafting grid) {
        public Craft(EntityPlayer player, Container menu, CraftingResult recipe, ItemStack output) {
            this(player, menu, recipe, output, menu instanceof MITEContainerCrafting m ? m.craft_matrix : null);
        }

        // Native recipes can include a fixed labor cost. Only replace the component contribution.
        private float componentDelta() {
            if (grid == null || recipe.isRepair()) return 0;
            float delta = 0;
            for (int i = 0; i < grid.getSizeInventory(); i++) {
                ItemStack stack = grid.getStackInSlot(i);
                if (stack == null) continue;
                float cost = stack.getCraftingDifficultyAsComponent();
                if (cost < 0) cost = stack.getItem().getLowestCraftingDifficultyToProduce();
                float adjusted = item(stack).getComponentDifficulty(stack, cost);
                if (adjusted == cost) continue;
                if (adjusted >= 0 && adjusted < Float.MAX_VALUE) delta += adjusted;
                if (cost >= 0 && cost < Float.MAX_VALUE) delta -= cost;
            }
            return delta;
        }
        public Block bench() {
            if (!(menu instanceof ContainerWorkbench)) return null;
            var custom=WorkbenchRules.custom(menu);
            return custom==null ? Block.workbench : custom;
        }
        public boolean skills(boolean allowed) {
            boolean result=item(output).meetsCraftingSkills(this,allowed);
            return player==null ? result : ((IPlayerExtension)player).meetsCraftingSkills(this,result);
        }
        public float difficulty(EnumQuality quality) {
            float delta = componentDelta();
            float adjusted = delta == 0 ? recipe.getQualityAdjustedDifficulty(quality)
                    : CraftingResult.getQualityAdjustedDifficulty(Math.max(0, recipe.getUnmodifiedDifficulty() + delta),
                            recipe.quality_override == null ? quality : recipe.quality_override);
            float value = item(output).getCraftingDifficulty(this, adjusted);
            if (!Float.isFinite(value)) throw new IllegalArgumentException("Non-finite crafting difficulty");
            return Math.max(0,value);
        }
        public int experience(float difficulty) {
            if (player==null || recipe.is_experience_cost_exempt || !output.getItem().hasQuality()
                    || output.getQuality()==null || output.getQuality().isAverageOrLower()) return 0;
            int cost=item(output).getCraftingExperience(this,player.getCraftingExperienceCost(difficulty));
            return Math.max(0,((IPlayerExtension)player).getCraftingExperience(this,cost));
        }
    }
    public record Repair(ItemStack base, ItemStack ingredient, EntityPlayer player, BlockAnvil anvil) {
        public boolean skills(boolean allowed) {
            boolean result=item(base).meetsRepairSkills(this,allowed);
            return player==null ? result : ((IPlayerExtension)player).meetsRepairSkills(this,result);
        }
        public EnumQuality qualityLimit(EnumQuality limit) { return item(base).getRepairQualityLimit(this,limit); }
        public ItemStack finish(ItemStack result) {
            if (result==null) return null;
            int damage=base.getItemDamage();
            int restored=item(base).getRepairAmount(this,damage-result.getItemDamage());
            if (restored != damage-result.getItemDamage()) result.setItemDamage((int)Math.clamp((long)damage-restored,0,result.getMaxDamage()));
            return item(base).getRepairResult(this,result);
        }
    }
    public record Food(int nutrition,int satiation,int protein,int fats,int phytonutrients,int sugar,int insulin) {}
    public static Food food(ItemStack stack,EntityPlayer player) {
        Item source=stack.getItem();
        var base=new Food(source.getNutrition(),source.getSatiation(player),source.getProtein(),
                source.getEssentialFats(),source.getPhytonutrients(),source.getSugarContent(),source.getInsulinResponse());
        var value=item(stack).getFoodValues(stack,player,base);
        return player==null ? value : ((IPlayerExtension)player).getFoodValues(stack,value);
    }
    public static int minimumHeat(ItemStack stack) {
        var recipe=org.moddedmite.fishloader.builtin.highway.game.crafting.CraftingPacks.smeltingHolder(stack);
        return minimumHeat(stack,recipe==null ? 1 : recipe.value().definition().heatLevel());
    }
    public static int minimumHeat(ItemStack stack,int recipeHeat) {
        int heat=Math.max(recipeHeat,TileEntityFurnace.getHeatLevelRequired(stack.itemID));
        return Math.max(1,item(stack).getMinimumSmeltingHeat(stack,heat));
    }
    public static boolean accepts(ItemStack stack,BlockFurnace furnace) {
        return stack!=null && (furnace==null || item(stack).canSmeltIn(stack,furnace)
                && ((IBlockExtension)furnace).acceptsSmeltingInput(stack));
    }
}
