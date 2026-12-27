package org.moddedmite.fishloader.builtin.highway.game.mixin;

import net.minecraft.*;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;
import java.util.List;
import net.neoforged.neoforge.common.extensions.IItemStackExtension;

@Mixin(ItemStack.class)
abstract class EquipmentTooltip {
    @Inject(method="getTooltip", at=@At("RETURN"))
    private void fish$tooltip(CallbackInfoReturnable<List<String>> ci) {
        for (var e : ((IItemStackExtension)this).getEquipmentModifiers().modifiers()) {
            String amount = e.operation().ordinal() == 0 ? Double.toString(e.amount()) : (100 * e.amount()) + "%";
            String name = e.attribute().value().getAttributeUnlocalizedName();
            String translated = StatCollector.translateToLocal("attribute.name." + name);
            ci.getReturnValue().add(e.slot() + " " + (translated.equals("attribute.name." + name) ? name : translated)
                    + " " + (e.amount() > 0 ? "+" : "") + amount);
        }
    }
}
