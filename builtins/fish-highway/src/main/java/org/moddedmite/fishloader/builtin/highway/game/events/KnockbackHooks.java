package org.moddedmite.fishloader.builtin.highway.game.events;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.Entity;
import net.minecraft.EntityLivingBase;
import net.neoforged.neoforge.event.entity.living.LivingKnockBackEvent;
import static net.neoforged.neoforge.common.NeoForge.EVENT_BUS;

public final class KnockbackHooks {
    private KnockbackHooks() {}

    public static LivingKnockBackEvent resolve(EntityLivingBase target, float strength, double x, double z) {
        var event = EVENT_BUS.post(new LivingKnockBackEvent(target, strength, x, z));
        double length = Math.hypot(event.getRatioX(), event.getRatioZ());
        if (event.isCanceled() || event.getStrength() <= 0 || length == 0 || !Double.isFinite(length)) return null;
        return event;
    }

    // Sprint, enchantment and arrow bonuses add velocity directly. R196 knockBack uses
    // a vector pointing to the attacker, opposite to the horizontal velocity.
    public static void bonus(Entity target, double x, double y, double z, Operation<Void> original) {
        if (!(target instanceof EntityLivingBase living)) {
            original.call(target, x, y, z);
            return;
        }
        float strength = (float)Math.hypot(x,z);
        var event = resolve(living, strength, -x, -z);
        if (event == null) return;
        if (event.getStrength() == strength && event.getRatioX() == -x && event.getRatioZ() == -z) {
            original.call(target, x, y, z);
            return;
        }
        double length = Math.hypot(event.getRatioX(), event.getRatioZ());
        original.call(target, -event.getRatioX() / length * event.getStrength(),
                strength > 0 ? y * event.getStrength() / strength : y, -event.getRatioZ() / length * event.getStrength());
    }
}
