package org.moddedmite.fishloader.builtin.commands.game;

import net.minecraft.commands.Commands;

public interface CommandsAccess {
    Commands fish$getCommands();

    void fish$rebuildCommands();
}
