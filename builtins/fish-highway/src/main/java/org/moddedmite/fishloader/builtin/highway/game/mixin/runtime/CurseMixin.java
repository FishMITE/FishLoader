package org.moddedmite.fishloader.builtin.highway.game.mixin.runtime;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Random;
import net.minecraft.Curse;
import net.minecraft.StatCollector;
import net.minecraft.StringHelper;
import net.minecraft.core.registries.BuiltInRegistries;
import net.neoforged.neoforge.common.extensions.ICurseExtension;
import org.moddedmite.fishloader.builtin.highway.game.registry.LegacyEffectSlots;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Curse.class)
public abstract class CurseMixin implements ICurseExtension {
    @Unique private boolean highway$randomlySelectable = true;

    @Inject(method = "<clinit>", at = @At("RETURN"))
    private static void highway$expandCurseTable(CallbackInfo ci) {
        if (Curse.cursesList.length < 128) {
            Curse.cursesList = Arrays.copyOf(Curse.cursesList, 128);
        }
    }

    @ModifyVariable(method = "<init>(ILjava/lang/String;)V", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private static int highway$allocateLegacyCurseSlot(int requested) {
        return LegacyEffectSlots.curse(requested);
    }

    @Override
    public boolean isRandomlySelectable() {
        var def = definition();
        return def == (Object) this ? highway$randomlySelectable : ((ICurseExtension) (Object) def).isRandomlySelectable();
    }

    @Override
    public Curse setRandomlySelectable(boolean selectable) {
        var def = definition();
        if (def != (Object) this) return ((ICurseExtension) (Object) def).setRandomlySelectable(selectable);
        highway$randomlySelectable = selectable;
        return (Curse) (Object) this;
    }

    @Inject(method = "getRandomCurse", at = @At(value = "FIELD",
            target = "Lnet/minecraft/Curse;cursesList:[Lnet/minecraft/Curse;", ordinal = 0), cancellable = true)
    private static void highway$selectRandomCurse(Random random, CallbackInfoReturnable<Curse> ci) {
        var candidates = new ArrayList<Curse>();
        for (int i = 1; i < Curse.cursesList.length; i++) {
            var curse = Curse.cursesList[i];
            if (curse != null && ((ICurseExtension) (Object) curse).isRandomlySelectable()) {
                candidates.add(curse);
            }
        }
        if (candidates.isEmpty()) throw new IllegalStateException("No randomly selectable MITE curses");
        ci.setReturnValue(candidates.get(random.nextInt(candidates.size())));
    }

    @Inject(method = "getTitle", at = @At("HEAD"), cancellable = true)
    private void highway$modernTitle(CallbackInfoReturnable<String> ci) {
        var def = definition();
        var id = BuiltInRegistries.CURSE.getKey(def);
        if (id != null) {
            String key = "curse." + id.getNamespace() + "." + id.getPath();
            if (StatCollector.func_94522_b(key)) {
                ci.setReturnValue(StatCollector.translateToLocal(key));
                return;
            }
        }
        if (def != (Object) this) ci.setReturnValue(def.getTitle());
    }

    @Inject(method = "getTooltip", at = @At("HEAD"), cancellable = true)
    private void highway$modernTooltip(CallbackInfoReturnable<String[]> ci) {
        var def = definition();
        var id = BuiltInRegistries.CURSE.getKey(def);
        if (id != null) {
            String key = "curse." + id.getNamespace() + "." + id.getPath() + ".desc";
            if (StatCollector.func_94522_b(key)) {
                ci.setReturnValue(StringHelper.explode(StatCollector.translateToLocal(key), "\\|"));
                return;
            }
        }
        if (def != (Object) this) ci.setReturnValue(def.getTooltip());
    }
}
