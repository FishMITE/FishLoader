package org.moddedmite.fishloader.builtin.highway.game.mixin.runtime;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.FontRenderer;
import net.minecraft.GuiBeacon;
import net.minecraft.Item;
import net.minecraft.ItemStack;
import net.minecraft.RenderItem;
import net.minecraft.TextureManager;
import net.minecraft.TileEntityBeacon;
import net.minecraft.resources.ResourceKey;
import org.moddedmite.fishloader.builtin.highway.game.MiteDataMaps;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

import static net.minecraft.core.registries.BuiltInRegistries.ITEM;

@Mixin(GuiBeacon.class)
abstract class BeaconScreenMixin {
    @Shadow private TileEntityBeacon beacon;
    @Unique private final List<Item> highway$defaults = List.of(Item.emerald, Item.diamond, Item.ingotGold, Item.ingotIron);
    @Unique private Map<ResourceKey<Item>, Boolean> highway$rules;
    @Unique private final List<Item> highway$payments = new ArrayList<>();

    @ModifyExpressionValue(method = "updateScreen", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/TileEntityBeacon;getStackInSlot(I)Lnet/minecraft/ItemStack;"))
    private ItemStack highway$confirmPayment(ItemStack stack) {
        return stack != null && beacon.isItemValidForSlot(0, stack) ? stack : null;
    }

    // Keep the four native icon positions. Page through additional payments in registry order.
    @WrapOperation(method = "drawGuiContainerBackgroundLayer", require = 4, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/RenderItem;renderItemAndEffectIntoGUI(Lnet/minecraft/FontRenderer;Lnet/minecraft/TextureManager;Lnet/minecraft/ItemStack;II)V"))
    private void highway$paymentIcon(RenderItem renderer, FontRenderer font, TextureManager textures, ItemStack icon,
                                     int x, int y, Operation<Void> draw) {
        var rules = ITEM.getDataMap(MiteDataMaps.BEACON_PAYMENT);
        if (rules.isEmpty()) {
            draw.call(renderer, font, textures, icon, x, y);
            return;
        }
        if (highway$rules != rules) {
            highway$rules = rules;
            highway$payments.clear();
            for (var item : highway$defaults) {
                if (rules.getOrDefault(ITEM.getResourceKeyOrThrow(item), true)) highway$payments.add(item);
            }
            for (var item : ITEM) {
                if (!highway$defaults.contains(item) && rules.getOrDefault(ITEM.getResourceKeyOrThrow(item), false))
                    highway$payments.add(item);
            }
        }
        if (highway$payments.isEmpty()) return;
        int pages = (highway$payments.size() + 3) / 4;
        int position = highway$defaults.indexOf(icon.getItem());
        if (position < 0) {
            draw.call(renderer, font, textures, icon, x, y);
            return;
        }
        int index = (int)(System.currentTimeMillis() / 2000 % pages) * 4 + position;
        if (index < highway$payments.size())
            draw.call(renderer, font, textures, new ItemStack(highway$payments.get(index)), x, y);
    }
}
