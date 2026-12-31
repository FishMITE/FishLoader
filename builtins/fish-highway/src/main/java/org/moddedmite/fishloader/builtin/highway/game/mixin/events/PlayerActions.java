package org.moddedmite.fishloader.builtin.highway.game.mixin.events;

import net.minecraft.world.item.crafting.MiteRules;
import net.minecraft.world.entity.ai.attributes.Attributes;
import org.moddedmite.fishloader.builtin.highway.game.item.EquipmentRules;
import org.moddedmite.fishloader.builtin.highway.game.crafting.RuleScopes;
import net.minecraft.*;
import static net.minecraft.core.component.DataComponents.*;
import org.moddedmite.fishloader.builtin.highway.game.network.UseProgress;
import org.moddedmite.fishloader.builtin.highway.game.events.Placement;
import net.neoforged.neoforge.common.extensions.*;
import org.moddedmite.fishloader.builtin.highway.game.events.EntityPoses;
import net.neoforged.neoforge.event.entity.player.*;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;
import static net.neoforged.neoforge.common.NeoForge.EVENT_BUS;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent.*;
import org.moddedmite.fishloader.builtin.highway.game.events.TossHooks;
import com.llamalad7.mixinextras.injector.wrapoperation.*;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.core.BlockPos;
import org.moddedmite.fishloader.builtin.highway.game.Highway;

@Mixin(EntityPlayer.class)
public abstract class PlayerActions implements net.minecraft.world.item.ItemCooldowns.Owner, UseProgress.Receiver, EquipmentRules.ActiveUse {
    @Inject(method="applyEntityAttributes", at=@At("RETURN"))
    private void highway$miningAttributes(CallbackInfo ci) {
        fish$self().setEntityAttribute(Attributes.MINING_EFFICIENCY.value());
        fish$self().setEntityAttribute(Attributes.BLOCK_BREAK_SPEED.value());
    }

    @Shadow protected abstract void onItemUseFinish();
    @Unique private final net.minecraft.world.item.ItemCooldowns highway$tracker =
            new net.minecraft.world.item.ItemCooldowns((EntityPlayer)(Object)this);
    @Override public net.minecraft.world.item.ItemCooldowns highway$cooldowns() { return highway$tracker; }

    @Inject(method="onUpdate", at=@At("HEAD"))
    private void highway$expire(CallbackInfo ci) { highway$tracker.tick(); }

    @Inject(method="updateItemUse", at=@At("HEAD"), cancellable=true)
    private void highway$useSound(ItemStack stack, int count, CallbackInfo ci) {
        var use = stack.get(net.minecraft.core.component.DataComponents.CONSUMABLE);
        if (use != null && !use.hasConsumeParticles()) {
            String sound = use.sound().map(s -> s.value().location().toString()).orElse(
                    use.animation() == net.minecraft.world.item.ItemUseAnimation.DRINK ? "random.drink" : "random.eat");
            fish$self().playSound(sound, 1, 1);
            ci.cancel();
        }
    }
    @ModifyArg(method="updateItemUse", at=@At(value="INVOKE",
            target="Lnet/minecraft/EntityPlayer;playSound(Ljava/lang/String;FF)V"), index=0)
    private String highway$sound(String original) {
        var use = itemInUse == null ? null : itemInUse.get(net.minecraft.core.component.DataComponents.CONSUMABLE);
        return use == null ? original : use.sound().map(s -> s.value().location().toString()).orElse(original);
    }

    @Shadow protected ItemStack itemInUse;
    @Shadow protected int itemInUseCount;
    @Unique private EntityPlayer fish$self() { return (EntityPlayer)(Object)this; }

    @Inject(method="joinEntityItemWithWorld", at=@At("HEAD"), cancellable=true)
    private void highway$captureToss(EntityItem item, CallbackInfo ci) {
        var drops = ((net.neoforged.neoforge.common.extensions.IEntityExtension)fish$self()).captureDrops();
        if (drops != null) {
            drops.add(item);
            ci.cancel();
        }
    }

