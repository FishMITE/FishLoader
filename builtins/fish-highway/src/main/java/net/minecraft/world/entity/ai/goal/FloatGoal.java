package net.minecraft.world.entity.ai.goal;

import java.util.EnumSet;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.material.Fluid;

public class FloatGoal extends Goal {
    private final Mob mob;
    protected final TagKey<Fluid> fluid;

    public FloatGoal(Mob mob) {
        this(mob, FluidTags.SWIMMABLE);
    }

    public FloatGoal(Mob mob, TagKey<Fluid> fluid) {
        this.mob = mob;
        this.fluid = fluid;
        this.setFlags(EnumSet.of(Goal.Flag.JUMP));
        mob.getNavigation().setCanFloat(true);
    }

    @Override
    public boolean canUse() {
        return ((net.neoforged.neoforge.common.extensions.IEntityExtension)this.mob).isInFluidMatching((entity, type, depth) -> type.is(this.fluid) && depth > 0.4) || this.mob.isInsideOfMaterial(net.minecraft.Material.lava);
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void tick() {
        if (this.mob.getRNG().nextFloat() < 0.8F) {
            this.mob.getJumpControl().jump();
        }
    }
}
