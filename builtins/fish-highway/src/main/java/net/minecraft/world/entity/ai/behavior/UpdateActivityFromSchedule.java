package net.minecraft.world.entity.ai.behavior;

import net.minecraft.EntityLivingBase;
import net.minecraft.Vec3;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.ai.behavior.declarative.BehaviorBuilder;
import net.neoforged.neoforge.common.extensions.ILevelExtension;

public final class UpdateActivityFromSchedule {
    private UpdateActivityFromSchedule() {}

    public static BehaviorControl<EntityLivingBase> create() {
        return BehaviorBuilder.create(i -> i.point((level, body, time) -> {
            Brain.of(body).updateActivityFromSchedule(((ILevelExtension) level).environmentAttributes(), time,
                    Vec3.createVectorHelper(body.posX, body.posY, body.posZ));
            return true;
        }));
    }
}
