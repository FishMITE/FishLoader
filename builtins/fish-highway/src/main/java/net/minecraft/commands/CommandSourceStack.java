package net.minecraft.commands;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import org.moddedmite.fishloader.builtin.highway.game.commands.TranslatableMessage;
import java.util.Objects;
import java.util.function.Supplier;
import javax.annotation.Nullable;
import net.minecraft.ChatMessageComponent;
import net.minecraft.ChunkCoordinates;
import net.minecraft.Entity;
import net.minecraft.EnumChatFormatting;
import net.minecraft.ICommandSender;
import net.minecraft.ServerPlayer;
import net.minecraft.Vec3;
import net.minecraft.World;
import net.minecraft.WorldServer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.permissions.Permission;
import net.minecraft.server.permissions.PermissionLevel;
import net.minecraft.server.permissions.PermissionResolver;
import net.minecraft.server.permissions.PermissionSet;
import net.minecraft.server.permissions.PermissionSetSupplier;
import net.minecraft.server.permissions.Permissions;

public class CommandSourceStack implements PermissionSetSupplier {
    public static final SimpleCommandExceptionType ERROR_NOT_PLAYER =
            new SimpleCommandExceptionType(TranslatableMessage.of("permissions.requires.player", "This command requires a player"));
    public static final SimpleCommandExceptionType ERROR_NOT_ENTITY =
            new SimpleCommandExceptionType(TranslatableMessage.of("permissions.requires.entity", "This command requires an entity"));

    private final CommandSource source;
    @Nullable private final ICommandSender sender;
    private final Vec3 worldPosition;
    private final float yaw;
    private final float pitch;
    @Nullable private final WorldServer level;
    private final PermissionSet permissions;
    private final String textName;
    @Nullable private final MinecraftServer server;
    @Nullable private final Entity entity;
    private final boolean silent;
    private final boolean permissionOverride;

    public CommandSourceStack(
            CommandSource source,
            @Nullable ICommandSender sender,
            Vec3 worldPosition,
            float yaw,
            float pitch,
            @Nullable WorldServer level,
            PermissionSet permissions,
            String textName,
            @Nullable MinecraftServer server,
            @Nullable Entity entity,
            boolean silent,
            boolean permissionOverride
    ) {
        this.source = Objects.requireNonNull(source, "source");
        this.sender = sender;
        this.worldPosition = Objects.requireNonNull(worldPosition, "worldPosition");
        this.yaw = yaw;
        this.pitch = pitch;
        this.level = level;
        this.permissions = Objects.requireNonNull(permissions, "permissions");
        this.textName = Objects.requireNonNull(textName, "textName");
        this.server = server;
        this.entity = entity;
        this.silent = silent;
        this.permissionOverride = permissionOverride;
    }

    public static CommandSourceStack from(MinecraftServer server, ICommandSender sender, boolean permissionOverride) {
        World rawWorld = sender != null ? sender.getEntityWorld() : null;
        WorldServer level = rawWorld instanceof WorldServer ws ? ws
                : (server != null && server.worldServers != null && server.worldServers.length > 0 ? server.worldServers[0] : null);
        Entity entity = sender instanceof Entity e ? e : null;
        if (entity == null && level != null && sender != null) {
            var player = level.getPlayerEntityByName(sender.getCommandSenderName());
            if (player != null) entity = player;
        }
        Vec3 position;
        float yaw = 0.0F;
        float pitch = 0.0F;
        if (entity != null) {
            position = Vec3.createVectorHelper(entity.posX, entity.posY, entity.posZ);
            yaw = entity.rotationYaw;
            pitch = entity.rotationPitch;
        } else if (sender != null && sender.getPlayerCoordinates() != null) {
            ChunkCoordinates coords = sender.getPlayerCoordinates();
            position = Vec3.createVectorHelper(coords.posX + 0.5D, coords.posY, coords.posZ + 0.5D);
        } else {
            position = Vec3.createVectorHelper(0.0D, 0.0D, 0.0D);
        }
        PermissionSet permissions = PermissionResolver.resolve(server, sender, permissionOverride);
        String name = sender != null ? sender.getCommandSenderName() : "Server";
        return new CommandSourceStack(
                CommandSource.fromSender(sender),
                sender,
                position,
                yaw,
                pitch,
                level,
                permissions,
                name,
                server,
                entity,
                false,
                permissionOverride
        );
    }

    public static PermissionSet resolvePermissions(@Nullable ICommandSender sender, boolean permissionOverride) {
        MinecraftServer server = null;
        try {
            server = MinecraftServer.getServer();
        } catch (Throwable ignored) {
        }
        return PermissionResolver.resolve(server, sender, permissionOverride);
    }

    public CommandSourceStack withSource(CommandSource source) {
        return this.source == source ? this
                : new CommandSourceStack(source, this.sender, this.worldPosition, this.yaw, this.pitch, this.level,
                this.permissions, this.textName, this.server, this.entity, this.silent, this.permissionOverride);
    }

    public CommandSourceStack withEntity(Entity entity) {
        return this.entity == entity ? this
                : new CommandSourceStack(this.source, this.sender, this.worldPosition, this.yaw, this.pitch, this.level,
                this.permissions, entity.getEntityName(), this.server, entity, this.silent, this.permissionOverride);
    }

