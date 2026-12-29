package org.moddedmite.fishloader.builtin.highway.game.mixin;

import net.minecraft.*;
import net.minecraft.world.item.crafting.MiteRules;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.neoforged.neoforge.event.entity.player.*;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;
import static net.neoforged.neoforge.common.NeoForge.EVENT_BUS;
import org.moddedmite.fishloader.builtin.highway.game.menu.AnvilWork;
import net.neoforged.neoforge.event.AnvilUpdateEvent;
import static net.minecraft.ItemStack.copyItemStack;
import static net.minecraft.ItemStack.areItemStacksEqual;

@Mixin(ContainerRepair.class)
public abstract class AnvilMenu implements AnvilWork {
    @Shadow private IInventory inputSlots, outputSlot;
    @Shadow private String repairedItemName;
    @Shadow private int stackSizeToBeUsedInRepair;
    @Shadow private int field_82861_i, field_82858_j, field_82859_k;
    @Unique private AnvilWork.Offer fish$offer;
    @Unique private int fish$wear = -1;
    @Unique private boolean fish$checking;
    @Unique private net.minecraft.core.HolderLookup.Provider fish$definitions;

    // Allow native book processing while retaining all native eligibility checks.
    @Redirect(method="updateRepairOutput", at=@At(value="INVOKE", target="Lnet/minecraft/ItemStack;isEnchantable()Z"))
    private boolean fish$bookTarget(ItemStack stack) {
        if (EnchantmentHelper.definitionEntries(stack, false).levels().isEmpty()) return stack.isEnchantable();
        var copy = stack.copy();
        var levels = EnchantmentHelper.getDataEnchantments(copy, false);
        for (var id : EnchantmentHelper.definitionEntries(copy, false).levels().keySet()) levels = levels.with(id, 0);
        EnchantmentHelper.setDataEnchantments(copy, false, levels);
        return copy.isEnchantable();
    }

    @Inject(method="updateRepairOutput",at=@At("RETURN"))
    private void fish$preview(CallbackInfo ci) {
        var menu = (ContainerRepair)(Object)this;
        if (menu.world.isRemote) return;
        fish$offer = null;
        fish$definitions = null;
        var left = inputSlots.getStackInSlot(0);
        if (left == null) return;
        var right = inputSlots.getStackInSlot(1);
        var original = outputSlot.getStackInSlot(0);
        int count = right == null ? 0 : stackSizeToBeUsedInRepair > 0 ? stackSizeToBeUsedInRepair : right.stackSize;
        var proposed = original;
        fish$repairBase=null;
        if (original!=null && right!=null && menu.isRepairing(false)) {
            var repair=new MiteRules.Repair(left,right,menu.player,menu.getBlockAnvil());
            fish$repairBase=original.copy();
            proposed=repair.finish(original.copy());
            fish$repairPreview=copyItemStack(proposed);
        }
        if (right != null && right.getItem() == Item.enchantedBook
                && (!EnchantmentHelper.definitionEntries(right, true).levels().isEmpty()
                || !EnchantmentHelper.definitionEntries(left, false).levels().isEmpty())) {
            fish$definitions = EnchantmentHelper.registries();
            proposed = EnchantmentHelper.mergeBook(fish$definitions, left, right, original);
            count = 1;
        } else if (right != null && right.getItem() == Item.bottleOfDisenchanting
                && !EnchantmentHelper.definitionEntries(left, false).levels().isEmpty()) {
            proposed = original == null ? left.copy() : original.copy();
            EnchantmentHelper.setDataEnchantments(proposed, false, ItemEnchantments.EMPTY);
            count = 1;
        }
        var event = EVENT_BUS.post(new AnvilUpdateEvent(menu.player,left.copy(),copyItemStack(right),repairedItemName,
                menu.getBlockAnvil(),copyItemStack(proposed),count,null));
        var result = event.getOutput();
        if (event.isCanceled() || result == null) {
            outputSlot.setInventorySlotContents(0,null);
            menu.detectAndSendChanges();
            return;
        }
        if (areItemStacksEqual(result,original) && count == event.getMaterialCost()
                && event.getRemainder() == null) return;
        if (left.stackSize != 1 || result.stackSize != 1 || event.getMaterialCost() < 0
                || event.getMaterialCost() > (right == null ? 0 : right.stackSize)
                || (event.getRemainder() != null && event.getMaterialCost() == 0)) {
            outputSlot.setInventorySlotContents(0,null);
            menu.detectAndSendChanges();
            return;
        }
        fish$offer = new AnvilWork.Offer(left.copy(),copyItemStack(right),result.copy(),repairedItemName,
                event.getMaterialCost(),copyItemStack(event.getRemainder()));
        outputSlot.setInventorySlotContents(0,result.copy());
        menu.detectAndSendChanges();
    }

