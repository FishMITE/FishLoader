package org.moddedmite.fishloader.builtin.highway.game.mixin;

import net.minecraft.ItemEditableBook;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;

@Mixin(ItemEditableBook.class)
abstract class SignedBooks {
    // Written copies can share a stack when all components, including generation, match.
    @ModifyArg(method="<init>", at=@At(value="INVOKE",
            target="Lnet/minecraft/ItemEditableBook;setMaxStackSize(I)Lnet/minecraft/Item;"), index=0)
    private int highway$copies(int old) { return 16; }
}
