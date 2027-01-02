package com.mumfrey.liteloader;

import net.minecraft.command.ServerCommandManager;

public interface ServerCommandProvider extends LiteMod {
    void provideCommands(ServerCommandManager manager);
}