    @Unique private AnvilCraftEvent.Pre fish$pending;
    @Unique private int fish$count;
    @Unique private ItemStack fish$return;

    @Unique private boolean fish$space(EntityPlayer p,boolean quick) {
        if (!quick) return true; // Container handles cursor merges, hotbar swaps and throwing.
        var menu = (ContainerRepair)(Object)this;
        var result = outputSlot.getStackInSlot(0);
        int needed = result.stackSize;
        for (int i=3;i<39;i++) {
            var stack = menu.getSlot(i).getStack();
            if (stack == null) return true;
            var copy = stack.copy();
            copy.stackSize = result.stackSize;
            if (ItemStack.areItemStacksEqual(copy,result)) needed -= Math.max(0,stack.getMaxStackSize()-stack.stackSize);
            if (needed <= 0) return true;
        }
        return false;
    }

    @Inject(method="transferStackInSlot",at=@At("HEAD"),cancellable=true)
    private void fish$shift(EntityPlayer p,int index,CallbackInfoReturnable<ItemStack> ci) {
        if (index == 2 && !fish$approve(p,true)) ci.setReturnValue(null);
    }

    public boolean fish$refreshDefinitions() {
        if (fish$definitions == null || fish$definitions == EnchantmentHelper.registries()) return false;
        // The native preview may synchronously call detectAndSendChanges again.
        fish$definitions = null;
        ((ContainerRepair)(Object)this).updateRepairOutput();
        return true;
    }

    public boolean fish$approve(EntityPlayer p,boolean quick) {
        var menu = (ContainerRepair)(Object)this;
        if (menu.world.isRemote) return true;
        if (fish$refreshDefinitions()) return false;
        if (fish$checking || menu.player != p || p.openContainer != menu || !menu.canInteractWith(p)) return false;
        fish$pending = null;
        fish$nativeWear = false;
        var left = copyItemStack(inputSlots.getStackInSlot(0));
        var right = copyItemStack(inputSlots.getStackInSlot(1));
        var output = copyItemStack(outputSlot.getStackInSlot(0));
        if (left == null || output == null || !fish$space(p,quick)) return false;
        if (fish$repairBase!=null) {
            var repair=new MiteRules.Repair(left,right,p,menu.getBlockAnvil());
            if (right==null || !menu.isRepairing(false) || menu.repair_fail_condition!=0
                    || !areItemStacksEqual(fish$repairPreview,repair.finish(fish$repairBase.copy()))) {
                menu.updateRepairOutput();
                return false;
            }
        }
        var offer = fish$offer;
        if (offer != null && (!areItemStacksEqual(left,offer.left()) || !areItemStacksEqual(right,offer.right())
                || !areItemStacksEqual(output,offer.output()) || !java.util.Objects.equals(repairedItemName,offer.name()))) return false;
        fish$checking = true;
        try {
            var event = EVENT_BUS.post(new AnvilCraftEvent.Pre(p,left.copy(),copyItemStack(right),output.copy(),-1));
            fish$wear = event.getAnvilDamage();
            boolean valid = (fish$definitions == null || fish$definitions == EnchantmentHelper.registries())
                    && !event.isCanceled() && fish$space(p,quick) && fish$offer == offer && menu == p.openContainer && menu.canInteractWith(p)
                    && areItemStacksEqual(left,inputSlots.getStackInSlot(0)) && areItemStacksEqual(right,inputSlots.getStackInSlot(1))
                    && areItemStacksEqual(output,outputSlot.getStackInSlot(0));
            if (valid) {
                fish$pending = new AnvilCraftEvent.Pre(p,left,right,output,fish$wear);
                fish$count = offer != null ? offer.count() : right == null ? 0
                        : stackSizeToBeUsedInRepair > 0 ? stackSizeToBeUsedInRepair : right.stackSize;
                fish$return = offer == null ? null : copyItemStack(offer.remainder());
            }
            return valid;
        } finally { fish$checking = false; }
    }