    @Inject(method="dropOneItem", at=@At("HEAD"), cancellable=true)
    private void highway$canDrop(boolean all, CallbackInfoReturnable<EntityItem> ci) {
        var held = fish$self().getHeldItemStack();
        if (held != null && !((IItemStackExtension)(Object)held).onDroppedByPlayer(fish$self())) ci.setReturnValue(null);
    }

    @Redirect(method="fall", at=@At(value="FIELD", target="Lnet/minecraft/PlayerCapabilities;allowFlying:Z"))
    private boolean highway$mayFly(PlayerCapabilities abilities) { return ((IPlayerExtension)this).mayFly(); }

    @WrapOperation(method="dropOneItem", at=@At(value="INVOKE",
            target="Lnet/minecraft/EntityPlayer;dropPlayerItemWithRandomChoice(Lnet/minecraft/ItemStack;Z)Lnet/minecraft/EntityItem;"))
    private EntityItem fish$dropOne(EntityPlayer player, ItemStack stack, boolean random, Operation<EntityItem> drop) {
        return TossHooks.toss(stack, () -> drop.call(player, stack, random));
    }

    @Inject(method="dropPlayerItemWithRandomChoice", at=@At(value="INVOKE",
            target="Lnet/minecraft/EntityPlayer;joinEntityItemWithWorld(Lnet/minecraft/EntityItem;)V"), cancellable=true)
    private void fish$toss(ItemStack stack, boolean random, CallbackInfoReturnable<EntityItem> ci, @Local EntityItem item) {
        if (TossHooks.cancelled(fish$self(), stack, item)) ci.setReturnValue(null);
    }

    @ModifyExpressionValue(method="getDamageVsBlock", at=@At(value="INVOKE",
            target="Lnet/minecraft/EntityPlayer;getRelativeStrVsBlock(IIIZ)F"))
    private float fish$speed(float original, int x, int y, int z, boolean flag) {
        var player = fish$self();
        original *= (float)player.getEntityAttributeValue(Attributes.BLOCK_BREAK_SPEED.value());
        var event = EVENT_BUS.post(new PlayerEvent.BreakSpeed(player,
                Highway.getBlockState(player.worldObj, x, y, z), original, new BlockPos(x,y,z)));
        return event.isCanceled() || !Float.isFinite(event.getNewSpeed()) ? 0 : Math.max(0, event.getNewSpeed());
    }

    @Shadow protected static int getExperienceRequired(int level) { throw new AssertionError(); }

    @WrapMethod(method="addExperience(IZZ)V")
    private void fish$xp(int amount, boolean heal, boolean quiet, Operation<Void> original) {
        var player = fish$self();
        if (player.worldObj.isRemote) {
            original.call(amount, heal, quiet);
            return;
        }
        var change = EVENT_BUS.post(new PlayerXpEvent.XpChange(player, amount));
        if (change.isCanceled()) return;
        int current = player.experience;
        // R196 uses MAX_VALUE as a sentinel above the last attainable level.
        int total = Math.clamp((long)current + change.getAmount(), getExperienceRequired(-40), Integer.MAX_VALUE - 1);
        int before = player.getExperienceLevel(current);
        int after = player.getExperienceLevel(total);
        if (before != after) {
            var levels = EVENT_BUS.post(new PlayerXpEvent.LevelChange(player, after - before));
            if (levels.isCanceled()) return;
            int target = Math.clamp((long)before + levels.getLevels(), player.inCreativeMode() ? 0 : -40,
                    EntityPlayer.getHighestPossibleLevel());
            if (target != after) {
                long progress = Math.max(0, total - getExperienceRequired(after));
                total = (int)Math.min(getExperienceRequired(target) + progress, getExperienceRequired(target + 1) - 1L);
            }
        }
        if (total != current) original.call(Math.clamp((long)total - current, Integer.MIN_VALUE, Integer.MAX_VALUE), heal, quiet);
    }

