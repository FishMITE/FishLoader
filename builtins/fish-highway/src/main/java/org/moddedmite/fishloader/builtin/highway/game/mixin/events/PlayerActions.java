package org.moddedmite.fishloader.builtin.highway.game.mixin.events;

import net.minecraft.world.item.crafting.MiteRules;
import org.moddedmite.fishloader.builtin.highway.game.crafting.RuleScopes;
import net.minecraft.*;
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
public abstract class PlayerActions implements net.minecraft.world.item.ItemCooldowns.Owner {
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
            String sound = !use.sound().isEmpty() ? use.sound() : use.drink() ? "random.drink" : "random.eat";
            fish$self().playSound(sound, 1, 1);
            ci.cancel();
        }
    }
    @ModifyArg(method="updateItemUse", at=@At(value="INVOKE",
            target="Lnet/minecraft/EntityPlayer;playSound(Ljava/lang/String;FF)V"), index=0)
    private String highway$sound(String original) {
        var use = itemInUse == null ? null : itemInUse.get(net.minecraft.core.component.DataComponents.CONSUMABLE);
        return use == null || use.sound().isEmpty() ? original : use.sound();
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

    @Inject(method="setHeldItemInUse",at=@At(value="FIELD",target="Lnet/minecraft/EntityPlayer;itemInUseCount:I",
            shift=At.Shift.AFTER),cancellable=true)
    private void fish$start(CallbackInfoReturnable<Boolean> ci) {
        var p = fish$self();
        if (p.worldObj.isRemote) return;
        var event = EVENT_BUS.post(new Start(p,p.getItemInUse(),itemInUseCount,null));
        if (event.isCanceled() || event.getDuration() < 1) {
            p.clearItemInUse();
            ci.setReturnValue(false);
        } else itemInUseCount = event.getDuration();
    }

    @Redirect(method="onUpdate",at=@At(value="FIELD",target="Lnet/minecraft/EntityPlayer;itemInUse:Lnet/minecraft/ItemStack;",ordinal=0))
    private ItemStack fish$tick(EntityPlayer p) {
        var stack = p.getItemInUse();
        if (stack == null) return null;
        var next = p.getHeldItemStack();
        if (stack != next && next != null && ((IItemStackExtension)(Object)stack).canContinueUsing(next)) {
            itemInUse = next;
            stack = next;
        }
        if (p.worldObj.isRemote || stack != next) return stack;
        var event = EVENT_BUS.post(new Tick(p,stack,itemInUseCount,null));
        if (event.isCanceled()) { p.clearItemInUse(); return null; }
        itemInUseCount = Math.max(1,event.getDuration());
        return stack;
    }

    @Inject(method="stopUsingItem(Z)V",at=@At("HEAD"),cancellable=true)
    private void fish$stop(boolean flag, CallbackInfo ci) {
        var p = fish$self();
        if (!p.worldObj.isRemote && p.getItemInUse() != null &&
                EVENT_BUS.post(new Stop(p,p.getItemInUse(),itemInUseCount,null)).isCanceled()) {
            p.clearItemInUse();
            ci.cancel();
        } else if (p.getItemInUse() != null) {
            ((IItemStackExtension)(Object)p.getItemInUse()).onStopUsing(p, itemInUseCount);
        }
    }

    @Redirect(method="onItemUseFinish",at=@At(value="INVOKE",
            target="Lnet/minecraft/ItemStack;onItemUseFinish(Lnet/minecraft/World;Lnet/minecraft/EntityPlayer;)V"))
    private void fish$finish(ItemStack item, World world, EntityPlayer p) {
        if (world.isRemote) { item.onItemUseFinish(world,p); return; }
        var before = item.copy();
        org.moddedmite.fishloader.builtin.highway.game.item.ItemUse.run(p, item, true, () -> {
            item.onItemUseFinish(world,p);
            return true;
        });
        var result = EVENT_BUS.post(new Finish(p,before,0,p.getHeldItemStack())).getResultStack();
        if (result != p.getHeldItemStack()) p.setHeldItemStack(result);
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

    @Inject(method="setHeldItemInUse", at=@At("HEAD"), cancellable=true)
    private void highway$checkCooldown(CallbackInfoReturnable<Boolean> ci) {
        var player = fish$self();
        var stack = player.getHeldItemStack();
        if (highway$tracker.isOnCooldown(stack)) { ci.setReturnValue(false); return; }
        var use = stack == null ? null : stack.get(net.minecraft.core.component.DataComponents.CONSUMABLE);
        if (use == null || use.ticks() != 0 || player.isUsingItem()) return;
        if (player.worldObj.isRemote) { ci.setReturnValue(true); return; }
        var event = EVENT_BUS.post(new Start(player, stack, 0, null));
        if (event.isCanceled() || player.getHeldItemStack() != stack) { ci.setReturnValue(false); return; }
        itemInUse = stack;
        itemInUseCount = event.getDuration();
        if (itemInUseCount <= 0) onItemUseFinish();
        ci.setReturnValue(true);
    }

    @Redirect(method="canIngest(Lnet/minecraft/Item;I)Z", at=@At(value="INVOKE", target="Lnet/minecraft/Item;isIngestable(I)Z"))
    private boolean highway$ingestible(Item item, int subtype) {
        return RuleScopes.meal(item,fish$self()) == null ? item.isIngestable(subtype) : RuleScopes.MEAL.get().stack().isIngestable();
    }

    @Redirect(method="canIngest(Lnet/minecraft/Item;I)Z", at=@At(value="INVOKE", target="Lnet/minecraft/Item;isAlwaysEdible()Z"))
    private boolean highway$alwaysEdible(Item item) {
        return RuleScopes.meal(item,fish$self()) == null ? item.isAlwaysEdible() : RuleScopes.MEAL.get().stack().isAlwaysEdible();
    }

    @ModifyVariable(method="convertOneOfHeldItem", at=@At("HEAD"), argsOnly=true)
    private ItemStack highway$remainder(ItemStack original) {
        return org.moddedmite.fishloader.builtin.highway.game.item.ItemUse.convert(fish$self(), original);
    }

    @Inject(method="isBlocking", at=@At("HEAD"), cancellable=true)
    private void highway$blocking(CallbackInfoReturnable<Boolean> ci) {
        if (itemInUse != null && itemInUse.has(net.minecraft.core.component.DataComponents.BLOCKS_ATTACKS))
            ci.setReturnValue(itemInUse == fish$self().getHeldItemStack()
                    && itemInUse.getItemInUseAction(fish$self()) == EnumItemInUseAction.BLOCK);
    }

    @Inject(method="isCurrentToolAdventureModeExempt", at=@At("HEAD"), cancellable=true)
    private void highway$canBreak(int x, int y, int z, CallbackInfoReturnable<Boolean> ci) {
        var p = fish$self();
        var held = p.getHeldItemStack();
        if (p.capabilities.allowEdit || held == null) return;
        var rule = held.get(net.minecraft.core.component.DataComponents.CAN_BREAK);
        if (rule != null) ci.setReturnValue(rule.test(p.worldObj,x,y,z));
    }

    @Inject(method="canPlayerEdit", at=@At("HEAD"), cancellable=true)
    private void highway$canPlace(int x, int y, int z, ItemStack held, CallbackInfoReturnable<Boolean> ci) {
        var p = fish$self();
        if (p.capabilities.allowEdit || held == null) return;
        var rule = held.get(net.minecraft.core.component.DataComponents.CAN_PLACE_ON);
        if (rule != null) ci.setReturnValue(org.moddedmite.fishloader.builtin.highway.game.item.EquipmentRules.mayPlace(p, held, rule, x,y,z));
    }
}
