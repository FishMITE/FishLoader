package org.moddedmite.fishloader.builtin.highway.game.mixin;

import java.util.Map;
import net.minecraft.StringTranslate;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(StringTranslate.class)
public interface ServerTranslationAccess {
    @Accessor("instance")
    static StringTranslate highway$instance() { throw new AssertionError(); }

    @Accessor("languageList")
    Map<String, String> highway$translations();
}