    public CommandSourceStack withPosition(Vec3 position) {
        return new CommandSourceStack(this.source, this.sender, position, this.yaw, this.pitch, this.level,
                this.permissions, this.textName, this.server, this.entity, this.silent, this.permissionOverride);
    }

    public CommandSourceStack withRotation(float yaw, float pitch) {
        return new CommandSourceStack(this.source, this.sender, this.worldPosition, yaw, pitch, this.level,
                this.permissions, this.textName, this.server, this.entity, this.silent, this.permissionOverride);
    }

    public CommandSourceStack withLevel(WorldServer level) {
        return this.level == level ? this
                : new CommandSourceStack(this.source, this.sender, this.worldPosition, this.yaw, this.pitch, level,
                this.permissions, this.textName, this.server, this.entity, this.silent, this.permissionOverride);
    }

    public CommandSourceStack withPermission(PermissionSet permissions) {
        return new CommandSourceStack(this.source, this.sender, this.worldPosition, this.yaw, this.pitch, this.level,
                permissions, this.textName, this.server, this.entity, this.silent, this.permissionOverride);
    }

    public CommandSourceStack withSuppressedOutput() {
        return this.silent ? this
                : new CommandSourceStack(this.source, this.sender, this.worldPosition, this.yaw, this.pitch, this.level,
                this.permissions, this.textName, this.server, this.entity, true, this.permissionOverride);
    }

    public boolean hasPermission(PermissionLevel level) {
        return this.permissions.hasPermission(Permissions.forLevel(level));
    }

    public boolean hasPermission(int level) {
        return this.hasPermission(PermissionLevel.fromVanillaLevel(level));
    }

    public boolean hasPermission(Permission permission) {
        return this.permissions.hasPermission(permission);
    }

    @Override
    public PermissionSet permissions() {
        return this.permissions;
    }

    public CommandSource getSource() {
        return this.source;
    }

    @Nullable
    public ICommandSender getSender() {
        return this.sender;
    }

    public Vec3 getPosition() {
        return this.worldPosition;
    }

    public ChunkCoordinates getBlockPosition() {
        return new ChunkCoordinates(
                (int) Math.floor(this.worldPosition.xCoord),
                (int) Math.floor(this.worldPosition.yCoord),
                (int) Math.floor(this.worldPosition.zCoord)
        );
    }

    public float getYaw() {
        return this.yaw;
    }

    public float getPitch() {
        return this.pitch;
    }

    @Nullable
    public WorldServer getLevel() {
        return this.level;
    }

    @Nullable
    public MinecraftServer getServer() {
        return this.server;
    }

    public String getTextName() {
        return this.textName;
    }

    public boolean isSilent() {
        return this.silent;
    }

    public boolean isPermissionOverride() {
        return this.permissionOverride;
    }

    @Nullable
    public Entity getEntity() {
        return this.entity;
    }

    public Entity getEntityOrException() throws CommandSyntaxException {
        if (this.entity == null) {
            throw ERROR_NOT_ENTITY.create();
        }
        return this.entity;
    }

    @Nullable
    public ServerPlayer getPlayer() {
        return this.entity instanceof ServerPlayer sp ? sp : null;
    }

    public ServerPlayer getPlayerOrException() throws CommandSyntaxException {
        if (this.entity instanceof ServerPlayer sp) {
            return sp;
        }
        throw ERROR_NOT_PLAYER.create();
    }

    public boolean isPlayer() {
        return this.entity instanceof ServerPlayer;
    }

    public void sendSystemMessage(ChatMessageComponent message) {
        if (!this.silent) {
            this.source.sendSystemMessage(message);
        }
    }

    public void sendSuccess(Supplier<ChatMessageComponent> messageSupplier, boolean allowLogging) {
        if (this.source.acceptsSuccess() && !this.silent) {
            this.source.sendSystemMessage(messageSupplier.get());
        }
        if (allowLogging && this.source.shouldInformAdmins() && this.server != null && !this.silent) {
            this.broadcastToAdmins(messageSupplier.get());
        }
    }

    public void sendSuccess(String message, boolean allowLogging) {
        this.sendSuccess(() -> ChatMessageComponent.createFromText(message), allowLogging);
    }

    public void sendFailure(ChatMessageComponent message) {
        if (this.source.acceptsFailure() && !this.silent) {
            this.source.sendSystemMessage(new ChatMessageComponent(message).setColor(EnumChatFormatting.RED));
        }
    }

    public void sendFailure(String message) {
        this.sendFailure(ChatMessageComponent.createFromText(message));
    }

    private void broadcastToAdmins(ChatMessageComponent message) {
        if (this.server == null) return;
        ChatMessageComponent adminMessage = ChatMessageComponent.createFromText("[" + this.textName + ": ")
                .appendComponent(message)
                .addText("]")
                .setColor(EnumChatFormatting.GRAY)
                .setItalic(true);
        if (this.sender != this.server) {
            this.server.sendChatToPlayer(adminMessage);
        }
    }
}