    @Unique private int highway$slot = -1;
    @Unique private ItemStack highway$started;

    @Unique private void highway$remember(ItemStack stack) {
        highway$slot = fish$self().inventory.currentItem;
        highway$started = stack.copy();
    }

    @Override public void highway$progress(int remaining) {
        var player = fish$self();
        if (!player.worldObj.isRemote) return;
        if (remaining == 0) {
            if (player.isUsingItem()) player.clearItemInUse();
        } else {
            itemInUse = player.getHeldItemStack();
            itemInUseCount = remaining;
            highway$remember(itemInUse);
        }
    }

    @Inject(method="clearItemInUse", at=@At("HEAD"))
    private void highway$forget(CallbackInfo ci) {
        highway$slot = -1;
        highway$started = null;
    }

    @Unique private boolean highway$valid(ItemStack stack) {
        var p = fish$self();
        if (stack == null || stack.stackSize <= 0 || highway$tracker.isOnCooldown(stack)) return false;
        if (highway$started == null) return stack == itemInUse;
        if (highway$slot != p.inventory.currentItem) return false;
        if ((itemInUse != stack || highway$started.getItem() != stack.getItem()
                || highway$started.getItemSubtype() != stack.getItemSubtype())
                && !((IItemStackExtension)(Object)highway$started).canContinueUsing(stack)) return false;
        return org.moddedmite.fishloader.builtin.highway.game.item.ItemUse.sameUse(highway$started, stack);
    }

    @Inject(method="setHeldItemInUse",at=@At(value="FIELD",target="Lnet/minecraft/EntityPlayer;itemInUseCount:I",
            shift=At.Shift.AFTER),cancellable=true)
    private void fish$start(CallbackInfoReturnable<Boolean> ci) {
        var p = fish$self();
        var stack = itemInUse;
        int slot = p.inventory.currentItem;
        int duration = itemInUseCount;
        if (!p.worldObj.isRemote) {
            var event = EVENT_BUS.post(new Start(p, stack, duration, null));
            if (event.isCanceled() || event.getDuration() < 0 || event.getDuration() == 0 && duration != 0
                    || itemInUse != stack || p.getHeldItemStack() != stack || p.inventory.currentItem != slot
                    || highway$tracker.isOnCooldown(stack)) {
                p.clearItemInUse();
                p.cancelRightClick();
                UseProgress.send(p, stack, slot, 0);
                ci.setReturnValue(false);
                return;
            }
            itemInUseCount = event.getDuration();
            if (duration != itemInUseCount) UseProgress.send(p, stack, slot, itemInUseCount);
        }
        highway$remember(stack);
        if (Placement.capturing(p.worldObj)) {
            Placement.afterRollback(p.worldObj, () -> {
                if (itemInUse == stack) {
                    p.clearItemInUse();
                    UseProgress.send(p, stack, slot, 0);
                }
            });
        }
        if (itemInUseCount == 0 && stack.has(CONSUMABLE)) {
            Placement.afterCommit(p.worldObj, () -> {
                if (itemInUse != stack) return;
                if (p.getHeldItemStack() == stack && highway$valid(stack)) onItemUseFinish();
                else highway$interrupt(stack);
            });
            ci.setReturnValue(true);
        }
    }

    @Override public void highway$interrupt(ItemStack stack) {
        var p = fish$self();
        int slot = highway$slot;
        if (!p.worldObj.isRemote) UseProgress.send(p, stack, slot, 0);
        if (p.worldObj.isRemote || !EVENT_BUS.post(new Stop(p, stack, itemInUseCount, null)).isCanceled())
            ((IItemStackExtension)(Object)stack).onStopUsing(p, itemInUseCount);
        p.clearItemInUse();
    }

