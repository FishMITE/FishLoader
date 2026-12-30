package net.minecraft.commands;

import javax.annotation.Nullable;
import net.minecraft.ServerPlayer;
import net.minecraft.core.HolderLookup;
import net.minecraft.server.permissions.PermissionSet;
import net.minecraft.server.permissions.PermissionSetSupplier;
import net.minecraft.server.permissions.Permissions;

public interface ParseContext extends PermissionSetSupplier {
    default boolean allowsSelectors() {
        return this.permissions().hasPermission(Permissions.COMMANDS_ENTITY_SELECTORS);
    }

    HolderLookup.Provider registries();

    @Nullable
    default CommandSourceStack commandSourceStack() {
        return null;
    }

    static ParseContext of(CommandSourceStack sender, HolderLookup.Provider registries) {
        return new Simple(sender.permissions(), registries, sender.getPlayer(), sender);
    }

    static ParseContext of(CommandSourceStack sender) {
        return of(sender, CommandBuildContext.builtin().registries());
    }

    record Simple(
            PermissionSet permissions,
            HolderLookup.Provider registries,
            @Nullable ServerPlayer player,
            @Nullable CommandSourceStack commandSourceStack
    ) implements ParseContext {
        public Simple(PermissionSet permissions, HolderLookup.Provider registries) {
            this(permissions, registries, null, null);
        }

        public Simple(PermissionSet permissions, HolderLookup.Provider registries, @Nullable ServerPlayer player) {
            this(permissions, registries, player, null);
        }
    }
}
