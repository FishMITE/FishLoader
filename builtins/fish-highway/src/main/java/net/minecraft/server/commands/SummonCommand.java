package net.minecraft.server.commands;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import net.minecraft.ChatMessageComponent;
import net.minecraft.Entity;
import net.minecraft.EntityList;
import net.minecraft.Vec3;
import net.minecraft.WorldServer;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.ResourceArgument;
import net.minecraft.commands.arguments.coordinates.Vec3Argument;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import org.moddedmite.fishloader.builtin.highway.game.commands.TranslatableMessage;

public final class SummonCommand {
    public static final ResourceKey<Registry<Object>> ENTITY_TYPE_REGISTRY =
            ResourceKey.createRegistryKey(Identifier.withDefaultNamespace("entity_type"));
    private static final SimpleCommandExceptionType ERROR_FAILED =
            new SimpleCommandExceptionType(TranslatableMessage.of("commands.summon.failed", "Unable to summon entity"));

    private SummonCommand() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("summon")
                .requires(Commands.hasPermission(Commands.LEVEL_OWNERS))
                .then(Commands.argument("entity", ResourceArgument.resource(ENTITY_TYPE_REGISTRY))
                        .executes(ctx -> spawnEntity(
                                ctx.getSource(),
                                ResourceArgument.getResource(ctx, "entity", ENTITY_TYPE_REGISTRY),
                                ctx.getSource().getPosition()
                        ))
                        .then(Commands.argument("pos", Vec3Argument.vec3())
                                .executes(ctx -> spawnEntity(
                                        ctx.getSource(),
                                        ResourceArgument.getResource(ctx, "entity", ENTITY_TYPE_REGISTRY),
                                        Vec3Argument.getVec3(ctx, "pos")
                                )))));
    }

    private static int spawnEntity(CommandSourceStack source, Holder.Reference<Object> entityType, Vec3 pos) throws CommandSyntaxException {
        WorldServer level = source.getLevel();
        if (level == null) {
            throw ERROR_FAILED.create();
        }
        Entity entity = createEntity(entityType, level);
        if (entity == null) {
            throw ERROR_FAILED.create();
        }
        entity.setLocationAndAngles(pos.xCoord, pos.yCoord, pos.zCoord, source.getYaw(), 0.0F);
        if (!level.spawnEntityInWorld(entity)) {
            throw ERROR_FAILED.create();
        }
        source.sendSuccess(
                () -> ChatMessageComponent.createFromTranslationWithSubstitutions("commands.summon.success", entityType.key().identifier()),
                true
        );
        return 1;
    }

    private static Entity createEntity(Holder.Reference<Object> holder, WorldServer level) {
        var registryOpt = net.minecraft.core.HolderLookup.Provider.builtins().lookupRegistry(ENTITY_TYPE_REGISTRY);
        if (registryOpt.isPresent()) {
            int runtimeId = registryOpt.get().getId(holder.value());
            if (runtimeId > 0) {
                Entity byId = EntityList.createEntityByID(runtimeId, level);
                if (byId != null) {
                    return byId;
                }
            }
        }
        return EntityList.createEntityByName(holder.key().identifier().getPath(), level);
    }
}
