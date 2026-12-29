package org.moddedmite.fishloader.builtin.highway.game.mixin.runtime;

import java.util.Arrays;
import net.minecraft.MapColor;
import net.minecraft.Material;
import net.minecraft.StatCollector;
import net.minecraft.core.registries.BuiltInRegistries;
import net.neoforged.neoforge.common.extensions.IMaterialExtension;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Material.class)
public abstract class MaterialMixin implements IMaterialExtension {
    @Unique private float highway$damage = Float.NaN;
    @Unique private float highway$efficiency = Float.NaN;
    @Unique private int highway$protection = -1;

    @Inject(method = "<init>(Ljava/lang/String;Lnet/minecraft/MapColor;)V", at = @At(value = "FIELD",
            target = "Lnet/minecraft/Material;materials:[Lnet/minecraft/Material;", shift = At.Shift.BEFORE))
    private void highway$growMaterialTable(String name, MapColor color, CallbackInfo ci) {
        if (Material.num_materials >= Material.materials.length) {
            Material.materials = Arrays.copyOf(Material.materials, Material.materials.length * 2);
        }
    }

    @Override
    public Material setDamageVsEntity(float damage) {
        if (!Float.isFinite(damage) || damage < 0) throw new IllegalArgumentException("Invalid material damage: " + damage);
        highway$damage = damage;
        return (Material) (Object) this;
    }

    @Override
    public Material setHarvestEfficiency(float efficiency) {
        if (!Float.isFinite(efficiency) || efficiency < 0) {
            throw new IllegalArgumentException("Invalid material harvest efficiency: " + efficiency);
        }
        highway$efficiency = efficiency;
        return (Material) (Object) this;
    }

    @Override
    public Material setArmorProtection(int protection) {
        if (protection < 0) throw new IllegalArgumentException("Invalid material armor protection: " + protection);
        highway$protection = protection;
        return (Material) (Object) this;
    }

    @Override
    public float getCustomHarvestEfficiency() {
        return highway$efficiency;
    }

    @Override
    public int getCustomArmorProtection() {
        return highway$protection;
    }

    @Inject(method = "getDamageVsEntity", at = @At("HEAD"), cancellable = true)
    private void highway$customDamage(CallbackInfoReturnable<Float> ci) {
        if (!Float.isNaN(highway$damage)) ci.setReturnValue(highway$damage);
    }

    @Inject(method = "getLocalizedName", at = @At("HEAD"), cancellable = true)
    private void highway$modernTranslation(CallbackInfoReturnable<String> ci) {
        var id = BuiltInRegistries.MATERIAL.getKey((Material) (Object) this);
        if (id == null) return;
        String key = "material." + id.getNamespace() + "." + id.getPath();
        if (StatCollector.func_94522_b(key)) ci.setReturnValue(StatCollector.translateToLocal(key));
    }

    @org.spongepowered.asm.mixin.Shadow protected int min_harvest_level;

    @Override public int getToolHarvestLevel() {
        return min_harvest_level == 0 || ((Material)(Object)this).isMetal()
                ? min_harvest_level : min_harvest_level - 1;
    }
}