    @Unique private boolean fish$nativeWear;
    public int fish$damage(int original) {
        fish$nativeWear = true;
        if (fish$wear < 0) fish$wear = original;
        return fish$wear;
    }

    public boolean fish$finish(EntityPlayer p) {
        // This is the take callback, after approval and before either input is decremented.
        if (fish$pending != null && fish$count > 0)
            EVENT_BUS.post(new PlayerEvent.ItemSmithedEvent(p, inputSlots, fish$pending.getOutput().copy()));
        var offer = fish$offer;
        if (offer == null) return false;
        fish$offer = null;
        var right = offer.right();
        if (right != null && (right.stackSize -= offer.count()) == 0) right = null;
        inputSlots.setInventorySlotContents(0,null);
        inputSlots.setInventorySlotContents(1,right == null ? offer.remainder() : right);
        if (right != null && offer.remainder() != null) p.inventory.addItemStackToInventoryOrDropIt(offer.remainder());
        int x = field_82861_i, y = field_82858_j, z = field_82859_k;
        if (!fish$nativeWear && fish$wear > 0 && p.worldObj.getBlockTileEntity(x,y,z) instanceof TileEntityAnvil anvil)
            anvil.addDamage(p.worldObj,x,y,z,fish$wear);
        p.worldObj.playAuxSFX(1021,x,y,z,0);
        return true;
    }

    @Redirect(method="transferStackInSlot",at=@At(value="INVOKE",target="Lnet/minecraft/ItemStack;isRepairItem()Z"))
    private boolean fish$material(ItemStack item) {
        return item.isRepairItem() || item.getItem() instanceof net.neoforged.neoforge.common.extensions.IItemExtension ext
                && ext.isAnvilIngredient(item);
    }

    public void fish$done() {
        var pending = fish$pending;
        fish$pending = null;
        if (pending != null) EVENT_BUS.post(new AnvilCraftEvent.Post(pending,fish$count,Math.max(0,fish$wear),fish$return));
    }

    @Redirect(method="isRepairing", at=@At(value="INVOKE",
            target="Lnet/minecraft/ItemStack;areItemStacksEqual(Lnet/minecraft/ItemStack;Lnet/minecraft/ItemStack;ZZZZ)Z"))
    private boolean highway$combine(ItemStack left, ItemStack right, boolean a, boolean b, boolean c, boolean d) {
        if (right==null || !ItemStack.areItemStacksEqual(left,right,a,b,c,d)) return false;
        var context=highway$repair();
        boolean allowed=((net.neoforged.neoforge.common.extensions.IItemStackExtension)(Object)left).isCombineRepairable()
                && ((net.neoforged.neoforge.common.extensions.IItemStackExtension)(Object)right).isCombineRepairable();
        return MiteRules.item(left).canCombineForRepair(context,allowed);
    }

    @Redirect(method="isRepairing", at=@At(value="INVOKE", ordinal=0,
            target="Lnet/minecraft/Item;getMaterialForRepairs()Lnet/minecraft/Material;"))
    private Material highway$baseMaterial(Item item) { return inputSlots.getStackInSlot(0).getMaterialForRepairs(); }

