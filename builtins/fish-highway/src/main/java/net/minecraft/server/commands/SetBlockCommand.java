package net.minecraft.server.commands;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import net.minecraft.BlockBreakInfo;
import net.minecraft.ChatMessageComponent;
import net.minecraft.ChunkCoordinates;
import net.minecraft.WorldServer;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.blocks.BlockInput;
import net.minecraft.commands.arguments.blocks.BlockStateArgument;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import org.moddedmite.fishloader.builtin.highway.game.commands.TranslatableMessage;

public final class SetBlockCommand {
    private static final SimpleCommandExceptionType ERROR_FAILED =
            new SimpleCommandExceptionType(TranslatableMessage.of("commands.setblock.failed", "Could not set the block"));

    public enum Mode {
        REPLACE,
        DESTROY,
        KEEP
    }

    private SetBlockCommand() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("setblock")
                .requires(Commands.hasPermission(Commands.LEVEL_OWNERS))
                .then(Commands.argument("pos", BlockPosArgument.blockPos())
                        .then(Commands.argument("block", BlockStateArgument.block())
                                .executes(ctx -> setBlock(
                                        ctx.getSource(),
                                        BlockPosArgument.getLoadedBlockPos(ctx, "pos"),
                                        BlockStateArgument.getBlock(ctx, "block"),
                                        Mode.REPLACE
                                ))
                                .then(Commands.literal("destroy")
                                        .executes(ctx -> setBlock(
                                                ctx.getSource(),
                                                BlockPosArgument.getLoadedBlockPos(ctx, "pos"),
                                                BlockStateArgument.getBlock(ctx, "block"),
                                                Mode.DESTROY
                                        )))
                                .then(Commands.literal("keep")
                                        .executes(ctx -> setBlock(
                                                ctx.getSource(),
                                                BlockPosArgument.getLoadedBlockPos(ctx, "pos"),
                                                BlockStateArgument.getBlock(ctx, "block"),
                                                Mode.KEEP
                                        )))
                                .then(Commands.literal("replace")
                                        .executes(ctx -> setBlock(
                                                ctx.getSource(),
                                                BlockPosArgument.getLoadedBlockPos(ctx, "pos"),
                                                BlockStateArgument.getBlock(ctx, "block"),
                                                Mode.REPLACE
                                        ))))));
    }

    private static int setBlock(CommandSourceStack source, ChunkCoordinates pos, BlockInput block, Mode mode) throws CommandSyntaxException {
        WorldServer level = source.getLevel();
        if (level == null) {
            throw ERROR_FAILED.create();
        }
        if (mode == Mode.KEEP && !level.isAirBlock(pos.posX, pos.posY, pos.posZ)) {
            throw ERROR_FAILED.create();
        }
        if (mode == Mode.DESTROY && !level.isAirBlock(pos.posX, pos.posY, pos.posZ)) {
            level.destroyBlock(new BlockBreakInfo(level, pos.posX, pos.posY, pos.posZ), true);
        }
        if (!block.place(level, pos, 3)) {
            throw ERROR_FAILED.create();
        }
        source.sendSuccess(
                () -> ChatMessageComponent.createFromTranslationWithSubstitutions(
                        "commands.setblock.success",
                        pos.posX,
                        pos.posY,
                        pos.posZ,
                        block.block().key().identifier()
                ),
                true
        );
        return 1;
    }
}
