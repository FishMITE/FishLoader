package net.neoforged.neoforge.client;

import javax.annotation.Nullable;
import net.minecraft.Entity;
import net.minecraft.Vec3;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.permissions.PermissionSet;

public class ClientCommandSourceStack extends CommandSourceStack {
    public ClientCommandSourceStack(
            CommandSource source,
            Vec3 position,
            float yaw,
            float pitch,
            PermissionSet permissions,
            String textName,
            @Nullable Entity entity
    ) {
        super(source, null, position, yaw, pitch, null, permissions, textName, null, entity, false, false);
    }
}