    @Redirect(method="onUpdate",at=@At(value="FIELD",target="Lnet/minecraft/EntityPlayer;itemInUse:Lnet/minecraft/ItemStack;",ordinal=0))
    private ItemStack fish$tick(EntityPlayer p) {
        var stack = p.getItemInUse();
        if (stack == null) return null;
        var next = p.getHeldItemStack();
        if (!highway$valid(next)) {
            highway$interrupt(stack);
            return null;
        }
        itemInUse = next;
        if (p.worldObj.isRemote) return next;
        var event = EVENT_BUS.post(new Tick(p, next, itemInUseCount, null));
        if (itemInUse != next) return null;
        if (event.isCanceled() || event.getDuration() <= 0 || p.getHeldItemStack() != next
                || !highway$valid(next) || next.has(CONSUMABLE) && !p.canIngest(next)) {
            highway$interrupt(next);
            return null;
        }
        ((IItemStackExtension)(Object)next).onUseTick(p.worldObj, p, event.getDuration());
        if (itemInUse != next) return null;
        if (p.getHeldItemStack() != next || !highway$valid(next)) {
            highway$interrupt(next);
            return null;
        }
        if (event.getDuration() != itemInUseCount) {
            itemInUseCount = event.getDuration();
            UseProgress.send(p, next, highway$slot, itemInUseCount - 1);
            p.sendPacketToAssociatedPlayers(new Packet85SimpleSignal(EnumSignal.item_in_use)
                    .setInteger(itemInUseCount - 1).setEntityID(p), false);
        }
        return next;
    }

    @Inject(method="stopUsingItem(Z)V",at=@At("HEAD"),cancellable=true)
    private void fish$stop(boolean flag, CallbackInfo ci) {
        var p = fish$self();
        var stack = itemInUse;
        if (stack == null) return;
        if (!highway$valid(p.getHeldItemStack())) {
            highway$interrupt(stack);
            ci.cancel();
            return;
        }
        itemInUse = p.getHeldItemStack();
        if (!p.worldObj.isRemote && EVENT_BUS.post(new Stop(p,itemInUse,itemInUseCount,null)).isCanceled()) {
            p.clearItemInUse();
            ci.cancel();
        } else if (itemInUse != null) {
            ((IItemStackExtension)(Object)itemInUse).onStopUsing(p, itemInUseCount);
        }
    }

    @Redirect(method="onItemUseFinish",at=@At(value="INVOKE",
            target="Lnet/minecraft/ItemStack;onItemUseFinish(Lnet/minecraft/World;Lnet/minecraft/EntityPlayer;)V"))
    private void fish$finish(ItemStack item, World world, EntityPlayer p) {
        if (world.isRemote) return;
        int slot = p.inventory.currentItem;
        var before = item.copy();
        item.onItemUseFinish(world, p);
        Placement.afterCommit(world, () -> {
            var current = p.inventory.mainInventory[slot];
            var result = EVENT_BUS.post(new Finish(p, before, 0, current)).getResultStack();
            if (result != current && current == p.inventory.mainInventory[slot])
                p.inventory.setInventorySlotContents(slot, result);
        });
    }