    @Redirect(method="isRepairing", at=@At(value="INVOKE", ordinal=1,
            target="Lnet/minecraft/Item;getMaterialForRepairs()Lnet/minecraft/Material;"))
    private Material highway$ingredientMaterial(Item item) { return inputSlots.getStackInSlot(1).getMaterialForRepairs(); }

    // R196 bulk-writes the merged map, bypassing ItemStack.addEnchantment.
    @Inject(method="updateRepairOutput", cancellable=true, at=@At(value="INVOKE",
            target="Lnet/minecraft/EnchantmentHelper;setEnchantments(Ljava/util/Map;Lnet/minecraft/ItemStack;)V"))
    private void highway$upgrades(CallbackInfo ci,
            @com.llamalad7.mixinextras.sugar.Local(index=12) ItemStack output,
            @com.llamalad7.mixinextras.sugar.Local(index=13) java.util.Map<Integer,Integer> merged) {
        var original = net.minecraft.EnchantmentHelper.getEnchantmentsMap(output);
        var item = (net.neoforged.neoforge.common.extensions.IItemExtension)output.getItem();
        for (var entry : merged.entrySet()) {
            int previous = original.get(entry.getKey()) instanceof Integer value ? value : 0;
            if (entry.getValue() <= previous) continue;
            var enchantment = Enchantment.get(entry.getKey());
            if (enchantment == null) continue;
            int level = item.applyEnchantments(output, enchantment, entry.getValue());
            if (level <= previous || level > enchantment.getNumLevels()) {
                outputSlot.setInventorySlotContents(0, null);
                fish$offer = null;
                fish$definitions = null;
                ((ContainerRepair)(Object)this).detectAndSendChanges();
                ci.cancel();
                return;
            }
            entry.setValue(level);
        }
    }

    @Unique private ItemStack fish$repairBase,fish$repairPreview;
    @Unique private MiteRules.Repair highway$repair() {
        var menu=(ContainerRepair)(Object)this;
        return new MiteRules.Repair(inputSlots.getStackInSlot(0),inputSlots.getStackInSlot(1),
                menu.player,menu.getBlockAnvil());
    }

    @ModifyVariable(method="isRepairing",at=@At(value="STORE",ordinal=0),index=7)
    private boolean highway$repairMaterial(boolean allowed) {
        var context=highway$repair();
        var base=context.base();
        return context.ingredient()!=null && base.isItemDamaged() && base.hasRepairCost()
                && MiteRules.item(base).isRepairMaterial(context,allowed);
    }

    @com.llamalad7.mixinextras.injector.ModifyExpressionValue(method="isRepairing",
            at=@At(value="INVOKE",target="Lnet/minecraft/EntityPlayer;hasAnyOfTheseSkillsets([I)Z"))
    private boolean highway$repairSkill(boolean allowed) { return highway$repair().skills(allowed); }

    @com.llamalad7.mixinextras.injector.ModifyReturnValue(method="isRepairing",at=@At("RETURN"))
    private boolean highway$withoutSkills(boolean allowed) {
        return allowed && (((ContainerRepair)(Object)this).world.areSkillsEnabled() || highway$repair().skills(true));
    }

    @Redirect(method="updateRepairOutput",at=@At(value="INVOKE",target="Lnet/minecraft/ItemArmor;getRepairCost(Z)I"))
    private int highway$chain(ItemArmor armor,boolean flag) {
        var stack=inputSlots.getStackInSlot(0);
        return Math.max(1,MiteRules.item(stack).getChainRepairCost(stack,armor.getRepairCost(flag)));
    }

    @com.llamalad7.mixinextras.injector.ModifyExpressionValue(method="isRepairing",
            at=@At(value="INVOKE", ordinal=0, target="Lnet/minecraft/EntityPlayer;getMaxCraftingQuality(FLnet/minecraft/Item;[I)Lnet/minecraft/EnumQuality;"))
    private EnumQuality highway$qualityLimit2(EnumQuality limit) {
        return highway$repair().qualityLimit(limit);
    }
}
