package org.moddedmite.fishloader.builtin.highway.game.commands;

import net.minecraft.commands.Commands;

public interface CommandsAccess {
    Commands fish$getCommands();

    void fish$rebuildCommands();
}