    @ModifyArg(method = "getTranslatedEntityName", index = 1, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/ScorePlayerTeam;formatPlayerName(Lnet/minecraft/Team;Ljava/lang/String;)Ljava/lang/String;"))
    private String highway$name(String username) {
        return EVENT_BUS.post(new PlayerEvent.NameFormat(fish$self(), username)).getDisplayname();
    }

    @WrapMethod(method = "setSizeProne")
    private void highway$prone(Operation<Void> original) {
        ScopedValue.where(EntityPoses.PRONE, fish$self()).run(() -> original.call());
    }

    @WrapMethod(method="getCurrentPlayerStrVsBlock")
    private float highway$tool(int x,int y,int z,boolean use,Operation<Float> original) {
        var player=fish$self();
        var stack=player.getHeldItemStack();
        if (stack==null || !use) return original.call(x,y,z,use);
        var state=org.moddedmite.fishloader.builtin.highway.game.Highway.getBlockState(player.worldObj,x,y,z);
        if (state.isAir()) return original.call(x,y,z,use);
        var context=new MiteRules.Harvest(stack,state,player.worldObj,new net.minecraft.core.BlockPos(x,y,z),player);
        return ScopedValue.where(RuleScopes.TOOL,context).call(() -> original.call(x,y,z,use));
    }

    @WrapMethod(method="canIngest(Lnet/minecraft/ItemStack;)Z")
    private boolean highway$edible(ItemStack stack,Operation<Boolean> original) {
        if (stack==null || highway$tracker.isOnCooldown(stack)) return false;
        var player=fish$self();
        boolean allowed=ScopedValue.where(RuleScopes.MEAL,new RuleScopes.Meal(stack,player)).call(() -> original.call(stack));
        return MiteRules.item(stack).canConsume(stack,player,allowed);
    }


    @Redirect(method="canIngest(Lnet/minecraft/Item;I)Z",at=@At(value="INVOKE",target="Lnet/minecraft/Item;getSatiation(Lnet/minecraft/EntityPlayer;)I"))
    private int highway$foodSatiation(Item item,EntityPlayer consumer) {
        var food=RuleScopes.meal(item,fish$self());
        return food==null ? item.getSatiation(consumer) : food.satiation();
    }

    @Redirect(method="canIngest(Lnet/minecraft/Item;I)Z",at=@At(value="INVOKE",target="Lnet/minecraft/Item;getNutrition()I"))
    private int highway$foodNutrition(Item item) {
        var food=RuleScopes.meal(item,fish$self());
        return food==null ? item.getNutrition() : food.nutrition();
    }

    @Redirect(method="canIngest(Lnet/minecraft/Item;I)Z",at=@At(value="INVOKE",target="Lnet/minecraft/Item;getSugarContent()I"))
    private int highway$foodSugarContent(Item item) {
        var food=RuleScopes.meal(item,fish$self());
        return food==null ? item.getSugarContent() : food.sugar();
    }

    @Redirect(method="canIngest(Lnet/minecraft/Item;I)Z",at=@At(value="INVOKE",target="Lnet/minecraft/Item;getProtein()I"))
    private int highway$foodProtein(Item item) {
        var food=RuleScopes.meal(item,fish$self());
        return food==null ? item.getProtein() : food.protein();
    }

    @Redirect(method="canIngest(Lnet/minecraft/Item;I)Z",at=@At(value="INVOKE",target="Lnet/minecraft/Item;getPhytonutrients()I"))
    private int highway$foodPhytonutrients(Item item) {
        var food=RuleScopes.meal(item,fish$self());
        return food==null ? item.getPhytonutrients() : food.phytonutrients();
    }

    @Redirect(method="getMaxCraftingQuality",at=@At(value="INVOKE",
            target="Lnet/minecraft/EntityPlayer;getCraftingExperienceCost(F)I"))
    private int highway$qualityCost(EntityPlayer player,float difficulty,@Local(index=4) int ordinal) {
        if (!RuleScopes.QUALITY.isBound()) return player.getCraftingExperienceCost(difficulty);
        var query=RuleScopes.QUALITY.get();
        var selected=query.output().copy();
        selected.setQuality(EnumQuality.values()[ordinal]);
        var candidate=new MiteRules.Craft(player,query.menu(),query.recipe(),selected);
        return candidate.experience(candidate.difficulty(selected.getQuality()));
    }

    @Unique private boolean highway$checkedIngestion;

    @WrapOperation(method="checkForIngestion", at=@At(value="INVOKE", target="Lnet/minecraft/EntityPlayer;setHeldItemInUse()Z"))
    private boolean highway$beginIngestion(EntityPlayer player, Operation<Boolean> original) {
        highway$checkedIngestion = true;
        try { return original.call(player); }
        finally { highway$checkedIngestion = false; }
    }

    @Inject(method="setHeldItemInUse", at=@At("HEAD"), cancellable=true)
    private void highway$checkCooldown(CallbackInfoReturnable<Boolean> ci) {
        var player = fish$self();
        var stack = player.getHeldItemStack();
        if (stack == null || stack.stackSize <= 0 || highway$tracker.isOnCooldown(stack)
                || player.isUsingItem() || !highway$checkedIngestion && stack.has(CONSUMABLE) && !player.canIngest(stack))
            ci.setReturnValue(false);
    }

    @Redirect(method="canIngest(Lnet/minecraft/Item;I)Z", at=@At(value="INVOKE", target="Lnet/minecraft/Item;isIngestable(I)Z"))
    private boolean highway$ingestible(Item item, int subtype) {
        return RuleScopes.meal(item,fish$self()) == null ? item.isIngestable(subtype) : RuleScopes.MEAL.get().stack().isIngestable();
    }

    @Redirect(method="canIngest(Lnet/minecraft/Item;I)Z", at=@At(value="INVOKE", target="Lnet/minecraft/Item;isAlwaysEdible()Z"))
    private boolean highway$alwaysEdible(Item item) {
        return RuleScopes.meal(item,fish$self()) == null ? item.isAlwaysEdible() : RuleScopes.MEAL.get().stack().isAlwaysEdible();
    }

    @Inject(method="convertOneOfHeldItem", at=@At("HEAD"), cancellable=true)
    private void highway$remainder(ItemStack original, CallbackInfo ci) {
        if (org.moddedmite.fishloader.builtin.highway.game.item.ItemUse.convert(fish$self())) ci.cancel();
    }

    @Inject(method="isBlocking", at=@At("HEAD"), cancellable=true)
    private void highway$blocking(CallbackInfoReturnable<Boolean> ci) {
        if (itemInUse != null && itemInUse.has(BLOCKS_ATTACKS))
            ci.setReturnValue(itemInUse == fish$self().getHeldItemStack() && highway$valid(itemInUse)
                    && fish$self().getItemInUseDuration() >= Math.round(itemInUse.get(BLOCKS_ATTACKS).blockDelaySeconds() * 20)
                    && itemInUse.getItemInUseAction(fish$self()) == EnumItemInUseAction.BLOCK);
    }

    @Inject(method="isCurrentToolAdventureModeExempt", at=@At("HEAD"), cancellable=true)
    private void highway$canBreak(int x, int y, int z, CallbackInfoReturnable<Boolean> ci) {
        var p = fish$self();
        var held = p.getHeldItemStack();
        if (p.capabilities.allowEdit) return;
        var rule = held == null ? null : held.get(CAN_BREAK);
        ci.setReturnValue(rule != null && rule.test(p.worldObj,x,y,z));
    }

    @Inject(method="canPlayerEdit", at=@At("HEAD"), cancellable=true)
    private void highway$canPlace(int x, int y, int z, ItemStack held, CallbackInfoReturnable<Boolean> ci) {
        var p = fish$self();
        if (!p.capabilities.allowEdit)
            ci.setReturnValue(EquipmentRules.mayPlace(p,held,x,y,z));
    }

    @WrapOperation(method="getCurrentPlayerStrVsBlock", at=@At(value="INVOKE",
            target="Lnet/minecraft/Item;getStrVsBlock(Lnet/minecraft/Block;I)F"))
    private float highway$heldStrength(Item item, Block block, int meta, Operation<Float> original) {
        var context = RuleScopes.tool(item, block);
        float strength = context != null && context.player() == fish$self()
                ? context.tool().getStrVsBlock(block, meta) : original.call(item, block, meta);
        return strength > 1 ? strength + (float)fish$self().getEntityAttributeValue(Attributes.MINING_EFFICIENCY.value()) : strength;
    }
}
